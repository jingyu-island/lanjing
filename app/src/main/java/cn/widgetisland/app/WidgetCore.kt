package cn.widgetisland.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.RectF
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.RemoteViews
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
// 组件基础：偏好入口、PendingIntent、刷新防抖、照片池、样式/背景/字体位图。

const val PREFS = "widget_island"
/** 当前组件实例作用域的偏好（无实例时为全局默认）。见 Foundation.ScopedPrefs。 */
fun prefs(c: Context): android.content.SharedPreferences =
    ScopedPrefs(rawPrefs(c), WidgetInstance.current())
fun accent(c: Context): Int = prefs(c).getInt("theme_accent", 0xFF0071E3.toInt())

/**
 * 点组件打开 App 并直达这个组件实例的单独设置页（点哪改哪）。
 * PendingIntent 的身份不看 extras，所以请求码必须带上实例 id，
 * 否则多个同类组件会共用同一个 PendingIntent、点谁都改同一个。
 */
fun openApp(c: Context, req: Int = 0): PendingIntent {
    val id = WidgetInstance.current()
    val i = Intent(c, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (id != AppWidgetManager.INVALID_APPWIDGET_ID)
        i.putExtra("edit_widget_id", id)
    return PendingIntent.getActivity(c, req + id.coerceAtLeast(0) * 1009, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** 点组件直达这个组件的内容编辑（待办/便签/选城市等），
 *  不先进一遍「重新编辑」设置页；标题点按才进单独设置。 */
fun openContentEdit(c: Context, widgetId: String, req: Int): PendingIntent {
    val id = WidgetInstance.current()
    val i = Intent(c, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra("direct_content", widgetId)
    if (id != AppWidgetManager.INVALID_APPWIDGET_ID)
        i.putExtra("edit_widget_id", id)
    return PendingIntent.getActivity(c, req + id.coerceAtLeast(0) * 1009, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** 点组件打开系统功能（时钟/日历/电池/蓝牙设置等）；
 *  解析不到目标应用时回落到这个组件的单独设置，不留死区。 */
fun openSystem(c: Context, base: Intent, req: Int): PendingIntent {
    base.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val resolved = try {
        c.packageManager.queryIntentActivities(base, 0).firstOrNull()
    } catch (e: Throwable) { CrashGuard.log(c, "openSystem", e); null }
    if (resolved == null) return openApp(c, req)
    val i = Intent(base).setComponent(ComponentName(
        resolved.activityInfo.packageName, resolved.activityInfo.name))
    val id = WidgetInstance.current()
    return PendingIntent.getActivity(c, req + id.coerceAtLeast(0) * 1009, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

/** 打开指定应用（音乐组件点开正在播放的 App）；打不开回落设置页。 */
fun openPackage(c: Context, pkg: String, req: Int): PendingIntent {
    val launch = try { c.packageManager.getLaunchIntentForPackage(pkg) }
        catch (e: Throwable) { null }
    return if (launch != null) openSystem(c, launch, req) else openApp(c, req)
}

fun broadcast(c: Context, cls: Class<*>, action: String, req: Int): PendingIntent {
    val id = WidgetInstance.current()
    val i = Intent(c, cls).setAction("cn.widgetisland.app.$action")
    if (id != AppWidgetManager.INVALID_APPWIDGET_ID)
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    return PendingIntent.getBroadcast(c, req + id.coerceAtLeast(0) * 1009, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

// refreshAll 防抖：连点主题色/风格/调色盘时合并成一次，避免 37 次
// getAppWidgetIds IPC + 广播风暴。250ms 后只刷新真正在桌面的组件。
private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
private var refreshPending: Runnable? = null
fun refreshAll(c: Context) {
    val app = c.applicationContext
    refreshPending?.let { refreshHandler.removeCallbacks(it) }
    val r = Runnable {
        refreshPending = null
        val m = AppWidgetManager.getInstance(app)
        ALL_WIDGETS.forEach { cls ->
            try {
                val ids = m.getAppWidgetIds(ComponentName(app, cls))
                if (ids.isNotEmpty()) app.sendBroadcast(Intent(app, cls)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            } catch (e: Throwable) {
                CrashGuard.log(app, "refreshAll:${cls.simpleName}", e) }
        }
    }
    refreshPending = r
    refreshHandler.postDelayed(r, 250)
}

val ALL_WIDGETS: List<Class<*>> = listOf(
    ClockWidget::class.java, CalendarWidget::class.java, BatteryWidget::class.java,
    WeatherWidget::class.java, MusicWidget::class.java, TodoWidget::class.java,
    PomodoroWidget::class.java, CountdownWidget::class.java, PhotoWidget::class.java,
    CounterWidget::class.java, StepsWidget::class.java, NoteWidget::class.java,
    HabitWidget::class.java, QuoteWidget::class.java,
    AnalogWidget::class.java, WaterWidget::class.java, WorkWidget::class.java,
    DecisionWidget::class.java, LotteryWidget::class.java,
    LoveWidget::class.java,
    EarphoneWidget::class.java, PetWidget::class.java, BadgeWidget::class.java,
    SalaryWidget::class.java, OceanWidget::class.java,
    StickerWidget::class.java)

// ---------- 照片相框自选图（多图，最多 9 张） ----------
const val PHOTO_MAX = 9

fun photoDir(c: Context): File = File(c.filesDir, "photos")

private fun photoIndex(f: File): Int =
    f.name.removePrefix("photo_").removeSuffix(".jpg").toIntOrNull() ?: Int.MAX_VALUE

/** 旧版单图 photo.jpg 迁移：新目录为空时迁为第一张自选图，别丢用户已选的图。 */
fun migrateLegacyPhoto(c: Context) {
    try {
        val legacy = File(c.filesDir, "photo.jpg")
        if (!legacy.isFile || legacy.length() == 0L) return
        val dir = photoDir(c)
        val hasNew = dir.isDirectory && (dir.listFiles()?.any {
            it.isFile && it.name.startsWith("photo_") && it.name.endsWith(".jpg") &&
                it.length() > 0 } == true)
        if (hasNew) return
        if (!dir.exists()) dir.mkdirs()
        val dest = File(dir, "photo_0.jpg")
        val ok = try {
            legacy.copyTo(dest, overwrite = false); dest.length() > 0
        } catch (e: Exception) { false }
        if (ok) {
            legacy.delete()
            prefs(c).edit().putBoolean("photo_custom", true)
                .putInt("photo_custom_idx", 0).apply()
        }
    } catch (e: Exception) { }
}

/** 当前自选图列表（按序号排序，最多 9 张）；调用前自动做旧版迁移。 */
fun customPhotos(c: Context): List<File> {
    migrateLegacyPhoto(c)
    val dir = photoDir(c)
    if (!dir.isDirectory) return emptyList()
    return (dir.listFiles() ?: emptyArray())
        .filter { it.isFile && it.name.startsWith("photo_") &&
            it.name.endsWith(".jpg") && it.length() > 0 }
        .sortedBy { photoIndex(it) }
        .take(PHOTO_MAX)
}

/** 下一张自选图的落盘文件；已满 9 张返回 null。 */
fun nextPhotoFile(c: Context): File? {
    val photos = customPhotos(c)
    if (photos.size >= PHOTO_MAX) return null
    val used = photos.map { photoIndex(it) }.filter { it in 0 until PHOTO_MAX }.toSet()
    var idx = (used.maxOrNull() ?: -1) + 1
    if (idx >= PHOTO_MAX) idx = (0 until PHOTO_MAX).first { it !in used }
    val dir = photoDir(c)
    if (!dir.exists()) dir.mkdirs()
    return File(dir, "photo_$idx.jpg")
}

/** 清空全部自选图（含旧版单图，防止迁移复活），回到内置图。返回删掉的张数。 */
fun clearCustomPhotos(c: Context): Int {
    var n = 0
    try {
        photoDir(c).listFiles()?.forEach {
            if (it.isFile && it.name.startsWith("photo_") && it.name.endsWith(".jpg")) {
                if (it.delete()) n++
            }
        }
        val legacy = File(c.filesDir, "photo.jpg")
        if (legacy.isFile && legacy.delete()) n++
    } catch (e: Exception) { }
    prefs(c).edit().putBoolean("photo_custom", false)
        .putInt("photo_custom_idx", 0).apply()
    return n
}

/** 已删的液态玻璃组件风格（glass）一律按渐变读，桌面组件
 *  不等打开 App 也先迁移显示；落盘迁移见 migrateRemovedSkin。 */
fun normalizeStyle(style: String?): String =
    if (style == "glass" || style.isNullOrBlank()) "gradient" else style
fun widgetStyle(c: Context): String =
    normalizeStyle(prefs(c).getString("widget_style", "gradient"))

// ---------- 组件自定义图片背景（每实例单独，设置页里选） ----------
// pref widget_bg_file 存相对 filesDir 的路径：photos/photo_N.jpg（自选图池）
// 或 widget_bg/bg_<实例>.jpg（专选背景）。实例没设时回落全局默认，
// 全局也没设返回 null。文件被删/损坏也返回 null，组件照常显示样式背景。
fun widgetBgFile(c: Context): File? {
    val rel = prefs(c).getString("widget_bg_file", "") ?: ""
    if (rel.isBlank() || rel.contains("..")) return null
    val f = File(c.filesDir, rel)
    return if (f.isFile && f.length() > 0) f else null
}
fun hasWidgetBg(c: Context): Boolean = widgetBgFile(c) != null

/** 背景位图：按实际占格宽高比居中裁切 + 压暗 + 同比例
 *  圆角/边框/高光。旧版原图方角铺满，透明圆角下还垫着
 *  根背景，桌面与预览一个方一个圆。 */
private fun widgetBgBitmap(c: Context, f: File,
    widthDp: Int, heightDp: Int): Bitmap? {
    val src = decodeSampled(f, 900) ?: return null
    return try {
        val wDp = widthDp.coerceAtLeast(40); val hDp = heightDp.coerceAtLeast(40)
        val pxPerDp = minOf(3f, 720f / maxOf(wDp, hDp)).coerceAtLeast(1f)
        val w = (wDp * pxPerDp).toInt().coerceAtLeast(80)
        val h = (hDp * pxPerDp).toInt().coerceAtLeast(80)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = widgetCornerDp(c, wDp, hDp) * pxPerDp
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        canvas.clipPath(Path().apply {
            addRoundRect(rect, radius, radius, Path.Direction.CW) })
        val scale = maxOf(w.toFloat() / src.width, h.toFloat() / src.height)
        val dw = src.width * scale; val dh = src.height * scale
        canvas.drawBitmap(src, null,
            RectF((w - dw) / 2f, (h - dh) / 2f,
                (w + dw) / 2f, (h + dh) / 2f), null)
        canvas.drawColor(0x66000000)
        drawWidgetSheen(canvas, w, h, pxPerDp, wDp, hDp)
        val borderPx = (widgetBorderDp(wDp, hDp) * pxPerDp).coerceAtLeast(1f)
        canvas.drawRoundRect(RectF(borderPx / 2f, borderPx / 2f,
            w - borderPx / 2f, h - borderPx / 2f), radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = borderPx
                color = 0x40FFFFFF })
        if (out !== src) src.recycle()
        out
    } catch (e: Throwable) { src }
}

/** 把自定义背景图铺到组件底层（布局里的 widget_bg 图层），压暗锐图。 */
fun applyWidgetBg(c: Context, v: RemoteViews,
    widthDp: Int = 160, heightDp: Int = 160) {
    val f = widgetBgFile(c) ?: return
    val bmp = widgetBgBitmap(c, f, widthDp, heightDp) ?: return
    try {
        // 根背景清掉：透明圆角外只露壁纸，不露浅白方框
        v.setInt(R.id.root, "setBackgroundColor", 0)
        v.setImageViewBitmap(R.id.widget_bg, bmp)
        v.setViewVisibility(R.id.widget_bg, android.view.View.VISIBLE)
    } catch (e: Throwable) { CrashGuard.log(c, "widgetBg", e) }
}

/** 渐变风格每组件专属三色 + 边框色，与预览 bg_*.xml 同源数值。 */
private fun componentBgColors(clsName: String): Pair<IntArray, Int> =
    when (clsName) {
        "ClockWidget" -> intArrayOf(0xFF2B2D6E.toInt(), 0xFF5B4BC4.toInt(), 0xFF9B5DE5.toInt()) to 0x40FFFFFF.toInt()
        "CalendarWidget" -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFF7F7FA.toInt(), 0xFFECECF1.toInt()) to 0x1A000000.toInt()
        "BatteryWidget" -> intArrayOf(0xFF0E5E4A.toInt(), 0xFF12A150.toInt(), 0xFF7BE495.toInt()) to 0x40FFFFFF.toInt()
        "WeatherWidget" -> intArrayOf(0xFF1D6FE0.toInt(), 0xFF2FA8F0.toInt(), 0xFF8FE3FF.toInt()) to 0x40FFFFFF.toInt()
        "MusicWidget" -> intArrayOf(0xFF2A1230.toInt(), 0xFF6D214F.toInt(), 0xFFC73E7A.toInt()) to 0x40FFFFFF.toInt()
        "TodoWidget" -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFF9F0.toInt(), 0xFFFFEEDD.toInt()) to 0x40FFFFFF.toInt()
        "PomodoroWidget" -> intArrayOf(0xFF8F1D2C.toInt(), 0xFFE23E3E.toInt(), 0xFFFF8A5B.toInt()) to 0x40FFFFFF.toInt()
        "CountdownWidget" -> intArrayOf(0xFF7A1E5E.toInt(), 0xFFD64570.toInt(), 0xFFFF9E5B.toInt()) to 0x40FFFFFF.toInt()
        "PhotoWidget" -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFF7F7FA.toInt(), 0xFFECECF1.toInt()) to 0x1A000000.toInt()
        "CounterWidget" -> intArrayOf(0xFF065A60.toInt(), 0xFF0E9594.toInt(), 0xFF5EEAD4.toInt()) to 0x40FFFFFF.toInt()
        "StepsWidget" -> intArrayOf(0xFF14532D.toInt(), 0xFF22A06B.toInt(), 0xFFA7F3C9.toInt()) to 0x40FFFFFF.toInt()
        "NoteWidget" -> intArrayOf(0xFFFFF3B0.toInt(), 0xFFFFE98A.toInt(), 0xFFFFD93D.toInt()) to 0x40FFFFFF.toInt()
        "HabitWidget" -> intArrayOf(0xFF0B5563.toInt(), 0xFF12907F.toInt(), 0xFF7BE4B0.toInt()) to 0x40FFFFFF.toInt()
        "QuoteWidget" -> intArrayOf(0xFF3D2C6E.toInt(), 0xFF7B5EA7.toInt(), 0xFFE8B4D8.toInt()) to 0x40FFFFFF.toInt()
        "AnalogWidget" -> intArrayOf(0xFF1F2A5A.toInt(), 0xFF3D5AFE.toInt(), 0xFF8FE3FF.toInt()) to 0x40FFFFFF.toInt()
        "WaterWidget" -> intArrayOf(0xFF065A8A.toInt(), 0xFF0EA5E9.toInt(), 0xFF7DD3FC.toInt()) to 0x40FFFFFF.toInt()
        "WorkWidget" -> intArrayOf(0xFF4A2C6D.toInt(), 0xFF7C3AED.toInt(), 0xFFF0ABFC.toInt()) to 0x40FFFFFF.toInt()
        "DecisionWidget" -> intArrayOf(0xFF8A3B12.toInt(), 0xFFF59E0B.toInt(), 0xFFFDE68A.toInt()) to 0x40FFFFFF.toInt()
        "LotteryWidget" -> intArrayOf(0xFF6D1230.toInt(), 0xFFE11D63.toInt(), 0xFFF9A8D4.toInt()) to 0x40FFFFFF.toInt()
        "LoveWidget" -> intArrayOf(0xFF8E1E4F.toInt(), 0xFFE5487C.toInt(), 0xFFFF9EBB.toInt()) to 0x40FFFFFF.toInt()
        "EarphoneWidget" -> intArrayOf(0xFF102A43.toInt(), 0xFF2FA8F0.toInt(), 0xFFA7F3D0.toInt()) to 0x40FFFFFF.toInt()
        "BadgeWidget" -> intArrayOf(0xFF0F3B4D.toInt(), 0xFF1593A6.toInt(), 0xFFA7F3D0.toInt()) to 0x40FFFFFF.toInt()
        "SalaryWidget" -> intArrayOf(0xFF14532D.toInt(), 0xFF22A06B.toInt(), 0xFFFDE68A.toInt()) to 0x40FFFFFF.toInt()
        "OceanWidget" -> intArrayOf(0xFF062A5E.toInt(), 0xFF0E7CC4.toInt(), 0xFF7DD3FC.toInt()) to 0x40FFFFFF.toInt()
        "StickerWidget" -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFF7F7FA.toInt(), 0xFFECECF1.toInt()) to 0x1A000000.toInt()
        else -> intArrayOf(0xFF0A5CFF.toInt(), 0xFF5E5CE6.toInt(),
            0xFFBF5AF2.toInt()) to 0x40FFFFFF.toInt() }

fun applyStyle(c: Context, v: RemoteViews, clsName: String = "",
    widthDp: Int = 160, heightDp: Int = 160) {
    fun lum(color: Int): Double {
        fun f(x: Int): Double { val s = x / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(Color.red(color)) +
            0.7152 * f(Color.green(color)) +
            0.0722 * f(Color.blue(color)) }
    val style = widgetStyle(c)
    val hasBg = hasWidgetBg(c)
    val corner = widgetCornerDp(c, widthDp, heightDp)
    // 全组件统一：背景一律按实际占格生成位图（圆角/边框/高光
    // 与预览同比例），根背景清透明。旧版默认走固定 28dp
    // drawable、调色盘走 480×360 centerCrop 位图，大规格方角、
    // 小预览过圆、透明角下还露浅白底框。
    try {
        v.setInt(R.id.root, "setBackgroundColor", 0)
        when {
            clsName == "PhotoWidget" -> {
                // 相框自己的照片就是背景，外框由照片位图自带
                v.setViewVisibility(R.id.widget_bg, android.view.View.GONE) }
            hasBg -> { /* applyWidgetBg 随后铺照片背景 */ }
            clsName == "AnalogWidget" && !hasBg -> {
                val dial = prefs(c).getString("dial_style", "ocean") ?: "ocean"
                val (colors, stroke) = when (dial) {
                    "minimal" -> intArrayOf(0xFFF8FAFC.toInt(),
                        0xFFE2E8F0.toInt(), 0xFFFFFFFF.toInt()) to 0x1A000000.toInt()
                    "pink" -> intArrayOf(0xFF8E1E4F.toInt(),
                        0xFFF15BB5.toInt(), 0xFFFFD1E8.toInt()) to 0x40FFFFFF.toInt()
                    "dark" -> intArrayOf(0xFF05070F.toInt(),
                        0xFF171A2E.toInt(), 0xFF3D446E.toInt()) to 0x40FFFFFF.toInt()
                    "sunset" -> intArrayOf(0xFF7A2E12.toInt(),
                        0xFFFF7A59.toInt(), 0xFFFFD93D.toInt()) to 0x40FFFFFF.toInt()
                    else -> intArrayOf(0xFF062A5E.toInt(),
                        0xFF0E7CC4.toInt(), 0xFF7DD3FC.toInt()) to 0x40FFFFFF.toInt() }
                v.setImageViewBitmap(R.id.widget_bg,
                    widgetGradientBitmap(colors, stroke, widthDp, heightDp, corner))
                v.setViewVisibility(R.id.widget_bg, android.view.View.VISIBLE) }
            clsName == "OceanWidget" && !hasBg -> {
                val idx = oceanSceneIndex(c)
                val (c1, c2) = OCEAN_SCENE_COLORS[idx % OCEAN_SCENE_COLORS.size]
                v.setImageViewBitmap(R.id.widget_bg,
                    widgetGradientBitmap(intArrayOf(c1, c2), 0x40FFFFFF.toInt(),
                        widthDp, heightDp, corner))
                v.setViewVisibility(R.id.widget_bg, android.view.View.VISIBLE) }
            clsName == "DecisionWidget" && style == "gradient" &&
                !paletteOn(c) -> {
                // 转盘背景跟配色走（海洋蓝/蜜桃橙粉/葡萄紫），
                // 照片背景在 hasBg 分支已优先，这里不会盖照片
                val colors = decisionBgColors(
                    prefs(c).getString("dec_palette", "rainbow"))
                v.setImageViewBitmap(R.id.widget_bg,
                    widgetGradientBitmap(colors, 0x40FFFFFF.toInt(),
                        widthDp, heightDp, corner))
                v.setViewVisibility(R.id.widget_bg, android.view.View.VISIBLE) }
            style == "gradient" && !paletteOn(c) -> {
                val (colors, stroke) = componentBgColors(clsName)
                v.setImageViewBitmap(R.id.widget_bg,
                    widgetGradientBitmap(colors, stroke, widthDp, heightDp, corner))
                v.setViewVisibility(R.id.widget_bg, android.view.View.VISIBLE) }
            else -> {
                v.setImageViewBitmap(R.id.widget_bg,
                    skinBgBitmap(c, style, corner, widthDp, heightDp))
                v.setViewVisibility(R.id.widget_bg, android.view.View.VISIBLE) }
        }
    } catch (e: Throwable) { CrashGuard.log(c, "widgetFrame", e) }
    if (clsName == "PhotoWidget") return
    if (style == "gradient" && !hasBg) {
        val lightGrad = clsName in setOf("StickerWidget",
                "CalendarWidget", "TodoWidget", "NoteWidget") ||
            (clsName == "AnalogWidget" &&
                (prefs(c).getString("dial_style", "ocean") ?: "ocean") in
                    setOf("minimal", "pink")) ||
            (paletteOn(c) && lum(paletteC1(c)) > 0.45 &&
                lum(paletteC2(c)) > 0.45)
        if (!lightGrad) return
    }
    // 有照片背景时文字一律白色系（照片已压暗），不再跟浅色样式走深色字。
    // 与预览 previewLightBg 同一判定：表盘按表盘样式、海洋恒深底、
    // 贴纸渐变下浅底、调色盘两端都浅才深字。
    val light = !hasBg && when {
        clsName == "AnalogWidget" ->
            (prefs(c).getString("dial_style", "ocean") ?: "ocean") in
                setOf("minimal", "pink")
        clsName == "OceanWidget" -> false
        style == "white" || style == "pastel" -> true
        style == "gradient" -> clsName in
            setOf("StickerWidget", "CalendarWidget",
                "TodoWidget", "NoteWidget") ||
            (paletteOn(c) && lum(paletteC1(c)) > 0.45 &&
                lum(paletteC2(c)) > 0.45)
        else -> false }
    // 层次：数值最亮/最深，标题次之，说明最淡（旧版全刷同色，层次全丢）
    val value = if (light) 0xFF1D1D1F.toInt() else 0xFFFFFFFF.toInt()
    val title = if (light) 0xFF3A3A3C.toInt() else 0xE6FFFFFF.toInt()
    val sub = if (light) 0xFF6E6E73.toInt() else 0xB8FFFFFF.toInt()
    val valueIds = intArrayOf(
        R.id.clock_time, R.id.cal_title, R.id.bat_pct, R.id.wea_temp,
        R.id.mus_title, R.id.todo_title, R.id.pomo_time, R.id.pomo_min, R.id.count_days,
        R.id.cnt_num, R.id.step_num, R.id.note_text, R.id.habit_streak,
        R.id.quote_text, R.id.analog_date, R.id.water_num, R.id.work_big,
        R.id.dec_result, R.id.lot_result, R.id.love_days, R.id.extra_big)
    val titleIds = intArrayOf(
        R.id.clock_label, R.id.clock_date, R.id.bat_label, R.id.wea_city,
        R.id.todo_list, R.id.pomo_label, R.id.count_title, R.id.cnt_label,
        R.id.step_label, R.id.note_title, R.id.habit_title, R.id.quote_label,
        R.id.analog_label, R.id.water_label, R.id.work_label, R.id.dec_label,
R.id.lot_label, R.id.love_title, R.id.extra_title,
        R.id.pomo_toggle,
        R.id.pomo_reset, R.id.cnt_minus, R.id.cnt_plus, R.id.cnt_reset,
        R.id.habit_check, R.id.water_plus, R.id.water_reset,
        R.id.lot_roll, R.id.extra_act1, R.id.extra_act2,
        R.id.cal_d0, R.id.cal_d1, R.id.cal_d2, R.id.cal_d3, R.id.cal_d4, R.id.cal_d5, R.id.cal_d6, R.id.cal_d7, R.id.cal_d8, R.id.cal_d9, R.id.cal_d10, R.id.cal_d11, R.id.cal_d12, R.id.cal_d13, R.id.cal_d14, R.id.cal_d15, R.id.cal_d16, R.id.cal_d17, R.id.cal_d18, R.id.cal_d19, R.id.cal_d20, R.id.cal_d21, R.id.cal_d22, R.id.cal_d23, R.id.cal_d24, R.id.cal_d25, R.id.cal_d26, R.id.cal_d27, R.id.cal_d28, R.id.cal_d29, R.id.cal_d30, R.id.cal_d31, R.id.cal_d32, R.id.cal_d33, R.id.cal_d34, R.id.cal_d35, R.id.cal_d36, R.id.cal_d37, R.id.cal_d38, R.id.cal_d39, R.id.cal_d40, R.id.cal_d41)
    val subIds = intArrayOf(
        R.id.clock_sub, R.id.bat_state, R.id.wea_desc, R.id.wea_hours,
        R.id.mus_artist, R.id.count_sub, R.id.step_sub, R.id.habit_sub, R.id.cal_sub,
        R.id.quote_from, R.id.water_sub, R.id.work_sub,
        R.id.lot_sub, R.id.love_sub, R.id.extra_sub)
    valueIds.forEach { v.setTextColor(it, value) }
    titleIds.forEach { v.setTextColor(it, title) }
    subIds.forEach { v.setTextColor(it, sub) }
}


/** 字体大字登记表：applySize 拿到真实占格后按比例重渲染，
 *  字号随组件大小连续缩放，不再固定像素在小规格溢出/大规格太小。 */
data class FontBitmapSpec(val textId: Int, val imgId: Int, val text: String,
                          val basePx: Float, val light: Boolean,
                          val fam: String?)
private val fontBitmapSpecs = HashMap<Int, MutableList<FontBitmapSpec>>()

fun widgetTextLight(c: Context, clsName: String = ""): Boolean {
    if (hasWidgetBg(c)) return false
    fun lum(color: Int): Double {
        fun f(x: Int): Double { val s = x / 255.0
            return if (s <= 0.03928) s / 12.92
            else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * f(android.graphics.Color.red(color)) +
            0.7152 * f(android.graphics.Color.green(color)) +
            0.0722 * f(android.graphics.Color.blue(color)) }
    val style = widgetStyle(c)
    return when {
        clsName == "AnalogWidget" ->
            (prefs(c).getString("dial_style", "ocean") ?: "ocean") in
                setOf("minimal", "pink")
        clsName == "OceanWidget" -> false
        style == "white" || style == "pastel" -> true
        style == "gradient" -> clsName in
            setOf("StickerWidget", "CalendarWidget",
                "TodoWidget", "NoteWidget") ||
            (paletteOn(c) && lum(paletteC1(c)) > 0.45 &&
                lum(paletteC2(c)) > 0.45)
        else -> false }
}

/** 字体真生效：自定义字体时把大字渲染成图显示，隐藏原 TextView。
 *  fam 非空时不看全局字体。 */
fun applyFontBitmap(c: Context, v: RemoteViews, textId: Int, imgId: Int,
                    text: String, sizePx: Float, clsName: String = "",
                    fam: String? = null) {
    if (fam == null && !fontIsCustom(c)) return
    val light = widgetTextLight(c, clsName)
    val bmp = renderTextBitmap(c, text, sizePx,
        if (light) 0xFF2B2118.toInt() else 0xFFFFFFFF.toInt(),
        famOverride = fam) ?: return
    v.setImageViewBitmap(imgId, bmp)
    v.setViewVisibility(imgId, android.view.View.VISIBLE)
    v.setViewVisibility(textId, android.view.View.GONE)
    val id = WidgetInstance.current()
    fontBitmapSpecs.getOrPut(id) { mutableListOf() }
        .removeAll { it.imgId == imgId }
    fontBitmapSpecs[id]?.add(
        FontBitmapSpec(textId, imgId, text, sizePx, light, fam))
}

/** 每次构建前清掉该实例旧登记：切回默认字体/分支不再走位图时，
 *  rescale 不许复活旧文字图盖住新文本。 */
fun clearFontBitmapSpecs(id: Int) { fontBitmapSpecs.remove(id) }

/** applySize 按真实占格比例重渲染已登记的字体大字。 */
fun rescaleFontBitmaps(c: Context, v: RemoteViews, factor: Float) {
    val id = WidgetInstance.current()
    val specs = fontBitmapSpecs[id] ?: return
    if (kotlin.math.abs(factor - 1f) < 0.04f) return
    specs.forEach { spec ->
        val bmp = renderTextBitmap(c, spec.text,
            spec.basePx * factor.coerceIn(0.45f, 1.6f),
            if (spec.light) 0xFF2B2118.toInt() else 0xFFFFFFFF.toInt(),
            famOverride = spec.fam) ?: return@forEach
        v.setImageViewBitmap(spec.imgId, bmp)
        v.setViewVisibility(spec.imgId, android.view.View.VISIBLE)
        v.setViewVisibility(spec.textId, android.view.View.GONE)
    }
}


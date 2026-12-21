package cn.widgetisland.app

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.text.Editable
import android.util.Base64
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.PathInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale


// 由 MainActivity.kt 拆分（阶段四）：页面构建逻辑，行为不变。

// ---------- 组件真实预览 ----------
internal fun MainActivity.styleFor(instanceId: Int): String =
    if (instanceId == -1) style()
    else withWidgetInstance(instanceId) {
        normalizeStyle(prefs(this).getString("widget_style", style())) }
// 预览背景直接用桌面组件同一张 drawable，所见即桌面所得
/** 风格说明：描述与实际一致，选之前就知道会变成什么样。 */
internal fun styleDescription(key: String): String = when (key) {
    "white" -> "白卡：浅色卡片深色字"
    "gradient" -> "渐变：每个组件自己的专属渐变（表盘按表盘样式、海洋按场景、转盘按配色）"
    "pastel" -> "粉彩：浅柔色卡片深色字"
    "dark" -> "暗色：深色卡片白字"
    else -> "" }

internal fun MainActivity.previewBgRes(w: MainActivity.W, instanceId: Int = -1): Int {
    // 表盘/海洋专属底不被风格盖，与桌面 applyStyle 同一规则
    if (w.id == "analog" && !previewHasBg(instanceId)) {
        val dial = withWidgetInstance(instanceId) {
            prefs(this).getString("dial_style", "ocean") ?: "ocean" }
        return when (dial) {
            "minimal" -> R.drawable.bg_dial_minimal
            "pink" -> R.drawable.bg_dial_pink
            "dark" -> R.drawable.bg_dial_dark
            "sunset" -> R.drawable.bg_dial_sunset
            else -> R.drawable.bg_dial_ocean } }
    return when (styleFor(instanceId)) {
    "white" -> R.drawable.bg_style_white
    "pastel" -> R.drawable.bg_style_pastel
    "dark" -> R.drawable.bg_style_dark
    else -> when (w.id) {
        "clock" -> R.drawable.bg_clock; "calendar" -> R.drawable.bg_calendar
        "battery" -> R.drawable.bg_battery; "weather" -> R.drawable.bg_weather
        "music" -> R.drawable.bg_music; "todo" -> R.drawable.bg_todo
        "pomo" -> R.drawable.bg_pomo; "count" -> R.drawable.bg_count
        "love" -> R.drawable.bg_love; "photo" -> R.drawable.bg_photo
        "counter" -> R.drawable.bg_counter; "steps" -> R.drawable.bg_steps
        "note" -> R.drawable.bg_note; "habit" -> R.drawable.bg_habit
        "quote" -> R.drawable.bg_quote; "analog" -> R.drawable.bg_analog
        "water" -> R.drawable.bg_water; "work" -> R.drawable.bg_work
        "decision" -> R.drawable.bg_decision
        "lottery" -> R.drawable.bg_lottery
        "earphone" -> R.drawable.bg_extra; "pet" -> 0 // 鲸鱼宠物透明底
        "badge" -> R.drawable.bg_badge
        "salary" -> R.drawable.bg_salary; "ocean" -> R.drawable.bg_ocean
        "sticker" -> R.drawable.bg_sticker
        else -> R.drawable.bg_style_gradient }
}
}
/** 预览高光层：顶部柔光 + 右上光晕，尺寸按短边比例缩放，
 *  与桌面位图 drawWidgetSheen 同一比例。 */
internal fun MainActivity.previewSheen(box: FrameLayout,
    widthDp: Int = 160, heightDp: Int = 160, cornerDp: Float = 28f) {
    val scale = widgetFrameScale(widthDp, heightDp)
    fun sdp(v: Float) = (v * scale).toInt().coerceAtLeast(1)
    box.addView(View(this).apply {
        layoutParams = FrameLayout.LayoutParams(sdp(150f), sdp(150f),
            Gravity.TOP or Gravity.END).apply {
            topMargin = -sdp(70f); rightMargin = -sdp(50f) }
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#38FFFFFF"), Color.TRANSPARENT))
            .apply { shape = GradientDrawable.OVAL } })
    box.addView(View(this).apply {
        layoutParams = FrameLayout.LayoutParams(-1, sdp(56f), Gravity.TOP)
        // 顶部柔光上沿跟组件同圆角，矩形底不许在四角露方边
        val r = dpFloat(cornerDp)
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#24FFFFFF"), Color.TRANSPARENT))
            .apply { cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f) } })
}
internal fun MainActivity.previewHasBg(instanceId: Int = -1): Boolean =
    withWidgetInstance(instanceId) { hasWidgetBg(this) }
// 渐变风格下这几个组件底色是浅色（白/奶油/便签黄），文字必须深色，否则白字看不清
internal fun MainActivity.previewLightBg(w: MainActivity.W, instanceId: Int = -1): Boolean {
    if (previewHasBg(instanceId)) return false
    // 与桌面 widgetTextLight 同一判定
    if (w.id == "analog") return withWidgetInstance(instanceId) {
        (prefs(this).getString("dial_style", "ocean") ?: "ocean") in
            setOf("minimal", "pink") }
    if (w.id == "ocean") return false
    val style = styleFor(instanceId)
    if (style == "white" || style == "pastel") return true
    if (style != "gradient") return false
    if (paletteOn(this)) {
        fun lum(color: Int): Double {
            fun f(x: Int): Double { val v = x / 255.0
                return if (v <= 0.03928) v / 12.92
                else Math.pow((v + 0.055) / 1.055, 2.4) }
            return 0.2126 * f(Color.red(color)) +
                0.7152 * f(Color.green(color)) +
                0.0722 * f(Color.blue(color)) }
        return lum(paletteC1(this)) > 0.45 && lum(paletteC2(this)) > 0.45 }
    return w.id in setOf("calendar", "todo", "note",
        "sticker", "photo") }
internal fun MainActivity.previewFg(w: MainActivity.W, instanceId: Int = -1): Int =
    if (previewLightBg(w, instanceId)) 0xFF1D1D1F.toInt() else Color.WHITE
internal fun MainActivity.previewSub(w: MainActivity.W, instanceId: Int = -1): Int =
    if (previewLightBg(w, instanceId)) 0xFF48484A.toInt()
    else Color.parseColor("#D9FFFFFF")

internal fun MainActivity.miniBar(pct: Int, color: Int): ProgressBar =
    ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 100; progress = pct
        // 液态玻璃进度条：圆角轨道+圆角填充，不用系统直角条
        fun round(c: Int) = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(4).toFloat(); setColor(c) }
        progressDrawable = android.graphics.drawable.LayerDrawable(arrayOf(
            round(Color.argb(70, 255, 255, 255)),
            android.graphics.drawable.ClipDrawable(round(color),
                android.view.Gravity.LEFT,
                android.graphics.drawable.ClipDrawable.HORIZONTAL))).apply {
            setId(0, android.R.id.background); setId(1, android.R.id.progress) }
        layoutParams = LinearLayout.LayoutParams(-1, dp(7))
            .apply { topMargin = dp(7); bottomMargin = dp(5) } }

/** 按真实规格宽高比测量的预览框：宽由父容器定，高=宽/比例；
 *  超过槽高则反过来收窄宽度居中，不再出现下半截空白。 */
class AspectFrameLayout(ctx: android.content.Context) : FrameLayout(ctx) {
    var aspect: Float = 0f // 宽/高，0=不约束
    var maxHeightPx: Int = 0
    var cornerRadiusPx: Float = 0f
    private val clipPath = Path()
    // 子层（背景图/高光/采样图）一律裁进圆角内，不只靠
    // clipToOutline——真机和截图都不能在四角露矩形底
    override fun dispatchDraw(canvas: Canvas) {
        if (cornerRadiusPx <= 0f || width == 0 || height == 0) {
            super.dispatchDraw(canvas); return }
        val save = canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()),
            cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)
        canvas.clipPath(clipPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        if (aspect <= 0f) { super.onMeasure(wSpec, hSpec); return }
        val availW = MeasureSpec.getSize(wSpec)
        // 按格定尺寸时 layoutParams 是精确宽高：AT_MOST 槽位里
        // 不能再撑满槽宽（旧版 2×1 与 4×2 同宽的根源）
        val lp = layoutParams
        var w = if (lp != null && lp.width > 0) minOf(lp.width, availW)
            else availW
        var h = if (lp != null && lp.height > 0) lp.height
            else (w / aspect).toInt()
        if (maxHeightPx > 0 && h > maxHeightPx) {
            h = maxHeightPx; w = (h * aspect).toInt() }
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, h)
    }
}
/** 规格字符串（如 4×2）转宽高比。 */
internal fun specCols(spec: String): Int =
    spec.split("×").firstOrNull()?.trim()?.toIntOrNull()?.coerceIn(1, 4) ?: 2
internal fun specRows(spec: String): Int =
    spec.split("×").getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(1, 4) ?: 2
internal fun specAspect(spec: String): Float {
    val p = spec.split("×").mapNotNull { it.trim().toIntOrNull() }
    return if (p.size == 2 && p[1] > 0) p[0].toFloat() / p[1] else 1f
}
internal fun MainActivity.screenWidthDp(): Int =
    (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()

/** 预览点按推进：海洋换场景/贴纸/每日一句/抽签/运势/相框，
 *  与桌面点按同一动作，详情/配置页预览可点验证。 */
internal fun MainActivity.advancePreviewTap(w: MainActivity.W,
                                            instanceId: Int) {
    withWidgetInstance(instanceId) {
        val p = prefs(this)
        when (w.id) {
            "ocean" -> p.edit().putBoolean("ocean_auto", false)
                .putInt("ocean_idx", 100 + oceanSceneIndex(this) + 1).apply()
            "sticker" -> p.edit()
                .putInt("sticker_idx", p.getInt("sticker_idx", 0) + 1).apply()
            "quote" -> p.edit()
                .putInt("quote_idx", p.getInt("quote_idx", 0) + 1).apply()
            "photo" -> {
                val photos = customPhotos(this)
                if (photos.isNotEmpty()) p.edit().putInt(
                    "photo_custom_idx",
                    (p.getInt("photo_custom_idx", 0) + 1) % photos.size)
                    .apply()
                else p.edit().putInt("photo_idx",
                    (p.getInt("photo_idx", 0) + 1) % 4).apply() }
        }
    }
    refreshAll(this)
}

internal fun MainActivity.preview(w: MainActivity.W, heightDp: Int,
    instanceId: Int = -1, spec: String? = null, slotWidthDp: Int = 0,
    aspectOverride: Float = 0f, cellDp: Int = 0,
    exactWDp: Int = 0, exactHDp: Int = 0,
    sampleData: Boolean = false,
    onTap: (() -> Unit)? = null): FrameLayout {
    // sampleData 只给组件库/桌面预览：展示数据摆样子，
    // 不出现空状态；详情页与桌面真实组件不传、照真实数据
    val fg = previewFg(w, instanceId); val sub = previewSub(w, instanceId)
    val p = withWidgetInstance(instanceId) { prefs(this) }
    // 实际预览高：按规格比例算，槽高封顶；字号缩放按实际高走，
    // 宽扁规格（4×2/2×1）不再按槽高放大字号顶出框
    val aspect = if (aspectOverride > 0f) aspectOverride
        else spec?.let { specAspect(it) } ?: 0f
    val estW = if (slotWidthDp > 0) slotWidthDp else screenWidthDp() - 40
    // 按格定尺寸：宽=列×格、高=行×格，槽位只做上限等比缩放。
    // 同比例不同格数（2×1/4×2、1×1/2×2/4×4）不再等大冒充。
    var targetW = 0; var targetH = 0
    if (exactWDp > 0 && exactHDp > 0) {
        targetW = exactWDp; targetH = exactHDp
    } else if (spec != null && cellDp > 0) {
        val cell = minOf(cellDp, estW / specCols(spec),
            heightDp / specRows(spec)).coerceAtLeast(16)
        targetW = specCols(spec) * cell; targetH = specRows(spec) * cell }
    val actualH = if (targetH > 0) targetH else if (aspect > 0f)
        minOf(heightDp, (estW / aspect).toInt().coerceAtLeast(56)) else heightDp
    val actualWdp0 = if (targetW > 0) targetW else if (aspect > 0f)
        minOf(estW, (actualH * aspect).toInt()) else estW
    // 圆角/边框按短边比例：与桌面 widgetCornerDp 同一支，
    // 4×4 不再方角、组件库小预览不再过圆
    val cornerDp = withWidgetInstance(instanceId) {
        widgetCornerDp(this, actualWdp0, actualH) }
    val frameScale = widgetFrameScale(actualWdp0, actualH)
    val borderPx = dpFloat(widgetBorderDp(actualWdp0, actualH))
        .toInt().coerceAtLeast(1)
    // 鲸鱼宠物：透明底三层叠加，与桌面同一套素材/状态，不套风格底板
    if (w.id == "pet") return whalePreview(instanceId, heightDp, aspect,
        actualH, onTap, targetW, targetH)
    val box = AspectFrameLayout(this).apply {
        this.aspect = aspect; maxHeightPx = dp(heightDp)
        cornerRadiusPx = dpFloat(cornerDp)
        clipChildren = true; clipToPadding = true
        layoutParams = LinearLayout.LayoutParams(
            if (targetW > 0) dp(targetW) else -1,
            if (targetH > 0) dp(targetH)
            else if (aspect > 0f) -2 else dp(heightDp))
            .apply { gravity = Gravity.CENTER_HORIZONTAL }
        // 鲸鱼宠物返回 0（透明底），别拿 0 去 setBackgroundResource
        previewBgRes(w, instanceId).let { if (it != 0) setBackgroundResource(it) }
        elevation = dp(3).toFloat()
        // 皮肤圆角：预览背景 drawable 改圆角，与桌面一致
        (background?.mutate() as? GradientDrawable)?.apply {
            cornerRadius = dpFloat(cornerDp)
            setStroke(borderPx, if (previewLightBg(w, instanceId))
                0x1A000000.toInt() else 0x40FFFFFF.toInt()) }
        // 调色盘/皮肤：预览与桌面、预设卡同一套取色。旧版只有
        // gradient 覆盖，粉彩预览恒用固定粉蓝黄 drawable，选了
        // 奶油黄预览还是粉的；白卡/暗色也看不出基色色相
        if (paletteOn(this@preview) && !previewHasBg(instanceId) &&
            w.id !in setOf("analog", "ocean")) {
            val (bg1, bg2, bgStroke) = styleBgColors(
                styleFor(instanceId),
                prefs(this@preview).getInt("palette_base", accent(this@preview)),
                paletteC1(this@preview), paletteC2(this@preview))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(bg1, bg2))
                .apply { cornerRadius = dpFloat(cornerDp)
                    setStroke(borderPx, bgStroke) } }
        if (Build.VERSION.SDK_INT >= 28) {
            outlineAmbientShadowColor = Color.parseColor("#14000000")
            outlineSpotShadowColor = Color.parseColor("#1F000000") } }
    // 自定义图片背景：与桌面同一张图，所见即桌面所得，压暗锐图
    val bgFile = withWidgetInstance(instanceId) { widgetBgFile(this@preview) }
    if (bgFile != null) {
        box.addView(ImageView(this).apply {
            setFileThumb(bgFile, 720)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(-1, -1) })
        box.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            layoutParams = FrameLayout.LayoutParams(-1, -1) })
    }
    if (w.id == "decision" && bgFile == null &&
        styleFor(instanceId) == "gradient" && !paletteOn(this)) {
        // 转盘背景跟配色走，与桌面 applyStyle 同一规则；
        // 自定义照片（bgFile）优先，白卡/粉彩/暗色/调色盘走全局
        box.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            decisionBgColors(p.getString("dec_palette", "rainbow")))
            .apply { cornerRadius = dpFloat(cornerDp)
                setStroke(borderPx, 0x40FFFFFF.toInt()) } }
    if (w.id == "ocean" && bgFile == null) {
        val idx = withWidgetInstance(instanceId) { oceanSceneIndex(this) }
        val (oc1, oc2) = OCEAN_SCENE_COLORS[idx % OCEAN_SCENE_COLORS.size]
        box.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(oc1, oc2))
            .apply { cornerRadius = dpFloat(cornerDp)
                setStroke(borderPx, 0x40FFFFFF.toInt()) } }
    if (w.id == "photo") {
        val photos = customPhotos(this)
        val pIdx = if (photos.isEmpty()) -1 else
            ((p.getInt("photo_custom_idx", 0) % photos.size) + photos.size) % photos.size
        // 相框「毛玻璃」：与桌面同一支真模糊框，
        // 清晰图内嵌，不让锐图把模糊层整张盖住
        val frosted = p.getString("photo_style", "normal") == "frosted"
        box.addView(ImageView(this).apply {
            if (frosted) {
                val bmp = if (pIdx >= 0)
                    frostedFrameFileBitmap(this@preview, photos[pIdx],
                        kotlin.math.round(cornerDp).toInt(), actualWdp0, actualH)
                else BitmapFactory.decodeResource(resources,
                    R.drawable.photo_1,
                    BitmapFactory.Options().apply { inSampleSize = 2 })
                    ?.let { frostedFrameBitmap(it,
                        kotlin.math.round(cornerDp).toInt(), actualWdp0, actualH) }
                if (bmp != null) setImageBitmap(bmp)
                else setThumb(R.drawable.photo_1, 540)
                scaleType = ImageView.ScaleType.FIT_XY
            } else {
                if (pIdx >= 0) setFileThumb(photos[pIdx], 540)
                else setThumb(R.drawable.photo_1, 540)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }
            layoutParams = FrameLayout.LayoutParams(-1, -1) })
        // 相框模板预览边框：拍立得白边厚底/胶片黑边/堆叠错位
        val photoStyle = p.getString("photo_style", "normal") ?: "normal"
        if (!frosted && photoStyle != "normal") {
            box.addView(View(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = dpFloat(cornerDp)
                    setColor(Color.TRANSPARENT)
                    setStroke(dpFloat((if (photoStyle == "polaroid") 10f else 7f)
                        * frameScale).toInt().coerceAtLeast(1),
                        if (photoStyle == "film") Color.BLACK
                        else Color.WHITE) }
                layoutParams = FrameLayout.LayoutParams(-1, -1) })
            if (photoStyle == "polaroid") box.addView(View(this).apply {
                setBackgroundColor(Color.WHITE)
                layoutParams = FrameLayout.LayoutParams(-1, dp((34 * frameScale).toInt().coerceAtLeast(8)),
                    Gravity.BOTTOM) }) }
        if (!frosted && photoStyle == "normal") box.addView(View(this).apply {
            background = GradientDrawable().apply {
                cornerRadius = dpFloat(cornerDp)
                setColor(Color.TRANSPARENT)
                setStroke(borderPx, 0x40FFFFFF.toInt()) }
            layoutParams = FrameLayout.LayoutParams(-1, -1) })
        box.addView(label(
            (if (frosted) "毛玻璃 · "
             else if (photoStyle != "normal")
                 "${photoStyleName(this)} · " else "") +
            if (pIdx >= 0) "我的照片 ${pIdx + 1}/${photos.size}"
            else "落日海岸", 11f, Color.WHITE, true).apply {
            // 同步量宽：小预览标签不靠 post 缩字，首帧不省略号
            maxLines = 1; setSingleLine(true)
            val availPx = dp((actualWdp0 - 22 - 18).coerceAtLeast(16))
                .toFloat()
            val textW = paint.measureText(text.toString())
            if (textW > availPx) setTextSize(
                android.util.TypedValue.COMPLEX_UNIT_PX,
                textSize * availPx / textW * 0.82f)
            setPadding(dp(11), dp(4), dp(11), dp(4))
            background = solid(Color.parseColor("#66000000"), 999)
            layoutParams = FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = dp(9) } })
        if (onTap != null) {
            box.isClickable = true
            box.setOnClickListener {
                advancePreviewTap(w, instanceId); onTap() } }
        previewSheen(box, actualWdp0, actualH, cornerDp); rounded(box, cornerDp); return box
    }
    // 矮预览（宽扁规格）内边距收小，给文字留高度不截断
    val pad = (when { actualH < 60 -> 3; actualH < 100 -> 5
        actualH < 175 -> 14 else -> 18 })
        .coerceAtMost((minOf(actualH, actualWdp0) / 4).coerceAtLeast(3))
    // extra 类右侧吉祥物占位，文字不钻到吉祥物底下
    val mascotReserve = if (w.id in setOf("earphone",
            "badge", "salary", "ocean",
            "sticker") && actualWdp0 >= 210) 64 else 0
    // 矮/窄规格圆角占比大，横向内边距不能跟着收小，否则左侧文字
    // 被圆角裁掉（组件库 78dp 预览 pad 只有 5dp 时电量/耳机/
    // 发薪等左边缘字都被切）
    val padH = when {
        // 1×1（39dp）文字居中，pad 加大反而把字挤成省略号
        actualWdp0 < 60 -> pad
        actualH <= 45 -> maxOf(pad, 12)
        actualH < 100 && actualWdp0 >= 120 -> maxOf(pad, 14)
        actualWdp0 < 150 -> maxOf(pad, 9)
        else -> pad }
    val inner = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(padH), dp(pad), dp(padH + mascotReserve), dp(pad))
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    // 小预览/大系统字体时等比缩小字号并限行，避免裁切
    val fs = resources.configuration.fontScale.coerceIn(1f, 1.35f)
    // 字号随实际预览宽高连续缩放：只看高时 1×2 窄高规格字号过大
    // 省略号、4×4 又封顶太小大片空白（全规格审计实测），取宽高较小者
    val actualWdp = if (aspect > 0f)
        minOf(estW, (actualH * aspect).toInt()) else estW
    val hs = minOf(actualH / 150f, actualWdp / 150f).coerceIn(0.30f, 1.9f)
    // 单行文字同步量宽缩字：预览宽高建时已知，不能等 fitSingleLine
    // 的 post 布局后才缩——首帧/截图会先省略号（时钟 1×2「03:…」）。
    // 大字组件共用 big()，窄规格一并覆盖。
    fun fitNow(tv: TextView, minSp: Float, availDp: Int = 0) {
        tv.maxLines = 1; tv.setSingleLine(true)
        tv.ellipsize = android.text.TextUtils.TruncateAt.END
        val availPx = dp((if (availDp > 0) availDp
            else actualWdp - padH * 2 - mascotReserve)
            .coerceAtLeast(16)).toFloat()
        val textW = tv.paint.measureText(tv.text?.toString() ?: "")
        if (textW > availPx) {
            val scaled = tv.textSize * availPx / textW * 0.82f
            // 下限不能高于原字号：组件库小预览原字号本就 <6.5sp，
            // 旧版 coerceAtLeast 反把字放大、照样省略号
            val minPx = minOf(minSp * resources.displayMetrics.scaledDensity,
                tv.textSize * 0.45f)
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                scaled.coerceAtLeast(minPx))
        }
    }
    // 大字单行自适应缩字号：长名字/长选项不再换行顶出固定高度预览
    fun big(t: String, s: Float = 30f) =
        label(t, s * hs / fs * if (actualH < 100) 0.78f else 1f, fg, true).apply {
            if (actualH < 100) includeFontPadding = true
            setPadding(0, dp(3), 0, 0)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            fitNow(this, 6.5f) }
    fun small(t: String) = label(t, (if (actualH < 100) 10.5f else 11f) * hs / fs, sub).apply {
        // 副标题均衡断行，避免末行只剩 1–2 个孤字；语义断点仍由文案显式换行
        if (Build.VERSION.SDK_INT >= 23)
            breakStrategy = android.text.Layout.BREAK_STRATEGY_BALANCED
        // 高规格（1×2/4×4）纵向有地方，长副题给 3 行不省略
        maxLines = if (actualH >= 240) 3 else 2; setLineSpacing(0f, 1.3f); if (actualH < 100) includeFontPadding = true; setPadding(0, dp(2), 0, 0)
        layoutParams = LinearLayout.LayoutParams(-1, -2) }
    fun head(t: String) = label(t, 11.5f * hs / fs, sub, true).apply {
        if (actualH < 100) includeFontPadding = true
        letterSpacing = 0.04f
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        fitNow(this, 6.5f) }
    val now = Calendar.getInstance()
    when (w.id) {
        "clock" -> {
            inner.addView(head("蓝鲸小岛 · 时钟"))
            inner.addView(big(SimpleDateFormat("HH:mm", Locale.CHINA)
                .format(now.time), 40f))
            inner.addView(label(SimpleDateFormat(
                if (actualWdp0 < 110) "M/d EEE" else "M月d日 EEEE", Locale.CHINA)
                .format(now.time), 13f * hs / fs, fg, true).apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitNow(this, 6.5f) })
            inner.addView(small((p.getString("clock_sub", "") ?: "")
                .ifBlank { "今天也要元气满满" })) }
        "calendar" -> {
            // 组件库卡片里 4×4 预览只有约 136dp 高：标题/表头/副行
            // 必须按小预览预算收紧，否则日期行高被压到 6dp、字号 8sp
            // 必然上下挤占重叠。先定各段高度，剩余全给 6 行日期，
            // 字号不超过行高的 0.78 倍，不再用下限把字反放大。
            val calCompact = actualH < 190
            val calPadH = if (calCompact) 10 else pad
            val calPadV = if (calCompact) 8 else pad
            if (calCompact) inner.setPadding(dp(calPadH), dp(calPadV),
                dp(calPadH), dp(calPadV))
            val calTitleH = if (calCompact) 17 else 30
            val calHeadH = if (calCompact) 14 else 20
            // 小预览副行只留一行短句（距X天），发薪信息详情/桌面再看
            val calSubH = when { actualH < 110 -> 0
                calCompact -> 15 else -> 24 }
            inner.addView(label(SimpleDateFormat("yyyy年M月", Locale.CHINA)
                .format(now.time),
                (if (calCompact) 13f else 15f * minOf(hs, 1.4f)) / fs,
                fg, true).apply {
                layoutParams = LinearLayout.LayoutParams(-1, dp(calTitleH))
                gravity = Gravity.CENTER_VERTICAL
                fitNow(this, 8f, actualWdp - calPadH * 2) })
            // 星期表头与桌面一致，并跟随周起始设置
            val calRowH = ((actualH - calPadV * 2 - calTitleH -
                calHeadH - calSubH) / 6).coerceIn(6, 32)
            val calFont = minOf(calRowH * 0.78f / fs,
                (actualWdp - calPadH * 2) / 7f * 0.62f)
                .coerceIn(6f, 15f)
            val today = now.get(Calendar.DAY_OF_MONTH)
            val first = Calendar.getInstance().apply {
                set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), 1) }
            val weekStart = if (p.getString("cal_week_start", "mon") == "sun")
                Calendar.SUNDAY else Calendar.MONDAY
            var off = first.get(Calendar.DAY_OF_WEEK) - weekStart
            if (off < 0) off += 7
            val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
            val weekNames = if (weekStart == Calendar.SUNDAY)
                listOf("日", "一", "二", "三", "四", "五", "六")
                else listOf("一", "二", "三", "四", "五", "六", "日")
            val headRow = row()
            weekNames.forEach { name ->
                headRow.addView(label(name,
                    if (calCompact) (calFont * 0.92f).coerceIn(8.5f, 10f)
                    else (calFont * 0.82f).coerceIn(11f, 13f), sub, true).apply {
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, dp(calHeadH), 1f)
                    fitSingleLine(this, 8f) }) }
            inner.addView(headRow)
            for (r in 0 until 6) {
                val rowV = row()
                for (c in 0 until 7) {
                    val d = r * 7 + c - off + 1
                    rowV.addView(label(if (d in 1..days) "$d" else "", calFont,
                        if (d == today) Color.WHITE else fg, d == today).apply {
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(0, dp(calRowH), 1f)
                        fitSingleLine(this, 8f)
                        if (d == today) background = solid(accent(this@preview), 999) })
                }
                inner.addView(rowV) }
            val cTitle = (p.getString("count_title", "新年") ?: "新年")
                .ifBlank { "新年" }
            val cDays = calendarDaysUntil(
                withWidgetInstance(instanceId) { countdownTarget(this) })
            if (calSubH > 0) inner.addView(label("距$cTitle " +
                (if (cDays > 0) "$cDays 天" else if (cDays == 0L) "就是今天"
                 else "已过 ${-cDays} 天") +
                if (calCompact) ""
                else " · 每月 ${p.getInt("salary_day", 15).coerceIn(1, 31)} 号发薪",
                (if (calCompact) 9.5f else 11f * minOf(hs, 1.25f)) / fs,
                sub).apply {
                if (calCompact) {
                    layoutParams = LinearLayout.LayoutParams(-1, dp(calSubH))
                    gravity = Gravity.CENTER_VERTICAL
                    fitNow(this, 7f, actualWdp - calPadH * 2)
                } else {
                    maxLines = 2; setLineSpacing(0f, 1.3f)
                    setPadding(0, dp(2), 0, 0)
                    if (Build.VERSION.SDK_INT >= 23)
                        breakStrategy =
                            android.text.Layout.BREAK_STRATEGY_BALANCED
                    layoutParams = LinearLayout.LayoutParams(-1, -2)
                } }) }
        "battery" -> {
            val bm = getSystemService(android.content.Context.BATTERY_SERVICE) as BatteryManager
            val pct = if (sampleData) 78 else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            inner.addView(head("电量"))
            inner.addView(big(if (pct >= 0) "$pct%" else "--%", 38f))
            inner.addView(miniBar(pct.coerceAtLeast(0), fg))
            if (p.getBoolean("bat_show_state", true))
                inner.addView(small("当前电量")) }
        "weather" -> {
            val city = if (sampleData) "上海"
                else p.getString("weather_city", "") ?: ""
            if (city.isNotBlank()) {
                inner.addView(head("$city · " + if (sampleData) "晴" else (p.getString("weather_desc", "") ?: "")))
                val tC = (if (sampleData) "23" else p.getString("weather_temp", "--") ?: "--")
                    .toIntOrNull()
                inner.addView(big(if (tC == null) "--°"
                    else if (p.getString("weather_unit", "c") == "f")
                        "${tC * 9 / 5 + 32}°F" else "$tC°", 40f))
                inner.addView(label(if (sampleData) "微风，适合出门走走" else p.getString("weather_detail", "") ?: "", 12f * hs / fs, fg).apply { maxLines = 2 })
                inner.addView(small("更新于 " + if (sampleData) "刚刚" else (p.getString("weather_updated", "") ?: "")))
            } else {
                inner.addView(head("还没设置城市"))
                inner.addView(big("--°", 40f))
                inner.addView(label("点开搜索城市", 12.5f * hs / fs, fg, true).apply { layoutParams = LinearLayout.LayoutParams(-1, -2); fitSingleLine(this, 10f) })
                inner.addView(small("每小时自动更新"))
            } }
        "music" -> {
            val np = nowPlaying(this)
            // 按实际宽高排布：窄规格（1×2）竖排居中，高规格
            // （2×2/4×4）放大封面与按键分布留白，宽扁规格横排。
            // 三键尺寸同时受格宽与高度预算约束，不再互相压叠。
            val actualW = if (aspect > 0f)
                minOf(estW, (actualH * aspect).toInt()) else estW
            val narrow = actualW < 150 && actualH >= 120
            val padH = when { actualW < 90 -> 8; actualW < 150 -> 10
                else -> pad }
            val vPad = when { actualH < 100 -> 5
                actualH < 140 -> 10; else -> pad }
            inner.setPadding(dp(padH), dp(vPad), dp(padH), dp(vPad))
            val titleText = np?.title ?: if (sampleData) "海边小夜曲"
                else if (mediaAccessGranted(this@preview))
                "暂无播放" else "未开启音乐显示"
            val subText = np?.artist?.ifBlank { np.appPkg }
                ?: if (sampleData) "蓝鲸乐队"
                else if (mediaAccessGranted(this@preview))
                    if (actualW < 200) "播放后显示" else "在音乐 App 里播放后显示"
                else if (actualW < 200) "点组件开启"
                else "点桌面组件去开启通知使用权"
            val titleSp = (14.5f * hs / fs).coerceAtMost(
                if (actualH >= 260) 20f else if (actualH < 100) 13.5f else 17f)
            val subSp = (11f * hs / fs).coerceAtMost(
                if (actualH >= 260) 15f else if (actualH < 100) 10.5f else 13f)
            fun titleView(center: Boolean) = label(titleText, titleSp, fg, true)
                .apply {
                    // includeFontPadding 关着时大字号上下会被裁，音乐标题打开
                    includeFontPadding = true
                    setLineSpacing(0f, 1.15f)
                    layoutParams = LinearLayout.LayoutParams(-1, -2)
                    if (center) {
                        gravity = Gravity.CENTER_HORIZONTAL
                        maxLines = 2
                    } else fitNow(this, 8f,
                        actualW - padH * 2 - 11 -
                            (when { actualH < 80 -> 24; actualH < 100 -> 30
                                actualH < 140 -> 36; actualH < 200 -> 46
                                actualH < 260 -> 64; else -> 96 }
                                .coerceAtMost(actualW / 4))) }
            fun subView(center: Boolean) = label(subText, subSp, sub).apply {
                includeFontPadding = true
                setLineSpacing(0f, 1.2f)
                setPadding(0, dp(2), 0, 0)
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                maxLines = if (actualH < 80) 1 else 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                if (center) gravity = Gravity.CENTER_HORIZONTAL }
            fun coverView(sizeDp: Int) = ImageView(this@preview).apply {
                if (np?.art != null) setImageBitmap(np.art)
                else setThumb(R.drawable.photo_4, 540)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
                rounded(this, 13) }
            val thumbDp: Int
            if (narrow) {
                thumbDp = minOf(actualW - padH * 2, (actualH * 0.26f).toInt())
                    .coerceIn(34, 84)
                if (actualH >= 200) inner.addView(View(this@preview).apply {
                    layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) })
                inner.addView(coverView(thumbDp).apply {
                    (layoutParams as LinearLayout.LayoutParams).gravity =
                        Gravity.CENTER_HORIZONTAL })
                inner.addView(titleView(true).apply {
                    (layoutParams as LinearLayout.LayoutParams).topMargin = dp(10) })
                inner.addView(subView(true))
            } else {
                thumbDp = when { actualH < 80 -> 24; actualH < 100 -> 30
                    actualH < 140 -> 36; actualH < 200 -> 46
                    actualH < 260 -> 64; else -> 96 }
                    .coerceAtMost(actualW / 4)
                if (actualH >= 190) inner.addView(View(this@preview).apply {
                    layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) })
                inner.addView(row().apply {
                    addView(coverView(thumbDp))
                    addView(LinearLayout(this@preview).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        // 高度 wrap：标题+副题比封面高时整行跟着长，
                        // 不再把副题上下裁掉
                        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                        setPadding(dp(11), 0, 0, 0)
                        addView(titleView(false))
                        addView(subView(false)) }) })
            }
            if (actualH >= 80) inner.addView(
                miniBar((np?.progressPct ?: if (sampleData) 42 else -1).coerceAtLeast(0),
                    Color.parseColor("#FFD93D")).apply {
                    (layoutParams as LinearLayout.LayoutParams).apply {
                        topMargin = dp(if (actualH >= 220) 14 else 5)
                        bottomMargin = dp(3) } })
            // 播放控制三键等距舒展排布（不再一串字形挤在中间）：
            // 每键占满三分之一宽作触控区，暂停/播放居中稍大
            // 液态玻璃圆钮，上一首/下一首线条图标；与桌面组件一致
            val headH = if (narrow) thumbDp + 46
                else maxOf(thumbDp, if (actualH < 100) 34 else 44)
            val cellW = (actualW - padH * 2) / 3
            val playBtn = minOf(
                (actualH - vPad * 2 - headH - 16).coerceAtLeast(22),
                (cellW - 6).coerceAtLeast(24),
                if (actualH >= 260) 72 else 54)
            val sideBtn = (playBtn - 8).coerceAtLeast(20)
            fun musicKey(iconRes: Int, btnDp: Int, iconDp: Int,
                         desc: String, main: Boolean): FrameLayout =
                FrameLayout(this@preview).apply {
                    contentDescription = desc
                    layoutParams = LinearLayout.LayoutParams(0, dp(playBtn), 1f)
                    addView(FrameLayout(this@preview).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            dp(btnDp), dp(btnDp), Gravity.CENTER)
                        background = if (main)
                            liquidColored(Color.parseColor("#E84A7F"), 999, bands = false)
                        else LiquidGlassDrawable(dp(999).toFloat(),
                            Color.argb(72, 255, 255, 255),
                            Color.argb(30, 255, 255, 255),
                            rimTopAlpha = 210, rimBottomAlpha = 110,
                            sheenAlpha = 72, dark = isDark(), bands = false)
                        elevation = 0f; outlineProvider = null
                        addView(ImageView(this@preview).apply {
                            setImageResource(iconRes)
                            setColorFilter(if (main) Color.WHITE else fg)
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            layoutParams = FrameLayout.LayoutParams(
                                dp(iconDp), dp(iconDp), Gravity.CENTER) }) }) }
            inner.addView(row().apply {
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(-1, dp(playBtn))
                    .apply { topMargin = dp(if (actualH >= 220) 10 else 2) }
                addView(musicKey(R.drawable.ic_music_prev, sideBtn,
                    (sideBtn * 0.52f).toInt(), "上一首", false))
                addView(musicKey(
                    if (np?.playing == true) R.drawable.ic_music_pause
                    else R.drawable.ic_music_play, playBtn,
                    (playBtn * 0.50f).toInt(),
                    if (np?.playing == true) "暂停" else "播放", true))
                addView(musicKey(R.drawable.ic_music_next, sideBtn,
                    (sideBtn * 0.52f).toInt(), "下一首", false)) })
            if (actualH >= 190) inner.addView(View(this@preview).apply {
                layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }) }
        "todo" -> {
            val lines = (if (sampleData) "晨跑 3 公里\n买咖啡豆\n给妈妈打电话"
                else p.getString("todos", "") ?: "").split("\n")
                .map { it.trim() }.filter { it.isNotEmpty() }
            inner.addView(label("今日待办" +
                if (lines.isEmpty()) "" else " · ${lines.size} 件", 15f * hs / fs, fg, true).apply { layoutParams = LinearLayout.LayoutParams(-1, -2); fitSingleLine(this, 11f) })
            inner.addView(label(if (lines.isEmpty())
                "还没有待办\n点开添加清单"
                else lines.take(4).joinToString("\n") { "$it" },
                13f * hs / fs, fg).apply { setLineSpacing(0f, 1.45f)
                setPadding(0, dp(7), 0, 0)
                // 满数据：每条长待办不许撑爆卡片，最多 4 行省略
                maxLines = 4; ellipsize = android.text.TextUtils.TruncateAt.END
                includeFontPadding = true }) }
        "pomo" -> {
            val pomoMin = p.getInt("pomo_minutes", 25).coerceIn(1, 180)
            val pomoRunning = p.getBoolean("pomo_running", false)
            val pomoRemain = if (pomoRunning)
                (p.getLong("pomo_end", 0) - System.currentTimeMillis())
                    .coerceAtLeast(0)
                else p.getLong("pomo_remain", pomoMin * 60_000L)
            val pomoSec = (pomoRemain / 1000).toInt()
            inner.addView(head(when {
                actualWdp < 110 -> "番茄钟"
                pomoRunning -> "番茄钟 · 专注中"
                else -> "番茄钟 · $pomoMin 分钟专注" }))
            inner.addView(big("%d:%02d".format(pomoSec / 60, pomoSec % 60), 38f))
            inner.addView(label(if (pomoRunning) "⏸ 暂停 ↺ 重置"
                else "▶ 开始 ↺ 重置", 13f * hs / fs, fg, true).apply { layoutParams = LinearLayout.LayoutParams(-1, -2); fitNow(this, 6.5f) }) }
        "count" -> {
            val title = (p.getString("count_title", "新年") ?: "新年")
                .ifBlank { "新年" }
            val target = withWidgetInstance(instanceId) { countdownTarget(this) }
            val days = calendarDaysUntil(target)
            inner.addView(head("距$title"))
            inner.addView(big(when { days > 0 -> "$days 天"; days == 0L -> "就是今天!"; else -> "已过 ${-days} 天" }, 36f))
            inner.addView(small(SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
                .format(target))) }
        "counter" -> {
            inner.addView(head((p.getString("counter_label", "计数器")
                ?: "计数器").ifBlank { "计数器" }))
            inner.addView(big("${if (sampleData) 42 else p.getInt("counter", 0)}", 38f))
            inner.addView(label("− + 清零", 15f * hs / fs, fg, true).apply { layoutParams = LinearLayout.LayoutParams(-1, -2); fitSingleLine(this, 11f) }) }
        "steps" -> {
            val st = if (sampleData) 6820 else todaySteps(this@preview)
            val noSensor = !sampleData && !stepsSensorAvailable(this@preview)
            inner.addView(head(when { st >= 0 || noSensor -> "今日步数"
                else -> "今日步数（未授权）" }))
            inner.addView(big(when { st >= 0 -> "%,d".format(st)
                noSensor -> "此设备不支持计步"; else -> "--" },
                if (noSensor && st < 0) 20f else 36f))
            val goal = p.getInt("step_goal", 10000).coerceIn(1000, 50000)
            inner.addView(miniBar(if (st >= 0) st * 100 / goal else 0, fg))
            inner.addView(small(if (st >= 0)
                "目标 %,d 步\n%.1f 公里".format(goal, st * 0.00075)
                else if (noSensor) "此设备不支持计步"
                else "点开详情授权活动识别")) }
        "note" -> {
            inner.addView(label("便签", 14f * hs / fs, fg, true).apply { layoutParams = LinearLayout.LayoutParams(-1, -2); fitSingleLine(this, 10f) })
            val note = if (sampleData) "周末去海边\n记得带相机" else p.getString("note", "") ?: ""
            inner.addView(label(note.ifBlank { "在 App 里写下\n想记住的事…" },
                p.getInt("note_size", 17).coerceIn(13, 24) * hs / fs, fg).apply {
                gravity = when (p.getString("note_align", "left")) {
                    "center" -> Gravity.CENTER_HORIZONTAL
                    "right" -> Gravity.END else -> Gravity.START }
                setLineSpacing(0f, 1.4f)
                setPadding(0, dp(7), 0, 0)
                // 长便签最多 5 行省略，不许溢出卡片底边半行
                maxLines = 5; ellipsize = android.text.TextUtils.TruncateAt.END
                includeFontPadding = true }) }
        "habit" -> {
            inner.addView(head((p.getString("habit_name", "早起一杯水")
                ?: "早起一杯水").ifBlank { "早起一杯水" }))
            inner.addView(big("连续 ${if (sampleData) 12 else withWidgetInstance(instanceId) { habitStreak(this) }} 天", 28f))
            inner.addView(small("累计打卡 ${if (sampleData) 86 else p.getInt("habit_total", 0)} 次"))
            inner.addView(label("今日打卡", 13f * hs / fs, fg, true).apply {
                setPadding(0, dp(7), 0, 0) }) }
        "quote" -> {
            val q = withWidgetInstance(instanceId) { currentQuote(this) }
            val cat = p.getString("quote_cat", "all") ?: "all"
            inner.addView(head("每日一句 · ${quoteCatName(cat)}"))
            inner.addView(label(
                if (q == null) "还没添加句子" else "「${q.first}」",
                17f * hs / fs, fg, true).apply {
                setLineSpacing(0f, 1.35f); setPadding(0, dp(8), 0, 0) })
            inner.addView(small(
                if (q == null) "点开详情添加" else "— ${q.second}")) }
        "analog" -> {
            // 与桌面一致画真表盘，不再拿数字时间冒充指针表盘
            if (actualH >= 110) inner.addView(head("表盘时钟"))
            val dialDp = if (actualH < 110)
                (minOf(actualH, actualWdp) - pad * 2).coerceAtLeast(24)
                else (actualH * 0.52f).toInt().coerceIn(48, 118)
            inner.addView(AnalogDialView(this, fg,
                p.getString("dial_style", "ocean") ?: "ocean").apply {
                layoutParams = LinearLayout.LayoutParams(dp(dialDp), dp(dialDp))
                    .apply { gravity = Gravity.CENTER_HORIZONTAL
                        topMargin = dp(4); bottomMargin = dp(2) } })
            if (actualH >= 130) inner.addView(small(
                SimpleDateFormat("M月d日 EEEE", Locale.CHINA)
                .format(now.time))) }
        "water" -> {
            val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
                .format(now.time)
            val n = if (sampleData) 5
                else if (p.getString("water_day", "") == today)
                p.getInt("water_n", 0) else 0
            inner.addView(head("喝水提醒"))
            val wGoal = p.getInt("water_goal", 8).coerceIn(1, 20)
            inner.addView(big("$n / $wGoal 杯", 34f))
            inner.addView(miniBar(n * 100 / wGoal, fg))
            inner.addView(small("约 ${n * p.getInt("water_ml", 250)}ml · 点 +1 记一杯")) }
        "work" -> {
            val endH = p.getInt("work_end_hour", 18).coerceIn(0, 23)
            val endM = p.getInt("work_end_min", 0).coerceIn(0, 59)
            val end = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, endH); set(Calendar.MINUTE, endM)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val diffMin = (end.timeInMillis - now.timeInMillis) / 60000
            inner.addView(head("下班倒计时"))
            inner.addView(big(when {
                diffMin > 0 -> "${diffMin / 60}小时${diffMin % 60}分"
                else -> "已下班" }, 32f))
            inner.addView(small("距 %02d:%02d 下班 · 摸鱼有度".format(endH, endM))) }
        "decision" -> {
            // 决策转盘（只 2×2）：与桌面同一张转盘位图 + 顶部
            // 指针，下方大字当前结果；没抽过显示「点我抽一个」
            val state = withWidgetInstance(instanceId) { decisionState(this) }
            val catName = state.title; val list = state.options
            val idx = state.resultIdx
            val angle = if (idx in list.indices) p.getFloat("dec_wheel_angle",
                decisionWheelAngleFor(idx, list.size)) else 0f
            inner.gravity = Gravity.CENTER
            inner.addView(head(if (list.size < 2) "决策转盘"
                else "$catName · ${list.size} 个选项").apply {
                gravity = Gravity.CENTER })
            val wheelDp = minOf(76, (actualH * 0.52f).toInt(),
                (actualWdp0 * 0.62f).toInt()).coerceAtLeast(28)
            inner.addView(ImageView(this).apply {
                setImageBitmap(decisionWheelBitmap(list.size, angle, palette = state.palette))
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "决策转盘"
                layoutParams = LinearLayout.LayoutParams(dp(wheelDp), dp(wheelDp))
                    .apply { gravity = Gravity.CENTER_HORIZONTAL
                        topMargin = dp(2) } })
            inner.addView(big(when {
                list.size < 2 && !sampleData -> "先去添加选项"
                state.result.isNotEmpty() -> state.result
                sampleData -> "火锅"
                else -> "点我抽一个" }, 26f).apply {
                gravity = Gravity.CENTER }) }
        "lottery" -> {
            val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
                .format(now.time)
            val drawn = sampleData || p.getString("lot_day", "") == today
            val f = FORTUNE_LIST[Math.floorMod(p.getInt("lot_idx", 0),
                FORTUNE_LIST.size)]
            val (luckyColor, luckyNum) = luckyOfDay(today)
            inner.addView(head("今日运势"))
            inner.addView(big(if (drawn)
                "${f.emoji} ${f.level} · ${f.blessing}" else "点我抽签", 24f))
            val wish = (p.getString("lot_wish", "") ?: "").trim()
            inner.addView(small((if (drawn)
                "宜${f.good} · 忌${f.bad} · 幸运色$luckyColor · 幸运数$luckyNum"
                else "每日一签，好运连连") +
                if (wish.isBlank()) "" else " · 心愿：$wish")) }
        "love" -> {
            val info = withWidgetInstance(instanceId) { loveInfo(this) }
            if (info == null && sampleData) {
                inner.addView(head("小蓝 · 小鲸 · 在一起"))
                inner.addView(big("第 520 天", 34f))
                inner.addView(small("距 2 周年还有 210 天")) }
            else if (info == null) {
                inner.addView(head("" + (p.getString("love_title", "恋爱纪念日")
                    ?: "恋爱纪念日")))
                inner.addView(big("设置日期", 30f))
                inner.addView(small("选在一起的那天，显示天数")) }
            else {
                inner.addView(head("${info.names} · 在一起"))
                inner.addView(big(
                    if (info.dayN >= 1) "第 ${info.dayN} 天"
                    else "还有 ${1 - info.dayN} 天", 34f))
                // 窄预览副文案精简，与桌面 1 格宽一致
                inner.addView(small(when {
                    actualWdp < 110 && info.daysToAnniv == 0L -> "今天周年！"
                    actualWdp < 110 -> "周年${info.daysToAnniv}天"
                    info.daysToAnniv == 0L -> "今天是 ${info.years} 周年！"
                    else -> "距 ${info.years} 周年还有 ${info.daysToAnniv} 天" })) } }
        "earphone" -> {
            val btGranted = Build.VERSION.SDK_INT < 31 ||
                checkSelfPermission(
                    "android.permission.BLUETOOTH_CONNECT") ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            inner.addView(head("耳机岛"))
            inner.addView(big("耳机", 30f))
            inner.addView(small(if (sampleData)
                "已连接 · 电量 78%"
                else if (btGranted)
                "连接状态 · 手机电量"
                else "未授权蓝牙 · 点桌面设置")) }
        "badge" -> {
            val dept = p.getString("badge_dept", "") ?: ""
            inner.addView(head("工牌 · " +
                (p.getString("badge_company", "蓝鲸小岛") ?: "") +
                if (dept.isBlank()) "" else " · $dept"))
            inner.addView(big((p.getString("badge_name", "蓝鲸") ?: "蓝鲸")
                .ifBlank { "蓝鲸" }, 34f))
            inner.addView(small(
                (p.getString("badge_title", "桌面岛主") ?: "") + " · " +
                (p.getString("badge_no", "NO.001") ?: "") + " · " +
                (p.getString("badge_status", "在岗") ?: "在岗"))) }
        "salary" -> {
            inner.addView(head("发薪倒数"))
            inner.addView(big("每月 ${p.getInt("salary_day", 15)} 号", 30f))
            inner.addView(small("钱包在路上")) }
        "ocean" -> {
            val scene = OCEAN_SCENES[withWidgetInstance(instanceId) {
                oceanSceneIndex(this) }]
            val (moonName, illum) = moonPhase()
            val sceneIdx0 = withWidgetInstance(instanceId) {
                oceanSceneIndex(this) }
            inner.addView(head(
                if (actualWdp < 110) "海洋 ${sceneIdx0 + 1}/${OCEAN_SCENES.size}"
                else (if (p.getBoolean("ocean_auto", false)) "海洋 · 跟随时间"
                else "海洋 · 点我换场景") +
                " ${sceneIdx0 + 1}/${OCEAN_SCENES.size}"))
            inner.addView(big("${scene.emoji} ${scene.name}", 30f))
            inner.addView(small(if (actualWdp < 110) "$moonName $illum%" else "${scene.tip}\n$moonName $illum%")) }
        "sticker" -> {
            val pack = withWidgetInstance(instanceId) { stickerPack(this) }
            val sIdx = Math.floorMod(p.getInt("sticker_idx", 0), pack.third.size)
            val customSticker = p.getString("sticker_custom", "") ?: ""
            if (actualWdp >= 110) inner.addView(head("贴纸 · ${pack.second}"))
            inner.addView(big(customSticker.ifBlank { pack.third[sIdx].first },
                if (actualWdp < 110) 32f else 44f).apply {
                if (actualWdp < 110) gravity = Gravity.CENTER_HORIZONTAL })
            inner.addView(small(
                if (customSticker.isNotBlank()) "我的贴纸\n点桌面换"
                else "${pack.third[sIdx].second} · ${sIdx + 1}/${pack.third.size}\n点桌面换").apply {
                if (actualWdp < 110) gravity = Gravity.CENTER_HORIZONTAL }) }
        else -> { inner.addView(lineIcon(w.id.hashCode().mod(4), fg, 40))
            inner.addView(big(w.name, 22f)) }
    }
    // 高规格（2×2 起）内容纵向分布：子项之间加弹性留白，
    // 不再一团挤在中间上下大片空白（月历网格/表盘/音乐已自有排布）
    if (actualH >= 200 && w.id !in setOf("calendar", "analog", "music")
            && inner.childCount >= 2) {
        val kids = (0 until inner.childCount).map { inner.getChildAt(it) }
        inner.removeAllViews()
        fun spacer(weight: Float) = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, weight) }
        inner.addView(spacer(0.6f))
        kids.forEachIndexed { i, kid ->
            inner.addView(kid)
            inner.addView(spacer(if (i == kids.lastIndex) 0.6f else 1f)) }
    }
    // 兜底：预览里没单独限行的文字（待办/便签/每日一句等）最多 3 行省略，
    // 不溢出固定高度、不竖排
    fun capText(v: View) {
        if (v is TextView) {
            v.ellipsize = android.text.TextUtils.TruncateAt.END
            if (v.maxLines < 0) v.maxLines = 3
        } else if (v is android.view.ViewGroup)
            for (i in 0 until v.childCount) capText(v.getChildAt(i))
    }
    capText(inner)
    box.addView(inner)
    // 内容超高兜底：真机字体度量比估算高时（如组件库 4×2 时钟
    // 第三/四行被底边裁掉），整组等比缩到刚好容纳，不裁字。
    // 只在实测内容高于框时缩，正常规格比例恒为 1 不受影响。
    var fittingPreview = false
    box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (!fittingPreview && box.width > 0 && box.height > 0 &&
            inner.width > 0) {
            fittingPreview = true
            inner.measure(
                View.MeasureSpec.makeMeasureSpec(
                    inner.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(
                    0, View.MeasureSpec.UNSPECIFIED))
            val desiredH = inner.measuredHeight
            // 恢复精确尺寸测量，别让父容器按内容高重新排版
            inner.measure(
                View.MeasureSpec.makeMeasureSpec(
                    box.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(
                    box.height, View.MeasureSpec.EXACTLY))
            val ratio = if (desiredH > box.height)
                (box.height.toFloat() / desiredH).coerceAtLeast(0.5f)
                else 1f
            if (kotlin.math.abs(inner.scaleX - ratio) > 0.001f) {
                inner.pivotX = inner.width / 2f
                inner.pivotY = inner.height / 2f
                inner.scaleX = ratio; inner.scaleY = ratio
            }
            fittingPreview = false
        }
    }
    if (onTap != null && w.id in setOf("ocean", "sticker",
            "quote", "photo")) {
        box.isClickable = true
        box.contentDescription = "点预览试一下桌面点按效果"
        box.setOnClickListener {
            advancePreviewTap(w, instanceId); onTap() } }
    if (w.id in setOf("earphone", "badge",
            "salary", "ocean", "sticker") &&
        actualWdp >= 210 && actualH >= 130) {
        box.addView(ImageView(this).apply {
            setImageResource(R.drawable.mascot)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56),
                Gravity.END or Gravity.CENTER_VERTICAL)
                .apply { rightMargin = dp(14) } }) }
    previewSheen(box, actualWdp0, actualH, cornerDp); rounded(box, cornerDp)
    return box
}


/** 表盘预览的指针表盘：刻度+时分秒针，和桌面 AnalogClock 一致的样子。 */
class AnalogDialView(ctx: android.content.Context, private val fg: Int,
                     private val dial: String = "ocean") :
    View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val r = minOf(cx, cy) - width * 0.03f
        val (dialBg, dialFg, dialAccent) = dialColors(dial)
        // 表盘底 + 1-12 数字（与桌面位图同一套，不再刻度线）
        paint.style = Paint.Style.FILL; paint.color = dialBg; paint.alpha = 255
        c.drawCircle(cx, cy, r, paint)
        paint.color = dialFg; paint.alpha = 70
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width * 0.012f
        c.drawCircle(cx, cy, r * 0.97f, paint)
        paint.alpha = 255; paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = width * 0.115f
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        val fm = paint.fontMetrics
        for (n in 1..12) {
            val a = n * Math.PI / 6
            c.drawText("$n",
                cx + (r * 0.78f * kotlin.math.sin(a)).toFloat(),
                cy - (r * 0.78f * kotlin.math.cos(a)).toFloat() -
                    (fm.ascent + fm.descent) / 2f, paint) }
        paint.style = Paint.Style.STROKE
        val now = Calendar.getInstance()
        val sec = now.get(Calendar.SECOND)
        val min = now.get(Calendar.MINUTE) + sec / 60f
        val hour = now.get(Calendar.HOUR) % 12 + min / 60f
        fun hand(angle: Double, len: Float, wdt: Float, alpha: Int) {
            paint.alpha = alpha; paint.strokeWidth = width * wdt
            c.drawLine(cx, cy,
                cx + (len * kotlin.math.sin(angle)).toFloat(),
                cy - (len * kotlin.math.cos(angle)).toFloat(), paint)
        }
        paint.color = dialFg
        hand(hour * Math.PI / 6, r * 0.48f, 0.038f, 255)
        hand(min * Math.PI / 30, r * 0.68f, 0.026f, 255)
        paint.color = dialAccent
        hand(sec * Math.PI / 30, r * 0.84f, 0.014f, 255)
        paint.style = Paint.Style.FILL; paint.alpha = 255
        c.drawCircle(cx, cy, width * 0.035f, paint)
        paint.style = Paint.Style.STROKE
    }
}

/** 鲸鱼宠物预览：与桌面同一套三层素材和状态判定，透明底不套底板；
 *  详情/配置页里点鲸鱼有摸一摸反应帧（只动预览，不写数据）。 */
internal fun MainActivity.whalePreview(instanceId: Int, heightDp: Int,
    aspect: Float, actualH: Int, onTap: (() -> Unit)?,
    targetW: Int = 0, targetH: Int = 0): FrameLayout {
    val st = withWidgetInstance(instanceId) { whaleState(this) }
    val box = AspectFrameLayout(this).apply {
        this.aspect = aspect; maxHeightPx = dp(heightDp)
        clipChildren = true; clipToPadding = true
        contentDescription = st.desc
        layoutParams = LinearLayout.LayoutParams(
            if (targetW > 0) dp(targetW) else -1,
            if (targetH > 0) dp(targetH)
            else if (aspect > 0f) -2 else dp(heightDp))
            .apply { gravity = Gravity.CENTER_HORIZONTAL } }
    val scale = (actualH / 150f).coerceIn(0.45f, 1.5f)
    val body = ImageView(this).apply {
        setImageResource(whaleFaceRes(st.face))
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    val spout = ImageView(this).apply {
        setImageResource(whaleSpoutRes(st.spout))
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    val stage = FrameLayout(this).apply {
        layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        addView(ImageView(this@whalePreview).apply {
            setImageResource(R.drawable.whale_shadow)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(-1, -1) })
        addView(body); addView(spout) }
    val showCup = st.metric == "water" && st.face != "nodata"
    // 文字宽度随预览缩放（之前固定 78dp 不随字号放大，
    // 「已喝 11/8 杯」被截成「已喝 11…」）；固定宽度让
    // fitSingleLine 能量宽缩字号，单行不省略
    val textW = (if (showCup) 90 else 124) * scale
    // 胶囊全部尺寸随预览缩放：旧版 +1 杯容器固定 48dp 不缩放，
    // 组件库 78dp 宽预览里胶囊总宽超框、按钮被裁
    val bottomH = (40 * scale).toInt().coerceAtLeast(18)
    val text = label(st.text, 12f * scale, Color.WHITE).apply {
        gravity = Gravity.CENTER
        maxWidth = dp(textW.toInt())
        setPadding(dp((7 * scale).toInt()), 0,
            dp(((if (showCup) 2 else 7) * scale).toInt()), 0)
        layoutParams = LinearLayout.LayoutParams(dp(textW.toInt()), dp(bottomH))
        fitSingleLine(this, 8f * scale) }
    // 与桌面一致：文案与 +1 杯同放居中的深色半透明胶囊，白字；
    // +1 杯本体 30dp 浅蓝小按钮，外层透明容器保持 40dp 点击区。
    // 无按钮时胶囊只包文字、居中。
    val bottom = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp((3 * scale).toInt()), 0, dp((3 * scale).toInt()), 0)
        background = GradientDrawable().apply {
            cornerRadius = dp(bottomH / 2).toFloat()
            setColor(Color.parseColor("#9E0F172A"))
            setStroke(dp(1), Color.parseColor("#33FFFFFF")) }
        layoutParams = LinearLayout.LayoutParams(-2, dp(bottomH))
            .apply { gravity = Gravity.CENTER_HORIZONTAL }
        addView(text)
        if (showCup) addView(FrameLayout(this@whalePreview).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp((48 * scale).toInt()), dp(bottomH))
            contentDescription = "记录一杯水"
            addView(label("+1 杯", 11f * scale,
                Color.parseColor("#0F2A4A"), true).apply {
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    cornerRadius = dp((15 * scale).toInt()).toFloat()
                    setColor(Color.parseColor("#93C5FD")) }
                layoutParams = FrameLayout.LayoutParams(
                    dp((48 * scale).toInt()), dp((30 * scale).toInt()))
                    .apply { gravity = Gravity.CENTER } }) }) }
    box.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(2), dp(2), dp(2), dp(4))
        layoutParams = FrameLayout.LayoutParams(-1, -1)
        addView(stage); addView(bottom) })
    if (onTap != null && st.face != "nodata") {
        var reacting = false
        stage.isClickable = true
        stage.contentDescription = st.desc
        stage.setOnClickListener {
            if (reacting) return@setOnClickListener
            reacting = true
            body.setImageResource(R.drawable.whale_happy)
            spout.setImageResource(
                whaleSpoutRes((st.spout + 1).coerceAtMost(3)))
            // 文字始终显示真实数据，不再临时换「嘿嘿」
            stage.postDelayed({
                body.setImageResource(whaleFaceRes(st.face))
                spout.setImageResource(whaleSpoutRes(st.spout))
                reacting = false
            }, 1500L) } }
    return box
}

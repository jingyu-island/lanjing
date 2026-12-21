package cn.widgetisland.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

// ---------- 真步数（TYPE_STEP_COUNTER，可选授权） ----------
fun stepsPermissionGranted(c: Context): Boolean =
    Build.VERSION.SDK_INT < 29 || c.checkSelfPermission(
        Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

fun stepsSensorAvailable(c: Context): Boolean = try {
    (c.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
        .getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
} catch (e: Throwable) { false }

private fun todayKey(): String =
    SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(java.util.Date())

/** 今日步数缓存；-1 表示还没有真实读数。 */
fun todaySteps(c: Context): Int {
    val p = rawPrefs(c)
    return if (p.getString("step_day", "") == todayKey())
        p.getInt("step_today", -1) else -1
}

@Volatile private var stepsReading = false
@Volatile private var stepsLastReadAt = 0L

/**
 * 一次性读取步数传感器。TYPE_STEP_COUNTER 是开机以来累计值，
 * 硬件持续计数，所以不用常驻监听：读到累计值后减去今日基准。
 *
 * 死循环修复：以前组件 build() 每次都调本函数，读完又 push() 触发
 * build() 再读……无限循环。现在三重刹车：读取中不重入、30 秒内
 * 不重复读（force 除外）、读数没变不 push。
 *
 * 重启不丢：传感器累计值重启清零。若同一天发现累计值比基准小，
 * 说明重启过，用「当前累计 - 重启前已存的今日步数」重建基准
 * （基准可以为负），今日步数接着累加而不是归零。
 */
fun readStepsOnce(c: Context, force: Boolean = false,
                  onDone: ((Int) -> Unit)? = null) {
    val nowMs = System.currentTimeMillis()
    if (stepsReading || (!force && nowMs - stepsLastReadAt < 30_000L)) {
        onDone?.invoke(todaySteps(c)); return
    }
    if (!stepsPermissionGranted(c)) { onDone?.invoke(-1); return }
    val sm = try {
        c.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    } catch (e: Throwable) { onDone?.invoke(-1); return }
    val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    if (sensor == null) { onDone?.invoke(-1); return }
    stepsReading = true; stepsLastReadAt = nowMs
    // 记住调用方实例作用域：异步回调里 clear 后要恢复，onDone 在原作用域执行
    val callerId = WidgetInstance.current()
    val app = c.applicationContext
    val handler = Handler(Looper.getMainLooper())
    var done = false
    fun finish(value: Int) {
        stepsReading = false
        WidgetInstance.set(callerId)
        onDone?.invoke(value)
    }
    val listener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            if (done) return; done = true
            try { sm.unregisterListener(this) } catch (t: Throwable) { }
            val total = e.values.firstOrNull()?.toLong() ?: -1L
            var changed = false
            val today = if (total < 0) -1 else {
                val p = rawPrefs(app); val day = todayKey()
                val sameDay = p.getString("step_day", "") == day
                val savedToday = if (sameDay) p.getInt("step_today", -1) else -1
                var base = p.getLong("step_base", Long.MIN_VALUE)
                val lastTotal = p.getLong("step_last_total", -1L)
                when {
                    // 同一天但累计倒退（比基准或上次累计小）= 重启过：
                    // 累计从 0 重新数，基准取负的已存今日步数，
                    // 这样今日 = 已存 + 重启后已走，不吞重启后的步数
                    sameDay && base != Long.MIN_VALUE &&
                        (total < base || total < lastTotal) ->
                        base = -savedToday.coerceAtLeast(0).toLong()
                    // 新的一天：以昨天最后累计近似午夜值；若也倒退说明
                    // 夜间重启过，只能从现在起算（重启前的步数无从得知）
                    !sameDay ->
                        base = if (lastTotal in 0..total) lastTotal else total
                    // 同一天但基准丢了：用已存今日步数反推，没有就从现在起算
                    base == Long.MIN_VALUE ->
                        base = total - savedToday.coerceAtLeast(0)
                }
                val t = (total - base).toInt().coerceAtLeast(0)
                changed = t != savedToday || !sameDay
                // commit 落盘：重启/杀进程后基准和今日步数都还在
                p.edit().putString("step_day", day).putLong("step_base", base)
                    .putLong("step_last_total", total).putInt("step_today", t)
                    .commit()
                t
            }
            // 步数是全局数据：临时清作用域刷全部步数组件，withWidgetInstance 自动恢复
            if (today >= 0 && changed) try {
                withWidgetInstance(
                    android.appwidget.AppWidgetManager.INVALID_APPWIDGET_ID) {
                    StepsWidget().push(app); PetWidget().push(app) }
            } catch (t: Throwable) { }
            finish(today)
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) { }
    }
    try {
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
        handler.postDelayed({
            if (!done) { done = true
                try { sm.unregisterListener(listener) } catch (t: Throwable) { }
                finish(todaySteps(app)) }
        }, 4000)
    } catch (e: Throwable) {
        CrashGuard.log(app, "readSteps", e); finish(-1)
    }
}

// ---------- 音乐媒体会话（可选通知使用权） ----------
/** 空实现：只为让系统允许读取活跃媒体会话，不读通知内容。 */
class MediaAccessService : NotificationListenerService()

fun mediaAccessGranted(c: Context): Boolean = try {
    val flat = android.provider.Settings.Secure.getString(
        c.contentResolver, "enabled_notification_listeners") ?: ""
    flat.split(":").any {
        it.startsWith(c.packageName + "/") &&
            it.contains("MediaAccessService") }
} catch (e: Throwable) { false }

data class NowPlaying(val title: String, val artist: String,
                      val playing: Boolean, val appPkg: String,
                      val progressPct: Int = -1, // -1=拿不到真实进度，不编假数
                      val art: Bitmap? = null) // 媒体会话封面，拿不到为 null

private fun activeController(c: Context): MediaController? {
    if (!mediaAccessGranted(c)) return null
    return try {
        val msm = c.getSystemService(Context.MEDIA_SESSION_SERVICE)
            as MediaSessionManager
        val sessions = msm.getActiveSessions(
            ComponentName(c, MediaAccessService::class.java))
        sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: sessions.firstOrNull()
    } catch (e: Throwable) { CrashGuard.log(c, "mediaSession", e); null }
}

fun nowPlaying(c: Context): NowPlaying? {
    val ctl = activeController(c) ?: return null
    return try {
        val md = ctl.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) null else NowPlaying(
            title,
            md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: "",
            ctl.playbackState?.state == PlaybackState.STATE_PLAYING,
            ctl.packageName ?: "",
            run {
                val dur = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                val pos = ctl.playbackState?.position ?: -1L
                if (dur > 0 && pos >= 0) (pos * 100 / dur).toInt().coerceIn(0, 100)
                else -1
            },
            try {
                md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            } catch (e: Throwable) { null })
    } catch (e: Throwable) { null }
}

/** 控制系统媒体会话；成功返回 true。action: toggle/next/prev */
fun mediaControl(c: Context, action: String): Boolean {
    val ctl = activeController(c) ?: return false
    return try {
        val tc = ctl.transportControls
        when (action) {
            "next" -> tc.skipToNext()
            "prev" -> tc.skipToPrevious()
            else -> if (ctl.playbackState?.state == PlaybackState.STATE_PLAYING)
                tc.pause() else tc.play()
        }
        // 给播放器一点时间切歌再刷新组件（带上是哪个实例被点的）
        val id = WidgetInstance.current()
        Handler(Looper.getMainLooper()).postDelayed({
            try { withWidgetInstance(id) { MusicWidget().push(c) } }
            catch (t: Throwable) { } }, 600)
        true
    } catch (e: Throwable) { CrashGuard.log(c, "mediaControl", e); false }
}

// ---------- 简单抠图（边缘洪泛去背景） ----------
fun mattedFile(c: Context): File = File(c.filesDir, "matted.png")
fun useMatted(c: Context): Boolean =
    prefs(c).getBoolean("photo_use_matted", false) &&
        mattedFile(c).isFile && mattedFile(c).length() > 0

/**
 * 简单背景移除：以四角颜色为背景参考，从边缘洪泛，
 * 与背景色接近的连通区域变透明，边界做一圈半透明羽化。
 * 适合纯色/简单背景照片；复杂背景效果有限（已在 UI 说明）。
 */
fun removeBackground(src: Bitmap, tolerance: Int = 42): Bitmap {
    val maxDim = 720
    val scale = minOf(1f, maxDim.toFloat() / maxOf(src.width, src.height))
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(src,
        (src.width * scale).toInt().coerceAtLeast(1),
        (src.height * scale).toInt().coerceAtLeast(1), true) else src
    val w = bmp.width; val h = bmp.height
    val px = IntArray(w * h); bmp.getPixels(px, 0, w, 0, 0, w, h)
    val corners = intArrayOf(px[0], px[w - 1], px[(h - 1) * w], px[w * h - 1])
    fun isBg(p: Int): Boolean = corners.any { ref ->
        abs(Color.red(p) - Color.red(ref)) +
            abs(Color.green(p) - Color.green(ref)) +
            abs(Color.blue(p) - Color.blue(ref)) <= tolerance * 3 }
    val bg = BooleanArray(w * h)
    val queue = ArrayDeque<Int>()
    fun seed(i: Int) { if (!bg[i] && isBg(px[i])) { bg[i] = true; queue.add(i) } }
    for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
    for (y in 0 until h) { seed(y * w); seed(y * w + w - 1) }
    while (queue.isNotEmpty()) {
        val i = queue.removeFirst(); val x = i % w; val y = i / w
        if (x > 0) seed(i - 1); if (x < w - 1) seed(i + 1)
        if (y > 0) seed(i - w); if (y < h - 1) seed(i + w)
    }
    val out = IntArray(w * h)
    for (i in 0 until w * h) {
        out[i] = if (bg[i]) Color.TRANSPARENT else px[i]
    }
    // 羽化：与透明区相邻的前景像素降到半透明
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        if (bg[i]) continue
        val nearBg = (x > 0 && bg[i - 1]) || (x < w - 1 && bg[i + 1]) ||
            (y > 0 && bg[i - w]) || (y < h - 1 && bg[i + w])
        if (nearBg) out[i] = Color.argb(160, Color.red(px[i]),
            Color.green(px[i]), Color.blue(px[i]))
    }
    return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
}

// ---------- 组件字体真生效：文字渲染成图 ----------
private val fontCache = HashMap<String, Typeface>()
/** 内置 OFL 开源字体（assets/fonts）：霞鹜文楷/思源宋体/马善政/站酷快乐/芝芒行书。 */
fun bundledTypeface(c: Context, fam: String): Typeface? {
    val file = when (fam) {
        "wenkai" -> "fonts/lxgw-wenkai-lite.ttf"
        "notoserif", "serif" -> "fonts/noto-serif-sc.ttf"
        "mashan", "cursive" -> "fonts/ma-shan-zheng.ttf"
        "zcool" -> "fonts/zcool-kuaile.ttf"
        "zhimang" -> "fonts/zhi-mang-xing.ttf"
        else -> return null }
    return fontCache.getOrPut(file) {
        try { Typeface.createFromAsset(c.assets, file) }
        catch (e: Throwable) { CrashGuard.log(c, "font", e); Typeface.DEFAULT } }
}
// Typeface.create 每次 label() 都调用很贵（页面上百个 TextView），按字体+粗细缓存
private val typefaceCache = HashMap<String, Typeface>()
fun widgetTypeface(c: Context, bold: Boolean = true): Typeface {
    val fam = prefs(c).getString("font_family", "sans") ?: "sans"
    return typefaceCache.getOrPut("$fam|$bold") {
        bundledTypeface(c, fam)?.let {
            if (bold) Typeface.create(it, Typeface.BOLD) else it }
            ?: Typeface.create(when (fam) {
                "mono" -> "monospace"
                "condensed" -> "sans-serif-condensed"
                "light" -> "sans-serif-light"
                else -> "sans-serif" },
                if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
}
fun fontIsCustom(c: Context): Boolean =
    (prefs(c).getString("font_family", "sans") ?: "sans") != "sans"

/** 把文字按所选字体渲染为透明底位图，供 RemoteViews ImageView 显示。
 *  famOverride 给自带字体的组件用。 */
fun renderTextBitmap(c: Context, text: String, sizePx: Float,
                     color: Int, bold: Boolean = true,
                     famOverride: String? = null): Bitmap? {
    if (text.isBlank()) return null
    return try {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = famOverride?.let { fam ->
                bundledTypeface(c, fam)?.let {
                    if (bold) Typeface.create(it, Typeface.BOLD) else it }
                    ?: Typeface.create(
                        if (fam == "mono") "monospace" else "sans-serif",
                        if (bold) Typeface.BOLD else Typeface.NORMAL)
            } ?: widgetTypeface(c, bold)
            textSize = sizePx; this.color = color }
        // 艺术字体左右轴承常超出 measureText：按真实墨迹边界
        // getTextBounds 定宽高并留 padding，不再硬截到 1600 裁字；
        // 太长就等比缩字号塞进上限，整串都在。
        val bounds = android.graphics.Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val pad = (sizePx * 0.14f).coerceAtLeast(4f)
        var scale = 1f
        val rawW = bounds.width() + pad * 2
        if (rawW > 1600f) scale = 1600f / rawW
        if (scale < 1f) {
            paint.textSize = sizePx * scale
            paint.getTextBounds(text, 0, text.length, bounds)
        }
        val p2 = pad * scale
        val w = (bounds.width() + p2 * 2).toInt().coerceIn(1, 1600)
        val fm = paint.fontMetrics
        val inkH = maxOf(bounds.height().toFloat(),
            fm.descent - fm.ascent)
        val h = (inkH + p2 * 2).toInt().coerceIn(1, 600)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(text, p2 - bounds.left,
            p2 - bounds.top, paint)
        bmp
    } catch (e: Throwable) { CrashGuard.log(c, "renderText", e); null }
}

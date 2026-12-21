package cn.widgetisland.app

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.View
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.graphics.drawable.GradientDrawable
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ============================================================
// 真毛玻璃：先拿到背景图（壁纸/自选图/预览背景），裁切后
// 真模糊（降采样 + 三遍盒式模糊 + 提饱和），再叠半透明色罩、
// 高光描边。不是半透明渐变冒充。
// 桌面组件拿不到自己在桌面上的位置，壁纸只能居中裁切近似；
// 系统不给读壁纸时回落到用户选的预览背景图，再不行用调色盘
// 生成的彩色场景图模糊，至少是真模糊的像素而不是一块纯色。
// ============================================================

/** 三遍盒式模糊（滑动窗口，边缘钳制）。radius 为原图尺度像素。 */
fun blurredBitmap(src: Bitmap, radiusPx: Float = 36f): Bitmap {
    if (src.width < 2 || src.height < 2) return src
    // 先降采样：模糊本来就丢细节，小图上算快得多，放大时双线性再柔一层
    val scale = min(1f, 220f / max(src.width, src.height))
    val w = max(2, (src.width * scale).roundToInt())
    val h = max(2, (src.height * scale).roundToInt())
    val small = Bitmap.createScaledBitmap(src, w, h, true)
    var px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    if (small !== src) small.recycle()
    val r = max(1, (radiusPx * scale).roundToInt())
    repeat(3) {
        px = boxBlurPass(px, w, h, r, horizontal = true)
        px = boxBlurPass(px, w, h, r, horizontal = false)
    }
    val blurred = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    // 放大回原尺寸并提饱和：毛玻璃的通透感来自饱和不掉
    val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix().apply { setSaturation(1.28f) }) }
    Canvas(out).drawBitmap(blurred, null,
        Rect(0, 0, src.width, src.height), paint)
    blurred.recycle()
    return out
}

private fun boxBlurPass(px: IntArray, w: Int, h: Int, r: Int,
                        horizontal: Boolean): IntArray {
    val out = IntArray(px.size)
    val n = 2 * r + 1
    if (horizontal) {
        for (y in 0 until h) {
            val row = y * w
            var a = 0; var rr = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val p = px[row + i.coerceIn(0, w - 1)]
                a += Color.alpha(p); rr += Color.red(p)
                g += Color.green(p); b += Color.blue(p) }
            for (x in 0 until w) {
                out[row + x] = Color.argb(a / n, rr / n, g / n, b / n)
                val pOut = px[row + (x - r).coerceIn(0, w - 1)]
                val pIn = px[row + (x + r + 1).coerceIn(0, w - 1)]
                a += Color.alpha(pIn) - Color.alpha(pOut)
                rr += Color.red(pIn) - Color.red(pOut)
                g += Color.green(pIn) - Color.green(pOut)
                b += Color.blue(pIn) - Color.blue(pOut) }
        }
    } else {
        for (x in 0 until w) {
            var a = 0; var rr = 0; var g = 0; var b = 0
            for (i in -r..r) {
                val p = px[i.coerceIn(0, h - 1) * w + x]
                a += Color.alpha(p); rr += Color.red(p)
                g += Color.green(p); b += Color.blue(p) }
            for (y in 0 until h) {
                out[y * w + x] = Color.argb(a / n, rr / n, g / n, b / n)
                val pOut = px[(y - r).coerceIn(0, h - 1) * w + x]
                val pIn = px[(y + r + 1).coerceIn(0, h - 1) * w + x]
                a += Color.alpha(pIn) - Color.alpha(pOut)
                rr += Color.red(pIn) - Color.red(pOut)
                g += Color.green(pIn) - Color.green(pOut)
                b += Color.blue(pIn) - Color.blue(pOut) }
        }
    }
    return out
}

/** 居中裁切到目标宽高比（不拉伸变形）。 */
fun centerCrop(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
    val srcRatio = src.width.toFloat() / src.height
    val dstRatio = targetW.toFloat() / targetH
    val cropW: Int; val cropH: Int
    if (srcRatio > dstRatio) {
        cropH = src.height; cropW = (src.height * dstRatio).roundToInt()
    } else {
        cropW = src.width; cropH = (src.width / dstRatio).roundToInt() }
    val x = (src.width - cropW) / 2; val y = (src.height - cropH) / 2
    val cropped = Bitmap.createBitmap(src, x, y, cropW, cropH)
    val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
    if (cropped !== src && cropped !== scaled) cropped.recycle()
    return scaled
}

/** 相框毛玻璃无图时的彩色场景：调色盘渐变 + 几团邻近色光晕。 */
fun glassSceneBitmap(c1: Int, c2: Int, width: Int = 480,
                     height: Int = 360): Bitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val base = Paint().apply {
        shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(),
            c1, c2, Shader.TileMode.CLAMP) }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), base)
    val h1 = hsvOf(c1)[0]
    val blobs = listOf(
        Triple(0.18f, 0.22f, colorOf(h1 + 70f, 0.65f, 0.95f)),
        Triple(0.85f, 0.30f, colorOf(h1 - 55f, 0.60f, 0.92f)),
        Triple(0.62f, 0.88f, colorOf(h1 + 150f, 0.55f, 0.88f)),
        Triple(0.08f, 0.82f, colorOf(h1 + 210f, 0.50f, 0.90f)))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    blobs.forEach { (fx, fy, color) ->
        val cx = fx * width; val cy = fy * height
        val rad = max(width, height) * 0.42f
        paint.shader = android.graphics.RadialGradient(cx, cy, rad,
            Color.argb(200, Color.red(color), Color.green(color),
                Color.blue(color)),
            Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, rad, paint) }
    return bmp
}

// 相框毛玻璃成品缓存：预览反复重建不重算模糊，key 带文件修改时间。
private val frostCache = LinkedHashMap<String, Bitmap>()
private fun frostCached(key: String, make: () -> Bitmap): Bitmap {
    synchronized(frostCache) {
        frostCache[key]?.let { return it }
        val bmp = make()
        frostCache[key] = bmp
        while (frostCache.size > 6) {
            val eldest = frostCache.keys.first()
            if (eldest == key) break
            frostCache.remove(eldest) }
        return bmp } }

/**
 * 相框「毛玻璃」模板成品：同一张照片整图强模糊铺满整框，
 * 清晰原图缩小到约六成居中浮在上面（白边 + 投影），
 * 四周大面积看到的是糊掉的照片本身，不是半透明色块，
 * 也不是只剩一圈细边的弱效果。桌面相框与预览共用。
 */
fun frostedFrameBitmap(source: Bitmap, cornerDp: Int,
    widthDp: Int = 160, heightDp: Int = 160): Bitmap {
    // 按实际占格宽高比生成：旧版固定 640×480，桌面 centerCrop
    // 裁掉圆角、预览 FIT_XY 拉伸，两边边框对不上
    val pxPerDp = min(3f, 720f / max(widthDp, heightDp).coerceAtLeast(40))
        .coerceAtLeast(1f)
    val w = (widthDp.coerceAtLeast(40) * pxPerDp).toInt().coerceAtLeast(80)
    val h = (heightDp.coerceAtLeast(40) * pxPerDp).toInt().coerceAtLeast(80)
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val outer = RectF(0f, 0f, w.toFloat(), h.toFloat())
    val outerPath = android.graphics.Path().apply {
        addRoundRect(outer, cornerDp * pxPerDp, cornerDp * pxPerDp,
            android.graphics.Path.Direction.CW) }
    canvas.clipPath(outerPath)
    // 底层：整图居中裁切强模糊铺满（半径比普通毛玻璃再大一档，
    // 糊到只剩色彩流动，中心清晰图才跳得出来）
    val cropped = centerCrop(source, w, h)
    val blurred = blurredBitmap(cropped, max(w, h) * 0.13f)
    if (cropped !== source) cropped.recycle()
    canvas.drawBitmap(blurred, 0f, 0f, null); blurred.recycle()
    // 色罩上浅下深 + 四周压暗：底部说明胶囊可读，中心更聚焦
    canvas.drawRect(outer, Paint().apply {
        shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
            Color.argb(28, 255, 255, 255), Color.argb(84, 10, 24, 44),
            Shader.TileMode.CLAMP) })
    canvas.drawRect(outer, Paint().apply {
        shader = android.graphics.RadialGradient(
            w / 2f, h * 0.44f, max(w, h) * 0.72f,
            Color.TRANSPARENT, Color.argb(72, 6, 16, 32),
            Shader.TileMode.CLAMP) })
    // 清晰图缩小居中：宽约 64%、高约 62%，底部留说明胶囊位
    val insetW = w * 0.64f; val insetH = h * 0.62f
    val inset = RectF((w - insetW) / 2f, h * 0.11f,
        (w + insetW) / 2f, h * 0.11f + insetH)
    // 投影：多层半透明圆角矩形向下扩散，手绘不依赖 shadowLayer
    for (i in 10 downTo 1) {
        val grow = i * 2.2f
        canvas.drawRoundRect(
            RectF(inset.left - grow, inset.top - grow * 0.4f + i * 1.6f,
                inset.right + grow, inset.bottom + grow + i * 1.6f),
            30f + grow, 30f + grow,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(9, 4, 12, 26) }) }
    val innerPath = android.graphics.Path().apply {
        addRoundRect(inset, 28f, 28f, android.graphics.Path.Direction.CW) }
    canvas.save(); canvas.clipPath(innerPath)
    val sharp = centerCrop(source, inset.width().toInt(),
        inset.height().toInt())
    canvas.drawBitmap(sharp, inset.left, inset.top, null)
    if (sharp !== source) sharp.recycle()
    // 清晰图顶部高光，玻璃面反光
    canvas.drawRect(inset, Paint().apply {
        shader = LinearGradient(0f, inset.top, 0f, inset.top + inset.height() * 0.4f,
            Color.argb(26, 255, 255, 255), Color.TRANSPARENT,
            Shader.TileMode.CLAMP) })
    canvas.restore()
    // 白边相纸感 + 外框描边
    canvas.drawRoundRect(inset, 28f, 28f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 7f
            color = Color.argb(235, 255, 255, 255) })
    val borderPx = (widgetBorderDp(widthDp, heightDp) * pxPerDp)
        .coerceAtLeast(1f)
    canvas.drawRoundRect(RectF(borderPx / 2f, borderPx / 2f,
        w - borderPx / 2f, h - borderPx / 2f),
        cornerDp * pxPerDp, cornerDp * pxPerDp,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = borderPx
            color = Color.argb(170, 255, 255, 255) })
    return out
}

/** 相框毛玻璃（自选图文件版，带缓存，预览反复重建不重算模糊）。 */
fun frostedFrameFileBitmap(c: Context, file: File, cornerDp: Int,
    widthDp: Int = 160, heightDp: Int = 160): Bitmap {
    val key = "frame|${file.absolutePath}|${file.lastModified()}|$cornerDp|$widthDp|$heightDp"
    return frostCached(key) {
        val source = decodeSampled(file, 720)
            ?: glassSceneBitmap(paletteC1(c), paletteC2(c))
        frostedFrameBitmap(source, cornerDp, widthDp, heightDp) }
}

// ---------- App 内真背景模糊（底栏/回顶部钮/Dock 共用） ----------
// 毛玻璃色罩：只负责半透明染色 + 高光描边，模糊本体在它下面的
// 背景采样层（底栏/回顶部钮）。
// 单独用它就是半透明，不是毛玻璃，别再拿它冒充。
internal fun MainActivity.glass(r: Int, bands: Boolean = true): LiquidGlassDrawable =
    // 液态玻璃罩：只约 30~42% 不透明，采样虚化必须透出来；
    // 旧版 55~65% 白罩再叠镜面带/sheen，浅色背景下直接糊成
    // 纯白不透明胶囊，看不出透明折射（用户实机指出）。
    // 文字可读靠图标/文字本身对比 + 药丸，不靠厚白罩。
    if (isDark()) LiquidGlassDrawable(dp(r).toFloat(),
        Color.parseColor("#8C3A3A3C"), Color.parseColor("#73262628"),
        rimTopAlpha = 190, rimBottomAlpha = 90, sheenAlpha = 30,
        dark = true, bands = bands)
    else LiquidGlassDrawable(dp(r).toFloat(),
        Color.parseColor("#4DFFFFFF"), Color.parseColor("#6BFFFFFF"),
        rimTopAlpha = 255, rimBottomAlpha = 170, sheenAlpha = 34,
        bands = bands)

/**
 * 真背景模糊采样：把 source 里 target 身后那块区域降采样画出来。
 * API31+ 交给 RenderEffect 在 GPU 上模糊，低版本用盒式模糊位图。
 * 返回的图铺回 backdrop 后，看到的就是身后内容被糊掉的样子。
 */
internal fun MainActivity.captureBackdrop(source: View, target: View): Bitmap? {
    if (source.width <= 0 || target.width <= 0 || target.height <= 0)
        return null
    val sLoc = IntArray(2); val tLoc = IntArray(2)
    source.getLocationOnScreen(sLoc); target.getLocationOnScreen(tLoc)
    val scale = 0.3f
    val w = (target.width * scale).toInt().coerceAtLeast(2)
    val h = (target.height * scale).toInt().coerceAtLeast(2)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    // 先裁到采样区再画：不裁会把整页视图树在主线程重画一遍，
    // 滚动/切页时就是掉帧来源；裁完只画胶囊身后那一条。
    canvas.clipRect(0, 0, w, h)
    canvas.drawColor(paper)
    canvas.scale(scale, scale)
    canvas.translate(-(tLoc[0] - sLoc[0]).toFloat(),
        -(tLoc[1] - sLoc[1]).toFloat())
    source.draw(canvas)
    return bmp
}
/** 采样哈希：没变就不换图。setImageBitmap 会 requestLayout，
 *  全局布局监听又触发采样，不拦会自己跟自己循环采样耗性能。 */
private fun backdropHash(snapshot: Bitmap): Int {
    var hash = snapshot.width * 31 + snapshot.height
    val step = max(1, snapshot.width / 24)
    var y = 0
    while (y < snapshot.height) {
        var x = 0
        while (x < snapshot.width) {
            hash = hash * 31 + snapshot.getPixel(x, y); x += step }
        y += max(1, snapshot.height / 6) }
    return hash
}

/** 纯计算段（模糊+裁圆角+边缘放大）：不碰 View，可在后台线程跑。
 *  底栏采样走这里异步算，页面滑动不等玻璃模糊算完。 */
private fun computeBackdropBitmap(snapshot: Bitmap, cornerPx: Float,
    blurPx: Float, backdropHeight: Int): Bitmap {
    // 采样图本身裁圆角：不只靠 clipToOutline，圆角外不留方角色块。
    // 底栏 blurDp=12：身后若是桌面预览 Dock 这类带横边的画面，
    // 6dp 模糊溶不掉横边，会在胶囊图标下部横穿一条浅白条
    // （逐层开关验证：只在采样层，玻璃罩/药丸/波浪/底衬都不是）；
    // 加大模糊把横边溶进虚化，胶囊仍透得出颜色。
    val blurred = blurredBitmap(snapshot, blurPx)
    val clipped = Bitmap.createBitmap(blurred.width, blurred.height,
        Bitmap.Config.ARGB_8888)
    val cc = Canvas(clipped)
    val rr = if (backdropHeight > 0)
        cornerPx * blurred.height / backdropHeight
        else cornerPx * 0.3f
    cc.clipPath(Path().apply { addRoundRect(
        RectF(0f, 0f, blurred.width.toFloat(), blurred.height.toFloat()),
        rr, rr, Path.Direction.CW) })
    cc.drawBitmap(blurred, 0f, 0f, null)
    // 边缘折射近似：同一采样放大一圈半透明叠回，边缘处内容
    // 像被玻璃弯折放大（中心仍以正常采样为主，不糊字）。
    // 安卓无真光学折射，这是采样层能做的最近似。
    val ex = blurred.width * 0.055f; val ey = blurred.height * 0.22f
    cc.drawBitmap(blurred, null, RectF(-ex, -ey,
        blurred.width + ex, blurred.height + ey),
        Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 96 })
    if (blurred !== clipped) blurred.recycle()
    snapshot.recycle()
    return clipped
}

/** 把算好的采样图铺上采样层（主线程，只做换图）。 */
private fun MainActivity.installBackdropBitmap(backdrop: ImageView,
    clipped: Bitmap, hash: Int, cornerDp: Int) {
    backdrop.scaleType = ImageView.ScaleType.FIT_XY
    // 只用盒式预模糊：此前再叠 RenderEffect 双重模糊，模糊会外溢出
    // 圆角、在底栏上方多出一层光晕（毛玻璃皮肤下最明显）。
    backdrop.setRenderEffect(null)
    backdrop.tag = hash
    rounded(backdrop, cornerDp)
    // 提饱和 1.35：罩层已降到约三成，彩色内容透过胶囊
    // 仍要认得出颜色；1.65 那档会糊成色块像贴图，不用。
    backdrop.colorFilter = ColorMatrixColorFilter(
        ColorMatrix().apply { setSaturation(1.35f) })
    val old = (backdrop.drawable as? BitmapDrawable)?.bitmap
    backdrop.setImageBitmap(clipped)
    if (old != null && old !== clipped && !old.isRecycled) old.recycle()
}

internal fun MainActivity.applyBackdrop(backdrop: ImageView, snapshot: Bitmap,
    cornerDp: Int = 26, blurDp: Int = 6) {
    val hash = backdropHash(snapshot)
    if (backdrop.tag == hash) { snapshot.recycle(); return }
    val clipped = computeBackdropBitmap(snapshot,
        dp(cornerDp).toFloat(), dp(blurDp).toFloat(), backdrop.height)
    installBackdropBitmap(backdrop, clipped, hash, cornerDp)
}
/** 底栏虚化采样：内容全屏延伸到胶囊身后，采样正身后那块
 *  区域（与胶囊同位置同尺寸）真模糊铺回，虚化颜色与正上方
 *  内容自然衔接。旧做法采样内容底部一条再拉满胶囊，身后
 *  其实是浅色，橙灰色块与上方对不上、像贴了张图，就是
 *  最后一帧露馅的根源。 */
internal fun MainActivity.captureNavBackdrop(): Bitmap? =
    captureBackdrop(content, navBar)
/** 底栏采样层（当前/淡入各一）：与胶囊同位同尺寸、无矩形
 *  底色，采样图已裁圆角，圆角外不露方角。 */
internal fun MainActivity.makeNavBackdropLayer(): ImageView =
    ImageView(this).apply {
        layoutParams = FrameLayout.LayoutParams(-1, dp(72),
            Gravity.BOTTOM).apply {
            leftMargin = dp(16); rightMargin = dp(16)
            bottomMargin = dp(12) }
        setBackgroundColor(Color.TRANSPARENT) }
/** 底栏模糊后台线程：采样快照在主线程抓（画 View 只能主线程），
 *  盒式模糊+裁切全丢后台，算完回主线程只换图。页面滑动
 *  不等玻璃算完——旧版落定 48ms 后在主线程抓图+模糊，
 *  用户紧接着再滑，这一帧就落在拖动中途，就是卡手。 */
private val backdropExecutor =
    java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "nav-backdrop").apply { isDaemon = true } }

/** 作废一切在途/待排采样：手指按下、起拖、切页时调用。
 *  已在后台算的靠代次丢弃，绝不把旧图铺到新页面上。 */
internal fun MainActivity.cancelNavBackdropWork() {
    backdropGen++
    backdropPending?.let { backdropHandler.removeCallbacks(it) }
    backdropPending = null
    backdropBusy = false
}

/** 刷新底栏毛玻璃：只在真正闲下来时采。拖动/吸附/切页动画/
 *  手指还按着时一律不采（冻结上一帧虚化），落定后由
 *  scheduleNavBackdrop 延时补采；补采前用户又开始滑，
 *  待排任务被取消、后台结果被代次丢弃，滑动永不排队等玻璃。 */
internal fun MainActivity.updateNavBackdrop() {
    if (!navReady || navWrap.visibility != View.VISIBLE ||
        backdropBusy || backdropTransitioning ||
        pageDragging || pageSettling || pageCandidate ||
        content.width <= 0 || navWrap.width <= 0) return
    val now = android.os.SystemClock.uptimeMillis()
    if (now - lastBackdropAt < 240) { scheduleNavBackdrop(240); return }
    lastBackdropAt = now
    val snap = try { captureNavBackdrop() } catch (e: Throwable) {
        CrashGuard.log(this, "navBackdrop", e); null } ?: return
    val hash = backdropHash(snap)
    // 与当前层/淡入层都同图就不用算：滚动小位移常采到同图
    if (navBackdrop.tag == hash || navBackdropNext.tag == hash) {
        snap.recycle(); return }
    backdropBusy = true
    val gen = backdropGen
    val cornerPx = dp(34).toFloat(); val blurPx = dp(12).toFloat()
    val layerH = navBackdrop.height
    backdropExecutor.execute {
        val clipped = try {
            computeBackdropBitmap(snap, cornerPx, blurPx, layerH)
        } catch (e: Throwable) { null }
        backdropHandler.post {
            if (gen == backdropGen) backdropBusy = false
            // 算完时用户已在滑/已切页：丢弃，不抢帧不铺旧图；
            // 落定后 finish/schedule 会重新补采
            if (clipped == null || gen != backdropGen ||
                pageDragging || pageSettling || backdropTransitioning) {
                clipped?.recycle(); return@post }
            // 铺到淡入层短淡入盖旧层，淡完轮换；淡入不挡触摸，
            // 中途按下由 settleNavBackdropFade 瞬间落定
            val incoming = navBackdropNext
            val outgoing = navBackdrop
            installBackdropBitmap(incoming, clipped, hash, 34)
            navWrap.bringChildToFront(incoming)
            if (navGlassReady()) navWrap.bringChildToFront(navGlass)
            if (navWaveReady()) navWrap.bringChildToFront(navWave)
            if (navPillReady()) navWrap.bringChildToFront(navPill)
            navWrap.bringChildToFront(navBar)
            incoming.animate().cancel()
            if (outgoing.drawable == null) {
                incoming.alpha = 1f
                navBackdrop = incoming; navBackdropNext = outgoing
                outgoing.alpha = 0f
            } else {
                incoming.alpha = 0f
                incoming.animate().alpha(1f).setDuration(160)
                    .setInterpolator(
                        android.view.animation.DecelerateInterpolator())
                    .withEndAction {
                        if (navBackdropNext === incoming) {
                            navBackdrop = incoming
                            navBackdropNext = outgoing
                            outgoing.alpha = 0f } }
                    .start() } } }
}

/** 排一次闲时补采：防抖——每次请求都把计时推后，滚动/布局
 *  连环触发只在停下约 240ms 后采一次。首图还没有时不等，
 *  免得进 App 半秒胶囊是空的。 */
internal fun MainActivity.scheduleNavBackdrop(delayMs: Long = 240) {
    if (backdropTransitioning || pageDragging || pageSettling ||
        pageCandidate) return // 手指按着就不排，松手后重新排
    backdropPending?.let { backdropHandler.removeCallbacks(it) }
    val first = !navReady || navBackdrop.drawable == null
    val delay = if (first) minOf(delayMs, 16L) else maxOf(delayMs, 240L)
    lateinit var r: Runnable
    r = Runnable {
        if (backdropPending === r) backdropPending = null
        updateNavBackdrop() }
    backdropPending = r
    backdropHandler.postDelayed(r, delay)
}

/** 交叉淡入没播完就又切页/按下：先瞬间落定当前淡入层，
 *  免得半透明旧层罩在新采样上留一层旧颜色。 */
internal fun MainActivity.settleNavBackdropFade() {
    if (!navReady) return
    val incoming = navBackdropNext
    if (incoming.alpha <= 0f) return
    incoming.animate().cancel()
    if (incoming.alpha >= 1f) return
    val outgoing = navBackdrop
    navBackdrop = incoming; navBackdropNext = outgoing
    incoming.alpha = 1f; outgoing.alpha = 0f
}

/** 切页/起拖开始：冻结当前虚化帧，取消一切待采样与在途模糊。
 *  拖动中不再预采相邻页（旧版慢拖 120ms 主线程抓图+模糊，
 *  正落在手指移动中途）；玻璃色调落定闲时再补，页面先走。 */
internal fun MainActivity.beginNavBackdropTransition() {
    settleNavBackdropFade()
    backdropNextReady = false
    backdropTransitioning = true
    backdropToken++
    cancelNavBackdropWork()
}

/** 虚化交叉淡入与页面/药丸同一 progress，不单独播动画。
 *  现拖动中不预采，backdropNextReady 恒 false，此处为兼容保留。 */
internal fun MainActivity.setNavBackdropProgress(frac: Float) {
    if (backdropNextReady)
        navBackdropNext.alpha = frac.coerceIn(0f, 1f)
}

/** 进度动画落定：解冻并排闲时补采。补采延后 260ms 且可被
 *  下一次按下取消，连滑时玻璃不插队、页面不等它生效。 */
internal fun MainActivity.finishNavBackdropProgress(commit: Boolean) {
    backdropTransitioning = false; backdropToken++
    if (commit && backdropNextReady) {
        val incoming = navBackdropNext; val outgoing = navBackdrop
        incoming.alpha = 1f; outgoing.alpha = 0f
        navBackdrop = incoming; navBackdropNext = outgoing
    } else {
        navBackdropNext.alpha = 0f; navBackdrop.alpha = 1f
    }
    backdropNextReady = false
    scheduleNavBackdrop(260)
}

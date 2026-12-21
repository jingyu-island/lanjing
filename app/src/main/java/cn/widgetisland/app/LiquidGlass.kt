package cn.widgetisland.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

// ============================================================
// 液态玻璃（Liquid Glass）观感层，全 App 统一语言。
// 安卓没有 Apple 的实时光学折射，这里如实做近似：
//   采样真模糊垫底（底栏/回顶钮/Dock，见 FrostedGlass）
//   + 半透明渐变罩（内容透得出、文字读得清）
//   + 边缘镜面高光描边（上亮下暗的 rim light）
//   + 顶部镜面反射带 + 斜向 sheen + 底部内折射亮线
//   + 采样层边缘放大（applyBackdrop 里扩画一层，近似边缘弯曲）
//   + 按压形变回弹（press）、药丸流动拉伸（UiBits）
// 不声称真光学折射。Drawable 纯绘制无位图，列表滚动不卡。
// ============================================================

/** 液态玻璃 Drawable：渐变罩 + 镜面带 + 边缘高光 + 内折射线。 */
class LiquidGlassDrawable(
    private val cornerPx: Float,
    private val topColor: Int,
    private val bottomColor: Int,
    private val rimTopAlpha: Int = 235,
    private val rimBottomAlpha: Int = 90,
    private val sheenAlpha: Int = 52,
    private val dark: Boolean = false,
    // 关掉镜面带/sheen/底部折射亮线与内描边，只留渐变罩+外 rim。
    // 底栏靠它突出选中方块；按钮/列表行/chip 这类小表面也必须关：
    // 镜面带+内描边会在文字后形成一块更浅的内嵌矩形（真机实锤）
    private val bands: Boolean = true
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var alphaMul = 255
    // 渐变/路径缓存：底栏玻璃罩与药丸在滑动每帧重绘，旧版
    // 每帧新建 Path+多条 LinearGradient+Paint，分配与着色器
    // 重建抢页面位移帧。bounds/alpha 不变就复用
    private var cacheKey = Long.MIN_VALUE
    private val clipPath = Path()
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var shadeShader: LinearGradient? = null
    private var bandShader: LinearGradient? = null
    private var sheenShader: LinearGradient? = null
    private var refractShader: LinearGradient? = null
    private var shadowShader: LinearGradient? = null
    private var rimShader: LinearGradient? = null
    private fun a(base: Int) = base * alphaMul / 255
    private fun withA(color: Int, mul: Float): Int = Color.argb(
        (Color.alpha(color) * mul * alphaMul / 255).toInt()
            .coerceIn(0, 255),
        Color.red(color), Color.green(color), Color.blue(color))

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val rect = RectF(b)
        val r = minOf(cornerPx, b.height() / 2f)
        val key = ((b.left.toLong() shl 48) or (b.top.toLong() shl 32) or
            (b.width().toLong() shl 16) or b.height().toLong()) * 256 +
            alphaMul
        if (key != cacheKey) {
            cacheKey = key
            clipPath.reset()
            clipPath.addRoundRect(rect, r, r, Path.Direction.CW)
            shadeShader = LinearGradient(0f, b.top.toFloat(), 0f,
                b.bottom.toFloat(), withA(topColor, 1f),
                withA(bottomColor, 1f), Shader.TileMode.CLAMP)
            bandShader = LinearGradient(0f, b.top.toFloat(), 0f,
                b.top + b.height() * 0.55f,
                Color.argb(a(if (dark) 46 else 88), 255, 255, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP)
            sheenShader = LinearGradient(b.left.toFloat(), b.top.toFloat(),
                b.right.toFloat(), b.bottom.toFloat(),
                Color.argb(a(sheenAlpha), 255, 255, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP)
            refractShader = LinearGradient(0f,
                b.bottom - b.height() * 0.30f, 0f, b.bottom.toFloat(),
                Color.TRANSPARENT,
                Color.argb(a(if (dark) 34 else 66), 255, 255, 255),
                Shader.TileMode.CLAMP)
            shadowShader = LinearGradient(0f,
                b.bottom - b.height() * 0.16f, 0f, b.bottom.toFloat(),
                Color.TRANSPARENT,
                Color.argb(a(if (dark) 60 else 30), 10, 30, 60),
                Shader.TileMode.CLAMP)
            rimShader = LinearGradient(0f, b.top.toFloat(), 0f,
                b.bottom.toFloat(),
                Color.argb(a(rimTopAlpha), 255, 255, 255),
                if (dark) Color.argb(a(rimBottomAlpha), 255, 255, 255)
                else Color.argb(a(rimBottomAlpha), 110, 145, 185),
                Shader.TileMode.CLAMP)
        }
        canvas.save(); canvas.clipPath(clipPath)
        paint.style = Paint.Style.FILL
        paint.shader = shadeShader
        canvas.drawRect(rect, paint)
        if (bands) {
            paint.shader = bandShader; canvas.drawRect(rect, paint)
            paint.shader = sheenShader; canvas.drawRect(rect, paint)
            paint.shader = refractShader; canvas.drawRect(rect, paint)
        }
        paint.shader = shadowShader; canvas.drawRect(rect, paint)
        canvas.restore()
        rimPaint.style = Paint.Style.STROKE
        // 描边封顶：长卡按高度比例会变粗框套框
        rimPaint.strokeWidth = maxOf(1.8f, b.height() * 0.020f).coerceAtMost(9f)
        rimPaint.shader = rimShader
        val inset = rimPaint.strokeWidth / 2f
        canvas.drawRoundRect(RectF(b.left + inset, b.top + inset,
            b.right - inset, b.bottom - inset), r, r, rimPaint)
        if (!bands) return
        innerPaint.style = Paint.Style.STROKE
        innerPaint.strokeWidth = 1.4f; innerPaint.shader = null
        innerPaint.color = if (dark) Color.argb(a(40), 255, 255, 255)
            else Color.argb(a(110), 150, 190, 230)
        val i2 = inset + maxOf(1.6f, b.height() * 0.022f).coerceAtMost(10f)
        if (b.width() > i2 * 2 && b.height() > i2 * 2)
            canvas.drawRoundRect(RectF(b.left + i2, b.top + i2,
                b.right - i2, b.bottom - i2),
                maxOf(0f, r - i2), maxOf(0f, r - i2), innerPaint)
    }

    override fun setAlpha(alpha: Int) { alphaMul = alpha; invalidateSelf() }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    override fun getOutline(outline: android.graphics.Outline) {
        // 与 draw 同半径（999 药丸按高/2 封顶），alpha 随 Drawable
        outline.setRoundRect(bounds,
            minOf(cornerPx, bounds.height() / 2f))
        outline.alpha = alphaMul / 255f }
}

/** 卡片液态玻璃：罩够实保文字对比，边缘高光和透感在。 */
internal fun MainActivity.liquidCard(r: Int,
                                     bands: Boolean = true): LiquidGlassDrawable =
    if (isDark()) LiquidGlassDrawable(dp(r).toFloat(),
        Color.argb(222, 62, 62, 68), Color.argb(205, 40, 40, 46),
        rimTopAlpha = 150, rimBottomAlpha = 60, sheenAlpha = 30,
        dark = true, bands = bands)
    else LiquidGlassDrawable(dp(r).toFloat(),
        Color.argb(218, 255, 255, 255), Color.argb(188, 240, 247, 253),
        rimTopAlpha = 245, rimBottomAlpha = 110, sheenAlpha = 46,
        bands = bands)

/** 次级填充（搜索框/小徽章/未选段）液态玻璃，比卡片更透。 */
internal fun MainActivity.liquidSoft(r: Int,
                                     bands: Boolean = true): LiquidGlassDrawable =
    if (isDark()) LiquidGlassDrawable(dp(r).toFloat(),
        Color.argb(200, 72, 72, 78), Color.argb(185, 54, 54, 60),
        rimTopAlpha = 130, rimBottomAlpha = 52, sheenAlpha = 26,
        dark = true, bands = bands)
    else LiquidGlassDrawable(dp(r).toFloat(),
        Color.argb(205, 244, 249, 253), Color.argb(175, 226, 238, 248),
        rimTopAlpha = 235, rimBottomAlpha = 100, sheenAlpha = 42,
        bands = bands)

/** 彩色液态玻璃按钮：主题色渐变 + 镜面带 + 亮 rim，白字可读。 */
internal fun MainActivity.liquidColored(bg: Int, r: Int,
                                        bands: Boolean = true): LiquidGlassDrawable {
    fun mix(f: Float) = Color.rgb(
        (Color.red(bg) + (255 - Color.red(bg)) * f).toInt(),
        (Color.green(bg) + (255 - Color.green(bg)) * f).toInt(),
        (Color.blue(bg) + (255 - Color.blue(bg)) * f).toInt())
    fun shade(f: Float) = Color.rgb(
        (Color.red(bg) * f).toInt(), (Color.green(bg) * f).toInt(),
        (Color.blue(bg) * f).toInt())
    return LiquidGlassDrawable(dp(r).toFloat(),
        Color.argb(238, Color.red(mix(0.30f)), Color.green(mix(0.30f)),
            Color.blue(mix(0.30f))),
        Color.argb(245, Color.red(shade(0.86f)), Color.green(shade(0.86f)),
            Color.blue(shade(0.86f))),
        rimTopAlpha = 200, rimBottomAlpha = 80, sheenAlpha = 64,
        dark = isDark(), bands = bands)
}

/** 选中药丸液态玻璃：主题色半透明 + 强 rim，流动时像一滴液体。 */
internal fun MainActivity.liquidPill(accentColor: Int): LiquidGlassDrawable =
    LiquidGlassDrawable(dp(26).toFloat(),
        Color.argb(64, Color.red(accentColor), Color.green(accentColor),
            Color.blue(accentColor)),
        Color.argb(38, Color.red(accentColor), Color.green(accentColor),
            Color.blue(accentColor)),
        rimTopAlpha = 235, rimBottomAlpha = 150, sheenAlpha = 80,
        dark = isDark())

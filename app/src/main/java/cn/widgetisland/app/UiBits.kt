package cn.widgetisland.app

import android.graphics.Canvas
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.animation.PathInterpolator
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.EditText
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher

// 列表入口行与统一线条图标（从 MainActivity 拆出，行为不变）。


/** 输入自动保存：停止输入 1 秒或失焦时调用 onSave（调用方自行判变化/提示）。 */
internal fun EditText.autosaveOnIdle(onSave: () -> Unit) {
    val handler = Handler(Looper.getMainLooper())
    val task = Runnable { onSave() }
    addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(t: Editable?) {
            handler.removeCallbacks(task)
            handler.postDelayed(task, 1000) }
        override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {}
        override fun onTextChanged(a: CharSequence?, b: Int, c: Int, d: Int) {} })
    setOnFocusChangeListener { _, hasFocus ->
        if (!hasFocus) { handler.removeCallbacks(task); onSave() } }
}

/** 列表入口行：白/浅灰卡底、左侧品牌色小图标、文字左对齐、右侧箭头。
 *  只用于设置/导航类列表；强引导主按钮仍用 pill 彩色实心。 */
internal fun MainActivity.listRow(text: String, iconKind: Int, tint: Int,
                     trailing: String? = null, compact: Boolean = false,
                     onClick: () -> Unit): LinearLayout = row().apply {
    background = liquidCard(17, bands = false)
    elevation = 0f; outlineProvider = null
    setPadding(dp(if (compact) 10 else 14), dp(10),
        dp(if (compact) 10 else 14), dp(10))
    contentDescription = text
    addView(FrameLayout(this@listRow).apply {
        background = LiquidGlassDrawable(dp(12).toFloat(),
            Color.argb(52, Color.red(tint), Color.green(tint), Color.blue(tint)),
            Color.argb(30, Color.red(tint), Color.green(tint), Color.blue(tint)),
            rimTopAlpha = 190, rimBottomAlpha = 90, sheenAlpha = 60,
            dark = isDark(), bands = false)
        val box = if (compact) 32 else 38
        val glyph = if (compact) 20 else 23
        layoutParams = LinearLayout.LayoutParams(dp(box), dp(box))
        addView(lineIcon(iconKind, tint, glyph).apply {
            layoutParams = FrameLayout.LayoutParams(dp(glyph), dp(glyph),
                Gravity.CENTER) }) })
    addView(label(text, 15f, ink).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        setPadding(dp(if (compact) 9 else 13), 0, dp(6), 0)
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        fitSingleLine(this, 12f) })
    if (trailing != null) addView(label(trailing, 13.5f, gray, true).apply {
        gravity = Gravity.CENTER_VERTICAL or Gravity.END
        setPadding(0, 0, dp(4), 0)
        fitSingleLine(this, 11f) })
    // 右侧箭头恒在：带状态文字的行也一样，不忽有忽无
    addView(lineIcon(10, faint, 18))
    press(this); setOnClickListener { onClick() }
}

/** 统一线条图标：组件库/桌面/调色/我的，单色描边，不用 emoji。 */
class LineIconView(ctx: android.content.Context,
    private val kind: Int, private var tint: Int,
    private val filled: Boolean = false) : View(ctx) {
    fun setTint(c: Int) { tint = c; paint.color = c; fill.color = c; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND; color = tint }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = tint }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val u = minOf(w, h); paint.strokeWidth = u * 0.085f
        val l = (w - u) / 2; val t = (h - u) / 2
        fun r(x: Float, y: Float, x2: Float, y2: Float, rad: Float) =
            c.drawRoundRect(RectF(l + x * u, t + y * u, l + x2 * u, t + y2 * u),
                rad * u, rad * u, paint)
        when (kind) {
            0 -> { // 组件库：四宫格
                r(0.14f, 0.14f, 0.45f, 0.45f, 0.09f); r(0.55f, 0.14f, 0.86f, 0.45f, 0.09f)
                r(0.14f, 0.55f, 0.45f, 0.86f, 0.09f)
                c.drawRoundRect(RectF(l + 0.55f * u, t + 0.55f * u,
                    l + 0.86f * u, t + 0.86f * u), 0.09f * u, 0.09f * u, fill) }
            1 -> { // 桌面预览：手机
                r(0.30f, 0.10f, 0.70f, 0.90f, 0.12f)
                c.drawLine(l + 0.44f * u, t + 0.80f * u,
                    l + 0.56f * u, t + 0.80f * u, paint) }
            2 -> { // 主题调色：山与太阳
                r(0.12f, 0.16f, 0.88f, 0.84f, 0.14f)
                c.drawCircle(l + 0.68f * u, t + 0.36f * u, 0.09f * u, fill)
                val path = Path().apply {
                    moveTo(l + 0.16f * u, t + 0.78f * u)
                    lineTo(l + 0.42f * u, t + 0.48f * u)
                    lineTo(l + 0.58f * u, t + 0.64f * u)
                    lineTo(l + 0.70f * u, t + 0.54f * u)
                    lineTo(l + 0.84f * u, t + 0.78f * u) }
                c.drawPath(path, paint) }
                            4 -> { // 收藏星标：未收藏描边、已收藏实心
                val pts = arrayOf(0.50f to 0.15f, 0.59f to 0.40f, 0.85f to 0.41f,
                    0.65f to 0.57f, 0.72f to 0.82f, 0.50f to 0.68f, 0.28f to 0.82f,
                    0.35f to 0.57f, 0.15f to 0.41f, 0.41f to 0.40f)
                val path = Path().apply {
                    moveTo(l + pts[0].first * u, t + pts[0].second * u)
                    pts.drop(1).forEach { lineTo(l + it.first * u, t + it.second * u) }
                    close() }
                c.drawPath(path, if (filled) fill else paint) }
            5 -> { // 天气：太阳+云
                c.drawCircle(l + 0.34f * u, t + 0.32f * u, 0.13f * u, paint)
                val path = Path().apply {
                    moveTo(l + 0.24f * u, t + 0.76f * u)
                    cubicTo(l + 0.12f * u, t + 0.76f * u, l + 0.12f * u,
                        t + 0.54f * u, l + 0.28f * u, t + 0.52f * u)
                    cubicTo(l + 0.34f * u, t + 0.38f * u, l + 0.56f * u,
                        t + 0.36f * u, l + 0.64f * u, t + 0.48f * u)
                    cubicTo(l + 0.82f * u, t + 0.46f * u, l + 0.90f * u,
                        t + 0.58f * u, l + 0.86f * u, t + 0.68f * u)
                    cubicTo(l + 0.83f * u, t + 0.75f * u, l + 0.78f * u,
                        t + 0.76f * u, l + 0.72f * u, t + 0.76f * u)
                    close() }
                c.drawPath(path, paint) }
            6 -> { // 自定义图标：圆角方块+加号
                r(0.16f, 0.16f, 0.84f, 0.84f, 0.18f)
                c.drawLine(l + 0.50f * u, t + 0.34f * u,
                    l + 0.50f * u, t + 0.66f * u, paint)
                c.drawLine(l + 0.34f * u, t + 0.50f * u,
                    l + 0.66f * u, t + 0.50f * u, paint) }
            7 -> { // 抠图：剪刀
                c.drawCircle(l + 0.28f * u, t + 0.72f * u, 0.13f * u, paint)
                c.drawCircle(l + 0.28f * u, t + 0.28f * u, 0.13f * u, paint)
                c.drawLine(l + 0.38f * u, t + 0.64f * u,
                    l + 0.82f * u, t + 0.20f * u, paint)
                c.drawLine(l + 0.38f * u, t + 0.36f * u,
                    l + 0.82f * u, t + 0.80f * u, paint) }
            8 -> { // 步数：两只脚印
                c.drawOval(RectF(l + 0.22f * u, t + 0.34f * u,
                    l + 0.44f * u, t + 0.72f * u), paint)
                c.drawOval(RectF(l + 0.56f * u, t + 0.16f * u,
                    l + 0.78f * u, t + 0.54f * u), paint)
                listOf(0.24f to 0.26f, 0.34f to 0.21f, 0.44f to 0.24f,
                    0.58f to 0.08f, 0.68f to 0.03f, 0.78f to 0.06f)
                    .forEach { (x, y) -> c.drawCircle(
                        l + x * u, t + y * u, 0.035f * u, fill) } }
            9 -> { // 音乐：音符
                c.drawLine(l + 0.62f * u, t + 0.18f * u,
                    l + 0.62f * u, t + 0.68f * u, paint)
                c.drawLine(l + 0.62f * u, t + 0.18f * u,
                    l + 0.84f * u, t + 0.26f * u, paint)
                c.drawOval(RectF(l + 0.34f * u, t + 0.62f * u,
                    l + 0.64f * u, t + 0.82f * u), paint) }
            10 -> { // 右箭头
                val path = Path().apply {
                    moveTo(l + 0.38f * u, t + 0.24f * u)
                    lineTo(l + 0.64f * u, t + 0.50f * u)
                    lineTo(l + 0.38f * u, t + 0.76f * u) }
                c.drawPath(path, paint) }
            11 -> { // 清空：垃圾桶
                c.drawLine(l + 0.20f * u, t + 0.28f * u,
                    l + 0.80f * u, t + 0.28f * u, paint)
                c.drawLine(l + 0.42f * u, t + 0.18f * u,
                    l + 0.58f * u, t + 0.18f * u, paint)
                val path = Path().apply {
                    moveTo(l + 0.28f * u, t + 0.34f * u)
                    lineTo(l + 0.34f * u, t + 0.82f * u)
                    lineTo(l + 0.66f * u, t + 0.82f * u)
                    lineTo(l + 0.72f * u, t + 0.34f * u) }
                c.drawPath(path, paint)
                c.drawLine(l + 0.44f * u, t + 0.46f * u,
                    l + 0.45f * u, t + 0.70f * u, paint)
                c.drawLine(l + 0.56f * u, t + 0.46f * u,
                    l + 0.55f * u, t + 0.70f * u, paint) }
            12 -> { // 城市：定位针
                val path = Path().apply {
                    moveTo(l + 0.50f * u, t + 0.88f * u)
                    cubicTo(l + 0.28f * u, t + 0.62f * u, l + 0.20f * u,
                        t + 0.50f * u, l + 0.20f * u, t + 0.38f * u)
                    cubicTo(l + 0.20f * u, t + 0.20f * u, l + 0.34f * u,
                        t + 0.10f * u, l + 0.50f * u, t + 0.10f * u)
                    cubicTo(l + 0.66f * u, t + 0.10f * u, l + 0.80f * u,
                        t + 0.20f * u, l + 0.80f * u, t + 0.38f * u)
                    cubicTo(l + 0.80f * u, t + 0.50f * u, l + 0.72f * u,
                        t + 0.62f * u, l + 0.50f * u, t + 0.88f * u)
                    close() }
                c.drawPath(path, paint)
                c.drawCircle(l + 0.50f * u, t + 0.38f * u, 0.10f * u, fill) }
            13 -> { // 自动更新：循环箭头
                c.drawArc(RectF(l + 0.18f * u, t + 0.18f * u,
                    l + 0.82f * u, t + 0.82f * u), -40f, 260f, false, paint)
                val path = Path().apply {
                    moveTo(l + 0.72f * u, t + 0.10f * u)
                    lineTo(l + 0.80f * u, t + 0.30f * u)
                    lineTo(l + 0.60f * u, t + 0.28f * u) }
                c.drawPath(path, paint) }
            14 -> { // 提醒：铃铛
                val path = Path().apply {
                    moveTo(l + 0.26f * u, t + 0.72f * u)
                    cubicTo(l + 0.34f * u, t + 0.60f * u, l + 0.34f * u,
                        t + 0.46f * u, l + 0.38f * u, t + 0.34f * u)
                    cubicTo(l + 0.42f * u, t + 0.22f * u, l + 0.58f * u,
                        t + 0.22f * u, l + 0.62f * u, t + 0.34f * u)
                    cubicTo(l + 0.66f * u, t + 0.46f * u, l + 0.66f * u,
                        t + 0.60f * u, l + 0.74f * u, t + 0.72f * u)
                    close() }
                c.drawPath(path, paint)
                c.drawCircle(l + 0.50f * u, t + 0.82f * u, 0.05f * u, fill) }
            15 -> { // 纪念日：爱心
                val path = Path().apply {
                    moveTo(l + 0.50f * u, t + 0.82f * u)
                    cubicTo(l + 0.18f * u, t + 0.58f * u, l + 0.14f * u,
                        t + 0.36f * u, l + 0.28f * u, t + 0.24f * u)
                    cubicTo(l + 0.40f * u, t + 0.14f * u, l + 0.50f * u,
                        t + 0.22f * u, l + 0.50f * u, t + 0.34f * u)
                    cubicTo(l + 0.50f * u, t + 0.22f * u, l + 0.60f * u,
                        t + 0.14f * u, l + 0.72f * u, t + 0.24f * u)
                    cubicTo(l + 0.86f * u, t + 0.36f * u, l + 0.82f * u,
                        t + 0.58f * u, l + 0.50f * u, t + 0.82f * u)
                    close() }
                c.drawPath(path, paint) }
            16 -> { // 照片：相框山景（同调色图标语义，单独编号便于区分）
                r(0.12f, 0.16f, 0.88f, 0.84f, 0.14f)
                c.drawCircle(l + 0.68f * u, t + 0.36f * u, 0.09f * u, fill)
                val path = Path().apply {
                    moveTo(l + 0.16f * u, t + 0.78f * u)
                    lineTo(l + 0.42f * u, t + 0.48f * u)
                    lineTo(l + 0.58f * u, t + 0.64f * u)
                    lineTo(l + 0.70f * u, t + 0.54f * u)
                    lineTo(l + 0.84f * u, t + 0.78f * u) }
                c.drawPath(path, paint) }
            17 -> { // 编辑：铅笔
                val path = Path().apply {
                    moveTo(l + 0.22f * u, t + 0.78f * u)
                    lineTo(l + 0.30f * u, t + 0.58f * u)
                    lineTo(l + 0.66f * u, t + 0.22f * u)
                    lineTo(l + 0.80f * u, t + 0.36f * u)
                    lineTo(l + 0.44f * u, t + 0.72f * u)
                    close() }
                c.drawPath(path, paint)
                c.drawLine(l + 0.58f * u, t + 0.30f * u,
                    l + 0.72f * u, t + 0.44f * u, paint) }
            else -> { // 我的：鲸鱼剪影线
                val path = Path().apply {
                    moveTo(l + 0.12f * u, t + 0.62f * u)
                    cubicTo(l + 0.28f * u, t + 0.36f * u, l + 0.58f * u,
                        t + 0.30f * u, l + 0.74f * u, t + 0.46f * u)
                    lineTo(l + 0.88f * u, t + 0.34f * u)
                    cubicTo(l + 0.86f * u, t + 0.58f * u, l + 0.78f * u,
                        t + 0.70f * u, l + 0.60f * u, t + 0.74f * u)
                    cubicTo(l + 0.38f * u, t + 0.79f * u, l + 0.20f * u,
                        t + 0.74f * u, l + 0.12f * u, t + 0.62f * u) }
                c.drawPath(path, paint)
                c.drawCircle(l + 0.30f * u, t + 0.56f * u, 0.035f * u, fill)
                c.drawLine(l + 0.42f * u, t + 0.24f * u,
                    l + 0.42f * u, t + 0.15f * u, paint) }
        }
    }
}

/** 吉祥物图：手写矢量小鲸鱼（mascot_silhouette + mascot_details 叠加）。
 *  身体色随主题色：剪影层 mutate() 后 setTint(accent) 染色，
 *  细节层（喷水/肚皮/腮红/眼/嘴/水波）盖在上面不受 tint 影响；
 *  换主题色/调色盘后重进页面即变色。完整固定蓝版见 drawable/mascot.xml
 *  （桌面组件 RemoteViews 用）。radiusFrac 保留旧签名兼容调用处，
 *  现只决定背景渐变圆角占位。 */
internal fun MainActivity.mascotImage(radiusFrac: Float): ImageView =
    ImageView(this).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F6CBD9"),
                Color.parseColor("#A9D2F2"))).apply {
            cornerRadius = dp(24).toFloat() }
        val body = getDrawable(R.drawable.mascot_silhouette)?.mutate()
        body?.setTint(accent(this@mascotImage))
        val details = getDrawable(R.drawable.mascot_details)
        if (body != null && details != null)
            setImageDrawable(LayerDrawable(arrayOf(body, details)))
        else setImageResource(R.drawable.mascot)
    }

/** 自绘悬浮阴影：只画胶囊外侧（向下偏移+多层渐隐描边），
 *  不用系统 elevation 阴影——那会透进半透明玻璃形成横条
 *  （真机定位版实锤：关全部阴影横条消失）。垫在采样层之下，
 *  胶囊内部被采样/玻璃罩盖住，只露外侧柔边。 */
class NavShadowView(ctx: android.content.Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE }
    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        // 胶囊本体：左右 16dp、距底 12dp、高 72dp、圆角 34dp；
        // 本层全宽贴底，阴影矩形向下偏移 5dp 后逐层外扩渐隐
        val left = 16f * d; val right = width - 16f * d
        val bottom = height - 12f * d + 5f * d
        val top = bottom - 72f * d
        for (i in 8 downTo 1) {
            val spread = i * 1.6f * d
            paint.strokeWidth = 3.2f * d
            paint.color = Color.argb(5, 10, 25, 50)
            canvas.drawRoundRect(left - spread, top - spread * 0.4f,
                right + spread, bottom + spread,
                34f * d + spread, 34f * d + spread, paint)
        }
        // 贴身一层稍实，给悬浮感定边
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(16, 10, 25, 50)
        canvas.drawRoundRect(left, top, right, bottom,
            34f * d, 34f * d, paint)
        paint.style = Paint.Style.STROKE
    }
}

/** 胶囊玻璃罩独立成层：采样层 -> 玻璃罩 -> 药丸 -> 图标文字。
 *  药丸若在图标上层，描边会压过放大图标像被裁；药丸若在玻璃罩
 *  下层，55~65% 白罩又会把描边洗没。拆层后各归其位。 */
internal fun MainActivity.makeNavGlass(): View = View(this).apply {
    background = glass(34, bands = false) // 无长亮条
    // elevation 必须为 0：系统阴影会透进半透明玻璃形成横条
    // （真机定位版实锤），z 序靠添加顺序，悬浮阴影自绘在外侧
    elevation = 0f; outlineProvider = null
    isClickable = false; isFocusable = false
    layoutParams = FrameLayout.LayoutParams(-1, dp(72),
        Gravity.BOTTOM).apply {
        leftMargin = dp(16); rightMargin = dp(16)
        bottomMargin = dp(12) } }

/** 宽胶囊本体：左右各 16dp、距底 12dp、高 72dp，只装图标文字
 *  （玻璃罩在 makeNavGlass 独立层）；不裁子项防放大被切。 */
internal fun MainActivity.makeNavBar(): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        // z 序靠添加顺序（采样->玻璃罩->波浪->药丸->图标），
        // elevation 全 0 防系统阴影透进玻璃（真机实锤横条）
        elevation = 0f; outlineProvider = null
        clipChildren = false; clipToPadding = false
        // 横向内边距 10dp：首末药丸距胶囊边 12dp，液态拉伸
        // 1.22 倍时单侧只扩约 9.5dp，药丸不贴边不被切
        setPadding(dp(10), dp(6), dp(10), dp(6))
        layoutParams = FrameLayout.LayoutParams(-1, dp(72),
            Gravity.BOTTOM).apply {
            leftMargin = dp(16); rightMargin = dp(16)
            bottomMargin = dp(12) } }


/** 底栏波浪带：胶囊最下方 9dp，图标/文字在其上方不接触。
 *  整条持续单向流动（周期 5 秒、两层正弦不同相位叠加），
 *  选中标签下方一段振幅约 2 倍、更亮带发光，其余小振幅偏暗；
 *  像音乐播放时的律动。只用浅蓝白，波峰高光取代旧独立白带。
 *  自定义 View 绘制、约 30fps；不可见/息屏暂停；系统移除
 *  动画时静态，只保留选中段更亮。 */
class NavWaveView(ctx: android.content.Context) : View(ctx) {
    var phase = 0.6f
    var activity = 0f // 脉冲强度（兼容旧截图探针字段）
    var dark = false
    var selectedProgress = 0f
    private var animator: android.animation.ValueAnimator? = null
    private var pulseStart = 0L
    private var running = false
    private var allowed = true
    private var reducedMotion = false
    private var lastFrame = 0L
    private var phaseTimeMs = 0L
    // Handler 延时驱动约 30fps（不用 Choreographer：帧回调在
    // Robolectric 截图环境会被当即时任务无限跑、idle 永不返回）
    private val handler = android.os.Handler(
        android.os.Looper.getMainLooper())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val clipPath = Path()
    private val frameCb = object : Runnable {
        override fun run() {
            if (!running) return
            val now = android.os.SystemClock.uptimeMillis()
            val dt = if (lastFrame == 0L) 33L else
                (now - lastFrame).coerceIn(1L, 100L)
            phaseTimeMs += dt
            // 周期 5 秒单向流动
            phase = (phaseTimeMs % 5000L) / 5000f *
                2f * Math.PI.toFloat()
            activity = pulseValue()
            lastFrame = now
            invalidate()
            handler.postDelayed(this, 33L) // 约 30fps
        }
    }
    init { setLayerType(LAYER_TYPE_SOFTWARE, null) } // 发光 shadow
    private fun pulseValue(): Float {
        if (pulseStart == 0L) return 0f
        val el = android.os.SystemClock.uptimeMillis() - pulseStart
        if (el > 700) { pulseStart = 0L; return 0f }
        return kotlin.math.exp(-el / 170f)
    }
    fun setDarkMode(d: Boolean) { if (dark != d) { dark = d; invalidate() } }
    /** 系统「移除动画/减少动效」：动画时长缩放为 0 即静态。 */
    fun refreshMotionPrefs() {
        val r = context.contentResolver
        reducedMotion = try {
            android.provider.Settings.Global.getFloat(r,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f) == 0f ||
            android.provider.Settings.Global.getFloat(r,
                android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f) == 0f
        } catch (e: Throwable) { false }
        if (reducedMotion) {
            stopLoop(); animator?.cancel(); pulseStart = 0L
            activity = 0f; phase = 0.6f; invalidate()
        } else startLoop()
    }
    private var dragHold = false
    private val resumeCb = Runnable { startLoop() }
    /** 页面拖动/吸附期间停波浪流动循环：软件层整条重绘+
     *  shadow 每 33ms 抢一帧，与页面位移同帧竞争就是掉帧
     *  不跟手；选中段位置仍由 setProgressDirect 逐帧更新，
     *  只是波形相位在拖动这零点几秒里静止。落定后也不立刻
     *  恢复：延后 280ms，用户连滑时下一次按下先取消恢复，
     *  波浪动效不插进连滑间隙抢帧。 */
    fun setDragHold(hold: Boolean) {
        dragHold = hold
        handler.removeCallbacks(resumeCb)
        if (hold) stopLoop()
        else handler.postDelayed(resumeCb, 280L) }
    fun setAllowed(a: Boolean) {
        allowed = a
        if (a) { refreshMotionPrefs(); startLoop() } else stopLoop()
    }
    private fun startLoop() {
        if (running || reducedMotion || !allowed || dragHold ||
            !isAttachedToWindow ||
            visibility != VISIBLE || windowVisibility != VISIBLE) return
        running = true; lastFrame = 0L
        handler.postDelayed(frameCb, 33L)
    }
    private fun stopLoop() {
        running = false; handler.removeCallbacks(frameCb)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow(); refreshMotionPrefs(); startLoop()
    }
    override fun onDetachedFromWindow() {
        stopLoop(); animator?.cancel(); super.onDetachedFromWindow()
    }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == VISIBLE) startLoop() else stopLoop()
    }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) startLoop() else stopLoop()
    }
    /** 点按切换：大振幅段约 350ms 滑到新标签、到位过冲约 10%
     *  回弹，整体一次短促脉冲。 */
    fun setSelected(progress: Float, animate: Boolean) {
        animator?.cancel()
        if (!animate || reducedMotion) {
            selectedProgress = progress; invalidate(); return
        }
        val from = selectedProgress
        animator = android.animation.ValueAnimator
            .ofFloat(from, progress).apply {
                duration = 350
                interpolator = android.view.animation.Interpolator { t ->
                    val u = t - 1f; val s = 1.2f // easeOutBack 过冲约 10%
                    1f + (s + 1f) * u * u * u + s * u * u }
                addUpdateListener {
                    selectedProgress = it.animatedValue as Float
                    invalidate() }
                start() }
        pulse()
    }
    /** 页面横拖/底栏拖选逐帧同步：直接跟进度，不另播动画。 */
    fun setProgressDirect(progress: Float) {
        if (animator != null) { animator?.cancel(); animator = null }
        if (kotlin.math.abs(progress - selectedProgress) > 0.0005f) {
            selectedProgress = progress; invalidate() }
    }
    fun pulse() {
        if (reducedMotion) return
        pulseStart = android.os.SystemClock.uptimeMillis()
        activity = 1f; startLoop(); invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val d = resources.displayMetrics.density
        // 裁剪在胶囊内：波浪带是胶囊底部 9dp，圆角 34dp
        clipPath.reset()
        clipPath.addRoundRect(
            RectF(0f, height - 72f * d, width.toFloat(), height.toFloat()),
            34f * d, 34f * d, Path.Direction.CW)
        canvas.clipPath(clipPath)
        val itemW = (width - 20f * d) / 4f
        val selCx = 10f * d + itemW *
            (selectedProgress.coerceIn(-0.15f, 3.15f) + 0.5f)
        val sigma = itemW * 0.42f
        val pulse = if (reducedMotion) 0f else pulseValue()
        val lambda = width / 2.2f
        fun waveY(x: Float, layer: Int): Float {
            val env = kotlin.math.exp(
                -((x - selCx) / sigma) * ((x - selCx) / sigma))
            // 选中段振幅约其他位置 2 倍；脉冲时整体瞬增再回落
            val amp = 1.35f * d * (1f + env) * (1f + 0.75f * pulse) *
                if (layer == 0) 0.55f else 1f
            val ph = phase + layer * 1.3f
            return height * 0.52f - amp * (
                0.65f * kotlin.math.sin(
                    2f * Math.PI.toFloat() * x / lambda - ph) +
                0.35f * kotlin.math.sin(
                    2f * Math.PI.toFloat() * x / (lambda * 0.57f) -
                        1.35f * ph + 0.8f))
        }
        // 两层填充叠加（浅蓝白，偏暗层在下）
        for (layer in 0..1) {
            path.reset(); path.moveTo(0f, height.toFloat())
            var x = 0f
            while (x <= width) {
                path.lineTo(x, waveY(x, layer)); x += 2f * d }
            path.lineTo(width.toFloat(), height.toFloat()); path.close()
            paint.style = Paint.Style.FILL; paint.clearShadowLayer()
            paint.color = if (dark)
                Color.argb(if (layer == 0) 52 else 84, 170, 210, 255)
            else Color.argb(if (layer == 0) 60 else 98, 140, 195, 250)
            canvas.drawPath(path, paint)
        }
        // 波峰高光：整条偏暗，选中段更亮带轻微发光
        fun crest(onlySelected: Boolean) {
            path.reset(); var started = false
            var x = 0f
            while (x <= width) {
                val env = kotlin.math.exp(
                    -((x - selCx) / sigma) * ((x - selCx) / sigma))
                if (!onlySelected || env > 0.22f) {
                    val y = waveY(x, 1)
                    if (!started) { path.moveTo(x, y); started = true }
                    else path.lineTo(x, y)
                } else started = false
                x += 2f * d
            }
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            if (onlySelected) {
                paint.color = Color.argb(238, 245, 250, 255)
                paint.strokeWidth = 2.3f * d
                paint.setShadowLayer(6f * d, 0f, 0f,
                    Color.argb(170, 140, 200, 255))
            } else {
                paint.color = if (dark) Color.argb(130, 200, 228, 255)
                    else Color.argb(145, 175, 215, 250)
                paint.strokeWidth = 1.5f * d; paint.clearShadowLayer()
            }
            canvas.drawPath(path, paint); paint.clearShadowLayer()
        }
        crest(false); crest(true)
    }
}

/** 底栏文字色：未选中深蓝灰、选中主题蓝，均保证与玻璃底
 *  对比度至少 4.5:1（accent 太浅压暗、深色下太暗提亮）。 */
internal fun navContrastColor(color: Int, dark: Boolean): Int {
    val bg = if (dark) 0xFF232325.toInt() else 0xFFE2EBF2.toInt()
    fun lum(c: Int): Double {
        fun ch(v: Int): Double {
            val x = v / 255.0
            return if (x <= 0.03928) x / 12.92
            else Math.pow((x + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) +
            0.0722 * ch(Color.blue(c)) }
    fun ratio(a: Int, b: Int): Double {
        val (hi, lo) = if (lum(a) > lum(b)) lum(a) to lum(b)
            else lum(b) to lum(a)
        return (hi + 0.05) / (lo + 0.05) }
    var c = color
    var guard = 0
    while (ratio(c, bg) < 4.5 && guard++ < 40) {
        c = if (dark) blendNavColor(c, Color.WHITE, 0.08f)
            else blendNavColor(c, Color.BLACK, 0.08f) }
    return c
}
internal fun MainActivity.navUnselectedText(): Int =
    navContrastColor(if (isDark()) 0xFFB8C4D4.toInt()
        else 0xFF43566A.toInt(), isDark())
internal fun MainActivity.navSelectedText(): Int =
    navContrastColor(accent(this), isDark())

/** 选中药丸浮层：只画描边药丸不吃触摸，位置/尺寸 placeNavPill 定。 */
internal fun MainActivity.makeNavPill(): View = View(this).apply {
    isClickable = false; isFocusable = false
    elevation = 0f; outlineProvider = null
    layoutParams = FrameLayout.LayoutParams(0, 0) }

/** 胶囊尺寸/位置变了（旋转、inset）药丸重新落位，拖选/动画中
 *  不抢位置；渐隐底衬在此创建（showTab 时按深浅刷新）。 */
internal fun MainActivity.setupNavPillFade() {
    navBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
        if (navBar.width > 0) {
            val loc = IntArray(2); navBar.getLocationOnScreen(loc)
            navBarScreenLeft = loc[0] }
        // 布局变化只按当前 progress 重新落位，不吸附回 tab：
        // 按下预览落点后放大/粗体触发 layout，旧版这里把药丸
        // 弹回旧页，点按/拖选第一帧就与手指不同步（注入实锤）
        if (!navPillAnimating && !pageSettling &&
            navProgressAnimator?.isRunning != true)
            syncNavToPageProgress(navProgress,
                if (navTouching || pageDragging) 1f else 0f) }
    navFade = View(this).apply {
        isClickable = false; isFocusable = false
        background = navFadeDrawable() }
    navWave = NavWaveView(this).apply {
        isClickable = false; isFocusable = false
        // 三层分区：图标、文字、波浪带。波浪带固定 9dp 在胶囊
        // 最下方（胶囊距底 12dp、高 72dp，波浪占底部 9dp，
        // 文字行下沿约距胶囊底 12dp，不接触），裁剪在胶囊内。
        elevation = 0f; outlineProvider = null
        layoutParams = FrameLayout.LayoutParams(-1, dp(9),
            Gravity.BOTTOM).apply {
            leftMargin = dp(16); rightMargin = dp(16)
            bottomMargin = dp(12) } }
}

internal fun MainActivity.buildNav() {
    navBar.removeAllViews(); navTiles.clear()
    navIcons.clear(); navLabels.clear()
    val items = listOf("组件库", "桌面预览", "主题调色", "我的")
    // 图标+文字常驻（宽胶囊版样子）：原线条字形，选中主题色+
    // 描边药丸底，未选中灰色；放大拖选只放大图标，文字始终可读。
    items.forEachIndexed { i, name ->
        val sel = i == tab
        val tint = if (sel) accent(this@buildNav) else gray
        val tile = FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(34))
            addView(lineIcon(i, tint, 24).also { navIcons.add(it) }.apply {
                layoutParams = FrameLayout.LayoutParams(dp(24), dp(24),
                    Gravity.CENTER) }) }
        navTiles.add(tile)
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            clipChildren = false; clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(0, -1, 1f)
                .apply { leftMargin = dp(2); rightMargin = dp(2) }
            contentDescription = name
            isSelected = sel
            // 选中药丸不在这里画 background：独立浮层 navPill 负责，
            // 拖选时才能跟手指走（见 followNavPill）
            addView(tile)
            addView(label(name, 10.5f,
                if (sel) navSelectedText() else navUnselectedText(), sel).also { navLabels.add(it) }.apply {
                gravity = Gravity.CENTER
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                val fs = resources.configuration.fontScale
                if (fs > 1f) textSize = 10.5f / fs
                fitSingleLine(this, 7f) })
            setOnClickListener { if (tab != i) showTab(i, true) }
        }
        navBar.addView(item)
        // 不再给选中图标单独播弹跳：放大由统一 progress 驱动，
        // 另播 400ms 弹跳与页面/药丸时钟不一致，看着就是不同步
    }
    // 药丸落位：切页（点按/横滑/拖选松手）从当前位置滑到新选中项，
    // 同页重建（换主题等）直接贴齐不动画
    val switched = navPrevTab in 0..3 && navPrevTab != tab
    navPrevTab = tab
    if (navPillReady()) {
        val a = accent(this@buildNav)
        navPill.background = liquidPill(a)
        placeNavPill(switched) }
}

/** 药丸贴齐当前选中项。animate 时走统一 progress 动画
 *  （药丸/波浪/放大/选中色同帧），不再药丸 340ms、波浪
 *  350ms、放大 260ms 各播各的。 */
internal fun MainActivity.placeNavPill(animate: Boolean) {
    if (!navPillReady()) return
    if (navProgressAnimator?.isRunning == true || navHoldProgress ||
        pageDragging || pageSettling) return
    val item = navBar.getChildAt(tab) ?: return
    if (item.width <= 0 || navBar.width <= 0) {
        // 退出重进时 showTab 在首帧布局前调用、navBar 还没 attach：
        // postOnAnimation 未 attach 时会排队到 attach 后执行，不能
        // 因 isAttachedToWindow=false 就丢掉这次落位，否则药丸
        // 停在默认第 0 项、与恢复的页面不对应
        if (navWrap.visibility == View.VISIBLE)
            navBar.postOnAnimation { placeNavPill(animate) }
        return }
    if (animate && kotlin.math.abs(navProgress - tab) > 0.001f) {
        animateNavProgressTo(tab.toFloat()); return }
    syncNavToPageProgress(tab.toFloat(), 0f)
}

/** 统一 progress 动画：从当前 navProgress（手指/页面所在处）
 *  滑到目标，时长按距离走。点按、拖选松手、取消回位共用，
 *  起点不弹回旧页。showTab 切页时由它自己的动画同时驱动
 *  页面位移，不走这里。 */
internal fun MainActivity.animateNavProgressTo(target: Float) {
    val from = navProgress
    val dist = kotlin.math.abs(target - from)
    if (dist < 0.001f) { syncNavToPageProgress(target, 0f); return }
    navProgressAnimator?.cancel()
    navProgressAnimator = android.animation.ValueAnimator
        .ofFloat(from, target).apply {
            duration = (140 + 240 * dist).toLong().coerceIn(140, 380)
            interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
            addUpdateListener {
                val f = it.animatedFraction
                syncNavToPageProgress(it.animatedValue as Float,
                    kotlin.math.sin(Math.PI.toFloat() * f)) }
            addListener(object :
                android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(
                    a: android.animation.Animator) {
                    syncNavToPageProgress(target, 0f) }
            })
            start() }
}

/** 拖选跟手：手指 x 换算成连续 progress 后走同一条
 *  syncNavToPageProgress，药丸中心=手指、放大峰值=手指、
 *  波浪选中段=手指、选中色按同一进度渐变，不再各算各的。 */
internal fun MainActivity.followNavPill(rawX: Float) {
    if (!navPillReady() || navBar.childCount != 4) return
    val first = navBar.getChildAt(0)
    val last = navBar.getChildAt(3)
    if (first.width <= 0) return
    val minCx = navBarScreenLeft + first.left + first.width / 2f
    val maxCx = navBarScreenLeft + last.left + last.width / 2f
    if (maxCx <= minCx) return
    val progress = (rawX.coerceIn(minCx, maxCx) - minCx) /
        (maxCx - minCx) * 3f
    navHover = kotlin.math.round(progress).toInt().coerceIn(0, 3)
    syncNavToPageProgress(progress, 1f)
}

/** 底栏图标/文字着色：active 项主题色+粗体，其余灰色。 */
internal fun MainActivity.tintNav(active: Int) {
    val a = accent(this)
    // 直接改色后作废逐帧着色缓存，免得 syncNav 以为颜色没变而略过
    navTintCache.fill(Int.MIN_VALUE); navLabelCache.fill(Int.MIN_VALUE)
    navIcons.forEachIndexed { i, icon ->
        icon.setTint(if (i == active) a else gray) }
    navLabels.forEachIndexed { i, tv ->
        tv.setTextColor(if (i == active) navSelectedText()
            else navUnselectedText())
        tv.typeface = widgetTypeface(this, i == active) }
}

/** 两色按权重插值（选中色随页面进度渐变，不二值跳变）。 */
internal fun blendNavColor(from: Int, to: Int, w: Float): Int {
    val t = w.coerceIn(0f, 1f)
    fun ch(shift: Int): Int {
        val a = (from shr shift) and 0xFF; val b = (to shr shift) and 0xFF
        return (a + (b - a) * t).toInt().coerceIn(0, 255) }
    return android.graphics.Color.argb(255, ch(16), ch(8), ch(0))
}

/** 底栏绑页面滑动进度：progress 是连续页码（0..3，拖一半=0.5）。
 *  药丸位置/拉伸、图标放大、选中色全部由 progress 这一帧算出，
 *  不单独播底栏动画——页面到哪底栏到哪，吸附动画每帧调用即可。
 *  magnifyAmp 吸附时随动画进度衰减到 0，落定瞬间图标已回位，
 *  不再页面先到、底栏再播 260ms 回位动画慢半拍。 */
internal fun MainActivity.syncNavToPageProgress(progress: Float,
    magnifyAmp: Float = 1f) {
    // 先记进度再判布局：退出重进恢复非 0 页时，showTab 在首帧
    // 布局前调用这里，旧版宽度为 0 直接 return、navProgress 仍
    // 是默认 0，布局回调再按 0 落位，页面与底栏就不对应了。
    // 波浪同理先记，布局后 setupNavPillFade 按 navProgress 补齐
    val p = progress.coerceIn(0f, 3f)
    navProgress = p
    if (navWaveReady()) navWave.setProgressDirect(p)
    if (!navPillReady() || navBar.childCount != 4) return
    // 胶囊屏幕左缘只在按下/布局时刷新（见 handleNavSwipe 与
    // setupNavPillFade）：拖动中胶囊不动，每帧 getLocationOnScreen
    // 是纯抢帧，快滑掉帧看着就是页面与底栏不同步
    val first = navBar.getChildAt(0)
    if (first.width <= 0) return
    if (navPill.width != first.width || navPill.height != first.height)
        navPill.layoutParams = FrameLayout.LayoutParams(
            first.width, first.height)
    val lo = p.toInt().coerceIn(0, 2); val frac = p - lo
    fun centerX(i: Int): Float {
        val item = navBar.getChildAt(i)
        return navBar.left + item.left + item.width / 2f }
    // 药丸中心严格按 progress 插值：页面滑多少比例药丸走多少，
    // 与选中色/放大峰值同一进度，不打折、不慢半格。不抢眼靠
    // 下面的弱拉伸（0.05）与放大收敛（0.65），不靠位置缩短。
    val cx = centerX(lo) + (centerX(lo + 1) - centerX(lo)) * frac
    navPill.animate().cancel(); navPillAnimating = false
    navPill.pivotX = navPill.width / 2f
    // 拉伸减弱：0.14->0.05，只留一点液态感，不再横向窜
    navPill.scaleX = 1f + 0.05f * kotlin.math.sin(
        Math.PI.toFloat() * frac) * magnifyAmp.coerceIn(0f, 1f)
    navPill.x = cx - navPill.width / 2f
    navPill.y = (navBar.top + first.top).toFloat()
    // 选中色按距 progress 的权重渐变，粗体跟最近项。
    // accent/对比度色缓存：旧版每帧读 prefs+跑两遍对比度
    // 循环（每步 pow），拖动每帧白烧主线程预算
    val nearest = kotlin.math.round(p).toInt()
    val dark = isDark(); val a0 = accent(this)
    val key = (a0.toLong() shl 1) or (if (dark) 1L else 0L)
    if (key != navColorCacheKey) {
        navColorCacheKey = key
        navColorCache = intArrayOf(a0, navUnselectedText(),
            navSelectedText()) }
    val a = navColorCache[0]
    // 着色量化+缓存：setTint/setTextColor 每调一次就 invalidate
    // 一次，快滑逐帧 8 次重绘请求与页面位移抢帧。权重按
    // 1/24 量化、颜色没变不重设，肉眼无差、重绘请求大减
    fun qw(w: Float) = kotlin.math.round(w * 24f) / 24f
    navIcons.forEachIndexed { i, icon ->
        val w = qw((1f - kotlin.math.abs(p - i)).coerceIn(0f, 1f))
        val c = blendNavColor(gray, a, w)
        if (navTintCache[i] != c) { navTintCache[i] = c; icon.setTint(c) } }
    val unText = navColorCache[1]; val selText = navColorCache[2]
    navLabels.forEachIndexed { i, tv ->
        val w = qw((1f - kotlin.math.abs(p - i)).coerceIn(0f, 1f))
        val c = blendNavColor(unText, selText, w)
        if (navLabelCache[i] != c) {
            navLabelCache[i] = c; tv.setTextColor(c) } }
    // 粗体只在最近项变化时设：每帧 setTypeface 会触发文字
    // requestLayout，快滑时与页面位移抢帧、看着不跟手
    if (nearest != navSyncNearest) {
        navSyncNearest = nearest
        navLabels.forEachIndexed { i, tv ->
            tv.typeface = widgetTypeface(this, i == nearest) } }
    // 放大峰值对准药丸中心；页面滑动时放大压到 0.65 不抢眼，
    // 且用缓存的 navBarScreenLeft，不再每帧 getLocationOnScreen
    dockMagnify(navBarScreenLeft - navBar.left + cx,
        magnifyAmp * 0.65f, navBarScreenLeft)
    // 波浪大振幅段与药丸同一 progress 同帧同步，持续流动不停
    if (navWaveReady()) navWave.setProgressDirect(p)
}

/** 胶囊下方渐隐底衬：页面背景渐变底部色由透明渐到不透明，
 *  滚进距底 12dp 缝里和胶囊两侧的内容淡出，不露半截字。
 *  底衬在 navWrap 之下、content 之上，采样只画 content，
 *  胶囊正身后真虚化不受影响；深色用深色页底色同步。 */
internal fun MainActivity.navFadeDrawable(): GradientDrawable {
    val end = if (isDark()) Color.parseColor("#0B0B0C")
        else Color.parseColor("#E2EBF2")
    fun a(alpha: Int) = Color.argb(alpha,
        Color.red(end), Color.green(end), Color.blue(end))
    // 不再到底完全不透明：旧版 44dp 高、底部 alpha 255 在胶囊
    // 下方形成一条白条；现在铺满底栏带高、底部只到 205，
    // 与页面渐变底色衔接，胶囊下方不再另加波浪线
    return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(a(0), a(36), a(110), a(205)))
}

/** Dock 放大：手指离图标越近放得越大并上浮，邻居跟着微微放大，
 *  像桌面 Dock 的悬停放大；fingerX 为 null 时全部回位。
 *  宽胶囊里图标间距约 93dp，曲线必须够宽够高才看得出：
 *  sigma 80dp、峰值 1.55 倍（邻居约 1.14 倍）；旧的 sigma 52dp/
 *  1.4 倍是窄 Dock 的参数，搬过来邻居只动 1.6%、主图标也不明显。
 *  pivot 取 tile 中心、上浮 (scale-1)*6dp：旧版 pivot 在 tile
 *  底边，峰值 1.55 倍时图标顶探出胶囊上沿约 4dp，鲸鱼喷水
 *  和左端图标都像被胶囊切掉（最右/最左最明显）。中心轴放大
 *  峰值图标顶仍在胶囊内约 6dp、底离文字约 2dp，两端完整。 */
internal fun MainActivity.dockMagnify(fingerX: Float?, amp: Float = 1f,
    knownLeft: Int = Int.MIN_VALUE) {
    // 中心按当前屏幕位置算（含胶囊轻移），不能用按下时缓存的左缘，
    // 否则胶囊一移放大峰值就偏离手指；页面滑动时胶囊不动，
    // 调用方传 knownLeft 省掉每帧 getLocationOnScreen 抢帧
    val left = if (knownLeft != Int.MIN_VALUE) knownLeft else {
        val loc = IntArray(2); navBar.getLocationOnScreen(loc); loc[0] }
    navBarScreenLeft = left
    navTiles.forEachIndexed { i, tile ->
        val item = navBar.getChildAt(i) ?: return@forEachIndexed
        val center = left + item.left + item.width / 2f
        val scale = if (fingerX == null) 1f else {
            val d = (fingerX - center) / dp(80).toFloat()
            1f + 0.55f * amp.coerceIn(0f, 1f) * kotlin.math.exp(-d * d) }
        tile.pivotX = tile.width / 2f
        tile.pivotY = tile.height / 2f
        tile.translationZ = (scale - 1f) * dp(12)
        if (fingerX == null) {
            tile.animate().scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(260)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()
        } else {
            // 直接跟手设值，不走 90ms 动画：真机 MOVE 每帧重启
            // ViewPropertyAnimator，放大永远追不上手指，像没放大；
            // 慢拖停顿才显出来就是这个原因
            tile.animate().cancel()
            tile.scaleX = scale; tile.scaleY = scale
            tile.translationY = -(scale - 1f) * dp(6) } }
}

/** 底栏手势（Dock 式）：点按切页；按住拖动图标放大拖选、松手落到
 *  指下页签；快速横滑切相邻页（左滑下一页、右滑上一页）。 */
internal fun MainActivity.handleNavSwipe(ev: MotionEvent,
    superDispatch: (MotionEvent) -> Boolean): Boolean {
    if (navReady && navWrap.visibility == View.VISIBLE) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val loc = IntArray(2); navBar.getLocationOnScreen(loc)
                val barLoc = IntArray(2); navBar.getLocationOnScreen(barLoc)
                navBarScreenLeft = barLoc[0]
                // 胶囊变窄后命中区四周放宽一点，手指不必瞄准
                navTouching = ev.rawX >= loc[0] &&
                    ev.rawX <= loc[0] + navBar.width &&
                    ev.rawY >= loc[1] - dp(12) &&
                    ev.rawY <= loc[1] + navBar.height + dp(10)
                navTouchX = ev.rawX; navTouchY = ev.rawY
                navSwiped = false; navScrubbing = false
                navDownAt = ev.eventTime
                if (navTouching) {
                    // 按压液态形变：整胶囊微压扁，松手过冲回弹
                    navWrap.pivotY = navWrap.height.toFloat()
                    // 横胀只 1.002：navWrap 全宽缩放，1.006 会把
                    // 胶囊两端推出约 1.1dp、吃掉 16dp 边距像溢出
                    navWrap.animate().scaleY(0.975f).scaleX(1.002f)
                        .setDuration(120).start()
                    // 按下只放大指下图标，药丸留在当前页：旧版按下
                    // 药丸瞬移到手指、页面不动，松手页面才滑，
                    // 两者错开；拖动进拖选后药丸才跟手，点按松手
                    // 药丸与页面同帧一起滑到新页
                    navHover = dockHoverIndex(ev.rawX)
                    dockMagnify(ev.rawX) } }
            MotionEvent.ACTION_MOVE -> if (navTouching && !navSwiped) {
                val dx = ev.rawX - navTouchX
                val dy = ev.rawY - navTouchY
                // 按下横拖立即进入放大拖选，不再等 180ms：真机
                // 自然手势是按住就拖，等时限期间胶囊横移把图标
                // 带离手指、放大峰值对不上，看着就是拖选没了。
                // 页面区横滑切页已由 PageDrag 负责，底栏只做拖选；
                // 只有横贯整条的快甩才切相邻页（见 fastSwipe）。
                if (kotlin.math.abs(dx) > dp(6) &&
                    kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f)
                    navScrubbing = true
                // 胶囊本身不横移：旧版轻跟 0.12 倍（最多 10dp），
                // 药丸/图标视觉位置比手指多走这段、放大峰值对不准，
                // 真机看着就是底栏跟手不同步；液态感交给药丸拉伸
                navWrap.translationX = 0f
                followNavPill(ev.rawX) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (navTouching) {
                    // 按压形变快速收回，不再 420ms 过冲回弹与
                    // 切页动画错开；放大回位由统一 progress 衰减，
                    // 不再 dockMagnify(null) 另播 260ms
                    navWrap.animate().scaleY(1f).scaleX(1f).setDuration(160)
                        .setInterpolator(
                            android.view.animation.DecelerateInterpolator())
                        .start()
                    navWrap.translationX = 0f }
                val wasSwiped = navSwiped; val wasTouching = navTouching
                // 底栏快速横滑：跟手拖完松手才吸附切相邻页，
                // 不再拖到一半中途跳页；按住超过拖选时限的走拖选
                val swipeDx = ev.rawX - navTouchX
                // 横贯整条底栏的快甩才切相邻页；普通拖动一律是
                // 放大拖选落指下页签，不再被快滑抢走
                val fastSwipe = navTouching &&
                    ev.actionMasked == MotionEvent.ACTION_UP &&
                    ev.eventTime - navDownAt < 220 &&
                    kotlin.math.abs(swipeDx) > dp(160)
                val consumed = navSwiped || fastSwipe ||
                    (navTouching && navScrubbing &&
                        ev.actionMasked == MotionEvent.ACTION_UP)
                val pick = navHover
                navTouching = false; navSwiped = false; navScrubbing = false
                if (fastSwipe) {
                    val cancel = MotionEvent.obtain(ev).apply {
                        action = MotionEvent.ACTION_CANCEL }
                    superDispatch(cancel); cancel.recycle()
                    val target = (tab + if (swipeDx < 0) 1 else -1)
                        .coerceIn(0, 3)
                    if (target != tab) showTab(target, true)
                    else animateNavProgressTo(tab.toFloat())
                    return true }
                if (consumed) {
                    // 拖选松手：取消子项点按，自己切到指下页签；
                    // 快速横滑已切过相邻页，松手不能再按按下位置落页，
                    // 否则会二次跳页（滑到主题调色又被带去桌面预览）
                    val cancel = MotionEvent.obtain(ev).apply {
                        action = MotionEvent.ACTION_CANCEL }
                    superDispatch(cancel); cancel.recycle()
                    if (!wasSwiped && pick in 0..3 && pick != tab)
                        showTab(pick, true) // buildNav 把药丸滑到落页项
                    else if (!wasSwiped)
                        // 拖回原页/取消：从手指处滑回选中项
                        animateNavProgressTo(tab.toFloat())
                    return true }
                if (wasTouching && !wasSwiped) {
                    // 点按：不抢播回位动画。click 随后触发 showTab，
                    // 从手指所在 progress 直接滑到新页；点的是当前页
                    // 或松手在项外没触发 click 时，post 后发现没在
                    // 切页，再从手指处滑回选中项
                    val t = tab
                    navBar.post {
                        if (tab == t &&
                            navProgressAnimator?.isRunning != true &&
                            !pageDragging && !pageSettling)
                            animateNavProgressTo(t.toFloat()) } } } } }
    return superDispatch(ev)
}

/** 手指 x 落在哪个图标上（胶囊外钳到最近的端部图标）。 */
internal fun MainActivity.dockHoverIndex(rawX: Float): Int {
    var best = 0; var bestDist = Float.MAX_VALUE
    for (i in 0 until navBar.childCount) {
        val item = navBar.getChildAt(i)
        val center = navBarScreenLeft + item.left + item.width / 2f
        val dist = kotlin.math.abs(rawX - center)
        if (dist < bestDist) { bestDist = dist; best = i } }
    return best
}

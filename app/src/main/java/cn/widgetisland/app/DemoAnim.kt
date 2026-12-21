package cn.widgetisland.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// 详情页里的程序动画：不用图片文件，Canvas 逐帧画，
// 把海洋/贴纸/工牌/每日一句/运势/转盘在桌面上的样子动起来给用户看。
// 离开页面（视图脱离窗口）自动停，不耗电。

internal fun MainActivity.demoSection(w: MainActivity.W, instanceId: Int = -1): LinearLayout =
    // 配置页里读这个实例自己的设置（场景/贴纸包等），详情页读全局默认
    withWidgetInstance(instanceId) { demoSectionInner(w, instanceId) }

private fun MainActivity.demoSectionInner(w: MainActivity.W, instanceId: Int): LinearLayout {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    if (w.id !in SHELL_WIDGET_IDS) {
        box.visibility = View.GONE
        return box
    }
    val p = withWidgetInstance(instanceId) { prefs(this) }
    val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(java.util.Date())
    var big = w.name
    var sub = ""
    var items: List<String> = emptyList()
    var wheelPalette = "rainbow"
    when (w.id) {
        "ocean" -> {
            val scene = OCEAN_SCENES[oceanSceneIndex(this)]
            big = "${scene.emoji} ${scene.name}"; sub = scene.tip
            items = OCEAN_SCENES.map { it.emoji }
        }
        "sticker" -> {
            val pack = stickerPack(this)
            val idx = Math.floorMod(p.getInt("sticker_idx", 0), pack.third.size)
            val custom = p.getString("sticker_custom", "") ?: ""
            big = custom.ifBlank { pack.third[idx].first }
            sub = if (custom.isNotBlank()) "我的贴纸" else pack.second
            items = if (custom.isNotBlank()) listOf(custom)
                else pack.third.map { it.first }
        }
        "badge" -> {
            big = (p.getString("badge_name", "蓝鲸") ?: "蓝鲸")
                .ifBlank { "蓝鲸" }.take(8)
            sub = (p.getString("badge_company", "蓝鲸小岛") ?: "") + " · " +
                (p.getString("badge_status", "在岗") ?: "在岗")
            items = listOf(
                p.getString("badge_title", "桌面岛主") ?: "",
                p.getString("badge_no", "NO.001") ?: "")
        }
        "quote" -> {
            val list = quoteList(this).ifEmpty { QUOTES }
            val cur = currentQuote(this) ?: list[0]
            val start = list.indexOf(cur).coerceAtLeast(0)
            items = (0 until 3).map { list[(start + it) % list.size].first }
            big = cur.first; sub = cur.second
        }
        "lottery" -> {
            val drawn = p.getString("lot_day", "") == today
            val f = FORTUNE_LIST[Math.floorMod(p.getInt("lot_idx", 0), FORTUNE_LIST.size)]
            big = if (drawn) "${f.emoji} ${f.level}" else "今日运势"
            sub = if (drawn) "宜${f.good} · 忌${f.bad}" else "点桌面组件抽一签"
            items = FORTUNE_LIST.map { it.level }
        }
        "decision" -> {
            val state = decisionState(this)
            big = when {
                state.options.size < 2 -> "先去添加选项"
                state.result.isNotEmpty() -> state.result
                else -> "点我抽一个" }
            sub = state.title
            items = state.options; wheelPalette = state.palette
        }
    }
    val caption = when (w.id) {
        "ocean" -> "点桌面组件换场景，共 ${OCEAN_SCENES.size} 个；可跟随时间自动换，副标题带月相。"
        "sticker" -> "点桌面贴纸换一张，三包共 36 张，也能写自己的。"
        "badge" -> "桌面上能打卡、换状态，姓名部门工号都能改。"
        "quote" -> "48 句分四类，点桌面换一句，喜欢的能收藏，也能写自己的。"
        "lottery" -> "每天抽一签，带宜忌和幸运色，连抽天数会记着。"
        else -> "点桌面转盘转动，停在哪格选哪个，不连抽同一个。"
    }
    box.addView(label("动起来看看", 13f, ink, true)
        .apply { setPadding(0, dp(18), 0, dp(9)) })
    box.addView(DemoAnimView(this, w.id,
        Color.parseColor(w.c1), Color.parseColor(w.c2), big, sub, items,
        wheelPalette).apply {
        layoutParams = LinearLayout.LayoutParams(-1, dp(150))
        contentDescription = "${w.name}效果动画：$caption"
    })
    box.addView(label(caption, 12f, gray).apply {
        setPadding(0, dp(9), 0, 0); setLineSpacing(0f, 1.35f) })
    return box
}

class DemoAnimView(
    context: Context,
    private val kind: String,
    private val c1: Int,
    private val c2: Int,
    private val big: String,
    private val sub: String,
    private val items: List<String>,
    private val wheelPalette: String = "rainbow"
) : View(context) {
    private val density = resources.displayMetrics.density
    private fun d(v: Float) = v * density
    // 从动画中段起步：第一帧就有内容，不先闪一屏空白（每日一句）
    private var phase = 0.18f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; color = Color.WHITE }
    private var bgShader: LinearGradient? = null
    private val clipPath = Path()
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = when (kind) {
            "ocean" -> 5200L; "decision" -> 3800L
            "lottery" -> 3600L; else -> 3400L }
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.RESTART
        interpolator = LinearInterpolator()
        // 相位整体偏移 0.32：第一帧就落在动画中段，不闪空白
        addUpdateListener {
            phase = (0.18f + it.animatedValue as Float) % 1f; invalidate() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isRunning) animator.start()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            if (isAttachedToWindow && !animator.isRunning) animator.start()
        } else animator.cancel()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bgShader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            c1, c2, Shader.TileMode.CLAMP)
        clipPath.reset()
        clipPath.addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()),
            d(24f), d(24f), Path.Direction.CW)
    }

    private fun centerText(canvas: Canvas, text: String, x: Float, y: Float,
                           sizeDp: Float, color: Int = Color.WHITE,
                           bold: Boolean = false, alpha: Int = 255) {
        textPaint.textSize = d(sizeDp)
        textPaint.color = color
        textPaint.alpha = alpha.coerceIn(0, 255)
        textPaint.isFakeBoldText = bold
        canvas.drawText(text, x, y, textPaint)
        textPaint.alpha = 255
    }

    private fun sparkle(canvas: Canvas, x: Float, y: Float, r: Float, alpha: Int) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.alpha = alpha.coerceIn(0, 255)
        val path = Path().apply {
            moveTo(x, y - r); quadTo(x, y, x + r, y)
            quadTo(x, y, x, y + r); quadTo(x, y, x - r, y)
            quadTo(x, y, x, y - r); close() }
        canvas.drawPath(path, paint)
        paint.alpha = 255
    }

    private fun sparkles(canvas: Canvas, w: Float, h: Float, t: Float) {
        val pts = listOf(
            0.14f to 0.24f, 0.84f to 0.2f, 0.72f to 0.78f,
            0.22f to 0.82f, 0.92f to 0.55f, 0.06f to 0.58f)
        pts.forEachIndexed { i, (fx, fy) ->
            val tw = 0.5f + 0.5f * sin((t * 2 + i * 0.37f) * 2 * PI).toFloat()
            sparkle(canvas, w * fx, h * fy, d(4f + 5f * tw),
                (70 + 170 * tw).toInt()) }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0 || h <= 0) return
        canvas.save()
        canvas.clipPath(clipPath)
        paint.style = Paint.Style.FILL
        paint.shader = bgShader
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        // 右上柔光
        paint.color = Color.WHITE; paint.alpha = 36
        canvas.drawCircle(w * 0.92f, -h * 0.18f, h * 0.62f, paint)
        paint.alpha = 255
        when (kind) {
            "ocean" -> drawOcean(canvas, w, h)
            "sticker" -> drawSticker(canvas, w, h)
            "badge" -> drawBadge(canvas, w, h)
            "quote" -> drawQuote(canvas, w, h)
            "lottery" -> drawLottery(canvas, w, h)
            "decision" -> drawDecision(canvas, w, h)
            else -> centerText(canvas, big, w / 2, h / 2, 24f, bold = true)
        }
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d(1f)
        paint.color = Color.WHITE; paint.alpha = 70
        canvas.drawPath(clipPath, paint)
        paint.alpha = 255
    }

    private fun drawOcean(canvas: Canvas, w: Float, h: Float) {
        val t = phase
        // 太阳沿弧线移动
        val sunX = w * (0.16f + 0.68f * t)
        val sunY = h * (0.42f - 0.26f * sin(t * PI).toFloat())
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#FFE9A8"); paint.alpha = 90
        canvas.drawCircle(sunX, sunY, d(30f), paint)
        paint.alpha = 255
        canvas.drawCircle(sunX, sunY, d(17f), paint)
        // 气泡上升
        paint.color = Color.WHITE
        for (i in 0 until 7) {
            val bx = w * (0.1f + i * 0.13f)
            val by = h - ((t + i * 0.17f) % 1f) * h * 0.72f
            paint.alpha = 90
            canvas.drawCircle(bx, by, d(2.5f + (i % 3) * 1.6f), paint)
        }
        paint.alpha = 255
        // 三层波浪
        val layers = listOf(
            Triple(0.58f, 52, 0f), Triple(0.68f, 84, 2.1f), Triple(0.8f, 128, 4.2f))
        for ((baseY, alpha, off) in layers) {
            val path = Path()
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w) {
                val y = h * baseY +
                    sin((x / w * 2.2f + t * 2 + off) * 2 * PI).toFloat() * d(7f)
                if (x == 0f) path.lineTo(x, y) else path.lineTo(x, y)
                x += d(8f)
            }
            path.lineTo(w, h); path.close()
            paint.color = Color.WHITE; paint.alpha = alpha
            canvas.drawPath(path, paint)
        }
        paint.alpha = 255
        val bob = sin(t * 2 * PI).toFloat() * d(6f)
        centerText(canvas, "🐳", w * 0.5f, h * 0.62f + bob, 44f)
        centerText(canvas, big, w / 2, d(30f), 17f, bold = true)
        centerText(canvas, sub, w / 2, d(52f), 12f,
            alpha = 205)
    }

    private fun drawSticker(canvas: Canvas, w: Float, h: Float) {
        val list = items.ifEmpty { listOf(big) }
        val seg = phase * list.size
        val idx = seg.toInt() % list.size
        val local = seg - seg.toInt()
        val bounce = abs(sin(local * PI)).toFloat()
        val cx = w / 2; val cy = h * 0.52f - bounce * d(22f)
        // 影子随弹跳缩放
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK; paint.alpha = (70 - bounce * 34).toInt()
        canvas.drawOval(RectF(cx - d(38f) * (1 - bounce * 0.3f), h * 0.8f,
            cx + d(38f) * (1 - bounce * 0.3f), h * 0.8f + d(12f)), paint)
        paint.alpha = 255
        // 虚线圈慢慢转
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d(2f)
        paint.color = Color.WHITE; paint.alpha = 130
        val r = d(52f)
        for (i in 0 until 12) {
            val start = phase * 360f + i * 30f
            canvas.drawArc(RectF(cx - r, h * 0.5f - r, cx + r, h * 0.5f + r),
                start, 16f, false, paint)
        }
        paint.alpha = 255; paint.style = Paint.Style.FILL
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(sin(local * 2 * PI).toFloat() * 9f)
        val scale = 0.92f + bounce * 0.16f
        canvas.scale(scale, scale)
        centerText(canvas, list[idx], 0f, d(26f), 62f)
        canvas.restore()
        sparkles(canvas, w, h, phase)
        centerText(canvas, sub, w / 2, h - d(16f), 12.5f, alpha = 215)
    }

    private fun drawBadge(canvas: Canvas, w: Float, h: Float) {
        val cx = w / 2
        val cardW = w * 0.6f; val cardH = h * 0.7f
        val top = h * 0.2f
        // 挂绳
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = d(3f); paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.WHITE; paint.alpha = 180
        canvas.drawLine(cx - cardW * 0.28f, 0f, cx - d(8f), top + d(6f), paint)
        canvas.drawLine(cx + cardW * 0.28f, 0f, cx + d(8f), top + d(6f), paint)
        paint.alpha = 255
        canvas.save()
        canvas.translate(cx, top + cardH / 2)
        canvas.rotate(sin(phase * 2 * PI).toFloat() * 2.2f)
        val card = RectF(-cardW / 2, -cardH / 2, cardW / 2, cardH / 2)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRoundRect(card, d(16f), d(16f), paint)
        // 顶部色带
        canvas.save()
        val clip = Path().apply {
            addRoundRect(card, d(16f), d(16f), Path.Direction.CW) }
        canvas.clipPath(clip)
        paint.color = c2
        canvas.drawRect(card.left, card.top, card.right, card.top + d(16f), paint)
        // 高光扫过
        val shineX = card.left + (phase * 1.4f % 1.2f) * cardW
        paint.color = Color.WHITE; paint.alpha = 70
        canvas.save(); canvas.rotate(20f)
        canvas.drawRect(shineX, card.top - cardH, shineX + d(18f),
            card.bottom + cardH, paint)
        canvas.restore(); paint.alpha = 255
        canvas.restore()
        // 头像
        paint.color = Color.parseColor("#E3F2FD")
        canvas.drawCircle(-cardW * 0.3f, -cardH * 0.08f, d(24f), paint)
        centerText(canvas, "🐳", -cardW * 0.3f, -cardH * 0.08f + d(11f), 26f)
        // 状态点呼吸
        val pulse = 0.5f + 0.5f * sin(phase * 4 * PI).toFloat()
        paint.color = Color.parseColor("#22A06B"); paint.alpha = 90
        canvas.drawCircle(cardW * 0.38f, -cardH * 0.34f,
            d(6f + 5f * pulse), paint)
        paint.alpha = 255
        canvas.drawCircle(cardW * 0.38f, -cardH * 0.34f, d(5f), paint)
        val inkColor = Color.parseColor("#1D1D1F")
        val grayColor = Color.parseColor("#6E6E73")
        textPaint.textAlign = Paint.Align.LEFT
        centerText(canvas, big, -cardW * 0.08f, -cardH * 0.02f, 21f,
            inkColor, bold = true)
        centerText(canvas, items.getOrElse(0) { "" },
            -cardW * 0.08f, cardH * 0.2f, 13f, grayColor)
        textPaint.textAlign = Paint.Align.CENTER
        centerText(canvas, sub, 0f, cardH * 0.4f, 12f, grayColor)
        canvas.restore()
    }

    private fun drawQuote(canvas: Canvas, w: Float, h: Float) {
        centerText(canvas, "“", w * 0.14f, h * 0.42f, 64f, alpha = 110)
        val list = items.ifEmpty { listOf(big) }
        val seg = phase * list.size
        val idx = seg.toInt() % list.size
        val local = seg - seg.toInt()
        val alpha = when {
            local < 0.18f -> (local / 0.18f * 255).toInt()
            local > 0.82f -> ((1f - local) / 0.18f * 255).toInt()
            else -> 255 }
        val rise = (1f - (local / 0.18f).coerceAtMost(1f)) * d(14f)
        // 句子按宽度拆两行
        val text = list[idx]
        val mid = (text.length + 1) / 2
        val lines = if (text.length > 11)
            listOf(text.substring(0, mid), text.substring(mid))
            else listOf(text)
        lines.forEachIndexed { i, line ->
            centerText(canvas, line, w / 2,
                h * 0.46f + i * d(30f) + rise, 21f, bold = true, alpha = alpha) }
        centerText(canvas, "— $sub", w / 2, h * 0.46f + lines.size * d(30f) + d(8f),
            12.5f, alpha = (alpha * 0.8f).toInt())
        // 进度点
        for (i in list.indices) {
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.alpha = if (i == idx) 255 else 80
            canvas.drawCircle(w / 2 + (i - (list.size - 1) / 2f) * d(16f),
                h - d(18f), if (i == idx) d(4f) else d(3f), paint)
        }
        paint.alpha = 255
    }

    private fun drawLottery(canvas: Canvas, w: Float, h: Float) {
        val cx = w / 2
        sparkles(canvas, w, h, phase)
        // 签筒摇晃
        val shake = if (phase < 0.45f)
            sin(phase / 0.45f * 6 * PI).toFloat() * 7f else 0f
        canvas.save()
        canvas.translate(cx, h * 0.78f)
        canvas.rotate(shake)
        // 签条
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (i in -3..3) {
            paint.strokeWidth = d(5f)
            paint.color = Color.parseColor("#F2C879")
            val sway = sin((phase * 3 + i * 0.4f) * 2 * PI).toFloat() * d(3f)
            canvas.drawLine(i * d(11f), -h * 0.34f,
                i * d(13f) + sway, -h * 0.52f - abs(i) * d(2f), paint)
            paint.color = Color.parseColor("#D64545")
            canvas.drawCircle(i * d(13f) + sway,
                -h * 0.52f - abs(i) * d(2f), d(3.5f), paint)
        }
        // 签筒
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#8A3B12")
        val tube = RectF(-d(46f), -h * 0.36f, d(46f), 0f)
        canvas.drawRoundRect(tube, d(10f), d(10f), paint)
        paint.color = Color.parseColor("#C73E7A")
        canvas.drawRoundRect(RectF(tube.left, tube.top, tube.right,
            tube.top + d(16f)), d(8f), d(8f), paint)
        centerText(canvas, "签", 0f, -h * 0.12f, 24f, bold = true)
        canvas.restore()
        // 抽出的签卡升起
        val riseP = ((phase - 0.45f) / 0.3f).coerceIn(0f, 1f)
        val ease = 1f - (1f - riseP) * (1f - riseP)
        if (riseP > 0f) {
            val cardW = w * 0.52f; val cardH = d(52f)
            val cy = h * 0.62f - ease * h * 0.34f
            val fade = if (phase > 0.92f)
                ((1f - phase) / 0.08f * 255).toInt() else 255
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#FFF9EE"); paint.alpha = fade
            canvas.drawRoundRect(
                RectF(cx - cardW / 2, cy - cardH / 2, cx + cardW / 2, cy + cardH / 2),
                d(12f), d(12f), paint)
            paint.alpha = 255
            centerText(canvas, big, cx, cy + d(7f), 19f,
                Color.parseColor("#8A3B12"), bold = true, alpha = fade)
            if (phase > 0.75f) centerText(canvas, sub, cx, cy + cardH / 2 + d(20f),
                12f, alpha = fade)
        } else {
            centerText(canvas, "摇一摇，抽一签", cx, d(28f), 14f, alpha = 220)
        }
    }

    private fun drawDecision(canvas: Canvas, w: Float, h: Float) {
        // 决策转盘动画：与桌面同一张转盘位图，前 72% 渐慢旋转，
        // 停在当前结果格，之后展示结果
        val list = items.ifEmpty { listOf(big) }
        val targetIdx = list.indexOf(big).coerceAtLeast(0)
        val rollP = (phase / 0.72f).coerceAtMost(1f)
        val ease = 1f - (1f - rollP) * (1f - rollP) * (1f - rollP)
        val angle = decisionWheelAngleFor(targetIdx, list.size) +
            720f * (ease - 1f)
        val wheel = decisionWheelBitmap(list.size, angle, 200,
            wheelPalette)
        val side = minOf(h * 0.68f, w * 0.42f)
        val left = (w - side) / 2f; val top = h * 0.08f
        paint.style = Paint.Style.FILL; paint.alpha = 255
        canvas.drawBitmap(wheel, null,
            RectF(left, top, left + side, top + side), paint)
        wheel.recycle()
        centerText(canvas, sub, w / 2, d(24f), 13f, alpha = 220)
        if (phase > 0.78f) {
            sparkles(canvas, w, h, phase)
            centerText(canvas, big, w / 2, h - d(14f), 17f,
                Color.parseColor("#FFD93D"), bold = true,
                alpha = (((phase - 0.78f) / 0.1f).coerceAtMost(1f) * 255).toInt())
        } else {
            centerText(canvas, "转动中…", w / 2, h - d(14f), 13f,
                alpha = 220)
        }
    }
}

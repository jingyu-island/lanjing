package cn.widgetisland.app

import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ============================================================
// 自由裁切：图片完整显示，裁切框四边四角可任意拖拉，
// 框内拖动移动整框，框外拖动移动图片，双指缩放图片。
// 选比例时拖边角保持比例；旋转/翻转后框跟着变换。
// 相框自选图、组件背景都先过这里。
// ============================================================

/** 裁切画布：可变裁切框 + 框外压暗 + 三分线 + 边角手柄。 */
class CropView(
    private val act: MainActivity,
    src: Bitmap
) : View(act) {
    /** 当前图（旋转/翻转后替换，旧图回收）。 */
    var bmp: Bitmap = src
        private set

    /** 宽高比（宽/高）；0 = 自由，任意矩形。 */
    var aspect: Float = 0f
        set(value) {
            field = value
            if (fitted && value > 0f) applyAspectRect()
            invalidate()
        }

    private var scale = 1f
    private var fitScale = 1f
    private var offX = 0f
    private var offY = 0f
    private var fitted = false
    /** 裁切框（视图坐标）。 */
    private val rect = RectF()

    private val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = 0x99000000.toInt() }
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = act.dp(2).toFloat()
        color = Color.WHITE }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = act.dp(1).toFloat()
        color = 0x66FFFFFF }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        strokeWidth = act.dp(4).toFloat(); color = Color.WHITE }
    private val handleShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        strokeWidth = act.dp(7).toFloat(); color = 0x66000000 }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL; color = Color.WHITE }

    private fun imageBounds() = RectF(offX, offY,
        offX + bmp.width * scale, offY + bmp.height * scale)

    /** 当前裁切框（副本，视图坐标）。 */
    fun cropRect(): RectF = RectF(rect)

    /** 框重置为整张图（留一点边，手柄好抓）。 */
    fun resetRect() {
        if (!fitted) return
        val b = imageBounds(); val inset = act.dp(6).toFloat()
        rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
        if (aspect > 0f) applyAspectRect()
        invalidate()
    }

    /** 初始：图片完整放进画布（四周留手柄空间），框覆盖整图。 */
    fun fit() = fit(null)

    private fun fit(normalized: RectF?) {
        if (width == 0 || height == 0) { fitted = false; return }
        val pad = act.dp(30).toFloat()
        fitScale = min((width - pad * 2) / bmp.width,
            (height - pad * 2) / bmp.height)
        scale = fitScale
        offX = (width - bmp.width * scale) / 2f
        offY = (height - bmp.height * scale) / 2f
        fitted = true
        if (normalized != null) {
            val b = imageBounds()
            rect.set(b.left + normalized.left * b.width(),
                b.top + normalized.top * b.height(),
                b.left + normalized.right * b.width(),
                b.top + normalized.bottom * b.height())
            clampRect()
        } else resetRect()
    }

    /** 旋转/翻转，跟系统相册一致；裁切框按同样变换映射，不丢选区。 */
    fun transform(degrees: Float, flipX: Boolean, flipY: Boolean) {
        val normalized = if (fitted) {
            val b = imageBounds()
            RectF((rect.left - b.left) / b.width(),
                (rect.top - b.top) / b.height(),
                (rect.right - b.left) / b.width(),
                (rect.bottom - b.top) / b.height())
        } else null
        val m = Matrix().apply {
            postScale(if (flipX) -1f else 1f, if (flipY) -1f else 1f)
            postRotate(degrees) }
        val out = try {
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        } catch (e: Throwable) { null } ?: return
        if (out !== bmp) { bmp.recycle(); bmp = out }
        var n = normalized
        if (n != null) {
            if (flipX) n = RectF(1f - n.right, n.top, 1f - n.left, n.bottom)
            if (flipY) n = RectF(n.left, 1f - n.bottom, n.right, 1f - n.top)
            n = when (degrees) {
                90f -> RectF(1f - n.bottom, n.left, 1f - n.top, n.right)
                -90f -> RectF(n.top, 1f - n.right, n.bottom, 1f - n.left)
                else -> n
            }
        }
        fit(n); invalidate()
    }

    /** 选了固定比例：框变成该比例下能放进图片的最大矩形（居中于原框）。 */
    private fun applyAspectRect() {
        val b = imageBounds()
        var w = b.width(); var h = w / aspect
        if (h > b.height()) { h = b.height(); w = h * aspect }
        val cx = rect.centerX(); val cy = rect.centerY()
        rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        // 平移进图片范围（尺寸已保证放得下）
        if (rect.left < b.left) rect.offset(b.left - rect.left, 0f)
        if (rect.right > b.right) rect.offset(b.right - rect.right, 0f)
        if (rect.top < b.top) rect.offset(0f, b.top - rect.top)
        if (rect.bottom > b.bottom) rect.offset(0f, b.bottom - rect.bottom)
    }

    private fun minSize() = min(act.dp(56).toFloat(),
        min(imageBounds().width(), imageBounds().height()))

    /** 框不许出图片、不许小于最小尺寸。 */
    private fun clampRect() {
        val b = imageBounds()
        // 极端长图显示宽小于最小框时 minSize 不能超过框本身，否则 coerceIn 下限>上限崩
        val m = minOf(minSize(), rect.width(), rect.height())
        if (rect.width() < m) rect.right = rect.left + m
        if (rect.height() < m) rect.bottom = rect.top + m
        if (rect.left < b.left) rect.offset(b.left - rect.left, 0f)
        if (rect.right > b.right) rect.offset(b.right - rect.right, 0f)
        if (rect.top < b.top) rect.offset(0f, b.top - rect.top)
        if (rect.bottom > b.bottom) rect.offset(0f, b.bottom - rect.bottom)
        // 图片比框还小时（缩放边界）直接贴合
        rect.left = max(rect.left, b.left); rect.top = max(rect.top, b.top)
        rect.right = min(rect.right, b.right); rect.bottom = min(rect.bottom, b.bottom)
    }

    /** 移动/缩放图片后，保证裁切框仍完整落在图片上。 */
    private fun clampImage() {
        scale = scale.coerceIn(fitScale, fitScale * 6f)
        val iw = bmp.width * scale; val ih = bmp.height * scale
        offX = if (iw >= rect.width())
            offX.coerceIn(rect.right - iw, rect.left)
        else rect.centerX() - iw / 2f
        offY = if (ih >= rect.height())
            offY.coerceIn(rect.bottom - ih, rect.top)
        else rect.centerY() - ih / 2f
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        if (fitted && ow > 0 && oh > 0) {
            val b = imageBounds()
            fit(RectF((rect.left - b.left) / b.width(),
                (rect.top - b.top) / b.height(),
                (rect.right - b.left) / b.width(),
                (rect.bottom - b.top) / b.height()))
        } else fit()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!fitted) fit()
        canvas.drawColor(0xFF101012.toInt())
        canvas.save()
        canvas.translate(offX, offY); canvas.scale(scale, scale)
        canvas.drawBitmap(bmp, 0f, 0f, imgPaint)
        canvas.restore()
        val r = rect
        // 框外压暗
        canvas.drawRect(0f, 0f, width.toFloat(), r.top, dimPaint)
        canvas.drawRect(0f, r.bottom, width.toFloat(), height.toFloat(), dimPaint)
        canvas.drawRect(0f, r.top, r.left, r.bottom, dimPaint)
        canvas.drawRect(r.right, r.top, width.toFloat(), r.bottom, dimPaint)
        // 三分线 + 边框
        for (i in 1..2) {
            val gx = r.left + r.width() * i / 3f
            val gy = r.top + r.height() * i / 3f
            canvas.drawLine(gx, r.top, gx, r.bottom, gridPaint)
            canvas.drawLine(r.left, gy, r.right, gy, gridPaint)
        }
        canvas.drawRect(r, framePaint)
        drawHandles(canvas, r)
    }

    /** 四角 L 形把手 + 四边中点小药丸，一看就知道能拖。 */
    private fun drawHandles(canvas: Canvas, r: RectF) {
        val len = act.dp(24).toFloat()
        val corners = listOf(
            floatArrayOf(r.left, r.top, 1f, 1f),
            floatArrayOf(r.right, r.top, -1f, 1f),
            floatArrayOf(r.left, r.bottom, 1f, -1f),
            floatArrayOf(r.right, r.bottom, -1f, -1f))
        for (p in listOf(handleShadow, handlePaint)) {
            for ((x, y, sx, sy) in corners) {
                canvas.drawLine(x, y, x + sx * len, y, p)
                canvas.drawLine(x, y, x, y + sy * len, p)
            }
        }
        val pw = act.dp(30).toFloat(); val ph = act.dp(6).toFloat()
        val rad = ph / 2f
        // 上/下边药丸（横）
        canvas.drawRoundRect(r.centerX() - pw / 2f, r.top - ph / 2f,
            r.centerX() + pw / 2f, r.top + ph / 2f, rad, rad, pillPaint)
        canvas.drawRoundRect(r.centerX() - pw / 2f, r.bottom - ph / 2f,
            r.centerX() + pw / 2f, r.bottom + ph / 2f, rad, rad, pillPaint)
        // 左/右边药丸（竖）
        canvas.drawRoundRect(r.left - ph / 2f, r.centerY() - pw / 2f,
            r.left + ph / 2f, r.centerY() + pw / 2f, rad, rad, pillPaint)
        canvas.drawRoundRect(r.right - ph / 2f, r.centerY() - pw / 2f,
            r.right + ph / 2f, r.centerY() + pw / 2f, rad, rad, pillPaint)
    }

    // ---- 触摸：边角拖拉 / 框内移动框 / 框外移动图 / 双指缩放图 ----
    private enum class Mode { NONE, MOVE_RECT, RESIZE, PAN_IMAGE, PINCH }
    private var mode = Mode.NONE
    private var dragL = false; private var dragR = false
    private var dragT = false; private var dragB = false
    private var lastX = 0f; private var lastY = 0f
    private var lastDist = 0f

    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = e.x; lastY = e.y
                val cornerHit = act.dp(34).toFloat()
                val edgeHit = act.dp(26).toFloat()
                dragL = abs(e.x - rect.left) <= cornerHit
                dragR = abs(e.x - rect.right) <= cornerHit
                dragT = abs(e.y - rect.top) <= cornerHit
                dragB = abs(e.y - rect.bottom) <= cornerHit
                val nearCorner = (dragL || dragR) && (dragT || dragB)
                if (!nearCorner) {
                    // 不是角就只认最近的一条边
                    dragL = abs(e.x - rect.left) <= edgeHit &&
                        e.y in rect.top - edgeHit..rect.bottom + edgeHit
                    dragR = abs(e.x - rect.right) <= edgeHit &&
                        e.y in rect.top - edgeHit..rect.bottom + edgeHit
                    dragT = abs(e.y - rect.top) <= edgeHit &&
                        e.x in rect.left - edgeHit..rect.right + edgeHit
                    dragB = abs(e.y - rect.bottom) <= edgeHit &&
                        e.x in rect.left - edgeHit..rect.right + edgeHit
                    // 同时命中两条边（靠近角但没进角区）取距离更近的
                    val hits = listOf(dragL, dragR, dragT, dragB).count { it }
                    if (hits > 1) {
                        val dl = if (dragL) abs(e.x - rect.left) else Float.MAX_VALUE
                        val dr = if (dragR) abs(e.x - rect.right) else Float.MAX_VALUE
                        val dt = if (dragT) abs(e.y - rect.top) else Float.MAX_VALUE
                        val db = if (dragB) abs(e.y - rect.bottom) else Float.MAX_VALUE
                        val nearest = min(min(dl, dr), min(dt, db))
                        dragL = dl == nearest; dragR = dr == nearest
                        dragT = dt == nearest; dragB = db == nearest
                    }
                }
                mode = when {
                    dragL || dragR || dragT || dragB -> Mode.RESIZE
                    rect.contains(e.x, e.y) -> Mode.MOVE_RECT
                    else -> Mode.PAN_IMAGE
                }
            }
            MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) {
                mode = Mode.PINCH; lastDist = dist(e)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - lastX; val dy = e.y - lastY
                when (mode) {
                    Mode.PINCH -> if (e.pointerCount == 2) {
                        val d = dist(e)
                        if (lastDist > 0f && d > 0f) {
                            val fx = (e.getX(0) + e.getX(1)) / 2f
                            val fy = (e.getY(0) + e.getY(1)) / 2f
                            val newScale = (scale * d / lastDist)
                                .coerceIn(fitScale, fitScale * 6f)
                            offX = fx - (fx - offX) * newScale / scale
                            offY = fy - (fy - offY) * newScale / scale
                            scale = newScale; clampImage(); invalidate()
                        }
                        lastDist = d
                    }
                    Mode.RESIZE -> if (e.pointerCount == 1) {
                        resizeBy(dx, dy); invalidate()
                    }
                    Mode.MOVE_RECT -> if (e.pointerCount == 1) {
                        rect.offset(dx, dy); clampRect(); invalidate()
                    }
                    Mode.PAN_IMAGE -> if (e.pointerCount == 1) {
                        offX += dx; offY += dy; clampImage(); invalidate()
                    }
                    Mode.NONE -> {}
                }
                if (e.pointerCount == 1) { lastX = e.x; lastY = e.y }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                lastDist = 0f; mode = Mode.NONE
                val i = if (e.actionIndex == 0) 1 else 0
                if (i < e.pointerCount) { lastX = e.getX(i); lastY = e.getY(i) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastDist = 0f; mode = Mode.NONE
            }
        }
        return true
    }

    /** 拖边/角改变框大小；固定比例时对边/对角为锚保持比例。 */
    private fun resizeBy(dx: Float, dy: Float) {
        val b = imageBounds(); val m = minSize()
        if (aspect <= 0f) {
            if (dragL) rect.left = (rect.left + dx)
                .coerceIn(b.left, rect.right - m)
            if (dragR) rect.right = (rect.right + dx)
                .coerceIn(rect.left + m, b.right)
            if (dragT) rect.top = (rect.top + dy)
                .coerceIn(b.top, rect.bottom - m)
            if (dragB) rect.bottom = (rect.bottom + dy)
                .coerceIn(rect.top + m, b.bottom)
            return
        }
        // 固定比例：先算目标宽高，再按锚点定位并夹进图片
        var w = rect.width(); var h = rect.height()
        if (dragL) w -= dx
        if (dragR) w += dx
        if (dragT) h -= dy
        if (dragB) h += dy
        if (dragL || dragR) h = w / aspect else w = h * aspect
        val maxW = when {
            dragL -> rect.right - b.left
            dragR -> b.right - rect.left
            else -> b.width()
        }
        val maxH = when {
            dragT -> rect.bottom - b.top
            dragB -> b.bottom - rect.top
            else -> b.height()
        }
        w = w.coerceIn(m, min(maxW, maxH * aspect))
        h = w / aspect
        if (h < m) { h = m; w = h * aspect }
        val left = when {
            dragL -> rect.right - w
            dragR -> rect.left
            else -> rect.centerX() - w / 2f
        }
        val top = when {
            dragT -> rect.bottom - h
            dragB -> rect.top
            else -> rect.centerY() - h / 2f
        }
        rect.set(left, top, left + w, top + h)
        clampRect()
    }

    private fun dist(e: MotionEvent): Float {
        val dx = e.getX(0) - e.getX(1); val dy = e.getY(0) - e.getY(1)
        return sqrt(dx * dx + dy * dy)
    }

    /** 框内区域的位图（最长边封顶 1200，够组件背景用）。 */
    fun result(): Bitmap {
        val r = rect
        val sx = ((r.left - offX) / scale).toInt().coerceIn(0, bmp.width - 1)
        val sy = ((r.top - offY) / scale).toInt().coerceIn(0, bmp.height - 1)
        val sw = (r.width() / scale).toInt().coerceIn(1, bmp.width - sx)
        val sh = (r.height() / scale).toInt().coerceIn(1, bmp.height - sy)
        val cut = Bitmap.createBitmap(bmp, sx, sy, sw, sh)
        val longest = max(cut.width, cut.height)
        if (longest <= 1200) return cut
        val ratio = 1200f / longest
        val scaled = Bitmap.createScaledBitmap(cut,
            max(1, (cut.width * ratio).toInt()),
            max(1, (cut.height * ratio).toInt()), true)
        if (scaled !== cut) cut.recycle()
        return scaled
    }
}

/**
 * 弹出裁切框。onDone 给裁好的图（调用方负责 recycle）；
 * 点「用整张图」给原图副本；取消给 null。原图在本函数内回收。
 */
internal fun MainActivity.showCrop(src: Bitmap, title: String,
                                   onDone: (Bitmap?) -> Unit) {
    val crop = CropView(this, src)
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(14), dp(18), dp(6)) }
    root.addView(label("拖四边四角自由裁切 · 框内拖动移动 · 双指缩放 · 可旋转翻转",
        12.5f, gray).apply { setPadding(0, 0, 0, dp(10)) })
    root.addView(crop.apply {
        layoutParams = LinearLayout.LayoutParams(-1, dp(430)) })
    val aspects = listOf("自由" to 0f, "1:1" to 1f, "4:3" to 4f / 3f,
        "3:4" to 3f / 4f, "16:9" to 16f / 9f)
    lateinit var aspectRow: LinearLayout
    fun rebuildAspects() {
        aspectRow.removeAllViews()
        aspects.forEach { (name, a) ->
            aspectRow.addView(chip(name, crop.aspect == a) {
                crop.aspect = a; rebuildAspects() }) }
    }
    root.addView(row().apply {
        setPadding(0, dp(12), 0, 0)
        addView(chip("左转", false) { crop.transform(-90f, false, false) })
        addView(chip("右转", false) { crop.transform(90f, false, false) })
        addView(chip("水平翻转", false) { crop.transform(0f, true, false) })
        addView(chip("垂直翻转", false) { crop.transform(0f, false, true) })
        addView(chip("重置框", false) { crop.resetRect() })
    }.let { hScroll(it) })
    aspectRow = row().apply { setPadding(0, dp(10), 0, 0) }
    rebuildAspects()
    root.addView(hScroll(aspectRow))
    var finished = false
    fun finish(bmp: Bitmap?) {
        if (finished) return; finished = true
        if (bmp !== crop.bmp && !crop.bmp.isRecycled) crop.bmp.recycle()
        onDone(bmp)
    }
    val dialog = LiquidAlertBuilder(this)
        .setTitle(title).setView(root)
        .setPositiveButton("就用框里的") { _, _ -> finish(crop.result()) }
        .setNeutralButton("用整张图") { _, _ ->
            finish(crop.bmp.copy(
                crop.bmp.config ?: Bitmap.Config.ARGB_8888, false)) }
        .setNegativeButton("取消") { _, _ -> finish(null) }
        .setOnCancelListener { finish(null) }
        .create()
    dialog.show()
    dialog.window?.setBackgroundDrawable(liquidCard(28))
    dialog.window?.attributes?.windowAnimations = android.R.style.Animation_Dialog
}

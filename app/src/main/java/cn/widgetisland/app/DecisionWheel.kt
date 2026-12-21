package cn.widgetisland.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.content.Context

// 决策转盘：Canvas 绘制的彩色扇区位图（不写扇区文字，选项多时
// 也不挤）。桌面 RemoteViews 与 App 内预览共用同一支，所见一致。
// 约定：第 i 个扇区的中心在 rotationDeg = -i * 扇区角 时正对
// 顶部指针；停转时按这个角度对齐，结果格与指针严格对应。

val DECISION_WHEEL_COLORS = intArrayOf(
    0xFFF59E0B.toInt(), 0xFFEF4444.toInt(), 0xFF8B5CF6.toInt(),
    0xFF3B82F6.toInt(), 0xFF10B981.toInt(), 0xFFF97316.toInt(),
    0xFFEC4899.toInt(), 0xFF14B8A6.toInt())

/** 转盘配色：不止彩虹一套，编辑页可换，按实例保存。 */
val DECISION_PALETTES = listOf(
    "rainbow" to "彩虹", "ocean" to "海洋",
    "peach" to "蜜桃", "grape" to "葡萄")
fun decisionPaletteColors(key: String?): IntArray = when (key) {
    "ocean" -> intArrayOf(0xFF0369A1.toInt(), 0xFF0284C7.toInt(),
        0xFF06B6D4.toInt(), 0xFF14B8A6.toInt(), 0xFF2DD4BF.toInt(),
        0xFF38BDF8.toInt(), 0xFF818CF8.toInt(), 0xFF0EA5E9.toInt())
    "peach" -> intArrayOf(0xFFF97316.toInt(), 0xFFFB923C.toInt(),
        0xFFFDBA74.toInt(), 0xFFFCA5A5.toInt(), 0xFFF9A8D4.toInt(),
        0xFFEC4899.toInt(), 0xFFF43F5E.toInt(), 0xFFFBBF24.toInt())
    "grape" -> intArrayOf(0xFF7C3AED.toInt(), 0xFF8B5CF6.toInt(),
        0xFFA78BFA.toInt(), 0xFFC084FC.toInt(), 0xFFE879F9.toInt(),
        0xFFEC4899.toInt(), 0xFF6366F1.toInt(), 0xFF9333EA.toInt())
    else -> DECISION_WHEEL_COLORS
}

/** 转盘背景三色（渐变风格专属底）：跟配色走，海洋不再配橙底。
 *  彩虹保持原橙色；自定义照片背景优先盖住（桌面/预览同规则），
 *  白卡/粉彩/暗色/调色盘仍走全局风格，不被这里覆盖。 */
fun decisionBgColors(key: String?): IntArray = when (key) {
    "ocean" -> intArrayOf(0xFF073B5E.toInt(), 0xFF0284C7.toInt(),
        0xFF38BDF8.toInt())
    "peach" -> intArrayOf(0xFF9A3412.toInt(), 0xFFF97316.toInt(),
        0xFFFDBA74.toInt())
    "grape" -> intArrayOf(0xFF4C1D95.toInt(), 0xFF7C3AED.toInt(),
        0xFFC4B5FD.toInt())
    else -> intArrayOf(0xFF8A3B12.toInt(), 0xFFF59E0B.toInt(),
        0xFFFDE68A.toInt())
}

// ---------- 决策转盘选项（2-8 个，按实例保存） ----------
val DECISION_PRESETS = listOf(
    "food" to "吃什么", "drink" to "喝什么",
    "do" to "做什么", "go" to "去哪玩")
fun decisionPresetOptions(key: String): List<String> = when (key) {
    "drink" -> DECISION_PRESET_DRINK
    "do" -> DECISION_PRESET_DO
    "go" -> DECISION_PRESET_GO
    else -> DECISION_PRESET_FOOD
}
fun decisionPresetName(key: String): String =
    DECISION_PRESETS.firstOrNull { it.first == key }?.second ?: "我的选项"

data class DecisionState(
    val title: String, val options: List<String>,
    val result: String, val resultIdx: Int, val palette: String)

/**
 * 当前实例的转盘状态。旧版数据（decision_cat 分类 + decision_custom
 * 自定义 + dec_idx）首次读取时迁移到 dec_options/dec_result，
 * 不丢上次结果：旧结果不在新 8 格里时保留文字、角度归零，
 * 下次转动后与新选项对齐。自定义选项超过 8 个时只取前 8 个
 * （新规格上限），其余仍留在旧键里不删。
 */
fun decisionState(c: Context): DecisionState {
    val p = prefs(c)
    val palette = p.getString("dec_palette", "rainbow") ?: "rainbow"
    val saved = p.getString("dec_options", null)
    if (saved != null) {
        val options = saved.split("\n").map { it.trim() }
            .filter { it.isNotEmpty() }.take(8)
        val result = p.getString("dec_result", "") ?: ""
        return DecisionState(
            p.getString("dec_title", "我的选项") ?: "我的选项",
            options, result, options.indexOf(result), palette)
    }
    // 旧版迁移
    val oldList = decisionList(c).second
    val oldIdx = p.getInt("dec_idx", -1)
    val oldResult = if (oldIdx in oldList.indices) oldList[oldIdx] else ""
    val cat = p.getString("decision_cat", "food") ?: "food"
    val (title, options) = when (cat) {
        "custom" -> {
            val custom = (p.getString("decision_custom", "") ?: "")
                .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            if (custom.isEmpty()) "吃什么" to decisionPresetOptions("food")
            else "我的选项" to custom.take(8)
        }
        "drink" -> "喝什么" to decisionPresetOptions("drink")
        "weekend" -> "去哪玩" to decisionPresetOptions("go")
        "task", "truth" -> "做什么" to decisionPresetOptions("do")
        else -> "吃什么" to decisionPresetOptions("food")
    }
    // 读取时不落盘：库预览会注入展示用 dec_idx，落盘会把展示结果
    // 写成用户数据。转动/编辑保存时才把迁移结果写进新键。
    return DecisionState(title, options, oldResult,
        options.indexOf(oldResult), palette)
}

/** 保存选项（编辑页）：2-8 个由编辑页约束，这里再兜底截断；
 *  结果不在新选项里则清掉，避免指针与文字对不上。 */
fun saveDecisionOptions(c: Context, title: String, options: List<String>) {
    val clean = options.map { it.trim() }.filter { it.isNotEmpty() }.take(8)
    val p = prefs(c)
    val result = p.getString("dec_result", "") ?: ""
    val keep = if (result in clean) result else ""
    p.edit().putString("dec_options", clean.joinToString("\n"))
        .putString("dec_title", title)
        .putString("dec_result", keep)
        .putInt("dec_idx", clean.indexOf(keep))
        .putFloat("dec_wheel_angle",
            if (keep.isNotEmpty())
                decisionWheelAngleFor(clean.indexOf(keep), clean.size)
            else 0f)
        .apply()
}

/** 结果 idx 对齐顶部指针所需的转盘角度（可叠加整圈）。 */
fun decisionWheelAngleFor(idx: Int, optionCount: Int): Float {
    val n = optionCount.coerceAtLeast(2)
    return -idx.coerceIn(0, n - 1) * (360f / n)
}

/**
 * 绘制转盘位图。默认 200×200px（ARGB 约 160KB，远在
 * RemoteViews 单次更新的体积限制内，逐帧推送不超限）。
 * 指针固定在顶部、不随转盘转；扇区不写文字。
 */
fun decisionWheelBitmap(optionCount: Int, rotationDeg: Float,
                        sizePx: Int = 200,
                        palette: String = "rainbow"): Bitmap {
    val n = optionCount.coerceAtLeast(2)
    val size = sizePx.coerceIn(64, 320)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val cx = size / 2f; val cy = size / 2f
    val rim = size * 0.035f                 // 外圈白边宽
    val radius = size / 2f - rim - size * 0.015f
    // 投影 + 白色外圈
    paint.style = Paint.Style.FILL
    paint.color = 0x33000000
    canvas.drawCircle(cx, cy + size * 0.012f, radius + rim, paint)
    paint.color = Color.WHITE
    canvas.drawCircle(cx, cy, radius + rim, paint)
    // 彩色扇区：第 0 格中心初始正对指针，随 rotationDeg 转动
    val sweep = 360f / n
    val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
    for (i in 0 until n) {
        val colors = decisionPaletteColors(palette)
        paint.color = colors[i % colors.size]
        canvas.drawArc(oval, -90f - sweep / 2f + i * sweep + rotationDeg,
            sweep, true, paint)
    }
    // 扇区分隔线
    paint.style = Paint.Style.STROKE
    paint.color = 0xCCFFFFFF.toInt()
    paint.strokeWidth = (size * 0.008f).coerceAtLeast(1f)
    for (i in 0 until n) {
        val a = Math.toRadians(
            (-90f - sweep / 2f + i * sweep + rotationDeg).toDouble())
        canvas.drawLine(cx, cy,
            cx + (radius * Math.cos(a)).toFloat(),
            cy + (radius * Math.sin(a)).toFloat(), paint)
    }
    // 内圈描边 + 中心轴
    paint.color = 0x40FFFFFF
    paint.strokeWidth = (size * 0.012f).coerceAtLeast(1f)
    canvas.drawCircle(cx, cy, radius - paint.strokeWidth / 2f, paint)
    paint.style = Paint.Style.FILL
    paint.color = Color.WHITE
    canvas.drawCircle(cx, cy, size * 0.085f, paint)
    paint.color = decisionPaletteColors(palette)[0]
    canvas.drawCircle(cx, cy, size * 0.045f, paint)
    // 顶部指针（固定不转）：深色三角压在白圈上，白描边保证
    // 在任意扇区颜色上都看得清
    val pw = size * 0.075f; val ph = size * 0.11f
    val pointer = Path().apply {
        moveTo(cx - pw, cy - radius - rim * 0.4f)
        lineTo(cx + pw, cy - radius - rim * 0.4f)
        lineTo(cx, cy - radius + ph)
        close()
    }
    paint.style = Paint.Style.FILL
    paint.color = 0xFF1D1D1F.toInt()
    canvas.drawPath(pointer, paint)
    paint.style = Paint.Style.STROKE
    paint.color = Color.WHITE
    paint.strokeWidth = (size * 0.01f).coerceAtLeast(1f)
    paint.strokeJoin = Paint.Join.ROUND
    canvas.drawPath(pointer, paint)
    return bmp
}

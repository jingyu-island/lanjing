package cn.widgetisland.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// ============================================================
// 调色盘：自选颜色 -> 自动配组件主题色 + 风格。
// 壁纸画廊已去掉（只能 App 内预览没必要），桌面预览背景和
// 渐变风格组件都走这里配出的渐变，包体积不再背 100 张图。
// ============================================================

data class Palette(val base: Int, val accent: Int, val c1: Int, val c2: Int,
                   val style: String, val styleName: String, val reason: String)

fun hsvOf(color: Int): FloatArray {
    val hsv = FloatArray(3); Color.colorToHSV(color, hsv); return hsv
}
fun colorOf(h: Float, s: Float, v: Float): Int =
    Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f,
        s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
fun hexOf(color: Int): String = String.format("#%06X", color and 0xFFFFFF)

/**
 * 按颜色性格自动搭配：
 * 近白低饱和 -> 白卡；很暗 -> 暗色；灰调 -> 白卡；
 * 浅而柔 -> 粉彩；鲜艳/中性 -> 渐变（背景就是这支色派生的渐变）。
 * accent 保证在白底上看得清（太亮就压暗、太灰就提饱和）。
 */
fun paletteFor(base: Int): Palette {
    val (h, s, v) = hsvOf(base)
    val (style, styleName, reason) = when {
        v >= 0.92f && s <= 0.15f -> Triple("white", "白卡", "颜色很浅，白卡最干净")
        v <= 0.30f -> Triple("dark", "暗色", "颜色偏暗，配暗色组件")
        s <= 0.18f -> Triple("white", "白卡", "灰调颜色，白卡最干净")
        v >= 0.80f && s <= 0.55f -> Triple("pastel", "粉彩", "浅而柔，粉彩正合适")
        s >= 0.40f -> Triple("gradient", "渐变", "颜色鲜艳，整卡渐变最出彩")
        else -> Triple("gradient", "渐变", "柔和中性，渐变百搭")
    }
    // accent 要衬白字（按钮/选中药丸）：黄色系明度高、白字看不清，
    // 按相对亮度压暗到对比够用为止（奶油黄皮肤审计实测）
    var accentV = min(v, 0.78f).coerceAtLeast(0.35f)
    fun lum(c: Int): Double {
        fun ch(x: Int): Double { val f = x / 255.0
            return if (f <= 0.03928) f / 12.92
            else Math.pow((f + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) +
            0.0722 * ch(Color.blue(c)) }
    while (accentV > 0.25f &&
            lum(colorOf(h, max(s, 0.45f), accentV)) > 0.30) accentV -= 0.04f
    val accent = colorOf(h, max(s, 0.45f), accentV)
    // 渐变两端：同色系压暗 -> 邻近色提亮，白字在上面都读得清
    val c1 = colorOf(h, max(s, 0.55f), (v * 0.62f).coerceIn(0.28f, 0.62f))
    val c2 = colorOf(h + 28f, max(s * 0.9f, 0.45f), (v * 0.92f).coerceIn(0.45f, 0.72f))
    return Palette(base, accent, c1, c2, style, styleName, reason)
}

// ---------- 调色盘状态（全局，见 Foundation.GLOBAL_KEYS） ----------
fun paletteOn(c: Context): Boolean = prefs(c).getBoolean("palette_on", false)
fun paletteC1(c: Context): Int = prefs(c).getInt("palette_c1", 0xFF1D6FE0.toInt())
fun paletteC2(c: Context): Int = prefs(c).getInt("palette_c2", 0xFF5EEAD4.toInt())

/** 渐变风格组件的背景位图：调色盘渐变 + 圆角，和预览同色。 */
// ---------- 调色盘 UI（主题调色页） ----------
internal fun MainActivity.paletteCandidateColor(): Int =
    if (paletteCandidate != 0) paletteCandidate
    // 已应用过配色（含选皮肤写入的基色）就从基色起步，滑杆位置对得上
    else if (paletteOn(this)) prefs(this).getInt("palette_base", accent(this))
    else accent(this)

internal fun MainActivity.buildPaletteSection(): View {
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    root.addView(section("调色盘",
        if (skinActive(this))
            "已选「${activeSkinName(this)}」皮肤：滑杆只换颜色，" +
                "风格、字体、圆角都保留"
        else "用调色盘自己配，自动配好组件主题色和风格，预览满意再应用"))
    val card = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = liquidCard(26)
        elevation = 0f; outlineProvider = null; setPadding(dp(20), dp(20), dp(20), dp(20)) }
    root.addView(card)

    var candidate = paletteCandidateColor()
    val previewBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val infoLabel = label("", 13f, gray)
    val hexLabel = label("", 13f, ink, true)

    fun miniWidget(title: String, big: String, sub: String, pal: Palette): View {
        val light = pal.style == "white" || pal.style == "pastel"
        val fg = if (light) Color.parseColor("#1D1D1F") else Color.WHITE
        val subC = if (light) Color.parseColor("#6E6E73")
            else Color.parseColor("#D9FFFFFF")
        // 预览按皮肤圆角排且按小卡短边缩放，与桌面同比例
        val corner = widgetCornerDp(this, 140, 90)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(13), dp(16), dp(13))
            // 与预设卡/桌面同一套取色，所见即所得
            background = run {
                val (bg1, bg2, bgStroke) =
                    styleBgColors(pal.style, pal.base, pal.c1, pal.c2)
                GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(bg1, bg2))
                    .apply { cornerRadius = dpFloat(corner)
                        setStroke(dpFloat(widgetBorderDp(140, 90))
                            .toInt().coerceAtLeast(1), bgStroke) } }
            elevation = dp(3).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(label(title, 11f, if (light) pal.accent else subC, true).apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitSingleLine(this, 9f) })
            addView(label(big, 26f, fg, true).apply { setPadding(0, dp(3), 0, 0)
                // 大字用当前字体（皮肤字体），预览和桌面一致
                bundledTypeface(this@buildPaletteSection,
                    prefs(this@buildPaletteSection)
                        .getString("font_family", "sans") ?: "sans")
                    ?.let { typeface = it }
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitSingleLine(this, 15f) })
            addView(label(sub, 11.5f, subC).apply { setPadding(0, dp(3), 0, 0)
                maxLines = 2 }) }
    }

    fun redraw() {
        val pal = previewPalette(this, candidate)
        previewBox.removeAllViews()
        previewBox.addView(row().apply {
            gravity = Gravity.TOP
            addView(miniWidget("时钟",
                SimpleDateFormat("HH:mm", Locale.CHINA).format(java.util.Date()),
                "应用后桌面组件就长这样", pal))
            addView(View(this@buildPaletteSection).apply {
                layoutParams = LinearLayout.LayoutParams(dp(12), 1) })
            val todoN = (prefs(this@buildPaletteSection)
                .getString("todos", "") ?: "").split("\n")
                .count { it.isNotBlank() }
            addView(miniWidget("待办", "$todoN 件",
                "实际主题色 ${hexOf(pal.accent)}", pal)) })
        infoLabel.text = if (skinActive(this)) pal.reason
            else "自动搭配：${pal.styleName}风格 · ${pal.reason}"
        hexLabel.text = "基础色 ${hexOf(candidate)}（滑杆选的，实际主题色由它派生）"
    }

    card.addView(previewBox)
    card.addView(infoLabel.apply { setPadding(0, dp(13), 0, 0)
        setLineSpacing(0f, 1.4f) })
    card.addView(hexLabel.apply { setPadding(0, dp(5), 0, dp(4)) })

    // 三条滑杆：色相（彩虹）/ 鲜艳度 / 明暗，拖动实时看预览
    val (h0, s0, v0) = hsvOf(candidate)
    var hue = h0; var sat = s0; var value = v0
    fun slider(name: String, max: Int, init: Int, track: GradientDrawable,
               onChange: (Int) -> Unit): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0)
            // 滑杆区明确排除页面横滑，拖调色不触发切页
            tag = "pageDragExclude" }
        wrap.addView(label(name, 12.5f, gray, true))
        val bar = SeekBar(this).apply {
            this.max = max; progress = init
            progressDrawable = LayerDrawable(arrayOf(
                track.apply { cornerRadius = dp(6).toFloat() })).apply {
                setLayerInset(0, 0, dp(7), 0, dp(7)) }
            thumb = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(Color.WHITE)
                setStroke(dp(2), accent(this@buildPaletteSection)) // 液态玻璃滑块：白芯+主题色描边
                setSize(dp(24), dp(24)) }
            setPadding(dp(14), dp(6), dp(14), dp(6)); splitTrack = false
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) onChange(p) }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            }) }
        wrap.addView(bar)
        return wrap
    }
    fun fromSliders() {
        candidate = colorOf(hue, sat, value)
        paletteCandidate = candidate; redraw() }
    val rainbow = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
        intArrayOf(0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(),
            0xFF00FFFF.toInt(), 0xFF0000FF.toInt(), 0xFFFF00FF.toInt(),
            0xFFFF0000.toInt()))
    card.addView(slider("色相", 360, hue.toInt(), rainbow) {
        hue = it.toFloat(); fromSliders() })
    card.addView(slider("鲜艳度", 100, (sat * 100).toInt(),
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(colorOf(hue, 0f, value), colorOf(hue, 1f, value)))) {
        sat = it / 100f; fromSliders() })
    card.addView(slider("明暗", 100, (value * 100).toInt(),
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.BLACK, colorOf(hue, sat, 1f)))) {
        value = it / 100f; fromSliders() })

    // 预设色
    fun swatchRow(colors: List<Pair<String, Int>>): View {
        // 8 色分两行每行 4 个完整显示：旧版单行横滑，
        // 第 6 个起被卡片右缘裁切像没画完
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0) }
        colors.chunked(4).forEachIndexed { ri, chunk ->
            val r = row().apply {
                if (ri > 0) setPadding(0, dp(10), 0, 0) }
            chunk.forEach { (name, color) ->
                val cell = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f) }
                cell.addView(FrameLayout(this).apply {
                    layoutParams = FrameLayout.LayoutParams(dp(44), dp(44),
                        Gravity.CENTER)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL; setColor(color)
                        setStroke(dp(if (color == candidate) 3 else 1),
                            if (color == candidate) ink else hairline) }
                    elevation = dp(1).toFloat(); press(this)
                    contentDescription = "颜色 $name ${hexOf(color)}"
                    setOnClickListener {
                        candidate = color; paletteCandidate = color
                        showTab(2, false) } })
                r.addView(cell) }
            box.addView(r) }
        return box
    }
    card.addView(label("常用色", 12.5f, gray, true).apply {
        setPadding(0, dp(14), 0, 0) })
    card.addView(swatchRow(listOf(
        "珊瑚橙" to 0xFFFF7A59.toInt(), "葡萄紫" to 0xFF9B5DE5.toInt(),
        "海岛青" to 0xFF0E9594.toInt(), "天空蓝" to 0xFF2FA8F0.toInt(),
        "蜜桃粉" to 0xFFF15BB5.toInt(), "森野绿" to 0xFF22A06B.toInt(),
        "落日红" to 0xFFE23E3E.toInt(), "柠檬黄" to 0xFFF2B705.toInt())))

    // 色值输入
    val hexRow = row().apply { setPadding(0, dp(16), 0, 0) }
    val hexInput = EditText(this).apply {
        setSingleLine(true)
        hint = "输入色值，如 #2FA8F0"; textSize = 14f
        setTextColor(ink); setHintTextColor(faint)
        background = inputBg(); setPadding(dp(16), dp(12), dp(16), dp(12))
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
    hexRow.addView(hexInput)
    hexRow.addView(pill("用这个色", softFill, ink) {
        val text = hexInput.text.toString().trim()
            .removePrefix("#").removePrefix("0x")
        val parsed = text.toIntOrNull(16)
        if (parsed == null || text.length !in listOf(3, 6, 8)) {
            liquidToast(this, "色值不对，试试 #2FA8F0 这样",
                Toast.LENGTH_SHORT).show()
        } else {
            val rgb = when (text.length) {
                3 -> { val r = text[0]; val g = text[1]; val b = text[2]
                    "$r$r$g$g$b$b".toInt(16) }
                else -> parsed and 0xFFFFFF }
            candidate = rgb or 0xFF000000.toInt()
            paletteCandidate = candidate; showTab(2, false) }
    }.apply { layoutParams = LinearLayout.LayoutParams(-2, dp(48))
        .apply { leftMargin = dp(10) } })
    card.addView(hexRow)


    card.addView(pill("应用到桌面组件", accent(this)) {
        // 选过皮肤只换颜色（风格/字体/圆角保留），见 applyPaletteColor
        val pal = applyPaletteColor(this, candidate)
        refreshAll(this); showTab(2, false)
        liquidToast(this,
            if (skinActive(this))
                "已换色：主题色 ${hexOf(pal.accent)}，皮肤其余参数保留"
            else "已应用：${pal.styleName}风格 · 主题色 ${hexOf(pal.accent)}",
            Toast.LENGTH_LONG).show()
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(54))
        .apply { topMargin = dp(16) } })
    if (paletteOn(this)) {
        card.addView(listRow("不用这套配色", 2,
            Color.parseColor("#7C5CFC")) {
            prefs(this).edit().putBoolean("palette_on", false).apply()
            refreshAll(this); showTab(2, false)
            liquidToast(this, "调色盘已关闭", Toast.LENGTH_SHORT).show()
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(11) } })
    }
    redraw()
    return root
}

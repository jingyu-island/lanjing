package cn.widgetisland.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.random.Random

// ============================================================
// 皮肤预设：配色 × 字体 × 圆角，一套参数一键换。
// 不新增组件、不加素材：预设只是把已有全局设置（风格/调色盘/
// 字体/表盘）加圆角参数组合好存下来。
// 12 套精选 + 随机组合，参数轴任意组合就是几百套皮肤。
// ============================================================

data class SkinPreset(
    val id: String, val name: String, val desc: String,
    val style: String, val base: Int, val font: String, val dial: String,
    val corner: Int)

val SKIN_PRESETS = listOf(
    SkinPreset("island", "海岛蓝", "渐变 · 默认字体", "gradient",
        0xFF2FA8F0.toInt(), "sans", "ocean", 28),
    SkinPreset("peach", "蜜桃粉", "粉彩 · 站酷快乐", "pastel",
        0xFFF15BB5.toInt(), "zcool", "pink", 48),
    SkinPreset("starry", "星夜黑", "暗色 · 等宽", "dark",
        0xFF5E5CE6.toInt(), "mono", "dark", 28),
    SkinPreset("paper", "宣纸白", "白卡 · 思源宋体", "white",
        0xFF8A6D3B.toInt(), "notoserif", "minimal", 28),
    SkinPreset("forest", "森野绿", "渐变 · 霞鹜文楷", "gradient",
        0xFF22A06B.toInt(), "wenkai", "ocean", 28),
    SkinPreset("sunset", "落日橙", "渐变 · 马善政", "gradient",
        0xFFFF7A59.toInt(), "mashan", "sunset", 38),
    SkinPreset("grape", "葡萄紫", "渐变 · 站酷快乐", "gradient",
        0xFF9B5DE5.toInt(), "zcool", "dark", 48),
    // 薰衣草粉彩：与蜜桃粉/奶油黄同为粉彩但色相在紫蓝之间，
    // 与葡萄紫饱和渐变、星夜黑暗紫都不重复（原「液态玻璃」皮肤
    // 已删：全 App 本就是液态玻璃，该皮肤组件反而难看）
    SkinPreset("lavender", "薰衣草", "粉彩 · 霞鹜文楷", "pastel",
        0xFF8E7CF0.toInt(), "wenkai", "pink", 38),
    SkinPreset("minimal", "极简白", "白卡 · 默认字体", "white",
        0xFF0071E3.toInt(), "sans", "minimal", 28),
    SkinPreset("cream", "奶油黄", "粉彩 · 芝芒行书", "pastel",
        0xFFF2B705.toInt(), "zhimang", "pink", 48),
    SkinPreset("deepsea", "深海青", "暗色 · 等宽", "dark",
        0xFF0E9594.toInt(), "mono", "ocean", 28),
    SkinPreset("coral", "珊瑚红", "渐变 · 马善政", "gradient",
        0xFFE23E3E.toInt(), "mashan", "sunset", 28))

/** 圆角四档（dp，以 2×2 短边约 160dp 为基准）。
 *  旧四档 28/32/36/40 只差 4dp，点选后组件几乎看不出变化；
 *  现拉开到每档至少 10dp。最小仍保留示图下限 28。 */
val CORNER_OPTIONS = listOf(28, 38, 48, 60)

/** 存量圆角映射到新四档：旧 32/36/40 分别对应中/大/胶囊，
 *  更早的 12/20 抬到小档；任意导入值落到最近的新档。 */
fun normalizeCornerDp(value: Int): Int = when (value) {
    28, 38, 48, 60 -> value
    32 -> 38
    36 -> 48
    40 -> 60
    else -> when {
        value < 33 -> 28
        value < 43 -> 38
        value < 54 -> 48
        else -> 60
    }
}

/** 组件圆角基准（dp）：桌面背景、自定义照片、App 预览共用。 */
fun skinCornerDp(c: Context): Int =
    normalizeCornerDp(prefs(c).getInt("skin_corner", 28))

/** 边框/圆角统一比例：按组件短边缩放。固定 dp 时 2×2 很圆、
 *  4×4 却近乎方角，组件库缩小预览又比桌面更圆；预览与桌面
 *  都走这一支，同一规格占比一致。 */
fun widgetFrameScale(widthDp: Int, heightDp: Int): Float =
    (minOf(widthDp, heightDp).coerceAtLeast(40) / 160f).coerceIn(0.25f, 2.5f)
/** 圆角绝对上限（dp）随档位：小 28 / 中 38 / 大 48 / 胶囊 60。
 *  半径 = min(档位 × 短边/160, 上限)：4×4/4×2 不再等比放大到
 *  56/76/96/120 吃边角内容，2×2 与档位值一致不变；胶囊档
 *  小规格（1×2/2×1，短边约 80dp）保持全圆，半径 = 短边/2，
 *  到 2×2 起封顶 60dp。 */
val CORNER_CAPS = mapOf(28 to 28f, 38 to 38f, 48 to 48f, 60 to 60f)
fun widgetCornerDp(c: Context, widthDp: Int, heightDp: Int): Float {
    val tier = skinCornerDp(c)
    val shortDp = minOf(widthDp, heightDp).coerceAtLeast(40)
    if (tier >= 60) return minOf(60f, shortDp / 2f)
    return minOf(tier * widgetFrameScale(widthDp, heightDp),
        CORNER_CAPS[tier] ?: tier.toFloat())
}
fun widgetBorderDp(widthDp: Int, heightDp: Int): Float =
    widgetFrameScale(widthDp, heightDp)
fun Context.dpFloat(v: Float): Float = v * resources.displayMetrics.density
internal fun MainActivity.rounded(view: android.view.View, r: Float) {
    view.outlineProvider = object : android.view.ViewOutlineProvider() {
        override fun getOutline(v: android.view.View, o: android.graphics.Outline) =
            o.setRoundRect(0, 0, v.width, v.height, dpFloat(r)) }
    view.clipToOutline = true
}

/** 风格 key -> 中文名（调色盘保留皮肤风格时显示用）。 */
fun styleNameOf(style: String): String = when (style) {
    "white" -> "白卡"; "pastel" -> "粉彩"
    "dark" -> "暗色"; else -> "渐变" }

/** 是否选过皮肤（精选或随机）：选过后调色盘只换颜色，不动皮肤其余参数。 */
fun skinActive(c: Context): Boolean =
    !(prefs(c).getString("skin_id", "") ?: "").isBlank()

/** 当前皮肤名（随机组合也算）；没选过返回 null。 */
fun activeSkinName(c: Context): String? {
    val id = prefs(c).getString("skin_id", "") ?: ""
    if (id.isBlank()) return null
    return SKIN_PRESETS.firstOrNull { it.id == id }?.name
        ?: prefs(c).getString("skin_name", null) ?: "随机组合"
}

/**
 * 调色盘改色（滑杆/色值都走这里）：只写颜色四键。
 * 选过皮肤时风格保留皮肤的（字体/表盘/圆角本就不在这里写，
 * 天然保留），不让 paletteFor 按颜色性格把风格冲掉；
 * 没选过皮肤才按旧行为自动搭配风格。返回实际生效的配色。
 */
fun applyPaletteColor(c: Context, candidate: Int): Palette {
    val pal = paletteFor(candidate)
    val keepSkin = skinActive(c)
    val style = if (keepSkin) widgetStyle(c) else pal.style
    prefs(c).edit()
        .putInt("theme_accent", pal.accent)
        .putString("widget_style", style)
        .putBoolean("palette_on", true)
        .putInt("palette_base", pal.base)
        .putInt("palette_c1", pal.c1)
        .putInt("palette_c2", pal.c2)
        .apply()
    return if (keepSkin) pal.copy(style = style,
        styleName = styleNameOf(style),
        reason = "保留「${activeSkinName(c)}」皮肤的风格、字体和圆角，只换颜色")
    else pal
}

/** 预览用的生效配色：选过皮肤时按皮肤当前风格渲染候选色，所见即所得。 */
fun previewPalette(c: Context, candidate: Int): Palette {
    val pal = paletteFor(candidate)
    if (!skinActive(c)) return pal
    val style = widgetStyle(c)
    return pal.copy(style = style, styleName = styleNameOf(style),
        reason = "保留「${activeSkinName(c)}」皮肤的风格、字体和圆角，只换颜色")
}

/** 一键应用一套皮肤：写全部全局参数，调用方负责 refreshAll + 重绘页面。 */
fun applySkin(c: Context, skin: SkinPreset) {
    val pal = paletteFor(skin.base)
    prefs(c).edit()
        .putString("skin_id", skin.id)
        .putString("skin_name", skin.name)
        .putString("widget_style", skin.style)
        .putInt("theme_accent", pal.accent)
        .putBoolean("palette_on", true)
        .putInt("palette_base", pal.base)
        .putInt("palette_c1", pal.c1)
        .putInt("palette_c2", pal.c2)
        .putString("font_family", skin.font)
        .putString("dial_style", skin.dial)
        .putInt("skin_corner", skin.corner)
        .apply()
}

/**
 * 已删液态玻璃迁移：旧皮肤 frost 落到薰衣草；全局与每个
 * 已添加组件单独选的 glass 组件风格一律改渐变落盘，
 * 不留指向已删风格的存量值。读取侧 normalizeStyle 兜底，
 * 备份导入带回 glass 也不会复活。
 */
fun migrateRemovedSkin(c: Context) {
    if ((prefs(c).getString("skin_id", "") ?: "") == "frost")
        SKIN_PRESETS.firstOrNull { it.id == "lavender" }
            ?.let { applySkin(c, it) }
    val raw = rawPrefs(c)
    val e = raw.edit(); var changed = false
    // 已砍的布局密度：存量键直接清掉，不再有任何读取方
    if (raw.contains("skin_density")) { e.remove("skin_density"); changed = true }
    for ((k, v) in raw.all) {
        if ((k == "widget_style" || k.startsWith("widget_style@")) &&
            v == "glass") { e.putString(k, "gradient"); changed = true } }
    if (changed) e.apply()
}

/** 随机组合一套：各参数轴随机抽，组合空间远大于精选预设。 */
fun randomSkin(seed: Long = System.currentTimeMillis()): SkinPreset {
    val r = Random(seed)
    val styles = listOf("white", "gradient", "pastel", "dark")
    val fonts = listOf("sans", "wenkai", "notoserif", "mashan",
        "zcool", "zhimang", "mono")
    val dials = listOf("ocean", "minimal", "pink", "dark", "sunset")
    val corners = CORNER_OPTIONS
    // 色相全随机、饱和明度取好看区间，避免抽出灰扑扑的色
    val base = colorOf(r.nextFloat() * 360f,
        0.45f + r.nextFloat() * 0.45f, 0.55f + r.nextFloat() * 0.35f)
    return SkinPreset("random", "随机组合", "参数随机搭配",
        styles[r.nextInt(styles.size)], base,
        fonts[r.nextInt(fonts.size)], dials[r.nextInt(dials.size)],
        corners[r.nextInt(corners.size)])
}

/**
 * 当前参数与哪套预设完全一致（手动改过任一项就不再算那套，
 * 显示「自定义」，不拿旧 skin_id 冒充当前皮肤）。
 */
fun currentSkin(c: Context): SkinPreset? {
    val p = prefs(c)
    return SKIN_PRESETS.firstOrNull { s ->
        val pal = paletteFor(s.base)
        p.getString("widget_style", "gradient") == s.style &&
            p.getInt("theme_accent", 0) == pal.accent &&
            p.getBoolean("palette_on", false) &&
            p.getInt("palette_base", 0) == pal.base &&
            p.getString("font_family", "sans") == s.font &&
            p.getString("dial_style", "ocean") == s.dial &&
            skinCornerDp(c) == s.corner }
}

/**
 * 换色版皮肤：选的还是那套（风格/字体/表盘/圆角都没动），
 * 只是调色盘把颜色换了。显示「某某·换色」而不是笼统的「自定义」，
 * 让用户知道皮肤还在。颜色也没换时就是 currentSkin 本身。
 */
fun recoloredSkin(c: Context): SkinPreset? {
    if (currentSkin(c) != null) return null
    val p = prefs(c)
    val id = p.getString("skin_id", "") ?: ""
    val s = SKIN_PRESETS.firstOrNull { it.id == id } ?: return null
    val pal = paletteFor(s.base)
    val sameButColor = p.getString("widget_style", "gradient") == s.style &&
        p.getString("font_family", "sans") == s.font &&
        p.getString("dial_style", "ocean") == s.dial &&
        skinCornerDp(c) == s.corner
    val colorChanged = p.getInt("palette_base", 0) != pal.base ||
        p.getInt("theme_accent", 0) != pal.accent
    return if (sameButColor && colorChanged) s else null
}

/** 风格背景两端色（单一来源）：预设卡面、App 内预览、桌面
 *  组件位图都走这里，卡面什么色应用后就是什么色。白卡/暗色
 *  带一点基色色相（宣纸白偏暖、极简白偏蓝、星夜黑偏紫、
 *  深海青偏青），不再四套卡面长一个样、应用后才发现主题色
 *  对不上；粉彩按基色色相，不再预览固定粉蓝黄。 */
fun styleBgColors(style: String, base: Int, c1: Int, c2: Int):
    Triple<Int, Int, Int> {
    val h = hsvOf(base)[0]
    return when (style) {
        "white" -> Triple(colorOf(h, 0.10f, 1.0f),
            colorOf(h, 0.17f, 0.93f), 0x1A000000.toInt())
        "pastel" -> Triple(colorOf(h, 0.18f, 0.99f),
            colorOf(h + 28f, 0.28f, 0.96f), 0x66FFFFFF.toInt())
        "dark" -> Triple(colorOf(h, 0.38f, 0.11f),
            colorOf(h, 0.32f, 0.21f), 0x40FFFFFF.toInt())
        else -> Triple(c1, c2, 0x40FFFFFF.toInt()) }
}

/** 组件背景位图：按实际占格宽高比生成，圆角/边框/高光
 *  与预览同一比例。旧版固定 480×360 再 centerCrop，非 4:3
 *  占格的圆角会被裁掉，桌面就成方角；根背景也不再垫在
 *  透明角下露边。 */
fun widgetGradientBitmap(colors: IntArray, stroke: Int,
    widthDp: Int, heightDp: Int, cornerDp: Float): Bitmap {
    val wDp = widthDp.coerceAtLeast(40); val hDp = heightDp.coerceAtLeast(40)
    val key = colors.joinToString(",") + "|$stroke|$wDp|$hDp|$cornerDp"
    synchronized(widgetBgCache) { widgetBgCache[key]?.let { return it } }
    val pxPerDp = minOf(3f, 720f / maxOf(wDp, hDp)).coerceAtLeast(1f)
    val w = (wDp * pxPerDp).toInt().coerceAtLeast(80)
    val h = (hDp * pxPerDp).toInt().coerceAtLeast(80)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val radius = cornerDp * pxPerDp
    val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
    val path = android.graphics.Path().apply {
        addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW) }
    canvas.clipPath(path)
    val positions = if (colors.size == 3) floatArrayOf(0f, 0.5f, 1f) else null
    canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
            colors, positions, Shader.TileMode.CLAMP) })
    drawWidgetSheen(canvas, w, h, pxPerDp, wDp, hDp)
    val borderPx = (widgetBorderDp(wDp, hDp) * pxPerDp).coerceAtLeast(1f)
    canvas.drawRoundRect(
        RectF(borderPx / 2f, borderPx / 2f,
            w - borderPx / 2f, h - borderPx / 2f),
        radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = borderPx
            color = stroke })
    synchronized(widgetBgCache) {
        widgetBgCache[key] = bmp
        while (widgetBgCache.size > 24)
            widgetBgCache.remove(widgetBgCache.keys.first()) }
    return bmp
}

private val widgetBgCache = LinkedHashMap<String, Bitmap>()

/** 预览 previewSheen 的桌面同款高光：尺寸按短边比例缩放。 */
fun drawWidgetSheen(canvas: Canvas, w: Int, h: Int,
    pxPerDp: Float, widthDp: Int, heightDp: Int) {
    val scale = widgetFrameScale(widthDp, heightDp)
    val oval = 150f * scale * pxPerDp
    canvas.drawOval(RectF(
        w - oval + 50f * scale * pxPerDp,
        -70f * scale * pxPerDp,
        w + 50f * scale * pxPerDp,
        oval - 70f * scale * pxPerDp),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(w - oval, 0f, w.toFloat(), oval,
                Color.parseColor("#38FFFFFF"), Color.TRANSPARENT,
                Shader.TileMode.CLAMP) })
    val bandH = 56f * scale * pxPerDp
    canvas.drawRect(RectF(0f, 0f, w.toFloat(), bandH),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, bandH,
                Color.parseColor("#24FFFFFF"), Color.TRANSPARENT,
                Shader.TileMode.CLAMP) })
}

/** 皮肤背景位图：按风格配色 + 实际占格圆角，桌面与预览同色同角。 */
fun skinBgBitmap(c: Context, style: String, cornerDp: Float,
    widthDp: Int, heightDp: Int): Bitmap {
    val pal = if (paletteOn(c))
        Palette(prefs(c).getInt("palette_base", accent(c)), accent(c),
            paletteC1(c), paletteC2(c), style, "", "")
    else paletteFor(accent(c))
    val (c1, c2, stroke) = styleBgColors(style, pal.base, pal.c1, pal.c2)
    return widgetGradientBitmap(intArrayOf(c1, c2), stroke,
        widthDp, heightDp, cornerDp)
}

// ---------- 皮肤预设 UI（主题调色页顶部） ----------
internal fun MainActivity.buildSkinSection(): android.view.View {
    migrateRemovedSkin(this)
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL }
    val cur = currentSkin(this)
    val recolored = recoloredSkin(this)
    root.addView(section("皮肤预设",
        "配色、字体、圆角一键换 · 当前：" +
            (cur?.name ?: recolored?.let { "${it.name}·换色" }
                ?: activeSkinName(this)?.let { "$it（已微调）" } ?: "自定义") +
            " · 调色盘改色只换颜色"))
    var rowV: LinearLayout? = null
    SKIN_PRESETS.forEachIndexed { i, skin ->
        if (i % 2 == 0) {
            rowV = row().apply {
                gravity = Gravity.TOP
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                    .apply { topMargin = if (i == 0) 0 else dp(10) } }
            root.addView(rowV) }
        val pal = paletteFor(skin.base)
        val light = skin.style == "white" || skin.style == "pastel"
        val fg = if (light) Color.parseColor("#1D1D1F") else Color.WHITE
        val subC = if (light) Color.parseColor("#6E6E73")
            else Color.parseColor("#D9FFFFFF")
        val sel = cur?.id == skin.id || recolored?.id == skin.id
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            // 卡面与应用后组件同一套取色（styleBgColors），所见即所得
            background = run {
                val (bg1, bg2, bgStroke) =
                    styleBgColors(skin.style, skin.base, pal.c1, pal.c2)
                android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                    intArrayOf(bg1, bg2))
                    .apply { cornerRadius = dp(skin.corner).toFloat()
                        setStroke(dp(1), bgStroke) } }
            if (sel) {
                // 选中：外圈描边用主题色，名字前已有 ✓
                (background as? android.graphics.drawable.GradientDrawable)
                    ?.setStroke(dp(3), accent(this@buildSkinSection))
                elevation = dp(7).toFloat() }
            if (!sel) elevation = dp(3).toFloat()
            layoutParams = LinearLayout.LayoutParams(0, dp(92), 1f).apply {
                if (i % 2 == 0) rightMargin = dp(5) else leftMargin = dp(5) }
            addView(label((if (sel) "✓ " else "") + skin.name, 17f, fg, true)
                .apply {
                    bundledTypeface(this@buildSkinSection, skin.font)
                        ?.let { typeface = it }
                    layoutParams = LinearLayout.LayoutParams(-1, -2)
                    fitSingleLine(this, 12f) })
            // 主题色圆点如实预览应用后的 accent（对比度压暗后的
            // 实际颜色，如奶油黄压暗），不再卡面亮黄、应用变棕
            addView(row().apply {
                setPadding(0, dp(5), 0, 0)
                addView(android.view.View(this@buildSkinSection).apply {
                    background = android.graphics.drawable.GradientDrawable()
                        .apply { shape =
                            android.graphics.drawable.GradientDrawable.OVAL
                            setColor(pal.accent)
                            setStroke(dp(1), Color.parseColor("#59FFFFFF")) }
                    layoutParams = LinearLayout.LayoutParams(dp(13), dp(13))
                        .apply { rightMargin = dp(6) } })
                addView(label(skin.desc, 11.5f, subC).apply {
                    layoutParams = LinearLayout.LayoutParams(-1, -2)
                    fitSingleLine(this, 9f) }) })
            press(this)
            setOnClickListener {
                applySkin(this@buildSkinSection, skin)
                // 调色盘候选色跟上新皮肤的基色，滑杆从皮肤颜色起步
                paletteCandidate = skin.base
                refreshAll(this@buildSkinSection)
                liquidToast(this@buildSkinSection,
                    "已换上「${skin.name}」皮肤", Toast.LENGTH_SHORT).show()
                showTab(2, false) } }
        // 标记供进入动画错峰用（playSkinCardEntrance）：不在
        // 建页时播，预建页建好时用户还没进来，播了等于没播，
        // 露面那一刻 12 张还是整片跳出来
        card.tag = "skinCard:$i"
        rowV!!.addView(card) }
    root.addView(pill("随机组合一套", accent(this)) {
        val skin = randomSkin()
        applySkin(this, skin)
        paletteCandidate = skin.base
        refreshAll(this)
        liquidToast(this, "随机组合已应用，不喜欢再点一次",
            Toast.LENGTH_SHORT).show()
        showTab(2, false)
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(52))
        .apply { topMargin = dp(14) }
        tag = "skinCard:${SKIN_PRESETS.size}" })
    return root
}

/** 圆角微调（主题页高级区）：改完变「自定义」，预设卡不再高亮。
 *  选项下方放真实组件预览，点选后同屏就能看到圆角变化；
 *  桌面组件经 refreshAll 同步同一 skin_corner。 */
internal fun MainActivity.buildCornerSection(): android.view.View {
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL }
    val current = skinCornerDp(this)
    val names = listOf("小", "中", "大", "胶囊")
    val currentName = names[CORNER_OPTIONS.indexOf(current)]
    root.addView(label("圆角", 13f, ink, true)
        .apply { setPadding(0, dp(18), 0, dp(4)) })
    root.addView(label("点选后桌面组件与下方预览立即同步",
        12f, gray).apply { setPadding(0, 0, 0, dp(10)) })
    val cornerRow = row()
    CORNER_OPTIONS.forEachIndexed { index, value ->
        val name = names[index]
        val sel = current == value
        cornerRow.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(dp(6), dp(10), dp(6), dp(10))
            background = if (sel)
                liquidColored(accent(this@buildCornerSection), 18,
                    bands = false)
            else liquidSoft(18, bands = false)
            elevation = 0f; outlineProvider = null
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                .apply { if (index > 0) leftMargin = dp(8) }
            tag = "cornerOption:$value"
            addView(android.view.View(this@buildCornerSection).apply {
                background = android.graphics.drawable.GradientDrawable()
                    .apply {
                        setColor(if (sel) android.graphics.Color.WHITE
                            else accent(this@buildCornerSection))
                        // 48×32 示意图按实际档位等比缩小：
                        // 半径 7 / 9.5 / 12 / 15，四档形状互不相同。
                        // 旧图高 24 且半径 8/12/16/20，后三档全被
                        // 高度截成同一个胶囊形。
                        cornerRadius = dpFloat(value / 4f) }
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(32)) })
            addView(label(name, 13f,
                if (sel) android.graphics.Color.WHITE else ink, true)
                .apply { setPadding(0, dp(6), 0, 0) })
            press(this)
            setOnClickListener {
                prefs(this@buildCornerSection).edit()
                    .putInt("skin_corner", value).apply()
                refreshAll(this@buildCornerSection)
                showTab(2, false) } }) }
    root.addView(cornerRow)

    // 真实组件预览（时钟 2×2、展示数据）：走 preview() 的
    // widgetCornerDp，与桌面 applyStyle/applyWidgetBg 同一真源。
    val previewRow = row().apply {
        gravity = android.view.Gravity.CENTER_VERTICAL
        setPadding(0, dp(14), 0, 0) }
    previewRow.addView(preview(widgets[0], 144,
        exactWDp = 144, exactHDp = 144, sampleData = true).apply {
        tag = "cornerPreview" })
    previewRow.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), 0, 0, 0)
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        addView(label("当前：$currentName", 16f, ink, true))
        addView(label("左侧是实际组件预览\n桌面上的组件同步变化",
            12.5f, gray).apply {
            setLineSpacing(0f, 1.45f)
            setPadding(0, dp(6), 0, 0) }) })
    root.addView(previewRow)
    return root
}

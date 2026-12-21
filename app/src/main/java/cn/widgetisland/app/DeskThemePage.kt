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

// ---------- 桌面预览 ----------
internal fun MainActivity.buildDesk(): View {
    val root = col()
    root.addView(label("桌面预览", 27f, ink, true))
    root.addView(label("先在这里搭好样子，再手动添加到桌面。\n长按预览里的组件可移除。",
        13.5f, gray).apply { setLineSpacing(0f, 1.45f)
        // 均衡换行，末行不留孤字
        if (Build.VERSION.SDK_INT >= 23) breakStrategy =
            android.text.Layout.BREAK_STRATEGY_BALANCED
        setPadding(0, dp(8), 0, dp(20)) })
    // 预览背景走调色盘渐变（壁纸画廊已去掉，不再背 100 张图）
    val deskPal = paletteFor(accent(this))
    val deskC1 = if (paletteOn(this)) paletteC1(this) else deskPal.c1
    val deskC2 = if (paletteOn(this)) paletteC2(this) else deskPal.c2
    val phone = RoundedFrameLayout(this, 34f).apply {
        layoutParams = LinearLayout.LayoutParams(-1, dp(640))
        elevation = dp(6).toFloat()
        background = grad("#2C2C2E", "#0B0B0D", 34,
            Color.parseColor("#4DFFFFFF")) }
    val screen = RoundedFrameLayout(this, 26f).apply {
        layoutParams = FrameLayout.LayoutParams(-1, -1).apply {
            setMargins(dp(9), dp(9), dp(9), dp(9)) } }
    // 预览背景：用户选的图优先（内置壁纸已移除），没有就用调色盘渐变
    val deskBg = java.io.File(filesDir, "desk_bg.jpg")
    // 背景层单独留引用：Dock 毛玻璃要采样它身后这块来模糊
    val deskBgView: View = if (deskBg.exists()) {
        ImageView(this).apply {
            setFileThumb(deskBg, 900)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = FrameLayout.LayoutParams(-1, -1) }
    } else View(this).apply {
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(deskC1, deskC2))
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    screen.addView(deskBgView)
    if (deskBg.exists()) screen.addView(View(this).apply {
        setBackgroundColor(Color.parseColor("#33000000"))
        layoutParams = FrameLayout.LayoutParams(-1, -1) })
    val inside = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    val now = Calendar.getInstance()
    inside.addView(FrameLayout(this).apply {
        layoutParams = LinearLayout.LayoutParams(-1, dp(26))
        addView(label(SimpleDateFormat("HH:mm", Locale.CHINA).format(now.time),
            13f, Color.WHITE, true).apply {
            layoutParams = FrameLayout.LayoutParams(-2, -2,
                Gravity.CENTER_VERTICAL or Gravity.START)
            fitSingleLine(this, 10f)
            setShadowLayer(8f, 0f, 2f, Color.parseColor("#66000000")) })
        // 安卓居中打孔屏：小圆孔+镜头反光，不是苹果药丸挖孔
        addView(FrameLayout(this@buildDesk).apply {
            background = solid(Color.BLACK, 999)
            layoutParams = FrameLayout.LayoutParams(dp(14), dp(14),
                Gravity.CENTER)
            addView(View(this@buildDesk).apply {
                background = solid(Color.parseColor("#1D3557"), 999)
                layoutParams = FrameLayout.LayoutParams(dp(6), dp(6),
                    Gravity.CENTER) })
            addView(View(this@buildDesk).apply {
                background = solid(Color.parseColor("#8EC5FF"), 999)
                layoutParams = FrameLayout.LayoutParams(dp(2), dp(2),
                    Gravity.CENTER).apply {
                    leftMargin = dp(2); bottomMargin = dp(2) } }) })
        addView(label("5G ▂▄▆ ▰", 11f, Color.WHITE, true).apply {
            layoutParams = FrameLayout.LayoutParams(-2, -2,
                Gravity.CENTER_VERTICAL or Gravity.END)
            fitSingleLine(this, 9f)
            setShadowLayer(8f, 0f, 2f, Color.parseColor("#66000000")) }) })
    inside.addView(label(SimpleDateFormat("HH:mm", Locale.CHINA).format(now.time),
        46f, Color.WHITE, true).apply { gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        fitSingleLine(this, 28f)
        setPadding(0, dp(16), 0, 0)
        setShadowLayer(12f, 0f, 3f, Color.parseColor("#66000000")) })
    inside.addView(label(SimpleDateFormat("M月d日 EEEE", Locale.CHINA)
        .format(now.time), 13f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        fitSingleLine(this, 10f)
        setShadowLayer(8f, 0f, 2f, Color.parseColor("#66000000")) })
    val scroll = ScrollView(this).apply {
        isVerticalScrollBarEnabled = false
        layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
            .apply { topMargin = dp(16) } }
    val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val ids = desk()
    if (ids.isEmpty()) grid.addView(label(
        "桌面预览还是空的\n点这里去组件库挑组件",
        14f, Color.WHITE, true).apply { gravity = Gravity.CENTER
        setPadding(0, dp(60), 0, dp(20))
        setShadowLayer(8f, 0f, 2f, Color.parseColor("#66000000"))
        press(this); setOnClickListener { showTab(0, true) } })
    // 网格排版：4 列对齐、统一 12dp 间距。先分行再渲染——
    // 半宽成对、宽组件整行；落单的半宽先从后面拉一个半宽来配，
    // 拉不到就整行展开，不再居中孤零零、间距忽大忽小
    val gapDp = 12
    val gridWDp = (screenWidthDp() - 90).coerceAtLeast(260)
    fun colsOf(w: MainActivity.W) = (defaultSpec(w).split("×")
        .firstOrNull()?.trim()?.toIntOrNull() ?: 2).coerceIn(1, 4)
    fun rowsOf(w: MainActivity.W) = (defaultSpec(w).split("×")
        .getOrNull(1)?.trim()?.toIntOrNull() ?: 2).coerceIn(1, 4)
    // 一格边长：4 列均分网格宽；占格高=行×格+(行-1)×间距，
    // 与宽同一口径，不再 54/120/252 不成比例
    val deskCellDp = (gridWDp - gapDp * 3) / 4
    fun cellHDp(w: MainActivity.W) =
        rowsOf(w) * deskCellDp + (rowsOf(w) - 1) * gapDp
    val queue = ids.mapNotNull { id -> widgets.find { it.id == id } }
        .toMutableList()
    val packedRows = mutableListOf<MutableList<MainActivity.W>>()
    while (queue.isNotEmpty()) {
        val first = queue.removeAt(0)
        if (colsOf(first) >= 4) { packedRows.add(mutableListOf(first)); continue }
        val rowItems = mutableListOf(first)
        var used = colsOf(first)
        while (used < 4) {
            val idx = queue.indexOfFirst { colsOf(it) <= 4 - used }
            if (idx < 0) break
            val nxt = queue.removeAt(idx)
            rowItems.add(nxt); used += colsOf(nxt) }
        packedRows.add(rowItems) }
    var animIdx = 0
    packedRows.forEachIndexed { ri, rowItems ->
        val usedCols = rowItems.sumOf { colsOf(it) }
        // 落单组件保持真实占格居左，不再整行拉伸冒充 4 列
        val expandSingle = false
        val rowH = rowItems.maxOf { cellHDp(it) }
        val rowV = row().apply { gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(-1, dp(rowH))
                .apply { topMargin = if (ri == 0) 0 else dp(gapDp) } }
        rowItems.forEachIndexed { ci, w ->
            val cols = if (expandSingle) 4 else colsOf(w)
            val cellWDp = (gridWDp - gapDp * 3) * cols / 4 +
                gapDp * (cols - 1)
            val cellH = cellHDp(w)
            val cell = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0, dp(cellH), cols.toFloat()).apply {
                    if (ci > 0) leftMargin = dp(gapDp) } }
            cell.addView(preview(w, cellH, spec = defaultSpec(w), sampleData = true,
                slotWidthDp = cellWDp,
                aspectOverride = cellWDp.toFloat() / cellH,
                exactWDp = cellWDp, exactHDp = cellH).apply {
                layoutParams = FrameLayout.LayoutParams(
                    dp(cellWDp), dp(cellH)) })
            press(cell); cell.setOnClickListener { showDetail(w) }
            cell.setOnLongClickListener {
                val d = desk(); d.remove(w.id)
                prefs(this).edit().putString("desk_widgets",
                    d.joinToString(",")).apply()
                liquidToast(this, "已从预览移除「${w.name}」",
                    Toast.LENGTH_SHORT).show()
                showTab(1, false); true }
            enter(cell, animIdx++ * 60L)
            rowV.addView(cell) }
        if (!expandSingle && usedCols < 4) rowV.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                0, 1, (4 - usedCols).toFloat())
                .apply { leftMargin = dp(gapDp) } })
        grid.addView(rowV) }
    scroll.addView(grid); inside.addView(scroll)
    // Dock 真毛玻璃：垫层采样预览背景图身后区域模糊，行本身只染色罩
    val dockBackdrop = ImageView(this).apply {
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    // Dock 可左右滑动：图标比一屏多，横滑查看（安卓桌面 Dock 习惯）
    val dockRow = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(10), dp(10), dp(10))
        listOf(0 to "#34C759", 1 to "#0A84FF", 2 to "#5E5CE6",
            5 to "#FF9500", 9 to "#FF2D55", 4 to "#FFCC00",
            6 to "#1C1C1E", 8 to "#00C7BE").forEachIndexed { idx, (kind, c) ->
            addView(FrameLayout(this@buildDesk).apply {
                background = liquidColored(Color.parseColor(c), 16, bands = false)
                elevation = 0f; outlineProvider = null
                layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply {
                    if (idx > 0) leftMargin = dp(12) }
                addView(lineIcon(kind, Color.WHITE, 27).apply {
                    layoutParams = FrameLayout.LayoutParams(dp(27), dp(27),
                        Gravity.CENTER) }) }) } }
    val dockScroll = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        background = glass(30)
        layoutParams = FrameLayout.LayoutParams(-1, -2)
        addView(dockRow) }
    val dockWrap = FrameLayout(this).apply {
        layoutParams = LinearLayout.LayoutParams(-1, -2)
        addView(dockBackdrop); addView(dockScroll) }
    rounded(dockWrap, 30)
    // 先采一版（渐变背景立刻有），背景图异步缩略图加载完再采一版
    dockWrap.post {
        captureBackdrop(deskBgView, dockWrap)?.let {
            applyBackdrop(dockBackdrop, it, 30) } }
    dockWrap.postDelayed({
        captureBackdrop(deskBgView, dockWrap)?.let {
            applyBackdrop(dockBackdrop, it, 30) } }, 420)
    inside.addView(dockWrap)
    screen.addView(inside)
    // 手机框四角：外框与屏幕都按圆角裁剪，背景/组件/Dock
    // 一律裁进屏幕圆角内，四角不露直角（只裁 screen 时
    // 背景层与阴影仍可能在角上露方边）
    rounded(screen, 26); rounded(phone, 34)
    screen.clipChildren = true; phone.clipChildren = true
    rounded(deskBgView, 26)
    phone.addView(screen); enter(phone); root.addView(phone)

    root.addView(row().apply {
        setPadding(0, dp(18), 0, 0)
        addView(pill("随机搭配", accent(this@buildDesk)) {
            // 确认提示只第一次弹，之后点就直接换，不反复打扰
            val hinted = prefs(this@buildDesk)
                .getBoolean("random_desk_hinted", false)
            if (desk().isNotEmpty() && !hinted) {
                prefs(this@buildDesk).edit()
                    .putBoolean("random_desk_hinted", true).apply()
                LiquidAlertBuilder(this@buildDesk)
                    .setTitle("换成随机搭配？")
                    .setMessage("只换这里的预览，手机桌面不变。")
                    .setPositiveButton("随机换") { _, _ -> randomDesk() }
                    .setNegativeButton("保留现在的", null).show()
            } else randomDesk() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f) })
        addView(pill("去调色盘配色", softFill, ink) {
            showTab(2, true) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
                .apply { leftMargin = dp(10) } })
        addView(pill("清空", softFill, ink) {
            if (desk().isEmpty()) {
                liquidToast(this@buildDesk, "桌面预览已经是空的",
                    Toast.LENGTH_SHORT).show(); return@pill }
            LiquidAlertBuilder(this@buildDesk)
                .setTitle("清空桌面预览？")
                .setMessage("只清这里的预览，手机桌面不变。")
                .setPositiveButton("清空") { _, _ ->
                    prefs(this@buildDesk).edit()
                        .putString("desk_widgets", "").apply()
                    showTab(1, false) }
                .setNegativeButton("取消", null).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(dp(76), dp(48))
                .apply { leftMargin = dp(10) } }) })
    root.addView(row().apply {
        setPadding(0, dp(12), 0, 0)
        addView(pill("选我的图片", softFill, ink) { pickDeskBg() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f) })
        addView(pill("保存为图片", accent(this@buildDesk)) {
            saveDeskImage(phone) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
                .apply { leftMargin = dp(10) } })
        if (deskBg.exists()) addView(pill("去掉背景图", softFill, ink) {
            deskBg.delete(); showTab(1, false)
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
            .apply { leftMargin = dp(10) } }) })
    root.addView(label("预览背景随调色盘变化 · 风格：${
        styles.find { it.first == style() }?.second ?: style()}",
        12f, gray).apply { gravity = Gravity.CENTER
        fitSingleLine(this, 10f)
        setPadding(0, dp(13), 0, 0) })
    return pageScroll(root)
}

// ---------- 主题调色 ----------
internal fun MainActivity.buildTheme(): View {
    val root = col()
    root.addView(label("主题调色", 27f, ink, true))
    root.addView(label("用调色盘自己配，组件自动跟上",
        13.5f, gray).apply { setLineSpacing(0f, 1.45f)
        setPadding(0, dp(8), 0, 0) })
    root.addView(buildSkinSection())
    root.addView(section("常用调整", "调色盘与组件风格，改完桌面同步"))
    root.addView(buildPaletteSection())

    root.addView(section("组件风格", "白卡 / 渐变 / 粉彩 / 暗色，桌面组件同步"))
    val styleRow = row()
    styles.forEach { (key, name) ->
        styleRow.addView(chip(name, style() == key) {
            prefs(this).edit().putString("widget_style", key).apply()
            refreshAll(this); showTab(2, false) }) }
    root.addView(hScroll(styleRow))
    root.addView(label(styleDescription(style()) +
        "。表盘/海洋保留专属底；设了照片背景的组件以照片为准、文字转白。",
        12f, gray).apply { setLineSpacing(0f, 1.45f)
        setPadding(0, dp(10), 0, 0) })
    val demo = widgets[0]
    root.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(14), 0, 0)
        addView(preview(demo, screenWidthDp() - 40,
            spec = defaultSpec(demo),
            slotWidthDp = screenWidthDp() - 40,
            cellDp = (screenWidthDp() - 40) / 4)) })

    root.addView(section("高级", "圆角、字体、表盘样式"))
    val advancedBox = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        visibility = if (themeAdvancedExpanded) View.VISIBLE else View.GONE }
    root.addView(listRow(
        if (themeAdvancedExpanded) "收起高级选项" else "展开高级选项",
        2, accent(this)) {
        themeAdvancedExpanded = !themeAdvancedExpanded
        showTab(2, false) }.apply {
        layoutParams = LinearLayout.LayoutParams(-1, dp(58)) })
    advancedBox.addView(buildCornerSection())
    advancedBox.addView(section("字体与表盘", "字体会用到 App 和桌面组件的大字上"))
    val fontCard = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = liquidCard(26)
        elevation = 0f; outlineProvider = null; setPadding(dp(20), dp(8), dp(20), dp(20)) }
    fontCard.addView(fontControls { showTab(2, false) })
    fontCard.addView(label("表盘样式", 13f, ink, true)
        .apply { setPadding(0, dp(16), 0, dp(9)) })
    fontCard.addView(chipRow(listOf(
        "ocean" to "海洋蓝", "minimal" to "极简白",
        "pink" to "蜜桃粉", "dark" to "星夜黑", "sunset" to "落日橙"),
        prefs(this).getString("dial_style", "ocean") ?: "ocean") { key ->
        prefs(this).edit().putString("dial_style", key).apply()
        refreshAll(this); showTab(2, false) })
    advancedBox.addView(fontCard)
    root.addView(advancedBox)

    return pageScroll(root)
}

// ---------- 我的 ----------

/** 选一张自己的图片做桌面预览背景（内置壁纸已移除时也能用）。 */
internal fun MainActivity.pickDeskBg() {
    try {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "image/*" }, 47)
    } catch (e: Throwable) {
        liquidToast(this, "打不开选图，请重试", Toast.LENGTH_SHORT).show() }
}

/** 导出桌面预览（手机框+组件+壁纸）为 PNG 保存到相册。
 *  Android 10+ 走 MediaStore 免权限；旧系统存 App 外部目录。 */
internal fun MainActivity.saveDeskImage(phone: View) {
    try {
        if (phone.width <= 0 || phone.height <= 0) {
            liquidToast(this, "预览还没画好，稍后再试",
                Toast.LENGTH_SHORT).show(); return }
        val bmp = Bitmap.createBitmap(phone.width, phone.height,
            Bitmap.Config.ARGB_8888)
        phone.draw(Canvas(bmp))
        val name = "蓝鲸小岛桌面预览-" +
            SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA)
                .format(java.util.Date()) + ".png"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/蓝鲸小岛")
                put(android.provider.MediaStore.Images.Media.IS_PENDING, 1) }
            val uri = contentResolver.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values) ?: throw IllegalStateException("insert failed")
            contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            values.clear()
            values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            liquidToast(this, "已保存到相册 Pictures/蓝鲸小岛",
                Toast.LENGTH_LONG).show()
        } else {
            val dir = getExternalFilesDir(
                android.os.Environment.DIRECTORY_PICTURES)
            val f = java.io.File(dir, name)
            FileOutputStream(f).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            liquidToast(this, "已保存到 ${f.absolutePath}",
                Toast.LENGTH_LONG).show()
        }
        bmp.recycle()
    } catch (e: Throwable) {
        CrashGuard.log(this, "saveDeskImage", e)
        liquidToast(this, "保存失败，请重试", Toast.LENGTH_SHORT).show() }
}

/** 按圆角显式裁剪子层的 FrameLayout：clipToOutline 在软件绘制/
 *  部分机型上不裁子层，手机框四角会露直角，这里 dispatchDraw
 *  先 clipPath 再画，硬件软件绘制都生效。 */
internal class RoundedFrameLayout(c: android.content.Context,
    private val radiusDp: Float) : FrameLayout(c) {
    private val clipPath = Path()
    override fun dispatchDraw(canvas: Canvas) {
        val r = radiusDp * resources.displayMetrics.density
        clipPath.reset()
        clipPath.addRoundRect(RectF(0f, 0f, width.toFloat(),
            height.toFloat()), r, r, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(clipPath)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(save)
    }
}

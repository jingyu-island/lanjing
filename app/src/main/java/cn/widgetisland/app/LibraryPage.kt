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

// ---------- 组件库 ----------
internal fun MainActivity.buildLibrary(): View {
    val root = col()
    // 吉祥物头图：左文右鲸，鲸鱼完整露脸，不再把标题压在脸上
    val hero = FrameLayout(this).apply {
        // 标签胶囊已删，文字不再挤占；头图收至 176dp
        layoutParams = LinearLayout.LayoutParams(-1, dp(176))
        background = if (isDark()) LiquidGlassDrawable(dp(28).toFloat(),
                Color.parseColor("#E6173A56"), Color.parseColor("#E63A2B4A"),
                rimTopAlpha = 170, rimBottomAlpha = 80, sheenAlpha = 44,
                dark = true)
            else LiquidGlassDrawable(dp(28).toFloat(),
                Color.parseColor("#E6E7F2FE"), Color.parseColor("#D9D9ECFD"),
                rimTopAlpha = 245, rimBottomAlpha = 120, sheenAlpha = 62)
        elevation = 0f; outlineProvider = null }
    // 气泡装饰：角色感来自小岛氛围，不靠大图裁切
    hero.addView(object : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            val bubbles = listOf(
                Triple(0.05f, 0.14f, 0.028f), Triple(0.47f, 0.10f, 0.022f),
                Triple(0.56f, 0.90f, 0.034f), Triple(0.95f, 0.08f, 0.024f),
                Triple(0.28f, 0.95f, 0.018f))
            bubbles.forEachIndexed { i, (x, y, r) ->
                paint.color = if (i % 2 == 0)
                    Color.parseColor(if (isDark()) "#2EFFFFFF" else "#8CFFFFFF")
                else Color.parseColor(if (isDark()) "#2EF6CBD9" else "#40F2A9C4")
                c.drawCircle(width * x, height * y, width * r, paint) }
        }
    }.apply { layoutParams = FrameLayout.LayoutParams(-1, -1) })
    // 底部渐变压暗：文字移到下部，压暗衬底保对比，不压鲸鱼脸
    hero.addView(View(this).apply {
        layoutParams = FrameLayout.LayoutParams(-1, dp(96), Gravity.BOTTOM)
        background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.TRANSPARENT,
                Color.parseColor(if (isDark()) "#660B1E30" else "#1F0F3B5C"))) })
    hero.addView(row().apply {
        gravity = Gravity.BOTTOM
        setPadding(dp(22), dp(18), dp(18), dp(18))
        layoutParams = FrameLayout.LayoutParams(-1, -1)
        addView(LinearLayout(this@buildLibrary).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            addView(label("● 蓝鲸陪你布置桌面", 11.5f,
                if (isDark()) Color.parseColor("#8FE3FF") else accent(this@buildLibrary),
                true).apply {
                letterSpacing = 0.08f
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitSingleLine(this, 10f) })
            addView(label("蓝鲸小岛", 30f, ink, true).apply {
                setPadding(0, dp(7), 0, 0)
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitSingleLine(this, 18f) })
            addView(label("把桌面收拾成\n你喜欢的样子", 13.5f, gray).apply {
                setLineSpacing(0f, 1.5f); setPadding(0, dp(8), 0, 0) }) })
        // 小屏/大字体：吉祥物随屏宽收小，别把标题挤成省略号
        val heroW = resources.displayMetrics.widthPixels /
            resources.displayMetrics.density
        val mascotW = if (heroW < 360f) 96 else 140
        addView(mascotImage(0.19f).apply {
            layoutParams = LinearLayout.LayoutParams(dp(mascotW),
                dp(mascotW * 108 / 140))
                .apply { leftMargin = dp(12) }
            contentDescription = "蓝鲸吉祥物" }) })
    rounded(hero, 28); enter(hero); root.addView(hero)
    // 手动添加教程常驻组件库：桌面还没有组件时展开，
    // 已有至少一个时自动收成一行；数量回到 0 时重新展开。
    val placedNow = placedCount()
    val guide = LinearLayout(this).apply {
        tag = "manual_add_guide"
        orientation = LinearLayout.VERTICAL
        background = liquidCard(24)
        elevation = 0f; outlineProvider = null
        layoutParams = LinearLayout.LayoutParams(-1, -2)
            .apply { topMargin = dp(16) }
    }
    fun renderGuide() {
        guide.removeAllViews()
        val expanded = manualGuideExpanded ?: (placedNow <= 0)
        if (!expanded) {
            guide.setPadding(dp(20), dp(15), dp(20), dp(15))
            guide.contentDescription = "添加教程，展开"
            guide.addView(row().apply {
                addView(label("添加教程 · 展开", 14.5f, ink, true).apply {
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
                addView(label("›", 20f, gray, true))
            })
            guide.setOnClickListener {
                manualGuideExpanded = true
                renderGuide()
            }
            return
        }
        guide.setPadding(dp(20), dp(18), dp(20), dp(18))
        guide.contentDescription = "怎么添加到桌面"
        guide.setOnClickListener(null)
        guide.addView(row().apply {
            addView(label("怎么添加到桌面", 17f, ink, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
            addView(label("收起", 13f, accent(this@buildLibrary), true)
                .apply {
                    setPadding(dp(10), dp(6), dp(2), dp(6))
                    contentDescription = "收起添加教程"
                    press(this)
                    setOnClickListener {
                        manualGuideExpanded = false
                        renderGuide()
                    }
                })
        })
        listOf(
            "长按桌面空白处",
            "点“小组件 / 窗口小工具 / 桌面插件”（各品牌叫法不同），搜索“蓝鲸”",
            "选一个组件拖到桌面，在弹出的设置页选风格和大小，点完成"
        ).forEachIndexed { i, text ->
            guide.addView(row().apply {
                gravity = Gravity.TOP
                setPadding(0, dp(if (i == 0) 14 else 11), 0, 0)
                addView(label("${i + 1}", 12f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER
                    background = solid(accent(this@buildLibrary), 999)
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
                })
                addView(label(text, 14f, ink).apply {
                    setLineSpacing(0f, 1.45f)
                    setPadding(dp(11), dp(1), 0, 0)
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                })
            })
        }
        guide.addView(label("放好后长按可拉伸大小", 12.5f, faint)
            .apply { setPadding(dp(35), dp(12), 0, 0) })
    }
    renderGuide()
    enter(guide, 40); root.addView(guide)
    // 常用组件，点一个看手动添加轻提示
    root.addView(section("常用组件",
        if (placedNow <= 0) "第一次用？点一个，看怎么添加"
        else "按「${vibeName()}」偏好推荐，点一个看怎么添加；想换样式点组件卡片看大图"))
    val quickRow = row()
    quickIds().mapNotNull { id -> widgets.find { it.id == id } }
        .forEach { w ->
            quickRow.addView(chip(w.name, false) {
                touchRecent(w.id); showHowToAdd(w) }) }
    quickRow.addView(chip("换风格偏好", false) { showVibePicker(false) })
    root.addView(hScroll(quickRow))
    val recent = recentWidgets()
    if (recent.isNotEmpty()) {
        root.addView(label("最近看过", 13.5f, ink, true)
            .apply { setPadding(dp(2), dp(22), 0, dp(11)) })
        val recentRow = row()
        recent.forEach { w ->
            recentRow.addView(chip(w.name, false) {
                showDetail(w) }) }
        root.addView(hScroll(recentRow))
    }

    // 搜索
    val search = EditText(this).apply {
        setSingleLine(true)
        hint = "搜索组件，如相册、情侣"
        setText(query); setSelection(query.length)
        textSize = 14.5f; setTextColor(ink); setHintTextColor(faint)
        background = inputBg(999); elevation = 0f; outlineProvider = null
        setPadding(dp(20), dp(14), dp(20), dp(14))
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim() ?: ""
                // 防抖：连续打字不每键重建 37 张卡
                searchHandler.removeCallbacks(searchRunnable)
                searchHandler.postDelayed(searchRunnable, 180) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        }) }
    val clearSearch = pill("清除", softFill, ink) {
        query = ""; search.setText(""); fillGrid()
    }.apply {
        layoutParams = LinearLayout.LayoutParams(dp(68), dp(48))
            .apply { leftMargin = dp(10) }
        visibility = if (query.isEmpty()) View.GONE else View.VISIBLE }
    search.addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(s: Editable?) {
            clearSearch.visibility =
                if (s.isNullOrEmpty()) View.GONE else View.VISIBLE }
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    })
    root.addView(row().apply {
        setPadding(0, dp(22), 0, 0)
        addView(search); addView(clearSearch) })

    // 分类
    val catRow = row().apply { setPadding(0, dp(16), 0, dp(2)) }
    cats.forEach { c ->
        catRow.addView(chip(if (c == "收藏") "收藏" else c, cat == c) {
            // 搜索中点分类：清掉搜索词让分类真正生效，
            // 不然结果不变、像点了没反应
            cat = c; query = ""; showTab(0, false) }) }
    root.addView(hScroll(catRow))

    gridBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    root.addView(gridBox); fillGrid()
    root.addView(label("长按桌面空白处 → 小组件/窗口小工具/桌面插件 → 搜「蓝鲸」，手动添加全部 ${widgets.size} 个",
        12f, gray).apply { gravity = Gravity.CENTER
        setPadding(0, dp(24), 0, 0) })
    val sv = pageScroll(root)
    if (pendingGuideScroll) {
        pendingGuideScroll = false
        val delay = pendingGuideScrollDelay
        sv.postDelayed({
            if (guide.isAttachedToWindow)
                sv.smoothScrollTo(0,
                    (guide.top - dp(16)).coerceAtLeast(0))
        }, delay)
    }
    // 右侧回顶部小箭头：真毛玻璃圆钮（垫层采样身后列表模糊），
    // 滚动一段后淡入，点回搜索区；底边距避开悬浮底栏
    val topBackdrop = ImageView(this).apply {
        layoutParams = FrameLayout.LayoutParams(-1, -1) }
    val topBtn = FrameLayout(this).apply {
        layoutParams = FrameLayout.LayoutParams(dp(44), dp(44),
            Gravity.BOTTOM or Gravity.END)
            .apply { rightMargin = dp(18); bottomMargin = dp(18) }
        background = glass(999); elevation = 0f; outlineProvider = null
        addView(topBackdrop)
        alpha = 0f; visibility = View.GONE
        contentDescription = "回到搜索区"
        addView(object : View(this@buildLibrary) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND; color = ink }
            override fun onDraw(c: Canvas) {
                val u = minOf(width, height).toFloat()
                paint.strokeWidth = u * 0.09f
                val path = Path().apply {
                    moveTo(width / 2f - u * 0.20f, height / 2f + u * 0.10f)
                    lineTo(width / 2f, height / 2f - u * 0.14f)
                    lineTo(width / 2f + u * 0.20f, height / 2f + u * 0.10f) }
                c.drawPath(path, paint) }
        }.apply { layoutParams = FrameLayout.LayoutParams(dp(24), dp(24),
            Gravity.CENTER) })
        press(this)
        setOnClickListener {
            sv.smoothScrollTo(0, (search.top - dp(14)).coerceAtLeast(0)) } }
    rounded(topBtn, 22)
    var lastTopSampleAt = 0L
    sv.setOnScrollChangeListener { _, _, y, _, _ ->
        // 滚动采样节流 80ms：每帧采+模糊会跟滚动抢主线程
        val nowMs = android.os.SystemClock.uptimeMillis()
        if (topBtn.visibility == View.VISIBLE && nowMs - lastTopSampleAt >= 80) {
            lastTopSampleAt = nowMs
            captureBackdrop(sv, topBtn)?.let {
                applyBackdrop(topBackdrop, it, 22) } }
        val show = y > dp(480)
        if (show && topBtn.visibility != View.VISIBLE) {
            topBtn.visibility = View.VISIBLE
            // 首现就采样身后列表模糊，不等下一次滚动才有毛玻璃
            topBtn.post {
                captureBackdrop(sv, topBtn)?.let {
                    applyBackdrop(topBackdrop, it, 22) } }
            topBtn.scaleX = 0.8f; topBtn.scaleY = 0.8f
            topBtn.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(260)
                .setInterpolator(PathInterpolator(0.22f, 1f, 0.36f, 1f)).start()
        } else if (!show && topBtn.visibility == View.VISIBLE) {
            topBtn.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f)
                .setDuration(200)
                .withEndAction { topBtn.visibility = View.GONE }.start() } }
    return FrameLayout(this).apply {
        addView(sv, FrameLayout.LayoutParams(-1, -1))
        addView(topBtn) }
}

// 页签滚动位置保存要穿透浮动按钮的包裹层找到 ScrollView
internal fun findScroll(v: View?): ScrollView? {
    if (v is ScrollView) return v
    if (v is FrameLayout) for (i in 0 until v.childCount)
        findScroll(v.getChildAt(i))?.let { return it }
    return null
}


/** 库预览展示数据：用户已有数据不覆盖；注入后建预览、随即恢复原值。 */
internal fun <T> MainActivity.withSampleData(w: MainActivity.W,
                                            block: () -> T): T {
    val raw = rawPrefs(this)
    val today = java.text.SimpleDateFormat("yyyyMMdd", Locale.CHINA)
        .format(java.util.Date())
    val sample = mutableMapOf<String, Any>()
    fun putStr(k: String, v: String) {
        if ((raw.getString(k, "") ?: "").isBlank()) sample[k] = v }
    fun putInt(k: String, v: Int) {
        if (raw.getInt(k, 0) == 0) sample[k] = v }
    when (w.id) {
        "weather" -> { putStr("weather_city", "上海")
            putStr("weather_desc", "晴"); putStr("weather_temp", "23")
            putStr("weather_detail", "微风，适合出门走走")
            putStr("weather_updated", "刚刚") }
        "todo" -> putStr("todos", "晨跑 3 公里\n买咖啡豆\n给妈妈打电话")
        "note" -> putStr("note", "周末去海边\n记得带相机")
        "water" -> { sample["water_day"] = today; putInt("water_n", 5) }
        "habit" -> { sample["habit_last"] = today
            putInt("habit_streak", 12); putInt("habit_total", 86) }
        "steps" -> { sample["step_day"] = today; putInt("step_today", 6820) }
        "counter" -> putInt("counter", 42)
        "decision" -> { putInt("dec_idx", 0); putInt("dec_count", 7) }
        "love" -> if (raw.getLong("love_start", 0L) == 0L)
            sample["love_start"] = System.currentTimeMillis() -
                520L * 24 * 3600 * 1000
    }
    if (sample.isEmpty()) return block()
    val saved = sample.keys.associateWith { k ->
        if (raw.contains(k)) raw.all[k] else null }
    val e = raw.edit()
    sample.forEach { (k, v) -> when (v) {
        is String -> e.putString(k, v)
        is Int -> e.putInt(k, v)
        is Long -> e.putLong(k, v) } }
    e.commit()
    try { return block() } finally {
        val r = raw.edit()
        saved.forEach { (k, v) -> when (v) {
            null -> r.remove(k)
            is String -> r.putString(k, v)
            is Int -> r.putInt(k, v)
            is Long -> r.putLong(k, v)
            else -> r.remove(k) } }
        r.commit() }
}

// provider XML 实际声明的默认规格（targetCellWidth/Height），
// 卡片标签与半宽/整行分类以它为准，不手写
private val providerSpecCache2 = mutableMapOf<String, String>()
internal fun MainActivity.providerSpec(w: MainActivity.W): String =
    providerSpecCache2.getOrPut(w.id) {
        val resName = when (w.id) {
            "pomo" -> "widget_pomodoro"
            "count" -> "widget_countdown"
            else -> "widget_${w.id}" }
        val resId = resources.getIdentifier(resName, "xml", packageName)
        var spec = w.size
        if (resId != 0) try {
            val parser = resources.getXml(resId)
            var event = parser.eventType
            while (event != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (event == org.xmlpull.v1.XmlPullParser.START_TAG &&
                    parser.name == "appwidget-provider") {
                    val ns = "http://schemas.android.com/apk/res/android"
                    val cw = parser.getAttributeValue(ns, "targetCellWidth")
                    val ch = parser.getAttributeValue(ns, "targetCellHeight")
                    if (cw != null && ch != null) spec = "$cw×$ch"
                    break }
                event = parser.next() }
            parser.close()
        } catch (e: Throwable) { CrashGuard.log(this, "providerSpec", e) }
        spec }

internal fun MainActivity.fillGrid() {
    val box = gridBox ?: return
    box.removeAllViews()
    val fav = favs()
    val aliases = mapOf(
        "photo" to "相册 照片 图片 合照 自拍 宠物照",
        "love" to "情侣 恋爱 纪念日 在一起 周年 结婚 相识",
        "count" to "生日 考试 倒计时 纪念日",
        "steps" to "运动 健身 走路 步行",
        "water" to "喝水 饮水 健康",
        "todo" to "清单 任务 日程 计划",
        "calendar" to "日历 日期 日程 月历",
        "clock" to "时间 时钟 表",
        "analog" to "表盘 指针 手表",
        "work" to "下班 上班 打工",
        "salary" to "工资 发薪 钱",
        "music" to "歌曲 播放 歌单",
        "earphone" to "耳机 AirPods 蓝牙",
        "decision" to "吃什么 选择 纠结 抽签",
        "habit" to "打卡 坚持 早起 健身",
        "badge" to "工牌 名牌 身份",
        "pet" to "鲸鱼 宠物 喝水 步数 番茄 小蓝鲸",
        "weather" to "天气 温度 下雨",
        "battery" to "电量 充电 电池")
    // 有搜索词时跨全部分类搜，不被当前分类悄悄限定
    val base = if (query.isNotEmpty()) widgets else widgets.filter { w ->
        cat == "全部" || (cat == "收藏" && w.id in fav) || w.cat == cat }
    // 模糊搜索：拼音/首字母/子序列/错字，按相关度排序
    val list = if (query.isEmpty()) base else base
        .map { w -> w to fuzzyScore(query, w.id, w.name, w.desc, w.cat,
            aliases[w.id]) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .map { it.first }
    if (list.isEmpty()) {
        box.addView(label(if (cat == "收藏" && query.isEmpty())
            "还没有收藏，点组件卡片上的星标收藏它"
            else "没找到「$query」，试试拼音或首字母，如 xiangce / xc",
            14f, gray).apply { gravity = Gravity.CENTER
            setPadding(0, dp(44), 0, dp(20)) })
        return
    }
    if (query.isNotEmpty()) box.addView(label("找到 ${list.size} 个组件",
        12.5f, gray).apply { setPadding(dp(4), dp(14), 0, 0) })
    // 小屏或大字体：单列，半宽卡在 320dp+大字下只剩省略号
    val gridCols = if (screenWidthDp() < 360 ||
        (screenWidthDp() < 400 &&
            resources.configuration.fontScale > 1.15f)) 1 else 2
    // 按规格分两种卡：1×1/2×1/2×2 半宽一排两个，
    // 4×2/4×4 整行独占一行；顺序不变，半宽攒满两个成行，
    // 遇到整行卡先把落单半宽补位成行再放整行卡
    fun buildCard(w: MainActivity.W, wide: Boolean): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = liquidCard(24, bands = false) // 单层边框
            elevation = 0f; outlineProvider = null
            setPadding(dp(10), dp(10), dp(10), dp(12))
            // 整卡可点进详情（星标/列表行自己拦截）
            setOnClickListener { showDetail(w) } }
        // 槽高固定保卡片整齐；预览按格定尺寸居中留白，
        // 1×1/2×2/4×4 不再等大，规格标注与示图一致
        // 槽宽必须扣全：页面左右 pad 20×2 + 两卡间距 16 + 卡内 pad 10×2，
        // 旧公式 (屏宽-76)/2 多算 10dp，4 列预览居中后左右各溢出 5dp 贴卡边
        val libSlotW = if (wide || gridCols == 1) screenWidthDp() - 60
            else (screenWidthDp() - 96) / 2
        // 半宽卡（1×1/2×1/2×2）：预览宽约占卡片宽 65%，居中留白，
        // 不再撑满槽宽贴边；整行卡在下一项单独处理
        val spec0 = providerSpec(w)
        val halfSpec = specCols(spec0) <= 2
        val cardW = libSlotW + 20
        // 预览框固定高：半宽卡一类 136、整行卡一类 200，
        // 预览在框内等比缩放留边距，不拉伸不裁切不顶边，
        // 同类卡片高度一致
        // 月历 4×4 整行卡：预览放大到卡宽约 68%，框高随之长，
        // 不再被 200dp 固定框压成卡宽一半
        val calendarBig = w.id == "calendar" && wide &&
            specCols(spec0) >= 4 && specRows(spec0) >= 4
        val boxH = if (calendarBig) (cardW * 0.68f).toInt() + 16
            else if (wide) 200 else 136
        val fitW = libSlotW - 24
        val fitH = boxH - 16
        val previewW = if (calendarBig) (cardW * 0.68f).toInt()
        else if (halfSpec && !wide && gridCols == 2)
            (cardW * 0.65f).toInt()
        else minOf(fitW, fitH * specCols(spec0) / specRows(spec0))
        // 库预览用展示数据：只在用户还没数据时临时注入，
        // 建完预览立刻原样恢复，不改用户数据、不刷新桌面
        val previewView = withSampleData(w) {
            preview(w, fitH, spec = spec0, slotWidthDp = previewW, sampleData = true,
                cellDp = previewW / specCols(spec0)) }
        // 星标在卡片右上角留白行，不压预览内容
        val isFav = w.id in fav
        val starBtn = FrameLayout(this@fillGrid).apply {
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            background = liquidSoft(999, bands = false)
            elevation = 0f; outlineProvider = null
            contentDescription = if (isFav) "取消收藏${w.name}" else "收藏${w.name}"
            addView(lineIcon(4,
                if (isFav) Color.parseColor("#F15B7A") else gray, 21, isFav)
                .apply { layoutParams = FrameLayout.LayoutParams(dp(21), dp(21),
                    Gravity.CENTER) })
            press(this)
            setOnClickListener {
                val f = favs()
                if (w.id in f) f.remove(w.id) else f.add(w.id)
                prefs(this@fillGrid).edit().putStringSet("favs", f).apply()
                animate().scaleX(1.35f).scaleY(1.35f).setDuration(110)
                    .withEndAction { fillGrid() }.start()
                liquidToast(this@fillGrid,
                    if (w.id in f) "已收藏「${w.name}」" else "已取消收藏",
                    Toast.LENGTH_SHORT).show() } }
        card.addView(row().apply {
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(-1, dp(36))
            addView(starBtn) })
        card.addView(FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, dp(boxH))
            addView(previewView.apply {
                val oldLp = layoutParams
                layoutParams = FrameLayout.LayoutParams(
                    oldLp.width, oldLp.height, Gravity.CENTER)
                press(this); setOnClickListener { showDetail(w) } })
        })
        card.addView(row().apply {
            setPadding(dp(5), dp(13), dp(5), 0)
            // 每张卡带自己的颜色点，不再千卡一面
            addView(View(this@fillGrid).apply {
                background = grad(w.c1, w.c2, 999)
                layoutParams = LinearLayout.LayoutParams(dp(9), dp(9))
                    .apply { rightMargin = dp(7) } })
            addView(label(w.name, 16f, ink, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                fitSingleLine(this, 12f) })
            addView(label(providerSpec(w), 11f, gray, true).apply {
                fitSingleLine(this, 9f)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                background = liquidSoft(999, bands = false) }) })
        val placedN = placedMap()[w.cls] ?: 0
        card.addView(label(w.desc +
            if (placedN > 0) " · 已在桌面×$placedN" else "", 12.5f,
            if (placedN > 0) accent(this@fillGrid) else gray).apply {
            setLineSpacing(0f, 1.4f); minLines = 2; maxLines = 2
            setPadding(dp(5), dp(5), dp(5), dp(11)) })
        // 操作按钮（选我的照片/设置纪念日）只在详情页：
        // 库卡不再多一行，同排卡片高度一致
        return card
    }
    var pendingHalf: LinearLayout? = null
    var enterIdx = 0
    fun addRow(cards: List<LinearLayout>) {
        val r = row().apply { gravity = Gravity.TOP
            layoutParams = LinearLayout.LayoutParams(-1, -2)
                .apply { topMargin = dp(16) } }
        cards.forEachIndexed { idx, c ->
            c.layoutParams = if (cards.size == 1)
                LinearLayout.LayoutParams(-1, -2)
            else LinearLayout.LayoutParams(0, -1, 1f).apply {
                if (idx == 0) rightMargin = dp(8) else leftMargin = dp(8) }
            enter(c, (enterIdx++ % 6) * 55L)
            r.addView(c) }
        if (cards.size == 1 && gridCols == 2 &&
            cards[0].tag == "half") {
            // 落单半宽补空位，不拉伸冒充整行
            cards[0].layoutParams =
                LinearLayout.LayoutParams(0, -1, 1f)
                    .apply { rightMargin = dp(8) }
            r.addView(View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    .apply { leftMargin = dp(8) } }) }
        box.addView(r)
    }
    list.forEach { w ->
        val wide = gridCols == 1 || specCols(providerSpec(w)) >= 4
        val card = buildCard(w, wide)
        card.tag = if (wide) "wide" else "half"
        if (wide) {
            pendingHalf?.let { addRow(listOf(it)); pendingHalf = null }
            addRow(listOf(card))
        } else if (pendingHalf == null) {
            pendingHalf = card
        } else {
            addRow(listOf(pendingHalf!!, card)); pendingHalf = null
        }
    }
    pendingHalf?.let { addRow(listOf(it)) }
}

internal fun MainActivity.randomDesk() {
    // 随机搭配必须整组落在手机框可视区内：先按桌面预览同一口径
    // 算打包总高，超预算的组合不选；行数>2 的大规格（如月历 4×4，
    // 以及用户把某组件默认规格改成 4×4 的情况）不进随机池。
    fun cols(w: MainActivity.W) = (defaultSpec(w).split("×")
        .firstOrNull()?.trim()?.toIntOrNull() ?: 2).coerceIn(1, 4)
    fun rows(w: MainActivity.W) = (defaultSpec(w).split("×")
        .getOrNull(1)?.trim()?.toIntOrNull() ?: 2).coerceIn(1, 4)
    val gapDp = 12
    val gridWDp = (screenWidthDp() - 90).coerceAtLeast(260)
    val cellDp = (gridWDp - gapDp * 3) / 4
    fun cellH(w: MainActivity.W) = rows(w) * cellDp + (rows(w) - 1) * gapDp
    // 与 DeskThemePage 相同的分行打包，算整组总高（含行间距）
    fun packedH(pick: List<MainActivity.W>): Int {
        val queue = pick.toMutableList()
        var total = 0; var rowCount = 0
        while (queue.isNotEmpty()) {
            val first = queue.removeAt(0)
            var used = cols(first); var rowH = cellH(first)
            if (used < 4) while (used < 4) {
                val idx = queue.indexOfFirst { cols(it) <= 4 - used }
                if (idx < 0) break
                val nxt = queue.removeAt(idx)
                used += cols(nxt); rowH = maxOf(rowH, cellH(nxt)) }
            total += rowH; rowCount++ }
        return total + gapDp * (rowCount - 1).coerceAtLeast(0) }
    // 手机框 640dp 扣边框/内边距/状态栏/时钟日期/Dock 后可视约 388dp，
    // 留余量给大字体，预算取 372dp，整组不滚动不出格
    val budgetDp = 372
    val half = widgets.filter { cols(it) in 2..3 && rows(it) == 2 }.shuffled()
    val wide = widgets.filter { cols(it) >= 4 && rows(it) <= 2 }.shuffled()
    val short = widgets.filter { cols(it) in 2..3 && rows(it) == 1 }.shuffled()
    // 模板：(半宽数, 宽组件数, 矮组件数)，顺序随机，逐个验高度
    val templates = listOf(
        Triple(4, 0, 2), Triple(2, 1, 2), Triple(4, 0, 0),
        Triple(2, 1, 0), Triple(2, 0, 2), Triple(0, 1, 2)).shuffled()
    var pick: List<MainActivity.W>? = null
    for ((h, wd, s) in templates) {
        if (half.size < h || wide.size < wd || short.size < s) continue
        val cand = half.take(h) + wide.take(wd) + short.take(s)
        if (packedH(cand) <= budgetDp) { pick = cand; break } }
    // 极宽屏一格过大时逐级减量，仍保证不出格
    if (pick == null) pick = listOf(half.take(2), wide.take(1), short.take(2))
        .firstOrNull { it.isNotEmpty() && packedH(it) <= budgetDp }
        ?: short.take(1)
    prefs(this).edit().putString("desk_widgets",
        pick.map { it.id }.joinToString(",")).apply()
    showTab(1, false)
}


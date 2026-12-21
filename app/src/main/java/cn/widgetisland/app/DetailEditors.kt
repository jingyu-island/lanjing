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

internal fun MainActivity.showDetail(w: MainActivity.W) {
    // 延一帧：chip 点击先 dismiss 旧弹窗（滚动位置在 dismiss
    // 回调里存下），再建新弹窗恢复，不回顶丢进度
    content.post { if (!isFinishing && !isDestroyed) showDetailNow(w) }
}

private fun MainActivity.showDetailNow(w: MainActivity.W) {
    touchRecent(w.id)
    val root = col(20)
    lateinit var dialogRef: AlertDialog
    root.addView(preview(w, (screenWidthDp() - 40),
        spec = defaultSpec(w), slotWidthDp = screenWidthDp() - 40,
        cellDp = (screenWidthDp() - 40) / 4,
        onTap = { dialogRef.dismiss(); showDetail(w) }))
    root.addView(label("${w.name} · ${defaultSpec(w)}", 24f, ink, true)
        .apply { setPadding(0, dp(18), 0, 0)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            fitSingleLine(this, 16f) })
    root.addView(label(w.desc + if (w.id == "pet")
        "，透明底固定 2×2，点鲸鱼摸一摸"
        else "，选好大小再添加，之后长按可拉伸", 13.5f, gray)
        .apply { setLineSpacing(0f, 1.45f); setPadding(0, dp(7), 0, dp(2)) })
    // 海洋/贴纸/工牌/每日一句/运势/抽签：详情里先动起来看看效果
    root.addView(demoSection(w))
    lateinit var dialog: AlertDialog
    // 当前选中的规格：底部「去桌面添加」轻提示按这个规格说，
    // 大小选择前不再另放添加按钮
    var selectedSpec = defaultSpec(w)
    // 只支持一种规格（如月历 4×4、鲸鱼 2×2）隐藏大小选择
    if (specOptions(w).size > 1) {
    root.addView(label("大小（占几格）", 13f, ink, true)
        .apply { setPadding(0, dp(16), 0, dp(9)) })
    root.addView(sizeChips(w, selectedSpec) { spec ->
        selectedSpec = spec
        prefs(this).edit().putString("size_${w.id}", spec).apply()
        dialog.dismiss(); showDetail(w) }) }
    // 鲸鱼宠物透明底不套风格/照片背景，不给无效选项
    if (w.id != "pet") {
        root.addView(label("风格（新添加的组件用这个）", 13f, ink, true)
            .apply { setPadding(0, dp(18), 0, dp(9)) })
        val styleRow = row()
        styles.forEach { (key, name) ->
            styleRow.addView(chip(name, style() == key) {
                prefs(this).edit().putString("widget_style", key).apply()
                refreshAll(this); dialog.dismiss(); showDetail(w) }) }
        root.addView(hScroll(styleRow))
        root.addView(label(styleDescription(style()),
            12f, gray).apply { setLineSpacing(0f, 1.4f)
            setPadding(0, dp(8), 0, 0) })
        root.addView(bgControls(-1, { dialog.dismiss(); showDetail(w) },
            beforePick = { dialog.dismiss() })) }
    if (w.id == "photo") {
        val n = customPhotos(this).size
        root.addView(label(
            if (n > 0) "已选 $n/$PHOTO_MAX 张，上图就是桌面相框显示的照片，点桌面组件轮换"
            else "还没选照片，上图是默认图",
            13f, ink, true).apply { setPadding(0, dp(16), 0, 0) })
        root.addView(listRow("选照片", 16,
            Color.parseColor("#0071E3")) {
            dialog.dismiss(); pickPhotos { showDetail(w) }
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(11) } })
        root.addView(label("照片只存在手机里；点缩略图设为当前，长按删除。",
            12f, gray).apply { setPadding(0, dp(9), 0, 0)
            setLineSpacing(0f, 1.35f) })
        // 缩略图条（原在「我的」页）：所见即相框所显
        if (n > 0) {
            val thumbs = row().apply { setPadding(0, dp(11), 0, 0) }
            val curIdx = ((prefs(this).getInt("photo_custom_idx", 0) % n) + n) % n
            customPhotos(this).forEachIndexed { i, file ->
                thumbs.addView(ImageView(this).apply {
                    setFileThumb(file, 540)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
                        .apply { rightMargin = dp(9) }
                    if (i == curIdx) background =
                        solid(Color.TRANSPARENT, 14, accent(this@showDetailNow))
                    rounded(this, 14); press(this)
                    contentDescription = "照片 ${i + 1}，点按设为当前，长按删除"
                    setOnLongClickListener {
                        LiquidAlertBuilder(this@showDetailNow)
                            .setTitle("删除这张照片？")
                            .setMessage("只删这一张，其余保留；相框会切到下一张。")
                            .setPositiveButton("删除") { _, _ ->
                                file.delete()
                                val left = customPhotos(this@showDetailNow).size
                                prefs(this@showDetailNow).edit()
                                    .putInt("photo_custom_idx", 0)
                                    .putBoolean("photo_custom", left > 0).apply()
                                refreshAll(this@showDetailNow)
                                liquidToast(this@showDetailNow,
                                    "已删除，还剩 $left 张", Toast.LENGTH_SHORT).show()
                                dialog.dismiss(); showDetail(w) }
                            .setNegativeButton("取消", null).show()
                        true }
                    setOnClickListener {
                        prefs(this@showDetailNow).edit()
                            .putInt("photo_custom_idx", i)
                            .putBoolean("photo_custom", true).apply()
                        refreshAll(this@showDetailNow)
                        dialog.dismiss(); showDetail(w)
                        liquidToast(this@showDetailNow,
                            "相框当前显示第 ${i + 1} 张", Toast.LENGTH_SHORT).show() } }) }
            root.addView(hScroll(thumbs))
            root.addView(listRow("删掉我的照片", 11,
                Color.parseColor("#E5484D")) {
                LiquidAlertBuilder(this)
                    .setTitle("删掉我的照片？")
                    .setMessage("将删除已添加的 $n 张照片，相框回到默认图。")
                    .setPositiveButton("清空") { _, _ ->
                        clearCustomPhotos(this); refreshAll(this)
                        liquidToast(this, "照片已删掉，相框回到默认图",
                            Toast.LENGTH_SHORT).show()
                        dialog.dismiss(); showDetail(w) }
                    .setNegativeButton("取消", null).show()
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                .apply { topMargin = dp(11) } })
        }
    }
    if (w.id == "love") {
        val info = loveInfo(this)
        root.addView(label(
            if (info == null) "还没设置，先选在一起的那天"
            else "${info.names} · 在一起第 ${info.dayN} 天 · " +
                if (info.daysToAnniv == 0L) "今天是 ${info.years} 周年！"
                else "距 ${info.years} 周年还有 ${info.daysToAnniv} 天",
            13f, ink, true).apply { setPadding(0, dp(16), 0, 0) })
        root.addView(listRow("设置纪念日", 15,
            Color.parseColor("#E5487C")) {
            dialog.dismiss(); editLove { showDetail(w) }
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(11) } })
    }
    root.addView(editorControls(w) { dialog.dismiss(); showDetail(w) })
    // 底部固定栏：唯一主按钮「去桌面添加」+ 收藏 + 桌面预览，
    // 不随内容滚动；内容底部留白防最后一项被栏挡住
    root.setPadding(dp(20), dp(18), dp(20), dp(104))
    val bottomBar = row().apply {
        setPadding(dp(20), dp(20), dp(20), dp(16))
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            // 底色要够实：滚动内容不能透过栏和按钮叠字
            if (isDark()) intArrayOf(Color.argb(215, 11, 11, 12),
                Color.argb(255, 11, 11, 12))
            else intArrayOf(Color.argb(215, 226, 235, 242),
                Color.argb(255, 226, 235, 242)))
        layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        addView(pill("去桌面添加", accent(this@showDetailNow)) {
            dialog.dismiss(); showHowToAdd(w, selectedSpec)
        }.apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1.35f) })
        val isFav = w.id in favs()
        lateinit var favBtn: android.widget.Button
        favBtn = pill(if (isFav) "已收藏" else "收藏",
            softFill, ink) {
            val f = favs()
            if (w.id in f) f.remove(w.id) else f.add(w.id)
            prefs(this@showDetailNow).edit().putStringSet("favs", f).apply()
            favBtn.text = if (w.id in f) "已收藏" else "收藏"
            liquidToast(this@showDetailNow,
                if (w.id in f) "已收藏「${w.name}」" else "已取消收藏",
                Toast.LENGTH_SHORT).show()
            if (tab == 0) fillGrid() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f)
                .apply { leftMargin = dp(10) } }
        addView(favBtn)
        addView(pill("桌面预览", softFill, ink) {
            val d = desk()
            if (w.id in d) liquidToast(this@showDetailNow,
                "已在桌面预览里", Toast.LENGTH_SHORT).show()
            if (w.id !in d) { d.add(w.id)
                prefs(this@showDetailNow).edit()
                    .putString("desk_widgets", d.joinToString(",")).apply() }
            dialog.dismiss(); showTab(1, true) }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(52), 1.1f)
                .apply { leftMargin = dp(10) } })
    }
    val scroll = pageScroll(root)
    val shell = FrameLayout(this).apply {
        addView(scroll, FrameLayout.LayoutParams(-1, -1))
        addView(bottomBar) }
    dialog = LiquidAlertBuilder(this).setView(shell).create()
    dialogRef = dialog
    dialog.setOnDismissListener { detailScrollY[w.id] = scroll.scrollY }
    dialog.show()
    val restoreY = detailScrollY[w.id] ?: 0
    if (restoreY > 0) scroll.post { scroll.scrollTo(0, restoreY) }
    dialog.window?.setBackgroundDrawable(liquidCard(28))
    dialog.window?.attributes?.windowAnimations = android.R.style.Animation_Dialog
}

/**
 * 自定义图片背景入口：设置页/详情页共用，放在预览正下方显眼处。
 * 相框、纪念日等每个组件都能设；只影响这一个组件（实例作用域），
 * 详情页里设的是新添加组件的默认背景。照片只存本机。
 */
internal fun MainActivity.bgControls(instanceId: Int, refresh: () -> Unit,
                                     beforePick: () -> Unit = {}): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val has = withWidgetInstance(instanceId) { hasWidgetBg(this@bgControls) }
        addView(label(
            if (instanceId == -1) "用自己的照片（没单独设过的组件都用这张）"
            else "用自己的照片（只影响这一个组件）",
            13f, ink, true).apply { setPadding(0, dp(18), 0, dp(9)) })
        addView(listRow(
            if (has) "从相册换一张照片" else "从相册选一张照片", 16,
            Color.parseColor("#0071E3")) {
            beforePick(); pickWidgetBg(instanceId, refresh)
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58)) })
        val pool = customPhotos(this@bgControls)
        if (pool.isNotEmpty()) addView(listRow("从已选照片选", 16,
            Color.parseColor("#0071E3")) {
            pickBgFromPool(instanceId, refresh)
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(56))
            .apply { topMargin = dp(10) } })
        if (has) addView(listRow("移除照片", 11,
            Color.parseColor("#E5484D")) {
            withWidgetInstance(instanceId) {
                prefs(this@bgControls).edit().remove("widget_bg_file").apply() }
            refreshAll(this@bgControls); refresh()
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(56))
            .apply { topMargin = dp(10) } })
        addView(label(
            if (has) "上图就是桌面效果，文字会自动转白。照片只存在手机里。"
            else "从相册选一张铺满组件，文字会自动转白。照片只存在手机里。",
            12f, gray).apply { setPadding(0, dp(9), 0, 0)
            setLineSpacing(0f, 1.35f) })
    }

/** 从已选的自选照片池里挑一张作这个组件的背景。 */
internal fun MainActivity.pickBgFromPool(instanceId: Int, refresh: () -> Unit) {
    val pool = customPhotos(this)
    if (pool.isEmpty()) {
        liquidToast(this, "还没有已选照片，先从相册选一张", Toast.LENGTH_SHORT).show()
        return
    }
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(14), dp(20), dp(10)) }
    lateinit var dialog: AlertDialog
    pool.forEachIndexed { i, file ->
        root.addView(row().apply {
            setPadding(0, dp(6), 0, dp(6))
            addView(ImageView(this@pickBgFromPool).apply {
                setFileThumb(file, 270)
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
                rounded(this, 14) })
            addView(label("照片 ${i + 1}", 15f, ink, true).apply {
                setPadding(dp(14), 0, 0, 0)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                fitSingleLine(this, 11f) })
            addView(pill("用作背景", accent(this@pickBgFromPool)) {
                withWidgetInstance(instanceId) {
                    prefs(this@pickBgFromPool).edit()
                        .putString("widget_bg_file", "photos/" + file.name).apply() }
                refreshAll(this@pickBgFromPool)
                dialog.dismiss(); refresh()
            }.apply { layoutParams = LinearLayout.LayoutParams(-2, dp(44)) })
        })
    }
    dialog = LiquidAlertBuilder(this).setTitle("选一张作背景")
        .setView(pageScroll(root))
        .setNegativeButton("取消", null).show()
}

// ---------- 组件内容设置 / 字体 / 表盘 ----------
internal fun MainActivity.chipRow(items: List<Pair<String, String>>, current: String,
                    onPick: (String) -> Unit): View {
    val r = row()
    items.forEach { (key, name) ->
        r.addView(chip(name, current == key) { onPick(key) }) }
    return hScroll(r)
}
internal fun MainActivity.fontControls(refresh: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(label("字体（App、预览与桌面大字）", 15f, ink, true)
            .apply { setPadding(0, dp(18), 0, dp(10)) })
        addView(label("蓝鲸小岛 · 鲸游深海 Aa 123", 21f, ink, true)
            .apply { setPadding(0, 0, 0, dp(14))
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                fitSingleLine(this, 13f) })
        // 字体选项卡：每张用它自己的字体排名字+样字，一眼看出区别，不再是平按钮
        val curFam = prefs(this@fontControls).getString("font_family", "sans")
            ?: "sans"
        val fontRow = row()
        listOf(
            "sans" to "默认", "wenkai" to "霞鹜文楷", "notoserif" to "思源宋体",
            "mashan" to "马善政", "zcool" to "站酷快乐", "zhimang" to "芝芒行书",
            "mono" to "等宽").forEach { (key, name) ->
            val sel = curFam == key
            val face = bundledTypeface(this@fontControls, key)
                ?: Typeface.create(
                    if (key == "mono") "monospace" else "sans-serif",
                    Typeface.NORMAL)
            fontRow.addView(LinearLayout(this@fontControls).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = if (sel) liquidColored(ink, 18, bands = false)
                    else liquidSoft(18, bands = false)
                elevation = 0f; outlineProvider = null
                layoutParams = LinearLayout.LayoutParams(-2, -2)
                    .apply { rightMargin = dp(10) }
                addView(label("鲸 Aa", 19f,
                    if (sel) paper else ink, true).apply {
                    typeface = face; gravity = Gravity.CENTER
                    fitSingleLine(this, 13f) })
                addView(label(name, 11.5f,
                    if (sel) paper else gray, sel).apply {
                    typeface = face; gravity = Gravity.CENTER
                    fitSingleLine(this, 9f)
                    setPadding(0, dp(5), 0, 0) })
                press(this)
                setOnClickListener {
                    prefs(this@fontControls).edit()
                        .putString("font_family", key).apply()
                    refreshAll(this@fontControls); refresh() } }) }
        addView(hScroll(fontRow))
    }
/** 喝水目标与杯数重置：鲸鱼宠物页和喝水页共用，入口显眼。
 *  water_goal/water_n/water_day 是全局共享键，改完鲸鱼宠物、
 *  喝水组件读同一份，立即同步生效。 */
internal fun MainActivity.waterGoalControls(
    p: android.content.SharedPreferences, instanceId: Int,
    refresh: () -> Unit): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
        .format(java.util.Date())
    val n = if (p.getString("water_day", "") == today)
        p.getInt("water_n", 0) else 0
    val goal = p.getInt("water_goal", 8).coerceIn(1, 20)
    // 只留自定义入口：点开改 1–20，去掉目标杯数快捷档，
    // 下面紧接重置行，两行对应
    addView(listRow("自定义每日目标杯数（1–20，当前 $goal 杯）", 17,
        accent(this@waterGoalControls)) {
        editFields("每日目标杯数", listOf(
            listOf("water_goal", "每日目标杯数（1–20）", "8", true, false)),
            instanceId, refresh)
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
        .apply { topMargin = dp(16) } })
    addView(listRow("重置今天的杯数（今天已喝 $n 杯）", 17,
        Color.parseColor("#E5484D")) {
        LiquidAlertBuilder(this@waterGoalControls)
            .setTitle("重置今天的杯数？")
            .setMessage("今天已喝 $n 杯将清零，鲸鱼宠物和喝水组件" +
                "一起变回 0 杯。只清今天，不影响目标杯数。")
            .setPositiveButton("重置") { _, _ ->
                p.edit().putString("water_day", today)
                    .putInt("water_n", 0).commit()
                refreshAll(this@waterGoalControls); refresh()
                liquidToast(this@waterGoalControls, "今天的杯数已重置",
                    Toast.LENGTH_SHORT).show() }
            .setNegativeButton("取消", null).show()
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
        .apply { topMargin = dp(11) } })
    addView(label("说明：杯数按天自动清零，第二天打开就是 0 杯，" +
        "不用手动重置；上面「重置」是记错时手动清今天。" +
        "目标杯数改完立刻生效，鲸鱼宠物、喝水组件同步显示。",
        12.5f, gray).apply { setPadding(0, dp(10), 0, 0)
        setLineSpacing(0f, 1.4f) })
}

internal fun MainActivity.editorControls(w: MainActivity.W, instanceId: Int = -1,
                           refresh: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        // p 捕获实例作用域：配置页里改的是这一个组件，详情里改的是默认
        val p = withWidgetInstance(instanceId) { prefs(this@editorControls) }
        addView(label(if (instanceId == -1)
            "这里改的是默认设置，保存后桌面上同类组件同步更新"
            else "这里改的只影响这一个组件",
            12f, gray).apply { setPadding(0, dp(14), 0, 0) })
        // 番茄钟权限引导详情/配置页共用（拖出进配置页也能看到）
        if (w.id == "pomo" && Build.VERSION.SDK_INT >= 31 &&
            !(this@editorControls.getSystemService(android.app.AlarmManager::class.java)
                ?.canScheduleExactAlarms() ?: true)) {
            addView(listRow("准时提醒（精确闹钟）", 14,
                Color.parseColor("#E8590C")) {
                LiquidAlertBuilder(this@editorControls)
                    .setTitle("为什么要精确闹钟？")
                    .setMessage("番茄钟到时要准时震动通知。不开也能用，" +
                        "但系统省电时提醒可能晚几分钟。只用于番茄钟到时，" +
                        "不做其他事。")
                    .setPositiveButton("去开启") { _, _ ->
                        try { this@editorControls.startActivity(Intent(
                            "android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                            Uri.parse("package:${this@editorControls.packageName}"))) }
                        catch (e: Throwable) {
                            liquidToast(this@editorControls,
                                "请到系统设置里给蓝鲸小岛开精确闹钟",
                                Toast.LENGTH_LONG).show() } }
                    .setNegativeButton("先不用", null).show()
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                .apply { topMargin = dp(11) } })
        }
        if (w.id == "pomo" && Build.VERSION.SDK_INT >= 33 &&
            this@editorControls.checkSelfPermission("android.permission.POST_NOTIFICATIONS") !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            addView(listRow("到时提醒（通知权限）", 14,
                Color.parseColor("#E8590C")) {
                // 权限用到时再说明，不一上来就弹系统授权框
                LiquidAlertBuilder(this@editorControls)
                    .setTitle("为什么要通知权限？")
                    .setMessage("只用于番茄钟 25 分钟到时提醒你休息。" +
                        "不开也能计时，只是到时只有震动。")
                    .setPositiveButton("开启提醒") { _, _ ->
                        try { this@editorControls.requestPermissions(
                            arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
                        } catch (e: Exception) {
                            liquidToast(this@editorControls, "打不开系统授权，请到系统设置里开启通知",
                                Toast.LENGTH_LONG).show() } }
                    .setNegativeButton("先不用", null).show()
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                .apply { topMargin = dp(11) } })
        }
        if (w.id == "analog") {
            addView(label("表盘样式", 13f, ink, true)
                .apply { setPadding(0, dp(16), 0, dp(9)) })
            addView(chipRow(listOf(
                "ocean" to "海洋蓝", "minimal" to "极简白",
                "pink" to "蜜桃粉", "dark" to "星夜黑", "sunset" to "落日橙"),
                p.getString("dial_style", "ocean") ?: "ocean") { key ->
                p.edit().putString("dial_style", key).apply()
                refreshAll(this@editorControls); refresh() })
            addView(label("秒针每秒更新一跳，不做平滑转动。",
                12f, gray).apply { setPadding(0, dp(8), 0, 0) })
        }
        if (w.id == "photo") {
            addView(label("相框模板", 13f, ink, true)
                .apply { setPadding(0, dp(16), 0, dp(9)) })
            addView(chipRow(listOf(
                "normal" to "普通", "polaroid" to "拍立得", "film" to "胶片",
                "stack" to "堆叠", "frosted" to "毛玻璃", "flip" to "翻页"),
                p.getString("photo_style", "normal") ?: "normal") { key ->
                p.edit().putString("photo_style", key).apply()
                refreshAll(this@editorControls); refresh() })
            addView(label("照片滤镜", 13f, ink, true)
                .apply { setPadding(0, dp(14), 0, dp(9)) })
            addView(chipRow(listOf(
                "none" to "原图", "gray" to "黑白", "sepia" to "复古",
                "warm" to "暖阳", "pixel" to "像素风"),
                p.getString("photo_filter", "none") ?: "none") { key ->
                p.edit().putString("photo_filter", key).apply()
                refreshAll(this@editorControls); refresh() })
        }
        if (w.id == "decision") {
            // 预设/选项增删改/配色在 DecisionEditor；照片背景走
            // 上方通用「用自己的照片」，决策组件同样支持
            addView(decisionEditorControls(instanceId, refresh))
        }
        if (w.id == "ocean") {
            addView(label("场景", 13f, ink, true)
                .apply { setPadding(0, dp(16), 0, dp(9)) })
            val auto = p.getBoolean("ocean_auto", false)
            addView(chipRow(listOf("auto" to "跟随时间", "manual" to "自己选"),
                if (auto) "auto" else "manual") { key ->
                p.edit().putBoolean("ocean_auto", key == "auto").apply()
                refreshAll(this@editorControls); refresh() })
            addView(chipRow(
                OCEAN_SCENES.mapIndexed { i, s -> "$i" to "${s.emoji} ${s.name}" },
                "${withWidgetInstance(instanceId) { oceanSceneIndex(this@editorControls) }}") { key ->
                p.edit().putBoolean("ocean_auto", false)
                    .putInt("ocean_idx", 100 + key.toInt()).apply()
                refreshAll(this@editorControls); refresh() })
            val (moonName, illum) = moonPhase()
            addView(label("今晚月相：$moonName，被照亮约 $illum%。",
                12.5f, gray).apply { setPadding(0, dp(10), 0, 0) })
        }
        if (w.id == "sticker") {
            addView(label("贴纸包", 13f, ink, true)
                .apply { setPadding(0, dp(16), 0, dp(9)) })
            addView(chipRow(STICKER_PACKS.map { it.first to it.second },
                p.getString("sticker_pack", "island") ?: "island") { key ->
                p.edit().putString("sticker_pack", key)
                    .putInt("sticker_idx", 0).apply()
                refreshAll(this@editorControls); refresh() })
        }
        if (w.id == "badge") {
            addView(label("当前状态（桌面上也能点按钮换）", 13f, ink, true)
                .apply { setPadding(0, dp(16), 0, dp(9)) })
            addView(chipRow(BADGE_STATUSES.map { it to it },
                p.getString("badge_status", "在岗") ?: "在岗") { key ->
                p.edit().putString("badge_status", key).apply()
                refreshAll(this@editorControls); refresh() })
        }
        if (w.id == "quote") {
            addView(label("句子分类", 13f, ink, true)
                .apply { setPadding(0, dp(16), 0, dp(9)) })
            addView(chipRow(QUOTE_CAT_OPTIONS,
                p.getString("quote_cat", "all") ?: "all") { key ->
                p.edit().putString("quote_cat", key).putInt("quote_idx", 0).apply()
                refreshAll(this@editorControls); refresh() })
            val cur = withWidgetInstance(instanceId) {
                currentQuote(this@editorControls) }
            if (cur != null) {
                val favs = (p.getStringSet("quote_favs", emptySet())
                    ?: emptySet()).toMutableSet()
                val isFav = cur.first in favs
                addView(listRow(
                    if (isFav) "已收藏当前一句 · 点我取消"
                    else "收藏当前一句", 15,
                    Color.parseColor("#E5487C")) {
                    if (isFav) favs.remove(cur.first) else favs.add(cur.first)
                    p.edit().putStringSet("quote_favs", favs).apply()
                    refreshAll(this@editorControls); refresh()
                }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                    .apply { topMargin = dp(12) } })
                addView(label("当前：「${cur.first}」· 已收藏 ${favs.size} 句",
                    12.5f, gray).apply { setPadding(0, dp(9), 0, 0) })
            }
        }
        if (w.id == "lottery") {
            addView(label("仅供娱乐，不作为决策依据。",
                12.5f, gray).apply { setPadding(0, dp(10), 0, 0) })
            val lotHistory = p.getString("lot_history", "") ?: ""
            val streak = p.getInt("lot_streak", 0)
            addView(label(
                if (lotHistory.isBlank()) "还没抽过，今天在桌面上抽第一签。"
                else "连抽 $streak 天 · 最近的签：\n$lotHistory",
                12.5f, gray).apply {
                setPadding(0, dp(16), 0, 0); setLineSpacing(0f, 1.45f) })
        }
        // ---------- 按组件内容定制的编辑项（不再千篇一律） ----------
        fun sectionLabel(text: String) = label(text, 13f, ink, true)
            .apply { setPadding(0, dp(16), 0, dp(9)) }
        when (w.id) {
            "clock" -> {
                addView(sectionLabel("副标题问候"))
                addView(chipRow(listOf(
                    "" to "按时段自动", "今天也要元气满满" to "元气满满",
                    "慢慢来，比较快" to "慢慢来", "专注当下" to "专注当下"),
                    p.getString("clock_sub", "") ?: "") { key ->
                    p.edit().putString("clock_sub", key).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "calendar" -> {
                addView(sectionLabel("一周从哪天开始"))
                addView(chipRow(listOf("mon" to "周一", "sun" to "周日"),
                    p.getString("cal_week_start", "mon") ?: "mon") { key ->
                    p.edit().putString("cal_week_start", key).apply()
                    refreshAll(this@editorControls); refresh() })
                addView(label("副行显示倒数日和发薪日，在下方编辑里改。",
                    12f, gray).apply { setPadding(0, dp(8), 0, 0) }) }
            "battery" -> {
                addView(sectionLabel("充电状态文字"))
                addView(chipRow(listOf("on" to "显示", "off" to "只显示百分比"),
                    if (p.getBoolean("bat_show_state", true)) "on" else "off") { key ->
                    p.edit().putBoolean("bat_show_state", key == "on").apply()
                    refreshAll(this@editorControls); refresh() }) }
            "weather" -> {
                addView(sectionLabel("温度单位"))
                addView(chipRow(listOf("c" to "摄氏 °C", "f" to "华氏 °F"),
                    p.getString("weather_unit", "c") ?: "c") { key ->
                    p.edit().putString("weather_unit", key).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "todo" -> {
                addView(sectionLabel("常用待办"))
                addView(chipRow(listOf(
                    "喝水" to "+ 喝水", "运动 10 分钟" to "+ 运动",
                    "读书一章" to "+ 读书", "整理桌面" to "+ 整理"),
                    "") { key ->
                    val cur = (p.getString("todos", "") ?: "")
                        .split("\n").filter { it.isNotBlank() }
                    if (key !in cur) p.edit().putString("todos",
                        (cur + key).joinToString("\n")).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "pomo" -> {
                addView(sectionLabel("专注时长"))
                addView(chipRow(listOf("15" to "15 分钟", "25" to "25 分钟",
                    "45" to "45 分钟", "60" to "60 分钟"),
                    "${p.getInt("pomo_minutes", 25)}") { key ->
                    // 改时长即停表重置，运行中也立刻按新时长
                    p.edit().putInt("pomo_minutes", key.toInt())
                        .putBoolean("pomo_running", false)
                        .putLong("pomo_remain", key.toInt() * 60_000L).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "counter" -> {
                addView(sectionLabel("每次加减"))
                addView(chipRow(listOf("1" to "±1", "5" to "±5",
                    "10" to "±10", "100" to "±100"),
                    "${p.getInt("counter_step", 1)}") { key ->
                    p.edit().putInt("counter_step", key.toInt()).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "steps" -> {
                addView(sectionLabel("每日目标"))
                addView(chipRow(listOf("6000" to "6 千步", "8000" to "8 千步",
                    "10000" to "1 万步", "15000" to "1.5 万步"),
                    "${p.getInt("step_goal", 10000)}") { key ->
                    p.edit().putInt("step_goal", key.toInt()).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "note" -> {
                addView(sectionLabel("便签排版"))
                addView(chipRow(listOf("left" to "左对齐", "center" to "居中",
                    "right" to "右对齐"),
                    p.getString("note_align", "left") ?: "left") { key ->
                    p.edit().putString("note_align", key).apply()
                    refreshAll(this@editorControls); refresh() })
                addView(chipRow(listOf("15" to "小字", "17" to "中字",
                    "20" to "大字", "24" to "特大"),
                    "${p.getInt("note_size", 17)}") { key ->
                    p.edit().putInt("note_size", key.toInt()).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "water" -> {
                addView(waterGoalControls(p, instanceId, refresh))
                addView(sectionLabel("每杯多少毫升"))
                addView(chipRow(listOf("200" to "200ml", "250" to "250ml",
                    "330" to "330ml", "500" to "500ml"),
                    "${p.getInt("water_ml", 250)}") { key ->
                    p.edit().putInt("water_ml", key.toInt()).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "work" -> {
                addView(sectionLabel("下班时间"))
                addView(chipRow(listOf("17" to "17:00", "18" to "18:00",
                    "19" to "19:00", "21" to "21:00"),
                    "${p.getInt("work_end_hour", 18)}") { key ->
                    p.edit().putInt("work_end_hour", key.toInt())
                        .putInt("work_end_min", 0).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "salary" -> {
                addView(sectionLabel("发薪日"))
                addView(chipRow(listOf("1" to "1 号", "10" to "10 号",
                    "15" to "15 号", "25" to "25 号", "31" to "月底"),
                    "${p.getInt("salary_day", 15)}") { key ->
                    p.edit().putInt("salary_day", key.toInt()).apply()
                    refreshAll(this@editorControls); refresh() }) }
            "earphone" -> {
                val btGranted = Build.VERSION.SDK_INT < 31 ||
                    checkSelfPermission(
                        "android.permission.BLUETOOTH_CONNECT") ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
                addView(listRow(
                    if (btGranted) "蓝牙已授权 · 打开蓝牙设置"
                    else "授权蓝牙，显示已连接耳机", 9,
                    Color.parseColor("#0E9594")) {
                    if (btGranted) {
                        try { startActivity(Intent(
                            "android.settings.BLUETOOTH_SETTINGS")) }
                        catch (e: Throwable) { }
                    } else LiquidAlertBuilder(this@editorControls)
                        .setTitle("为什么要蓝牙权限？")
                        .setMessage("只读已连接的耳机名字显示在组件上，" +
                            "不扫描、不连接新设备。不授权只显示未连接。")
                        .setPositiveButton("授权蓝牙") { _, _ ->
                            requestPermissions(arrayOf(
                                "android.permission.BLUETOOTH_CONNECT"), 72) }
                        .setNegativeButton("先不用", null).show()
                }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                    .apply { topMargin = dp(16) } })
                addView(label("点桌面耳机岛打开蓝牙设备页；耳机电量为实验性功能，部分耳机支持，读不到时不显示，只显示手机电量。",
                    12f, gray).apply { setPadding(0, dp(8), 0, 0)
                    setLineSpacing(0f, 1.35f) }) }
            "pet" -> {
                // 鲸鱼宠物指标：按这个组件实例保存（配置页改只影响
                // 这一个，详情里改默认），桌面点鲸鱼摸一摸不跳转
                addView(sectionLabel("陪你看什么"))
                addView(chipRow(listOf(
                    "water" to "喝水", "steps" to "步数",
                    "pomo" to "番茄钟"),
                    p.getString("whale_metric", "water") ?: "water") { key ->
                    p.edit().putString("whale_metric", key).apply()
                    refreshAll(this@editorControls); refresh() })
                addView(label("白天喝水太少它会渴，夜里 22 点到早上 6 点它会困；" +
                    "喷水多少看今天完成度。点桌面上的鲸鱼摸一摸，" +
                    "喝水时还能点「+1 杯」直接记一杯。番茄钟每天目标 " +
                    "$WHALE_POMO_GOAL 个。安卓 12 以上长按组件也能进来改指标。" +
                    "点「+1 杯」后 3 秒内按钮变「撤销」，点错可撤回一杯。",
                    12.5f, gray).apply { setPadding(0, dp(12), 0, 0)
                    setLineSpacing(0f, 1.4f) })
                addView(waterGoalControls(p, instanceId, refresh)) }
            "habit" -> {
                addView(label("点桌面「今日打卡」记一次，连续天数自动算；" +
                    "断签后连续天数清零，累计次数保留。",
                    12.5f, gray).apply { setPadding(0, dp(16), 0, 0)
                    setLineSpacing(0f, 1.4f) }) }
            "love" -> {
                addView(label("名字、标题和开始日期在上方「设置纪念日」里改，" +
                    "周年倒数自动算。",
                    12.5f, gray).apply { setPadding(0, dp(16), 0, 0)
                    setLineSpacing(0f, 1.4f) }) }
            "count" -> {
                addView(label("名称和目标日期在下方编辑里改，按自然日算天数。",
                    12.5f, gray).apply { setPadding(0, dp(16), 0, 0)
                    setLineSpacing(0f, 1.4f) }) }
        }
        // water 不在此列：目标杯数已在上方 waterGoalControls 一处改，
        // 不再叠一个「编辑内容」重复入口（桌面点喝水组件直达编辑不受影响）
        val editable = w.id in listOf("badge", "salary",
            "sticker", "work", "weather", "quote", "lottery",
            "todo", "note", "count", "habit", "steps", "pomo", "counter",
            "clock", "calendar")
        if (editable) addView(listRow("编辑「${w.name}」内容", 17,
            accent(this@editorControls)) {
            editWidgetContent(w.id, instanceId, refresh)
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(16) } })

        if (w.id == "steps") {
            addView(listRow(
                if (stepsPermissionGranted(this@editorControls))
                    "已授权步数 · 点我刷新读数"
                else "授权步数，显示今日步数", 8,
                Color.parseColor("#22A06B")) {
                if (stepsPermissionGranted(this@editorControls))
                    readStepsOnce(this@editorControls, force = true) { refresh() }
                else if (Build.VERSION.SDK_INT >= 29)
                    LiquidAlertBuilder(this@editorControls)
                        .setTitle("为什么要活动识别权限？")
                        .setMessage("只读手机的步数传感器，显示今日步数。" +
                            "不授权则显示 --。")
                        .setPositiveButton("授权步数") { _, _ ->
                            requestPermissions(arrayOf(
                                android.Manifest.permission.ACTIVITY_RECOGNITION), 71) }
                        .setNegativeButton("先不用", null).show()
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                .apply { topMargin = dp(16) } })
            addView(label(
                if (!stepsSensorAvailable(this@editorControls))
                    "这台设备没有步数传感器，授权了也读不到。"
                else "不授权则显示 --。",
                12f, gray).apply { setPadding(0, dp(8), 0, 0) })
        }
        if (w.id == "music") {
            val np = nowPlaying(this@editorControls)
            addView(listRow(
                if (mediaAccessGranted(this@editorControls))
                    "已授权系统音乐" + (np?.let { " · 正在播 ${it.title}" } ?: " · 暂无播放")
                else "授权通知使用权，控制系统音乐", 9,
                Color.parseColor("#C73E7A")) {
                if (!mediaAccessGranted(this@editorControls))
                    LiquidAlertBuilder(this@editorControls)
                        .setTitle("为什么要通知使用权？")
                        .setMessage("系统只通过这个权限开放「当前播放歌曲」" +
                            "和播放控制。蓝鲸小岛不读、不存你的通知内容。" +
                            "不授权音乐组件只显示未连接。")
                        .setPositiveButton("去开启") { _, _ ->
                            try { startActivity(Intent(
                                "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
                            catch (e: Throwable) {
                                liquidToast(this@editorControls,
                                    "请到系统设置里开启通知使用权",
                                    Toast.LENGTH_LONG).show() } }
                        .setNegativeButton("先不用", null).show()
                else refresh()
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                .apply { topMargin = dp(16) } })
            addView(label("不授权则显示未连接。",
                12f, gray).apply { setPadding(0, dp(8), 0, 0) })
        }
        if (w.id == "photo") {
            addView(listRow(
                if (useMatted(this@editorControls)) "抠图贴纸使用中 · 点我关闭"
                else "对当前照片抠图", 7,
                Color.parseColor("#7C5CFC")) {
                if (useMatted(this@editorControls)) {
                    p.edit().putBoolean("photo_use_matted", false).apply()
                    refreshAll(this@editorControls); refresh()
                } else doMatting(instanceId, refresh)
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
                .apply { topMargin = dp(16) } })
            addView(label("简单抠图适合纯色/简单背景，复杂背景边缘可能不干净；原图保留。",
                12f, gray).apply { setPadding(0, dp(8), 0, 0) })
        }
        addView(fontControls(refresh))
    }

/** 通用字段编辑弹窗：fields 为 (prefs键, 标签, 默认值, 是否数字, 是否多行) */
internal fun MainActivity.editFields(title: String,
    fields: List<List<Any>>, instanceId: Int = -1, after: () -> Unit) {
    val p = withWidgetInstance(instanceId) { prefs(this) }
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(14), dp(22), dp(4)) }
    val inputs = mutableListOf<Pair<List<Any>, EditText>>()
    val initials = mutableMapOf<String, String>()
    fun draftKey(key: String) = "$title@$instanceId:$key"
    fields.forEach { f ->
        root.addView(label(f[1] as String, 13f, gray, true))
        val numeric = f[3] as Boolean; val multi = f[4] as Boolean
        val input = EditText(this).apply {
            val saved = if (numeric) {
                val v = p.getInt(f[0] as String, (f[2] as String).toIntOrNull() ?: 0)
                v.toString()
            } else p.getString(f[0] as String, f[2] as String) ?: (f[2] as String)
            initials[f[0] as String] = saved
            // 草稿优先：上次误触关掉没保存的输入还在
            setText(editDrafts[draftKey(f[0] as String)] ?: saved)
            textSize = 15f; setTextColor(ink); setHintTextColor(faint)
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(t: Editable?) {
                    editDrafts[draftKey(f[0] as String)] =
                        t?.toString() ?: "" }
                override fun beforeTextChanged(a: CharSequence?,
                    b: Int, c: Int, d: Int) {}
                override fun onTextChanged(a: CharSequence?,
                    b: Int, c: Int, d: Int) {} })
            background = inputBg()
            setPadding(dp(16), dp(13), dp(16), dp(13))
            if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
            if (multi) { minLines = 3; gravity = Gravity.TOP }
            else setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
                .apply { topMargin = dp(7); bottomMargin = dp(13) } }
        inputs.add(f to input); root.addView(input)
    }
    // 自动保存：停止输入 1 秒/失焦即存，保存成功轻提示；无保存按钮
    var lastSaved = inputs.map { it.second.text.toString() }
    var afterCalled = false
    fun save(notify: Boolean) {
        val current = inputs.map { it.second.text.toString() }
        if (current == lastSaved) return
        val e = p.edit(); var bad = false
        inputs.forEach { (f, input) ->
            if (f[3] as Boolean) {
                val v = input.text.toString().trim().toIntOrNull()
                if (v == null) bad = true else {
                    val range = when (f[0] as String) {
                        "salary_day" -> 1..31; "work_end_hour" -> 0..23
                        "work_end_min" -> 0..59; "water_goal" -> 1..20
                        "pomo_minutes" -> 1..180; else -> 0..100000 }
                    e.putInt(f[0] as String, v.coerceIn(range)) }
            } else {
                val text = input.text.toString()
                val def = f[2] as String
                e.putString(f[0] as String,
                    if (text.isBlank() && def.isNotBlank()) def else text) }
        }
        val keys = fields.map { it[0] as String }
        val inputText = inputs.associate {
            (it.first[0] as String) to it.second.text.toString() }
        if ((inputText["quote_custom"] ?: "").isNotBlank())
            e.putString("quote_cat", "custom").putInt("quote_idx", 0)
        if (keys.contains("pomo_minutes")) {
            val mins = (inputText["pomo_minutes"]?.trim()
                ?.toIntOrNull() ?: 25).coerceIn(1, 180)
            e.putBoolean("pomo_running", false)
                .putLong("pomo_remain", mins * 60_000L) }
        if ((inputText["decision_custom"] ?: "").isNotBlank())
            e.putString("decision_cat", "custom").putInt("dec_idx", -1)
        e.apply(); refreshAll(this)
        keys.forEach { editDrafts.remove(draftKey(it)) }
        lastSaved = current
        if (notify) liquidToast(this, when {
            bad -> "有数字没填对，已保留原值，其余已自动保存"
            instanceId == -1 -> "已自动保存，桌面同类组件已同步"
            else -> "已自动保存，只影响这一个组件" },
            Toast.LENGTH_SHORT).show()
    }
    inputs.forEach { it.second.autosaveOnIdle { save(true) } }
    val dialog = LiquidAlertBuilder(this).setTitle(title)
        .setView(pageScroll(root))
        .setPositiveButton("完成") { _, _ ->
            save(true)
            if (!afterCalled) { afterCalled = true; after() } }
        .setNegativeButton("关闭") { _, _ ->
            save(true)
            if (!afterCalled) { afterCalled = true; after() } }
        .create()
    dialog.setOnDismissListener { save(false) }
    dialog.show()
}

internal fun MainActivity.editWidgetContent(id: String, instanceId: Int = -1, after: () -> Unit) {
    when (id) {
        "badge" -> editFields("改工牌", listOf(
            listOf("badge_name", "姓名", "蓝鲸", false, false),
            listOf("badge_title", "职位", "桌面岛主", false, false),
            listOf("badge_company", "公司/团队", "蓝鲸小岛", false, false),
            listOf("badge_dept", "部门（可留空）", "", false, false),
            listOf("badge_no", "工号", "NO.001", false, false)), instanceId, after)
        "salary" -> editFields("发薪日", listOf(
            listOf("salary_day", "每月几号发薪（1-31）", "15", true, false)), instanceId, after)
        "sticker" -> editFields("改贴纸", listOf(
            listOf("sticker_custom", "自定义贴纸（留空轮播）", "", false, false)), instanceId, after)
        "work" -> editFields("改工作", listOf(
            listOf("work_end_hour", "下班小时（0-23）", "18", true, false),
            listOf("work_end_min", "下班分钟（0-59）", "0", true, false),
            listOf("salary_day", "发薪日（1-31）", "15", true, false)), instanceId, after)
        "water" -> editFields("改喝水", listOf(
            listOf("water_goal", "每日目标杯数", "8", true, false)), instanceId, after)
        "quote" -> editFields("我写的句子", listOf(
            listOf("quote_custom", "自己的句子（每行一句）", "", false, true)), instanceId, after)
        "lottery" -> editFields("今日运势", listOf(
            listOf("lot_wish", "今日心愿（显示在运势副题，可留空）",
                "", false, false)), instanceId, after)
        "decision" -> editDecisionOptions(instanceId, after)
        "todo" -> editFields("改待办", listOf(
            listOf("todos", "待办（每行一条）", "", false, true)), instanceId, after)
        "note" -> editFields("改便签", listOf(
            listOf("note", "便签", "", false, true)), instanceId, after)
        "habit" -> editFields("改习惯", listOf(
            listOf("habit_name", "习惯名称", "早起一杯水", false, false)),
            instanceId, after)
        "steps" -> editFields("改步数", listOf(
            listOf("step_goal", "每日目标步数", "10000", true, false)),
            instanceId, after)
        "pomo" -> editFields("改番茄钟", listOf(
            listOf("pomo_minutes", "专注时长（分钟）", "25", true, false)),
            instanceId, after)
        "counter" -> editFields("改计数器", listOf(
            listOf("counter_label", "计数器名字", "计数器", false, false)),
            instanceId, after)
        "clock" -> editFields("改时钟", listOf(
            listOf("clock_sub", "时钟副标题（留空按时段问候）", "", false, false)),
            instanceId, after)
        "calendar" -> editFields("改日历", listOf(
            listOf("count_title", "副行倒数日名称", "新年", false, false),
            listOf("salary_day", "副行发薪日（1-31）", "15", true, false)),
            instanceId, after)
        "love" -> editFields("改纪念日", listOf(
            listOf("love_name", "名字", "我们", false, false)),
            instanceId, after)
        "count" -> editCount(instanceId, after)
        "weather" -> pickWeatherCity(instanceId, after)
        else -> editFields("编辑", listOf(
            listOf("note", "便签", "", false, true)), instanceId, after)
    }
}


/** 倒数日编辑：名称 + 目标日期，改完自动保存（无保存按钮）。 */
internal fun MainActivity.editCount(instanceId: Int = -1, after: () -> Unit) {
    val p = withWidgetInstance(instanceId) { prefs(this) }
    var selected = withWidgetInstance(instanceId) { countdownTarget(this) }
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(14), dp(22), dp(6)) }
    root.addView(label("倒数日名称", 13f, gray, true))
    val title = EditText(this).apply {
        setSingleLine(true)
        hint = "如：生日 / 考试 / 旅行"
        setText(p.getString("count_title", "新年") ?: "新年")
        textSize = 15f; setTextColor(ink); setHintTextColor(faint)
        background = inputBg()
        setPadding(dp(16), dp(13), dp(16), dp(13))
        layoutParams = LinearLayout.LayoutParams(-1, -2)
            .apply { topMargin = dp(7); bottomMargin = dp(13) } }
    root.addView(title)
    root.addView(label("目标日期", 13f, gray, true))
    lateinit var dateBtn: Button
    fun dateText() = "" + SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
        .format(selected) + "（距今 ${calendarDaysUntil(selected)} 天，点我改）"
    var lastSaved = title.text.toString() + "|" + selected
    var afterCalled = false
    fun save(notify: Boolean) {
        val cur = title.text.toString() + "|" + selected
        if (cur == lastSaved) return
        p.edit()
            .putString("count_title",
                title.text.toString().trim().ifBlank { "新年" })
            .putLong("count_target", midnightMillis(selected))
            .apply()
        refreshAll(this); lastSaved = cur
        if (notify) liquidToast(this, "倒数日已自动保存",
            Toast.LENGTH_SHORT).show()
    }
    title.autosaveOnIdle { save(true) }
    dateBtn = pill(dateText(), softFill, ink) {
        pickDateFast("目标日期", selected) { picked ->
            selected = picked; dateBtn.text = dateText(); save(true) }
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(50))
        .apply { topMargin = dp(7) } }
    root.addView(dateBtn)
    val dialog = LiquidAlertBuilder(this).setTitle("改倒数日").setView(root)
        .setPositiveButton("完成") { _, _ ->
            save(true)
            if (!afterCalled) { afterCalled = true; after() } }
        .setNegativeButton("关闭") { _, _ ->
            save(true)
            if (!afterCalled) { afterCalled = true; after() } }
        .create()
    dialog.setOnDismissListener { save(false) }
    dialog.show()
}

/** 按类别改组件内容：「我的 → 组件设置」里点哪类改哪类。 */
internal fun MainActivity.categoryEditor(name: String, after: () -> Unit) {
    when (name) {
        "时钟" -> editFields("改时钟", listOf(
            listOf("clock_sub", "时钟副标题（留空按时段问候）", "", false, false)), -1, after)
        "日历" -> editFields("改日历", listOf(
            listOf("count_title", "倒数日名称", "新年", false, false),
            listOf("salary_day", "发薪日（1-31）", "15", true, false)), -1, after)
        "照片" -> pickPhotos(after)
        "电量" -> liquidToast(this, "电量会自动更新，无需编辑",
            Toast.LENGTH_LONG).show()
        "工作" -> editWidgetContent("work", -1, after)
        "快捷方式" -> createCustomIcon()
        else -> editWidgetContent("badge", -1, after)
    }
}

/** 选城市：可搜索任意城市，常用城市一键选。
 *  instanceId 有效时只改这个天气组件自己的城市。 */
internal fun MainActivity.pickWeatherCity(instanceId: Int = -1, after: () -> Unit) {
    val presets = listOf(
        Triple("北京", 39.90, 116.40), Triple("上海", 31.23, 121.47),
        Triple("广州", 23.13, 113.26), Triple("深圳", 22.55, 114.06),
        Triple("成都", 30.67, 104.07), Triple("杭州", 30.27, 120.15),
        Triple("武汉", 30.59, 114.31), Triple("西安", 34.34, 108.94),
        Triple("南京", 32.06, 118.80), Triple("重庆", 29.56, 106.55))
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(14), dp(22), dp(6)) }
    val input = EditText(this).apply {
        setSingleLine(true)
        setText(editDrafts["weather_city_query"] ?: "")
        hint = "搜索城市，如：苏州 / 青岛 / 昆明"
        textSize = 15f; setTextColor(ink); setHintTextColor(faint)
        background = inputBg()
        setPadding(dp(16), dp(13), dp(16), dp(13))
        layoutParams = LinearLayout.LayoutParams(-1, -2) }
    root.addView(input)
    val results = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL }
    root.addView(results)
    lateinit var dialog: AlertDialog
    fun choose(name: String, lat: Double, lon: Double) {
        dialog.dismiss()
        liquidToast(this, "正在获取${name}天气…", Toast.LENGTH_SHORT).show()
        fetchWeatherAsync(this, name, lat, lon, instanceId) { _, msg ->
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    liquidToast(this, msg, Toast.LENGTH_LONG).show()
                    after()
                }
            }
        }
    }
    root.addView(pill("搜索", accent(this)) {
        val q = input.text.toString().trim()
        if (q.isBlank()) {
            liquidToast(this, "先输入城市名", Toast.LENGTH_SHORT).show()
        } else {
            results.removeAllViews()
            results.addView(label("搜索中…", 13f, gray)
                .apply { setPadding(0, dp(12), 0, 0) })
            searchCities(this, q) { cities ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    results.removeAllViews()
                    if (cities.isEmpty()) results.addView(
                        label("没搜到「$q」，换个名字试试（检查网络）",
                            13f, gray).apply { setPadding(0, dp(12), 0, 0) })
                    cities.forEach { city ->
                        results.addView(listRow(
                            "${city.name}" +
                                if (city.region.isBlank()) ""
                                else " · ${city.region}",
                            12, accent(this@pickWeatherCity)) {
                            choose(city.name, city.lat, city.lon)
                        }.apply {
                            layoutParams = LinearLayout.LayoutParams(-1, dp(56))
                                .apply { topMargin = dp(9) } })
                    }
                }
            }
        }
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
        .apply { topMargin = dp(11) } })
    root.addView(label("常用城市", 13f, gray, true)
        .apply { setPadding(0, dp(16), 0, dp(4)) })
    presets.forEach { city ->
        root.addView(listRow(city.first, 12, accent(this)) {
            choose(city.first, city.second, city.third)
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(56))
            .apply { topMargin = dp(8) } })
    }
    root.addView(label("天气每小时自动更新。",
        12f, gray).apply { setPadding(0, dp(14), 0, dp(6))
        setLineSpacing(0f, 1.35f) })
    dialog = LiquidAlertBuilder(this).setTitle("选城市")
        .setView(pageScroll(root))
        .setNegativeButton("取消", null).create()
    dialog.guardUnsaved(this, isDirty = {
        input.text.toString().isNotBlank() },
        onDiscard = { editDrafts.remove("weather_city_query") })
    input.addTextChangedListener(object : TextWatcher {
        override fun afterTextChanged(t: Editable?) {
            editDrafts["weather_city_query"] = t?.toString() ?: "" }
        override fun beforeTextChanged(a: CharSequence?,
            b: Int, c: Int, d: Int) {}
        override fun onTextChanged(a: CharSequence?,
            b: Int, c: Int, d: Int) {} })
    dialog.show()
}

/** 自定义图标：把蓝鲸小岛以自定义名字/图标钉到桌面（系统快捷方式） */
internal fun MainActivity.createCustomIcon() {
    if (Build.VERSION.SDK_INT < 26) {
        liquidToast(this, "系统版本太低，不支持自定义图标", Toast.LENGTH_LONG).show()
        return
    }
    val input = EditText(this).apply {
        setSingleLine(true)
        hint = "桌面图标名字，如：小岛"; setText("蓝鲸小岛")
        textSize = 15f; setTextColor(ink); setHintTextColor(faint)
        background = inputBg()
        setPadding(dp(18), dp(15), dp(18), dp(15)) }
    val iconDialog = LiquidAlertBuilder(this).setTitle("自定义桌面图标")
        .setMessage("用蓝鲸吉祥物图标，以下面的名字创建桌面快捷方式")
        .setView(input)
        .setPositiveButton("添加") { _, _ ->
            try {
                val sm = getSystemService(
                    android.content.pm.ShortcutManager::class.java)
                if (sm != null && sm.isRequestPinShortcutSupported) {
                    val info = android.content.pm.ShortcutInfo.Builder(
                        this, "lanjing_custom_icon")
                        .setShortLabel(input.text.toString().ifBlank { "蓝鲸小岛" })
                        .setIcon(android.graphics.drawable.Icon.createWithResource(
                            this, R.mipmap.ic_launcher))
                        .setIntent(Intent(this, MainActivity::class.java)
                            .setAction(Intent.ACTION_MAIN))
                        .build()
                    sm.requestPinShortcut(info, null)
                    liquidToast(this, "已请求添加，桌面弹窗里确认",
                        Toast.LENGTH_LONG).show()
                } else liquidToast(this, "当前桌面不支持钉快捷方式",
                    Toast.LENGTH_LONG).show()
            } catch (e: Throwable) {
                CrashGuard.log(this, "customIcon", e)
                liquidToast(this, "添加失败", Toast.LENGTH_SHORT).show() }
        }
        .setNegativeButton("取消", null).create()
    iconDialog.guardUnsaved(this, isDirty = {
        input.text.toString() != "蓝鲸小岛" })
    iconDialog.show()
}

/**
 * 单个组件的设置页：添加时（editMode=false）确认样式/规格/内容；
 * 点已添加的组件进来（editMode=true）只改这一个，不影响其他同类组件。
 */
/** 配置页快照：进页存这个实例的全部单独设置，取消/返回恢复，
 *  不再「点了取消改动却已经生效」。字体是全局键，一并快照。 */
internal fun MainActivity.snapshotConfig(wid: Int) {
    if (configSnapshotWid == wid && configSnapshot != null) return
    val raw = rawPrefs(this)
    val snap = mutableMapOf<String, Any?>()
    // 全键快照：全局共享键（待办/喝水/习惯等）取消也要回滚
    for ((k, v) in raw.all) snap[k] = v
    configSnapshotWid = wid; configSnapshot = snap
}
internal fun MainActivity.configChanged(): Boolean {
    val wid = configSnapshotWid; val snap = configSnapshot ?: return false
    val raw = rawPrefs(this)
    return raw.all != snap
}
internal fun MainActivity.restoreConfigSnapshot() {
    val wid = configSnapshotWid; val snap = configSnapshot ?: return
    val raw = rawPrefs(this); val e = raw.edit()
    for (k in raw.all.keys) e.remove(k)
    for ((k, v) in snap) when (v) {
        is String -> e.putString(k, v); is Int -> e.putInt(k, v)
        is Long -> e.putLong(k, v); is Float -> e.putFloat(k, v)
        is Boolean -> e.putBoolean(k, v)
        is Set<*> -> @Suppress("UNCHECKED_CAST")
            e.putStringSet(k, v as Set<String>) }
    e.apply()
    configSnapshot = null; configSnapshotWid = -1
    refreshAll(this)
}
internal fun MainActivity.clearConfigSnapshot() {
    configSnapshot = null; configSnapshotWid = -1
}
/** 配置页重建保留滚动位置，chip 切换不回顶。 */
internal fun MainActivity.rebuildConfigure(wid: Int, editMode: Boolean) {
    val y = findScroll(content.getChildAt(0))?.scrollY ?: 0
    content.removeAllViews()
    val page = buildConfigure(wid, editMode)
    content.addView(page, FrameLayout.LayoutParams(-1, -1))
    if (y > 0) findScroll(page)?.post { findScroll(page)?.scrollTo(0, y) }
}

internal fun MainActivity.buildConfigure(wid: Int, editMode: Boolean = false): View {
    snapshotConfig(wid); configEditMode = editMode
    val clsName = try {
        AppWidgetManager.getInstance(this).getAppWidgetInfo(wid)?.provider?.className
    } catch (e: Exception) { null }
    val w = widgets.find { it.cls.name == clsName } ?: widgets[0]
    fun rebuild() = rebuildConfigure(wid, editMode)
    // 这个实例自己的设置（没单独设过时回落全局默认）
    val instPrefs = withWidgetInstance(wid) { prefs(this) }
    val instStyle = normalizeStyle(instPrefs.getString("widget_style", style()))
    val root = col()
    root.addView(label(if (editMode) "设置这个组件" else "确认组件设置",
        32f, ink, true))
    root.addView(label(
        "${w.name} · ${instanceSpec(w, wid)}" +
            if (editMode) "，这里改的只影响这一个组件"
            else if (w.id == "pet") "，选好指标，点完成就放好"
            else "，选风格和大小，点完成就放好",
        13f, gray).apply { setPadding(0, dp(6), 0, dp(18)) })
    root.addView(preview(w, (screenWidthDp() - 40), wid,
        spec = instanceSpec(w, wid), slotWidthDp = screenWidthDp() - 40,
        cellDp = (screenWidthDp() - 40) / 4,
        onTap = { rebuild() }))
    root.addView(demoSection(w, wid))
    // 鲸鱼宠物透明底不套风格/照片背景，不给无效选项
    if (w.id != "pet") {
        root.addView(bgControls(wid, { rebuild() }))
        root.addView(label("风格（只换这一个）", 13f, ink, true)
            .apply { setPadding(0, dp(18), 0, dp(9)) })
        val styleRow = row()
        styles.forEach { (key, name) ->
            styleRow.addView(chip(name, instStyle == key) {
                instPrefs.edit().putString("widget_style", key).apply()
                refreshAll(this); rebuild() }) }
        root.addView(hScroll(styleRow))
        root.addView(label(styleDescription(instStyle) +
            if (withWidgetInstance(wid) { hasWidgetBg(this) })
                "。这个组件设了照片背景，桌面以照片为准、文字转白。" else "",
            12f, gray).apply { setLineSpacing(0f, 1.4f)
            setPadding(0, dp(8), 0, 0) }) }
    if (specOptions(w).size > 1) {
    root.addView(label("大小（占几格）", 13f, ink, true)
        .apply { setPadding(0, dp(16), 0, dp(9)) })
    root.addView(sizeChips(w, instanceSpec(w, wid)) { spec ->
        instPrefs.edit().putString("widget_size", spec).apply()
        refreshAll(this); rebuild() }) }
    if (w.id == "photo") {
        val n = customPhotos(this).size
        root.addView(listRow(
            if (n > 0) "选我的照片（已选 $n/$PHOTO_MAX 张）"
            else "选我的照片（可多选）", 16,
            Color.parseColor("#0071E3")) {
            pickPhotos { rebuild() }
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(18) } })
    }
    if (w.id == "love") {
        root.addView(listRow("设置纪念日", 15,
            Color.parseColor("#E5487C")) {
            editLove(wid) { rebuild() }
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(18) } })
    }
    root.addView(editorControls(w, wid) { rebuild() })
    root.addView(pill(if (editMode) "保存，回到桌面" else "完成，放到桌面",
        accent(this)) {
        if (!editMode) setResult(android.app.Activity.RESULT_OK,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
        clearConfigSnapshot()
        refreshAll(this); finish()
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(56))
        .apply { topMargin = dp(22) } })
    root.addView(pill("取消（不保存刚才的改动）", softFill, ink) {
        if (!editMode) setResult(android.app.Activity.RESULT_CANCELED,
            Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid))
        restoreConfigSnapshot()
        finish()
    }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(50))
        .apply { topMargin = dp(11) } })
    root.addView(label(if (w.id == "pet")
        "放好后点鲸鱼摸一摸；安卓 12 以上长按可改指标，低版本从 App 已添加组件改"
        else "放好后点组件可再单独改它，长按可自由拉伸大小",
        12f, gray).apply { gravity = Gravity.CENTER
        setPadding(0, dp(14), 0, 0) })
    return pageScroll(root)
}


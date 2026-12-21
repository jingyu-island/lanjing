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

/** 项目 GitHub 仓库地址；公开后填这里，「关于」里的 GitHub/反馈自动直达。 */
internal const val PROJECT_GITHUB_URL = "https://github.com/byd9178/lanjingxiaodao"


/** 分组单卡：整组只一层框，组内用平铺行+分隔线，不套娃。 */
internal fun MainActivity.groupCard(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    // 长卡关镜面带：否则内框矩形贯穿整卡（框套框）
    background = liquidCard(26, bands = false)
    elevation = 0f; outlineProvider = null
    setPadding(dp(18), dp(6), dp(18), dp(6)) }

internal fun MainActivity.divider(): View = View(this).apply {
    setBackgroundColor(hairline)
    layoutParams = LinearLayout.LayoutParams(-1, dp(1))
        .apply { leftMargin = dp(46) } }

/** 卡内平铺行：左小色点、标题+副题、右侧状态/箭头，本身无框。 */
internal fun MainActivity.plainRow(title: String, sub: String? = null,
        trailing: String? = null, tint: Int? = null, compact: Boolean = false,
        onClick: (() -> Unit)? = null): LinearLayout = row().apply {
    setPadding(0, dp(if (compact) 7 else 11), 0, dp(if (compact) 7 else 11))
    contentDescription = title + (trailing?.let { "，$it" } ?: "")
    if (tint != null) addView(View(this@plainRow).apply {
        background = solid(tint, 999)
        layoutParams = LinearLayout.LayoutParams(dp(10), dp(10))
            .apply { rightMargin = dp(14); leftMargin = dp(4) } })
    addView(LinearLayout(this@plainRow).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.TRANSPARENT)
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        addView(label(title, if (compact) 14.5f else 15f, ink).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            fitSingleLine(this, 12f) })
        if (sub != null) addView(label(sub, if (compact) 11.5f else 12f, gray).apply {
            setPadding(0, dp(if (compact) 2 else 3), 0, 0)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            fitSingleLine(this, 10f) }) })
    if (trailing != null) addView(label(trailing, 13f, gray, true).apply {
        setPadding(dp(8), 0, dp(2), 0)
        layoutParams = LinearLayout.LayoutParams(-2, -2)
        fitSingleLine(this, 11f) })
    if (onClick != null) {
        addView(label("›", 20f, faint).apply {
            setPadding(dp(4), 0, 0, 0) })
        press(this); setOnClickListener { onClick() } }
}


/** 「我的」页输入框统一样子。 */
internal fun MainActivity.mineField(hint: String, value: String,
        lines: Int = 1): EditText = EditText(this).apply {
    this.hint = hint; setText(value); textSize = 15f; setTextColor(ink)
    setHintTextColor(faint)
    background = inputBg()
    setPadding(dp(17), dp(15), dp(17), dp(15))
    if (lines > 1) { minLines = lines; gravity = Gravity.TOP }
    else setSingleLine(true)
    layoutParams = LinearLayout.LayoutParams(-1, -2)
        .apply { topMargin = dp(8); bottomMargin = dp(12) } }

internal fun MainActivity.buildMine(): View {
    val root = col(); val p = prefs(this)
    // 头部与下方过渡：渐变底+更大内边距，不再是一张孤立的白卡硬接内容区
    val head = row().apply {
        background = if (isDark()) LiquidGlassDrawable(dp(26).toFloat(),
                Color.parseColor("#E63A3A3C"), Color.parseColor("#E6242426"),
                rimTopAlpha = 160, rimBottomAlpha = 70, sheenAlpha = 36,
                dark = true)
            else LiquidGlassDrawable(dp(26).toFloat(),
                Color.parseColor("#E6F2F8FE"), Color.parseColor("#D9FDEDF3"),
                rimTopAlpha = 245, rimBottomAlpha = 115, sheenAlpha = 58)
        elevation = 0f; outlineProvider = null; setPadding(dp(18), dp(18), dp(18), dp(18)) }
    head.addView(mascotImage(0.30f).apply {
        layoutParams = LinearLayout.LayoutParams(dp(80), dp(80))
        contentDescription = "蓝鲸吉祥物" })
    head.addView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(15), 0, 0, 0)
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        addView(label("蓝鲸小岛", 23f, ink, true))
        // 顶部统计：不可点，普通文字色，不做成按钮样子
        val placed = placedCount()
        addView(label(
            if (placed >= 0) "桌面已添加 $placed 个 · 收藏 ${favs().size} 个"
            else "收藏 ${favs().size} 个",
            12.5f, gray).apply {
            setPadding(0, dp(6), 0, 0)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            fitSingleLine(this, 10f) }) })
    enter(head); root.addView(head)

    // 页面顺序：外观 → 组件 → 权限 → 备份与恢复 → 关于
    root.addView(section("外观", "风格偏好与浅色/深色"))
    val appearCard = groupCard()
    appearCard.addView(plainRow("风格偏好", "选个桌面感觉，风格和推荐自动配好",
        trailing = vibeName(), tint = accent(this)) {
        showVibePicker(false) })
    appearCard.addView(divider())
    val appRow = row().apply { setPadding(dp(28), dp(11), 0, dp(11)) }
    appRow.addView(label("外观模式", 15f, ink).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        // 标签与「跟随系统」选项间至少 12dp，别贴字/压字
        layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            .apply { rightMargin = dp(12) } })
    listOf("auto" to "跟随系统", "light" to "浅色", "dark" to "深色")
        .forEach { (key, name) ->
            appRow.addView(chip(name,
                (prefs(this).getString("appearance", "auto") ?: "auto") == key) {
                prefs(this).edit().putString("appearance", key).apply()
                recreate() }) }
    appearCard.addView(hScroll(appRow))
    enter(appearCard, 40); root.addView(appearCard)

    // 组件（内容与设置）：桌面已添加置顶，其余按组件库分类折叠，
    // 默认全收起；点组件进详情改内容和设置。26 个详情都有可改项
    // （大小/风格/背景或专属编辑），无一剔除
    root.addView(section("组件", "点一个组件，改它的内容和设置"))
    val compCard = groupCard()
    val placedMap = placedMap()
    val placedWidgets = widgets.filter { (placedMap[it.cls] ?: 0) > 0 }
    var firstRow = true
    fun compDivider() {
        if (!firstRow) compCard.addView(divider())
        firstRow = false }
    if (placedWidgets.isNotEmpty()) {
        compCard.addView(label("桌面已添加", 12.5f, gray, true).apply {
            setPadding(dp(4), dp(10), 0, dp(2)) })
        firstRow = false
        placedWidgets.forEach { w ->
            compCard.addView(divider())
            val n = placedMap[w.cls] ?: 0
            compCard.addView(plainRow(w.name, w.desc, compact = true,
                trailing = if (n > 1) "桌面 $n 个" else null,
                tint = Color.parseColor(w.c2)) { showDetail(w) }) }
    }
    cats.drop(2).forEach { cat ->
        val inCat = widgets.filter { it.cat == cat }
        if (inCat.isEmpty()) return@forEach
        compDivider()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(dp(14), 0, 0, dp(4))
            inCat.forEach { w ->
                addView(divider())
                addView(plainRow(w.name, w.desc, compact = true,
                    tint = Color.parseColor(w.c2)) { showDetail(w) }) } }
        lateinit var catRow: LinearLayout
        catRow = plainRow(cat, "${inCat.size} 个组件", trailing = "展开",
            compact = true, tint = accent(this)) {
            val open = body.visibility != View.VISIBLE
            body.visibility = if (open) View.VISIBLE else View.GONE
            (catRow.getChildAt(catRow.childCount - 2) as? TextView)?.text =
                if (open) "收起" else "展开" }
        compCard.addView(catRow)
        compCard.addView(body)
    }
    enter(compCard, 70); root.addView(compCard)

    // 权限：状态一目了然，点击跳系统对应设置页（不在 App 里反复弹申请）
    root.addView(section("权限", "只在对应组件需要时才用，不授权也能用其余组件"))
    val permCard = groupCard()
    fun appSettings() {
        try { startActivity(Intent(
            "android.settings.APPLICATION_DETAILS_SETTINGS",
            Uri.parse("package:$packageName"))) }
        catch (e: Throwable) {
            liquidToast(this, "打不开系统设置，请到设置-应用里找蓝鲸小岛",
                Toast.LENGTH_LONG).show() } }
    fun sysSettings(action: String, fallback: String) {
        try { startActivity(Intent(action)) }
        catch (e: Throwable) {
            liquidToast(this, fallback, Toast.LENGTH_LONG).show() } }
    fun grantedText(ok: Boolean) = if (ok) "已授权" else "未授权"
    val permRows = listOf<Triple<String, String, Pair<Boolean, () -> Unit>>>(
        Triple("步数", "活动识别 · 步数组件和鲸鱼宠物看步数",
            (Build.VERSION.SDK_INT < 29 || stepsPermissionGranted(this)) to
                { appSettings() }),
        Triple("音乐控制", "通知使用权 · 显示正在播放并切歌",
            mediaAccessGranted(this) to
                { sysSettings(
                    "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS",
                    "请到系统设置里开启通知使用权") }),
        Triple("蓝牙", "耳机岛显示已连接耳机",
            (Build.VERSION.SDK_INT < 31 || checkSelfPermission(
                "android.permission.BLUETOOTH_CONNECT") ==
                android.content.pm.PackageManager.PERMISSION_GRANTED) to
                { appSettings() }),
        Triple("通知", "番茄钟到点提醒",
            (Build.VERSION.SDK_INT < 33 || checkSelfPermission(
                "android.permission.POST_NOTIFICATIONS") ==
                android.content.pm.PackageManager.PERMISSION_GRANTED) to
                { try { startActivity(Intent(
                    "android.settings.APP_NOTIFICATION_SETTINGS")
                    .putExtra("android.provider.extra.APP_PACKAGE", packageName)) }
                  catch (e: Throwable) { appSettings() } }),
        Triple("精确闹钟", "时钟整分、番茄钟准时刷新",
            (Build.VERSION.SDK_INT < 31 ||
                (getSystemService(android.app.AlarmManager::class.java)
                    ?.canScheduleExactAlarms() == true)) to
                { try { startActivity(Intent(
                    "android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                    Uri.parse("package:$packageName"))) }
                  catch (e: Throwable) {
                    sysSettings("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                        "请到系统设置里开启精确闹钟") } }),
        Triple("安装未知应用", "应用内更新时安装新版",
            (Build.VERSION.SDK_INT < 26 ||
                packageManager.canRequestPackageInstalls()) to
                { try { startActivity(Intent(
                    "android.settings.MANAGE_UNKNOWN_APP_SOURCES",
                    Uri.parse("package:$packageName"))) }
                  catch (e: Throwable) { appSettings() } }))
    permRows.forEachIndexed { i, (title, sub, state) ->
        if (i > 0) permCard.addView(divider())
        permCard.addView(plainRow(title, sub,
            trailing = grantedText(state.first),
            tint = if (state.first) Color.parseColor("#22A06B")
                   else Color.parseColor("#E8B93D")) { state.second() })
    }
    enter(permCard, 90); root.addView(permCard)

    root.addView(section("备份与恢复",
        "把全部设置（含每个组件的单独设置）和我的照片导出成一个文件，换机/重装后导入恢复"))
    val backup = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        // 与 groupCard 一致关镜面带/内描边：否则按钮外再套一圈内框
        background = liquidCard(26, bands = false)
        elevation = 0f; outlineProvider = null; setPadding(dp(20), dp(20), dp(20), dp(20)) }
    backup.addView(row().apply {
        addView(pill("导出备份", accent(this@buildMine)) {
            try {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(Intent.EXTRA_TITLE,
                        "蓝鲸小岛备份-" + SimpleDateFormat("yyyyMMdd",
                            Locale.CHINA).format(java.util.Date()) + ".json")
                }, 43)
            } catch (e: Throwable) {
                liquidToast(this@buildMine, "打不开文件选择器",
                    Toast.LENGTH_LONG).show() }
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(50), 1f) })
        addView(pill("导入恢复", softFill, ink) {
            LiquidAlertBuilder(this@buildMine)
                .setTitle("导入备份？")
                .setMessage("会覆盖当前全部设置和照片，桌面组件位置不受影响。")
                .setPositiveButton("选择备份文件") { _, _ ->
                    try {
                        startActivityForResult(
                            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*" }, 44)
                    } catch (e: Throwable) {
                        liquidToast(this@buildMine, "打不开文件选择器",
                            Toast.LENGTH_LONG).show() } }
                .setNegativeButton("取消", null).show()
        }.apply { layoutParams = LinearLayout.LayoutParams(0, dp(50), 1f)
            .apply { leftMargin = dp(10) } })
    })
    backup.addView(label("备份里有你的设置和照片，请妥善保存。",
        12f, gray).apply { setPadding(0, dp(11), 0, 0)
        setLineSpacing(0f, 1.35f) })
    enter(backup, 110); root.addView(backup)

    // 关于：版本只出现一次，更新/诊断/贴士/链接/许可/隐私/反馈合并一处
    root.addView(section("关于"))
    val about = groupCard()
    about.addView(plainRow("版本",
        "蓝鲸小岛 v${UpdateManager.currentVersionName(this)}" +
            " · ${widgets.size} 个组件",
        tint = accent(this)))
    about.addView(divider())
    about.addView(plainRow("检查更新", UpdateManager.lastCheckText(this),
        tint = accent(this)) { UpdateManager.check(this) })
    about.addView(divider())
    val autoOn = prefs(this).getBoolean("update_auto", true)
    about.addView(plainRow("自动检查更新", "每天最多静默检查一次",
        trailing = if (autoOn) "开" else "关",
        tint = accent(this)) {
        prefs(this).edit().putBoolean("update_auto", !autoOn).apply()
        liquidToast(this, if (!autoOn) "自动检查更新已开启"
            else "自动检查更新已关闭", Toast.LENGTH_SHORT).show()
        showTab(3, false) })
    // 更新地址默认收起：长按版本行展开（普通用户不用看这串地址）
    val advanced = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; visibility = View.GONE
        setPadding(dp(28), 0, 0, dp(8)) }
    val urlInput = mineField("更新地址（https://…）",
        prefs(this).getString("update_url", "") ?: "")
    advanced.addView(label("更新地址（一般不用改，留空用默认，改完自动保存）",
        13f, ink, true).apply { setPadding(0, dp(10), 0, 0) })
    advanced.addView(urlInput)
    var urlLastSaved = urlInput.text.toString()
    urlInput.autosaveOnIdle {
        val cur = urlInput.text.toString()
        if (cur != urlLastSaved) {
            urlLastSaved = cur
            UpdateManager.setUpdateUrl(this, cur)
            liquidToast(this,
                if (cur.isBlank()) "已恢复默认地址" else "更新地址已自动保存",
                Toast.LENGTH_SHORT).show() } }
    about.addView(advanced)
    about.getChildAt(0).setOnLongClickListener {
        advanced.visibility =
            if (advanced.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        true }
    about.addView(divider())
    about.addView(plainRow("诊断体检",
        "只读检查版本、桌面组件和权限，不改设置",
        tint = Color.parseColor("#22A06B")) { showDiagnostics() })
    about.addView(divider())
    // 使用小贴士折叠，默认收起；与首页教程重复的「添加」一条已删
    val tipsBody = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; visibility = View.GONE
        setPadding(dp(28), 0, 0, dp(8))
        listOf(
            "拉伸：桌面上长按组件，拖动边框任意改大小",
            "换装：主题调色页用调色盘自己配，同步到桌面组件",
            "预览：点组件卡片进详情，可放进桌面预览搭样子",
            "单独设置：点桌面上的组件，只改这一个，不影响其他同类组件",
            "收藏：常用的组件收藏起来，分类里一键找到")
            .forEach { t -> addView(label(t, 13f, ink).apply {
                setLineSpacing(0f, 1.35f); setPadding(0, dp(5), 0, dp(5)) }) } }
    lateinit var tipsRow: LinearLayout
    tipsRow = plainRow("使用小贴士", null, trailing = "展开",
        tint = Color.parseColor("#E8B93D")) {
        val open = tipsBody.visibility != View.VISIBLE
        tipsBody.visibility = if (open) View.VISIBLE else View.GONE
        // 末尾状态字在 plainRow 里是倒数第二个子 View（最后是箭头）
        (tipsRow.getChildAt(tipsRow.childCount - 2) as? TextView)?.text =
            if (open) "收起" else "展开" }
    about.addView(tipsRow)
    about.addView(tipsBody)
    about.addView(divider())
    about.addView(plainRow("GitHub",
        if (PROJECT_GITHUB_URL.isBlank()) "源码仓库待公开"
        else "源码与版本发布",
        tint = ink) {
        if (PROJECT_GITHUB_URL.isBlank())
            liquidToast(this, "GitHub 仓库还没公开，公开后这里直达",
                Toast.LENGTH_SHORT).show()
        else try { startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse(PROJECT_GITHUB_URL))) }
        catch (e: Throwable) {
            liquidToast(this, "打不开浏览器", Toast.LENGTH_SHORT).show() } })
    about.addView(divider())
    about.addView(plainRow("许可说明", "源码公开 · 非商用免费",
        tint = Color.parseColor("#7C5CFC")) {
        LiquidAlertBuilder(this).setTitle("许可说明")
            .setMessage("蓝鲸小岛代码及原创素材采用 PolyForm " +
                "Noncommercial License 1.0.0：可非商业使用、修改与分发，" +
                "商业使用须事先取得书面许可。\n\n" +
                "项目名称「蓝鲸小岛」、吉祥物小蓝鲸形象与应用图标为品牌资产，" +
                "不在授权范围内：fork 或再发布必须改名并更换吉祥物与图标。\n\n" +
                "内置字体为 SIL Open Font License 1.1，第三方素材按其各自许可证。\n\n" +
                "天气数据来自 Open-Meteo.com(CC BY 4.0)。")
            .setPositiveButton("知道了", null).show() })
    about.addView(divider())
    about.addView(plainRow("隐私说明", "数据只存本机，联网只查更新和天气",
        tint = Color.parseColor("#0E9594")) {
        LiquidAlertBuilder(this).setTitle("隐私说明")
            .setMessage("你的设置、待办、便签和照片只保存在这台手机里，" +
                "不会上传。\n\n联网只有两件事：检查更新（拉取版本信息，" +
                "有新版时下载安装包）和天气（按你选的城市查询）。" +
                "天气数据来自 Open-Meteo.com(CC BY 4.0)；" +
                "搜索城市时，你输入的城市名会发送给 Open-Meteo 接口，" +
                "查询天气时会发送所选城市的经纬度。" +
                "不收集账号，不做广告追踪。\n\n" +
                "步数、音乐、蓝牙等权限只在对应组件显示时读取，" +
                "不授权不影响其他组件。备份文件由你自己导出保管。")
            .setPositiveButton("知道了", null).show() })
    about.addView(divider())
    about.addView(plainRow("反馈问题", "复制设备信息并打开 issue 页",
        tint = Color.parseColor("#E5487C")) {
        val info = "蓝鲸小岛反馈\n" +
            "版本：v${UpdateManager.currentVersionName(this)}" +
            "（${UpdateManager.currentVersionCode(this)}）\n" +
            "设备：${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "系统：Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）\n" +
            "桌面已添加：${placedCount()} 个 · 收藏：${favs().size} 个\n" +
            "问题描述：（请补充）"
        val cm = getSystemService(android.content.ClipboardManager::class.java)
        cm?.setPrimaryClip(android.content.ClipData.newPlainText(
            "蓝鲸小岛反馈", info))
        if (PROJECT_GITHUB_URL.isBlank())
            liquidToast(this, "设备信息已复制；GitHub 仓库待公开，" +
                "先把这段发给开发者", Toast.LENGTH_LONG).show()
        else {
            liquidToast(this, "设备信息已复制，粘贴到 issue 里即可",
                Toast.LENGTH_LONG).show()
            try { startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse(PROJECT_GITHUB_URL.trimEnd('/') + "/issues"))) }
            catch (e: Throwable) {
                liquidToast(this, "打不开浏览器，信息已复制",
                    Toast.LENGTH_SHORT).show() } } })
    val crash = CrashGuard.lastCrash(this)
    if (crash != null) {
        about.addView(divider())
        val crashText = label(crash.substring(
            crash.indexOf('[').coerceAtLeast(0)), 10f, gray).apply {
            setTextIsSelectable(true)
            setPadding(dp(28), 0, 0, dp(8))
            visibility = View.GONE }
        about.addView(plainRow("出错记录", null, trailing = "点开看",
            tint = Color.parseColor("#E5484D")) {
            crashText.visibility =
                if (crashText.visibility == View.VISIBLE)
                    View.GONE else View.VISIBLE })
        about.addView(crashText)
    }
    enter(about, 160); root.addView(about)

    root.addView(label("蓝鲸小岛 · 让桌面住进小岛", 12f, gray).apply {
        gravity = Gravity.CENTER; setPadding(0, dp(26), 0, 0) })
    return pageScroll(root)
}




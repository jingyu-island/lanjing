package cn.widgetisland.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.RemoteViews
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
// 组件基类：逐实例构建、尺寸适配、点按实例传递。
abstract class BaseWidget : AppWidgetProvider() {
    abstract fun build(c: Context): RemoteViews

    private fun safeViews(c: Context, id: Int): RemoteViews? =
        withWidgetInstance(id) {
            try {
                clearFontBitmapSpecs(id)
                build(c).also {
                    // 鲸鱼宠物背景透明、不套 5 种风格底板和自选背景，
                    // 固定 2×2 不走尺寸缩放，设置走长按重配置/App 内
                    // 已添加组件，不占点按；其余组件照旧
                    if (this !is PetWidget) {
                        val (wDp, hDp) = widgetSizeDp(c, id)
                        applyStyle(c, it, javaClass.simpleName, wDp, hDp)
                        if (this !is PhotoWidget)
                            applyWidgetBg(c, it, wDp, hDp)
                        applySize(c, it, id, wDp, hDp); attachEditLabel(c, it)
                    }
                }
            } catch (e: Throwable) {
                CrashGuard.log(c, "widgetBuild:${javaClass.simpleName}", e); null
            }
        }

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        CrashGuard.install(c)
        ids.forEach { id ->
            val v = safeViews(c, id) ?: return@forEach
            try { m.updateAppWidget(id, v) }
            catch (e: Throwable) { CrashGuard.log(c, "widgetUpdate:${javaClass.simpleName}", e) }
        }
        scheduleClockTick(c); scheduleWeatherRefresh(c)
    }

    /** 拉伸改变大小时按新尺寸重排（排版随大小变化）。 */
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager,
                                           id: Int, newOptions: android.os.Bundle) {
        super.onAppWidgetOptionsChanged(c, m, id, newOptions)
        onUpdate(c, m, intArrayOf(id))
    }

    override fun onEnabled(c: Context) {
        super.onEnabled(c); scheduleClockTick(c); scheduleWeatherRefresh(c)
    }

    override fun onDeleted(c: Context, ids: IntArray) {
        super.onDeleted(c, ids)
        ids.forEach { id ->
            if (this is PomodoroWidget) pomoCancelAlarm(c, id)
            clearInstancePrefs(c, id) }
        // 删掉后重新评估闹钟：删光时钟类/天气时主动取消已排闹钟
        scheduleClockTick(c); scheduleWeatherRefresh(c)
    }

    /** 本类最后一个组件被删时系统回调；同样重新评估（删光即取消闹钟）。 */
    override fun onDisabled(c: Context) {
        super.onDisabled(c)
        scheduleClockTick(c); scheduleWeatherRefresh(c)
    }

    /** 子类点按/自定义广播处理钩子；调用时 WidgetInstance 已是被点实例。 */
    open fun handleReceive(c: Context, intent: Intent) { }

    /**
     * 模板方法：保存旧实例 id -> 设为被点实例（无 id 广播则清为全局，
     * 不继承上个实例残留）-> 系统分发 onUpdate/onDeleted 等 + 子类
     * handleReceive -> finally 恢复旧值。子类不要再 override onReceive。
     */
    final override fun onReceive(c: Context, intent: Intent) {
        CrashGuard.install(c)
        val prev = WidgetInstance.current()
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID)
        WidgetInstance.set(id)
        try {
            try { super.onReceive(c, intent) }
            catch (e: Throwable) {
                CrashGuard.log(c, "widgetReceive:${javaClass.simpleName}", e) }
            handleReceive(c, intent)
        } catch (e: Throwable) {
            CrashGuard.log(c, "widgetReceive:${javaClass.simpleName}", e)
        } finally { WidgetInstance.set(prev) }
    }

    /** 刷新本类组件：有当前实例时只刷它，否则逐个实例按各自设置刷。 */
    fun push(c: Context) {
        try {
            val m = AppWidgetManager.getInstance(c)
            val current = WidgetInstance.current()
            val ids = if (current != AppWidgetManager.INVALID_APPWIDGET_ID)
                intArrayOf(current)
            else m.getAppWidgetIds(ComponentName(c, javaClass))
            ids.forEach { id ->
                val v = safeViews(c, id) ?: return@forEach
                try { m.updateAppWidget(id, v) }
                catch (e: Throwable) { CrashGuard.log(c, "widgetPush:${javaClass.simpleName}", e) }
            }
        } catch (e: Throwable) { CrashGuard.log(c, "widgetPushIds:${javaClass.simpleName}", e) }
    }

    /** 按实际占格调整字号/显隐：字号随宽高连续缩放（不只三档），
     *  标题/副题/大字/字体位图一起缩放，内边距随尺寸收放，
     *  小规格藏吉祥物给文字留地方。 */
    /** 实际占格 dp：桌面报的尺寸优先，没报用用户选规格估
     *  （一格 80dp，与详情预览同口径）。圆角/边框/字号共用。 */
    internal fun widgetSizeDp(c: Context, id: Int): Pair<Int, Int> {
        var wDp = 0; var hDp = 0
        try {
            val opts = AppWidgetManager.getInstance(c).getAppWidgetOptions(id)
            wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        } catch (e: Throwable) { }
        if (wDp <= 0 || hDp <= 0) {
            val spec = prefs(c).getString("widget_size", "") ?: ""
            val parts = spec.split("×").mapNotNull { it.trim().toIntOrNull() }
            if (parts.size == 2) { wDp = parts[0] * 80; hDp = parts[1] * 80 }
            else { wDp = 160; hDp = 160 }
        }
        return wDp to hDp
    }

    private fun applySize(c: Context, v: RemoteViews, id: Int,
        wDp0: Int = 0, hDp0: Int = 0) {
        val (bigId, subId, baseBigSp) = SIZE_IDS[javaClass.simpleName] ?: return
        // 便签字号是用户设置，缩放以它为基准不被覆盖
        val bigSp = if (javaClass.simpleName == "NoteWidget")
            prefs(c).getInt("note_size", 17).coerceIn(13, 24).toFloat()
            else baseBigSp
        val (wDp, hDp) = if (wDp0 > 0 && hDp0 > 0) wDp0 to hDp0
            else widgetSizeDp(c, id)
        // 系统大字体下 sp 会放大，大字反向缩小补偿，避免小尺寸裁切
        val fs = c.resources.configuration.fontScale.coerceIn(1f, 1.35f)
        val density = c.resources.displayMetrics.density
        // 连续缩放因子：以 2×2（约110×110dp 实际占格）为 1，
        // 宽高取较小者，宽扁/窄高规格不放大顶出框
        val factor = minOf(wDp / 165f, hDp / 165f).coerceIn(0.42f, 1.45f)
        val small = wDp < 100 || hDp < 90
        try {
            // 内边距随尺寸：小规格 10dp、大规格 18dp，不再恒 18 挤文字
            val padDp = if (hDp < 80) 6f else (minOf(wDp, hDp) / 9f).coerceIn(8f, 18f)
            try { val px = (padDp * density).toInt()
                v.setViewPadding(R.id.content_pad, px, px, px, px)
            } catch (e: Throwable) { }
            // 吉祥物：窄/矮规格藏掉，中规格缩到 40dp，文字列拿回整宽
            try { v.setViewVisibility(R.id.extra_img,
                if (wDp < 190 || hDp < 130) android.view.View.GONE
                else android.view.View.VISIBLE)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    val imgDp = if (wDp < 260) 40f else 56f
                    v.setViewLayoutWidth(R.id.extra_img, imgDp,
                        android.util.TypedValue.COMPLEX_UNIT_DIP)
                    v.setViewLayoutHeight(R.id.extra_img, imgDp,
                        android.util.TypedValue.COMPLEX_UNIT_DIP)
                    if (javaClass.simpleName == "AnalogWidget") {
                        val dialDp = (minOf(wDp, hDp) * 0.52f)
                            .coerceIn(36f, 150f)
                        v.setViewLayoutWidth(R.id.analog_clock, dialDp,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        v.setViewLayoutHeight(R.id.analog_clock, dialDp,
                            android.util.TypedValue.COMPLEX_UNIT_DIP) }
                }
            } catch (e: Throwable) { }
            // 矮规格只留操作区：标题/大字藏掉，按钮不再顶出底边
            if (hDp < 80) {
                try { v.setViewVisibility(bigId, android.view.View.GONE) }
                catch (e: Throwable) { } }
            TITLE_IDS[javaClass.simpleName]?.takeIf { it != bigId }?.let {
                try { v.setViewVisibility(it,
                    if (hDp < 130) android.view.View.GONE
                    else android.view.View.VISIBLE) } catch (e: Throwable) { } }
            if (javaClass.simpleName == "CounterWidget") try {
                v.setViewVisibility(R.id.cnt_reset,
                    if (wDp < 130) android.view.View.GONE
                    else android.view.View.VISIBLE) } catch (e: Throwable) { }
            if (hDp < 80) try {
                for (hid in intArrayOf(R.id.mus_art, R.id.mus_title,
                    R.id.mus_artist, R.id.mus_bar, R.id.analog_clock,
                    ))
                    v.setViewVisibility(hid, android.view.View.GONE)
            } catch (e: Throwable) { }
            if (javaClass.simpleName == "CounterWidget" && wDp < 90) try {
                v.setViewVisibility(R.id.cnt_minus, android.view.View.GONE)
            } catch (e: Throwable) { }
            if (javaClass.simpleName == "PomodoroWidget" && wDp < 80) try {
                v.setViewVisibility(R.id.pomo_sec_wrap, android.view.View.GONE)
            } catch (e: Throwable) { }
            v.setTextViewTextSize(bigId, android.util.TypedValue.COMPLEX_UNIT_SP,
                (bigSp * factor / fs).coerceAtLeast(11f))
            // 标题/副题同步连续缩放
            TITLE_IDS[javaClass.simpleName]?.takeIf { it != bigId }?.let { titleId ->
                v.setTextViewTextSize(titleId,
                    android.util.TypedValue.COMPLEX_UNIT_SP,
                    (13f * factor / fs).coerceIn(9f, 17f)) }
            if (subId != 0) {
                // 只有真矮（1 行高）才藏副题，窄高规格保留
                // 恋爱窄规格副文案已精简一行，窄宽也显示
                v.setViewVisibility(subId,
                    if (hDp < 125 ||
                        (wDp < 85 && javaClass.simpleName != "LoveWidget"))
                        android.view.View.GONE
                    else android.view.View.VISIBLE)
                v.setTextViewTextSize(subId,
                    android.util.TypedValue.COMPLEX_UNIT_SP,
                    (12f * factor / fs).coerceIn(8.5f, 15f))
                // 副文案默认两行换行不省略；带操作按钮的组件矮占格
                // 只给一行，避免第二行把按钮顶出底边
                val btnWidget = javaClass.simpleName in setOf(
                    "HabitWidget", "DecisionWidget", "LotteryWidget",
                    "WaterWidget", "MusicWidget")
                try { v.setInt(subId, "setMaxLines",
                    if (btnWidget && hDp < 175) 1 else 2) }
                catch (e: Throwable) { } }
            // 操作按钮随占格高缩：44/48dp 固定高在矮规格顶出底边
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val btnH = when { hDp < 80 -> 24f; hDp < 130 -> 32f; hDp < 170 -> 38f
                    else -> 44f }
                for (bid in ACTION_BTN_IDS) try {
                    v.setViewLayoutHeight(bid, btnH,
                        android.util.TypedValue.COMPLEX_UNIT_DIP)
                } catch (e: Throwable) { }
                if (javaClass.simpleName == "CounterWidget") {
                    val bw = when { wDp < 90 -> 32f; hDp < 130 -> 40f
                        else -> 48f }
                    for (bid in intArrayOf(R.id.cnt_minus, R.id.cnt_plus)) try {
                        v.setViewLayoutWidth(bid, bw,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        v.setViewLayoutHeight(bid, bw,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                    } catch (e: Throwable) { } }
                if (javaClass.simpleName == "MusicWidget") {
                    // 封面+进度+三键总高按占格预算：矮规格缩封面/键、藏进度
                    val artDp = when { hDp < 90 -> 26f; hDp < 130 -> 32f
                        hDp < 190 -> 44f; else -> 52f }
                    val keyDp = when { hDp < 90 -> 26f; hDp < 130 -> 32f
                        hDp < 190 -> 46f; else -> 56f }
                    try {
                        v.setViewLayoutWidth(R.id.mus_art, artDp,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        v.setViewLayoutHeight(R.id.mus_art, artDp,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        v.setViewLayoutHeight(R.id.mus_keys, keyDp + 6f,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        v.setViewLayoutWidth(R.id.mus_play_btn, keyDp,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        v.setViewLayoutHeight(R.id.mus_play_btn, keyDp,
                            android.util.TypedValue.COMPLEX_UNIT_DIP)
                        for (bid in intArrayOf(R.id.mus_prev_btn, R.id.mus_next_btn)) {
                            v.setViewLayoutWidth(bid, keyDp - 8f,
                                android.util.TypedValue.COMPLEX_UNIT_DIP)
                            v.setViewLayoutHeight(bid, keyDp - 8f,
                                android.util.TypedValue.COMPLEX_UNIT_DIP) }
                        v.setViewVisibility(R.id.mus_bar,
                            if (hDp < 100) android.view.View.GONE
                            else android.view.View.VISIBLE)
                    } catch (e: Throwable) { } }
            }
            // 字体位图大字同比例重渲染
            rescaleFontBitmaps(c, v, factor)
            when (javaClass.simpleName) {
                "DecisionWidget" -> {
                    // 结果大字按长度降字号：「先去添加选项」6 字在
                    // 2×2 里 26sp 会省略号截断，长选项同理
                    val st = decisionState(c)
                    val text = when {
                        st.options.size < 2 -> "先去添加选项"
                        System.currentTimeMillis() <
                            prefs(c).getLong("dec_spin_until", 0L) -> "转动中…"
                        st.result.isNotEmpty() -> st.result
                        else -> "点我抽一个" }
                    val units = text.codePointCount(0, text.length)
                        .coerceAtLeast(1)
                    val fitSp = (wDp - padDp * 2) / units / fs
                    v.setTextViewTextSize(R.id.dec_result,
                        android.util.TypedValue.COMPLEX_UNIT_SP,
                        minOf(bigSp * factor / fs, fitSp)
                            .coerceAtLeast(11f)) }
                "PomodoroWidget" -> {
                    // 分钟与秒同字号；秒段容器宽随字号走，
                    // 定宽裁切只在 46sp 时对（审计发现）
                    val pomoSp = (bigSp * factor / fs).coerceAtLeast(13f)
                    v.setTextViewTextSize(R.id.pomo_min,
                        android.util.TypedValue.COMPLEX_UNIT_SP, pomoSp)
                    if (android.os.Build.VERSION.SDK_INT >= 31)
                        v.setViewLayoutWidth(R.id.pomo_sec_wrap,
                            pomoSp * fs * 1.42f,
                            android.util.TypedValue.COMPLEX_UNIT_DIP) }
                "StepsWidget" -> {
                    if (!stepsSensorAvailable(c))
                        v.setTextViewTextSize(R.id.step_num,
                            android.util.TypedValue.COMPLEX_UNIT_SP,
                            (20f * factor / fs).coerceIn(14f, 24f)) }
                "ClockWidget" -> {
                    // 窄规格（1×2 等）日期改短写法，不再省略号截断
                    val now = java.util.Calendar.getInstance()
                    v.setTextViewText(R.id.clock_date,
                        java.text.SimpleDateFormat(
                            if (wDp < 110) "M/d EEE" else "M月d日 EEEE",
                            java.util.Locale.CHINA).format(now.time))
                    v.setTextViewTextSize(R.id.clock_date,
                        android.util.TypedValue.COMPLEX_UNIT_SP,
                        (15f * factor / fs).coerceIn(11f, 19f)) }
                "PhotoWidget" -> {
                    // 底部说明条字号按宽自适应，长文案不被截断/圆角吃
                    v.setTextViewTextSize(R.id.photo_cap,
                        android.util.TypedValue.COMPLEX_UNIT_SP,
                        minOf(12f * factor / fs, (wDp - 44f) / 12f / fs)
                            .coerceIn(9f, 12f)) }
                "CalendarWidget" -> {
                    try { v.setViewVisibility(R.id.cal_sub,
                        if (hDp < 150 || wDp < 150) android.view.View.GONE
                        else android.view.View.VISIBLE) } catch (e: Throwable) { }
                    val cell = (wDp - padDp * 2).coerceAtLeast(56f) / 7f
                    val numSp = (cell * 0.55f / fs).coerceIn(7f, 16f)
                    for (i in 0..41) {
                        val cid = c.resources.getIdentifier(
                            "cal_d$i", "id", c.packageName)
                        if (cid != 0) v.setTextViewTextSize(cid,
                            android.util.TypedValue.COMPLEX_UNIT_SP, numSp) } }
            }
        } catch (e: Throwable) { CrashGuard.log(c, "applySize", e) }
    }

    /** 根布局是动作（点按换图/抽签等）的组件，点标题进单独设置。 */
    private fun attachEditLabel(c: Context, v: RemoteViews) {
        val labelId = EDIT_LABEL_IDS[javaClass.simpleName] ?: return
        try { v.setOnClickPendingIntent(labelId, openApp(c, 777)) }
        catch (e: Throwable) { CrashGuard.log(c, "editLabel", e) }
    }

    companion object {
        // 类名 -> (大字 id, 副文本 id 或 0, 大字默认 sp)
        private val SIZE_IDS: Map<String, Triple<Int, Int, Float>> = mapOf(
            "ClockWidget" to Triple(R.id.clock_time, R.id.clock_sub, 52f),
            "CalendarWidget" to Triple(R.id.cal_title, 0, 18f),
            "BatteryWidget" to Triple(R.id.bat_pct, R.id.bat_state, 44f),
            "WeatherWidget" to Triple(R.id.wea_temp, R.id.wea_hours, 48f),
            "MusicWidget" to Triple(R.id.mus_title, R.id.mus_artist, 20f),
            "TodoWidget" to Triple(R.id.todo_title, 0, 17f),
            "PomodoroWidget" to Triple(R.id.pomo_time, 0, 44f),
            "CountdownWidget" to Triple(R.id.count_days, R.id.count_sub, 44f),
            "PhotoWidget" to Triple(R.id.photo_cap, 0, 13f),
            "CounterWidget" to Triple(R.id.cnt_num, 0, 48f),
            "StepsWidget" to Triple(R.id.step_num, R.id.step_sub, 44f),
            "NoteWidget" to Triple(R.id.note_text, 0, 18f),
            "HabitWidget" to Triple(R.id.habit_streak, R.id.habit_sub, 32f),
            "QuoteWidget" to Triple(R.id.quote_text, R.id.quote_from, 20f),
            "AnalogWidget" to Triple(R.id.analog_date, 0, 15f),
            "WaterWidget" to Triple(R.id.water_num, R.id.water_sub, 36f),
            "WorkWidget" to Triple(R.id.work_big, R.id.work_sub, 36f),
            "DecisionWidget" to Triple(R.id.dec_result, 0, 26f),
            "LotteryWidget" to Triple(R.id.lot_result, R.id.lot_sub, 26f),
            "LoveWidget" to Triple(R.id.love_days, R.id.love_sub, 40f),
            "EarphoneWidget" to Triple(R.id.extra_big, R.id.extra_sub, 30f),
            "BadgeWidget" to Triple(R.id.extra_big, R.id.extra_sub, 30f),
            "SalaryWidget" to Triple(R.id.extra_big, R.id.extra_sub, 30f),
            "OceanWidget" to Triple(R.id.extra_big, R.id.extra_sub, 30f),
            "StickerWidget" to Triple(R.id.extra_big, R.id.extra_sub, 30f))
        // 标题点按 = 这个组件的单独设置（根布局是功能/内容直达），
        // 每个组件都有，不留点哪都没反应的死区
        private val EDIT_LABEL_IDS: Map<String, Int> = mapOf(
            "ClockWidget" to R.id.clock_label,
            "CalendarWidget" to R.id.cal_title,
            "BatteryWidget" to R.id.bat_label,
            "WeatherWidget" to R.id.wea_city,
            "MusicWidget" to R.id.mus_artist,
            "TodoWidget" to R.id.todo_title,
            "PomodoroWidget" to R.id.pomo_label,
            "CountdownWidget" to R.id.count_title,
            "PhotoWidget" to R.id.photo_cap,
            "CounterWidget" to R.id.cnt_label,
            "StepsWidget" to R.id.step_label,
            "NoteWidget" to R.id.note_title,
            "HabitWidget" to R.id.habit_title,
            "QuoteWidget" to R.id.quote_label,
            "AnalogWidget" to R.id.analog_label,
            "WaterWidget" to R.id.water_label,
            "WorkWidget" to R.id.work_label,
            "DecisionWidget" to R.id.dec_label,
            "LotteryWidget" to R.id.lot_label,
            "LoveWidget" to R.id.love_title,
            "EarphoneWidget" to R.id.extra_title,
            "BadgeWidget" to R.id.extra_title,
            "SalaryWidget" to R.id.extra_title,
            "OceanWidget" to R.id.extra_title,
            "StickerWidget" to R.id.extra_title)
        private val TITLE_IDS: Map<String, Int> = EDIT_LABEL_IDS
        private val ACTION_BTN_IDS = intArrayOf(
            R.id.cnt_reset, R.id.lot_roll,
            R.id.water_plus, R.id.water_reset,
            R.id.extra_act1, R.id.extra_act2,
            R.id.habit_check, R.id.pomo_toggle, R.id.pomo_reset)
    }
}


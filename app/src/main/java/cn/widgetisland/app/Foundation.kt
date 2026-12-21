package cn.widgetisland.app


import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.PowerManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// 小规格物理放不下完整功能的组件：砍规格选项，xml 拉伸下限同步抬高
// （月历 7 列 6 行只留 4×4、音乐封面三键、表盘盘面、运势四层；
//  抽签/工牌/每日一句/待办 1 格宽排不开）
val BANNED_SPECS = mapOf("calendar" to setOf("1×2", "2×1", "2×2", "4×2"),
    "music" to setOf("1×2", "2×1"), "analog" to setOf("1×2", "2×1"),
    "lottery" to setOf("1×2", "2×1"), "decision" to setOf("1×2"),
    "badge" to setOf("1×2"), "quote" to setOf("1×2"), "todo" to setOf("1×2"))

// ============================================================
// 基础层：实例级设置 / 日期计算 / 开机恢复 / 时钟与天气调度
// ============================================================

/** 当前正在构建/处理事件的桌面组件实例 id（主线程 ThreadLocal）。 */
object WidgetInstance {
    private val local = ThreadLocal<Int>()
    fun current(): Int = local.get() ?: AppWidgetManager.INVALID_APPWIDGET_ID
    fun set(id: Int) {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) local.remove()
        else local.set(id)
    }
    fun clear() = local.remove()
}

/** 在指定组件实例的设置作用域里执行；id 无效时为全局（默认）作用域。 */
fun <T> withWidgetInstance(id: Int, block: () -> T): T {
    val prev = WidgetInstance.current()
    WidgetInstance.set(id)
    try { return block() } finally { WidgetInstance.set(prev) }
}

fun rawPrefs(c: Context): SharedPreferences =
    c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/**
 * 不按实例隔离的全局键：App 自身状态、传感器累计、全局外观/字体等。
 * 其余键在实例作用域内读写为「键@实例id」，读不到时回落全局默认值，
 * 这样每个桌面组件能单独设置（点哪改哪），新添加的组件继承全局默认。
 */
private val GLOBAL_KEYS = setOf(
    "onboarded", "vibe", "appearance", "ui_tab", "favs", "desk_widgets",
    "random_desk_hinted",
    "recent_ids", "theme_accent",
    "palette_on", "palette_base", "palette_c1", "palette_c2",
    "font_family", "quote_favs", "quote_custom",
    "skin_id", "skin_name", "skin_corner",
    "step_day", "step_base", "step_last_total", "step_today",
    "weather_last_attempt", "crash_seen",
    // 跨组件共享同一份数据：待办/喝水/习惯/宠物/发薪/倒数被
    // 下班、月历等多个组件同时读，必须同键同值，
    // 不能各实例一份（改了待办别处还显示旧的，就是这个根源）
    "todos", "water_day", "water_n", "water_goal", "water_ml",
    "pomo_day", "pomo_done_n",
    "habit_name", "habit_last", "habit_streak", "habit_total",
    "pet_name", "pet_hunger", "pet_happy", "pet_exp", "pet_last",
    "pet_species", "pet_outfit", "pet_action", "pet_action_at",
    "pet_task_day", "pet_t_feed", "pet_t_play", "pet_t_pet",
    "pet_claim_day", "pet_claimed",
    "salary_day", "count_title", "count_target")
private val GLOBAL_PREFIXES = listOf("update_", "size_")

private fun isGlobalKey(key: String): Boolean =
    key in GLOBAL_KEYS || GLOBAL_PREFIXES.any { key.startsWith(it) } ||
        key.contains('@')

/**
 * 实例作用域 SharedPreferences 包装。prefs(c) 在组件构建/事件处理时
 * 自动带上当前实例 id；App 界面里（无实例）就是全局默认设置。
 * remove 用墓碑标记，避免删掉实例值后又回落出全局旧值。
 */
class ScopedPrefs(
    private val raw: SharedPreferences,
    private val instanceId: Int
) : SharedPreferences {
    private fun scoped(key: String): String? =
        if (instanceId == AppWidgetManager.INVALID_APPWIDGET_ID ||
            isGlobalKey(key)) null else "$key@$instanceId"
    private fun tombstone(key: String) = "__del_$key@$instanceId"
    private fun deleted(key: String): Boolean =
        scoped(key) != null && raw.getBoolean(tombstone(key), false)

    override fun getAll(): MutableMap<String, *> {
        val out = HashMap<String, Any?>()
        for ((k, v) in raw.all) {
            if (k.startsWith("__del_")) continue
            if (!k.contains('@')) out[k] = v
        }
        if (instanceId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val suffix = "@$instanceId"
            for ((k, v) in raw.all) {
                if (k.endsWith(suffix) && !k.startsWith("__del_"))
                    out[k.removeSuffix(suffix)] = v
            }
            for (k in out.keys.toList()) if (deleted(k)) out.remove(k)
        }
        return out
    }
    override fun getString(key: String, defValue: String?): String? {
        if (deleted(key)) return defValue
        val s = scoped(key)
        return if (s != null && raw.contains(s)) raw.getString(s, defValue)
        else raw.getString(key, defValue)
    }
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        if (deleted(key)) return defValues
        val s = scoped(key)
        return if (s != null && raw.contains(s)) raw.getStringSet(s, defValues)
        else raw.getStringSet(key, defValues)
    }
    override fun getInt(key: String, defValue: Int): Int {
        if (deleted(key)) return defValue
        val s = scoped(key)
        return if (s != null && raw.contains(s)) raw.getInt(s, defValue)
        else raw.getInt(key, defValue)
    }
    override fun getLong(key: String, defValue: Long): Long {
        if (deleted(key)) return defValue
        val s = scoped(key)
        return if (s != null && raw.contains(s)) raw.getLong(s, defValue)
        else raw.getLong(key, defValue)
    }
    override fun getFloat(key: String, defValue: Float): Float {
        if (deleted(key)) return defValue
        val s = scoped(key)
        return if (s != null && raw.contains(s)) raw.getFloat(s, defValue)
        else raw.getFloat(key, defValue)
    }
    override fun getBoolean(key: String, defValue: Boolean): Boolean {
        if (deleted(key)) return defValue
        val s = scoped(key)
        return if (s != null && raw.contains(s)) raw.getBoolean(s, defValue)
        else raw.getBoolean(key, defValue)
    }
    override fun contains(key: String): Boolean {
        if (deleted(key)) return false
        val s = scoped(key)
        return (s != null && raw.contains(s)) || raw.contains(key)
    }
    override fun edit(): SharedPreferences.Editor = ScopedEditor(raw.edit())
    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?) =
        raw.registerOnSharedPreferenceChangeListener(listener)
    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?) =
        raw.unregisterOnSharedPreferenceChangeListener(listener)

    inner class ScopedEditor(
        private val e: SharedPreferences.Editor
    ) : SharedPreferences.Editor {
        private fun put(key: String): String {
            val s = scoped(key)
            if (s != null) e.remove(tombstone(key))
            else if (!isGlobalKey(key)) {
                // 全局编辑（详情页/主题页/我的）要真生效到桌面：
                // 清掉各实例对这个键的单独覆盖，否则改了宠物名/
                // 风格/表盘，桌面上单独设过的组件纹丝不动像没保存。
                // 单独改某个组件走实例作用域，不受影响。
                for (k in raw.all.keys)
                    if (k.startsWith("$key@") ||
                        k.startsWith("__del_$key@")) e.remove(k)
            }
            return s ?: key
        }
        override fun putString(key: String, value: String?) =
            apply { e.putString(put(key), value) }
        override fun putStringSet(key: String, values: MutableSet<String>?) =
            apply { e.putStringSet(put(key), values) }
        override fun putInt(key: String, value: Int) =
            apply { e.putInt(put(key), value) }
        override fun putLong(key: String, value: Long) =
            apply { e.putLong(put(key), value) }
        override fun putFloat(key: String, value: Float) =
            apply { e.putFloat(put(key), value) }
        override fun putBoolean(key: String, value: Boolean) =
            apply { e.putBoolean(put(key), value) }
        override fun remove(key: String): SharedPreferences.Editor = apply {
            val s = scoped(key)
            if (s != null) { e.remove(s); e.putBoolean(tombstone(key), true) }
            else {
                e.remove(key)
                if (!isGlobalKey(key)) for (k in raw.all.keys)
                    if (k.startsWith("$key@") ||
                        k.startsWith("__del_$key@")) e.remove(k)
            }
        }
        override fun clear(): SharedPreferences.Editor = apply { e.clear() }
        override fun commit(): Boolean = e.commit()
        override fun apply() = e.apply()
    }
}

/** 删除某个桌面组件实例的全部单独设置（组件被移除时调用）。 */
fun clearInstancePrefs(c: Context, widgetId: Int) {
    val raw = rawPrefs(c)
    val suffix = "@$widgetId"
    val e = raw.edit()
    for (k in raw.all.keys) if (k.endsWith(suffix)) e.remove(k)
    e.apply()
    // 这个实例专选的背景图文件一并删掉，不留孤儿文件
    try { java.io.File(c.filesDir, "widget_bg/bg_$widgetId.jpg").delete() }
    catch (ex: Throwable) { }
}

// ---------- 日期计算（按自然日，避免少算一天） ----------
fun midnightMillis(millis: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/** 两个日期相差的自然天数（目标日 - 今天），与当前时刻无关。
 *  用四舍五入而非截断：夏令时日只有 23 小时，截断会少算一天。 */
fun calendarDaysUntil(targetMillis: Long): Long =
    kotlin.math.round(
        (midnightMillis(targetMillis) - midnightMillis(System.currentTimeMillis()))
            / 86400000.0).toLong()

fun countdownTarget(c: Context): Long {
    var target = prefs(c).getLong("count_target", 0)
    if (target == 0L) {
        val cal = Calendar.getInstance()
        cal.set(cal.get(Calendar.YEAR) + 1, 0, 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        target = cal.timeInMillis
    }
    return target
}

/** 习惯连续天数：断签（上次打卡不是今天/昨天）显示 0，不再挂着旧天数。 */
fun habitStreak(c: Context): Int {
    val p = prefs(c)
    val last = p.getString("habit_last", "") ?: ""
    if (last.isBlank()) return 0
    val fmt = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
    val today = fmt.format(java.util.Date())
    val yCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterday = fmt.format(yCal.time)
    if (last == today || last == yesterday) return p.getInt("habit_streak", 0)
    // 已断签：把存的天数清零，累计次数保留
    if (p.getInt("habit_streak", 0) != 0)
        p.edit().putInt("habit_streak", 0).apply()
    return 0
}

// ---------- 闹钟调度（低版本兼容） ----------
/**
 * wakeup=true（番茄钟）：RTC_WAKEUP，息屏也准时唤醒提醒。
 * wakeup=false（分钟时钟）：RTC 非唤醒闹钟，息屏不唤醒设备，
 * 设备下次亮屏/唤醒时系统立即投递，TickReceiver 刷新并恢复排程。
 * 无精确闹钟权限时（Android 12+ 默认不授予）降级为 setWindow 非精确
 * 非唤醒闹钟，见 scheduleRtcInexact。
 */
fun scheduleAlarmAt(c: Context, atMillis: Long, pi: PendingIntent,
                    wakeup: Boolean = true) {
    val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    if (!wakeup) {
        // setExact 在 Android 12+ 无 SCHEDULE_EXACT_ALARM 权限会抛
        // SecurityException，必须降级，否则分钟闹钟完全排不上
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            scheduleRtcInexact(c, am, atMillis, pi)
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= 19)
                am.setExact(AlarmManager.RTC, atMillis, pi)
            else am.set(AlarmManager.RTC, atMillis, pi)
        } catch (e: SecurityException) {
            // 权限在检查后被撤销等情况：走同一降级，不要只记日志
            scheduleRtcInexact(c, am, atMillis, pi)
        } catch (e: Throwable) { CrashGuard.log(c, "scheduleAlarmRtc", e) }
        return
    }
    try {
        when {
            Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms() ->
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            Build.VERSION.SDK_INT >= 23 ->
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            Build.VERSION.SDK_INT >= 19 ->
                am.setExact(AlarmManager.RTC_WAKEUP, atMillis, pi)
            else -> am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
    } catch (e: SecurityException) {
        try {
            if (Build.VERSION.SDK_INT >= 23)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            else am.set(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } catch (t: Throwable) { CrashGuard.log(c, "scheduleAlarm", t) }
    } catch (e: Throwable) { CrashGuard.log(c, "scheduleAlarm", e) }
}

/**
 * 分钟时钟无精确闹钟权限时的降级：setWindow(RTC, ...) 不需要
 * SCHEDULE_EXACT_ALARM 权限，且 RTC 保持非唤醒语义（息屏不唤醒）。
 * 窗口取整分后 10 秒：系统按窗口投递时，分钟数最多晚约 11 秒翻，
 * 仍在同一分钟内，可接受。注意 targetSdk 31+ 时小于 10 分钟的窗口
 * 可能被系统拉长到 10 分钟（官方文档口径），但临近触发（本闹钟最多
 * 提前约 1 分钟排）的闹钟系统会尽量照顾小窗口；即便被拉长，投递时
 * 刷新的是当前时刻并恢复下一分钟排程，只是无权限期间可能跳分钟。
 * 相比 set()/setAndAllowWhileIdle 非精确闹钟（Android 12+ 可延迟到
 * 1 小时内），setWindow 的误差界更小，故选它。
 */
private fun scheduleRtcInexact(c: Context, am: AlarmManager,
                               atMillis: Long, pi: PendingIntent) {
    try {
        // setWindow 自 API 19 可用，minSdk 21 恒满足
        am.setWindow(AlarmManager.RTC, atMillis, 10_000L, pi)
    } catch (e: Throwable) { CrashGuard.log(c, "scheduleAlarmRtcWindow", e) }
}

private fun tickIntent(c: Context, action: String, req: Int): PendingIntent =
    PendingIntent.getBroadcast(c, req,
        Intent(c, TickReceiver::class.java).setAction("cn.widgetisland.app.$action"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

// 每分钟闹钟只给真正需要分钟级刷新的组件。表盘（AnalogClock 自行走时，
// 日期文本靠 30 分钟 updatePeriodMillis）和海洋（场景按小时、月相按天，
// 同样靠 30 分钟周期）不在名单内，省每分钟唤醒（见 STABILITY.md §1.3-1）。
private val CLOCK_LIKE = listOf(
    ClockWidget::class.java,
    WorkWidget::class.java,
    // 表盘自绘数字表盘（位图），靠分钟刷新走针
    AnalogWidget::class.java)

fun screenOn(c: Context): Boolean = try {
    (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
} catch (e: Throwable) { true }

/** 主动取消已排的分钟闹钟（删光时钟类组件时调用）。 */
fun cancelClockTick(c: Context) {
    try {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(tickIntent(c, "CLOCK_TICK", 9001))
    } catch (e: Throwable) { CrashGuard.log(c, "cancelClockTick", e) }
}

fun anyPlaced(c: Context, classes: List<Class<*>>): Boolean = try {
    val m = AppWidgetManager.getInstance(c)
    classes.any { m.getAppWidgetIds(ComponentName(c, it)).isNotEmpty() }
} catch (e: Throwable) { false }

/**
 * 每分钟在整分后 1 秒刷新时钟类组件。
 * 自定义字体时时钟是位图（TextClock 被隐藏），没有这个调度时间就不走；
 * 普通字体时也顺带刷新日期/问候/下班倒计时。无相关组件时不排闹钟。
 */
/** 表盘秒针每秒一跳：只在表盘已放置且亮屏时排下一秒非唤醒闹钟，
 *  息屏不唤醒，亮屏解锁由 USER_PRESENT 恢复。 */
fun scheduleAnalogSecondTick(c: Context) {
    val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    if (!anyPlaced(c, listOf(AnalogWidget::class.java)) || !screenOn(c)) {
        try { am.cancel(tickIntent(c, "ANALOG_SECOND", 9003)) }
        catch (e: Throwable) { }
        return
    }
    val now = System.currentTimeMillis()
    val next = (now / 1000L + 1) * 1000L + 60L
    scheduleAlarmAt(c, next, tickIntent(c, "ANALOG_SECOND", 9003),
        wakeup = false)
}

fun scheduleClockTick(c: Context) {
    scheduleAnalogSecondTick(c)
    if (!anyPlaced(c, CLOCK_LIKE)) { cancelClockTick(c); return }
    val now = System.currentTimeMillis()
    val next = (now / 60000L + 1) * 60000L + 1000L
    // 非唤醒闹钟：息屏不唤醒、不耗电；亮屏时逾期闹钟立即投递，
    // TickReceiver 刷新时钟类并恢复每分钟排程（见 wakeup=false 说明）
    scheduleAlarmAt(c, next, tickIntent(c, "CLOCK_TICK", 9001), wakeup = false)
}

/** 天气每小时自动刷新一次（不精确闹钟，省电；无天气组件时不排）。 */
fun scheduleWeatherRefresh(c: Context) {
    val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    if (!anyPlaced(c, listOf(WeatherWidget::class.java))) {
        // 删光天气组件：取消小时唤醒，别每小时刷不存在的组件
        try { am.cancel(tickIntent(c, "WEATHER_REFRESH", 9002)) }
        catch (e: Throwable) { }
        return
    }
    // 已排过就别重置首触发：天气组件每 30 分钟 onUpdate 会把
    // 小时闹钟永远推迟到「再过 1 小时」，等于永不触发
    val existing = PendingIntent.getBroadcast(c, 9002,
        Intent(c, TickReceiver::class.java)
            .setAction("cn.widgetisland.app.WEATHER_REFRESH"),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
    if (existing != null) return
    try {
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + 3600_000L, 3600_000L,
            tickIntent(c, "WEATHER_REFRESH", 9002))
    } catch (e: Throwable) { CrashGuard.log(c, "scheduleWeather", e) }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        CrashGuard.install(c)
        val prev = WidgetInstance.current()
        WidgetInstance.clear()
        try { handle(c, intent) } finally { WidgetInstance.set(prev) }
    }

    private fun handle(c: Context, intent: Intent) {
        when (intent.action) {
            // 亮屏解锁：立即刷新时钟类并恢复分钟排程（息屏期间不唤醒）
            Intent.ACTION_USER_PRESENT, "cn.widgetisland.app.CLOCK_TICK" -> {
                if (intent.action == "cn.widgetisland.app.CLOCK_TICK" &&
                    !screenOn(c)) { scheduleClockTick(c); return }
                CLOCK_LIKE.forEach { cls ->
                    try {
                        val ids = AppWidgetManager.getInstance(c)
                            .getAppWidgetIds(ComponentName(c, cls))
                        if (ids.isNotEmpty()) c.sendBroadcast(Intent(c, cls)
                            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
                    } catch (e: Throwable) { CrashGuard.log(c, "clockTick", e) }
                }
                // 跨午夜时日期类组件（倒数/纪念日/打卡/喝水/运势）一起刷新
                val cal = Calendar.getInstance()
                if (cal.get(Calendar.HOUR_OF_DAY) == 0 &&
                    cal.get(Calendar.MINUTE) == 0) refreshAll(c)
                scheduleClockTick(c)
            }
            "cn.widgetisland.app.ANALOG_SECOND" -> {
                if (screenOn(c)) {
                    try {
                        val ids = AppWidgetManager.getInstance(c)
                            .getAppWidgetIds(ComponentName(c,
                                AnalogWidget::class.java))
                        if (ids.isNotEmpty()) c.sendBroadcast(
                            Intent(c, AnalogWidget::class.java)
                                .setAction(AppWidgetManager
                                    .ACTION_APPWIDGET_UPDATE)
                                .putExtra(AppWidgetManager
                                    .EXTRA_APPWIDGET_IDS, ids))
                    } catch (e: Throwable) {
                        CrashGuard.log(c, "analogSecond", e) }
                }
                scheduleAnalogSecondTick(c)
            }
            "cn.widgetisland.app.WEATHER_REFRESH" -> {
                maybeRefreshWeather(c, AppWidgetManager.INVALID_APPWIDGET_ID, force = true)
                // 各实例单独设了城市的也刷
                try {
                    val ids = AppWidgetManager.getInstance(c).getAppWidgetIds(
                        ComponentName(c, WeatherWidget::class.java))
                    ids.forEach { maybeRefreshWeather(c, it, force = true) }
                } catch (e: Throwable) { CrashGuard.log(c, "weatherTick", e) }
            }
        }
    }
}

/**
 * 开机/改时间/升级后恢复：番茄钟闹钟、时钟调度、天气刷新、全部组件重绘。
 * 闹钟在重启后会被系统清掉，不恢复就会「重启丢闹钟」。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        CrashGuard.install(c)
        WidgetInstance.clear()
        try {
            val ids = AppWidgetManager.getInstance(c).getAppWidgetIds(
                ComponentName(c, PomodoroWidget::class.java))
            ids.forEach { id ->
                withWidgetInstance(id) {
                    val p = prefs(c)
                    if (p.getBoolean("pomo_running", false)) {
                        val end = p.getLong("pomo_end", 0)
                        val remain = end - System.currentTimeMillis()
                        if (remain > 0) pomoScheduleAlarm(c, id, remain)
                        else {
                            p.edit().putBoolean("pomo_running", false)
                                .putLong("pomo_remain", 0).commit()
                            pomoNotifyDone(c, id)
                        }
                    }
                }
            }
        } catch (e: Throwable) { CrashGuard.log(c, "bootPomo", e) }
        scheduleClockTick(c)
        scheduleWeatherRefresh(c)
        maybeRefreshWeather(c, AppWidgetManager.INVALID_APPWIDGET_ID)
        refreshAll(c)
    }
}

// ---------- 天气：真实数据、城市搜索、自动更新（不用假数据） ----------
data class CityResult(val name: String, val region: String,
                      val lat: Double, val lon: Double)

private fun httpGet(url: String): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 8000; conn.readTimeout = 8000
    conn.setRequestProperty("User-Agent", "LanJingIsland-Android")
    if (conn.responseCode !in 200..299)
        throw Exception("网络请求失败")
    return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
}

/** Open-Meteo 地理编码搜索城市（中文名可搜），回调在子线程，调用方切回主线程。 */
fun searchCities(c: Context, query: String, onDone: (List<CityResult>) -> Unit) {
    val app = c.applicationContext
    Thread {
        val out = mutableListOf<CityResult>()
        try {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            val json = JSONObject(httpGet(
                "https://geocoding-api.open-meteo.com/v1/search" +
                    "?name=$q&count=8&language=zh&format=json"))
            val arr = json.optJSONArray("results")
            if (arr != null) for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val region = listOf(
                    o.optString("admin1"), o.optString("country"))
                    .filter { it.isNotBlank() }.distinct().joinToString(" · ")
                out.add(CityResult(o.optString("name"), region,
                    o.getDouble("latitude"), o.getDouble("longitude")))
            }
        } catch (e: Throwable) { CrashGuard.log(app, "searchCities", e) }
        onDone(out)
    }.start()
}

fun weatherDesc(code: Int): String = when (code) {
    0 -> "晴"; 1, 2 -> "多云"; 3 -> "阴"
    45, 48 -> "雾"; in 51..57 -> "毛毛雨"
    in 61..67, in 80..82 -> "雨"; in 71..77, 85, 86 -> "雪"
    in 95..99 -> "雷阵雨"; else -> "天气"
}

/** 天气单飞标记：CAS 原子抢占，避免两线程同时查到 false 都放行。 */
private val weatherFetching = AtomicBoolean(false)

/**
 * 拉取真实天气并写入对应作用域（instanceId 无效=全局默认，
 * 有效=只写这个天气组件自己的城市/数据）。完成后刷新天气组件。
 */
fun fetchWeatherAsync(c: Context, city: String, lat: Double, lon: Double,
                      instanceId: Int,
                      onDone: ((Boolean, String) -> Unit)? = null) {
    if (!weatherFetching.compareAndSet(false, true)) {
        onDone?.invoke(false, "正在获取天气…"); return
    }
    val app = c.applicationContext
    Thread {
        var ok = false; var msg = "天气获取失败，检查网络后重试"
        try {
            val json = JSONObject(httpGet(
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code" +
                    "&daily=temperature_2m_max,temperature_2m_min" +
                    "&timezone=auto"))
            val cur = json.getJSONObject("current")
            val temp = cur.getDouble("temperature_2m")
            val desc = weatherDesc(cur.getInt("weather_code"))
            val daily = json.getJSONObject("daily")
            val max = daily.getJSONArray("temperature_2m_max").getDouble(0)
            val min = daily.getJSONArray("temperature_2m_min").getDouble(0)
            val now = System.currentTimeMillis()
            withWidgetInstance(instanceId) {
                prefs(app).edit()
                    .putString("weather_city", city)
                    .putString("weather_lat", lat.toString())
                    .putString("weather_lon", lon.toString())
                    .putString("weather_temp", temp.toInt().toString())
                    .putString("weather_desc", desc)
                    .putString("weather_detail",
                        "$desc 最高${max.toInt()}° 最低${min.toInt()}°")
                    .putString("weather_updated",
                        SimpleDateFormat("M月d日 HH:mm", Locale.CHINA)
                            .format(java.util.Date(now)))
                    .putLong("weather_updated_ms", now)
                    .commit()
            }
            ok = true; msg = "${city}天气已更新：${temp.toInt()}° $desc"
        } catch (e: Throwable) { CrashGuard.log(app, "fetchWeather", e) }
        finally { weatherFetching.set(false) }
        try { WeatherWidget().push(app) } catch (t: Throwable) { }
        onDone?.invoke(ok, msg)
    }.start()
}

/** 数据超过 1 小时（或 force）且设过城市时自动刷新；15 分钟内不重复试。 */
fun maybeRefreshWeather(c: Context, instanceId: Int, force: Boolean = false) {
    val app = c.applicationContext
    withWidgetInstance(instanceId) {
        val p = prefs(app)
        val city = p.getString("weather_city", "") ?: ""
        val lat = p.getString("weather_lat", "")?.toDoubleOrNull()
        val lon = p.getString("weather_lon", "")?.toDoubleOrNull()
        if (city.isBlank() || lat == null || lon == null) return@withWidgetInstance
        val now = System.currentTimeMillis()
        val updated = p.getLong("weather_updated_ms", 0)
        val lastAttempt = rawPrefs(app).getLong("weather_last_attempt", 0)
        if (!force && now - updated < 3600_000L) return@withWidgetInstance
        if (now - lastAttempt < 15 * 60_000L) return@withWidgetInstance
        rawPrefs(app).edit().putLong("weather_last_attempt", now).apply()
        fetchWeatherAsync(app, city, lat, lon, instanceId)
    }
}

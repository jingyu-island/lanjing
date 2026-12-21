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
// 基础组件：时钟、月历、电量、天气、音乐、待办。
class ClockWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_clock)
        val now = Calendar.getInstance()
        v.setTextViewText(R.id.clock_date,
            SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(now.time))
        val customSub = prefs(c).getString("clock_sub", "") ?: ""
        v.setTextViewText(R.id.clock_sub, customSub.ifBlank {
            when (now.get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早上好，今天也要元气满满"
            in 11..13 -> "中午好，记得吃午饭"
            in 14..18 -> "下午好，来杯茶歇一歇"
            in 19..22 -> "晚上好，辛苦一天啦"
            else -> "夜深了，早点休息"
            } })
        applyFontBitmap(c, v, R.id.clock_time, R.id.clock_time_img,
            SimpleDateFormat("HH:mm", Locale.CHINA).format(now.time), 150f,
            "ClockWidget")
        // 根=打开系统时钟，标题=单独设置
        v.setOnClickPendingIntent(R.id.root, openSystem(c,
            Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), 1))
        return v
    }
}

class CalendarWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_calendar)
        val now = Calendar.getInstance()
        val year = now.get(Calendar.YEAR); val month = now.get(Calendar.MONTH)
        val today = now.get(Calendar.DAY_OF_MONTH)
        v.setTextViewText(R.id.cal_title, "${year}年${month + 1}月")
        // 表头跟周起始走，不再写死一至日错位
        val weekNames = if (prefs(c).getString("cal_week_start", "mon") == "sun")
            listOf("日","一","二","三","四","五","六")
            else listOf("一","二","三","四","五","六","日")
        val wIds = intArrayOf(R.id.cal_w0,R.id.cal_w1,R.id.cal_w2,R.id.cal_w3,
            R.id.cal_w4,R.id.cal_w5,R.id.cal_w6)
        weekNames.forEachIndexed { i, n -> v.setTextViewText(wIds[i], n) }
        v.setTextColor(R.id.cal_title, accent(c))
        val first = Calendar.getInstance().apply { set(year, month, 1) }
        // 周起始可设：周一（默认）/周日，编辑项真生效
        val weekStart = if (prefs(c).getString("cal_week_start", "mon") == "sun")
            Calendar.SUNDAY else Calendar.MONDAY
        var offset = first.get(Calendar.DAY_OF_WEEK) - weekStart
        if (offset < 0) offset += 7
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        val ids = calIds()
        for (i in 0 until 42) {
            val day = i - offset + 1
            if (day in 1..days) {
                v.setTextViewText(ids[i], day.toString())
                if (day == today) {
                    v.setTextColor(ids[i], 0xFFFFFFFF.toInt())
                    v.setInt(ids[i], "setBackgroundResource", R.drawable.today_dot)
                } else {
                    val darkBg = widgetStyle(c) == "dark"
                    val dow = ((weekStart - 1 + i) % 7) + 1
                    v.setTextColor(ids[i], when {
                        dow == Calendar.SATURDAY ||
                            dow == Calendar.SUNDAY -> 0xFFFF9E7A.toInt()
                        darkBg -> 0xFFFFFFFF.toInt()
                        else -> 0xFF2B2118.toInt() })
                    v.setInt(ids[i], "setBackgroundResource", 0)
                }
            } else v.setTextViewText(ids[i], "")
        }
        // 副行：倒数日/发薪日（月历编辑里改的这两项真显示）
        val countTitle = (prefs(c).getString("count_title", "新年")
            ?: "新年").ifBlank { "新年" }
        val daysTo = calendarDaysUntil(countdownTarget(c))
        v.setTextViewText(R.id.cal_sub,
            "距$countTitle " + (if (daysTo > 0) "$daysTo 天"
                else if (daysTo == 0L) "就是今天" else "已过 ${-daysTo} 天") +
            " · 每月 ${prefs(c).getInt("salary_day", 15).coerceIn(1, 31)} 号发薪")
        applyFontBitmap(c, v, R.id.cal_title, R.id.cal_title_img,
            "${year}年${month + 1}月", 52f, "CalendarWidget")
        // 根=打开系统日历，标题=单独设置
        v.setOnClickPendingIntent(R.id.root, openSystem(c,
            Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse("content://com.android.calendar/time")), 2))
        return v
    }
    private fun calIds(): IntArray = intArrayOf(
        R.id.cal_d0, R.id.cal_d1, R.id.cal_d2, R.id.cal_d3, R.id.cal_d4, R.id.cal_d5, R.id.cal_d6,
        R.id.cal_d7, R.id.cal_d8, R.id.cal_d9, R.id.cal_d10, R.id.cal_d11, R.id.cal_d12, R.id.cal_d13,
        R.id.cal_d14, R.id.cal_d15, R.id.cal_d16, R.id.cal_d17, R.id.cal_d18, R.id.cal_d19, R.id.cal_d20,
        R.id.cal_d21, R.id.cal_d22, R.id.cal_d23, R.id.cal_d24, R.id.cal_d25, R.id.cal_d26, R.id.cal_d27,
        R.id.cal_d28, R.id.cal_d29, R.id.cal_d30, R.id.cal_d31, R.id.cal_d32, R.id.cal_d33, R.id.cal_d34,
        R.id.cal_d35, R.id.cal_d36, R.id.cal_d37, R.id.cal_d38, R.id.cal_d39, R.id.cal_d40, R.id.cal_d41)
}

class BatteryWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_battery)
        val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val rawPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val pct = rawPct.coerceIn(0, 100)
        val sticky = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        v.setTextViewText(R.id.bat_pct, if (rawPct < 0) "--%" else "$pct%")
        v.setProgressBar(R.id.bat_bar, 100, pct, false)
        v.setViewVisibility(R.id.bat_state,
            if (prefs(c).getBoolean("bat_show_state", true))
                android.view.View.VISIBLE else android.view.View.GONE)
        v.setTextViewText(R.id.bat_state, when {
            status == BatteryManager.BATTERY_STATUS_FULL -> "已充满"
            status == BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
            rawPct < 0 -> "电量未知"
            pct <= 20 -> "电量低，记得充电"
            else -> "未充电"
        })
        applyFontBitmap(c, v, R.id.bat_pct, R.id.bat_pct_img,
            if (rawPct < 0) "--%" else "$pct%", 130f, "BatteryWidget")
        // 根=系统电池设置，标题=单独设置
        v.setOnClickPendingIntent(R.id.root, openSystem(c,
            Intent(Intent.ACTION_POWER_USAGE_SUMMARY), 3))
        return v
    }
}

class WeatherWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_weather)
        val p = prefs(c)
        val city = p.getString("weather_city", "") ?: ""
        if (city.isNotBlank()) {
            // 过期自动刷新（内部节流，不会循环）
            maybeRefreshWeather(c, WidgetInstance.current())
            val updatedMs = p.getLong("weather_updated_ms", 0)
            val stale = updatedMs > 0 &&
                System.currentTimeMillis() - updatedMs > 3 * 3600_000L
            v.setTextViewText(R.id.wea_city, "$city · " + (p.getString("weather_desc", "") ?: ""))
            val tempC = (p.getString("weather_temp", "--") ?: "--")
                .toIntOrNull()
            val fahrenheit = p.getString("weather_unit", "c") == "f"
            val tempText = if (tempC == null) "--°"
                else if (fahrenheit) "${(tempC * 9 / 5 + 32)}°F"
                else "$tempC°"
            v.setTextViewText(R.id.wea_temp, tempText)
            applyFontBitmap(c, v, R.id.wea_temp, R.id.wea_temp_img,
                tempText, 140f, "WeatherWidget")
            v.setTextViewText(R.id.wea_desc, p.getString("weather_detail", "") ?: "")
            v.setTextViewText(R.id.wea_hours,
                (if (stale) "数据可能过期，正在刷新 · " else "更新于") +
                (p.getString("weather_updated", "") ?: "") + " · 点我换城市")
        } else {
            v.setTextViewText(R.id.wea_city, "还没设置城市")
            v.setTextViewText(R.id.wea_temp, "--°")
            v.setTextViewText(R.id.wea_desc, "点我选城市看天气")
            v.setTextViewText(R.id.wea_hours, "每小时自动更新")
        }
        // 根=直达选城市，标题=单独设置
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "weather", 4))
        return v
    }
}

class MusicWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        val mediaAction = when (intent.action) {
            "cn.widgetisland.app.MUSIC_TOGGLE" -> "toggle"
            "cn.widgetisland.app.MUSIC_NEXT" -> "next"
            "cn.widgetisland.app.MUSIC_PREV" -> "prev"
            else -> return
        }
        // 只控制真实系统播放；没授权/没在播就如实显示
        mediaControl(c, mediaAction)
        push(c)
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_music)
        val np = nowPlaying(c)
        if (np != null) {
            v.setTextViewText(R.id.mus_title, np.title)
            applyFontBitmap(c, v, R.id.mus_title, R.id.mus_title_img, np.title, 52f,
                "MusicWidget")
            v.setTextViewText(R.id.mus_artist,
                (np.artist.ifBlank { np.appPkg }) +
                    if (np.playing) " · 系统播放中" else " · 系统已暂停")
            v.setImageViewResource(R.id.mus_play_icon,
                if (np.playing) R.drawable.ic_music_pause else R.drawable.ic_music_play)
            v.setProgressBar(R.id.mus_bar, 100, np.progressPct.coerceAtLeast(0), false)
        } else {
            v.setTextViewText(R.id.mus_title,
                if (mediaAccessGranted(c)) "暂无播放" else "未开启音乐显示")
            v.setTextViewText(R.id.mus_artist,
                if (mediaAccessGranted(c)) "在音乐 App 里播放后这里显示 · 点这里设置"
                else "点组件去开启通知使用权")
            v.setImageViewResource(R.id.mus_play_icon, R.drawable.ic_music_play)
            v.setProgressBar(R.id.mus_bar, 100, 0, false)
        }
        // 真封面优先，拿不到才用占位图
        val art = np?.art
        if (art != null) v.setImageViewBitmap(R.id.mus_art, art)
        else v.setImageViewResource(R.id.mus_art, R.drawable.photo_4)
        // 根=打开正在播放的 App；没授权先去通知使用权设置；
        // 副题=单独设置，三键仍是播放控制
        v.setOnClickPendingIntent(R.id.root, when {
            np != null && np.appPkg.isNotBlank() ->
                openPackage(c, np.appPkg, 13)
            !mediaAccessGranted(c) -> openSystem(c, Intent(
                "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"), 13)
            else -> openApp(c, 13) })
        v.setOnClickPendingIntent(R.id.mus_play, broadcast(c, MusicWidget::class.java, "MUSIC_TOGGLE", 10))
        v.setOnClickPendingIntent(R.id.mus_next, broadcast(c, MusicWidget::class.java, "MUSIC_NEXT", 11))
        v.setOnClickPendingIntent(R.id.mus_prev, broadcast(c, MusicWidget::class.java, "MUSIC_PREV", 12))
        return v
    }
}

class TodoWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_todo)
        val lines = (prefs(c).getString("todos", "") ?: "")
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        v.setTextViewText(R.id.todo_title,
            "今日待办" + if (lines.isEmpty()) "" else " · ${lines.size} 件")
        v.setTextColor(R.id.todo_title, accent(c))
        v.setTextViewText(R.id.todo_list,
            if (lines.isEmpty()) "点我打开 App 添加"
            else lines.take(6).joinToString("\n") { "$it" })
        applyFontBitmap(c, v, R.id.todo_title, R.id.todo_title_img,
            "今日待办" + if (lines.isEmpty()) "" else " · ${lines.size} 件",
            50f, "TodoWidget")
        // 根=直达改待办，标题=单独设置
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "todo", 5))
        return v
    }
}


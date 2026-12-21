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
// 番茄钟：按实例计时、到时闹钟与通知。
const val POMO_TOTAL = 25 * 60 * 1000L
/** 每个番茄钟实例可单独设时长（分钟）。 */
fun pomoTotal(c: Context): Long =
    prefs(c).getInt("pomo_minutes", 25).coerceIn(1, 180) * 60_000L

/** 番茄钟到时闹钟（按实例区分，重启后由 BootReceiver 恢复）。 */
fun pomoAlarmIntent(c: Context, widgetId: Int): PendingIntent =
    withWidgetInstance(widgetId) {
        broadcast(c, PomodoroWidget::class.java, "POMO_DONE", 20)
    }

fun pomoScheduleAlarm(c: Context, widgetId: Int, delayMs: Long) {
    scheduleAlarmAt(c, System.currentTimeMillis() + delayMs,
        pomoAlarmIntent(c, widgetId))
}

fun pomoCancelAlarm(c: Context, widgetId: Int) {
    (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        .cancel(pomoAlarmIntent(c, widgetId))
    pomoCancelMinuteTick(c, widgetId)
}

/** 分钟位图刷新闹钟：运行中每到整分边界刷一次组件换分钟数，
 *  秒数由系统 Chronometer 自行走，不需要前台服务。 */
fun pomoMinuteTickIntent(c: Context, widgetId: Int): PendingIntent =
    withWidgetInstance(widgetId) {
        broadcast(c, PomodoroWidget::class.java, "POMO_TICK", 24)
    }

fun pomoScheduleMinuteTick(c: Context, widgetId: Int, remainMs: Long) {
    val delay = remainMs % 60_000L
    scheduleAlarmAt(c, System.currentTimeMillis() +
        (if (delay == 0L) 900L else delay + 60L),
        pomoMinuteTickIntent(c, widgetId), wakeup = false)
}

fun pomoCancelMinuteTick(c: Context, widgetId: Int) {
    try { (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        .cancel(pomoMinuteTickIntent(c, widgetId)) } catch (e: Throwable) { }
}

/** 到时震动+通知。低版本兼容：NotificationChannel/VibrationEffect 是 API 26+，
 *  以前无条件调用，API 21-25 上番茄钟一到时就崩。 */
fun pomoNotifyDone(c: Context, widgetId: Int) {
    try {
        @Suppress("DEPRECATION")
        val vib = c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= 26)
            vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
        else @Suppress("DEPRECATION") vib.vibrate(longArrayOf(0, 300, 150, 300), -1)
    } catch (e: Throwable) { }
    try {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(
                "pomo", "番茄钟", NotificationManager.IMPORTANCE_HIGH))
            android.app.Notification.Builder(c, "pomo")
        } else @Suppress("DEPRECATION") android.app.Notification.Builder(c)
        val minutes = withWidgetInstance(widgetId) {
            prefs(c).getInt("pomo_minutes", 25).coerceIn(1, 180) }
        val n = builder
            .setSmallIcon(R.drawable.mascot_silhouette) // 通知小图标靠 alpha 蒙版，剪影版
            .setContentTitle("专注完成！")
            .setContentText("$minutes 分钟到啦，休息一下眼睛吧")
            .setContentIntent(withWidgetInstance(widgetId) { openApp(c, 21) })
            .setColor(0xFF0071E3.toInt()).setAutoCancel(true).build()
        nm.notify(1001 + widgetId.coerceAtLeast(0), n)
    } catch (e: Throwable) { CrashGuard.log(c, "pomoNotify", e) }
}

class PomodoroWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        val p = prefs(c)
        val id = WidgetInstance.current()
        when (intent.action) {
            "cn.widgetisland.app.POMO_TOGGLE" -> {
                if (p.getBoolean("pomo_running", false)) {
                    val remain = p.getLong("pomo_end", 0) - System.currentTimeMillis()
                    // commit 落盘：apply 异步写，刚点完就重启/杀进程会丢状态
                    p.edit().putBoolean("pomo_running", false)
                        .putLong("pomo_remain", remain.coerceAtLeast(0)).commit()
                    pomoCancelAlarm(c, id)
                } else {
                    var remain = p.getLong("pomo_remain", pomoTotal(c))
                    if (remain <= 0) remain = pomoTotal(c)
                    p.edit().putBoolean("pomo_running", true)
                        .putLong("pomo_end", System.currentTimeMillis() + remain).commit()
                    pomoScheduleAlarm(c, id, remain)
                }
            }
            "cn.widgetisland.app.POMO_RESET" -> {
                p.edit().putBoolean("pomo_running", false)
                    .putLong("pomo_remain", pomoTotal(c)).commit()
                pomoCancelAlarm(c, id)
            }
            "cn.widgetisland.app.POMO_TICK" -> {
                // 整分边界：只刷新分钟位图并排下一次，不改计时状态
                if (p.getBoolean("pomo_running", false)) {
                    val remain = (p.getLong("pomo_end", 0) -
                        System.currentTimeMillis()).coerceAtLeast(0)
                    if (remain > 0) pomoScheduleMinuteTick(c, id, remain)
                }
            }
            "cn.widgetisland.app.POMO_DONE" -> {
                // 今日完成个数落盘（鲸鱼宠物番茄指标读它；全局键，
                // 不按番茄实例隔离）。只记数，不改计时/通知行为。
                val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
                    .format(java.util.Date())
                val doneN = if (p.getString("pomo_day", "") == today)
                    p.getInt("pomo_done_n", 0) else 0
                p.edit().putBoolean("pomo_running", false)
                    .putLong("pomo_remain", 0)
                    .putString("pomo_day", today)
                    .putInt("pomo_done_n", doneN + 1).commit()
                pomoNotifyDone(c, id)
                // 番茄指标的鲸鱼宠物立即刷新（清作用域刷全部实例）
                withWidgetInstance(AppWidgetManager.INVALID_APPWIDGET_ID) {
                    PetWidget().push(c) }
            }
            else -> return
        }
        push(c)
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_pomodoro)
        val p = prefs(c)
        val running = p.getBoolean("pomo_running", false)
        val remain = if (running)
            (p.getLong("pomo_end", 0) - System.currentTimeMillis()).coerceAtLeast(0)
        else p.getLong("pomo_remain", pomoTotal(c))
        v.setTextViewText(R.id.pomo_label, when {
            running -> "番茄钟 · 专注中"
            remain == 0L -> "专注完成，休息一下"
            remain < pomoTotal(c) -> "番茄钟 · 已暂停"
            else -> "番茄钟 · ${p.getInt("pomo_minutes", 25).coerceIn(1, 180)} 分钟专注"
        })
        // 分钟走自定义字体位图（没选自定义字体时是普通大字），
        // 秒数走系统 Chronometer 倒计时，运行中不靠刷新、不卡住
        val totalSec = (remain / 1000).toInt()
        val minText = "${totalSec / 60}"
        v.setTextViewText(R.id.pomo_min, minText)
        applyFontBitmap(c, v, R.id.pomo_min, R.id.pomo_min_img,
            minText, 120f, "PomodoroWidget")
        val secMs = remain % 60_000L
        if (Build.VERSION.SDK_INT >= 24) {
            v.setChronometerCountDown(R.id.pomo_time, true)
            // 格式带冒号，%s 为 MM:SS（秒段即 00:SS）；布局里
            // 秒段容器定宽右对齐裁掉前面的 00，只露 :SS 接分钟
            v.setChronometer(R.id.pomo_time,
                SystemClock.elapsedRealtime() + secMs, ":%s",
                running && secMs > 0)
        } else {
            v.setTextViewText(R.id.pomo_time, ":%02d".format(totalSec % 60))
        }
        if (running && remain > 0)
            pomoScheduleMinuteTick(c, WidgetInstance.current(), remain)
        v.setTextViewText(R.id.pomo_toggle, if (running) "⏸ 暂停" else "▶ 开始")
        v.setOnClickPendingIntent(R.id.pomo_toggle,
            broadcast(c, PomodoroWidget::class.java, "POMO_TOGGLE", 22))
        v.setOnClickPendingIntent(R.id.pomo_reset,
            broadcast(c, PomodoroWidget::class.java, "POMO_RESET", 23))
        // 根=开始/暂停（与按钮同），标题=单独设置
        v.setOnClickPendingIntent(R.id.root,
            broadcast(c, PomodoroWidget::class.java, "POMO_TOGGLE", 22))
        return v
    }
}


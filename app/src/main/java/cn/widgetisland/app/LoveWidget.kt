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
// 纪念日组件。
data class LoveInfo(val names: String, val startMillis: Long, val dayN: Long,
                    val years: Int, val daysToAnniv: Long, val annivMillis: Long)

private fun midnight(cal: Calendar): Calendar = (cal.clone() as Calendar).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }

/** 未设置返回 null。dayN 为「在一起第 N 天」（起始日算第 1 天）。 */
fun loveInfo(c: Context): LoveInfo? {
    val p = prefs(c)
    val start = p.getLong("love_start", 0L)
    if (start == 0L) return null
    val names = (p.getString("love_names", "") ?: "").ifBlank { "我们" }
    val startCal = midnight(Calendar.getInstance().apply { timeInMillis = start })
    val today = midnight(Calendar.getInstance())
    val dayN = TimeUnit.MILLISECONDS.toDays(today.timeInMillis - startCal.timeInMillis) + 1
    // 下一个周年：今年的纪念日还没过就用今年，过了用明年；2月29非闰年按2月28
    fun anniv(year: Int): Calendar {
        val m = startCal.get(Calendar.MONTH)
        var d = startCal.get(Calendar.DAY_OF_MONTH)
        if (m == Calendar.FEBRUARY && d == 29 &&
            !java.util.GregorianCalendar().isLeapYear(year)) d = 28
        return midnight(Calendar.getInstance().apply { set(year, m, d) })
    }
    var years = today.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)
    var next = anniv(today.get(Calendar.YEAR))
    if (next.timeInMillis < today.timeInMillis) {
        years += 1; next = anniv(today.get(Calendar.YEAR) + 1)
    }
    if (years < 1) { years = 1; next = anniv(startCal.get(Calendar.YEAR) + 1) }
    val toAnniv = TimeUnit.MILLISECONDS.toDays(next.timeInMillis - today.timeInMillis)
    return LoveInfo(names, startCal.timeInMillis, dayN, years, toAnniv, next.timeInMillis)
}

class LoveWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_love)
        val info = loveInfo(c)
        if (info == null) {
            v.setTextViewText(R.id.love_title,
                "" + (prefs(c).getString("love_title", "恋爱纪念日") ?: "恋爱纪念日"))
            v.setTextViewText(R.id.love_days, "设置日期")
            v.setTextViewText(R.id.love_sub, "点我打开 App，选开始的那天")
        } else {
            v.setTextViewText(R.id.love_title, "${info.names} · 在一起")
            val daysText = if (info.dayN >= 1) "第 ${info.dayN} 天"
                else "还有 ${1 - info.dayN} 天"
            v.setTextViewText(R.id.love_days, daysText)
            applyFontBitmap(c, v, R.id.love_days, R.id.love_days_img, daysText, 120f,
                "LoveWidget")
            // 副文案拆两行：单行拼周年+日期+起于在 2×2 必省略号
            // （真机实测「距1周年还有365天·12月2…」），周年日期与
            // 起始月日重复，只留起于完整日期
            // 窄规格（1 格宽）副文案精简成一行，完整两行必省略号
            val narrow = (prefs(c).getString("widget_size", "") ?: "")
                .startsWith("1×")
            v.setTextViewText(R.id.love_sub, when {
                narrow && info.daysToAnniv == 0L -> "今天周年！"
                narrow -> "周年${info.daysToAnniv}天"
                info.daysToAnniv == 0L -> "今天是${info.years}周年纪念日！\n起于" +
                    SimpleDateFormat("yyyy.M.d", Locale.CHINA).format(info.startMillis)
                else -> "距${info.years}周年还有${info.daysToAnniv}天\n起于" +
                    SimpleDateFormat("yyyy.M.d", Locale.CHINA).format(info.startMillis)
            })
        }
        // 根=直达纪念日编辑，标题=单独设置
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "love", 70))
        return v
    }
}

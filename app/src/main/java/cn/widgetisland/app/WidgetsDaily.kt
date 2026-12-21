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
// 日常组件：表盘、喝水、下班、抽签、运势。
/** 表盘配色：底/数字/指针，桌面位图与预览共用同一套。 */
fun dialColors(dial: String): Triple<Int, Int, Int> = when (dial) {
    "minimal" -> Triple(0xFFFFFFFF.toInt(), 0xFF1D1D1F.toInt(), 0xFF0071E3.toInt())
    "pink" -> Triple(0xFFFFE3EE.toInt(), 0xFF7A1E4F.toInt(), 0xFFE5487C.toInt())
    "dark" -> Triple(0xFF101018.toInt(), 0xFFF5F5F7.toInt(), 0xFF8FE3FF.toInt())
    "sunset" -> Triple(0xFF7A2E12.toInt(), 0xFFFFF3E0.toInt(), 0xFFFFD93D.toInt())
    else -> Triple(0xFF1F2A5A.toInt(), 0xFFFFFFFF.toInt(), 0xFF8FE3FF.toInt()) }

/** 自绘数字表盘位图：1-12 数字代替刻度，时/分针按当前时间。
 *  系统 AnalogClock 的刻度换不了数字，改自绘后靠分钟闹钟走针。 */
fun dialBitmap(dial: String, sizePx: Int = 420): android.graphics.Bitmap {
    val (bg, fg, accentColor) = dialColors(dial)
    val bmp = android.graphics.Bitmap.createBitmap(
        sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = sizePx / 2f; val cy = sizePx / 2f; val r = sizePx * 0.47f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = bg; paint.style = Paint.Style.FILL
    canvas.drawCircle(cx, cy, r, paint)
    paint.color = fg; paint.alpha = 70; paint.style = Paint.Style.STROKE
    paint.strokeWidth = sizePx * 0.012f
    canvas.drawCircle(cx, cy, r * 0.97f, paint)
    // 1-12 数字
    paint.alpha = 255; paint.style = Paint.Style.FILL
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = sizePx * 0.115f
    paint.typeface = android.graphics.Typeface.create(
        "sans-serif", android.graphics.Typeface.BOLD)
    val fm = paint.fontMetrics
    for (n in 1..12) {
        val a = n * Math.PI / 6
        val nx = cx + (r * 0.78f * kotlin.math.sin(a)).toFloat()
        val ny = cy - (r * 0.78f * kotlin.math.cos(a)).toFloat() -
            (fm.ascent + fm.descent) / 2f
        canvas.drawText("$n", nx, ny, paint)
    }
    val now = Calendar.getInstance()
    val min = now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f
    val hour = now.get(Calendar.HOUR) % 12 + min / 60f
    fun hand(angle: Double, len: Float, wdt: Float, color: Int) {
        paint.color = color; paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = sizePx * wdt
        canvas.drawLine(cx, cy,
            cx + (len * kotlin.math.sin(angle)).toFloat(),
            cy - (len * kotlin.math.cos(angle)).toFloat(), paint)
    }
    hand(hour * Math.PI / 6, r * 0.48f, 0.038f, fg)
    hand(min * Math.PI / 30, r * 0.68f, 0.026f, fg)
    // 秒针每秒一跳（整数秒，不做平滑转动），靠每秒刷新走针
    hand(now.get(Calendar.SECOND) * Math.PI / 30, r * 0.84f, 0.014f, accentColor)
    paint.color = accentColor; paint.style = Paint.Style.FILL
    canvas.drawCircle(cx, cy, sizePx * 0.032f, paint)
    return bmp
}

class AnalogWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_analog)
        val dial = prefs(c).getString("dial_style", "ocean") ?: "ocean"
        v.setInt(R.id.root, "setBackgroundResource", when (dial) {
            "minimal" -> R.drawable.bg_dial_minimal
            "pink" -> R.drawable.bg_dial_pink
            "dark" -> R.drawable.bg_dial_dark
            "sunset" -> R.drawable.bg_dial_sunset
            else -> R.drawable.bg_dial_ocean })
        v.setImageViewBitmap(R.id.analog_clock, dialBitmap(dial))
        v.setTextViewText(R.id.analog_label, "表盘 · " + when (dial) {
            "minimal" -> "极简白"; "pink" -> "蜜桃粉"; "dark" -> "星夜黑"
            "sunset" -> "落日橙"; else -> "海洋蓝" } + " · 每秒更新")
        v.setTextViewText(R.id.analog_date,
            SimpleDateFormat("M月d日 EEEE", Locale.CHINA).format(java.util.Date()))
        // 根=打开系统时钟，标题=单独设置（表盘样式在里面换）
        v.setOnClickPendingIntent(R.id.root, openSystem(c,
            Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), 60))
        return v
    }
}

class WaterWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        val p = prefs(c)
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(java.util.Date())
        var n = if (p.getString("water_day", "") == today) p.getInt("water_n", 0) else 0
        when (intent.action) {
            "cn.widgetisland.app.WATER_PLUS" -> n = (n.coerceAtLeast(0) + 1)
                .coerceAtMost(maxOf(12, p.getInt("water_goal", 8).coerceIn(1, 20)))
            "cn.widgetisland.app.WATER_RESET" -> n = 0
            else -> return
        }
        p.edit().putString("water_day", today).putInt("water_n", n).apply(); push(c)
        // 喝水指标的鲸鱼宠物立即刷新（清作用域刷全部实例）
        withWidgetInstance(android.appwidget.AppWidgetManager
            .INVALID_APPWIDGET_ID) { PetWidget().push(c) }
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_water)
        val p = prefs(c)
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(java.util.Date())
        val n = if (p.getString("water_day", "") == today) p.getInt("water_n", 0) else 0
        val goal = prefs(c).getInt("water_goal", 8).coerceIn(1, 20)
        v.setTextViewText(R.id.water_num, "$n / $goal 杯")
        v.setProgressBar(R.id.water_bar, goal, n.coerceAtMost(goal), false)
        val ml = p.getInt("water_ml", 250).coerceIn(50, 1000)
        v.setTextViewText(R.id.water_sub, when {
            n >= goal -> "今天喝够啦 · 约 ${n * ml}ml"
            n >= goal * 2 / 3 -> "快达标了 · 约 ${n * ml}ml"
            n > 0 -> "约 ${n * ml}ml · 少量多次"
            else -> "点 +1 记一杯（${ml}ml）" })
        applyFontBitmap(c, v, R.id.water_num, R.id.water_num_img,
            "$n / $goal 杯", 110f, "WaterWidget")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "water", 63))
        v.setOnClickPendingIntent(R.id.water_plus,
            broadcast(c, WaterWidget::class.java, "WATER_PLUS", 61))
        v.setOnClickPendingIntent(R.id.water_reset,
            broadcast(c, WaterWidget::class.java, "WATER_RESET", 62))
        return v
    }
}

class WorkWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_work)
        val now = Calendar.getInstance()
        val endH = prefs(c).getInt("work_end_hour", 18).coerceIn(0, 23)
        val endM = prefs(c).getInt("work_end_min", 0).coerceIn(0, 59)
        val end = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, endH); set(Calendar.MINUTE, endM)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val dow = now.get(Calendar.DAY_OF_WEEK)
        val weekend = dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
        val diffMin = (end.timeInMillis - now.timeInMillis) / 60000
        v.setTextViewText(R.id.work_big, when {
            weekend -> "周末愉快"
            diffMin > 0 -> "${diffMin / 60}小时${diffMin % 60}分"
            else -> "已下班" })
        v.setTextViewText(R.id.work_sub, when {
            weekend -> "好好休息，充充电"
            diffMin > 0 -> "距 %02d:%02d 下班 · 摸鱼有度".format(endH, endM)
            else -> "辛苦啦，明天见" })
        applyFontBitmap(c, v, R.id.work_big, R.id.work_big_img,
            when { weekend -> "周末愉快"
                diffMin > 0 -> "${diffMin / 60}小时${diffMin % 60}分"
                else -> "已下班" }, 110f, "WorkWidget")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "work", 75))
        return v
    }
}

class DecisionWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action != "cn.widgetisland.app.DECISION_ROLL") return
        val p = prefs(c)
        val now = System.currentTimeMillis()
        // 转动中 / 点击后 3 秒内忽略重复点击
        if (now < p.getLong("dec_spin_until", 0L)) return
        if (now - p.getLong("dec_last_spin", 0L) < 3000L) return
        val state = decisionState(c)
        val catName = state.title; val list = state.options
        if (list.size < 2) return
        val prev = state.resultIdx
        // 先随机确定结果（不连抽同一个），再转盘停到结果格
        var idx = list.indices.random()
        if (list.size > 1) {
            var guard = 0
            while (idx == prev && guard++ < 8) idx = list.indices.random()
            if (idx == prev) idx = (prev + 1) % list.size
        }
        val history = (p.getString("dec_history", "") ?: "")
            .split("\n").filter { it.isNotBlank() }
        val entry = "$catName：${list[idx]}"
        val startAngle = p.getFloat("dec_wheel_angle",
            if (prev in list.indices)
                decisionWheelAngleFor(prev, list.size) else 0f)
        // 终点角：结果格对齐顶部指针，再多转两整圈
        var endAngle = decisionWheelAngleFor(idx, list.size)
        while (endAngle <= startAngle + 360f) endAngle += 360f
        endAngle += 360f
        val id = WidgetInstance.current()
        // 结果先同步落盘：动画帧被启动器限流丢弃、或进程中途
        // 被回收时，后续任何一次刷新都会直接显示最终结果，
        // 不报错、不卡在中间帧（dec_spin_until 过期即恢复）
        p.edit().putInt("dec_idx", idx)
            .putString("dec_options", list.joinToString("\n"))
            .putString("dec_title", catName)
            .putString("dec_result", list[idx])
            .putInt("dec_count", p.getInt("dec_count", 0) + 1)
            .putString("dec_history",
                (listOf(entry) + history).take(5).joinToString("\n"))
            .putLong("dec_last_spin", now)
            .putLong("dec_spin_until", now + SPIN_MS)
            .putFloat("dec_wheel_angle", startAngle)
            .commit()
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            // 无实例 id（异常广播）：不做动画，直接显示结果
            p.edit().putLong("dec_spin_until", 0L)
                .putFloat("dec_wheel_angle", endAngle).apply()
            push(c); return
        }
        push(c) // 首帧：转盘在起始角，文字「转动中…」
        // 沿用鲸鱼宠物 goAsync + 广播做法：不开 Service、
        // 不新增闹钟，线程内渐慢推送 6 帧，总时长约 1.1 秒
        val pending = goAsync()
        Thread {
            try {
                val delays = longArrayOf(90, 110, 140, 180, 240, 320)
                for (frame in delays.indices) {
                    Thread.sleep(delays[frame])
                    val t = (frame + 1).toFloat() / delays.size
                    // easeOutCubic：帧间角度增量渐小，转速渐慢
                    val ease = 1f - (1f - t) * (1f - t) * (1f - t)
                    val angle = startAngle + (endAngle - startAngle) * ease
                    val last = frame == delays.lastIndex
                    withWidgetInstance(id) {
                        prefs(c).edit()
                            .putFloat("dec_wheel_angle", angle)
                            .putLong("dec_spin_until",
                                if (last) 0L else now + SPIN_MS)
                            .apply()
                        // 单帧推送失败（启动器限流等）不中断：
                        // push 内部已吞异常，下一帧/终帧照常推，
                        // 最坏直接显示结果
                        push(c)
                    }
                }
            } catch (e: Throwable) {
                CrashGuard.log(c, "decisionSpin", e)
                // 兜底：清转动标记并推最终结果
                try {
                    withWidgetInstance(id) {
                        prefs(c).edit().putLong("dec_spin_until", 0L)
                            .putFloat("dec_wheel_angle", endAngle).apply()
                        push(c)
                    }
                } catch (e2: Throwable) { }
            } finally {
                try { pending.finish() } catch (e: Throwable) { }
            }
        }.start()
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_decision)
        val p = prefs(c)
        val state = decisionState(c)
        val catName = state.title; val list = state.options
        val idx = state.resultIdx
        val spinning = System.currentTimeMillis() <
            p.getLong("dec_spin_until", 0L)
        val angle = if (idx in list.indices) p.getFloat("dec_wheel_angle",
            decisionWheelAngleFor(idx, list.size)) else 0f
        // 约 200px 彩色转盘位图（不写扇区文字）+ 顶部指针；
        // 配色按实例保存，照片背景走通用 widget_bg 层
        v.setImageViewBitmap(R.id.dec_wheel,
            decisionWheelBitmap(list.size, angle, palette = state.palette))
        v.setTextViewText(R.id.dec_label,
            if (list.size < 2) "决策转盘" else "$catName · ${list.size} 个选项")
        val result = when {
            list.size < 2 -> "先去添加选项"
            spinning -> "转动中…"
            state.result.isNotEmpty() -> state.result
            else -> "点我抽一个" }
        v.setTextViewText(R.id.dec_result, result)
        applyFontBitmap(c, v, R.id.dec_result, R.id.dec_result_img,
            result, 92f, "DecisionWidget")
        v.setContentDescription(R.id.root,
            if (list.size < 2) "决策转盘，选项不足，点击添加选项"
            else "决策转盘，$catName，当前结果$result，点击转动")
        // 选项不足时点击进编辑页添加；够了才转动
        val click = if (list.size < 2)
            openContentEdit(c, "decision", 64)
        else broadcast(c, DecisionWidget::class.java,
            "DECISION_ROLL", 64)
        v.setOnClickPendingIntent(R.id.root, click)
        v.setOnClickPendingIntent(R.id.dec_wheel, click)
        v.setOnClickPendingIntent(R.id.dec_result, click)
        return v
    }
    companion object { private const val SPIN_MS = 1400L }
}

class LotteryWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action != "cn.widgetisland.app.LOTTERY_ROLL") return
        val p = prefs(c)
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
        val today = fmt.format(java.util.Date())
        if (p.getString("lot_day", "") != today) {
            val yesterday = fmt.format(
                java.util.Date(System.currentTimeMillis() - 86400000L))
            val streak = if (p.getString("lot_day", "") == yesterday)
                p.getInt("lot_streak", 0) + 1 else 1
            val idx = FORTUNE_LIST.indices.random()
            val history = (p.getString("lot_history", "") ?: "")
                .split("\n").filter { it.isNotBlank() }
            val entry = "${today.substring(4, 6)}月${today.substring(6)}日 " +
                "${FORTUNE_LIST[idx].emoji} ${FORTUNE_LIST[idx].level}"
            p.edit().putString("lot_day", today)
                .putInt("lot_idx", idx)
                .putInt("lot_streak", streak)
                .putString("lot_history",
                    (listOf(entry) + history).take(7).joinToString("\n"))
                .apply()
        }
        push(c)
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_lottery)
        val p = prefs(c)
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
            .format(java.util.Date())
        val drawn = p.getString("lot_day", "") == today
        val f = FORTUNE_LIST[Math.floorMod(p.getInt("lot_idx", 0),
            FORTUNE_LIST.size)]
        val (color, num) = luckyOfDay(today)
        val streak = p.getInt("lot_streak", 0).coerceAtLeast(
            if (drawn) 1 else 0)
        v.setTextViewText(R.id.lot_label,
            "今日运势" + if (streak > 1) " · 连抽 $streak 天" else "")
        v.setTextViewText(R.id.lot_result,
            if (drawn) "${f.emoji} ${f.level} · ${f.blessing}" else "点我抽签")
        val wish = (p.getString("lot_wish", "") ?: "").trim()
        v.setTextViewText(R.id.lot_sub,
            (if (drawn) "宜${f.good} · 忌${f.bad} · 幸运色$color · 幸运数$num"
            else "每日一签，好运连连") +
            if (wish.isBlank()) "" else " · 心愿：$wish")
        applyFontBitmap(c, v, R.id.lot_result, R.id.lot_result_img,
            if (drawn) "${f.emoji} ${f.level} · ${f.blessing}" else "点我抽签",
            82f, "LotteryWidget")
        v.setOnClickPendingIntent(R.id.lot_roll,
            broadcast(c, LotteryWidget::class.java, "LOTTERY_ROLL", 69))
        v.setOnClickPendingIntent(R.id.root,
            broadcast(c, LotteryWidget::class.java, "LOTTERY_ROLL", 69))
        return v
    }
}

// ---------- 恋爱纪念日 ----------

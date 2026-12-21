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
import android.graphics.Path
import android.graphics.RectF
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
// 生活组件：倒数日、相框、计数器、步数、便签、习惯、每日一句。
class CountdownWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_countdown)
        val title = (prefs(c).getString("count_title", "新年") ?: "新年")
            .ifBlank { "新年" }
        val target = countdownTarget(c)
        // 按自然日算：以前用毫秒差截断，下午看就少一天
        val days = calendarDaysUntil(target)
        v.setTextViewText(R.id.count_title, "距$title")
        v.setTextViewText(R.id.count_days, when {
            days > 0 -> "$days 天"; days == 0L -> "就是今天!"; else -> "已过 ${-days} 天" })
        v.setTextViewText(R.id.count_sub,
            SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(target) +
                " · 把日子过成想要的样子 ")
        applyFontBitmap(c, v, R.id.count_days, R.id.count_days_img,
            when { days > 0 -> "$days 天"; days == 0L -> "就是今天!"
                else -> "已过 ${-days} 天" }, 140f, "CountdownWidget")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "count", 6))
        return v
    }
}

class PhotoWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action == "cn.widgetisland.app.PHOTO_NEXT") {
            val p = prefs(c)
            val photos = customPhotos(c)
            if (photos.isNotEmpty()) {
                // 有自选图时只在自选图之间轮换，不再切回内置图
                val next = (p.getInt("photo_custom_idx", 0) + 1) % photos.size
                p.edit().putInt("photo_custom_idx", next)
                    .putBoolean("photo_custom", true).apply()
            } else {
                p.edit().putInt("photo_idx", (p.getInt("photo_idx", 0) + 1) % 4)
                    .putBoolean("photo_custom", false).apply()
            }
            push(c)
        }
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_photo)
        val p = prefs(c)
        val photos = customPhotos(c)
        // 相框选「毛玻璃」：照片真模糊做框，清晰图内嵌，
        // 不再只是说明文字换个名字
        val frosted = p.getString("photo_style", "normal") == "frosted"
        val (wDp, hDp) = widgetSizeDp(c, WidgetInstance.current())
        val cornerDp = widgetCornerDp(c, wDp, hDp)
        fun frame(bmp: Bitmap): Bitmap {
            if (frosted) return frostedFrameBitmap(bmp,
                kotlin.math.round(cornerDp).toInt(), wDp, hDp)
            // 与预览同一外框：按占格宽高比裁切、圆角/边框按短边
            // 比例，模板白边/黑边画在框内。旧版布局 padding 10dp
            // 垫浅白底 + 照片方角，桌面多一圈白框、预览没有。
            return try {
                val style = p.getString("photo_style", "normal") ?: "normal"
                val pxPerDp = minOf(3f, 720f / maxOf(wDp, hDp))
                    .coerceAtLeast(1f)
                val w = (wDp * pxPerDp).toInt().coerceAtLeast(80)
                val h = (hDp * pxPerDp).toInt().coerceAtLeast(80)
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val cv = Canvas(out)
                val radius = cornerDp * pxPerDp
                val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
                cv.clipPath(Path().apply {
                    addRoundRect(rect, radius, radius, Path.Direction.CW) })
                val scaleF = widgetFrameScale(wDp, hDp)
                val pad = when (style) {
                    "polaroid" -> 10f * scaleF * pxPerDp
                    "film", "stack", "flip" -> 7f * scaleF * pxPerDp
                    else -> 0f }
                val bottom = if (style == "polaroid")
                    34f * scaleF * pxPerDp else pad
                if (style != "normal") cv.drawColor(when (style) {
                    "film" -> 0xFF111111.toInt()
                    "stack" -> 0xFFE8E4DA.toInt()
                    else -> 0xFFFFFFFF.toInt() })
                if (style == "stack") {
                    val shadow = Paint().apply { color = 0xFFCFC8B8.toInt() }
                    cv.drawRect(pad * 0.4f, pad * 1.6f,
                        w - pad * 0.4f, h - pad * 0.4f, shadow) }
                val dst = RectF(pad, pad, w - pad, h - bottom)
                val sc = maxOf(dst.width() / bmp.width,
                    dst.height() / bmp.height)
                val dw = bmp.width * sc; val dh = bmp.height * sc
                val srcRect = RectF(
                    dst.centerX() - dw / 2f, dst.centerY() - dh / 2f,
                    dst.centerX() + dw / 2f, dst.centerY() + dh / 2f)
                cv.save(); cv.clipRect(dst)
                if (style == "flip") cv.rotate(-2.5f, w / 2f, h / 2f)
                cv.drawBitmap(bmp, null, srcRect, null)
                cv.restore()
                if (style == "film") {
                    val hole = Paint().apply { color = 0xFFFFFFFF.toInt() }
                    val step = w / 8f
                    for (i in 0 until 8) {
                        cv.drawRect(step * i + step * 0.3f, pad * 0.25f,
                            step * i + step * 0.7f, pad * 0.75f, hole)
                        cv.drawRect(step * i + step * 0.3f,
                            h - pad * 0.75f,
                            step * i + step * 0.7f, h - pad * 0.25f, hole) } }
                drawWidgetSheen(cv, w, h, pxPerDp, wDp, hDp)
                val borderPx = (widgetBorderDp(wDp, hDp) * pxPerDp)
                    .coerceAtLeast(1f)
                cv.drawRoundRect(RectF(borderPx / 2f, borderPx / 2f,
                    w - borderPx / 2f, h - borderPx / 2f), radius, radius,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.style = Paint.Style.STROKE; strokeWidth = borderPx
                        color = 0x40FFFFFF.toInt() })
                out
            } catch (e: Throwable) { bmp } }
        var shown = false
        if (useMatted(c)) {
            val bmp = decodeSampled(mattedFile(c), 800)
            if (bmp != null) {
                v.setImageViewBitmap(R.id.photo_img, frame(bmp))
                v.setTextViewText(R.id.photo_cap,
                    (if (frosted) "毛玻璃 · " else "") + "抠图贴纸")
                shown = true
            }
        }
        if (!shown && photos.isNotEmpty()) {
            val start = ((p.getInt("photo_custom_idx", 0) % photos.size) +
                photos.size) % photos.size
            // 当前图损坏时顺延试下一张，全部失败才回落内置图
            for (k in photos.indices) {
                val idx = (start + k) % photos.size
                val bmp = decodeSampled(photos[idx], 800)
                if (bmp != null) {
                    v.setImageViewBitmap(R.id.photo_img,
                        frame(applyPhotoFilter(c, bmp)))
                    v.setTextViewText(R.id.photo_cap,
                        "${photoStyleName(c)} · 我的照片 ${idx + 1}/${photos.size}")
                    shown = true
                    break
                }
            }
        }
        if (!shown) {
            val idx = ((p.getInt("photo_idx", 0) % 4) + 4) % 4
            val resId = intArrayOf(R.drawable.photo_1, R.drawable.photo_2,
                R.drawable.photo_3, R.drawable.photo_4)[idx]
            val bmp = try {
                BitmapFactory.decodeResource(c.resources, resId,
                    BitmapFactory.Options().apply { inSampleSize = 2 })
            } catch (e: Throwable) { null }
            if (bmp != null) v.setImageViewBitmap(R.id.photo_img, frame(bmp))
            else v.setImageViewResource(R.id.photo_img, resId)
            v.setTextViewText(R.id.photo_cap,
                (if (frosted) "毛玻璃 · " else "") +
                arrayOf("落日海岸", "深海蓝", "森野", "紫霞")[idx])
        }
        v.setOnClickPendingIntent(R.id.root,
            broadcast(c, PhotoWidget::class.java, "PHOTO_NEXT", 30))
        return v
    }
    /** 按最大边长采样解码，避免竖长图全尺寸进 RemoteViews 撑爆内存/Binder。 */
    private fun decodeSampled(f: File, maxDim: Int): android.graphics.Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxDim ||
                bounds.outHeight / (sample * 2) >= maxDim) sample *= 2
            BitmapFactory.decodeFile(f.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) { null } catch (e: OutOfMemoryError) { null }
    }
}

fun applyPhotoFilter(c: Context, bmp: Bitmap): Bitmap {
    return try {
        when (prefs(c).getString("photo_filter", "none")) {
            "gray", "sepia", "warm" -> {
                val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                val cm = ColorMatrix()
                when (prefs(c).getString("photo_filter", "none")) {
                    "gray" -> cm.setSaturation(0f)
                    "sepia" -> cm.set(floatArrayOf(
                        0.393f,0.769f,0.189f,0f,0f, 0.349f,0.686f,0.168f,0f,0f,
                        0.272f,0.534f,0.131f,0f,0f, 0f,0f,0f,1f,0f))
                    else -> { cm.setSaturation(1.25f) }
                }
                Canvas(out).drawBitmap(bmp, 0f, 0f,
                    Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
                out
            }
            "pixel" -> {
                val small = Bitmap.createScaledBitmap(bmp,
                    (bmp.width / 24).coerceAtLeast(8), (bmp.height / 24).coerceAtLeast(8), false)
                Bitmap.createScaledBitmap(small, bmp.width, bmp.height, false)
            }
            else -> bmp
        }
    } catch (e: Throwable) { bmp }
}
fun photoStyleName(c: Context): String = when (prefs(c).getString("photo_style", "normal")) {
    "polaroid" -> "拍立得"; "film" -> "胶片"; "stack" -> "堆叠"
    "frosted" -> "毛玻璃"; "flip" -> "翻页"; else -> "普通" }

class CounterWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        val p = prefs(c); var n = p.getInt("counter", 0)
        when (intent.action) {
            "cn.widgetisland.app.COUNT_PLUS" ->
                n += p.getInt("counter_step", 1).coerceIn(1, 100)
            "cn.widgetisland.app.COUNT_MINUS" ->
                n = (n - p.getInt("counter_step", 1).coerceIn(1, 100))
                    .coerceAtLeast(0)
            "cn.widgetisland.app.COUNT_RESET" -> n = 0
            else -> return
        }
        p.edit().putInt("counter", n).apply(); push(c)
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_counter)
        v.setTextViewText(R.id.cnt_label,
            prefs(c).getString("counter_label", "计数器") ?: "计数器")
        v.setTextViewText(R.id.cnt_num, prefs(c).getInt("counter", 0).toString())
        v.setOnClickPendingIntent(R.id.cnt_plus,
            broadcast(c, CounterWidget::class.java, "COUNT_PLUS", 40))
        v.setOnClickPendingIntent(R.id.cnt_minus,
            broadcast(c, CounterWidget::class.java, "COUNT_MINUS", 41))
        v.setOnClickPendingIntent(R.id.cnt_reset,
            broadcast(c, CounterWidget::class.java, "COUNT_RESET", 42))
        applyFontBitmap(c, v, R.id.cnt_num, R.id.cnt_num_img,
            prefs(c).getInt("counter", 0).toString(), 150f, "CounterWidget")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "counter", 43))
        return v
    }
}

class StepsWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_steps)
        val goal = prefs(c).getInt("step_goal", 10000).coerceIn(1000, 50000)
        val steps = todaySteps(c)
        // 有权限时异步读一次传感器，读到后自动刷新本组件
        if (stepsPermissionGranted(c) && stepsSensorAvailable(c)) readStepsOnce(c)
        if (steps >= 0) {
            val km = steps * 0.00075
            v.setTextViewText(R.id.step_label, "今日步数")
            v.setTextViewText(R.id.step_num, "%,d".format(steps))
            applyFontBitmap(c, v, R.id.step_num, R.id.step_num_img,
                "%,d".format(steps), 120f, "StepsWidget")
            v.setProgressBar(R.id.step_bar, goal, steps.coerceAtMost(goal), false)
            v.setTextViewText(R.id.step_sub,
                "目标 %,d 步\n%.1f 公里 · %d 千卡".format(
                    goal, km, (steps * 0.04).toInt()))
        } else {
            v.setTextViewText(R.id.step_label,
                if (!stepsSensorAvailable(c)) "今日步数" else "今日步数（未授权）")
            v.setTextViewText(R.id.step_num,
                if (!stepsSensorAvailable(c)) "此设备不支持计步" else "--")
            v.setProgressBar(R.id.step_bar, goal, 0, false)
            v.setTextViewText(R.id.step_sub,
                if (!stepsSensorAvailable(c)) "此设备不支持计步"
                else "点我打开 App 授权步数，显示今日步数")
        }
        // 根=直达步数设置（未授权时在里面授权），标题=单独设置
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "steps", 7))
        return v
    }
}

class NoteWidget : BaseWidget() {
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_note)
        val note = prefs(c).getString("note", "") ?: ""
        val text = if (note.isBlank()) "在 App 里写下想记住的事…" else note
        v.setTextViewText(R.id.note_text, text)
        v.setTextViewTextSize(R.id.note_text,
            android.util.TypedValue.COMPLEX_UNIT_SP,
            prefs(c).getInt("note_size", 17).coerceIn(13, 24).toFloat())
        v.setInt(R.id.note_text, "setGravity",
            when (prefs(c).getString("note_align", "left")) {
                "center" -> android.view.Gravity.CENTER_HORIZONTAL
                "right" -> android.view.Gravity.END
                else -> android.view.Gravity.START })
        // 便签大字走字体位图（单行首行），多行仍用原 TextView 保完整
        if (!text.contains("\n")) applyFontBitmap(c, v, R.id.note_text,
            R.id.note_text_img, text, 56f, "NoteWidget")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "note", 8))
        return v
    }
}

class HabitWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action != "cn.widgetisland.app.HABIT_CHECK") return
        val p = prefs(c)
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(java.util.Date())
        if (p.getString("habit_last", "") == today) { push(c); return }
        val cal = Calendar.getInstance(); cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(cal.time)
        val streak = if (p.getString("habit_last", "") == yesterday)
            p.getInt("habit_streak", 0) + 1 else 1
        p.edit().putString("habit_last", today).putInt("habit_streak", streak)
            .putInt("habit_total", p.getInt("habit_total", 0) + 1).commit()
        push(c)
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_habit)
        val p = prefs(c)
        val name = (p.getString("habit_name", "早起一杯水") ?: "早起一杯水")
            .ifBlank { "早起一杯水" }
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(java.util.Date())
        val done = p.getString("habit_last", "") == today
        v.setTextViewText(R.id.habit_title, "$name")
        v.setTextViewText(R.id.habit_streak, "连续 ${habitStreak(c)} 天")
        v.setTextViewText(R.id.habit_sub,
            "累计 ${p.getInt("habit_total", 0)} 次 · " + if (done) "今天已完成" else "今天未打卡")
        v.setTextViewText(R.id.habit_check, if (done) "已打卡" else "今日打卡")
        v.setOnClickPendingIntent(R.id.habit_check,
            broadcast(c, HabitWidget::class.java, "HABIT_CHECK", 50))
        applyFontBitmap(c, v, R.id.habit_streak, R.id.habit_streak_img,
            "连续 ${habitStreak(c)} 天", 100f, "HabitWidget")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "habit", 52))
        return v
    }
}

class QuoteWidget : BaseWidget() {
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action == "cn.widgetisland.app.QUOTE_NEXT") {
            val p = prefs(c)
            p.edit().putInt("quote_idx", p.getInt("quote_idx", 0) + 1).apply()
            push(c)
        }
    }
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_quote)
        val cat = prefs(c).getString("quote_cat", "all") ?: "all"
        val q = currentQuote(c)
        v.setTextViewText(R.id.quote_label, "每日一句 · ${quoteCatName(cat)}")
        if (q == null) {
            v.setTextViewText(R.id.quote_text,
                if (cat == "fav") "还没收藏一句" else "还没写下自己的句子")
            v.setTextViewText(R.id.quote_from, "点标题进 App 添加")
        } else {
            v.setTextViewText(R.id.quote_text, "「${q.first}」")
            applyFontBitmap(c, v, R.id.quote_text, R.id.quote_text_img,
                "「${q.first}」", 58f, "QuoteWidget")
            val fav = q.first in
                (prefs(c).getStringSet("quote_favs", emptySet()) ?: emptySet())
            v.setTextViewText(R.id.quote_from,
                "— ${q.second}" + (if (fav) " · 已收藏" else "") + " · 点我换一句")
        }
        v.setOnClickPendingIntent(R.id.root,
            broadcast(c, QuoteWidget::class.java, "QUOTE_NEXT", 51))
        return v
    }
}

// ---------- 更多组件 ----------

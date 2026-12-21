package cn.widgetisland.app

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

// 原创补齐：工牌等（鲸鱼宠物在 WhalePet.kt）。
// 尺寸在各功能组件里选规格（见详情/配置页）。
// 全部共用 widget_extra 布局，内容由 prefs 驱动，可在 App「组件设置」里改。

abstract class ExtraWidget : BaseWidget() {
    abstract fun bgRes(): Int
    abstract fun fill(c: Context, v: RemoteViews)
    override fun build(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_extra)
        v.setInt(R.id.root, "setBackgroundResource", bgRes())
        v.setViewVisibility(R.id.extra_act1, View.GONE)
        v.setViewVisibility(R.id.extra_act2, View.GONE)
        fill(c, v)
        return v
    }
    fun act(c: Context, v: RemoteViews, id: Int, text: String, action: String, req: Int) {
        v.setViewVisibility(id, View.VISIBLE)
        v.setTextViewText(id, text)
        v.setOnClickPendingIntent(id, broadcast(c, javaClass, action, req))
    }
    fun rootAct(c: Context, v: RemoteViews, action: String, req: Int) {
        // 根+内容层+大字+副题+吉祥物全绑同一动作：子层盖住根布局时
        // 点哪都触发（海洋点换场景没反应就是子层抢了点击）；
        // 标题单独绑设置（BaseWidget.attachEditLabel 后覆盖）
        val pi = broadcast(c, javaClass, action, req)
        v.setOnClickPendingIntent(R.id.root, pi)
        v.setOnClickPendingIntent(R.id.content_pad, pi)
        v.setOnClickPendingIntent(R.id.extra_big, pi)
        v.setOnClickPendingIntent(R.id.extra_sub, pi)
        v.setOnClickPendingIntent(R.id.extra_img, pi)
    }
    /** 大字统一入口：设文字 + 字体位图（extra 之前全漏了字体）。 */
    fun big(c: Context, v: RemoteViews, text: String,
            sizePx: Float = 92f, fam: String? = null) {
        v.setTextViewText(R.id.extra_big, text)
        applyFontBitmap(c, v, R.id.extra_big, R.id.extra_big_img, text,
            sizePx, javaClass.simpleName, fam)
    }
}

fun batteryPct(c: Context): Int {
    val bm = c.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
}

/** 实验性读耳机电量：公开 API 没有，靠反射 BluetoothDevice
 *  隐藏方法，部分耳机/机型支持；读不到返回 -1，界面隐藏该项。 */
fun earphoneBatteryPct(c: Context, earName: String?): Int {
    return try {
        if (android.os.Build.VERSION.SDK_INT >= 31 &&
            c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) -1
        else {
            val bm = c.getSystemService(Context.BLUETOOTH_SERVICE)
                as? android.bluetooth.BluetoothManager
            val adapter = bm?.adapter ?: return -1
            @Suppress("MissingPermission")
            val devices = adapter.bondedDevices ?: return -1
            var best = -1
            for (d in devices) {
                try {
                    // 只认名字对得上的已配对设备，别把手表/另一副
                    // 耳机的电量标到这副耳机名下
                    @Suppress("MissingPermission")
                    val name = try { d.name } catch (e: Throwable) { null }
                    if (earName.isNullOrBlank() || name.isNullOrBlank() ||
                        !(name.contains(earName) || earName.contains(name)))
                        continue
                    val m = d.javaClass.getMethod("getBatteryLevel")
                    val lvl = (m.invoke(d) as? Int) ?: -1
                    if (lvl in 0..100) { best = lvl; break }
                } catch (e: Throwable) { }
            }
            best
        }
    } catch (e: Throwable) { -1 }
}

class EarphoneWidget : ExtraWidget() {
    override fun bgRes() = R.drawable.bg_earphone
    override fun fill(c: Context, v: RemoteViews) {
        var earName: String? = null
        try {
            // getDevices 是 API 23+，低版本走 isWiredHeadsetOn/isBluetoothA2dpOn
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val dev = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == 26 /* TYPE_BLE_HEADSET, API 31 */ ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                earName = dev?.productName?.toString()?.ifBlank { null }
            } else {
                @Suppress("DEPRECATION")
                val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                @Suppress("DEPRECATION")
                if (am.isWiredHeadsetOn || am.isBluetoothA2dpOn) earName = "耳机"
            }
        } catch (e: Throwable) { CrashGuard.log(c, "earphone", e) }
        val btGranted = android.os.Build.VERSION.SDK_INT < 31 ||
            c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        v.setTextViewText(R.id.extra_title, "耳机岛")
        big(c, v, if (earName != null) "已连接" else "未连接")
        val earBatt = if (earName != null) earphoneBatteryPct(c, earName) else -1
        v.setTextViewText(R.id.extra_sub, when {
            !btGranted -> "未授权蓝牙，点我去蓝牙设置 · 手机电量 ${batteryPct(c)}%"
            earName != null && earBatt >= 0 ->
                "$earName · 耳机电量 $earBatt%（实验性） · 手机电量 ${batteryPct(c)}%"
            earName != null -> "$earName · 手机电量 ${batteryPct(c)}%"
            else -> "未连接 · 点我去蓝牙设置 · 手机电量 ${batteryPct(c)}%" })
        // 根=已添加的蓝牙设备页，标题=单独设置
        val btPi = openSystem(c,
            Intent("android.settings.BLUETOOTH_SETTINGS"), 91)
        v.setOnClickPendingIntent(R.id.root, btPi)
        v.setOnClickPendingIntent(R.id.content_pad, btPi)
        v.setOnClickPendingIntent(R.id.extra_big, btPi)
        v.setOnClickPendingIntent(R.id.extra_sub, btPi)
    }
}

class BadgeWidget : ExtraWidget() {
    override fun bgRes() = R.drawable.bg_badge
    override fun handleReceive(c: Context, intent: Intent) {
        val p = prefs(c)
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
            .format(java.util.Date())
        when (intent.action) {
            "cn.widgetisland.app.BADGE_CLOCK" -> {
                val clockedIn = p.getString("badge_clock_day", "") == today &&
                    p.getLong("badge_clock_in", 0L) > 0L &&
                    p.getLong("badge_clock_out", 0L) == 0L
                if (clockedIn) {
                    p.edit().putLong("badge_clock_out",
                        System.currentTimeMillis())
                        .putString("badge_status", "已下班").apply()
                } else {
                    p.edit().putString("badge_clock_day", today)
                        .putLong("badge_clock_in", System.currentTimeMillis())
                        .putLong("badge_clock_out", 0L)
                        .putString("badge_status", "在岗").apply()
                }
                push(c)
            }
            "cn.widgetisland.app.BADGE_STATUS" -> {
                val cur = p.getString("badge_status", "在岗") ?: "在岗"
                val next = BADGE_STATUSES[
                    (BADGE_STATUSES.indexOf(cur) + 1).mod(BADGE_STATUSES.size)]
                p.edit().putString("badge_status", next).apply()
                push(c)
            }
        }
    }
    override fun fill(c: Context, v: RemoteViews) {
        val p = prefs(c)
        val photos = customPhotos(c)
        if (photos.isNotEmpty()) {
            decodeSampled(photos[0])?.let {
                v.setImageViewBitmap(R.id.extra_img, it) }
        }
        val dept = p.getString("badge_dept", "") ?: ""
        val company = (p.getString("badge_company", "蓝鲸小岛") ?: "蓝鲸小岛")
            .ifBlank { "蓝鲸小岛" }
        v.setTextViewText(R.id.extra_title, "工牌 · $company" +
            if (dept.isBlank()) "" else " · $dept")
        big(c, v, (p.getString("badge_name", "蓝鲸") ?: "蓝鲸").ifBlank { "蓝鲸" })
        val today = SimpleDateFormat("yyyyMMdd", Locale.CHINA)
            .format(java.util.Date())
        val inMs = if (p.getString("badge_clock_day", "") == today)
            p.getLong("badge_clock_in", 0L) else 0L
        val outMs = if (p.getString("badge_clock_day", "") == today)
            p.getLong("badge_clock_out", 0L) else 0L
        val fmt = SimpleDateFormat("HH:mm", Locale.CHINA)
        val clockText = when {
            outMs > 0L -> "${fmt.format(inMs)}-${fmt.format(outMs)} 已打卡"
            inMs > 0L -> "${fmt.format(inMs)} 已打卡"
            else -> "今天还没打卡"
        }
        v.setTextViewText(R.id.extra_sub,
            (p.getString("badge_title", "桌面岛主") ?: "") + " · " +
            (p.getString("badge_no", "NO.001") ?: "") + " · " + clockText)
        act(c, v, R.id.extra_act1,
            if (inMs > 0L && outMs == 0L) "下班打卡" else "上班打卡",
            "BADGE_CLOCK", 102)
        act(c, v, R.id.extra_act2,
            "状态：" + (p.getString("badge_status", "在岗") ?: "在岗"),
            "BADGE_STATUS", 103)
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "badge", 94))
    }
}

class SalaryWidget : ExtraWidget() {
    override fun bgRes() = R.drawable.bg_salary
    override fun fill(c: Context, v: RemoteViews) {
        val day = prefs(c).getInt("salary_day", 15).coerceIn(1, 31)
        val now = Calendar.getInstance()
        fun salaryDate(year: Int, month: Int): Calendar {
            val cal = Calendar.getInstance()
            val maxDay = cal.apply { set(year, month, 1) }
                .getActualMaximum(Calendar.DAY_OF_MONTH)
            return Calendar.getInstance().apply {
                set(year, month, minOf(day, maxDay), 0, 0, 0)
                set(Calendar.MILLISECOND, 0) }
        }
        var target = salaryDate(now.get(Calendar.YEAR), now.get(Calendar.MONTH))
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        if (target.timeInMillis < today.timeInMillis) {
            val next = (now.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
            target = salaryDate(next.get(Calendar.YEAR), next.get(Calendar.MONTH))
        }
        val days = TimeUnit.MILLISECONDS.toDays(target.timeInMillis - today.timeInMillis)
        v.setTextViewText(R.id.extra_title, "发薪倒数 · 每月 $day 号")
        big(c, v, if (days == 0L) "今天发薪!" else "$days 天")
        v.setTextViewText(R.id.extra_sub,
            SimpleDateFormat("M月d日", Locale.CHINA).format(target.time) + " · 钱包在路上")
        v.setOnClickPendingIntent(R.id.root,
            openContentEdit(c, "salary", 96))
    }
}

class OceanWidget : ExtraWidget() {
    override fun bgRes() = R.drawable.bg_ocean
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action != "cn.widgetisland.app.OCEAN_NEXT") return
        val p = prefs(c)
        // 跟随时间时点按切回手动，从当前场景往后换
        val cur = oceanSceneIndex(c)
        p.edit().putBoolean("ocean_auto", false)
            .putInt("ocean_idx", 100 + cur + 1).apply(); push(c)
    }
    override fun fill(c: Context, v: RemoteViews) {
        val idx = oceanSceneIndex(c)
        val scene = OCEAN_SCENES[idx]
        val auto = prefs(c).getBoolean("ocean_auto", false)
        val (moonName, illum) = moonPhase()
        // 换场景换背景色由 applyStyle 按占格生成（圆角/边框
        // 与预览一致），这里不再先垫一层 480×360 方角位图
        v.setTextViewText(R.id.extra_title,
            (if (auto) "海洋 · 跟随时间" else "海洋 · 点我换场景") +
            " ${idx + 1}/${OCEAN_SCENES.size}")
        big(c, v, "${scene.emoji} ${scene.name}")
        v.setTextViewText(R.id.extra_sub,
            "${scene.tip}\n$moonName $illum%")
        rootAct(c, v, "OCEAN_NEXT", 97)
    }
}

class StickerWidget : ExtraWidget() {
    override fun bgRes() = R.drawable.bg_sticker
    override fun handleReceive(c: Context, intent: Intent) {
        if (intent.action != "cn.widgetisland.app.STICKER_NEXT") return
        val p = prefs(c)
        p.edit().putInt("sticker_idx", p.getInt("sticker_idx", 0) + 1).apply(); push(c)
    }
    override fun fill(c: Context, v: RemoteViews) {
        val p = prefs(c)
        val custom = p.getString("sticker_custom", "") ?: ""
        val pack = stickerPack(c)
        val idx = Math.floorMod(p.getInt("sticker_idx", 0), pack.third.size)
        v.setTextViewText(R.id.extra_title, "贴纸 · ${pack.second}")
        big(c, v, custom.ifBlank { pack.third[idx].first })
        v.setTextViewText(R.id.extra_sub,
            if (custom.isNotBlank()) "我的贴纸\n在 App 里改字"
            else "${pack.third[idx].second} · ${idx + 1}/${pack.third.size}\n点我换")
        rootAct(c, v, "STICKER_NEXT", 100)
    }
}

/** 采样解码自选图（最大边 512），全尺寸 decodeFile 是组件进程 OOM 隐患。 */
fun decodeSampled(file: java.io.File, maxEdge: Int = 512): android.graphics.Bitmap? = try {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0) null else {
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxEdge ||
            bounds.outHeight / (sample * 2) >= maxEdge) sample *= 2
        android.graphics.BitmapFactory.decodeFile(file.absolutePath,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }
} catch (e: Throwable) { null }

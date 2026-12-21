package cn.widgetisland.app

import android.app.AlarmManager
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// 诊断体检：只读取版本、设备、桌面组件和权限状态，方便用户复制后反馈问题。
// 不读取或复制照片、待办、便签等个人内容，也不包含更新地址和完整出错堆栈。

private data class DiagnosticRow(
    val section: String,
    val name: String,
    val value: String,
    val note: String? = null
)

private fun grantedText(granted: Boolean): String =
    if (granted) "已开启" else "未开启"

private fun permissionGranted(ctx: Context, permission: String): Boolean =
    ctx.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun cleanDevicePart(value: String?): String =
    value.orEmpty().trim().replace(Regex("\\s+"), " ")

private fun deviceName(): String {
    val manufacturer = cleanDevicePart(Build.MANUFACTURER)
    val brand = cleanDevicePart(Build.BRAND)
    val model = cleanDevicePart(Build.MODEL)
    val parts = mutableListOf<String>()
    if (manufacturer.isNotEmpty()) parts += manufacturer
    if (brand.isNotEmpty() &&
        !manufacturer.equals(brand, ignoreCase = true)) parts += brand
    if (model.isNotEmpty() &&
        parts.none { model.contains(it, ignoreCase = true) }) parts += model
    return parts.joinToString(" ").ifBlank { "未知设备" }
}

/** 只保留最近出错记录的时间、位置和异常类型，不复制异常消息与堆栈。 */
private fun crashSummary(ctx: Context): String {
    val crash = CrashGuard.lastCrash(ctx) ?: return "无"
    val entry = Regex("""\[([^\]]+)]\s+([^\n]+)\n([^\n]+)""")
        .findAll(crash).lastOrNull()
        ?: return "有记录（摘要不可用）"
    val time = entry.groupValues[1].trim().take(19)
    val where = entry.groupValues[2].trim()
        .replace(Regex("[^A-Za-z0-9_.:-]"), "_").take(48)
    val exception = entry.groupValues[3].substringBefore(':').trim()
        .substringAfterLast('.')
        .replace(Regex("[^A-Za-z0-9_$]"), "").take(64)
        .ifBlank { "未知异常" }
    return "有 · $time · $where · $exception"
}

private fun MainActivity.collectDiagnostics(): List<DiagnosticRow> {
    val rows = mutableListOf<DiagnosticRow>()
    fun add(section: String, name: String, value: String, note: String? = null) {
        rows += DiagnosticRow(section, name, value, note)
    }

    add("应用与设备", "应用版本",
        "v${UpdateManager.currentVersionName(this)}" +
            "（${UpdateManager.currentVersionCode(this)}）")
    add("应用与设备", "组件数量", "${widgets.size} 个")

    val placed = placedMap(force = true)
    val placedTotal = placed.values.sum()
    val placedDetail = widgets.mapNotNull { w ->
        val count = placed[w.cls] ?: 0
        if (count > 0) "${w.name}×$count" else null
    }.joinToString("、")
    add("应用与设备", "桌面已放置", "$placedTotal 个",
        if (placedDetail.isEmpty()) "桌面上还没有蓝鲸小岛组件"
        else placedDetail)

    add("应用与设备", "设备", deviceName())
    add("应用与设备", "系统",
        "Android ${Build.VERSION.RELEASE.orEmpty().ifBlank { "未知" }}" +
            "（API ${Build.VERSION.SDK_INT}）")

    val metrics = resources.displayMetrics
    val widthDp = (metrics.widthPixels / metrics.density).roundToInt()
    val heightDp = (metrics.heightPixels / metrics.density).roundToInt()
    val fontScale = String.format(Locale.US, "%.2f",
        resources.configuration.fontScale)
    add("应用与设备", "屏幕",
        "${widthDp}×${heightDp}dp · ${metrics.densityDpi}dpi",
        "系统字体缩放 $fontScale")
    add("应用与设备", "外观", if (isDark()) "深色" else "浅色")

    val sensorAvailable = stepsSensorAvailable(this)
    add("权限与能力", "步数传感器",
        if (sensorAvailable) "有" else "无",
        if (sensorAvailable) null else "此设备不支持计步")

    val activityGranted = stepsPermissionGranted(this)
    add("权限与能力", "活动识别",
        when {
            Build.VERSION.SDK_INT < 29 -> "系统无需单独授权"
            activityGranted -> "已授权"
            else -> "未授权"
        },
        if (Build.VERSION.SDK_INT >= 29 && !activityGranted)
            "步数组件需要这项权限" else null)

    val mediaGranted = mediaAccessGranted(this)
    add("权限与能力", "音乐通知使用权",
        grantedText(mediaGranted),
        if (mediaGranted) null else "音乐组件会显示未开启音乐显示")

    val notificationValue = when {
        Build.VERSION.SDK_INT >= 33 &&
            !permissionGranted(this, "android.permission.POST_NOTIFICATIONS") ->
            "未开启"
        Build.VERSION.SDK_INT >= 24 -> {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE)
                as? NotificationManager
            if (manager == null) "未知"
            else grantedText(manager.areNotificationsEnabled())
        }
        else -> "系统无需单独授权"
    }
    add("权限与能力", "通知", notificationValue,
        if (notificationValue == "未开启") "番茄钟到点提醒可能不会弹出" else null)

    val bluetoothGranted = Build.VERSION.SDK_INT < 31 ||
        permissionGranted(this, "android.permission.BLUETOOTH_CONNECT")
    add("权限与能力", "蓝牙连接",
        when {
            Build.VERSION.SDK_INT < 31 -> "系统无需单独授权"
            bluetoothGranted -> "已授权"
            else -> "未授权"
        },
        if (Build.VERSION.SDK_INT >= 31 && !bluetoothGranted)
            "耳机岛需要这项权限查看已连接设备" else null)

    val exactAlarm = if (Build.VERSION.SDK_INT >= 31) {
        val manager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (manager == null) "未知"
        else grantedText(manager.canScheduleExactAlarms())
    } else "系统无需单独授权"
    add("权限与能力", "精确闹钟", exactAlarm,
        if (exactAlarm == "未开启") "时钟和番茄钟刷新可能延迟" else null)

    val installGranted = Build.VERSION.SDK_INT < 26 ||
        packageManager.canRequestPackageInstalls()
    add("权限与能力", "安装未知应用",
        if (Build.VERSION.SDK_INT >= 26) grantedText(installGranted)
        else "系统无需单独授权",
        if (Build.VERSION.SDK_INT >= 26 && !installGranted)
            "应用内更新时需要临时开启" else null)

    add("更新与记录", "自动检查更新",
        if (prefs(this).getBoolean("update_auto", true)) "开" else "关")
    add("更新与记录", "更新检查", UpdateManager.lastCheckText(this))
    add("更新与记录", "最近出错记录", crashSummary(this),
        "只显示时间、位置和异常类型，不包含完整堆栈")
    return rows
}

private fun diagnosticReport(rows: List<DiagnosticRow>): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        .format(Date())
    return buildString {
        appendLine("蓝鲸小岛诊断信息")
        appendLine("生成时间：$stamp")
        appendLine("说明：只读体检；不含照片、待办/便签内容、更新地址或完整出错堆栈。")
        rows.groupBy { it.section }.forEach { (section, sectionRows) ->
            appendLine()
            appendLine("【" + section + "】")
            sectionRows.forEach { row ->
                append("- ${row.name}：${row.value}")
                if (!row.note.isNullOrBlank()) append("（${row.note}）")
                appendLine()
            }
        }
    }.trimEnd()
}

private fun MainActivity.diagnosticRowView(row: DiagnosticRow): View =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(9), 0, dp(9))
        contentDescription = buildString {
            append("${row.name}，${row.value}")
            if (!row.note.isNullOrBlank()) append("，${row.note}")
        }
        addView(row().apply {
            addView(label(row.name, 13f, gray).apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                fitSingleLine(this, 11f)
            })
            addView(label(row.value, 13.5f, ink, true).apply {
                gravity = Gravity.END
                ellipsize = null
                maxLines = 3
                setLineSpacing(0f, 1.3f)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1.35f)
                    .apply { leftMargin = dp(14) }
            })
        })
        if (!row.note.isNullOrBlank()) {
            addView(label(row.note, 12f, gray).apply {
                ellipsize = null
                setLineSpacing(0f, 1.35f)
                setPadding(0, dp(5), 0, 0)
            })
        }
    }

/** 打开只读诊断体检弹窗；复制按钮只写剪贴板，不修改任何设置。 */
internal fun MainActivity.showDiagnostics() {
    if (isFinishing || isDestroyed) return
    val rows = collectDiagnostics()
    val report = diagnosticReport(rows)
    val root = col(20)
    root.addView(label("诊断体检", 24f, ink, true))
    root.addView(label(
        "只读检查，不会改设置。复制内容不含照片、待办/便签内容、更新地址或完整出错堆栈。",
        13f, gray).apply {
        ellipsize = null
        setLineSpacing(0f, 1.45f)
        setPadding(0, dp(8), 0, dp(4))
    })

    rows.groupBy { it.section }.forEach { (section, sectionRows) ->
        root.addView(label(section, 15f, ink, true).apply {
            setPadding(dp(2), dp(18), dp(2), dp(9))
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = liquidCard(22)
            elevation = 0f; outlineProvider = null
            setPadding(dp(16), dp(7), dp(16), dp(7))
        }
        sectionRows.forEachIndexed { index, row ->
            if (index > 0) {
                card.addView(View(this).apply {
                    setBackgroundColor(hairline)
                    layoutParams = LinearLayout.LayoutParams(-1, dp(1))
                })
            }
            card.addView(diagnosticRowView(row))
        }
        root.addView(card)
    }

    lateinit var dialog: AlertDialog
    root.addView(pill("复制诊断信息", accent(this)) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE)
            as? ClipboardManager
        if (clipboard == null) {
            liquidToast(this, "复制失败，请稍后再试", Toast.LENGTH_SHORT).show()
        } else {
            clipboard.setPrimaryClip(
                ClipData.newPlainText("蓝鲸小岛诊断信息", report))
            liquidToast(this, "诊断信息已复制", Toast.LENGTH_SHORT).show()
        }
    }.apply {
        layoutParams = LinearLayout.LayoutParams(-1, dp(52))
            .apply { topMargin = dp(22) }
        contentDescription = "复制诊断信息"
    })
    root.addView(row().apply {
        setPadding(0, dp(10), 0, 0)
        addView(outlinePill("重新体检") {
            dialog.dismiss()
            showDiagnostics()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
        })
        addView(outlinePill("关闭") { dialog.dismiss() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
                .apply { leftMargin = dp(10) }
        })
    })

    dialog = LiquidAlertBuilder(this)
        .setView(pageScroll(root))
        .create()
    dialog.show()
}

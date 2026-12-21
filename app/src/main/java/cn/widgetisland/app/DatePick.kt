package cn.widgetisland.app

import android.app.AlertDialog
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar

/**
 * 像电脑日历那样选日期：顶部点「2024年」跳年份格、点「6月」跳月份格，
 * 左右箭头翻月，点日子选中，确定生效。不用一格一格滑滚轮找年份。
 * maxMillis 不为空时（纪念日）未来的年月日不可选。
 */
internal fun MainActivity.pickDateFast(
    title: String,
    initialMillis: Long,
    maxMillis: Long? = null,
    onPick: (Long) -> Unit
) {
    val maxCal = maxMillis?.let {
        Calendar.getInstance().apply { timeInMillis = midnightMillis(it) } }
    val init = Calendar.getInstance().apply {
        timeInMillis = midnightMillis(initialMillis) }
    if (maxCal != null && init.timeInMillis > maxCal.timeInMillis)
        init.timeInMillis = maxCal.timeInMillis
    var viewYear = init.get(Calendar.YEAR)
    var viewMonth = init.get(Calendar.MONTH) // 0-11
    var selYear = viewYear
    var selMonth = viewMonth
    var selDay = init.get(Calendar.DAY_OF_MONTH)
    // mode: 0=日历 1=选年份 2=选月份
    var mode = 0

    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(16), dp(20), dp(8)) }
    val body = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL }
    root.addView(body)

    fun maxYear(): Int = maxCal?.get(Calendar.YEAR) ?: 2100
    fun isFuture(y: Int, m: Int, d: Int): Boolean {
        if (maxCal == null) return false
        val c = Calendar.getInstance().apply { set(y, m, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0) }
        return c.timeInMillis > maxCal.timeInMillis
    }
    fun cell(text: String, selected: Boolean, enabled: Boolean,
             today: Boolean = false, onClick: () -> Unit): TextView =
        label(text, 15f,
            when { selected -> Color.WHITE; enabled -> ink; else -> gray },
            selected || today).apply {
            gravity = Gravity.CENTER
            fitSingleLine(this, 10f)
            setPadding(0, dp(11), 0, dp(11))
            background = when {
                selected -> liquidColored(accent(this@pickDateFast), 999, bands = false)
                today -> liquidSoft(999, bands = false)
                // 显式透明，别回落主题默认文字底
                else -> solid(Color.TRANSPARENT, 999) }
            alpha = if (enabled) 1f else 0.35f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            if (enabled) { press(this); setOnClickListener { onClick() } }
        }

    lateinit var render: () -> Unit
    render = {
        body.removeAllViews()
        // 顶部：‹ 2024年▾ 6月▾ ›（点年月跳转，箭头翻月）
        body.addView(row().apply {
            addView(cell("‹", false, mode == 0) {
                if (viewMonth == 0) { viewMonth = 11; viewYear-- } else viewMonth--
                render() }.apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), -2) })
            addView(label("${viewYear}年 ▾", 19f, ink, true).apply {
                gravity = Gravity.CENTER; fitSingleLine(this, 13f)
                setPadding(dp(10), dp(9), dp(10), dp(9))
                background = if (mode == 1) liquidSoft(12, bands = false) else null
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                press(this)
                setOnClickListener { mode = if (mode == 1) 0 else 1; render() } })
            addView(label("${viewMonth + 1}月 ▾", 19f, ink, true).apply {
                gravity = Gravity.CENTER; fitSingleLine(this, 13f)
                setPadding(dp(10), dp(9), dp(10), dp(9))
                background = if (mode == 2) liquidSoft(12, bands = false) else null
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                press(this)
                setOnClickListener { mode = if (mode == 2) 0 else 2; render() } })
            val canNext = maxCal == null ||
                viewYear < maxCal.get(Calendar.YEAR) ||
                (viewYear == maxCal.get(Calendar.YEAR) &&
                    viewMonth < maxCal.get(Calendar.MONTH))
            addView(cell("›", false, mode == 0 && canNext) {
                if (viewMonth == 11) { viewMonth = 0; viewYear++ } else viewMonth++
                render() }.apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), -2) })
        })
        when (mode) {
            1 -> {
                // 年份格：4 列，可滚动，当前年定位附近
                body.addView(label("点年份直接选", 12f, gray).apply {
                    gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(8)) })
                val years = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL }
                var y = maxYear()
                while (y >= 1950) {
                    val r = row()
                    for (k in 0 until 4) {
                        val yy = y - k
                        if (yy < 1950) {
                            r.addView(label("", 15f, gray).apply {
                                layoutParams =
                                    LinearLayout.LayoutParams(0, -2, 1f) })
                        } else r.addView(cell("$yy", yy == viewYear, true) {
                            viewYear = yy; mode = 2; render() })
                    }
                    years.addView(r); y -= 4
                }
                body.addView(ScrollView(this).apply {
                    isVerticalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(-1, dp(330))
                    addView(years)
                    // 滚到当前年份附近，不用从头找
                    post {
                        val idx = (maxYear() - viewYear) / 4
                        scrollTo(0, (idx * dp(46) - dp(120)).coerceAtLeast(0)) }
                })
            }
            2 -> {
                body.addView(label("${viewYear}年 · 点月份直接选", 12f, gray)
                    .apply { gravity = Gravity.CENTER
                        setPadding(0, dp(6), 0, dp(8)) })
                for (r in 0 until 3) {
                    val rowV = row()
                    for (c in 0 until 4) {
                        val m = r * 4 + c
                        val enabled = maxCal == null ||
                            viewYear < maxCal.get(Calendar.YEAR) ||
                            m <= maxCal.get(Calendar.MONTH)
                        rowV.addView(cell("${m + 1}月",
                            viewYear == selYear && m == selMonth, enabled) {
                            viewMonth = m; mode = 0; render() }.apply {
                            setPadding(0, dp(16), 0, dp(16)) })
                    }
                    body.addView(rowV)
                }
            }
            else -> {
                val week = row().apply { setPadding(0, dp(8), 0, dp(2)) }
                listOf("一", "二", "三", "四", "五", "六", "日").forEach {
                    week.addView(label(it, 12f, gray, true).apply {
                        gravity = Gravity.CENTER; fitSingleLine(this, 9f)
                        layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }) }
                body.addView(week)
                val first = Calendar.getInstance().apply {
                    set(viewYear, viewMonth, 1, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0) }
                var off = first.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY
                if (off < 0) off += 7
                val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
                val today = Calendar.getInstance()
                for (r in 0 until 6) {
                    val rowV = row()
                    for (c in 0 until 7) {
                        val d = r * 7 + c - off + 1
                        if (d !in 1..days) {
                            rowV.addView(label("", 15f, gray).apply {
                                setPadding(0, dp(11), 0, dp(11))
                                layoutParams =
                                    LinearLayout.LayoutParams(0, -2, 1f) })
                        } else {
                            val isToday = viewYear == today.get(Calendar.YEAR) &&
                                viewMonth == today.get(Calendar.MONTH) &&
                                d == today.get(Calendar.DAY_OF_MONTH)
                            rowV.addView(cell("$d",
                                viewYear == selYear && viewMonth == selMonth &&
                                    d == selDay,
                                !isFuture(viewYear, viewMonth, d), isToday) {
                                selYear = viewYear; selMonth = viewMonth
                                selDay = d; render() })
                        }
                    }
                    body.addView(rowV)
                }
                body.addView(label("已选 ${selYear}年${selMonth + 1}月${selDay}日" +
                    " · 点上方年份/月份可快速跳转", 12f, gray).apply {
                    gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0) })
            }
        }
    }
    render()

    val dialog = LiquidAlertBuilder(this).setTitle(title).setView(root)
        .setPositiveButton("确定") { _, _ ->
            val c = Calendar.getInstance().apply {
                set(selYear, selMonth, selDay, 0, 0, 0)
                set(Calendar.MILLISECOND, 0) }
            onPick(c.timeInMillis) }
        .setNeutralButton("今天") { _, _ ->
            onPick(midnightMillis(System.currentTimeMillis())) }
        .setNegativeButton("取消", null).create()
    dialog.show()
    dialog.window?.setBackgroundDrawable(liquidCard(28))
}

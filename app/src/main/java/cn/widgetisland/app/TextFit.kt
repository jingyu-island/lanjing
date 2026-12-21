package cn.widgetisland.app

import android.os.Build
import android.util.TypedValue
import android.widget.TextView

/**
 * 按钮/chip/标题等单行文字统一防异常：不换行、不竖排，
 * 宽度不够时先缩字号，到下限再省略号。
 * 缩字号自己量宽度算，不靠系统 autosize：
 * 半宽卡片里「16小时36分」「设置纪念日」曾被 autosize 放过直接省略号。
 * 宽度 wrap_content 的（如横滚里的 chip）不缩，避免被误缩到最小。
 */
internal fun MainActivity.fitSingleLine(tv: TextView, minSp: Float = 11f) {
    tv.maxLines = 1; tv.setSingleLine(true)
    tv.ellipsize = android.text.TextUtils.TruncateAt.END
    tv.includeFontPadding = false
    if (Build.VERSION.SDK_INT >= 23) {
        tv.breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
        tv.hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
    }
    val maxSp = tv.textSize / resources.displayMetrics.scaledDensity
    if (maxSp <= minSp) return
    fun shrink() {
        val lp = tv.layoutParams
        if (lp == null || lp.width == -2) return
        val avail = tv.width - tv.paddingLeft - tv.paddingRight
        if (avail <= 0) return
        val textW = tv.paint.measureText(tv.text?.toString() ?: "")
        if (textW > avail) {
            // 留 8% 余量：measureText 不含 letterSpacing、粗体/艺术字体
            // 实际宽度比测量大，2% 时缩完仍省略号（审计实测多处）
            val target = (maxSp * avail / textW * 0.92f).coerceAtLeast(minSp)
            if (target < maxSp)
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, target)
        }
    }
    // post 时可能还没布局（width=0），那就等第一次布局完再缩
    tv.post {
        if (tv.width > 0) shrink() else
            tv.addOnLayoutChangeListener(object :
                android.view.View.OnLayoutChangeListener {
                override fun onLayoutChange(v: android.view.View?, l: Int,
                    t: Int, r: Int, b: Int, ol: Int, ot: Int, orr: Int,
                    ob: Int) {
                    if (tv.width > 0) {
                        tv.removeOnLayoutChangeListener(this); shrink() }
                } })
    }
}

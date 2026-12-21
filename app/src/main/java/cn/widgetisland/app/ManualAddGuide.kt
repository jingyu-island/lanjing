package cn.widgetisland.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast

// 组件统一手动添加：详情底部主按钮/常用组件只给轻提示，完整三步在组件库教程区。

/** 描边按钮：透明感底 + 主题色描边和文字，不做实心强引导。 */
internal fun MainActivity.outlinePill(text: String,
                                      onClick: () -> Unit): Button =
    pill(text, cardBg, accent(this), onClick).apply {
        background = GradientDrawable().apply {
            // 真药丸圆角：15dp 在 44/54dp 高按钮上是浅矩形，
            // 与描边药丸定位不符
            cornerRadius = dp(999).toFloat()
            setColor(if (isDark()) Color.argb(36, 255, 255, 255)
                else Color.argb(64, 255, 255, 255))
            setStroke(dp(1), accent(this@outlinePill))
        }
        elevation = 0f
    }

internal fun MainActivity.dismissManualAddHint() {
    val hint = manualAddHint ?: return
    manualAddHint = null
    (hint.tag as? Runnable)?.let { hint.removeCallbacks(it) }
    (hint.parent as? ViewGroup)?.removeView(hint)
}

/**
 * 轻提示：名称、规格和三个操作，不弹完整教程。
 * spec 传当前选中的大小（详情页），不传用默认规格（常用组件）。
 */
internal fun MainActivity.showHowToAdd(w: MainActivity.W,
                                       spec: String? = null) {
    val chosenSpec = spec ?: defaultSpec(w)
    if (isFinishing || isDestroyed) return
    dismissManualAddHint()
    val displayName = "蓝鲸小岛 · ${w.name}"
    val widgetName = "蓝鲸小岛·${w.name}"
    val hint = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(if (isDark()) Color.argb(248, 44, 44, 48)
                else Color.argb(250, 255, 255, 255))
            setStroke(dp(1), hairline)
        }
        elevation = dp(10).toFloat()
        setPadding(dp(18), dp(16), dp(18), dp(14))
        layoutParams = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
            .apply {
                leftMargin = dp(16); rightMargin = dp(16)
                bottomMargin = dp(104) // 悬浮底栏上方，不挡导航
            }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        addView(label(
            "在小组件列表里找「$displayName」，选 $chosenSpec",
            15f, ink, true).apply {
            setLineSpacing(0f, 1.4f)
        })
        addView(row().apply {
            setPadding(0, dp(13), 0, 0)
            addView(pill("去桌面", accent(this@showHowToAdd)) {
                dismissManualAddHint()
                startActivity(Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
            })
            addView(outlinePill("复制名称") {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE)
                    as? ClipboardManager
                clipboard?.setPrimaryClip(
                    ClipData.newPlainText("组件名称", widgetName))
                liquidToast(this@showHowToAdd,
                    "已复制「$widgetName」", Toast.LENGTH_SHORT).show()
                dismissManualAddHint()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
                    .apply { leftMargin = dp(8) }
            })
            addView(outlinePill("完整教程") {
                dismissManualAddHint()
                scrollToManualGuide()
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
                    .apply { leftMargin = dp(8) }
            })
        })
    }
    manualAddHint = hint
    (window.decorView as ViewGroup).addView(hint)
    hint.alpha = 0f
    hint.translationY = dp(14).toFloat()
    hint.animate().alpha(1f).translationY(0f).setDuration(220).start()
    val autoDismiss = Runnable {
        if (manualAddHint === hint) dismissManualAddHint()
    }
    hint.tag = autoDismiss
    hint.postDelayed(autoDismiss, 10_000)
}

/** 回组件库并滚动到教程区；已有组件时也临时展开。 */
internal fun MainActivity.scrollToManualGuide() {
    manualGuideExpanded = true
    pendingGuideScroll = true
    pendingGuideScrollDelay = if (tab == 0) 90L else 480L
    showTab(0, tab != 0)
}

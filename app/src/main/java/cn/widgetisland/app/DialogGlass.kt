package cn.widgetisland.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

// ============================================================
// 弹窗液态玻璃：全 App AlertDialog / Toast 统一入口。
// 之前弹窗是系统纯白方角，和全 App 液态玻璃脱节（用户真机截图）。
// 现在所有 LiquidAlertBuilder(...) 换成 LiquidAlertBuilder(...)：
// 大圆角半透明渐变罩 + 边缘高光（LiquidGlassDrawable）+
// 标题/正文按 ink/gray、按钮液态药丸（主按钮主题色、次按钮柔玻璃），
// 深色跟随 appearance。功能与文案不变，只换皮。
// Toast 换 liquidToast：液态玻璃药丸，不再系统白条。
// ============================================================

private fun dialogDark(ctx: Context): Boolean =
    if (ctx is MainActivity) ctx.isDark() else when (
        prefs(ctx).getString("appearance", "auto")) {
        "dark" -> true; "light" -> false
        else -> (ctx.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }

private fun Context.ddp(v: Int): Int =
    (v * resources.displayMetrics.density).toInt()

/** 液态玻璃弹窗 Builder：show/create 后自动套样式，调用方式与系统一致。 */
class LiquidAlertBuilder(private val ctx: Context) :
    AlertDialog.Builder(ctx) {
    override fun create(): AlertDialog {
        val d = super.create()
        d.setOnShowListener { styleLiquidDialog(d, ctx) }
        return d
    }
    override fun show(): AlertDialog {
        val d = create(); d.show(); return d
    }
}

internal fun styleLiquidDialog(d: AlertDialog, ctx: Context) {
    try {
        val dark = dialogDark(ctx)
        val ink = if (dark) 0xFFF5F5F7.toInt() else 0xFF16232E.toInt()
        val gray = if (dark) 0xFFC9C9CF.toInt() else 0xFF43566A.toInt()
        val win = d.window ?: return
        // 大圆角渐变罩 + rim 高光：罩要够实，底下页面文字
        // 不能透出来和弹窗正文叠字（真机教程弹窗下方虚化看不清）
        win.setBackgroundDrawable(
            if (dark) LiquidGlassDrawable(ctx.ddp(28).toFloat(),
                Color.argb(252, 64, 64, 72), Color.argb(248, 38, 38, 44),
                rimTopAlpha = 170, rimBottomAlpha = 80, sheenAlpha = 24,
                dark = true)
            else LiquidGlassDrawable(ctx.ddp(28).toFloat(),
                Color.argb(252, 255, 255, 255),
                Color.argb(249, 240, 247, 252),
                rimTopAlpha = 250, rimBottomAlpha = 130, sheenAlpha = 32))
        win.setDimAmount(0.32f)
        win.attributes = win.attributes.apply {
            windowAnimations = android.R.style.Animation_Dialog }
        // 宽度不超过屏宽 92%（详情大弹窗也不贴边），高度保持系统决定
        val screenW = ctx.resources.displayMetrics.widthPixels
        val cur = win.attributes.width
        val cap = (screenW * 0.92f).toInt()
        if (cur <= 0 || cur > cap)
            win.setLayout(cap, WindowManager.LayoutParams.WRAP_CONTENT)
        val decor = win.decorView
        // 窗口玻璃罩同样禁用系统 elevation（默认16dp阴影透进罩）
        decor.elevation = 0f; decor.outlineProvider = null
        decor.setPadding(0, 0, 0, 0)
        // 面板底色清掉，只留窗口的液态玻璃罩
        for (name in listOf("parentPanel", "topPanel", "contentPanel",
            "customPanel", "buttonPanel", "titleDivider")) {
            val id = ctx.resources.getIdentifier(name, "id", "android")
            if (id != 0) decor.findViewById<View>(id)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        // Material 弹窗标题 id 是内部 alertTitle，不是 android.R.id.title
        val titleId = ctx.resources.getIdentifier(
            "alertTitle", "id", "android")
        (decor.findViewById<TextView>(android.R.id.title)
            ?: if (titleId != 0) decor.findViewById<TextView>(titleId)
            else null)?.apply {
            setBackgroundColor(Color.TRANSPARENT)
            setTextColor(ink); textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        decor.findViewById<TextView>(android.R.id.message)?.apply {
            setBackgroundColor(Color.TRANSPARENT)
            setTextColor(gray); textSize = 15.5f
            setLineSpacing(0f, 1.38f)
        }
        // 列表型弹窗的条目文字（系统默认黑字，深色下会看不见）
        fun fixList(v: View) {
            if (v is ListView) {
                v.divider = null
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i)
                    if (c is TextView) {
                        c.setBackgroundColor(Color.TRANSPARENT)
                        c.setTextColor(ink) }
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount)
                fixList(v.getChildAt(i))
        }
        fixList(decor)
        // 按钮液态药丸：主按钮主题色、次/中按钮柔玻璃
        val accentColor = accent(ctx)
        fun pillButton(b: Button?, primary: Boolean) {
            b ?: return
            if (b.visibility != View.VISIBLE) return
            b.isAllCaps = false
            // 同 pill：去系统 tint/foreground 方框层，只留液态底
            b.backgroundTintList = null
            if (android.os.Build.VERSION.SDK_INT >= 23) b.foreground = null
            b.textSize = 15f
            b.typeface = Typeface.create(Typeface.DEFAULT,
                if (primary) Typeface.BOLD else Typeface.NORMAL)
            b.setTextColor(if (primary) Color.WHITE else ink)
            b.minHeight = ctx.ddp(46); b.minimumHeight = ctx.ddp(46)
            b.minWidth = 0; b.minimumWidth = 0
            b.setPadding(ctx.ddp(20), ctx.ddp(10),
                ctx.ddp(20), ctx.ddp(10))
            b.background = if (ctx is MainActivity) {
                if (primary) ctx.liquidColored(accentColor, 23, bands = false)
                else ctx.liquidSoft(23, bands = false)
            } else LiquidGlassDrawable(ctx.ddp(23).toFloat(),
                if (primary) Color.argb(242, Color.red(accentColor),
                    Color.green(accentColor), Color.blue(accentColor))
                else if (dark) Color.argb(205, 72, 72, 78)
                else Color.argb(210, 240, 247, 252),
                if (primary) Color.argb(248, Color.red(accentColor),
                    Color.green(accentColor), Color.blue(accentColor))
                else if (dark) Color.argb(190, 54, 54, 60)
                else Color.argb(185, 224, 237, 248),
                rimTopAlpha = 220, rimBottomAlpha = 100,
                sheenAlpha = 52, dark = dark, bands = false)
            b.elevation = 0f; b.outlineProvider = null
            (b.layoutParams as? LinearLayout.LayoutParams)?.apply {
                height = ctx.ddp(46)
                setMargins(ctx.ddp(6), ctx.ddp(4),
                    ctx.ddp(6), ctx.ddp(4))
                b.layoutParams = this
            }
        }
        pillButton(d.getButton(AlertDialog.BUTTON_NEGATIVE), false)
        pillButton(d.getButton(AlertDialog.BUTTON_NEUTRAL), false)
        pillButton(d.getButton(AlertDialog.BUTTON_POSITIVE), true)
        // 按钮区留白，别贴弹窗底边
        (d.getButton(AlertDialog.BUTTON_POSITIVE)?.parent as? View)
            ?.setPadding(ctx.ddp(14), ctx.ddp(6),
                ctx.ddp(14), ctx.ddp(14))
    } catch (e: Throwable) {
        // 换皮失败绝不能让弹窗打不开：系统样式兜底
        try { CrashGuard.log(ctx, "liquidDialog", e) } catch (_: Throwable) { }
    }
}

/** 液态玻璃 Toast：半透明药丸 + 边缘高光，替代系统白条。 */
internal fun liquidToast(ctx: Context, text: CharSequence,
    duration: Int): Toast {
    // 非 Activity 上下文（后台更新提示）自定义 View 会被系统拦，用系统 Toast
    if (ctx !is Activity) return Toast.makeText(ctx, text, duration)
    return try {
        val dark = dialogDark(ctx)
        val tv = TextView(ctx).apply {
            this.text = text
            textSize = 14.5f
            setTextColor(if (dark) 0xFFF5F5F7.toInt()
                else 0xFF16232E.toInt())
            gravity = Gravity.CENTER
            setPadding(ctx.ddp(20), ctx.ddp(12),
                ctx.ddp(20), ctx.ddp(12))
            maxWidth = (ctx.resources.displayMetrics.widthPixels * 0.86f)
                .toInt()
            background = if (dark) LiquidGlassDrawable(
                ctx.ddp(24).toFloat(), Color.argb(232, 64, 64, 72),
                Color.argb(222, 38, 38, 44), rimTopAlpha = 170,
                rimBottomAlpha = 80, sheenAlpha = 36, dark = true)
            else LiquidGlassDrawable(ctx.ddp(24).toFloat(),
                Color.argb(238, 255, 255, 255),
                Color.argb(226, 236, 245, 252), rimTopAlpha = 250,
                rimBottomAlpha = 130, sheenAlpha = 56)
            elevation = 0f; outlineProvider = null
        }
        @Suppress("DEPRECATION")
        Toast(ctx).apply {
            this.duration = duration
            view = tv
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
                0, ctx.ddp(104)) // 抬到底栏胶囊上方，不被挡
        }
    } catch (e: Throwable) {
        Toast.makeText(ctx, text, duration)
    }
}

/** 编辑弹窗草稿（进程内）：误触关掉/切后台回来，输入还在；
 *  保存或确认放弃后清除。键=弹窗标识+字段键。 */
internal val editDrafts = mutableMapOf<String, String>()

/**
 * 编辑弹窗防误触：点弹窗外不关；返回/取消时若有未保存修改，
 * 先确认放弃，不直接丢进度。isDirty 由调用方按当前输入判定。
 */
internal fun AlertDialog.guardUnsaved(ctx: Context,
                                      isDirty: () -> Boolean,
                                      onDiscard: () -> Unit = {}) {
    setCanceledOnTouchOutside(false)
    fun confirmDiscard() {
        LiquidAlertBuilder(ctx)
            .setTitle("放弃未保存的修改？")
            .setMessage("你改的内容还没保存，放弃后将恢复原样。")
            .setPositiveButton("放弃修改") { _, _ ->
                onDiscard(); dismiss() }
            .setNegativeButton("继续编辑", null)
            .show()
    }
    setOnKeyListener { _, keyCode, event ->
        if (keyCode == android.view.KeyEvent.KEYCODE_BACK &&
            event.action == android.view.KeyEvent.ACTION_UP) {
            if (isDirty()) { confirmDiscard(); true } else false
        } else false
    }
    // 取消按钮同样拦截（按钮点击默认直接 dismiss）
    setOnShowListener {
        styleLiquidDialog(this, ctx)
        getButton(AlertDialog.BUTTON_NEGATIVE)?.setOnClickListener {
            if (isDirty()) confirmDiscard() else dismiss()
        }
    }
}

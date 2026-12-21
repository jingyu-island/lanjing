package cn.widgetisland.app

import android.app.AlertDialog
import android.os.Build
import android.view.View
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

// 退出确认：边缘左滑/右滑返回先确认，避免误划退出。
// 配置页（从桌面拖出组件的设置页）不拦，返回就是取消/回去。
private var exitConfirmShowing = false

internal fun MainActivity.confirmExit() {
    if (isFinishing || isDestroyed) return
    if (navWrap.visibility == View.GONE) {
        // 配置页返回：改过先确认放弃并回滚，没改直接走
        if (configSnapshot != null && configChanged()) {
            LiquidAlertBuilder(this)
                .setTitle("放弃刚才的改动？")
                .setMessage("这个组件的设置还没保存，返回将恢复原样。")
                .setPositiveButton("放弃改动") { _, _ ->
                    restoreConfigSnapshot(); finish() }
                .setNegativeButton("继续编辑", null)
                .show()
        } else { clearConfigSnapshot(); finish() }
        return }
    // 非组件库页签先回组件库，再按返回才弹退出确认
    if (tab != 0) { showTab(0, true); return }
    if (exitConfirmShowing) return
    exitConfirmShowing = true
    LiquidAlertBuilder(this)
        .setTitle("退出蓝鲸小岛？")
        .setMessage("桌面上的组件和你的设置都不会受影响。")
        .setPositiveButton("退出") { _, _ -> finish() }
        .setNegativeButton("再逛逛", null)
        .setOnDismissListener { exitConfirmShowing = false }
        .show()
}

/** 新系统手势返回走这里；旧系统走 onBackPressed，两条路都进 confirmExit。 */
internal fun MainActivity.registerExitGuard() {
    if (Build.VERSION.SDK_INT >= 33) try {
        onBackInvokedDispatcher.registerOnBackInvokedCallback(
            OnBackInvokedDispatcher.PRIORITY_DEFAULT,
            OnBackInvokedCallback { confirmExit() })
    } catch (e: Throwable) { }
}

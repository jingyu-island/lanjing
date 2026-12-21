package cn.widgetisland.app

import android.app.Application
import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 全局异常捕获：崩溃先落盘日志再交回系统，不吞异常掩盖问题。 */
object CrashGuard {
    private const val TAG = "LanJingCrash"
    @Volatile private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val appCtx = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try { log(appCtx, "uncaught:${thread.name}", e) } catch (_: Throwable) { }
            if (prev != null) prev.uncaughtException(thread, e)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    fun log(ctx: Context, where: String, e: Throwable) {
        try {
            Log.e(TAG, where, e)
            val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())
            val f = File(ctx.filesDir, "crash.log")
            // 只保留最近约 64KB，避免日志无限长
            val old = if (f.isFile) f.readText().takeLast(48 * 1024) else ""
            f.writeText(old + "\n[$stamp] $where\n$sw\n")
        } catch (_: Throwable) { }
    }

    fun lastCrash(ctx: Context): String? = try {
        val f = File(ctx.filesDir, "crash.log")
        if (!f.isFile || f.length() == 0L) null
        else f.readText().takeLast(2000)
    } catch (_: Throwable) { null }

    inline fun <T> guard(ctx: Context, where: String, fallback: () -> T, block: () -> T): T =
        try { block() } catch (e: Throwable) { log(ctx, where, e); fallback() }
}

class LanJingApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashGuard.install(this)
    }
}

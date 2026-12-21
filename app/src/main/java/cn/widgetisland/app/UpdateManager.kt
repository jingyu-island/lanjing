package cn.widgetisland.app

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * 应用内更新（像官方 App 那样：检查 → 下载 → 调起系统安装器覆盖安装）。
 *
 * 更新地址是一个固定 URL 上的 version.json，格式：
 * {
 *   "versionCode": 12,
 *   "versionName": "3.6",
 *   "apkUrl": "https://你的域名/lanjing/lanjing-3.6.apk",
 *   "notes": "更新说明…",
 *   "sha256": "必填，APK 的 SHA-256（64 位十六进制）；缺失或长度不对
 *              检查更新时直接拒绝，下载后不一致放弃安装"
 * }
 *
 * 托管方法（任选其一，把 version.json 和 APK 放同一目录即可）：
 * - 自己的服务器 / VPS 静态目录（Nginx/Caddy 直接 serve）
 * - 对象存储 + CDN（阿里云 OSS、腾讯云 COS、Cloudflare R2 等，开公开读）
 * - GitHub Releases：APK 传 Release 附件，version.json 放仓库 raw 链接
 * 要求 HTTPS（明文 HTTP 会被系统拦截，也容易被劫持换包）。
 * 发新版时：versionCode+1 打包 → 上传 APK → 改 version.json 的
 * versionCode/versionName/apkUrl/notes/sha256（build.sh 已自动算好
 * 写进 update/version.json，不要删改），用户在 App 里点「检查更新」即可。
 *
 * DEFAULT_UPDATE_URL 是占位地址，上线前改成真实地址；
 * 也可以在 App「我的 → 应用更新」里直接改（存 SharedPreferences，优先于默认值）。
 */
object UpdateManager {
    const val DEFAULT_UPDATE_URL =
        "https://cnb.cool/lanjing-2026/lanjing-releases/-/releases/download/stable/version.json"
    const val ACTION_INSTALL_STATUS = "cn.widgetisland.app.INSTALL_STATUS"

    private const val MAX_JSON_BYTES = 64 * 1024
    private const val MAX_APK_BYTES = 200L * 1024 * 1024

    /** 清理 cache/updates 里旧 APK 与 .part 残留。 */
    private fun cleanUpdates(a: Activity) {
        try {
            File(a.cacheDir, "updates").listFiles()?.forEach { f ->
                if (f.isFile && (f.name.endsWith(".apk") ||
                    f.name.endsWith(".part"))) f.delete()
            }
        } catch (e: Throwable) { CrashGuard.log(a, "cleanUpdates", e) }
    }

    private val main = Handler(Looper.getMainLooper())
    private fun alive(a: Activity) = !a.isFinishing && !a.isDestroyed

    private fun cleanUrl(u: String): String = u
        .replace("\uFEFF", "").replace("\u200B", "")
        .replace("　", " ").trim()

    fun updateUrl(a: Activity): String =
        prefs(a).getString("update_url", "")?.let { cleanUrl(it) }
            ?.takeIf { it.isNotBlank() && !it.contains("YOUR-HOST") &&
                !it.contains("muse.ai") }
            ?: DEFAULT_UPDATE_URL

    fun setUpdateUrl(a: Activity, url: String) {
        prefs(a).edit().putString("update_url", cleanUrl(url)).apply()
    }

    fun currentVersionCode(a: Activity): Int = try {
        val pi = a.packageManager.getPackageInfo(a.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt()
        else @Suppress("DEPRECATION") pi.versionCode
    } catch (e: Exception) { 0 }

    fun currentVersionName(a: Activity): String = try {
        a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?"
    } catch (e: Exception) { "?" }

    private data class Info(val code: Int, val name: String,
                            val apkUrl: String, val notes: String,
                            val sha256: String)

    /** silent=true 时：无更新/失败都不打扰（启动自动检查用）。 */
    fun check(a: Activity, silent: Boolean = false) {
        val url = updateUrl(a)
        if (url.contains("YOUR-HOST")) {
            if (!silent && alive(a)) LiquidAlertBuilder(a)
                .setTitle("暂时没法检查更新")
                .setMessage("更新服务还没准备好，稍后再试。")
                .setPositiveButton("知道了", null).show()
            return
        }
        if (!url.startsWith("https://")) {
            if (!silent) toast(a, "更新地址必须是 https:// 开头")
            return
        }
        if (!silent) toast(a, "正在检查更新…")
        prefs(a).edit().putLong("update_last_check", System.currentTimeMillis()).apply()
        Thread {
            try {
                cleanUpdates(a)
                val json = fetchText(url)
                val o = JSONObject(json)
                val info = Info(
                    code = o.optInt("versionCode", 0),
                    name = o.optString("versionName", ""),
                    apkUrl = o.optString("apkUrl", ""),
                    notes = o.optString("notes", ""),
                    sha256 = o.optString("sha256", "").trim().lowercase())
                main.post {
                    if (!alive(a)) return@post
                    when {
                        info.code < currentVersionCode(a) ->
                            if (!silent) toast(a,
                                "已经是最新版本了，不用更新")
                        info.code == currentVersionCode(a) ->
                            if (!silent) toast(a,
                                "已是最新版本 v${currentVersionName(a)}")
                        info.apkUrl.isBlank() ||
                            !info.apkUrl.startsWith("https://") ||
                            info.sha256.length != 64 ->
                            if (!silent) toast(a, "更新信息不完整，稍后再试")
                        else -> showUpdateDialog(a, info)
                    }
                }
            } catch (e: Throwable) {
                CrashGuard.log(a, "updateCheck", e)
                main.post {
                    if (!silent && alive(a))
                        toast(a, "检查更新失败，检查网络后再试")
                }
            }
        }.start()
    }

    /** 启动时静默检查：每天最多一次，且只在已配置真实更新地址时。 */
    fun lastCheckText(a: Activity): String {
        val t = prefs(a).getLong("update_last_check", 0L)
        if (t <= 0L) return "还没检查过更新"
        val fmt = java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA)
        return "上次检查：" + fmt.format(java.util.Date(t)) }

    fun autoCheck(a: Activity) {
        if (!prefs(a).getBoolean("update_auto", true)) return
        val last = prefs(a).getLong("update_last_check", 0L)
        if (System.currentTimeMillis() - last < 24 * 3600 * 1000L) return
        if (updateUrl(a).contains("YOUR-HOST")) return
        prefs(a).edit().putLong("update_last_check",
            System.currentTimeMillis()).apply()
        Handler(Looper.getMainLooper()).postDelayed({ if (alive(a)) check(a, silent = true) }, 2500)
    }

    private fun showUpdateDialog(a: Activity, info: Info) {
        if (!alive(a)) return
        try { showUpdateDialogInner(a, info) }
        catch (e: Throwable) { CrashGuard.log(a, "updateDialog", e) }
    }
    private fun showUpdateDialogInner(a: Activity, info: Info) {
        val msg = StringBuilder("发现新版本 v${info.name}" +
            "（当前 v${currentVersionName(a)}）")
        if (info.notes.isNotBlank()) msg.append("\n\n").append(info.notes)
        msg.append("\n\n下载后按提示安装，设置和桌面组件都保留。")
        LiquidAlertBuilder(a)
            .setTitle("蓝鲸小岛有更新")
            .setMessage(msg.toString())
            .setPositiveButton("立即更新") { _, _ -> ensureInstallPermission(a, info) }
            .setNegativeButton("稍后再说", null)
            .show()
    }

    private fun ensureInstallPermission(a: Activity, info: Info) {
        if (!alive(a)) return
        if (Build.VERSION.SDK_INT >= 26 &&
            !a.packageManager.canRequestPackageInstalls()) {
            LiquidAlertBuilder(a)
                .setTitle("需要允许安装")
                .setMessage("应用内更新需要「安装未知应用」权限。" +
                    "点「去开启」，在系统设置里给蓝鲸小岛打开开关，" +
                    "回来再点一次检查更新即可。")
                .setPositiveButton("去开启") { _, _ ->
                    try {
                        a.startActivity(Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${a.packageName}")))
                    } catch (e: Exception) {
                        toast(a, "打不开系统设置，请到 设置→应用→蓝鲸小岛 里开启")
                    }
                }
                .setNegativeButton("取消", null)
                .show()
            return
        }
        download(a, info)
    }

    private fun download(a: Activity, info: Info) {
        if (!alive(a)) return
        val bar = ProgressBar(a, null,
            android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; isIndeterminate = true
            progressTintList = android.content.res.ColorStateList
                .valueOf(android.graphics.Color.parseColor("#0071E3"))
            indeterminateTintList = progressTintList
            progressBackgroundTintList = android.content.res.ColorStateList
                .valueOf(android.graphics.Color.argb(60, 120, 140, 160)) }
        val text = TextView(a).apply { text = "正在下载 v${info.name}…"
            textSize = 15f
            setTextColor(if ((a.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES)
                android.graphics.Color.WHITE
                else android.graphics.Color.parseColor("#16232E")) }
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 40, 60, 20); addView(text); addView(bar) }
        val dialog = LiquidAlertBuilder(a)
            .setTitle("下载更新").setView(box).setCancelable(false).show()
        Thread {
            try {
                val dir = File(a.cacheDir, "updates").apply { mkdirs() }
                val apk = File(dir, "lanjing-${info.code}.apk")
                val tmp = File(dir, "lanjing-${info.code}.apk.part")
                val conn = open(info.apkUrl)
                try {
                val total = conn.contentLengthLong
                if (total > MAX_APK_BYTES)
                    throw Exception("更新包过大，已放弃下载")
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(64 * 1024); var done = 0L
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            done += n
                            if (done > MAX_APK_BYTES)
                                throw Exception("更新包过大，已放弃下载")
                            out.write(buf, 0, n)
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                main.post {
                                    if (!alive(a)) return@post
                                    bar.isIndeterminate = false
                                    bar.progress = pct
                                    text.text = "正在下载 v${info.name}… $pct%" +
                                        "（${done / 1024}KB / ${total / 1024}KB）"
                                }
                            }
                        }
                    }
                }
                if (tmp.length() == 0L) throw Exception("下载到的文件为空")
                if (info.sha256.isNotBlank() &&
                    sha256(tmp) != info.sha256)
                    throw Exception("下载的文件不完整，已放弃安装，请重试")
                if (apk.exists()) apk.delete()
                if (!tmp.renameTo(apk)) throw Exception("保存更新包失败")
                main.post {
                    try { dialog.dismiss() } catch (_: Throwable) { }
                    if (alive(a)) install(a, apk)
                }
                } finally { conn.disconnect() }
            } catch (e: Throwable) {
                CrashGuard.log(a, "updateDownload", e)
                main.post {
                    try { dialog.dismiss() } catch (_: Throwable) { }
                    if (alive(a))
                        toast(a, e.message?.let { "下载失败：$it" }
                            ?: "下载失败，检查网络后重试")
                }
            }
        }.start()
    }

    /** 用 PackageInstaller 会话安装（无需 FileProvider），
     *  状态回调到 MainActivity 的 onNewIntent 处理。 */
    private fun install(a: Activity, apk: File) {
        try {
            val installer = a.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(a.packageName)
            val sessionId = installer.createSession(params)
            // 记录自己创建的会话：状态回调只认这个 sessionId，
            // 外部伪造 ACTION_INSTALL_STATUS 带任意 EXTRA_INTENT
            // 骗 startActivity（意图重定向）会被直接忽略。
            prefs(a).edit().putInt(KEY_INSTALL_SESSION, sessionId).apply()
            installer.openSession(sessionId).use { session ->
                FileInputStream(apk).use { input ->
                    session.openWrite("lanjing.apk", 0, apk.length()).use { out ->
                        input.copyTo(out); session.fsync(out)
                    }
                }
                val intent = Intent(a, MainActivity::class.java).apply {
                    action = ACTION_INSTALL_STATUS
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val pi = PendingIntent.getActivity(a, sessionId, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        if (Build.VERSION.SDK_INT >= 31)
                            PendingIntent.FLAG_MUTABLE else 0)
                session.commit(pi.intentSender)
            }
            toast(a, "下载好了，打开安装…")
        } catch (e: Throwable) {
            CrashGuard.log(a, "updateInstall", e)
            if (alive(a)) toast(a, "打不开安装器，请稍后重试")
        }
    }

    private const val KEY_INSTALL_SESSION = "install_session_id"

    /** 确认 Intent 的目标确实是系统安装器（包名含 packageinstaller
     *  且为系统应用），不是外部塞进来的任意组件。解析不到/对不上
     *  一律丢弃，绝不无条件 startActivity(EXTRA_INTENT)。 */
    private fun isSystemInstaller(a: Activity, confirm: Intent): Boolean {
        val pm = a.packageManager
        val pkg = confirm.component?.packageName
            ?: confirm.`package`
            ?: try { pm.resolveActivity(confirm, 0)
                ?.activityInfo?.packageName } catch (e: Exception) { null }
            ?: return false
        if (!pkg.contains("packageinstaller")) return false
        return try {
            val flags = pm.getApplicationInfo(pkg, 0).flags
            flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
        } catch (e: Exception) { false }
    }

    /** 安装确认校验没通过时的兜底：不静默失败。把已下载的更新包
     *  复制到下载目录（Android 10+ 经 MediaStore 免权限，旧系统存
     *  App 外部 Download 目录），提示用户手动安装并给出文件位置。 */
    private fun promptManualInstall(a: Activity) {
        prefs(a).edit().remove(KEY_INSTALL_SESSION).apply()
        val apk = try {
            File(a.cacheDir, "updates").listFiles()
                ?.filter { it.isFile && it.name.endsWith(".apk") }
                ?.maxByOrNull { it.lastModified() }
        } catch (e: Throwable) { null }
        if (apk == null) {
            toast(a, "无法自动打开安装确认，更新包不在了，" +
                "请重新检查更新下载后再手动安装")
            return
        }
        Thread {
            var where: String? = null
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Downloads.DISPLAY_NAME,
                            apk.name)
                        put(android.provider.MediaStore.Downloads.MIME_TYPE,
                            "application/vnd.android.package-archive")
                        put(android.provider.MediaStore.Downloads
                            .RELATIVE_PATH, "Download")
                        put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = a.contentResolver.insert(
                        android.provider.MediaStore.Downloads
                            .EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        a.contentResolver.openOutputStream(uri)?.use { out ->
                            FileInputStream(apk).use { it.copyTo(out) } }
                        values.clear()
                        values.put(android.provider.MediaStore.Downloads
                            .IS_PENDING, 0)
                        a.contentResolver.update(uri, values, null, null)
                        var shown = apk.name
                        a.contentResolver.query(uri, arrayOf(
                            android.provider.MediaStore.Downloads.DISPLAY_NAME),
                            null, null, null)?.use { cur ->
                            if (cur.moveToFirst()) shown =
                                cur.getString(0) ?: apk.name }
                        where = "Download/$shown"
                    }
                }
                if (where == null) {
                    val dir = a.getExternalFilesDir(
                        android.os.Environment.DIRECTORY_DOWNLOADS)
                    if (dir != null) {
                        val dst = File(dir, apk.name)
                        FileInputStream(apk).use { input ->
                            FileOutputStream(dst).use { input.copyTo(it) } }
                        where = dst.absolutePath
                    }
                }
            } catch (e: Throwable) {
                CrashGuard.log(a, "promptManualInstall", e)
            }
            val loc = where ?: apk.absolutePath
            main.post {
                toast(a, "无法自动打开安装确认，" +
                    "请到下载目录手动安装更新包：$loc")
            }
        }.start()
    }

    /** MainActivity 收到安装状态回调时调用。返回 true 表示已处理。
     *  MainActivity 是 exported 的，任何应用都能发
     *  ACTION_INSTALL_STATUS，所以先校验 sessionId 是自己记录的
     *  安装会话，不匹配直接忽略（防意图重定向）。 */
    fun handleInstallStatus(a: Activity, intent: Intent?): Boolean {
        if (intent?.action != ACTION_INSTALL_STATUS) return false
        val recorded = prefs(a).getInt(KEY_INSTALL_SESSION, -1)
        val sessionId = intent.getIntExtra(
            PackageInstaller.EXTRA_SESSION_ID, -1)
        if (recorded < 0 || sessionId != recorded) return false
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // 待确认时会话应仍在自己的会话列表里
                val mine = try {
                    a.packageManager.packageInstaller.mySessions
                        .any { it.sessionId == sessionId }
                } catch (e: Exception) { false }
                if (!mine) { promptManualInstall(a); return true }
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null && isSystemInstaller(a, confirm)) try {
                    a.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    promptManualInstall(a)
                } else {
                    // 校验失败不静默：给手动安装路径
                    promptManualInstall(a)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                prefs(a).edit().remove(KEY_INSTALL_SESSION).apply()
                cleanUpdates(a)
                toast(a, "更新成功")
            }
            else -> {
                prefs(a).edit().remove(KEY_INSTALL_SESSION).apply()
                val msg = intent.getStringExtra(
                    PackageInstaller.EXTRA_STATUS_MESSAGE)
                toast(a, "安装未完成${if (msg.isNullOrBlank())"" else "：$msg"}")
            }
        }
        return true
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000; conn.readTimeout = 60000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "LanJingIsland-Android")
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            throw Exception("网络请求失败")
        }
        return conn
    }

    /** version.json 限 64KB 流式读，超限拒绝；用完 disconnect。 */
    private fun fetchText(url: String): String {
        val conn = open(url)
        try {
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(8 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    if (out.size() + n > MAX_JSON_BYTES)
                        throw Exception("更新信息过大")
                    out.write(buf, 0, n)
                }
            }
            return out.toString("UTF-8")
        } finally { conn.disconnect() }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(f).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf); if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun toast(a: Activity, s: String) {
        try { liquidToast(a.applicationContext, s, Toast.LENGTH_LONG).show() }
        catch (_: Throwable) { }
    }
}

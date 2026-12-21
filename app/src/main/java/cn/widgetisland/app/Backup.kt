package cn.widgetisland.app

import android.net.Uri
import android.util.Base64
import android.widget.Toast
import org.json.JSONObject
import java.io.File

// 备份导出/导入：全部偏好（含实例单独设置）+ 自选照片/抠图，JSON 文件。
// 导入先全量校验再覆盖，坏备份不毁现有数据；照片名严格正则防路径穿越。

/** 导出备份：全部偏好（含实例单独设置）+ 自选照片/抠图，JSON 文件。 */
internal fun MainActivity.exportBackup(uri: Uri) {
    Thread {
        var msg = "备份导出失败"
        try {
            val root = JSONObject()
            root.put("app", "lanjing-island")
            root.put("backupVersion", 1)
            root.put("exportedAt", System.currentTimeMillis())
            val prefsJson = JSONObject()
            for ((k, v) in rawPrefs(this).all) {
                // 已删组件（快捷面板/堆叠/吧唧/签名）的旧键不进新备份
                if (listOf("stack_", "baji_", "signature_").any {
                        k.substringBefore("@").startsWith(it) } ||
                    k.substringBefore("@") in setOf("size_shortcut",
                        "size_stack", "size_baji", "size_signature")) continue
                val item = JSONObject()
                when (v) {
                    is String -> { item.put("t", "s"); item.put("v", v) }
                    is Boolean -> { item.put("t", "b"); item.put("v", v) }
                    is Int -> { item.put("t", "i"); item.put("v", v) }
                    is Long -> { item.put("t", "l"); item.put("v", v) }
                    is Float -> { item.put("t", "f"); item.put("v", v.toDouble()) }
                    is Set<*> -> {
                        item.put("t", "set")
                        item.put("v", org.json.JSONArray(
                            v.map { it.toString() })) }
                    else -> continue
                }
                prefsJson.put(k, item)
            }
            // 决策转盘：旧版数据还没迁移时，把全局选项/上次结果
            // 以新键补进备份（实例单独的旧键原样保留，导入后
            // 读取时按实例迁移）；已迁移的 dec_options/dec_result/
            // dec_palette/dec_history 本就在全部偏好里
            if (!prefsJson.has("dec_options")) {
                val st = decisionState(this)
                fun putStr(k: String, v: String) {
                    prefsJson.put(k, JSONObject().put("t", "s").put("v", v)) }
                putStr("dec_options", st.options.joinToString("\n"))
                putStr("dec_title", st.title)
                putStr("dec_result", st.result)
                putStr("dec_palette", st.palette)
            }
            root.put("prefs", prefsJson)
            val filesJson = JSONObject()
            customPhotos(this).forEach { f ->
                filesJson.put("photos/" + f.name,
                    Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)) }
            java.io.File(filesDir, "widget_bg").listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".jpg"))
                    filesJson.put("widget_bg/" + f.name,
                        Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)) }
            val matted = mattedFile(this)
            if (matted.isFile) filesJson.put("matted.png",
                Base64.encodeToString(matted.readBytes(), Base64.NO_WRAP))
            root.put("files", filesJson)
            contentResolver.openOutputStream(uri)?.use {
                it.write(root.toString().toByteArray(Charsets.UTF_8)) }
                ?: throw Exception("打不开目标文件")
            msg = "备份已导出"
        } catch (e: Throwable) { CrashGuard.log(this, "exportBackup", e) }
        runOnUiThread {
            if (!isFinishing && !isDestroyed)
                liquidToast(this, msg, Toast.LENGTH_LONG).show() }
    }.start()
}

/** 导入备份：覆盖全部偏好与自选照片，然后刷新组件。 */
internal fun MainActivity.importBackup(uri: Uri) {
    Thread {
        var msg = "备份导入失败，确认选的是蓝鲸小岛备份文件"
        try {
            // 流式读入并限 32MB：超限边读边拒，不一次性把
            // 64MB 字符串读进内存（照片已压缩，正常备份远小于此）
            val input = contentResolver.openInputStream(uri)
                ?: throw Exception("打不开备份文件")
            val bytes = input.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = stream.read(buf); if (n < 0) break
                    if (out.size() + n > 32 * 1024 * 1024)
                        throw Exception("备份文件过大")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            val root = JSONObject(String(bytes, Charsets.UTF_8))
            if (root.optString("app") != "lanjing-island")
                throw Exception("不是蓝鲸小岛备份")
            val prefsJson = root.getJSONObject("prefs")
            // 先全量校验/解码，全部通过才覆盖：坏备份不能把现有
            // 设置和照片先删了再失败。照片名严格正则，防路径穿越
            // （photos/photo_../../x.jpg 这类名字一律拒绝）。
            val filesJson = root.optJSONObject("files")
            val decoded = mutableListOf<Pair<java.io.File, ByteArray>>()
            if (filesJson != null && filesJson.length() > 64)
                throw Exception("备份文件过多")
            if (filesJson != null) {
                val fk = filesJson.keys()
                while (fk.hasNext()) {
                    val name = fk.next()
                    val dest = when {
                        name.matches(Regex(
                            "photos/photo_[A-Za-z0-9_-]+\\.jpg")) ->
                            java.io.File(photoDir(this),
                                name.removePrefix("photos/"))
                        name.matches(Regex(
                            "widget_bg/bg_(default|[0-9]+)\\.jpg")) ->
                            java.io.File(filesDir, name)
                        name == "matted.png" -> mattedFile(this)
                        else -> throw Exception("备份里有非法文件名")
                    }
                    val bytes = Base64.decode(
                        filesJson.optString(name), Base64.NO_WRAP)
                    if (bytes.size > 32 * 1024 * 1024)
                        throw Exception("备份图片过大")
                    decoded.add(dest to bytes)
                }
            }
            // prefs 值类型先验一遍，避免 clear 后中途抛错；
            // 已知数值/布尔键类型不对整单拒绝（坏备份不能打成启动崩溃）
            val intKeys = setOf("ui_tab", "theme_accent", "palette_c1",
                "palette_c2", "skin_corner", "step_today",
                "last_placed_count", "dec_idx", "dec_count")
            val boolKeys = setOf("onboarded", "palette_on",
                "random_desk_hinted", "update_auto")
            // 设备相关键不导入：更新地址/旧添加判定/桌面组件数量/步数基准换机即失效
            // 已删组件（快捷面板/堆叠/吧唧/签名）的旧键导入时丢弃
            val dropKeys = setOf("size_shortcut", "size_stack",
                "size_baji", "size_signature",
                "update_url", "pin_unsupported",
                "pin_misses", "last_placed_count", "step_base",
                "step_last_total",
                "step_day", "step_today", "crash_seen")
            val pk = prefsJson.keys()
            while (pk.hasNext()) {
                val key = pk.next()
                val item = prefsJson.getJSONObject(key)
                val t = item.optString("t")
                if (t !in setOf("s", "b", "i", "l", "f", "set"))
                    throw Exception("备份设置格式不对")
                val baseKey = key.substringBefore("@")
                if (baseKey in intKeys && t != "i")
                    throw Exception("备份设置格式不对")
                if (baseKey in boolKeys && t != "b")
                    throw Exception("备份设置格式不对")
                if (baseKey in setOf("dec_last_spin", "dec_spin_until") && t != "l")
                    throw Exception("备份设置格式不对")
                if (baseKey == "dec_wheel_angle" && t != "f")
                    throw Exception("备份设置格式不对")
            }
            val e = rawPrefs(this).edit().clear()
            val keys = prefsJson.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                // update_url 等设备相关 update_ 键不导入，
                // 但 update_auto 是用户开关，照常恢复
                if (listOf("stack_", "baji_", "signature_").any {
                        k.substringBefore("@").startsWith(it) } ||
                    k.substringBefore("@") in dropKeys ||
                    (k.startsWith("update_") && k != "update_auto")) continue
                val item = prefsJson.getJSONObject(k)
                when (item.optString("t")) {
                    "s" -> e.putString(k, item.optString("v"))
                    "b" -> e.putBoolean(k, item.optBoolean("v"))
                    "i" -> e.putInt(k, item.optInt("v"))
                    "l" -> e.putLong(k, item.optLong("v"))
                    "f" -> e.putFloat(k, item.optDouble("v").toFloat())
                    "set" -> {
                        val arr = item.optJSONArray("v")
                        val set = mutableSetOf<String>()
                        if (arr != null) for (i in 0 until arr.length())
                            set.add(arr.optString(i))
                        e.putStringSet(k, set) }
                }
            }
            e.commit()
            // 照片：校验已全过，先清旧的再写备份里的
            photoDir(this).listFiles()?.forEach { it.delete() }
            java.io.File(filesDir, "widget_bg").listFiles()
                ?.forEach { it.delete() }
            decoded.forEach { (dest, bytes) ->
                dest.parentFile?.mkdirs(); dest.writeBytes(bytes) }
            msg = "备份已恢复，设置和照片都回来了"
        } catch (e: Throwable) { CrashGuard.log(this, "importBackup", e) }
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                refreshAll(this); showTab(3, false)
                liquidToast(this, msg, Toast.LENGTH_LONG).show() } }
    }.start()
}


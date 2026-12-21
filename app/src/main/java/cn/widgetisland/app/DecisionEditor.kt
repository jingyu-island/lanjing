package cn.widgetisland.app

import android.graphics.Color
import android.view.Gravity
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast

// 决策转盘编辑：预设一键套用、选项 2-8 个增删改、转盘配色。
// 全部按组件实例保存（ScopedPrefs）；instanceId=-1 时是全局默认，
// 新添加的转盘继承，桌面已单独设过的实例不受影响。
// 照片背景不在这里重复造入口：详情/配置页上方已有通用
// 「用自己的照片」，决策组件同样支持（widget_bg 层）。

internal fun MainActivity.decisionEditorControls(
    instanceId: Int, refresh: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val state = withWidgetInstance(instanceId) { decisionState(this@decisionEditorControls) }
        addView(label("转盘选项（2–8 个）", 13f, ink, true)
            .apply { setPadding(0, dp(16), 0, dp(9)) })
        addView(label("预设一键套用，套用后还能逐个改。",
            12f, gray).apply { setPadding(0, 0, 0, dp(9)) })
        addView(chipRow(DECISION_PRESETS,
            DECISION_PRESETS.firstOrNull { it.second == state.title }?.first ?: "") { key ->
            withWidgetInstance(instanceId) {
                saveDecisionOptions(this@decisionEditorControls,
                    decisionPresetName(key), decisionPresetOptions(key)) }
            refreshAll(this@decisionEditorControls); refresh() })
        addView(listRow("编辑转盘选项", 17, accent(this@decisionEditorControls),
            trailing = "${state.options.size} 个") {
            editDecisionOptions(instanceId, refresh)
        }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(58))
            .apply { topMargin = dp(12) } })
        addView(label("转盘配色", 13f, ink, true)
            .apply { setPadding(0, dp(16), 0, dp(9)) })
        // 配色预览：四套各一张小转盘，点哪套用哪套
        val paletteRow = row()
        DECISION_PALETTES.forEach { (key, name) ->
            val cell = LinearLayout(this@decisionEditorControls).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(6), dp(6), dp(6), dp(6))
                if (state.palette == key)
                    background = liquidCard(16, bands = false)
                elevation = 0f; outlineProvider = null
                layoutParams = LinearLayout.LayoutParams(-2, -2)
                    .apply { rightMargin = dp(8) }
                contentDescription = "转盘配色$name" +
                    if (state.palette == key) "，当前使用" else ""
                addView(ImageView(this@decisionEditorControls).apply {
                    setImageBitmap(decisionWheelBitmap(8, 0f, 120, key))
                    layoutParams = LinearLayout.LayoutParams(dp(56), dp(56)) })
                addView(label(name, 12.5f,
                    if (state.palette == key) ink else gray,
                    state.palette == key).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(4), 0, 0) })
                press(this)
                setOnClickListener {
                    withWidgetInstance(instanceId) {
                        prefs(this@decisionEditorControls).edit()
                            .putString("dec_palette", key).apply() }
                    refreshAll(this@decisionEditorControls); refresh() }
            }
            paletteRow.addView(cell)
        }
        addView(hScroll(paletteRow))
        val history = withWidgetInstance(instanceId) {
            prefs(this@decisionEditorControls).getString("dec_history", "") ?: "" }
        if (history.isNotBlank()) addView(label(
            "最近抽到：\n$history", 12.5f, gray).apply {
            setPadding(0, dp(10), 0, 0); setLineSpacing(0f, 1.45f) })
    }

/** 选项增删改弹窗：每行一个选项 + 删除，底部添加（最多 8 个）；
 *  停输 1 秒/失焦自动保存，少于 2 个也保存，桌面显示
 *  「先去添加选项」点回这里。 */
internal fun MainActivity.editDecisionOptions(
    instanceId: Int, after: () -> Unit) {
    val state = withWidgetInstance(instanceId) { decisionState(this) }
    var title = state.title
    val options = state.options.toMutableList()
    if (options.isEmpty()) options.add("")
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(14), dp(22), dp(4)) }
    val rowsBox = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL }
    lateinit var rebuildRows: () -> Unit
    var lastSaved = options.map { it.trim() }.filter { it.isNotEmpty() }
    fun save(notify: Boolean) {
        val clean = options.map { it.trim() }
            .filter { it.isNotEmpty() }.take(8)
        if (clean == lastSaved && title == state.title) return
        withWidgetInstance(instanceId) {
            saveDecisionOptions(this@editDecisionOptions, title, clean) }
        refreshAll(this)
        lastSaved = clean
        if (notify) liquidToast(this,
            if (clean.size < 2) "已保存，至少 2 个选项才能转"
            else "已自动保存", Toast.LENGTH_SHORT).show()
    }
    rebuildRows = {
        rowsBox.removeAllViews()
        options.forEachIndexed { i, text ->
            val line = row().apply {
                layoutParams = LinearLayout.LayoutParams(-1, -2)
                    .apply { bottomMargin = dp(10) } }
            val input = EditText(this).apply {
                setText(text)
                hint = "选项 ${i + 1}"
                textSize = 15f; setTextColor(ink); setHintTextColor(faint)
                background = inputBg()
                setPadding(dp(16), dp(13), dp(16), dp(13))
                setSingleLine(true)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(t: android.text.Editable?) {
                        if (i in options.indices)
                            options[i] = t?.toString() ?: "" }
                    override fun beforeTextChanged(a: CharSequence?,
                        b: Int, c: Int, d: Int) {}
                    override fun onTextChanged(a: CharSequence?,
                        b: Int, c: Int, d: Int) {} })
                autosaveOnIdle { save(true) }
            }
            line.addView(input)
            line.addView(pill("删除", Color.parseColor("#E5484D")) {
                if (options.size > 1) {
                    options.removeAt(i); save(true); rebuildRows()
                } else {
                    options[0] = ""; save(true); rebuildRows() }
            }.apply { layoutParams = LinearLayout.LayoutParams(-2, dp(48))
                .apply { leftMargin = dp(10) } })
            rowsBox.addView(line)
        }
        val count = options.map { it.trim() }.count { it.isNotEmpty() }
        rowsBox.addView(label(
            "现在 $count 个选项" +
                if (count < 2) "，至少 2 个才能转" else "，最多 8 个",
            12.5f, gray).apply { setPadding(0, dp(2), 0, dp(10)) })
        if (options.size < 8) rowsBox.addView(
            pill("＋ 添加一个选项", accent(this)) {
                options.add(""); rebuildRows()
            }.apply { layoutParams = LinearLayout.LayoutParams(-1, dp(50)) })
    }
    root.addView(label("预设", 13f, gray, true))
    root.addView(chipRow(DECISION_PRESETS,
        DECISION_PRESETS.firstOrNull { it.second == title }?.first ?: "") { key ->
        title = decisionPresetName(key)
        options.clear(); options.addAll(decisionPresetOptions(key))
        save(true); rebuildRows() })
    root.addView(label("我的选项", 13f, gray, true)
        .apply { setPadding(0, dp(14), 0, dp(9)) })
    root.addView(rowsBox)
    rebuildRows()
    var afterCalled = false
    val dialog = LiquidAlertBuilder(this).setTitle("编辑转盘选项")
        .setView(pageScroll(root))
        .setPositiveButton("完成") { _, _ ->
            save(true)
            if (!afterCalled) { afterCalled = true; after() } }
        .setNegativeButton("关闭") { _, _ ->
            save(true)
            if (!afterCalled) { afterCalled = true; after() } }
        .create()
    dialog.setOnDismissListener { save(false) }
    dialog.show()
}

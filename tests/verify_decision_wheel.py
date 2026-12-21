#!/usr/bin/env python3
"""决策转盘回归：2×2、位图、goAsync 渐慢、3 秒防连点、
选项 2-8 增删改/预设/按实例保存、配色、照片背景、
备份与旧数据迁移。"""
import pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
def read(p): return (root / p).read_text()
checks = []
def ck(name, cond): checks.append((name, bool(cond)))

wheel = read("app/src/main/java/cn/widgetisland/app/DecisionWheel.kt")
daily = read("app/src/main/java/cn/widgetisland/app/WidgetsDaily.kt")
layout = read("app/src/main/res/layout/widget_decision.xml")
provider = read("app/src/main/res/xml/widget_decision.xml")
preview = read("app/src/main/java/cn/widgetisland/app/PreviewPage.kt")
main = read("app/src/main/java/cn/widgetisland/app/MainActivity.kt")
editor = read("app/src/main/java/cn/widgetisland/app/DecisionEditor.kt")
detail = read("app/src/main/java/cn/widgetisland/app/DetailEditors.kt")
backup = read("app/src/main/java/cn/widgetisland/app/Backup.kt")
core = read("app/src/main/java/cn/widgetisland/app/WidgetCore.kt")

ck("转盘位图约200px", "sizePx: Int = 200" in wheel)
ck("扇区不写文字", "drawText" not in wheel)
ck("顶部指针", "顶部指针" in wheel and "pointer" in wheel)
ck("结果格对齐指针角度", "decisionWheelAngleFor" in wheel)
ck("布局有转盘图", "@+id/dec_wheel" in layout)
ck("布局结果大字", "@+id/dec_result" in layout and "点我抽一个" in layout)
ck("provider 只2x2不可拉伸",
   'targetCellWidth="2"' in provider and 'targetCellHeight="2"' in provider
   and 'resizeMode="none"' in provider)
ck("规格选项只2x2", 'w.id == "decision") listOf("2×2")' in main)
ck("先定结果再转", daily.index("先随机确定结果") < daily.index("goAsync()"))
ck("goAsync渐慢6帧", "goAsync()" in daily and "90, 110, 140, 180, 240, 320" in daily)
ck("3秒忽略重复点击", "dec_last_spin" in daily and "< 3000L" in daily)
ck("转动中文字", "转动中…" in daily)
ck("限流兜底显示结果", "启动器限流" in daily and "dec_spin_until" in daily)
ck("不开Service不加闹钟", "startService" not in daily.split("class DecisionWidget")[1].split("class LotteryWidget")[0])
ck("预览同转盘位图", "decisionWheelBitmap(list.size, angle, palette = state.palette)" in preview)
ck("桌面同转盘位图", "decisionWheelBitmap(list.size, angle, palette = state.palette)" in daily)

ck("四套配色", all(k in wheel for k in
   ["rainbow", "ocean", "peach", "grape", "DECISION_PALETTES"]))
ck("预设四种", all(k in wheel for k in
   ["吃什么", "喝什么", "做什么", "去哪玩", "DECISION_PRESETS"]))
ck("选项上限8", "take(8)" in wheel and "options.size < 8" in editor)
ck("编辑增删改", all(k in editor for k in
   ["editDecisionOptions", "删除", "添加一个选项", "autosaveOnIdle"]))
ck("按实例保存", "withWidgetInstance(instanceId)" in editor
   and "dec_options" in wheel)
ck("少于2显示添加", "先去添加选项" in daily
   and 'openContentEdit(c, "decision", 64)' in daily)
ck("照片背景入口", "bgControls" in detail and "@+id/widget_bg" in layout)
ck("备份含选项结果", all(k in backup for k in
   ["dec_options", "dec_result", "dec_palette"]))
ck("旧数据迁移", all(k in wheel for k in
   ["decision_cat", "decision_custom", "dec_idx", "旧版迁移"]))
ck("结果落盘", 'putString("dec_result", list[idx])' in daily)

ck("背景跟配色四套", all(k in wheel for k in
   ["decisionBgColors", "0xFF073B5E", "0xFF9A3412", "0xFF4C1D95"]))
ck("桌面背景跟配色照片优先", "decisionBgColors(" in core
   and core.index("hasBg ->") < core.index("decisionBgColors("))
ck("预览背景跟配色照片优先", "decisionBgColors(p.getString" in preview
   and "bgFile == null" in preview)
bad = [n for n, ok in checks if not ok]
for n, ok in checks:
    print(("PASS " if ok else "FAIL ") + n)
sys.exit(1 if bad else 0)

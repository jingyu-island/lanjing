#!/usr/bin/env python3
"""自定义背景图 + 年月快速选择验证（静态检查 + 日期逻辑镜像）。"""
import calendar
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/cn/widgetisland/app"
LAY = ROOT / "app/src/main/res/layout"
fails = []

def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok:
        fails.append(name)

def read(p):
    return p.read_text(encoding="utf-8")

widgets = "\n".join(read(SRC / n) for n in ["WidgetCore.kt","BaseWidget.kt","WidgetsBasic.kt","PomodoroWidget.kt","WidgetsLife.kt","WidgetsDaily.kt","LoveWidget.kt"])
detail = read(SRC / "DetailEditors.kt")
main = read(SRC / "MainActivity.kt") + read(SRC / "Backup.kt")
preview = read(SRC / "PreviewPage.kt")
datepick = read(SRC / "DatePick.kt")

# 1) 每个组件布局都有背景图层（鲸鱼宠物透明底例外，不套底板）
layouts = [f for f in sorted(LAY.glob("widget_*.xml"))
           if f.name != "widget_whale.xml"]
check("21个布局都有widget_bg图层（鲸鱼透明底除外）",
      len(layouts) == 21 and all("widget_bg" in read(f) for f in layouts))
check("背景图层默认gone", all(
    'android:id="@+id/widget_bg"' in read(f) and
    'android:visibility="gone"' in read(f) for f in layouts))

# 2) 渲染：实例作用域 pref、压暗、白字、文件不存在回落
check("widget_bg_file实例作用域读取", "widget_bg_file" in widgets
      and "fun widgetBgFile" in widgets and '".."' in widgets)
check("背景压暗保可读", "0x66000000" in widgets)
check("有背景文字转白", "val light = !hasBg" in widgets)
check("safeViews铺背景", "applyWidgetBg(c, it, wDp, hDp)" in widgets)
check("字体大字有背景转白", "if (hasWidgetBg(c)) return false" in widgets)

# 3) 入口显眼：设置页预览正下方 + 详情页；专选/池选/移除齐全
check("设置页预览下有背景入口",
      "onTap = { rebuild() }))" in detail
      and "root.addView(demoSection(w, wid))" in detail
      and "root.addView(bgControls(wid" in detail)
check("详情页有背景入口", "bgControls(-1" in detail)
for txt in ["从相册选一张照片", "从相册换一张照片", "从已选照片选", "移除照片",
            "只影响这一个组件"]:
    check(f"入口文案:{txt}", txt in detail)
check("选图单选落盘widget_bg", "pickWidgetBg" in main
      and "saveWidgetBgBitmap" in main and '"widget_bg/$name"' in main)
check("预览同步背景+压暗", "widgetBgFile(this@preview)" in preview
      and "#66000000" in preview and "previewHasBg" in preview)
check("备份含背景图", '"widget_bg/" + f.name' in main
      and "widget_bg/bg_(default|" in main)
check("删组件清背景文件",
      'widget_bg/bg_$widgetId.jpg' in read(SRC / "Foundation.kt"))

# 4) 日期快速选择：年月跳转、无滚轮 DatePicker
check("无DatePickerDialog实际调用",
      not re.search(r"DatePickerDialog\(this", main + detail))
check("纪念日用快速选择且限未来", "pickDateFast(\"开始的那天\"" in main
      and "maxMillis = System.currentTimeMillis()" in main)
check("倒数日用快速选择", "pickDateFast(\"目标日期\"" in detail)
for txt in ["点年份直接选", "点月份直接选", "年 ▾", "月 ▾"]:
    check(f"年月跳转:{txt}", txt in datepick)

# 5) 日期逻辑镜像：月首偏移（周一为首列）与每月天数
def offset(y, m):  # m 1-12
    return calendar.monthrange(y, m)[0]  # 周一=0，与 Kotlin 换算一致

check("2024-02 29天", calendar.monthrange(2024, 2)[1] == 29)
check("2023-02 28天", calendar.monthrange(2023, 2)[1] == 28)
check("2026-12-01周二偏移1", offset(2026, 12) == 1)
check("2024-06-01周六偏移5", offset(2024, 6) == 5)
# 6行x7列足够装下任意月份
check("6x7网格够用", all(
    offset(y, m) + calendar.monthrange(y, m)[1] <= 42
    for y in range(1950, 2101) for m in range(1, 13)))

# 6) 版本保持 v1.0 code1
ver = read(ROOT / "version.properties")
check("版本v1.0 code1", "versionCode=1" in ver and "versionName=1.0" in ver)

print()
if fails:
    print(f"{len(fails)} FAIL: {fails}")
    sys.exit(1)
print("ALL PASS")

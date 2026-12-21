#!/usr/bin/env python3
"""阶段二三四代码级验证：静态检查（无模拟器时用）。"""
import pathlib, re, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/cn/widgetisland/app"
LAY = ROOT / "app/src/main/res/layout"
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)
def read(n): return (SRC / n).read_text()
allkt = "\n".join(p.read_text() for p in SRC.glob("*.kt"))
widgets = "\n".join(read(n) for n in ["WidgetCore.kt","BaseWidget.kt","WidgetsBasic.kt","PomodoroWidget.kt","WidgetsLife.kt","WidgetsDaily.kt","LoveWidget.kt"])
main = read("MainActivity.kt")

# 阶段二（阶段一已做，核对不回退）
check("实例单独保存:ScopedPrefs作用域", "class ScopedPrefs" in read("Foundation.kt") and "@" in read("Foundation.kt"))
check("旧数据回落:scoped读不到读全局", "raw.getString(key" in read("Foundation.kt") or "fallback" in read("Foundation.kt").lower() or "回落" in read("Foundation.kt"))
check("去模板壳:无TemplateWidget", "TemplateWidget" not in allkt)
check("功能内选规格:sizeChips+规格列表", "sizeChips" in main and "1×2" in main and "4×4" in main)
check("布局连续缩放:applySize factor", all(k in widgets for k in ["factor", "applySize", "rescaleFontBitmaps"]))
check("点组件直达编辑:edit_widget_id", "edit_widget_id" in allkt)
check("天气自动更新:每小时调度", "scheduleWeatherRefresh" in allkt and "3600_000" in allkt)
check("城市可搜索:地理编码", "geocoding-api" in allkt)
check("不展示假数据:布局无86%/假歌名", "86%" not in "".join(p.read_text() for p in LAY.glob("*.xml"))
      and "海岛晚风" not in "".join(p.read_text() for p in LAY.glob("*.xml")))
check("数据导出导入", "exportBackup" in allkt and "importBackup" in allkt)

# 阶段三 UI
check("组件液态玻璃风格已删", '"glass" to' not in read("MainActivity.kt") and "frostedPreviewBitmap" not in read("PreviewPage.kt"))
check("小尺寸/大字体不裁切:fontScale补偿", "fontScale" in widgets and "fontScale" in read("PreviewPage.kt"))
check("布局限行省略", all("ellipsize" in p.read_text() for p in LAY.glob("widget_*.xml")))
check("风格层次:数值/标题/说明三档色", all(k in widgets for k in ["valueIds", "titleIds", "subIds"]))
check("删红黄绿圆点", "FF5F57" not in allkt)
check("头图左文右鲸176dp无标签胶囊", "dp(176)" in read("LibraryPage.kt") and "mascotImage" in read("LibraryPage.kt") and "5 风格" not in read("LibraryPage.kt"))
# UI 标题无 emoji（内容型食物/贴纸/宠物除外）
ui_emoji = []
for p in SRC.glob("*.kt"):
    for i, l in enumerate(p.read_text().splitlines(), 1):
        if any(k in l for k in ("FOODS","WEEKENDS","FORTUNES","STICKERS","OCEAN_SCENES","baji","pet","hint =","hunger","ifBlank")): continue
        if p.name in ("ShellContent.kt", "DemoAnim.kt"): continue  # 内容库/动画里的内容型 emoji
        if re.search(r'[\U0001F300-\U0001FAFF]', l): ui_emoji.append(f"{p.name}:{i}")
check(f"UI无emoji残留{ui_emoji[:5]}", not ui_emoji)
check("线条图标统一", "LineIcon" in main)

# 阶段四
check("versionCode唯一来源", (ROOT/"version.properties").exists() and "version.properties" in (ROOT/"build.sh").read_text())
check("更新源隐藏:无高级设置按钮+长按展开", "高级设置" not in allkt and "setOnLongClickListener" in read("MinePage.kt"))
check("MainActivity拆分<=1100行", len(main.splitlines()) <= 1100)
for f in ["DetailEditors.kt","PreviewPage.kt","LibraryPage.kt","DeskThemePage.kt","MinePage.kt"]:
    check(f"拆分文件{f}存在", (SRC/f).exists() and len(read(f).splitlines()) > 100)
check("签名密钥保留", (ROOT/"build/debug.keystore").exists())
check("组件数26(弹幕灵动岛快捷面板堆叠吧唧签名已删)", main.count('W("') == 26)

print(f"\n{len(fails)} FAIL" if fails else "\nALL PASS")
sys.exit(1 if fails else 0)

#!/usr/bin/env python3
"""半透明 LiquidGlassDrawable 背景控件不得带系统 elevation。

系统阴影会透进半透明玻璃，在文字后形成浅白矩形（真机实锤，
底栏横条同源）。运行时遍历审计见截图工具 ShotGlassElevationTest；
这里做静态防回归：非零 elevation 只允许出现在不透明/渐变背景处。
"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
src = root / "app/src/main/java/cn/widgetisland/app"
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)

# 允许非零 elevation 的位置（背景均非 LiquidGlassDrawable）：
# DeskThemePage 手机框 grad 不透明渐变；ManualAddGuide 提示卡不透明；
# Palette 预览渐变/色点 oval；PreviewPage 组件预览资源渐变；
# Skins 皮肤卡渐变。
allowed = {
    ("DeskThemePage.kt", "elevation = dp(6).toFloat()"),
    ("ManualAddGuide.kt", "elevation = dp(10).toFloat()"),
    ("Palette.kt", "elevation = dp(3).toFloat()"),
    ("Palette.kt", "elevation = dp(1).toFloat()"),
    ("PreviewPage.kt", "elevation = dp(3).toFloat()"),
    ("Skins.kt", "elevation = dp(7).toFloat()"),
    ("Skins.kt", "elevation = dp(3).toFloat()"),
}
bad = []
for p in sorted(src.glob("*.kt")):
    for i, line in enumerate(p.read_text().splitlines(), 1):
        m = re.search(r"(?:^|\s)(?:\w+\.)?elevation = (.+?)(?:;|$| })", line)
        if not m:
            continue
        val = m.group(1).strip()
        if val == "0f":
            continue
        key = (p.name, "elevation = " + val)
        if key not in allowed:
            bad.append(f"{p.name}:{i} {line.strip()}")
check("非零elevation只在非玻璃背景处", not bad)
for b in bad:
    print("  BAD " + b)

main = (src / "MainActivity.kt").read_text()
check("pill/chip elevation=0且无outline",
      main.count("elevation = 0f; outlineProvider = null") >= 2
      and "dp(if (bg == softFill" not in main)
uibits = (src / "UiBits.kt").read_text()
check("listRow elevation=0", "background = liquidCard(17, bands = false)\n"
      "    elevation = 0f; outlineProvider = null" in uibits)
glass = (src / "LiquidGlass.kt").read_text()
check("getOutline半径与draw一致且带alpha",
      "minOf(cornerPx, bounds.height() / 2f)" in glass
      and "outline.alpha = alphaMul / 255f" in glass
      and "outline.setRoundRect(bounds, cornerPx)" not in glass)
print("ALL PASS" if not fails else f"{len(fails)} FAIL")
sys.exit(1 if fails else 0)

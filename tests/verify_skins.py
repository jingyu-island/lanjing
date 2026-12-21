#!/usr/bin/env python3
"""皮肤预设系统静态验证：预设合法、一键写全参数、圆角真生效、布局密度已砍。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
src = root / "app/src/main/java/cn/widgetisland/app"
skins = (src / "Skins.kt").read_text()
core = (src / "WidgetCore.kt").read_text()
preview = (src / "PreviewPage.kt").read_text()
theme = (src / "DeskThemePage.kt").read_text()
found = (src / "Foundation.kt").read_text()
palette = (src / "Palette.kt").read_text()
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)

presets = re.findall(r'SkinPreset\("(\w+)", "([^"]+)", "[^"]+", "(\w+)",\s*0x[0-9A-Fa-f]+\.toInt\(\), "(\w+)", "(\w+)", (\d+)\)', skins)
check("预设>=12套", len(presets) >= 12)
check("预设id唯一", len({p[0] for p in presets}) == len(presets))
check("风格合法且无液态玻璃皮肤", all(p[2] in {"white","gradient","pastel","dark"} for p in presets) and "液态玻璃" not in [p[1] for p in presets])
check("字体合法", all(p[3] in {"sans","wenkai","notoserif","mashan","zcool","zhimang","mono"} for p in presets))
check("表盘合法", all(p[4] in {"ocean","minimal","pink","dark","sunset"} for p in presets))
check("预设圆角只用新四档", all(int(p[5]) in {28,38,48,60} for p in presets))
check("圆角四档间距明显", "val CORNER_OPTIONS = listOf(28, 38, 48, 60)" in skins)
check("旧圆角存量映射新档", all(x in skins for x in ["32 -> 38", "36 -> 48", "40 -> 60"])
      and "normalizeCornerDp(prefs(c).getInt(\"skin_corner\", 28))" in skins)
check("圆角选项图四档不同形", "cornerRadius = dpFloat(value / 4f)" in skins
      and "LinearLayout.LayoutParams(dp(48), dp(32))" in skins
      and "(value - 20)" not in skins)
check("圆角区有真实组件预览", "preview(widgets[0], 144" in skins
      and "exactWDp = 144, exactHDp = 144, sampleData = true" in skins
      and 'tag = "cornerPreview"' in skins)
check("随机圆角用新四档", "val corners = CORNER_OPTIONS" in skins)
check("布局密度已砍", "skinDensity" not in skins and "skinPadExtraDp" not in skins+core+preview+palette and '"布局"' not in skins)
check("组合不重样", len({p[2:] for p in presets}) == len(presets))
for key in ["skin_id","widget_style","theme_accent","palette_on","palette_base",
            "palette_c1","palette_c2","font_family","dial_style",
            "skin_corner"]:
    check(f"applySkin写{key}", f'"{key}"' in skins)
check("随机组合存在", "fun randomSkin" in skins and "随机组合一套" in skins)
check("当前皮肤按参数匹配", "fun currentSkin" in skins)
check("全局键含皮肤参数", all(k in found for k in
      ['"skin_id"','"skin_corner"']) and '"skin_density"' not in found)
check("桌面圆角生效", "skinBgBitmap(c, style, corner, widthDp, heightDp)" in core and "widgetCornerDp(c, widthDp, heightDp)" in core)
check("预览圆角生效", "widgetCornerDp(this, actualWdp0, actualH)" in preview and "cornerDp" in preview)
check("主题页有皮肤区", "buildSkinSection()" in theme)
check("默认圆角28不变样", 'getInt("skin_corner", 28)' in skins)
check("存量密度键迁移清除", 'e.remove("skin_density")' in skins)

# 调色盘支持皮肤：选皮肤后滑杆只换颜色，保留其余参数
check("调色保留皮肤入口", "fun applyPaletteColor" in skins and "applyPaletteColor(this, candidate)" in palette)
check("调色不冲风格", "if (keepSkin) widgetStyle(c) else pal.style" in skins)
check("调色只写颜色键", all(k in skins.split("fun applyPaletteColor")[1].split("fun previewPalette")[0]
      for k in ['"theme_accent"','"palette_base"','"palette_c1"','"palette_c2"'])
      and '"font_family"' not in skins.split("fun applyPaletteColor")[1].split("fun previewPalette")[0]
      and '"skin_corner"' not in skins.split("fun applyPaletteColor")[1].split("fun previewPalette")[0])
check("预览按皮肤风格", "previewPalette(this, candidate)" in palette)
check("预览圆角字体跟皮肤", "widgetCornerDp(this, 140, 90)" in palette)
check("换色版皮肤显示", "fun recoloredSkin" in skins and "·换色" in skins)
check("选皮肤同步候选色", palette.count("paletteCandidate") >= 1 and "paletteCandidate = skin.base" in skins)
check("滑杆从基色起步", "palette_base" in palette.split("paletteCandidateColor")[1].split("buildPaletteSection")[0])
check("accent按亮度压暗保白字对比", "lum(colorOf(h, max(s, 0.45f), accentV)) > 0.30" in palette)
check("渐变浅端封顶0.72", "coerceIn(0.45f, 0.72f)" in palette)
check("皮肤取色单一来源", "fun styleBgColors" in skins
      and skins.count("styleBgColors(") >= 3
      and "styleBgColors" in preview and "styleBgColors" in palette)
check("桌面皮肤背景不退固定色", "widgetGradientBitmap(colors, stroke, widthDp, heightDp, corner)" in core and "setBackgroundColor\", 0" in core)
check("卡面主题色圆点如实预览", "setColor(pal.accent)" in skins)
check("薰衣草补位不重复", "lavender" in skins and "薰衣草" in skins)
check("旧液态玻璃皮肤迁移回落", "fun migrateRemovedSkin" in skins
      and '"frost"' in skins and "migrateRemovedSkin(this)" in skins)
print("ALL PASS" if not fails else f"{len(fails)} FAIL")
sys.exit(1 if fails else 0)

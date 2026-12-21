#!/usr/bin/env python3
"""全组件预览/桌面圆角边框一致：比例缩放、按占格生成、根底清透明。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
src = root / "app/src/main/java/cn/widgetisland/app"
skins = (src / "Skins.kt").read_text()
core = (src / "WidgetCore.kt").read_text()
preview = (src / "PreviewPage.kt").read_text()
base = (src / "BaseWidget.kt").read_text()
life = (src / "WidgetsLife.kt").read_text()
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)

check("圆角按短边比例", "minOf(widthDp, heightDp)" in skins
      and "/ 160f" in skins and "fun widgetCornerDp" in skins
      and "fun widgetBorderDp" in skins)
check("示图圆角下限28且四档拉开", "val CORNER_OPTIONS = listOf(28, 38, 48, 60)" in skins
      and "normalizeCornerDp" in skins and "\"12\" to" not in skins)
check("桌面背景按占格生成不裁角", "fun widgetGradientBitmap" in skins
      and "720f / maxOf(wDp, hDp)" in skins
      and "480; val h = 360" not in skins)
check("预览同比例圆角边框高光", "widgetCornerDp(this, actualWdp0, actualH)" in preview
      and "widgetBorderDp(actualWdp0, actualH)" in preview
      and "previewSheen(box, actualWdp0, actualH, cornerDp)" in preview)
check("桌面同比例圆角边框高光", "widgetCornerDp(c, widthDp, heightDp)" in core
      and "drawWidgetSheen(canvas" in skins
      and "drawWidgetSheen(canvas" in core)
check("根背景清透明不露浅白方框", core.count('setBackgroundColor", 0') >= 2)
check("实际占格传给背景", "widgetSizeDp(c, id)" in base
      and "applyStyle(c, it, javaClass.simpleName, wDp, hDp)" in base
      and "applyWidgetBg(c, it, wDp, hDp)" in base)
# 29 个套底板组件（鲸鱼宠物透明底除外）都有专属渐变色
mapped = set(re.findall(r'"(\w+Widget)" -> intArrayOf', core))
check("全组件渐变色映射>=25", len(mapped) >= 25)
layouts = list((root / "app/src/main/res/layout").glob("widget_*.xml"))
bg_layouts = [p for p in layouts if 'android:id="@+id/widget_bg"' in p.read_text()]
check("背景图层fitXY不裁圆角", bg_layouts and all(
    'android:id="@+id/widget_bg" android:layout_width="match_parent" '
    'android:layout_height="match_parent" android:scaleType="fitXY"'
    in p.read_text() for p in bg_layouts))
photo = (root / "app/src/main/res/layout/widget_photo.xml").read_text()
check("相框无内边距白框", 'android:padding="10dp"' not in photo
      and "widgetCornerDp(c, wDp, hDp)" in life)
check("圆角绝对封顶四档", "val CORNER_CAPS = mapOf(28 to 28f, 38 to 38f, 48 to 48f, 60 to 60f)" in skins
      and "minOf(60f, shortDp / 2f)" in skins)
check("时钟窄规格日期短写法", '"M/d EEE"' in base and '"M/d EEE"' in preview)
check("相框说明缩短自适应", "点我换一张" not in life and "R.id.photo_cap" in base)
check("海洋表盘走统一背景", "OceanWidget" in core and "AnalogWidget" in core
      and "paletteGradientBitmap" not in core)
print("ALL PASS" if not fails else f"{len(fails)} FAIL")
sys.exit(1 if fails else 0)

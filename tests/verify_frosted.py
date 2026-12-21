#!/usr/bin/env python3
"""真毛玻璃静态验证：模糊算法、壁纸裁切、底栏背景采样、预览同逻辑。"""
import pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
src = root / "app/src/main/java/cn/widgetisland/app"
frost = (src / "FrostedGlass.kt").read_text()
core = (src / "WidgetCore.kt").read_text()
main = (src / "MainActivity.kt").read_text()
preview = (src / "PreviewPage.kt").read_text()
desk = (src / "DeskThemePage.kt").read_text()
lib = (src / "LibraryPage.kt").read_text()
life = (src / "WidgetsLife.kt").read_text()
skins = (src / "Skins.kt").read_text()
palette = (src / "Palette.kt").read_text()
all_kt = "\n".join(p.read_text() for p in src.glob("*.kt"))
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)

check("盒式模糊三遍", "repeat(3)" in frost and "boxBlurPass" in frost)
check("降采样+提饱和", "createScaledBitmap" in frost and "setSaturation(1.28f)" in frost and "setSaturation(1.35f)" in frost)
check("居中裁切不拉伸", "fun centerCrop" in frost)
check("回落彩色场景", "glassSceneBitmap" in frost)
check("成品缓存防每分钟重算", "frostCached" in frost)
check("桌面无液态玻璃风格分支", "frostedWidgetBitmap" not in core and core.count('"glass"') == 1)
check("自选照片压暗锐图", "widgetBgBitmap(c, f, widthDp, heightDp)" in core)
check("底栏背景采样正身后", "captureBackdrop(content, navBar)" in frost and "source.draw(canvas)" in frost)
check("底栏预模糊不外溢", "createBlurEffect" not in frost and "setRenderEffect(null)" in frost and "rounded(backdrop" in frost)
check("低版本盒式模糊保底", "blurredBitmap(snapshot" in frost)
check("滚动刷新底栏", "addOnScrollChangedListener" in main)
check("预览无液态玻璃风格", "frostedPreviewBitmap" not in preview and '"glass"' not in preview)
check("预览圆角不被裁", preview.count("FIT_XY") >= 1)
check("Dock背景采样", "captureBackdrop(deskBgView, dockWrap)" in desk)
check("回顶部钮背景采样", "captureBackdrop(sv, topBtn)" in lib)
check("不新增壁纸权限", "READ_EXTERNAL_STORAGE" not in
      (root / "app/src/main/AndroidManifest.xml").read_text())
# 全 App 审计补齐（2026-12-18）：声称毛玻璃处必须真模糊
check("相框毛玻璃真模糊框", "fun frostedFrameBitmap" in frost
      and "blurredBitmap(cropped" in frost)
check("桌面相框毛玻璃生效", 'photo_style", "normal") == "frosted"' in life
      and "frostedFrameBitmap(bmp" in life)
check("预览相框毛玻璃生效", "frostedFrameFileBitmap" in preview
      and 'photo_style", "normal") == "frosted"' in preview)
check("皮肤/调色盘无液态玻璃风格", "frostedPreviewBitmap" not in skins
      and "frostedPreviewBitmap" not in palette
      and 'Triple("glass"' not in palette)
check("旧glass风格迁移渐变", "fun normalizeStyle" in core
      and 'k.startsWith("widget_style@")' in skins
      and 'e.putString(k, "gradient")' in skins)
check("无半透明玻璃drawable残留",
      not (root / "app/src/main/res/drawable/bg_glass.xml").exists()
      and not (root / "app/src/main/res/drawable/bg_style_glass.xml").exists()
      and "bg_style_glass" not in all_kt and "bg_glass" not in all_kt)
check("玻璃色罩必有模糊垫层", all_kt.count("glass(") >= 3
      and "captureBackdrop" in all_kt)
check("回顶部钮首现采样", "首现就采样" in lib)
check("Dock双采样", desk.count("captureBackdrop(deskBgView, dockWrap)") >= 2)
# 相框毛玻璃改强（2026-12-18）：整图强模糊铺满，清晰图缩到约六成居中带投影
check("相框整图强模糊", "max(w, h) * 0.13f" in frost)
check("相框清晰图缩小居中", "val insetW = w * 0.64f" in frost
      and "val insetH = h * 0.62f" in frost)
check("相框清晰图带投影白边", "for (i in 10 downTo 1)" in frost
      and "strokeWidth = 7f" in frost)
check("底栏罩层透出虚化文字可读", "#4DFFFFFF" in frost and "#6BFFFFFF" in frost and "#E6FFFFFF" not in frost)
check("切页冻结上一帧虚化不采淡入页", "beginNavBackdropTransition" in frost
      and "backdropTransitioning" in frost and "scheduleNavBackdrop(500)" not in main)
check("落定闲时异步补采交叉淡入", "backdropExecutor" in frost
      and "computeBackdropBitmap" in frost
      and "bringChildToFront(incoming)" in frost)
check("采样防抖闲时才跑不抢滑动", "maxOf(delayMs, 240L)" in frost
      and "cancelNavBackdropWork" in frost
      and "pageDragging || pageSettling" in frost)
check("采样裁剪只画胶囊身后", "canvas.clipRect(0, 0, w, h)" in frost)
check("采样不变不换图防循环", "backdrop.tag == hash" in frost)
check("底栏采样加大模糊溶横边浅条", "val blurPx = dp(12).toFloat()" in frost
      and "dp(blurDp)" in frost)

liquid = (src / "LiquidGlass.kt").read_text()
check("液态玻璃Drawable镜面rim", "class LiquidGlassDrawable" in liquid
      and "rimTopAlpha" in liquid and "内折射" in liquid)
check("全App卡片液态玻璃", all_kt.count("liquidCard(") >= 12
      and all_kt.count("liquidSoft(") >= 5
      and all_kt.count("liquidColored(") >= 4)
check("按钮小表面无浅矩形内框",
      "liquidCard(17, bands = false)" in all_kt
      and "liquidCard(999, bands = false)" in all_kt
      and "if (!bands) return" in liquid)
check("pill按钮真药丸圆角不方",
      "liquidCard(999, bands = false)" in main
      and "liquidColored(bg, 999, bands = false)" in main
      and "liquidCard(15, bands = false)" not in main
      and "liquidColored(bg, 15, bands = false)" not in main)
check("底栏药丸液态流动拉伸", "liquidPill(a)" in all_kt
      and "scaleX = 1f +" in all_kt)
check("采样边缘放大近似折射", "边缘折射近似" in frost)
check("按压液态形变回弹", "OvershootInterpolator(2.2f)" in main)
check("用户文案无液态玻璃风格", '"glass" to "液态玻璃"' not in all_kt and '"frosted" to "毛玻璃"' in all_kt)
dialog = (src / "DialogGlass.kt").read_text()
check("弹窗液态玻璃统一入口", "class LiquidAlertBuilder" in dialog
      and "LiquidGlassDrawable(ctx.ddp(28)" in dialog
      and "alertTitle" in dialog and "liquidToast" in dialog)
check("无系统弹窗漏网", all_kt.count("AlertDialog.Builder(") == 1
      and all_kt.count("Toast.makeText(") == 2
      and all_kt.count("LiquidAlertBuilder(") >= 28)
print("ALL PASS" if not fails else f"{len(fails)} FAIL")
sys.exit(1 if fails else 0)


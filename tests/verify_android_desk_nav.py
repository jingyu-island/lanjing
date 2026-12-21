#!/usr/bin/env python3
"""桌面预览安卓打孔屏 + 底栏左右滑动验证。"""
import pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
desk = (root / "app/src/main/java/cn/widgetisland/app/DeskThemePage.kt").read_text()
main = (root / "app/src/main/java/cn/widgetisland/app/MainActivity.kt").read_text() + (root / "app/src/main/java/cn/widgetisland/app/UiBits.kt").read_text() + (root / "app/src/main/java/cn/widgetisland/app/PageDrag.kt").read_text()
frost = (root / "app/src/main/java/cn/widgetisland/app/FrostedGlass.kt").read_text()
preview = (root / "app/src/main/java/cn/widgetisland/app/PreviewPage.kt").read_text()
checks = [
    ("底栏毛玻璃无RenderEffect外溢", "createBlurEffect" not in frost and "setRenderEffect(null)" in frost),
    ("采样层自裁圆角", "rounded(backdrop, cornerDp)" in frost),
    ("无灵动岛药丸96x26", "dp(96), dp(26)" not in desk),
    ("居中打孔14dp圆孔", "dp(14), dp(14)" in desk and "打孔屏" in desk),
    ("手机框圆角收小", "grad(\"#2C2C2E\", \"#0B0B0D\", 34" in desk),
    ("Dock横向滚动", "val dockScroll = HorizontalScrollView" in desk),
    ("Dock图标8个可滑", desk.count("to \"#") >= 8 and "dockScroll" in desk),
    ("底栏滑动切页手势", "dispatchTouchEvent" in main and "navSwiped" in main),
    ("左滑下一页右滑上一页", "tab + if (dx < 0) 1 else -1" in main),
    ("滑完取消点按", "MotionEvent.ACTION_CANCEL" in main),
    ("底栏整胶囊跟手轻移回位", "navWrap.translationX" in main),
    ("宽胶囊左右16距底12", "leftMargin = dp(16); rightMargin = dp(16)" in main
        and "bottomMargin = dp(12)" in main and "dp(72)" in main),
    ("内容全屏延伸胶囊身后+滚动留白避让", "addView(content, FrameLayout.LayoutParams(-1, -1))" in main
        and "dp(108)" in main and "clipToPadding = false" in main),
    ("采样层无矩形底色露方角", "navBackdrop" in main
        and "setBackgroundColor(Color.TRANSPARENT)" in frost),
    ("Dock图标放大不裁切", "clipChildren = false" in main
        and "dockMagnify" in main),
    ("Dock放大曲线宽胶囊参数", "exp(-d * d)" in main and "0.55f" in main and "dp(80)" in main),
    ("导航文字常驻单行", "label(name, 10.5f," in main
        and "maxLines = 1" in main),
    ("选中液态药丸", "liquidPill(a)" in main and "isSelected = sel" in main),
    ("原线条图标无彩色块", "#4DA3FF" not in main
        and "lineIcon(i, tint, 24)" in main),
    ("Dock拖选松手落页", "navScrubbing" in main and "dockHoverIndex" in main),
    ("横滑松手不二次落页", "!wasSwiped && pick in 0..3" in main),
    ("滚动底部正常留白", "dp(pad), dp(18), dp(pad), dp(28)" in main),
    ("玻璃色罩透出虚化", "#4DFFFFFF" in frost and "#8C3A3A3C" in frost and "#E6FFFFFF" not in frost),
    ("虚化采样胶囊正身后", "captureBackdrop(content, navBar)" in frost),
    ("药丸独立浮层拖选跟手", "followNavPill(ev.rawX)" in main
        and "coerceIn(minCx, maxCx)" in main
        and "syncNavToPageProgress(progress, 1f)" in main),
    ("药丸切页统一progress动画", "placeNavPill(switched)" in main
        and "animateNavProgressTo" in main
        and "placeNavPill(true)" not in main),
    ("胶囊下方渐隐底衬防半截字", "navFadeDrawable" in main
        and "dp(96)" in main and "#E2EBF2" in main and "#0B0B0C" in main
        and "a(205)" in main and "a(255)" not in main),
    ("底栏波浪带9dp底部持续流动两层叠加", "class NavWaveView" in main
        and "dp(9)" in main and "bottomMargin = dp(12)" in main
        and "phaseTimeMs % 5000L" in main and "layer * 1.3f" in main
        and "navWave.setProgressDirect(p)" in main
        and "setWave" not in main),
    ("波浪选中段2倍振幅发光切换350ms回弹脉冲", "1f + env" in main
        and "setShadowLayer" in main and "duration = 350" in main
        and "easeOutBack" in main and "fun pulse()" in main),
    ("波浪30fps不可见暂停减少动效静态", "postDelayed(this, 33L)" in main
        and "ANIMATOR_DURATION_SCALE" in main
        and "onWindowVisibilityChanged" in main
        and "navWave.setAllowed(false)" in main),
    ("底栏文字对比度4.5无衬底无长亮条", "navContrastColor" in main
        and "ratio(c, bg) < 4.5" in main
        and "navTextScrim" not in main and "makeNavTextScrim" not in main
        and main.count("glass(34, bands = false)") >= 2
        and "navSelectedText()" in main and "navUnselectedText()" in main),
    ("系统栏与页面渐变同色无白条", "pageBgDrawable" in main
        and 'window.navigationBarColor = Color.parseColor(' in main),
    ("放大中心轴两端不探出胶囊", "tile.pivotY = tile.height / 2f" in main
        and "tile.pivotX = tile.width / 2f" in main
        and "-(scale - 1f) * dp(6)" in main),
    ("药丸在玻璃罩上图标下不压边", "addView(navGlass)" in main
        and main.index("addView(navPill)") < main.index("addView(navBar)")),
    ("按下只放大不瞬移药丸", "按下只放大指下图标" in main and main.count("followNavPill(ev.rawX)") == 1),
    ("渐隐底衬不进采样", "captureBackdrop(content, navBar)" in frost
        and "addView(navFade" in main),
    ("首末药丸距胶囊边12dp拉伸不贴边", "setPadding(dp(10), dp(6), dp(10), dp(6))" in main),
    ("按压横胀不吃16dp边距", "scaleX(1.002f)" in main and "scaleX(1.006f)" not in main),
    ("页面横拖实时跟手相邻页同移", "abs(dx) > dp(4)" in main and "pageDragOriginDx" not in main
        and "current.translationX = effective" in main
        and "pageNeighbor?.translationX" in main),
    ("松手按位移速度吸附", "abs(dx) > w * 0.24f" in main
        and "VelocityTracker" in main and "settlePageDrag(vx)" in main),
    ("边缘橡皮筋阻尼", "exp(-abs(dx)" in main),
    ("横滑控件不抢手势", "pageDragExcluded" in main
        and "HorizontalScrollView" in main and "SeekBar" in main),
    ("底栏按下横拖立即放大拖选不等待", "dx * 0.12f" not in main
        and "tile.scaleX = scale" in main and "fastSwipe" in main
        and "dp(160)" in main),
    ("底栏绑页面进度逐帧同步", "pageNavSyncProgress = progress" in main and "postOnAnimation" in main
        and "val progress = tab - effective / w" in main
        and "it.animatedFraction" in main),
    ("吸附落定不另播底栏动画", "syncNavToPageProgress(target.toFloat(), 0f)" in main
        and "syncNavToPageProgress(tab.toFloat(), 0f)" in main),
    ("退出重进底栏与恢复页对应", 'showTab(prefs(this).getInt("ui_tab", 0)' in main
        # 首帧布局前同步也要先记进度，不能宽度为 0 就丢掉
        and (lambda seg: seg.index("navProgress = p")
             < seg.index("if (first.width <= 0) return"))(
                 main[main.index("fun MainActivity.syncNavToPageProgress"):])
        # 未 attach 时落位排队不能被 isAttachedToWindow 挡掉
        and "navBar.isAttachedToWindow" not in main
        and "navBar.postOnAnimation { placeNavPill(animate) }" in main
        # 回前台按当前页贴齐（动画被后台打断时）
        and "override fun onResume()" in main),
    ("选中色按进度渐变", "blendNavColor(gray, a, w)" in main),
    ("药丸严格同步拉伸放大收敛", "0.45f + 0.55f" not in main
        and "pillTravel" not in main
        and "centerX(lo) + (centerX(lo + 1) - centerX(lo)) * frac" in main
        and "0.05f * kotlin.math.sin" in main
        and "magnifyAmp * 0.65f" in main
        and "0.14f * kotlin.math.sin" not in main),
    ("吸附落定不重建底栏晚一帧", "navBar.getChildAt(i).isSelected = i == target" in main),
    ("快滑跟手优化", "LAYER_TYPE_HARDWARE" in main
        and "setDragHold" in main and "navColorCache" in main
        and "schedulePagePrebuild" in main
        and "dist / abs(velocityX) * 2000f" in main
        and "navSyncNearest" in main),
    ("桌面预览宽规格独占整行", "宽组件整行" in desk
        and "packedRows" in desk and "expandSingle" in desk
        and "clipPath.addRoundRect" in preview),
    ("预览矮规格紧凑不截断", "actualH < 100 -> 30" in preview
        and "未开启音乐显示" in preview and "narrow = actualW < 150 && actualH >= 120" in preview
        and "actualH - vPad * 2 - headH - 16" in preview
        and "(cellW - 6)" in preview),
]
bad = [n for n, ok in checks if not ok]
for n, ok in checks:
    print(("PASS " if ok else "FAIL ") + n)
sys.exit(1 if bad else 0)

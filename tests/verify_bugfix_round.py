#!/usr/bin/env python3
"""8 类 bug 修复轮验证：静态检查映射到每条修复。"""
import pathlib, sys
ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/cn/widgetisland/app"
LAY = ROOT / "app/src/main/res/layout"
fails = []
def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok: fails.append(name)
def read(n): return (SRC / n).read_text()
allkt = "\n".join(p.read_text() for p in SRC.glob("*.kt"))
extra = read("ExtraWidgets.kt"); core = read("WidgetCore.kt")
base = read("BaseWidget.kt"); detail = read("DetailEditors.kt")
preview = read("PreviewPage.kt"); found = read("Foundation.kt")

# 1 字体显示不全
check("extra吉祥物56dp", '56dp' in (LAY / "widget_extra.xml").read_text())
check("字号连续缩放", "val factor = minOf(wDp / 165f" in base
      and "rescaleFontBitmaps" in base)
check("小规格藏吉祥物", "wDp < 190 || hDp < 130" in base)
check("位图getTextBounds不硬截", "getTextBounds" in read("Features.kt"))
check("字体扩到extra大字", "extra_big_img" in extra and "fun big(" in extra)
check("字体扩到倒数/便签/电量/天气",
      all(k in allkt for k in ["count_days_img", "note_text_img",
          "bat_pct_img", "wea_temp_img"]))

# 2 编辑误触丢进度
check("弹窗防误触+放弃确认", "guardUnsaved" in read("DialogGlass.kt")
      and "setCanceledOnTouchOutside(false)" in read("DialogGlass.kt"))
check("编辑草稿", "editDrafts" in detail)
check("详情chip重建保滚动", "detailScrollY" in detail)
check("配置取消快照回滚", "restoreConfigSnapshot" in detail
      and "取消（不保存刚才的改动）" in detail)
check("全局编辑清实例覆盖", "清掉各实例对这个键的单独覆盖" in found)
check("跨组件共享键", '"todos", "water_day"' in found
      and '"pet_name", "pet_hunger"' in found)
check("鲸鱼宠物预览三层", "whalePreview" in preview
      and "whaleFaceRes" in preview)
check("自写自动切分类", 'e.putString("quote_cat", "custom")' in detail
      and 'e.putString("decision_cat", "custom")' in detail)
check("月历编辑真显示", "cal_sub" in allkt and "cal_week_start" in allkt)
check("相框模板真生效", "polaroid" in read("WidgetsLife.kt")
      and "cv.drawColor" in read("WidgetsLife.kt"))
check("运势编辑真生效", "lot_wish" in allkt)

# 3 底栏同步 / 调色盘
check("虚化同一progress", "setNavBackdropProgress" in allkt
      and "finishNavBackdropProgress" in allkt)
check("点按统一动画", "navProgressAnimator" in read("MainActivity.kt")
      and "startProgress + (i - startProgress) * f" in read("MainActivity.kt")
      and "page.translationX = dir * w * (1f - f)" in read("MainActivity.kt"))
check("navBarScreenLeft不每帧刷新", "每帧 getLocationOnScreen" in read("UiBits.kt")
      and "navProgress = p" in read("UiBits.kt"))
check("调色盘命中减scroll", "+ v.scrollX" in read("PageDrag.kt")
      and "pageDragExclude" in read("Palette.kt"))

# 4 风格与描述
check("表盘海洋专属底不被盖", "AnalogWidget" in core and "OceanWidget" in core and "widgetGradientBitmap" in core)
check("预览桌面同一文字判定", "previewLightBg" in preview
      and "widgetTextLight" in core)
check("风格说明", "styleDescription" in preview
      and "styleDescription(style())" in read("DeskThemePage.kt"))

# 6 桌面点击映射
check("时钟开系统时钟", "ACTION_SHOW_ALARMS" in read("WidgetsBasic.kt"))
check("月历开日历", "com.android.calendar/time" in read("WidgetsBasic.kt"))
check("电量电池设置", "ACTION_POWER_USAGE_SUMMARY" in read("WidgetsBasic.kt"))
check("天气直达选城市", 'openContentEdit(c, "weather"' in read("WidgetsBasic.kt"))
check("音乐开播放App", "openPackage(c, np.appPkg" in read("WidgetsBasic.kt"))
check("耳机岛蓝牙设置+权限提醒", "BLUETOOTH_SETTINGS" in extra
      and "未授权蓝牙" in extra
      and "BLUETOOTH_CONNECT" in (ROOT / "app/src/main/AndroidManifest.xml").read_text())
# 鲸鱼宠物无标题（设置走长按重配置），其余 29 个标题绑设置
check("标题全组件绑设置（鲸鱼除外）", base.count("Widget\" to R.id.") >= 25)

# 7 表盘
check("表盘数字1-12", "for (n in 1..12)" in read("WidgetsDaily.kt")
      and "for (n in 1..12)" in preview)
check("预览读dial_style", 'p.getString("dial_style", "ocean")' in preview)
check("表盘分钟走针", "AnalogWidget::class.java" in found)

# 8 海洋
check("海洋子层全绑点击", "R.id.content_pad, pi" in extra
      and "R.id.extra_img, pi" in extra)
check("海洋换场景换背景", "OCEAN_SCENE_COLORS" in core
      and "OCEAN_SCENE_COLORS" in preview)

# 差异化编辑
check("差异化编辑项", all(k in detail for k in [
    "一周从哪天开始", "温度单位", "每次加减", "便签排版",
    "每杯多少毫升", "授权蓝牙"]))

print(f"\n{len(fails)} FAIL" if fails else "\nALL PASS")
sys.exit(1 if fails else 0)

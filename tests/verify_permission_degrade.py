#!/usr/bin/env python3
"""权限/设备能力降级规格验证。"""
import pathlib
root = pathlib.Path(__file__).resolve().parent.parent
kt = {p.name: p.read_text() for p in
      (root / "app/src/main/java/cn/widgetisland/app").glob("*.kt")}
allkt = "\n".join(kt.values())
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
layout = (root / "app/src/main/res/layout/widget_pomodoro.xml").read_text()
fails = []
def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok: fails.append(name)

check("灵动岛整项砍掉文案清零", "灵动岛" not in allkt
      and "IslandWidget" not in allkt and "IslandWidget" not in manifest)
check("组件数26", kt["MainActivity.kt"].count('W("') == 26)
check("表盘秒针整数秒一跳", "Calendar.SECOND) * Math.PI / 30" in kt["WidgetsDaily.kt"])
check("表盘说明每秒更新", "每秒更新" in kt["MainActivity.kt"]
      and "秒针每秒更新一跳" in kt["DetailEditors.kt"])
check("表盘每秒刷新调度", "ANALOG_SECOND" in kt["Foundation.kt"]
      and "scheduleAnalogSecondTick" in kt["Foundation.kt"])
check("步数无传感器文案", "此设备不支持计步" in kt["WidgetsLife.kt"]
      and "此设备不支持计步" in kt["PreviewPage.kt"])
check("步数不用加速度估算不起前台服务",
      "TYPE_ACCELEROMETER" not in allkt and "startForeground" not in allkt)
check("音乐无通知使用权文案", "未开启音乐显示" in kt["WidgetsBasic.kt"]
      and "未开启音乐显示" in kt["PreviewPage.kt"])
check("音乐点击跳通知使用权设置",
      "ACTION_NOTIFICATION_LISTENER_SETTINGS" in kt["WidgetsBasic.kt"])
check("番茄分钟位图秒Chronometer", "pomo_min_img" in layout
      and "pomo_sec_wrap" in layout
      and "applyFontBitmap(c, v, R.id.pomo_min" in kt["PomodoroWidget.kt"]
      and "setChronometerCountDown" in kt["PomodoroWidget.kt"])
check("耳机电量实验性读不到隐藏",
      "earphoneBatteryPct" in kt["ExtraWidgets.kt"]
      and "实验性" in kt["ExtraWidgets.kt"]
      and "部分耳机支持" in kt["DetailEditors.kt"]
      and "耳机电量 0%" not in allkt)
print(f"\n{len(fails)} FAIL" if fails else "\nALL PASS")
raise SystemExit(1 if fails else 0)

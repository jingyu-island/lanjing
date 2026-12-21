#!/usr/bin/env python3
"""安全修复回归：安装会话校验、清单 action、图标、更新限额、备份限额。"""
import pathlib, re, struct, sys
root = pathlib.Path(__file__).resolve().parent.parent
kt = {p.name: p.read_text() for p in
      (root / "app/src/main/java/cn/widgetisland/app").glob("*.kt")}
mani = (root / "app/src/main/AndroidManifest.xml").read_text()
fails = []
def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok: fails.append(name)

um = kt["UpdateManager.kt"]
check("安装会话记录 sessionId",
      'putInt(KEY_INSTALL_SESSION, sessionId)' in um)
check("安装回调比对 EXTRA_SESSION_ID",
      "EXTRA_SESSION_ID" in um and "sessionId != recorded" in um)
check("安装确认校验系统安装器",
      "isSystemInstaller(a, confirm)" in um
      and "packageinstaller" in um and "FLAG_SYSTEM" in um)
check("待确认校验 mySessions", "mySessions" in um)
check("安装器校验失败提示手动安装并给位置",
      "promptManualInstall(a)" in um
      and "请到下载目录手动安装更新包" in um
      and "MediaStore.Downloads" in um)
# 组件 receiver 只保留 APPWIDGET_UPDATE；自定义 action 全删
# （TickReceiver exported=false 非组件，保留其闹钟 action）
widget_part = mani.split("BootReceiver")[0]
check("组件清单无自定义 action",
      'android:name="cn.widgetisland.app.' not in widget_part
      .replace('android:name="cn.widgetisland.app.MainActivity"', "")
      .replace('android:name="cn.widgetisland.app.LanJingApp"', "")
      or all(a not in widget_part for a in
             ["MUSIC_TOGGLE","WHALE_CUP","COUNT_RESET","POMO_RESET"]))
check("组件清单保留 APPWIDGET_UPDATE",
      mani.count("APPWIDGET_UPDATE") >= 26)
check("按钮 PendingIntent 显式类名",
      "Intent(c, cls).setAction" in kt["WidgetCore.kt"]
      and "broadcast(c, javaClass, action, req)" in kt["ExtraWidgets.kt"])
# API 21-25 普通 mipmap 图标五档齐全（选保留 minSdk 21，
# 不为图标砍 Android 5-7 用户；自适应图标只在 v26+ 生效）
for dpi, px in [("mdpi",48),("hdpi",72),("xhdpi",96),
                ("xxhdpi",144),("xxxhdpi",192)]:
    for name in ["ic_launcher.png","ic_launcher_round.png"]:
        f = root / f"app/src/main/res/mipmap-{dpi}" / name
        ok = f.is_file()
        if ok:
            data = f.read_bytes()
            w, h = struct.unpack(">II", data[16:24])
            ok = (w, h) == (px, px)
        check(f"mipmap-{dpi}/{name} {px}px", ok)
check("minSdk 保持 21", "minSdk 21" in
      (root / "app/build.gradle").read_text())
check("version.json 限 64KB", "MAX_JSON_BYTES = 64 * 1024" in um
      and "out.size() + n > MAX_JSON_BYTES" in um)
check("APK 下载限 200MB", "MAX_APK_BYTES = 200L * 1024 * 1024" in um
      and "done > MAX_APK_BYTES" in um)
check("更新请求 disconnect", um.count("conn.disconnect()") >= 3)
check("检查/成功清理旧包", um.count("cleanUpdates(a)") >= 2
      and 'endsWith(".part")' in um)
bk = kt["Backup.kt"]
check("备份导入流式限 32MB", "32 * 1024 * 1024" in bk
      and "readText()" not in bk and "64 * 1024 * 1024" not in bk)
check("备份导入不跳过 update_auto",
      'k != "update_auto"' in bk and '"update_auto"' in bk)
if fails: sys.exit(1)
print("OK")

#!/usr/bin/env python3
"""诊断体检页只读与复制范围验证。"""
import pathlib
import re

root = pathlib.Path(__file__).resolve().parent.parent
source_dir = root / "app/src/main/java/cn/widgetisland/app"
kt = {p.name: p.read_text() for p in source_dir.glob("*.kt")}
diag = kt.get("DiagnosticsPage.kt", "")
mine = kt.get("MinePage.kt", "")
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
readme = (root / "README.md").read_text()
fails = []


def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok:
        fails.append(name)


check("我的页有诊断体检入口",
      'section("关于"' in mine
      and 'plainRow("诊断体检"' in mine
      and "showDiagnostics()" in mine)
check("诊断页可重新体检和关闭",
      '"重新体检"' in diag and '"关闭"' in diag
      and "dialog.dismiss()" in diag)
check("复制诊断信息走剪贴板",
      '"复制诊断信息"' in diag
      and "ClipboardManager" in diag
      and "ClipData.newPlainText" in diag
      and "setPrimaryClip" in diag)
for field in [
    "应用版本", "组件数量", "桌面已放置", "设备", "系统", "屏幕", "外观",
    "步数传感器", "活动识别", "音乐通知使用权", "通知", "蓝牙连接",
    "精确闹钟", "安装未知应用", "自动检查更新", "更新检查", "最近出错记录",
]:
    check(f"覆盖{field}", f'"{field}"' in diag)
check("桌面组件含逐项数量",
      "placedMap(force = true)" in diag
      and '"${w.name}×$count"' in diag)
check("出错记录只保留摘要",
      "crashSummary" in diag
      and "substringBefore(':')" in diag
      and "append(crash" not in diag
      and "report = crash" not in diag)
check("不复制更新地址或个人内容键",
      all(token not in diag for token in [
          "updateUrl", "DEFAULT_UPDATE_URL", "update_url",
          '"todo"', '"note"', '"photo"', "desk_widgets",
      ]))
check("诊断页不改设置不申请权限不跳转",
      all(token not in diag for token in [
          ".edit()", "requestPermissions", "startActivity",
          "ACTION_APPLICATION_DETAILS_SETTINGS",
          "ACTION_NOTIFICATION_LISTENER_SETTINGS",
      ]))
check("隐私说明与实际范围一致",
      "不含照片、待办/便签内容、更新地址或完整出错堆栈" in diag
      and "不包含照片、待办/便签内容、更新地址或完整出错堆栈" in readme)
permissions = re.findall(r'<uses-permission android:name="([^"]+)"', manifest)
check("未新增权限", permissions == [
    "android.permission.INTERNET",
    "android.permission.REQUEST_INSTALL_PACKAGES",
    "android.permission.VIBRATE",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.SCHEDULE_EXACT_ALARM",
    "android.permission.ACTIVITY_RECOGNITION",
    "android.permission.BLUETOOTH",
    "android.permission.BLUETOOTH_CONNECT",
    "android.permission.RECEIVE_BOOT_COMPLETED",
])

print(f"\n{len(fails)} FAIL" if fails else "\nALL PASS")
raise SystemExit(1 if fails else 0)

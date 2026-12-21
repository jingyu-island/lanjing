#!/usr/bin/env python3
"""阶段一代码级验证：镜像纯逻辑 + 静态守卫检查（无模拟器时用）。"""
import pathlib, re, sys
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/cn/widgetisland/app"
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)

# --- 倒数日：自然日（镜像修复后 calendarDaysUntil 的四舍五入） ---
def days_until(target, now):
    t = target.replace(hour=0, minute=0, second=0, microsecond=0)
    n = now.replace(hour=0, minute=0, second=0, microsecond=0)
    return round((t.timestamp() - n.timestamp()) / 86400)

tz = ZoneInfo("Asia/Shanghai")
now = datetime(2026, 12, 17, 23, 45, tzinfo=tz)
check("倒数日:明天=1(晚间)", days_until(now + timedelta(days=1), now) == 1)
check("倒数日:今天=0", days_until(now, now) == 0)
check("倒数日:昨天=-1", days_until(now - timedelta(days=1), now) == -1)
check("倒数日:30天后=30", days_until(now + timedelta(days=30), now) == 30)
# 夏令时春季跳变日只有23小时，截断会少算一天
ny = ZoneInfo("America/New_York")
dst_now = datetime(2026, 3, 8, 12, 0, tzinfo=ny)   # 2026-03-08 DST开始
dst_tgt = datetime(2026, 3, 9, 12, 0, tzinfo=ny)
check("倒数日:夏令时日明天=1", days_until(dst_tgt, dst_now) == 1)

# --- 步数：镜像 readStepsOnce 基准逻辑（修复后含 last_total 倒退判定） ---
def steps_today(total, same_day, base, saved_today, last_total):
    if same_day and base is not None and (total < base or total < last_total):
        base = -max(saved_today, 0)
    elif not same_day:
        base = last_total if 0 <= last_total <= total else total
    elif base is None:
        base = total - max(saved_today, 0)
    return max(total - base, 0), base

check("步数:正常累加", steps_today(15000, True, 10000, 4000, 14000)[0] == 5000)
check("步数:重启累计清零保今日", steps_today(300, True, 10000, 4000, 14000)[0] == 4300)
check("步数:重启后走很多累计超基准仍保今日",
      steps_today(12000, True, 10000, 4000, 14000)[0] == 16000)
check("步数:新一天用昨晚累计", steps_today(15500, False, 10000, -1, 15000)[0] == 500)
check("步数:夜间重启新一天从现在算", steps_today(200, False, 10000, -1, 15000)[0] == 0)
check("步数:基准丢失反推", steps_today(15000, True, None, 4000, 14000)[0] == 4000)

# --- 断签清零 ---
def streak(last, today, yesterday, stored):
    return stored if last in (today, yesterday) else 0
check("断签:昨天打卡保留", streak("20261216", "20261217", "20261216", 5) == 5)
check("断签:前天打卡清零", streak("20261215", "20261217", "20261216", 5) == 0)
check("断签:从未打卡为0", streak("", "20261217", "20261216", 5) == 0)

# --- 静态检查：守卫/调度/清单 ---
foundation = (SRC / "Foundation.kt").read_text()
features = (SRC / "Features.kt").read_text()
widgets = "\n".join((SRC / n).read_text() for n in ["WidgetCore.kt","BaseWidget.kt","WidgetsBasic.kt","PomodoroWidget.kt","WidgetsLife.kt","WidgetsDaily.kt","LoveWidget.kt"])
manifest = (ROOT / "app/src/main/AndroidManifest.xml").read_text()

check("步数死循环三重刹车", all(s in features for s in
      ["stepsReading", "30_000L", "changed"]))
check("步数commit落盘", ".commit()" in features)
check("倒数日自然日+四舍五入", "86400000.0" in foundation)
check("字体时钟整分调度", "scheduleClockTick" in foundation and "60000L" in foundation)
check("时钟tick重排+跨午夜刷新", foundation.count("scheduleClockTick(c)") >= 2
      and "HOUR_OF_DAY) == 0" in foundation)
check("番茄低版本守卫26/24", "SDK_INT >= 26" in widgets and "SDK_INT >= 24" in widgets)
check("闹钟低版本分级19/23/31", all(s in foundation for s in
      ["SDK_INT >= 31", "SDK_INT >= 23", "SDK_INT >= 19"]))
check("开机恢复Receiver清单", all(s in manifest for s in
      ["BOOT_COMPLETED", "MY_PACKAGE_REPLACED", "BootReceiver"]))
check("开机恢复番茄闹钟", "pomoScheduleAlarm" in foundation
      and "pomoNotifyDone" in foundation)
check("断签清零落盘", 'putInt("habit_streak", 0)' in foundation)
check("minSdk21", 'minSdkVersion="21"' in manifest)
check("模板壳已下线(26组件)", widgets.count("Widget::class.java") >= 26
      and "ShellWidget" not in widgets)

print(f"\n{len(fails)} failed" if fails else "\nALL PASS")
sys.exit(1 if fails else 0)

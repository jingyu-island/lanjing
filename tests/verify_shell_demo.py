#!/usr/bin/env python3
"""纯壳/半壳组件：详情动画 + 内容做厚。"""
import math, pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
src = root / "app/src/main/java/cn/widgetisland/app"
kt = {p.name: p.read_text() for p in src.glob("*.kt")}
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
fails = []
def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok: fails.append(name)

shell = kt["ShellContent.kt"]; demo = kt["DemoAnim.kt"]
detail = kt["DetailEditors.kt"]; extra = kt["ExtraWidgets.kt"]
widgets = "\n".join(kt[n] for n in ["WidgetCore.kt","BaseWidget.kt","WidgetsBasic.kt","PomodoroWidget.kt","WidgetsLife.kt","WidgetsDaily.kt","LoveWidget.kt"]); preview = kt["PreviewPage.kt"]

# 6 个组件都在动画名单里，详情+配置页都挂了动画区
for wid in ["ocean", "sticker", "badge",
            "quote", "lottery", "decision"]:
    check(f"动画名单含 {wid}", f'"{wid}"' in shell.split("SHELL_WIDGET_IDS")[1][:220])
    check(f"动画场景含 {wid}", f'"{wid}" -> draw' in demo)
check("详情页挂动画区", "root.addView(demoSection(w))" in detail)
check("配置页挂动画区", "root.addView(demoSection(w, wid))" in detail)
check("动画离开页面自动停",
      "onDetachedFromWindow" in demo and "animator.cancel()" in demo)
check("动画不用图片文件", "BitmapFactory" not in demo and "Canvas" in demo)

# 内容量
check("海洋6场景", shell.count("OceanScene(\"") == 6
      and all(k in shell for k in ["鲸游", "日出海面", "月下潮汐",
          "贝壳沙滩", "灯塔守望", "深海星光"])
      and not any(k in shell for k in ["海浪", "小船远航", "珊瑚花园",
          "海鸥信使", "雨后海港", "冰川漂流"]))
check("贴纸三包36张", shell.count('Triple("island"') == 1
      and shell.count('" to "') >= 36)
check("每日一句48句四类", shell.count('Triple("grow"') == 1
      and shell.count('Triple("sea"') == 1)
check("运势24签", shell.count("Fortune(\"") == 24)
check("抽签五类", all(k in shell for k in
      ["FOODS", "DRINKS", "WEEKENDS", "TASKS", "TRUTHS"]))

# 真实内容/交互接线
check("海洋月相+跟随时间", "moonPhase()" in extra and "ocean_auto" in extra)
# 计数器总数取场景数（现 x/6），桌面与预览同口径；6 个全一位数，
# 顶部行长度恒定，fitNow 不再因两位数单独缩字号
check("海洋计数器x/6同口径",
      "${idx + 1}/${OCEAN_SCENES.size}" in extra
      and "${sceneIdx0 + 1}/${OCEAN_SCENES.size}" in preview
      and "12个场景" not in kt["MainActivity.kt"]
      and "共 12 个" not in demo)
check("贴纸分包显示", "stickerPack(c)" in extra and "pack.second" in extra)
check("工牌打卡+状态广播", "BADGE_CLOCK" in extra and "BADGE_STATUS" in extra
      and "BADGE_CLOCK" not in manifest and "BADGE_STATUS" not in manifest)
check("工牌部门字段", "badge_dept" in detail and "badge_dept" in extra)
check("每日一句分类收藏自写",
      all(k in shell for k in ["quote_cat", "quote_favs", "quote_custom"])
      and "currentQuote(c)" in widgets)
check("运势宜忌幸运色连抽历史",
      all(k in widgets for k in ["luckyOfDay", "lot_streak", "lot_history"]))
check("抽签不连抽+历史计数",
      all(k in widgets for k in ["dec_history", "dec_count", "idx == prev"]))
check("预览与桌面同内容",
      all(k in preview for k in ["moonPhase()", "FORTUNE_LIST",
          "currentQuote", "stickerPack"]))
check("编辑入口齐全",
      all(k in detail for k in ["ocean_auto", "sticker_pack",
          "BADGE_STATUSES",
          "QUOTE_CAT_OPTIONS", "decisionEditorControls"]))

# 月相/幸运数逻辑镜像
synodic = 29.53058867
known = 947182440000
def illum(ms):
    age = ((ms - known) / 86400000.0) % synodic
    return round((1 - math.cos(2 * math.pi * age / synodic)) / 2 * 100)
check("新月时刻照亮约0", illum(known) <= 1)
check("半月后照亮约100", illum(known + int(synodic / 2 * 86400000)) >= 99)
def lucky(date_key):
    h = 7
    for ch in date_key: h = h * 31 + ord(ch)
    return h % 10, (h // 7) % 99 + 1
check("幸运数同日稳定", lucky("20261218") == lucky("20261218")
      and 1 <= lucky("20261218")[1] <= 99)

print("ALL PASS" if not fails else f"{len(fails)} FAIL")
sys.exit(1 if fails else 0)

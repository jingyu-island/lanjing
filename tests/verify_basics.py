#!/usr/bin/env python3
"""基础自查：文案、列表入口、强引导按钮、静默失败。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
kt = {p.name: p.read_text() for p in
      (root / "app/src/main/java/cn/widgetisland/app").glob("*.kt")}
xml = "\n".join(p.read_text() for p in
                (root / "app/src/main/res/layout").glob("*.xml"))
fails = []
def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok: fails.append(name)

strings = []
for name, s in kt.items():
    for line in s.splitlines():
        if line.strip().startswith("//") or line.strip().startswith("*"):
            continue
        strings += re.findall(r'"([^"\\]*(?:\\.[^"\\]*)*)"', line)
joined = "\n".join(strings)
for term in ["对标", "原版", "示例", "演示", "跳过", "真实", "macOS",
             "分类编辑器", "更新源", "⬜", "⬆", "⬇", "↔"]:
    check(f"用户文案无「{term}」", term not in joined and term not in xml)
check("列表行组件存在", "fun MainActivity.listRow(" in kt["UiBits.kt"])
for label in ["自定义桌面图标", "设置纪念日", "选照片"]:
    check(f"列表入口：{label}",
          any("listRow(" in s and label in s for s in kt.values()))
for label in ["应用到桌面组件", "导出备份"]:
    check(f"强引导保留：{label}",
          any("pill(" in s and label in s for s in kt.values()))
check("检查更新不重复", kt["MinePage.kt"].count('"检查更新"') == 1)
check("无保存倒数日按钮", "保存倒数日" not in "".join(kt.values()))
check("我的页组件桌面置顶分类折叠", "桌面已添加" in kt["MinePage.kt"]
      and "cats.drop(2)" in kt["MinePage.kt"]
      and "showDetail(w)" in kt["MinePage.kt"]
      and "开源许可" not in kt["MinePage.kt"])
check("我的页顺序", kt["MinePage.kt"].index('section("外观"')
      < kt["MinePage.kt"].index('section("组件"')
      < kt["MinePage.kt"].index('section("权限"')
      < kt["MinePage.kt"].index('section("备份与恢复"')
      < kt["MinePage.kt"].index('section("关于"'))
check("详情底部唯一去桌面添加主按钮",
      sum(x.count('pill("去桌面添加"') for x in kt.values()) == 1
      and "howToAddButton" not in "".join(kt.values())
      and 'outlinePill("怎么添加")' not in "".join(kt.values()))
check("搜索有清除", "clearSearch" in kt["LibraryPage.kt"])
check("桌面空状态可点去组件库", "点这里去组件库挑组件" in kt["DeskThemePage.kt"])
check("清空预览空时有反馈", "桌面预览已经是空的" in kt["DeskThemePage.kt"])
check("更新错误不露异常类名",
      "e.javaClass.simpleName" not in kt["UpdateManager.kt"])
check("喝水目标不写死8", '}/8 杯' not in kt["WidgetsDaily.kt"]
      and 'water_goal' in kt["WidgetsDaily.kt"])
check("预览番茄钟不写死25:00", '"25:00"' not in kt["PreviewPage.kt"]
      and "pomo_minutes" in kt["PreviewPage.kt"])
check("预览时钟副标题/计数器名跟设置走",
      "clock_sub" in kt["PreviewPage.kt"]
      and "counter_label" in kt["PreviewPage.kt"])
check("清空有默认值字段不留白",
      "text.isBlank() && def.isNotBlank()" in kt["DetailEditors.kt"]
      and 'autosaveOnIdle' in kt["DetailEditors.kt"])
check("调色盘待办件数是真的", '"3 件"' not in kt["Palette.kt"])
check("色值只收3/6/8位", "text.length !in listOf(3, 6, 8)" in kt["Palette.kt"])
check("列表行箭头恒在", "右侧箭头恒在" in kt["UiBits.kt"])
check("搜索中点分类清搜索词", "cat = c; query = \"\"" in kt["LibraryPage.kt"])
# 音乐播放控制：三键等距液态玻璃圆钮+线条图标，不再一串字形挤中间
check("音乐预览三键等距圆钮",
      "musicKey(R.drawable.ic_music_prev" in kt["PreviewPage.kt"]
      and "musicKey(R.drawable.ic_music_next" in kt["PreviewPage.kt"]
      and "⏮" not in kt["PreviewPage.kt"] and "⏭" not in kt["PreviewPage.kt"])
check("音乐桌面组件三键等距圆钮",
      xml.count('android:layout_weight="1" android:layout_height="match_parent" android:contentDescription=') >= 3
      and "@drawable/btn_glass_accent" in xml
      and "@drawable/ic_music_prev" in xml and "⏮" not in xml)
check("音乐播放暂停图标切换",
      "R.id.mus_play_icon" in kt["WidgetsBasic.kt"]
      and "ic_music_pause" in kt["WidgetsBasic.kt"])
# 规格一致：卡面默认规格 = 编辑可选 = 桌面 xml targetCell；月历只留 4×4
check("月历只留4×4", '"calendar" to setOf("1×2", "2×1", "2×2", "4×2")' in kt["Foundation.kt"])
_cal = (root / "app/src/main/res/xml/widget_calendar.xml").read_text()
check("月历xml下限250x250", 'minHeight="250dp"' in _cal and 'minResizeHeight="250dp"' in _cal
      and 'targetCellWidth="4"' in _cal and 'targetCellHeight="4"' in _cal)
_man = (root / "app/src/main/AndroidManifest.xml").read_text()
_wmap = {}
for _m in re.finditer(r'W\("(\w+)", "[^"]+", "[^"]*", "[^"]*", "([\d×]+)", (\w+)::class', kt["MainActivity.kt"]):
    _wmap[_m.group(3)] = _m.group(2)
_mismatch = []
for _m in re.finditer(r'android:name="cn\.widgetisland\.app\.(\w+)"[^>]*>(.*?)</receiver>', _man, re.S):
    _cls, _body = _m.groups()
    _x = re.search(r'@xml/(\w+)', _body)
    if not _x or _cls not in _wmap: continue
    _xt = (root / f"app/src/main/res/xml/{_x.group(1)}.xml").read_text()
    _tw = re.search(r'targetCellWidth="(\d+)"', _xt).group(1)
    _th = re.search(r'targetCellHeight="(\d+)"', _xt).group(1)
    if f"{_tw}×{_th}" != _wmap[_cls]: _mismatch.append(_cls)
check("全组件默认规格与xml一致", not _mismatch)
print("ALL PASS" if not fails else f"{len(fails)} FAIL")
sys.exit(1 if fails else 0)

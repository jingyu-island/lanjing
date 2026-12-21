#!/usr/bin/env python3
"""回顶部箭头 + 模糊搜索静态验证（逻辑用例已用 kotlinc 独立编译跑过）。"""
import pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
lib = (root / "app/src/main/java/cn/widgetisland/app/LibraryPage.kt").read_text()
desk = (root / "app/src/main/java/cn/widgetisland/app/DeskThemePage.kt").read_text()
main = (root / "app/src/main/java/cn/widgetisland/app/MainActivity.kt").read_text()
fuzzy = (root / "app/src/main/java/cn/widgetisland/app/SearchFuzzy.kt").read_text()
checks = [
    ("回顶部按钮存在", "回到搜索区" in lib),
    ("玻璃圆钮同风格", "background = glass(999)" in lib),
    ("滚动后出现", "y > dp(480)" in lib and "setOnScrollChangeListener" in lib),
    ("点回搜索区", "smoothScrollTo(0, (search.top" in lib),
    ("初始隐藏", "alpha = 0f; visibility = View.GONE" in lib),
    ("滚动位置穿透包裹层", "findScroll(content.getChildAt(0))" in main
     and "findScroll(page)" in main),
    ("模糊搜索接入", "fuzzyScore(query, w.id" in lib),
    ("相关度排序", "sortedByDescending { it.second }" in lib),
    ("拼音表31组件", fuzzy.count('" to "') >= 31),
    ("子序列", "isSubseq" in fuzzy),
    ("编辑距离错字", "editDist" in fuzzy and "isSwap" in fuzzy),
    ("首字母", "initials" in fuzzy),
    ("MainActivity<=1100行", len(main.splitlines()) <= 1100),
    ("手动教程三步", "怎么添加到桌面" in lib
     and "长按桌面空白处" in lib
     and "小组件 / 窗口小工具 / 桌面插件" in lib
     and "各品牌叫法不同" in lib and "搜索“蓝鲸”" in lib
     and "选一个组件拖到桌面，在弹出的设置页选风格和大小，点完成" in lib
     and "放好后长按可拉伸大小" in lib
     and "方式一" not in lib and "方式二" not in lib),
    ("教程按桌面数量收展", "添加教程 · 展开" in lib
     and "manualGuideExpanded ?: (placedNow <= 0)" in lib
     and "manualGuideExpanded = null" in main),
    ("一进App不弹风格偏好", "showVibePicker(true)" not in main),
    ("风格偏好入口保留", 'chip("换风格偏好"' in lib),
    ("随机搭配只第一次弹提示",
     'getBoolean("random_desk_hinted", false)' in desk
     and 'putBoolean("random_desk_hinted", true)' in desk
     and "desk().isNotEmpty() && !hinted" in desk),
]
fail = 0
for name, ok in checks:
    print(("PASS " if ok else "FAIL ") + name)
    fail += 0 if ok else 1
print("ALL PASS" if fail == 0 else f"{fail} FAIL")
sys.exit(1 if fail else 0)

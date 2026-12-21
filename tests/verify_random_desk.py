#!/usr/bin/env python3
"""桌面预览随机搭配不出格：模板打包高不超预算、随机池无行数>2 大规格。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
lib = (root / "app/src/main/java/cn/widgetisland/app/LibraryPage.kt").read_text()
main = (root / "app/src/main/java/cn/widgetisland/app/MainActivity.kt").read_text()
checks = [
    ("随机池排除行数>2大规格", "rows(it) == 2" in lib and "rows(it) <= 2" in lib
     and "rows(it) == 1" in lib),
    ("按打包总高验预算", "packedH(cand) <= budgetDp" in lib
     and "val budgetDp = 372" in lib),
    ("旧4半宽+1宽固定塞法已删", "take(4)\n    val wide" not in lib),
    ("默认搭配2半宽+1宽", '"clock,weather,music"' in main),
]
# 模拟：默认规格表（与 MainActivity widgets 一致的关键分类）
specs = re.findall(r'W\("(\w+)", "[^"]*", "[^"]*", "[^"]*", "(\d)×(\d)"', main)
assert len(specs) == 26, len(specs)
half = [(int(c), int(r)) for _, c, r in specs if 2 <= int(c) <= 3 and int(r) == 2]
wide = [(int(c), int(r)) for _, c, r in specs if int(c) >= 4 and int(r) <= 2]
short = [(int(c), int(r)) for _, c, r in specs if 2 <= int(c) <= 3 and int(r) == 1]
checks.append(("宽池不含月历4x4", (4, 4) not in wide and len(wide) == 2))
templates = [(4, 0, 2), (2, 1, 2), (4, 0, 0), (2, 1, 0), (2, 0, 2), (0, 1, 2)]

def packed_h(pick, screen_w):
    gap = 12
    cell = (max(screen_w - 90, 260) - gap * 3) // 4
    q = list(pick); total = 0; rows_n = 0
    while q:
        c, r = q.pop(0); used = c; row_h = r * cell + (r - 1) * gap
        while used < 4:
            idx = next((i for i, (cc, _) in enumerate(q) if cc <= 4 - used), -1)
            if idx < 0: break
            cc, rr = q.pop(idx); used += cc
            row_h = max(row_h, rr * cell + (rr - 1) * gap)
        total += row_h; rows_n += 1
    return total + gap * max(rows_n - 1, 0)

for screen_w in (320, 360, 393, 412, 430, 480, 600):
    fitting = []
    for h, wd, s in templates + [(2, 0, 0), (0, 1, 0), (0, 0, 2)]:
        pick = half[:h] + wide[:wd] + short[:s]
        if packed_h(pick, screen_w) <= 372:
            fitting.append((h, wd, s))
    checks.append((f"屏宽{screen_w}至少一种模板不出格", len(fitting) > 0))
    # 旧塞法 4半宽+1宽（含4x2）在常用屏宽必然出格，证明预算拦截必要
    if screen_w >= 360:
        checks.append((f"屏宽{screen_w}旧塞法确实出格",
                       packed_h(half[:4] + wide[:1], screen_w) > 372))
fail = 0
for name, ok in checks:
    print(("PASS " if ok else "FAIL ") + name)
    fail += 0 if ok else 1
print("ALL PASS" if fail == 0 else f"{fail} FAIL")
sys.exit(1 if fail else 0)

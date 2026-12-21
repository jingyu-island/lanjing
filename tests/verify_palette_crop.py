#!/usr/bin/env python3
"""调色盘 + 去壁纸/主题包 + 自由裁切验证：逻辑镜像 + 静态检查 + APK 内容。"""
import colorsys, pathlib, zipfile, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/cn/widgetisland/app"
fails = []
def check(name, cond):
    print(("PASS " if cond else "FAIL ") + name)
    if not cond: fails.append(name)

# ---- paletteFor 镜像（与 Palette.kt 同规则）----
def palette_style(r, g, b):
    h, s, v = colorsys.rgb_to_hsv(r/255, g/255, b/255)
    if v >= 0.92 and s <= 0.15: return "white"
    if v <= 0.30: return "dark"
    if s <= 0.18: return "white"
    if v >= 0.80 and s <= 0.55: return "pastel"
    if s >= 0.40: return "gradient"
    return "gradient"

check("近白->白卡", palette_style(250, 248, 245) == "white")
check("深蓝黑->暗色", palette_style(20, 25, 60) == "dark")
check("中灰->白卡", palette_style(140, 142, 145) == "white")
check("浅粉->粉彩", palette_style(255, 190, 215) == "pastel")
check("鲜艳蓝->渐变", palette_style(30, 120, 240) == "gradient")
check("鲜艳红->渐变", palette_style(230, 40, 60) == "gradient")

# ---- 静态检查 ----
all_kt = "\n".join(p.read_text() for p in SRC.glob("*.kt"))
check("无壁纸画廊引用", "wallRes" not in all_kt and "preview_wall" not in all_kt
      and "showWallPreview" not in all_kt)
check("无主题包", "packs" not in all_kt and "配色方案" not in all_kt)
check("无照片取色入口", "照片取色" not in all_kt and "pickPalettePhoto" not in all_kt and "extractColors" not in all_kt)
check("裁切拖动缩放", "ACTION_POINTER_DOWN" in all_kt and "requestDisallowInterceptTouchEvent" in all_kt)
check("裁切旋转翻转", "左转" in all_kt and "右转" in all_kt
      and "水平翻转" in all_kt and "垂直翻转" in all_kt and "postRotate" in all_kt)
check("裁切比例选择", all(x in all_kt for x in ["自由", "1:1", "4:3", "3:4", "16:9"]))
check("背景/相框选图都过裁切", all_kt.count("showCrop(") >= 3)
check("调色盘渐变上桌面", "skinBgBitmap(c, style, corner, widthDp, heightDp)" in all_kt and "palette_on" in all_kt)
check("无跳过字样", "跳过" not in all_kt)
check("壁纸图已删", not list((ROOT/"app/src/main/res/drawable-nodpi").glob("wall_*")))

# ---- APK 内容 ----
apk = ROOT / "update/lanjing-1.0.apk"
if apk.exists():
    names = zipfile.ZipFile(apk).namelist()
    check("APK 无 wall_ 图", not any("wall_" in n for n in names))
    size_mb = apk.stat().st_size / 1024 / 1024
    print(f"APK 大小 {size_mb:.1f}MB")
    check("APK < 16MB（原 35MB）", size_mb < 16)
else:
    check("APK 存在", False)

print(f"\n{len(fails)} 项失败" if fails else "\n全部通过")
sys.exit(1 if fails else 0)

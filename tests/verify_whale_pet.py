#!/usr/bin/env python3
"""鲸鱼宠物组件静态验收：素材/布局/provider/状态机/互动约束。"""
import os, re, sys
ROOT = os.path.join(os.path.dirname(__file__), "..")
fails = []
def check(cond, msg):
    print(("PASS " if cond else "FAIL ") + msg)
    if not cond: fails.append(msg)
def read(p):
    with open(os.path.join(ROOT, p), encoding="utf-8") as f: return f.read()

# 素材：8 层 webp 在 drawable-nodpi，总大小约 300KB 内
names = ["whale_happy","whale_sleepy","whale_thirsty","spout_0","spout_1",
         "spout_2","spout_3","whale_shadow"]
tot = 0
for n in names:
    p = os.path.join(ROOT, f"app/src/main/res/drawable-nodpi/{n}.webp")
    check(os.path.isfile(p), f"素材 {n}.webp 存在")
    if os.path.isfile(p): tot += os.path.getsize(p)
check(tot <= 300_000, f"素材总大小 {tot}B <= 300KB")

layout = read("app/src/main/res/layout/widget_whale.xml")
check(layout.count("<ImageView") == 3, "三层 ImageView 叠加")
check("transparent" in layout, "背景透明")
check('android:id="@+id/whale_capsule"' in layout
      and 'android:layout_gravity="center_horizontal"' in layout
      and "@drawable/bg_whale_capsule" in layout, "底部居中胶囊")
check('android:textColor="#FFFFFF"' in layout, "胶囊白字")
check('android:layout_height="30dp"' in layout, "+1 杯本体高 30dp")
check('android:layout_width="48dp"' in layout
      and 'android:layout_height="40dp"' in layout,
      "+1 杯透明外扩点击区 48x40dp")
check('android:maxWidth="90dp"' in layout, "胶囊文字区90dp不截断杯数")
capsule = read("app/src/main/res/drawable/bg_whale_capsule.xml")
check("#9E0F172A" in capsule and 'android:radius="20dp"' in capsule,
      "胶囊深色半透明全圆角")
# 白字压在胶囊+纯白壁纸复合色上的对比度（WCAG 相对亮度）
def _lum(rgb):
    def f(x):
        x /= 255
        return x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4
    r, g, b = map(f, rgb)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
_alpha = 0x9E / 255
_comp = tuple(round(_alpha * c + (1 - _alpha) * 255)
              for c in (0x0F, 0x17, 0x2A))
_contrast = 1.05 / (_lum(_comp) + 0.05)
check(_contrast >= 4.5,
      f"纯白壁纸上白字对比度 {_contrast:.2f} >= 4.5")
check("autoSizeTextType" in layout and 'maxLines="1"' in layout,
      "文案单行自动缩字号")
check("ViewFlipper" not in layout, "无 ViewFlipper")

prov = read("app/src/main/res/xml/widget_pet.xml")
check('targetCellWidth="2"' in prov and 'targetCellHeight="2"' in prov,
      "只 2x2")
check('resizeMode="none"' in prov, "不可拉伸改规格")
check('widgetFeatures="reconfigurable"' in prov, "安卓12+长按可重配置")
check("widget_whale" in prov, "initialLayout 鲸鱼布局")

kt = read("app/src/main/java/cn/widgetisland/app/WhalePet.kt")
check(kt.count("setImageViewResource") >= 3, "三层 setImageViewResource")
check("setImageViewBitmap" not in kt, "不通过 RemoteViews 传位图")
check("goAsync()" in kt, "摸一摸 goAsync")
check("Thread.sleep(1500" in kt, "反应帧约1.5秒恢复")
check("3000L" in kt, "+1 杯3秒防误触")
check("whale_metric" in kt and '"water"' in kt, "指标按实例保存默认喝水")
check("hour >= 22 || hour < 6" in kt, "22-6点困了")
check("pct < 30 && hour >= 14" in kt, "白天喝水<30%且过14点渴了")
check("maxOf(1, spout)" in kt, "困了喷水至少1档")
check("点我去设置" in kt and "nodata" in kt, "无数据点我去设置")
for t in ["已喝 $n/$goal 杯", "今天走了", "今天专注了", "困啦"]:
    check(t in kt, f"文案「{t}」")
check("嘿嘿" not in kt.replace("不再用「嘿嘿」/「已记录」替换", "")
      and "whale_react_text" not in kt,
      "反应帧不替换文字（无嘿嘿/已记录）")
_kt_code = "\n".join(l for l in kt.splitlines()
                     if not l.strip().startswith("//"))
check("refreshAll" not in _kt_code, "+1/撤销不走 refreshAll 防抖")
check(".commit()" in kt, "+1 杯同步落盘 commit")
check("WaterWidget().push(c)" in kt,
      "读 water_n 的喝水组件点对点推送")
check("AlarmManager" not in kt and "Service" not in kt.replace("不起 Service", ""),
      "不新增闹钟/Service")
check("contentDescription" in kt.lower() or "ContentDescription" in kt,
      "无障碍描述")

# 旧宠物删除、类名保留保已放置组件
check(not os.path.exists(os.path.join(
    ROOT, "app/src/main/java/cn/widgetisland/app/Pet.kt")), "旧 Pet.kt 已删")
allkt = ""
for dp, _, fs in os.walk(os.path.join(ROOT, "app/src/main/java")):
    for f in fs:
        if f.endswith(".kt"):
            allkt += open(os.path.join(dp, f), encoding="utf-8").read()
check("petBitmap" not in allkt and "petState" not in allkt, "旧宠物逻辑清零")
check("class PetWidget" in kt, "PetWidget 类名保留（已放置组件不丢）")
check("电子宠物" not in allkt, "用户可见旧名清零")
mani = read("app/src/main/AndroidManifest.xml")
check("WHALE_TAP" not in mani and "WHALE_CUP" not in mani
      and "WHALE_UNDO" not in mani
      and 'broadcast(c, PetWidget::class.java, "WHALE_CUP"' in kt,
      "Manifest 无自定义 action，鲸鱼按钮走显式 PendingIntent")
check("whale_undo_until" in kt and '"撤销"' in kt
      and "撤销刚才记录的一杯" in kt, "+1后3秒撤销按钮+无障碍")
check("undoWindow" in kt and kt.count("Thread.sleep(1500") >= 2,
      "goAsync两段推回（表情/按钮）")
detail = read("app/src/main/java/cn/widgetisland/app/DetailEditors.kt")
check("waterGoalControls" in detail and "每日目标杯数" in detail
      and "重置今天的杯数" in detail and "按天自动清零" in detail,
      "App页目标杯数入口+杯数重置+说明")
check(detail.count("waterGoalControls(p, instanceId, refresh)") >= 2,
      "鲸鱼页与喝水页都有目标/重置入口")
check(detail.count('listRow("自定义每日目标杯数') == 1
      and '"6" to "6 杯"' not in detail
      and '"work", "weather"' in detail,
      "只留自定义杯数入口（无快捷档/编辑内容重复），下接重置")
check("PET_FEED" not in mani, "旧喂食广播删除")
base = read("app/src/main/java/cn/widgetisland/app/BaseWidget.kt")
check("this !is PetWidget" in base, "鲸鱼不套风格底板/自选背景")
main = read("app/src/main/java/cn/widgetisland/app/MainActivity.kt")
check('W("pet", "鲸鱼宠物"' in main, "目录鲸鱼宠物")
check('w.id == "pet" || w.id == "decision") listOf("2×2")' in main, "规格只给 2x2")

print("\n%d failures" % len(fails))
sys.exit(1 if fails else 0)

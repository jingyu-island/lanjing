#!/usr/bin/env python3
"""文字显示异常 + 添加教程静态验证（无模拟器）。"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
kt = {p.name: p.read_text() for p in (root/'app/src/main/java/cn/widgetisland/app').glob('*.kt')}
allkt = "\n".join(kt.values())
checks = []
def chk(name, cond): checks.append((name, bool(cond)))

chk('fitSingleLine 定义(单行+省略+自适应)', 'fun MainActivity.fitSingleLine' in allkt
    and 'measureText' in allkt and 'COMPLEX_UNIT_SP' in allkt
    and 'BREAK_STRATEGY_SIMPLE' in allkt)
chk('pill 走 fitSingleLine', 'fitSingleLine(this, 11f)' in allkt)
chk('chip 走 fitSingleLine', allkt.count('fitSingleLine(this, 11f)') >= 2)
chk('风格按钮文案缩短', 'plainRow("风格偏好"' in kt['MinePage.kt']
    and '风格偏好：${vibeName()}' not in kt['MinePage.kt'])
chk('组件卡描述限2行', 'minLines = 2; maxLines = 2' in kt['LibraryPage.kt'])
chk('预览大字单行自适应', 'fitNow(this, 6.5f)' in kt['PreviewPage.kt'])
chk('预览超高缩到容纳不裁字', 'fittingPreview' in kt['PreviewPage.kt']
    and 'desiredH > box.height' in kt['PreviewPage.kt'])
chk('组件库预览槽内居中', 'oldLp.width, oldLp.height, Gravity.CENTER'
    in kt['LibraryPage.kt'])
chk('预览字号宽高双约束', 'minOf(actualH / 150f, actualWdp / 150f)' in kt['PreviewPage.kt'])
chk('高规格内容纵向分布', 'actualH >= 200' in kt['PreviewPage.kt']
    and 'spacer(0.6f)' in kt['PreviewPage.kt'])
chk('缩字号留8%余量', 'avail / textW * 0.92f' in kt['TextFit.kt'])
chk('预览文字兜底限行', 'fun capText' in kt['PreviewPage.kt'])
chk('单行输入框 setSingleLine 多处', allkt.count('setSingleLine(true)') >= 8)
# widget XML 全部 TextView 有 maxLines
missing = []
for f in (root/'app/src/main/res/layout').glob('*.xml'):
    for m in re.finditer(r'<(TextView|TextClock|Chronometer)[^>]*>', f.read_text()):
        if 'maxLines' not in m.group(0): missing.append(f.name)
chk('桌面组件XML文字全限行', not missing)
# 添加：统一手动添加，详情底部主按钮出轻提示，完整教程在组件库
chk('无App内放置请求', 'requestPinAppWidget' not in allkt
    and 'isRequestPinAppWidgetSupported' not in allkt
    and 'pin_unsupported' not in kt['ManualAddGuide.kt'])
chk('卡片详情无怎么添加按钮', 'howToAddButton' not in allkt
    and 'outlinePill("怎么添加")' not in allkt
    and allkt.count('pill("去桌面添加"') == 1
    and 'showHowToAdd(w, selectedSpec)' in allkt)
chk('轻提示文案与规格', '在小组件列表里找「$displayName」，选 $chosenSpec' in allkt
    and 'val chosenSpec = spec ?: defaultSpec(w)' in allkt)
chk('轻提示三操作', all(x in kt['ManualAddGuide.kt'] for x in
    ('pill("去桌面"', 'outlinePill("复制名称")', 'outlinePill("完整教程")',
     'ClipData.newPlainText', 'scrollToManualGuide()')))
chk('不弹完整三步弹窗', 'showManualGuide' not in allkt
    and 'LiquidAlertBuilder' not in kt['ManualAddGuide.kt'])
chk('无快速/一键添加文案', '快速添加' not in allkt and '一键添加' not in allkt)
chk('轻提示防重复与自动消失', 'dismissManualAddHint()' in allkt
    and 'postDelayed(autoDismiss, 10_000)' in allkt)
chk('回App数量增加提示', 'last_placed_count' in kt['MainActivity.kt']
    and 'count > last' in kt['MainActivity.kt']
    and '"已添加组件"' in kt['MainActivity.kt'])
chk('无对标/原版/分类编辑器文案', not any(w in allkt for w in ('对标','原版','分类编辑器')))
chk('组件设置说明说人话', '点一个组件，改它的内容和设置' in allkt)
chk('更新区不露versionCode/更新源', '（versionCode' not in allkt and '更新源' not in allkt)
chk('无示例/演示/崩溃日志用户文案', not any(w in allkt for w in ('示例','演示','崩溃日志','已记录日志')))
chk('退出确认(手势+旧返回)', 'fun MainActivity.confirmExit()' in allkt
    and 'registerOnBackInvokedCallback' in allkt and 'override fun onBackPressed()' in allkt)
chk('配置页返回不拦', 'navWrap.visibility == View.GONE' in allkt)
failed = [n for n, ok in checks if not ok]
for n, ok in checks: print(('PASS' if ok else 'FAIL'), n)
print(f"{len(checks)-len(failed)}/{len(checks)} passed", ('missing xml: '+str(missing)) if missing else '')
sys.exit(1 if failed else 0)

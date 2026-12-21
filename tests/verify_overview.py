from pathlib import Path
root = Path(__file__).resolve().parents[1]
preview = (root/'app/src/main/java/cn/widgetisland/app/PreviewPage.kt').read_text()
life = (root/'app/src/main/java/cn/widgetisland/app/WidgetsLife.kt').read_text()
extra = (root/'app/src/main/java/cn/widgetisland/app/ExtraWidgets.kt').read_text()
readme = (root/'README.md').read_text()
emoji = (root/'docs/emoji-inventory.md').read_text()
checks = {
 'preview balanced orphan guard': 'BREAK_STRATEGY_BALANCED' in preview,
 'calendar weekday header': 'weekNames' in preview and '"一", "二", "三", "四", "五", "六", "日"' in preview,
 'steps semantic break': '目标 %,d 步\\n%.1f 公里' in preview and '目标 %,d 步\\n%.1f 公里 · %d 千卡' in life,
 'ocean semantic break': '${scene.tip}\\n$moonName $illum%' in preview and '${scene.tip}\\n$moonName $illum%' in extra,
 'sticker semantic break': '\\n点桌面换' in preview and '\\n点我换' in extra,
 'display overview exists': (root/'docs/component-overview.png').stat().st_size > 100_000,
 'check overview exists': (root/'docs/component-overview-check.png').stat().st_size > 100_000,
 'readme links both modes': 'component-overview-check.png' in readme and '展示版' in readme,
 'emoji inventory only': '本轮只盘点和评估，不改渲染' in emoji and '海洋组件' in emoji and '贴纸' in emoji,
}
failed=[k for k,v in checks.items() if not v]
for k,v in checks.items(): print(('PASS' if v else 'FAIL'),k)
raise SystemExit(1 if failed else 0)

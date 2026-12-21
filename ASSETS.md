# 素材清单与许可证

代码及原创素材采用 PolyForm Noncommercial License 1.0.0（非商业，见 LICENSE）。
项目名称「蓝鲸小岛」、吉祥物小蓝鲸形象、应用图标与桌面宠物渲染图为品牌资产，保留所有权利、不授权：fork 或再发布必须改名并更换吉祥物、图标与宠物渲染图（见 BRAND.md）。
本文件逐项记录仓库与 APK 内非代码素材的来源与许可证。
来源无法确认的一律标记「待确认」，不编造来源。

## 已移除

- 100 张内置壁纸（动漫/风景/极简/治愈/星空五系列）与主题包：此前已从 APK 与仓库移除，
  壁纸页改为「主题调色」（调色盘），桌面预览可「选我的图片」做背景。
  原图备份在仓库外的 `assets-src/`（已被 .gitignore 忽略，不参与构建、不随仓库分发）。
  历史说明：其中动漫系列含 David Revoy 的 Pepper&Carrot 插画（CC BY 4.0，Wikimedia Commons），
  其余为 Unsplash 摄影作品（Unsplash License）；移除后不再分发，无需再标注。
- `assets/media-generation-lanjing-icon-0-*.webp`、
  `assets/media-generation-widget-island-icon-0-*.webp`、
  `assets/media-generation-widget-island-icon2-0-*.webp`：
  未使用的 AI 生成图标草稿，本次从仓库删除（从未进入 APK）；
  `assets/media-generation-*.json` 生成记录（含签名 CDN 链接）一并删除。

## 图片（APK 内）

| 文件 | 用途 | 来源 | 许可证 |
|---|---|---|---|
| `app/src/main/res/drawable-nodpi/photo_1.webp`（落日海岸） | 照片相框默认图、相框预览 | 本项目程序生成（渐变+山形模板换色） | 随本项目 PolyForm Noncommercial 1.0.0 |
| `app/src/main/res/drawable-nodpi/photo_2.webp`（深海蓝） | 照片相框默认图 | 同上 | 随本项目 PolyForm Noncommercial 1.0.0 |
| `app/src/main/res/drawable-nodpi/photo_3.webp`（森野） | 照片相框默认图 | 同上 | 随本项目 PolyForm Noncommercial 1.0.0 |
| `app/src/main/res/drawable-nodpi/photo_4.webp`（紫霞） | 照片相框默认图、音乐组件默认封面 | 同上 | 随本项目 PolyForm Noncommercial 1.0.0 |
| `app/src/main/res/drawable/mascot.xml`（完整版）、`mascot_silhouette.xml`（极简剪影）、`mascot_details.xml`（细节层） | 吉祥物（组件库头图、「我的」页、工牌/桌面组件、通知小图标） | 本项目手写 VectorDrawable 矢量（几何扁平小鲸鱼：SVG钢笔路径迭代渲染修正后转VectorDrawable，侧面朝右、豆子形身体、连体对称横向尾鳍、浅腹褶皱、细弧喷水，4色 #3B82F6/#DBEAFE/#93C5FD/#1E3A5F，手工坐标，不依赖外部图片） | 本项目手写矢量；品牌资产，不授权 |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` + `ic_launcher_background.xml`、`app/src/main/res/mipmap-anydpi-v26/ic_launcher*.xml` | 应用图标（API 26+ 自适应图标：浅蓝渐变底 #E3EFFF→#C4DBFF + 完整彩色鲸鱼，含浅蓝腹部/小鳍/眼睛/腮红/两道喷水，占可见区约65%、整体右移约3%并位于安全区） | 本项目手写矢量；品牌资产，不授权 | 品牌资产，不授权 |
| `app/src/main/res/mipmap-*/ic_launcher*.png` | 应用图标（API 26 以下兼容，各密度方/圆版） | 由上述手写矢量路径程序渲染导出（浅蓝渐变底+完整彩色鲸鱼，整体右移约3%） | 本项目手写矢量；品牌资产，不授权 |

## 已替换（AI 生成图，2026-12-18）

- 原 AI 生成吉祥物 `mascot.webp`、由其导出的旧应用图标 PNG 与仓库内源图
  `assets/media-generation-lanjing-icon-cute-*.webp` 已全部删除，
  替换为上表手写矢量吉祥物与图标，不再分发 AI 生成图，无待确认项。

## 矢量与布局资源

`app/src/main/res/drawable/*.xml`（组件背景、表盘、相框等）与
`app/src/main/res/layout/*.xml` 均为本项目手写代码，随本项目 PolyForm Noncommercial 1.0.0；
其中吉祥物与图标前景/背景为品牌资产，不授权（见上表）。

## 字体（APK 内，均为 SIL Open Font License 1.1）

许可证全文见 `app/src/main/assets/licenses/OFL.txt`（含各字体版权行），
APK 内另有 `app/src/main/assets/CREDITS.txt`。

| 文件 | 字体 | 来源 | 版权 |
|---|---|---|---|
| `app/src/main/assets/fonts/lxgw-wenkai-lite.ttf` | 霞鹜文楷 Lite | https://github.com/lxgw/LxgwWenKai-Lite | Copyright 2021-2024 LXGW；Copyright 2020 The Klee Project Authors |
| `app/src/main/assets/fonts/noto-serif-sc.ttf` | 思源宋体 Noto Serif SC（子集） | Google Fonts | (c) 2017-2024 Adobe |
| `app/src/main/assets/fonts/ma-shan-zheng.ttf` | 马善政 | Google Fonts / https://github.com/googlefonts/mashanzheng | Copyright 2018 The MaShanZheng Project Authors |
| `app/src/main/assets/fonts/zcool-kuaile.ttf` | 站酷快乐体 | Google Fonts / https://github.com/googlefonts/zcool-kuaile | Copyright 2018 The ZCOOL KuaiLe Project Authors |
| `app/src/main/assets/fonts/zhi-mang-xing.ttf` | 芝芒行书 | Google Fonts / https://github.com/googlefonts/zhimangxing | Copyright 2018 The ZhiMangXing Project Authors |

OFL 1.1 允许嵌入软件分发，要求保留版权与许可证文本，字体文件不得单独出售；
霞鹜文楷的保留字体名（霞鹜/LXGW 等）不得用于修改版命名。本项目未修改字体字形
（思源宋体为子集化，仍按 OFL 分发）。

## 文案内容

以下文案均为本项目原创，随本项目 PolyForm Noncommercial License 1.0.0：

- 每日一句：48 句（成长/治愈/行动/山海四类），逐句来源清单见
  `docs/quote-sources.md`；
- 今日运势：24 签的签文、宜忌与幸运色/幸运数文案；
- 海洋场景：6 个场景的名称与副文案
  （鲸游、日出海面、月下潮汐、贝壳沙滩、灯塔守望、深海星光）；
- 使用小贴士：「我的 → 关于 → 使用小贴士」中的条目文案。

## 用户图片

用户自选照片（相框、组件背景、桌面预览背景）只存本机，不随仓库/APK 分发。

## 桌面宠物渲染图

`assets/pets/` 下小蓝鲸分层渲染图（`whale_happy.png`、`whale_sleepy.png`、
`whale_thirsty.png`、`spout_0.png`–`spout_3.png`、`whale_shadow.png` 及各自
128px/64px 缩小版、`whale_preview_light.png`、`whale_preview_dark.png`）
均为本项目原创脚本生成（Blender 程序建模，脚本 `tools/pet/render_whale.py`），
无外部模型、贴图或字体；属吉祥物形象，为品牌资产，不授权，fork 须更换。

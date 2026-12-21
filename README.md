# 蓝鲸小岛（安卓版，原小组件岛）

原创实现的桌面小组件 App，灵感来自 WidgetIsland，未使用其代码。
包名 `cn.widgetisland.app`，版本 1.0。

下载：https://lanjingxiaodao.mysxl.cn/

源码：https://github.com/jingyu-island/lanjing

[English](README.en.md)

![蓝鲸小岛 26 个组件总览（展示版，示例数据）](docs/component-overview.png)

总览图按统一格宽绘制，示图尺寸与标注规格成正比。另有[检查版总览](docs/component-overview-check.png)，保持真实默认状态用于查空状态与文案；系统表情符号的替换评估见 [docs/emoji-inventory.md](docs/emoji-inventory.md)。

## 功能
- 26 个可自由拉伸的桌面小组件：时钟、月历、电量、天气、音乐、待办、番茄钟、倒数日、纪念日、照片相框、步数等
- 主界面：组件库（搜索/分类/收藏/手动添加教程）、桌面预览、主题调色、我的（外观/组件/权限/备份与恢复/关于）
- 添加方式：所有手机统一手动添加（长按桌面空白处，在小组件列表里搜「蓝鲸」后拖出）；App 内不直接放置组件
- 诊断体检：「我的 → 关于」可只读查看版本、设备、桌面组件、权限与最近出错摘要，并复制诊断信息；不包含照片、待办/便签内容、更新地址或完整出错堆栈
- 系统要求：Android 5.0（API 21）及以上；API 26+ 用自适应图标，API 21–25 用普通 mipmap 图标（五档密度方/圆两套齐全）
- 隐私与联网：设置、待办、便签和照片只存本机；联网只有检查更新（拉版本信息/下载安装包）和天气查询；天气数据来自 Open-Meteo.com(CC BY 4.0)，搜索城市时输入的城市名会发送给 Open-Meteo 接口，查询天气时会发送所选城市的经纬度；步数、音乐、蓝牙等权限只在对应组件需要时读取，状态与系统设置入口在「我的 → 权限」

## 许可证
代码及原创素材采用 PolyForm Noncommercial License 1.0.0（非商业使用、修改与分发；商业使用须事先取得书面许可），见 [LICENSE](LICENSE)。
项目名称「蓝鲸小岛」、吉祥物小蓝鲸形象、应用图标与桌面宠物渲染图为品牌资产，保留所有权利、不在授权范围内：fork 或再发布必须改名并更换吉祥物、图标与宠物渲染图，不得以「蓝鲸小岛」之名对外发布（事实性提及来源除外），见 [BRAND.md](BRAND.md)。
素材与字体的来源和许可证逐项见 [ASSETS.md](ASSETS.md)（字体为 SIL Open Font License 1.1，第三方素材按其各自许可证）。

## 构建
手动流水线编译（aapt2 → javac → kotlinc → d8 → zipalign → apksigner），脚本 `build.sh`；
工程也含 Gradle 配置，可用 Android Studio 打开。
需要：JDK 17、Android SDK（platform 34 + build-tools 34.0.0）、Kotlin 编译器（kotlinc）。
SDK 路径和签名信息不写死在仓库里，全部从环境变量读取，缺失时脚本报错停止：

| 环境变量 | 必填 | 说明 |
|---|---|---|
| `ANDROID_SDK_ROOT` | 是 | Android SDK 目录（或用 `ANDROID_HOME`） |
| `JAVA_HOME` | 是 | JDK 17 目录 |
| `KEYSTORE_PATH` | 是 | 签名 keystore 路径（放在仓库外，不要提交） |
| `KEYSTORE_PASSWORD` | 是 | keystore 密码 |
| `KOTLIN_HOME` | 否 | Kotlin 编译器目录；不填用 PATH 里的 kotlinc |
| `KEY_ALIAS` / `KEY_PASSWORD` | 否 | 密钥别名 / 密钥密码（与 keystore 密码不同时） |
| `BUILD_TOOLS_VERSION` / `COMPILE_SDK` | 否 | 默认 34.0.0 / 34 |
| `OUTPUT_APK` | 否 | 额外拷贝一份 APK 到此路径 |

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk17
export KOTLIN_HOME=/path/to/kotlinc   # kotlinc 已在 PATH 时可省略
export KEYSTORE_PATH=/path/to/release.keystore
export KEYSTORE_PASSWORD='你的密码'
./build.sh
# 产物：build/widget-island.apk，并同步 update/lanjing-<版本>.apk 与 update/version.json（含 SHA-256）
```

没有现成 keystore 时先自己生成一把（之后每个版本都必须用同一把，否则无法覆盖安装）：

```bash
keytool -genkeypair -keystore release.keystore -alias lanjing -keyalg RSA -keysize 2048 -validity 10000
```

keystore 文件和密码不要提交到仓库（`.gitignore` 已忽略 `*.keystore`/`*.jks`），并另外备份一份。

## 发新版
1. 改源码（app/src/main/java/cn/widgetisland/app/）
2. 跑 `./release.sh`（自动递增 version.properties 的 versionCode 并打包；改版本名用 `./release.sh 1.1`）
3. 先把 `update/lanjing-<版本>.apk` 传到更新源，再覆盖 `update/version.json`
   （应用内更新会校验 version.json 里的 SHA-256，不要删改这一项）

## v2.0 (2026-12-17)
- 12 个可拉伸桌面小组件：时钟(TextClock)、月历(今天高亮)、电量(真实)、天气(示例)、音乐(切歌/播放)、待办、番茄钟(真计时 Chronometer+闹钟+通知/震动)、倒数日、照片相框(内置4图轮换/自选照片)、计数器、步数(示例)、便签
- 主界面：头图横幅、6 色主题切换(同步组件标题色)、12 组件精美卡片库（添加方式现统一为手动添加）、8 张原创壁纸预览并一键设为桌面壁纸、待办/便签/倒数日编辑、相框选图
- 素材：res/drawable-nodpi 8 壁纸+4 照片(代码生成渐变风景)、原创图标
- kotlinc 已固化到 ~/workspace/android-sdk/kotlinc，build.sh 不再依赖 /tmp
- APK 约 6.2MB，versionCode 2

## v3.0 (2026-12-17) UI 大改，对齐网页版
- 14 组件：新增习惯打卡（连续天数/点按打卡）、每日一句（每日轮换/点按换一句）
- 主界面四页签：组件库（吉祥物头图、搜索、分类标签、收藏♥、真实样式预览卡、尺寸角标、手动添加说明/收藏/进预览）、桌面预览（手机框+壁纸+状态栏+组件网格+Dock、随机搭配、长按移除、一键设壁纸）、主题壁纸（5 主题包一键换装、5 风格、8 主题色、8 壁纸画廊）、我的（吉祥物卡、待办/便签/习惯/倒数日编辑、相框选图、使用贴士）
- 五种组件风格（玻璃/白卡/渐变/粉彩/暗色）全局切换，预览与桌面真组件同步（applyStyle 改背景+文字色，月历日期色自适应）
- 动画：页签切换滑动淡入、卡片错峰入场、按压缩放、收藏心跳
- versionCode 6，APK 约 6.6MB

## v3.2 (2026-12-17) 照片相框多图
- 照片相框支持多张自选图片：「我的」页可一次多选（ACTION_OPEN_DOCUMENT + EXTRA_ALLOW_MULTIPLE），最多保留 9 张，存 filesDir/photos/photo_0.jpg…，追加不超上限，Toast 说明实际存入/跳过/失败张数
- 桌面点按在自选图之间轮换（文案「我的照片 2/5 · 点我换一张」），不再切回内置图；无自选图时保持 4 张内置图轮换
- 兼容旧版单图：旧 photo.jpg 存在且新目录为空时自动迁移为第一张自选图
- 「我的」页显示自选图数量（x/9），可清空自选图回到内置图；组件库相框描述改为「多张自选照片轮换」
- 缩放沿用宽>800 缩到 800、JPEG 88；解码前按尺寸采样防大图/竖长图 OOM，解码失败跳过并计数，组件显示时损坏图顺延下一张
- versionCode 8

## v3.5 (2026-12-17) 应用内更新（以 v3.3 为基线的更新包）
- 新增 UpdateManager.kt：拉取固定 URL 的 version.json 比对 versionCode → 弹窗看更新说明 → 带进度下载 APK（可选 SHA-256 校验）→ PackageInstaller 调起系统安装器覆盖安装；含「安装未知应用」权限引导（跳系统设置开启）；启动时每天最多静默检查一次（仅已配置真实更新源时）
- 「我的」页新增「应用更新」卡：当前版本、检查更新按钮、更新源地址可改（存 SharedPreferences，优先于代码默认值）；版本号改为动态读取（修掉写死的 v3.2 文案）
- 新增权限 INTERNET、REQUEST_INSTALL_PACKAGES
- 含 v3.4 修复：14 组件全限定类名、标签「蓝鲸小岛·xx」可在原子组件搜「蓝鲸」、widget XML configure=MainActivity 并处理 EXTRA_APPWIDGET_ID
- 更新源占位：UpdateManager.DEFAULT_UPDATE_URL = https://YOUR-HOST.example.com/lanjing/version.json；模板在 update/version.json
- 托管方法：把 version.json 与 APK 放同一 HTTPS 静态目录（自有服务器 Nginx/Caddy、OSS/COS/R2 公开读、GitHub Releases+raw 均可）；发新版 = versionCode+1 打包 → 上传 APK → 改 version.json。必须 HTTPS
- 注意：v3.3 及更早版本没有应用内更新功能，这次 v3.5 需手动覆盖安装一次，之后才能在 App 里更新
- versionCode 11，APK 约 6.5MB，SHA-256 a4596a73cf569b32373262b2e5895a35bcd9f586b888348d4f4a1626d444e5dc

## v3.7 (2026-12-17) 对标原版补齐
- 深挖对比报告见 COMPARISON.md（原版 5 尺寸壳+模板库、assets 分类、功能有无表）
- 新增 6 组件共 20 个：表盘时钟、喝水提醒（每日8杯）、下班倒计时、决策抽签（吃什么）、快捷面板（闹钟/日历/相机/设置）、今日运势（每日一签），均原创实现
- 新增 8 张原创程序生成壁纸，预览背景共 16 张
- 更新源默认改为 CNB 直链，地址自动清洗空格/零宽字符，旧 muse.ai 地址自动回落
- versionCode 13，APK 约 6.8MB

- v3.9 (15)：添加流程简化（详情同页选样式/配置页完成；添加方式现统一为手动添加），含 v3.8 闪退修复。本地打包，待确认后再传 CNB。
- v4.0 (16)：新增恋爱纪念日组件（21 个）；自定义照片入口显眼化（组件库相框卡/详情页/配置页/我的缩略图条）。本地打包，待确认后再传 CNB。

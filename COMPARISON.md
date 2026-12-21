# WidgetIsland 原版深挖 vs 蓝鲸小岛 对比报告

> 方法：只读解析 APK 包结构（zip 条目、aapt2 badging、craft-anything android-package-show 的 Manifest 组件清单、assets 目录分类统计）。原包已加壳（application=`com.stub.StubApp`，classes.dex 47.5MB 仅 4 个壳类），未反编译、未提取/复用其代码与素材；下文功能判断来自组件类名、assets 目录名与权限，属结构推断，标注处已说明。

## 1. 原版基本面

| 项 | WidgetIsland（原版） | 蓝鲸小岛 v3.6 → v3.7 |
|---|---|---|
| 包名 / 版本 | `cn.widgetisland.theme` 1.5.5 (65)，minSdk 23 / target 33 | `cn.widgetisland.app` 3.6 (12) → 3.7 (13)，minSdk 21 / target 34 |
| APK 体积 | 195,408,363 B（约 186MB），8394 条目，解压约 247MB | 约 6.5MB → v3.7 约 7MB（见打包结果） |
| 体积构成 | assets 92.2MB、res 53.7MB、classes.dex 47.5MB、lib 36.6MB、resources.arsc 3.1MB | 纯原生 Kotlin + 壁纸/照片素材，无广告/推送/支付 SDK |
| 组件总数（Manifest） | Activity 250、Service 42、Provider 32、Receiver 22、alias 1 | Activity 1、Receiver 14 → 20 |
| 其中自有业务 Activity | 约 70 个（其余为广告/支付/推送/分享 SDK） | 1 个（四页签单 Activity） |
| 权限 | 约百项：定位（含后台）、悬浮窗、无障碍、通知监听、蓝牙、媒体/存储、壁纸、快捷方式、各家桌面读写、QUERY_ALL_PACKAGES 等 | INTERNET、REQUEST_INSTALL_PACKAGES、VIBRATE、POST_NOTIFICATIONS、SCHEDULE_EXACT_ALARM（5 项） |

体积大头不是功能代码：字体 37.65MB、壁纸素材 20.97MB、原生库 36.6MB、广告/推送/支付等 SDK 与壳。蓝鲸小岛小，是因为没塞这些，不等于组件功能必然少——但模板/素材量确实差几个数量级，见下。

## 2. 原版小组件机制（关键结构）

原版桌面组件不是「一种功能一个 Receiver」，而是 **5 种尺寸壳 + 模板渲染**：

- Receiver 仅 5 个：`W1H2 / W2H1 / W2H2 / W4H2 / W4H4 AppWidgetProvider`，各自带 `APPWIDGET_CONFIGURE` 配置页；
- 另有 `StackWidgetService`（堆叠组件）、`AppWidgetContentProvider/FileProvider`、动态组件 `AppWidgetDynamicActivity`、海洋组件服务、歌词旋转动态服务等；
- 编辑器 Activity 按类型分：`Calendar / Clock / Panel / Photo / Power / Work / ShortCut` Editor，外加通用组件编辑器、照片编辑（捏合/像素风）、签名（静态/动态）编辑；
- 即：用户先选尺寸，再套模板（assets 里的模板包），在编辑器里换图/字/签名，渲染成 RemoteViews。模板数量决定「组件种类」观感。

蓝鲸小岛是「一种功能一个 Receiver + 自由拉伸」：v3.6 共 14 个，v3.7 补到 20 个。拉伸自由度更高，但没有原版的模板库/编辑器深度（换字体、贴纸、签名、抠图等）。

## 3. 原版 Activity 功能清单（自有业务，结构推断）

- **启动/主框架**：Welcome / Splash / AppIntroduction / WelcomeWidget / Main / WebView / Scheme（深链）/ AppWidgetSearch + 搜索结果
- **主题**：ThemeDetail / ThemePreview / ThemeEdit / QuickStart（快速创建，含 Auto/NormalCreateBroadcastReceiver）/ CustomIcon（自定义图标）
- **组件编辑**：AppWidgetEditor、PhotoEditor、PinchingPhotoEditor（捏合照片）、PixelStylePhotoEditor（像素风）、SignatureNet / SignatureDynamicNet（签名）、PanelDetail、UserAppWidgetProvider、RemoteViewsAction、ShortCutJump
- **图片处理**：PhotoSelect、UCrop 裁剪、ImportPhoto、ChooseMatting / MattingEditor（抠图）、FilterEditor（滤镜）
- **壁纸**：WallpaperDetail（图/视频）、壁纸搜索/详情、WallpaperDIYEditor、WallpaperDiyList、Grating 光栅壁纸编辑/预览、VideoWallpaperService、SensorWallpaperService（传感器动态壁纸）
- **美化/（已砍组件）**：BeautificationEditor（状态栏美化）、SkinChange（换肤）、SpiritIsLandEditor + AppNotification + AdvancedSettings（（已砍组件）/通知）、AirPods / AirPodsPreview（耳机电量岛）、SkinCheckAccessibilityService、MyNotificationListenerService、BluetoothReceiver
- **账号/付费**：Login / BindMobile / VerifyCode、VipCenter / OpenScreenVipCenter、Exchange（兑换）、AccountManager、微信/支付宝/QQ 登录支付入口
- **广告**：Reward / Interstitial（含荣耀版）+ 穿山甲/优量汇/快手/百度/Sigmob/贝兹等多家广告 SDK Activity
- **设置/其他**：About、CommonQuestion、Feedback、InstallAppList、Location、SetEnv/IPChange、AudioNet、Tutorial/TutorialDetail、PermissionManager/Request（含音视频权限页）
- **推送/更新**：极光推送 + 小米/vivo/华为/OPPO/荣耀通道、华为更新 SDK

## 4. 原版 assets 素材分类（1975 个文件，92.2MB）

| 分类 | 文件数 | 体积 | 说明（目录名推断） |
|---|---:|---:|---|
| wallpaper | 807 | 20.97MB | 约百套壁纸包（编号目录，含 data/info.json、time.png） |
| widget | 404 | 3.33MB | 组件模板：ocean 海洋 334、calendar 月历、film_painting_album 胶片相册、drink_water 喝水、flip_photo 翻页相册、ins_frosted_glass 毛玻璃、work_clock 工作时钟、salary_countdown 发薪倒数 |
| clock | 113 | 0.59MB | 表盘素材（dial 表盘/时分秒针分层图，多套） |
| baji 系列 | 82 | 约 3MB | 吧唧/徽章类模板（baji、bottle_cap 瓶盖、package） |
| worker | 65 | 1.16MB | 打工人模板 |
| tutorial | 48 | 2.43MB | 教程图 |
| workLicense | 46 | 0.30MB | 工牌模板 |
| cover | 42 | 0.39MB | W2H2/W4H2 等尺寸封面图 |
| audio | 33 | 6.27MB | 音频组件/桌面宠物语音（mp3 + 封面） |
| anim | 28 | 0.53MB | Lottie 动画（（已砍组件）、Tab、加载、广告） |
| image | 23 | 0.74MB | 通用图片 |
| font | 19 | 37.65MB | 19 款字体（圆体/数字/手写/衬线等）——单项最大 |
| acgn_lottery | 17 | 0.21MB | 二次元抽签/抽奖 |
| electronic_* | 约 39 | 约 0.9MB | 电子宠物/电子登记照（大/中/小/像素风） |
| dynamic | 12 | 0.41MB | 动态组件（lamination 覆膜圆片序列帧） |
| small_panel / card_holder / ins_* / photo_stack / cameraAlbum / flip_album / ps_box / ocean_* | 各 4–11 | 小 | 小面板、卡套、INS 风照片/音频/头像、照片堆叠、相机相册、翻页相册、像素盒、海洋组件分尺寸 |
| airPods | 5 | 1.26MB | 耳机岛素材 |
| decision | 5 | 0.03MB | 决策组件（吃什么/真心话/周末玩啥，含 decision_list/name.json） |
| choice_signature | 8 | 0.04MB | 签名素材 |
| shakeMusic / zoon / pinching / smallCard / barrage / sticker / weather / dailysentence / lottie_json / pag / shader | 各 1–9 | 小 | 摇一摇音乐、缩放、捏合、弹幕、贴纸、天气、每日一句、动画/着色器 |
| 根目录 SDK 文件 | 36 | 3.57MB | 广告 jar、加固 so（libjiagu）、华为/极光/快手配置、pinyin.json 等 |

res 另有 6018 个文件（png 3858、webp 1186、xml 2610 等，含大量 SDK 资源与混淆命名）。

## 5. 功能对比（有 / 部分 / 无）

| 功能 | 原版 | 蓝鲸小岛 v3.6 | v3.7 本次补齐 |
|---|---|---|---|
| 时钟（数字） | ✓ 多模板+字体 | ✓ | — |
| 表盘时钟 | ✓ 113 个表盘素材 | ✗ | ✓ 新增 AnalogWidget（系统 AnalogClock，原创布局） |
| 月历 | ✓ 模板 | ✓ 整月高亮 | — |
| 电量 | ✓ PowerEditor | ✓ 真实电量 | — |
| 天气 | ✓（定位权限） | △ 示例数据 | —（仍示例，需天气 API+定位授权） |
| 音乐 | ✓ 音频/摇一摇/歌词动态 | △ 歌单控制演示 | —（未接系统媒体会话） |
| 待办/便签/计数/习惯/每日一句 | ✓（含 dailysentence 素材） | ✓ | — |
| 番茄钟 | △（worker/work_clock 推断） | ✓ 真计时+闹钟通知 | — |
| 倒数日 | ✓ salary_countdown 等 | ✓ | ✓ 新增下班倒计时 WorkWidget |
| 照片相框 | ✓ 多模板（翻页/堆叠/胶片/INS/毛玻璃）+抠图滤镜 | ✓ 多图轮换（最多9张） | —（模板样式仍少） |
| 喝水提醒 | ✓ drink_water 模板 | ✗ | ✓ 新增 WaterWidget（每日8杯计数） |
| 决策抽签 | ✓ decision 模板 | ✗ | ✓ 新增 DecisionWidget（吃什么抽签） |
| 今日运势/抽签 | ✓ acgn_lottery | ✗ | ✓ 新增 LotteryWidget（每日一签） |
| 快捷面板/快捷方式 | ✓ Panel/ShortCut 编辑器 | ✗ | ✓ 新增 ShortcutWidget（闹钟/日历/相机/设置） |
| 步数 | △（ACTIVITY_RECOGNITION 权限） | △ 示例数据 | —（未接传感器） |
| 壁纸库 | ✓ 807 文件/约百套+视频/光栅/DIY/传感器壁纸 | △ 8 张预览背景 | ✓ 原创程序生成 +8 张，共 16 张预览背景（仍只换预览，不动系统壁纸，按用户要求） |
| 主题包/风格/主题色 | ✓ 主题详情/编辑/快速创建 | ✓ 5 主题包/5 风格/8 色 | — |
| 组件编辑器（换字/图/字体/贴纸/签名） | ✓ 深度编辑+19 字体 | △ 「我的」页改内容 | —（大工程，后续） |
| 自定义图标/状态栏美化/（已砍组件）/耳机岛 | ✓ | ✗ | —（需无障碍/通知监听等敏感权限，不建议默认加） |
| 抠图/滤镜/像素风照片 | ✓ | ✗ | — |
| 搜索/收藏/桌面预览 | ✓ 搜索页 | ✓ 搜索+收藏+预览+随机搭配 | — |
| 账号/VIP/付费/广告/推送 | ✓ 全套 | ✗（无广告无账号，是优势） | — 不补 |
| 应用内更新 | ✓（华为更新 SDK 等） | ✓ CNB 直链 | ✓ 默认更新源改 CNB 直链+地址清洗（修 https 开头误报） |
| 尺寸体系 | 5 种固定尺寸壳+配置页 | 自由拉伸 | — |

## 6. 结论与后续优先级

1. 原版强在**模板与素材量**（壁纸约百套、组件模板数百文件、19 字体、音频/动画）和**编辑器深度**，弱在体积、权限、广告付费。
2. 蓝鲸小岛强在轻量、无广告、自由拉伸、真功能组件（电量/番茄钟/打卡等）；短板是模板样式少、天气/步数/音乐为示例、没有深度编辑器。
3. 本次 v3.7 已补：6 个新组件（20 总数）+ 8 张原创壁纸（16 总数）+ 更新源修复。
4. 后续建议顺序：① 天气接真实 API（需用户定城市/授权定位）② 步数接传感器（需 ACTIVITY_RECOGNITION 授权）③ 组件编辑器（每组件改标题/颜色/背景图）④ 照片模板样式（拍立得/胶片/堆叠，原创绘制）⑤ 更多原创壁纸/主题包。（已砍组件）/无障碍类不建议做，权限敏感且 OriginOS 原子组件已覆盖。

## 7. v3.7 发布与 CNB 上传说明

- versionCode 12 → 13，versionName 3.6 → 3.7；`update/version.json` 已同步新版本号、apkUrl（`lanjing-3.7.apk`）、SHA-256 与更新说明。
- 传 CNB（仓库 https://cnb.cool/lanjing-2026/lanjing-releases ，Release 标签 stable）：
  1. 先上传 APK 附件 `lanjing-3.7.apk` 到 stable Release，确认直链可下载；
  2. 再上传/覆盖 `version.json`（顺序不能反，否则用户查到新版下不到包）；
  3. App 默认更新源已内置 `https://cnb.cool/lanjing-2026/lanjing-releases/-/releases/download/stable/version.json`，用户无需再手动填地址；旧版已填的 muse.ai 地址会被自动忽略回落到 CNB。
- 本报告与代码均为原创实现，未复制原版代码、素材、字体或文案。

## 8. 添加流程：原版使用逻辑 vs 蓝鲸小岛（v3.9 简化）

原版（结构推断：WelcomeWidget / QuickStart / ThemeDetail→ThemePreview→ThemeEdit / AppWidgetSearch / 5 种尺寸壳的 APPWIDGET_CONFIGURE 配置页 / 分类 Editor）：
1. 首页以模板/主题大图浏览为主，用户点的是「长什么样」，不是先选功能参数；尺寸由模板自带（W1H2/W2H1/W2H2/W4H2/W4H4 壳），不用用户先想尺寸。
2. 点模板进详情/预览，编辑（换图/字/样式）与「添加到桌面」在同一条链路上，编辑可选、不编辑也能直接加。
3. 从桌面小组件列表拖出后进对应尺寸的配置页，在配置页里选模板/样式确认，而不是被扔回 App 首页。
4. QuickStart 快速创建与 WelcomeWidget 首次引导，把新用户第一步收成「点一个现成的」。

蓝鲸小岛旧流程的问题：首页同时摆搜索+全局风格+分类+卡片三按钮（添加/收藏/眼睛预览），选样式、看预览、编辑内容分散在三个页签；从原子组件拖出后打开的是整个组件库；一键添加在 OriginOS 不弹窗时要等 1.5 秒再看手动引导弹窗。

v3.9 按原版逻辑简化（原创实现）：
- 首页新增「⚡ 一键添加」热门组件横排（时钟/月历/相框/待办/打卡/喝水），点一下直接添加；未添加过任何组件时文案切换为首次引导。
- 点组件卡片预览进详情：大图预览+五种样式同页切换+「添加到桌面」主按钮，收藏/桌面预览/编辑内容为次级入口；卡片去掉眼睛按钮，只留「＋ 添加」与收藏。
- 从桌面/原子组件拖出组件后进专属配置页：识别组件类型、大图预览、同页选样式、「✓ 完成，放到桌面」一键确认（RESULT_CANCELED 预置、确认才 RESULT_OK，符合配置页规范）；配置流程不弹通知权限、不查更新。
- 全局风格区移到组件网格之后，首页第一屏只留一键添加与搜索分类。
- 一键添加不弹窗的桌面（如 OriginOS）会被记住，下次少等直接给最后一步引导；引导文案收成一句话。

## 9. v4.1 逐项补齐（对照第 5 节清单）

已补（原创实现，共 37 个组件，versionCode 17）：
- 模板尺寸壳：1×2/2×1/2×2/4×2/4×4 五种壳，详情/配置页选模板内容（时钟/每日一句/纪念日/工牌/宠物/海洋/照片/待办）。
- 分类编辑器：「我的」页时钟/日历/面板/照片/电量/工作/快捷方式/工牌/吧唧/宠物/签名/弹幕编辑入口；详情与拖出配置页同页编辑。
- 表盘：海洋蓝/极简白/蜜桃粉/星夜黑/落日橙 5 样式（主题页与详情可切换，桌面组件同步）。
- 字体选择：默认/衬线/等宽/窄体/细体/手写（系统字体，作用于 App 与组件预览；RemoteViews 桌面组件受系统限制仍用默认字体）。
- （已砍组件）/耳机岛：桌面组件版（时间电量待办展开收起；耳机连接状态经 AudioManager 检测+手机电量），不申请悬浮窗/通知监听/无障碍。
- 电子宠物：喂食/陪玩、饱腹快乐随时间衰减、经验升级、改名。
- 抽签决策：吃什么/周末玩啥/真心话/自定义选项；今日运势保留。
- 工牌/吧唧：姓名职位公司工号可编辑（可用自选图作头像）；徽章图案文字可编辑、点按翻面。
- 其他原版模板类：发薪倒数、海洋场景、签名、弹幕、贴纸、堆叠组件。
- 照片：相框模板（普通/拍立得/胶片/堆叠/毛玻璃/翻页）+ 滤镜（原图/黑白/复古/暖阳/像素风，桌面组件真生效）。
- 天气：选城市经 Open-Meteo 刷新真实天气并缓存到组件（无定位权限）。
- 自定义图标：系统快捷方式以自定义名字钉到桌面。
- 工作/喝水可编辑：下班时间、发薪日、每日喝水目标。

仍缺及原因：
- 步数真实传感器、音乐系统媒体会话：需 ACTIVITY_RECOGNITION / 通知监听敏感权限，未默认申请，仍为示例/演示。
- （已砍组件）悬浮窗版、状态栏美化：需悬浮窗/无障碍权限，不建议默认加；已用桌面组件版替代。
- 抠图、视频/光栅/传感器壁纸、数百套模板素材与 19 款内置字体：素材量与体积工程，未抄原版素材；以程序化样式+系统字体+自选图替代。
- 账号/VIP/广告/推送：刻意不补（无广告无账号是优势）。
- 桌面组件字体：RemoteViews 不支持任意 Typeface，字体选择目前作用于 App 与预览。

## 10. v4.1 同版本继续补（versionCode 17 不变，未传 CNB）

用户要求不改版本名：保持 4.1 / versionCode 17，只补功能重新打包。
- 真步数：TYPE_STEP_COUNTER 一次性读取（硬件累计，不常驻监听），ACTIVITY_RECOGNITION 可选授权（步数详情/「我的」页入口）；未授权/无传感器时组件显示 -- 并说明，不再用示例数冒充。今日步数=累计-今日基准，基准当天首读建立、跨天以昨日最后累计近似。
- 音乐媒体会话：新增空实现 NotificationListenerService（只为读活跃媒体会话，不读通知内容），可选授权通知使用权；授权后音乐组件显示系统当前歌曲/歌手/播放状态，播放暂停/上下首控制系统播放器；未授权回落演示歌单并标注。
- 抠图：简单背景移除（四角取色+边缘洪泛+羽化），相框详情/「我的」页入口，抠图 PNG 作为透明贴纸优先显示在相框组件，原图保留可关闭；适合纯色/简单背景，复杂背景有限。
- 壁纸素材：原创程序生成新增 16 张（泡泡/波浪/星尘/弧线四类），预览背景共 32 张，仍只换预览不改系统壁纸。
- 组件字体真生效：RemoteViews 不支持任意 Typeface，改把大字按所选字体渲染成透明位图显示——桌面时钟时间、步数、音乐歌名、每日一句、恋爱纪念日天数真生效（自定义字体时；默认字体保持原 TextView/TextClock）。其余小字仍系统字体。
- 仍缺：视频/光栅/传感器壁纸、数百套模板与内置字体文件、（已砍组件）悬浮窗版（敏感权限不默认加）；账号/VIP/广告刻意不补。

## 11. 真素材（v4.1 同版本）
- 壁纸：40 张 Unsplash 高清摄影图 1080x1920 替换原程序生成壁纸，ID 清单 assets-src/unsplash-wallpaper-ids.txt，Unsplash License。
- 字体：霞鹜文楷 Lite、思源宋体（600 实例+GB2312 子集）、马善政、站酷快乐、芝芒行书，均为 OFL 1.1，assets/fonts 打包，App/预览/桌面大字真生效。

## 12. 使用者视角体验（男/女两视角，v1.0 同版本改进，未传 CNB）

方法：代码走查模拟完整流程（首次打开→找组件→添加桌面→选壁纸→自定义照片→纪念日→更新），未实机。两视角只是两种典型需求样本，不代表所有男性/女性；App 内不问性别，改做成风格偏好可选，任何人可选任意一种。

- 视角 A（男性样本，效率/深色/打工向）：首开先弹通知权限莫名其妙；37 组件找下班/发薪要翻分类，搜「工资/运动」搜不到；一键添加里有恋爱纪念日与己无关；详情添加按钮在编辑项下面；更新入口埋在「我的」最底部还露 version.json 术语。
- 视角 B（女性样本，相框/纪念日/治愈向）：壁纸 100 张点一下直接换、页面跳回顶部，无法先看大图/收藏；照片满 9 张只能全清，隐私没说明；纪念日写死恋爱+粉色+小明小红，结婚/相识用不了也不能清；「我的」填一堆不点保存切页就丢。
- 共同痛点：样式切换是全局却没标注；桌面预览随机/清空无确认会毁掉搭好的样子；手动添加引导没说搜什么；头图太高一键添加不在首屏。

改进实现：① 首开风格偏好四选一（简约效率/温柔治愈/酷感深色/动漫活力，可跳过、老用户不打扰），一键配风格/主题色/预览壁纸，一键添加按偏好推荐，主题页/我的页可随时改；② 通知权限改到番茄钟详情里说明后申请，首开不弹，更新检查也不在首开打扰；③ 搜索别名（相册/情侣/运动/工资等）+ 最近看过；④ 详情主添加按钮前置、标注全局样式；⑤ 壁纸点开大图预览再设、收藏壁纸+收藏筛选、明确不改系统壁纸；⑥ 每页滚动位置保留；⑦ 照片长按删单张+本地不上传说明；⑧ 纪念日类型可选（恋爱/结婚/相识/重要日子）、中性占位、可清除，桌面组件标题同步；⑨ 我的页输入自动保存、检查更新与风格偏好入口前置、更新源改「高级」标注；⑩ 随机/清空预览加确认；手动引导改四步并写明搜「蓝鲸」；头图收矮；收藏/壁纸加无障碍描述。

未实机验证：首开偏好弹窗、壁纸大图弹窗、滚动保留、长按删图在 OriginOS 上的实际表现。

## 13. 自评分与低分项改进（2026-12-17 晚，v1.0 同版本）
改前评分（10 分制，代码走查+已知实机反馈，未实机复测）：
审美 7.5（mac 灰阶毛玻璃已成型，但只有浅色、图标/emoji 混排）；
功能 8.5（37 组件、真步数/音乐/天气，但部分演示数据、无悬浮（已砍组件））；
便捷性 7.5（一键添加+配置页，但 OriginOS 一键钉不弹窗、看不出哪些已添加）；
性能 6.0（48MB；壁纸画廊 100 张 1080x1920 主线程全尺寸解码，单张约 8MB）；
稳定性 7.0（有 CrashGuard/兜底，但模板壳/工牌全尺寸 decodeFile、未实机长测）；
素材 8.0（100 壁纸五系列+5 开源字体，但动漫多为 CC 插画、无视频壁纸）；
更新体验 6.5（应用内更新链路通，但版本号重置后降级装、自动检查不可关、无上次检查记录）。
综合约 7.4。

本次针对低分项改进（保持 v1.0/versionCode 1，未传 CNB）：
- 性能：壁纸/头图/主题包/桌面预览改采样解码缩略图（540/720/900px）+ LRU 缓存（约 1/8 堆）+ 后台线程异步加载，画廊不再主线程解 100 张原图。
- 稳定性：ExtraWidgets 模板照片/工牌头像改采样解码（最大边 512），去掉组件进程全尺寸 decodeFile。
- 审美：新增外观 跟随系统/浅色/深色（我的页），深色 mac 灰阶（#161617 底/#2C2C2E 卡），卡片/弹窗/chip/Dock 毛玻璃同步适配；切换保留当前页签。
- 便捷性：组件库卡片显示「✓ 已在桌面×N」。
- 更新：自动检查可开关、上次检查时间显示、更新源版本低于当前时明确提示而非误报最新。
改后预估：性能 7.5、稳定性 7.5、审美 8.0、便捷 8.0、更新 7.5，综合约 7.9（待实机验证深色观感与画廊流畅度）。

## 14. 性能优化（v1.0 不变，未传 CNB）
- 包体 49,469,150B（约48MB）→ 35,678,020B（约35MB，-28%）。
- 壁纸/照片 105 张 JPG 31.7MB → WebP q80（PSNR 约45dB，逐张取更小者，3 张保留 JPG）约22MB；JPG 原图备份 assets-src/wallpapers-jpg/。
- 霞鹜文楷子集化：22551 字形 11.7MB → 与其他字体同字符集 7109 字形 3.3MB；全量备份 assets-src/lxgw-wenkai-lite-full.ttf。生僻字走系统字体回落。
- 图片：每图一 Thread 改 3 线程共享池；小图 RGB_565 内存减半+精确缩放；自选图改异步缩略图（原主线程解码）。
- 启动/滚动：步数延迟读不挡首屏；搜索 180ms 防抖；壁纸入场动画只前 6 张；已放置组件查询缓存（37 次 IPC→1 次）；深色判定与 Typeface 缓存。
- 组件刷新：refreshAll 250ms 防抖合并；12 个静态组件 updatePeriodMillis 改 0（点按仍即时刷新）；d8 --release。
- 未实机验证：WebP 壁纸显示、子集字体生僻字回落、滚动流畅度。


## 15. 美观大改（v1.0 保持不变，未传 CNB）

- 图标统一：底部 Dock 改自绘 SF Symbols 风线条图标（四宫格/手机/山景/鲸鱼），组件卡/一键添加/详情去掉 emoji 标题。
- 组件预览精致化：圆角 24、顶部柔光+右上光晕高光层、柔和阴影、内边距加大、大字负字距、眉题字距。
- 壁纸质感：画廊卡片信息进图内（底部渐变+名称、左上玻璃系列标、收藏心标），主题包卡加高加深渐变，壁纸大图圆角 28。
- 间距排版：页面留白、区块标题层级、卡片圆角 26 与描述两行对齐、搜索框白卡描边、按钮圆角 14 带投影、头图加高与文字阴影。
- 桌面预览：手机边框渐变、（已砍组件）、Dock 改彩色圆角 App 图标。
- 动效：入场/按压/切页统一 cubic-bezier(0.22,1,0.36,1)，图片加载淡入，Dock 选中图标弹出，弹窗系统动画。
- 桌面组件本体：五种风格背景改 mac 中性灰阶/玻璃/蓝紫渐变，描边高光，布局内边距 18dp。

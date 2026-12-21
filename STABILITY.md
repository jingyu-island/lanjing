# 稳定性核查（第四项，只检查未改行为）

核查日期：2026-12-18。范围：精确闹钟、实例设置 ThreadLocal、手动测试清单。
结论先行：精确闹钟无权限时有降级，不会因 `SecurityException` 崩溃；实例 id
在主要路径上都显式传递，但有 2 处残留/清除不对称（见 §2.2），建议下一轮修，
本次按要求未擅自改。

## 1. 每分钟精确闹钟

### 1.1 无精确闹钟权限时是否降级

会降级。统一入口 `Foundation.scheduleAlarmAt()`：

- Android 12+（API 31+）且 `canScheduleExactAlarms()` 为 false：
  改用 `setAndAllowWhileIdle(RTC_WAKEUP, ...)`，不精确但可唤醒；
- API 23+ 且有权限：`setExactAndAllowWhileIdle`；
- API 19–22：`setExact`；更低：`set`（minSdk 21，实际走不到）；
- 即使权限在检查后被撤销，`SecurityException` 也被捕获并再次降级到
  `setAndAllowWhileIdle` / `set`，不会崩溃。

两个使用方共用同一入口：

- 时钟类组件每分钟整分后 1 秒的 `CLOCK_TICK`（`scheduleClockTick`）；
- 番茄钟到时闹钟（`pomoScheduleAlarm`，按实例区分 PendingIntent）。

番茄钟详情/配置页已有权限引导（`DetailEditors` 里「准时提醒（精确闹钟）」
一行，跳系统设置），文案已说明不开可能晚几分钟。Manifest 声明了
`SCHEDULE_EXACT_ALARM`；targetSdk 34 下该权限默认不授予，需用户手动开。

降级后的实际表现（未实机验证）：`setAndAllowWhileIdle` 在 Doze 下受
App Standby 配额限制，触发可能延迟数分钟甚至更久。因此无权限时：
时钟位图（自定义字体）可能跳分钟、番茄钟提醒可能晚到；普通字体时钟
走布局里的 `TextClock` 自行走时，不受影响。

### 1.2 耗电风险

- 只要桌面上有时钟类组件（时钟、（已砍组件）、堆叠、下班倒计时、表盘、海洋
  共 6 类，`CLOCK_LIKE`），就会每分钟排一个 `RTC_WAKEUP` 闹钟，
  一天最多 1440 次唤醒。每次唤醒只做 RemoteViews 重绘，单次成本低，
  但 `RTC_WAKEUP` 会把设备从休眠拉起，长期累积是本 App 最大的耗电项，
  尤其息屏整夜也照样每分钟醒一次。
- 其中表盘（`AnalogClock` 自行走时）和海洋（场景按小时、月相按天）
  并不需要分钟级刷新，却被包含在每分钟名单里，属可削减项。
- 普通字体时钟的 `TextClock` 本身走时，每分钟刷新只为日期/问候语；
  自定义字体位图时钟才真正依赖分钟闹钟。
- 删掉最后一个时钟类组件后，已排的闹钟不会主动取消：会多唤醒一次，
  `TickReceiver` 发现无组件后不再续排，之后停止。影响可忽略。
- 天气每小时用 `setInexactRepeating`，且无天气组件不排，耗电可忽略。
- 各组件 `updatePeriodMillis` 为 0 或 1800000（30 分钟，系统下限），
  与分钟闹钟叠加时以闹钟为主。

### 1.3 建议（1/2/4 已实施，见 §4；3 未实施）

1. 分钟闹钟只在真正需要时排：自定义字体时钟、（已砍组件）、堆叠、下班
   倒计时；表盘和海洋移出名单（海洋改每小时或靠 30 分钟周期更新）。
2. 息屏时降频：监听 `ACTION_SCREEN_OFF/ON`，息屏期间不排分钟闹钟，
   亮屏时立即刷新一次并恢复。桌面组件息屏时没人看，这是收益最大的一刀。
3. 番茄钟保留精确闹钟（用户明确预期准时），时钟类可考虑改
   `setAndAllowWhileIdle` 非精确，整分误差几十秒对问候语/日期无感；
   但自定义字体时钟分钟数会不准，需权衡或只对位图时钟用精确。
4. 删光时钟类组件时主动 `cancel` 已排闹钟，省最后一次唤醒（小优化）。

## 2. 实例设置 ThreadLocal 核查

机制：`WidgetInstance` 是主线程 `ThreadLocal<Int>`；`prefs(c)` 在调用
瞬间把当前 id 捕获进 `ScopedPrefs`，之后该对象读写都按捕获的 id，
与 ThreadLocal 后续变化无关。`withWidgetInstance(id) {}` 进入时保存
旧值、退出时恢复，嵌套安全。

### 2.1 已正确传递的路径

- 组件构建：`BaseWidget.safeViews` 对每个 id 用 `withWidgetInstance`
  包裹 `build/applyStyle/applyWidgetBg/applySize`，逐实例隔离。
- 组件点按：`broadcast()` 把 id 写进 Intent extra 且请求码带 id；
  `BaseWidget.onReceive` 读出 id 设置 ThreadLocal，子类处理与 `push`
  都作用于该实例；`push` 有当前实例时只刷它。
- 配置页/详情编辑：`instanceId` 以参数显式传递，编辑器捕获的
  `ScopedPrefs` 对象自带 id，异步回调里继续用该对象也不会串。
- 天气：`fetchWeatherAsync` 显式传 `instanceId`，子线程内
  `withWidgetInstance(instanceId)` 写对应作用域；`maybeRefreshWeather`
  同理；`TickReceiver` 全局与逐实例各刷一次。
- 番茄钟：`pomoAlarmIntent` 用 `withWidgetInstance(widgetId)` 生成
  带 id 的 PendingIntent；`BootReceiver` 逐实例恢复闹钟。
- 音乐控制：`mediaControl` 先捕获当前 id，`postDelayed` 600ms 回调里
  `withWidgetInstance(id)` 再刷新，不串实例。
- 步数：传感器回调在主线程 Handler 上，步数键是全局键；回调里
  `WidgetInstance.clear()` 后 `StepsWidget().push` 刷全部步数组件，
  符合全局数据语义。
- `refreshAll` 的 250ms 防抖回调不读 prefs，只按类广播全部 id，
  各实例在 `onUpdate` 里逐个隔离构建，不依赖 ThreadLocal。
- 图片线程池、抠图/备份/更新检查的子线程不读实例 prefs
  （备份走 `rawPrefs`，更新键是全局前缀），回调回主线程后只动 UI
  或全局状态；抠图完成写 `photo_use_matted` 时显式
  `withWidgetInstance(instanceId)`。
- `TickReceiver` / `BootReceiver` 入口先 `clear()`，不继承残留值。

### 2.2 遗漏 / 不对称（只报告，未改）

1. **`BaseWidget.onReceive` 只 set 不恢复**（`BaseWidget.kt`）。
   带 id 的点按处理完后，ThreadLocal 仍留着该实例 id，直到下一次
   广播或 App 界面 `clear()`。后果：随后若收到不带
   `EXTRA_APPWIDGET_ID` 的广播（例如系统 `APPWIDGET_UPDATE` 只有
   复数 `EXTRA_APPWIDGET_IDS`），子类 `onReceive` 里在判断 action
   之前就读 `prefs(c)` 的地方（`PetWidget`、`BadgeWidget` 先读
   prefs 再看 action）会读到上一个实例的作用域。当前这些路径在
   update 广播下只读不写、且 `onUpdate` 本身逐实例隔离，所以暂无
   数据串写；但若将来有子类在无 id 广播里写 prefs，就会写串。
   建议：`onReceive` 保存旧值、处理完恢复（或无 id 时先 clear）。
2. **步数回调 `clear()` 不恢复**（`Features.readStepsOnce`）。
   传感器回调里清掉 ThreadLocal 后调用 `onDone`；若调用方当时正处
   于某个实例作用域且回调里直接 `prefs(c)`（不经捕获对象），会落到
   全局作用域。现有调用方（详情页 refresh、我的页、权限回调）都靠
   捕获的 prefs 对象或全局键，暂无实际串写。建议：回调前保存、
   回调后恢复，或只在 push 前临时 clear 并恢复。
3. `MainActivity` 在 `onCreate/onNewIntent` 里 `clear()` 保证 App
   界面写全局默认；但配置页（带 `edit_widget_id`）靠显式参数传递，
   不依赖 ThreadLocal，此处无遗漏，仅记录。

## 3. 手动测试清单（真机，OriginOS）

准备：桌面放两个同类组件（建议计数器或待办），另备时钟、天气、
番茄钟各一个；记录改前数值。

### 3.1 两个同类组件设不同内容
- [ ] 点第一个组件进设置，改内容（如计数器名称/待办文字），保存；
      第二个组件内容不变。
- [ ] 点第二个组件改成另一份内容；第一个不变。
- [ ] 分别点按两个组件的按钮（计数 +1 / 勾选），只影响被点的那个。
- [ ] 给两个组件分别选不同背景图/风格，互不影响。
- [ ] 在 App「我的 → 组件设置」改全局默认，新添加的同类组件继承
      默认，已单独设置过的两个不被覆盖。

### 3.2 重启手机
- [ ] 重启后所有组件正常显示，内容与重启前一致（不丢单独设置）。
- [ ] 自定义字体时钟重启后继续走时（等 2 分钟看分钟数变化）。
- [ ] 番茄钟运行中重启，到时仍震动+通知（或重启时已过期则立即提醒）。
- [ ] 天气组件重启后数据还在，1 小时内自动刷新。
- [ ] 步数组件重启后今日步数不归零、继续累加。

### 3.3 覆盖安装
- [ ] 用新 APK 覆盖安装（不卸载）：桌面组件位置、内容、单独设置、
      自选照片、收藏全部保留。
- [ ] 覆盖后点按组件按钮仍有效（PendingIntent 不失效）。
- [ ] 覆盖后打开 App，版本显示正确，检查更新不把旧版当新版。

### 3.4 删除组件后再添加
- [ ] 删除一个已单独设置的组件，再添加同类组件：新组件用全局默认，
      不带回已删组件的单独内容和背景图。
- [ ] 同类另一个组件不受删除影响。
- [ ] 删光某类组件后（如时钟类全删），过夜电量无异常唤醒
      （设置 → 电池里看本 App 耗电占比）。

### 3.5 壁纸/素材删除后的各页面
- [ ] 组件库、桌面预览、主题调色、我的 四页逐页打开，无空白项、
      无崩溃，列表能滚到底不被底栏截断。
- [ ] 桌面预览「选我的图片」选图裁切后背景生效，「去掉背景图」
      后回到调色盘渐变。
- [ ] 照片相框组件（内置图/自选图）显示正常，点按轮换不崩。
- [ ] 每个组件详情页打开一遍（31 个），预览比例正常、无下半截空白，
      纯壳/半壳 8 个的演示动画能播。
- [ ] 深色模式下四页和详情页文字对比可读。

### 3.6 精确闹钟（配合 §1）
- [ ] 关掉系统设置里本 App 的「闹钟和提醒」权限：番茄钟仍能到时
      提醒（可能晚几分钟），App 不崩；详情页出现权限引导行。
- [ ] 打开权限后番茄钟准时震动+通知。
- [ ] 息屏 10 分钟后亮屏，自定义字体时钟分钟数正确。

## 4. 落地状态（2026-12-18 第三项）

- §1.3-1 已实施：分钟闹钟名单只剩时钟/（已砍组件）/堆叠/下班倒计时，
  表盘、海洋移出；海洋 updatePeriodMillis 改 1800000（30 分钟兜底，
  表盘原本已是 30 分钟）。
- §1.3-2 已实施（实现方式说明）：分钟闹钟改非唤醒 RTC 闹钟
  （`scheduleAlarmAt(wakeup=false)`），息屏不唤醒设备；亮屏时逾期
  闹钟由系统立即投递，TickReceiver 刷新并恢复排程，另加
  USER_PRESENT 广播立即刷新。番茄钟仍 RTC_WAKEUP 精确唤醒。
  注：息屏期间仍留一个不唤醒的 RTC 闹钟而非完全不排，这是为了
  进程被杀时亮屏也能立即恢复；它不唤醒 CPU，不耗电。
- §1.3-4 已实施：删光时钟类组件时主动 cancel 已排分钟闹钟
  （onDeleted/onDisabled 重新评估，scheduleClockTick 无组件即取消）。
- 回归修复：非唤醒分钟闹钟初版直接 `setExact(RTC)` 且只捕获记日志，
  Android 12+ 无精确闹钟权限时会抛 `SecurityException` 导致分钟闹钟
  排不上；已补降级——无权限或捕获到 `SecurityException` 时改用
  `setWindow(RTC, 整分+1 秒, 10 秒窗口)`（不需精确权限、保持非唤醒；
  窗口小于 10 分钟可能被系统拉长，临近触发时系统尽量照顾小窗口，
  无权限期间分钟数可能晚翻，但不再完全不走）。有权限时仍
  `setExact(RTC)`，番茄钟路径不变。
- §2.2-1 已修：BaseWidget.onReceive 改模板方法，保存旧实例 id、
  无 id 广播清为全局、处理完 finally 恢复；子类点按逻辑移到
  handleReceive 钩子（16 处），行为不变。
- §2.2-2 已修：readStepsOnce 记住调用方作用域，push 临时清作用域
  后自动恢复，onDone 在调用方原作用域执行。
- 未实机验证：息屏整夜唤醒次数/耗电、亮屏刷新及时性、删光后
  闹钟取消、无精确闹钟权限时分钟时钟是否按分钟走（setWindow 降级），
  均需真机按 §3 清单测。

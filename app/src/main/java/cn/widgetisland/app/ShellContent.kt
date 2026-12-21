package cn.widgetisland.app

import android.content.Context
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.roundToInt

// 海洋 / 贴纸 / 工牌 / 每日一句 / 运势 / 抽签的内容库。
// 这几个组件以前只有几个写死图案轮换，这里把内容做厚：
// 场景带小贴士和月相、贴纸分包、
// 工牌能打卡换状态、句子分分类可收藏可自写、运势带宜忌和幸运色、
// 抽签分类更多且不连抽同一个、留历史。

val SHELL_WIDGET_IDS = setOf(
"ocean", "sticker", "badge",
"quote", "lottery", "decision")

// ---------- 海洋 ----------
data class OceanScene(val emoji: String, val name: String, val tip: String)

// 只留颜色/主题互不重叠的 6 个；珊瑚表情在部分机型缺字形，一并砍掉
val OCEAN_SCENES = listOf(
OceanScene("🐳", "鲸游", "跟着蓝鲸慢慢游"),
OceanScene("🌅", "日出海面", "新的一天从海面升起"),
OceanScene("🌙", "月下潮汐", "潮起潮落都有时"),
OceanScene("🐚", "贝壳沙滩", "捡一枚好运带回家"),
OceanScene("🗼", "灯塔守望", "总有一束光等你"),
OceanScene("✨", "深海星光", "暗处也有光"))

/** 每场景背景渐变色（与 OCEAN_SCENES 同序），换场景换底色。 */
val OCEAN_SCENE_COLORS = listOf(
0xFF1D4E89.toInt() to 0xFF7DD3FC.toInt(),
0xFF9A3412.toInt() to 0xFFFDBA74.toInt(),
0xFF1E1B4B.toInt() to 0xFF6366F1.toInt(),
0xFF0F766E.toInt() to 0xFFFDE68A.toInt(),
0xFF312E81.toInt() to 0xFFFBBF24.toInt(),
0xFF020617.toInt() to 0xFF334155.toInt())

/** 按时段推荐的场景下标（跟随时间模式用）。 */
fun oceanSceneByHour(hour: Int): Int = when (hour) {
in 5..7 -> 1 // 日出海面
in 8..11 -> 0 // 鲸游
in 12..16 -> 3 // 贝壳沙滩
in 17..19 -> 4 // 灯塔守望
in 20..22 -> 2 // 月下潮汐
else -> 5 // 深海星光
}

fun oceanSceneIndex(c: Context): Int {
val p = prefs(c)
if (p.getBoolean("ocean_auto", false))
return oceanSceneByHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
// 新版存值带 100 偏移；旧版 12 场景的存值只读映射到保留场景
// （被砍的落到相邻保留场景），不在读取时写偏好，
// 免得把全局场景冻结进每个实例的作用域
val stored = p.getInt("ocean_idx", 100)
return if (stored >= 100)
Math.floorMod(stored - 100, OCEAN_SCENES.size)
else intArrayOf(0, 0, 1, 2, 3, 3, 4, 4, 5, 5, 5, 0)[
Math.floorMod(stored, 12)]
}

/**
* 月相：按朔望月 29.53 天从已知新月时刻推算，
* 返回月相名和被照亮比例（0-100）。近似值，够桌面看看。
*/
fun moonPhase(millis: Long = System.currentTimeMillis()): Pair<String, Int> {
val synodic = 29.53058867
val knownNewMoon = 947182440000L // 2000-01-06 18:14 UTC 新月
val age = ((millis - knownNewMoon) / 86400000.0) % synodic
val a = if (age < 0) age + synodic else age
val illum = ((1 - cos(2 * Math.PI * a / synodic)) / 2 * 100).roundToInt()
val name = when {
a < 1.8 -> "新月"
a < 5.5 -> "娥眉月"
a < 9.2 -> "上弦月"
a < 12.9 -> "盈凸月"
a < 16.6 -> "满月"
a < 20.3 -> "亏凸月"
a < 24.0 -> "下弦月"
a < 27.7 -> "残月"
else -> "新月"
}
return name to illum
}

// ---------- 贴纸 ----------
val STICKER_PACKS: List<Triple<String, String, List<Pair<String, String>>>> = listOf(
Triple("island", "海岛包", listOf(
"🐳" to "小蓝鲸", "🌊" to "浪花", "🐚" to "贝壳", "⭐" to "海星",
"🌙" to "月亮", "☀️" to "太阳", "⛵" to "小船", "🪸" to "珊瑚",
"🦀" to "螃蟹", "🐙" to "章鱼", "🍍" to "菠萝", "🥥" to "椰子")),
Triple("mood", "心情包", listOf(
"😊" to "开心", "🥰" to "心动", "😌" to "放松", "🤔" to "想一想",
"😴" to "困了", "🥳" to "庆祝", "😎" to "酷", "🫠" to "化了",
"🥺" to "拜托", "😤" to "加油", "🤗" to "抱抱", "🙂" to "还不错")),
Triple("daily", "日常包", listOf(
"🍀" to "好运", "🎈" to "气球", "🍓" to "草莓", "🎀" to "蝴蝶结",
"☕" to "咖啡", "🍰" to "蛋糕", "🌸" to "樱花", "🍉" to "西瓜",
"🎧" to "音乐", "📚" to "读书", "🚲" to "骑行", "🌈" to "彩虹")))

fun stickerPack(c: Context): Triple<String, String, List<Pair<String, String>>> {
val key = prefs(c).getString("sticker_pack", "island")?: "island"
return STICKER_PACKS.firstOrNull { it.first == key}?: STICKER_PACKS[0]
}

// ---------- 工牌 ----------
val BADGE_STATUSES = listOf("在岗", "会议中", "专注中", "休息中", "出差中", "已下班")

// ---------- 每日一句 ----------
/** 分类：键 to (分类名, 句子列表)。句子为原创短句。 */
val QUOTE_CATS: List<Triple<String, String, List<Pair<String, String>>>> = listOf(
Triple("grow", "成长", listOf(
"把今天的褶皱，一点点熨平" to "蓝鲸小岛",
"慢不是停下，是把步子踩稳" to "海岛电台",
"今天的努力，是明天的底气" to "蓝鲸小岛",
"小步快跑，也能走很远" to "海岛电台",
"第一版粗糙些，也比空白诚实" to "蓝鲸小岛",
"把大目标拆成小步子" to "海岛电台",
"没人鼓掌时，也把灯留给自己" to "蓝鲸小岛",
"进度条再短，也是在往前挪" to "海岛电台",
"绕过的弯路，会变成认路的本事" to "蓝鲸小岛",
"现在埋下的种子，不必急着看芽" to "海岛电台",
"认真，是最温柔的坚持" to "蓝鲸小岛",
"脚印会被潮水带走，力气不会" to "海岛电台")),
Triple("heal", "治愈", listOf(
"窗台那盆绿，又冒了新叶" to "蓝鲸小岛",
"眼睛累了，就看看远处的蓝" to "海岛电台",
"累了就歇一歇，海不会跑" to "晚风集",
"热汤下肚，心事就轻一半" to "蓝鲸小岛",
"把烦恼留在昨天" to "晚风集",
"肩膀松下来，不用一直撑着" to "蓝鲸小岛",
"慢下来，听听风的声音" to "晚风集",
"给自己一个拥抱" to "蓝鲸小岛",
"乌云散了，天就亮了" to "晚风集",
"白开水也有回甘，日子也是" to "蓝鲸小岛",
"把钥匙插进门锁，心就落地了" to "晚风集",
"阳台的风，会把好消息捎来" to "蓝鲸小岛")),
Triple("action", "行动", listOf(
"先做再说，答案在路上" to "蓝鲸小岛",
"想到就去做，别等明天" to "海岛电台",
"把担心写成清单，逐个划掉它" to "蓝鲸小岛",
"鞋带系好了，路就短了一截" to "海岛电台",
"别想太多，先迈一步" to "蓝鲸小岛",
"带着心跳出发，也算勇敢" to "海岛电台",
"把清单变成勾勾" to "蓝鲸小岛",
"不等万事俱备，带上现有装备" to "海岛电台",
"试错也比原地踏步强" to "蓝鲸小岛",
"专注一件事，做到极致" to "海岛电台",
"睡前清一清桌面，也清一清脑子" to "蓝鲸小岛",
"地图摊开那一刻，旅行已经开始" to "海岛电台")),
Triple("sea", "山海", listOf(
"把山装进心里，脚步就有了回声" to "晚风集",
"海风路过时，替我问候远山" to "晚风集",
"海是倒过来的天" to "蓝鲸小岛",
"听海的人，心里有座岛" to "晚风集",
"路走得越远，越知道想回哪" to "蓝鲸小岛",
"潮起潮落，都是风景" to "晚风集",
"做一座岛，温柔又坚定" to "蓝鲸小岛",
"海风会吹走所有不开心" to "晚风集",
"夜航的人，靠星光校准方向" to "蓝鲸小岛",
"退潮后的沙滩，藏着亮晶晶的贝" to "晚风集",
"鲸背上的月光，够照一程夜路" to "蓝鲸小岛",
"山不说话，海替它回答" to "晚风集")))

/** 全部句子。 */
val QUOTES: List<Pair<String, String>> = QUOTE_CATS.flatMap { it.third}

val QUOTE_CAT_OPTIONS = listOf(
"all" to "混搭", "grow" to "成长", "heal" to "治愈",
"action" to "行动", "sea" to "山海", "fav" to "我收藏的", "custom" to "我写的")

fun quoteCatName(key: String): String =
QUOTE_CAT_OPTIONS.firstOrNull { it.first == key}?.second?: "混搭"

/** 当前分类的句子列表；收藏/自写为空时返回空列表，由界面给引导。 */
fun quoteList(c: Context): List<Pair<String, String>> {
val p = prefs(c)
return when (p.getString("quote_cat", "all")) {
"fav" -> (p.getStringSet("quote_favs", emptySet())?: emptySet())
.sorted().map { it to "我收藏的"}
"custom" -> (p.getString("quote_custom", "")?: "")
.split("\n").map { it.trim()}.filter { it.isNotEmpty()}
.map { it to "我写的"}
"grow", "heal", "action", "sea" ->
QUOTE_CATS.first { it.first == p.getString("quote_cat", "all")}.third
else -> QUOTES
}
}

/** 今天显示哪句：按日期定基数，点按换句的偏移叠上去。空列表返回 null。 */
fun currentQuote(c: Context): Pair<String, String>? {
val list = quoteList(c)
if (list.isEmpty()) return null
val cal = Calendar.getInstance()
val base = cal.get(Calendar.DAY_OF_YEAR) + cal.get(Calendar.YEAR) * 7
val idx = Math.floorMod(base + prefs(c).getInt("quote_idx", 0), list.size)
return list[idx]
}

// ---------- 今日运势 ----------
data class Fortune(val emoji: String, val level: String, val blessing: String,
val good: String, val bad: String)

val FORTUNE_LIST = listOf(
Fortune("🌟", "大吉", "心想事成", "表白", "犹豫"),
Fortune("🍀", "吉", "小有收获", "学习", "熬夜"),
Fortune("🌤️", "中吉", "顺顺当当", "出门", "拖延"),
Fortune("✨", "小吉", "慢慢变好", "整理", "冲动消费"),
Fortune("🌊", "平", "海阔天空", "散步", "钻牛角尖"),
Fortune("🚀", "宜行动", "先做再说", "开新坑", "等明天"),
Fortune("📚", "宜学习", "充电日", "读书", "刷手机"),
Fortune("💬", "宜社交", "有好消息", "约朋友", "宅一天"),
Fortune("🎨", "宜创作", "灵感涌现", "画画写字", "自我怀疑"),
Fortune("💰", "宜理财", "钱包鼓鼓", "记账", "乱花钱"),
Fortune("🏃", "宜运动", "活力满格", "跑步", "久坐"),
Fortune("🍰", "宜美食", "口福不错", "探店", "节食"),
Fortune("🌸", "桃花开", "遇见心动", "打扮自己", "闷头忙"),
Fortune("🧭", "宜远行", "说走就走", "订票", "宅家"),
Fortune("🤝", "宜合作", "贵人相助", "开口求助", "单打独斗"),
Fortune("🧹", "宜断舍离", "清爽一整天", "大扫除", "囤东西"),
Fortune("😴", "宜休息", "养精蓄锐", "午睡", "硬撑"),
Fortune("📸", "宜记录", "留住美好", "拍照", "忘带手机"),
Fortune("🎵", "宜听歌", "耳朵享福", "歌单循环", "沉默"),
Fortune("🌱", "宜播种", "静待花开", "定小目标", "急于求成"),
Fortune("🔥", "运势旺", "势如破竹", "冲刺", "三心二意"),
Fortune("🕊️", "宜和解", "冰释前嫌", "先开口", "冷战"),
Fortune("🎁", "有惊喜", "好事将近", "保持期待", "泼冷水"),
Fortune("🐳", "蓝鲸庇佑", "乘风破浪", "做自己", "随大流"))

val LUCKY_COLORS = listOf(
"天空蓝", "珊瑚橙", "薄荷绿", "葡萄紫", "蜜桃粉",
"柠檬黄", "海军蓝", "奶油白", "樱花粉", "松石绿")

/** 幸运色/幸运数按日期定种子，同一天刷新不变。 */
fun luckyOfDay(dateKey: String): Pair<String, Int> {
var h = 7
for (ch in dateKey) h = h * 31 + ch.code
val color = LUCKY_COLORS[Math.floorMod(h, LUCKY_COLORS.size)]
val num = Math.floorMod(h / 7, 99) + 1
return color to num
}

// ---------- 决策转盘（选项数据） ----------
val FOODS = listOf(
"🍜 拉面", "🍚 盖浇饭", "🥟 饺子", "🍔 汉堡", "🍲 麻辣烫", "🥗 轻食沙拉",
"🍣 寿司", "🍕 披萨", "🌯 卷饼", "🍛 咖喱饭", "🥙 肉夹馍", "🍝 意面",
"🍗 炸鸡", "🥘 火锅", "🍙 饭团", "🥪 三明治", "🍤 炒饭", "🥞 煎饼果子",
"🍢 烧烤", "🥣 粥配小菜", "🍱 便当", "🌮 塔可", "🥟 小笼包", "🍳 蛋炒饭")
val DRINKS = listOf(
"🧋 珍珠奶茶", "☕ 美式咖啡", "🍵 绿茶", "🥤 可乐", "🍋 柠檬水",
"🥛 热牛奶", "🍊 橙汁", "🧃 果汁", "🍺 啤酒", "🥥 椰子水",
"🍓 草莓奶昔", "☕ 拿铁", "🍵 乌龙茶", "🧊 冰美式", "🥭 芒果汁", "🍇 葡萄汁")
val WEEKENDS = listOf(
"🏖️ 去海边", "🎬 看电影", "🧺 野餐", "🚴 骑行", "📚 泡书店", "🏠 宅家追剧",
"🧗 爬山", "🍰 做甜点", "🎮 打游戏", "🛍️ 逛市集", "📸 扫街拍照", "🏊 去游泳",
"🎤 唱歌", "🌳 公园散步", "🧩 拼拼图", "🍳 学做菜")
val TASKS = listOf(
"📧 先回消息", "📝 写今日计划", "🧹 整理桌面", "💪 运动十分钟",
"📖 读书一章", "🧾 处理账单", "📞 打个电话", "🗂️ 归档文件",
"✍️ 写点东西", "🧘 冥想五分钟", "🛒 采购补给", "🔧 修个小东西")
val TRUTHS = listOf(
"最近开心的事？", "想去的旅行地？", "最想学的新技能？", "童年最爱零食？",
"给明天的自己一句话", "最近单曲循环的歌？", "最想见的人？", "今年的小目标？",
"最难忘的一次旅行？", "如果中奖先做什么？", "最喜欢的季节？", "想对十年前的自己说什么？",
"最近学会的新东西？", "最想拥有的超能力？", "手机里最常用的应用？", "理想的周末长什么样？")

val DECISION_CATS = listOf(
"food" to "吃什么", "drink" to "喝什么", "weekend" to "周末玩啥",
"task" to "先做哪件", "truth" to "真心话", "custom" to "我的")
// 转盘预设（每套 8 个，内容型 emoji 与旧分类列表同放内容库）
val DECISION_PRESET_FOOD = listOf("🍜 拉面", "🍚 盖浇饭", "🥟 饺子", "🍔 汉堡",
"🍲 麻辣烫", "🥗 轻食沙拉", "🍣 寿司", "🍕 披萨")
val DECISION_PRESET_DRINK = listOf("🧋 珍珠奶茶", "☕ 美式咖啡", "🍵 绿茶", "🥤 可乐",
"🍋 柠檬水", "🥛 热牛奶", "🍊 橙汁", "☕ 拿铁")
val DECISION_PRESET_DO = listOf("📚 读书一章", "💪 运动十分钟", "🧹 整理桌面",
"🎬 看部电影", "🎮 玩会儿游戏", "🧘 冥想五分钟", "📸 出门拍照", "🍳 学做一道菜")
val DECISION_PRESET_GO = listOf("🏖️ 去海边", "🌳 公园散步", "📚 泡书店",
"🧺 野餐", "🚴 骑行", "🛍️ 逛市集", "🏊 去游泳", "🧗 爬山")

fun decisionList(c: Context): Pair<String, List<String>> {
val p = prefs(c)
return when (p.getString("decision_cat", "food")) {
"drink" -> "喝什么" to DRINKS
"weekend" -> "周末玩啥" to WEEKENDS
"task" -> "先做哪件" to TASKS
"truth" -> "真心话" to TRUTHS
"custom" -> "我的抽签" to ((p.getString("decision_custom", "")?: "")
.split("\n").map { it.trim()}.filter { it.isNotEmpty()}
.ifEmpty { FOODS})
else -> "今天吃什么" to FOODS
}
}

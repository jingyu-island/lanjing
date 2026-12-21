package cn.widgetisland.app

// 组件模糊搜索：拼音全拼 / 首字母 / 子序列 / 错字（编辑距离）
// 打分排序：精确包含 > 拼音包含 > 子序列 > 错字接近

// 每组件的拼音词组（音节空格分隔，/ 分隔不同说法），首字母由音节首字拼出
private val PINYIN = mapOf(
    "clock" to "shi zhong/shi jian/biao",
    "calendar" to "yue li/ri li/ri qi/ri cheng",
    "battery" to "dian liang/chong dian/dian chi",
    "weather" to "tian qi/wen du/xia yu/cheng shi",
    "music" to "yin yue/ge qu/bo fang/ge dan",
    "todo" to "dai ban/qing dan/ren wu/ri cheng/ji hua",
    "pomo" to "fan qie zhong/fan qie/zhuan zhu/ji shi",
    "count" to "dao shu ri/dao ji shi/sheng ri/kao shi/ji nian ri",
    "love" to "lian ai ji nian ri/qing lv/zai yi qi/zhou nian/jie hun/xiang shi",
    "photo" to "zhao pian xiang kuang/xiang ce/zhao pian/tu pian/he zhao/zi pai",
    "counter" to "ji shu qi/ji shu",
    "steps" to "bu shu/yun dong/jian shen/zou lu/bu xing",
    "note" to "bian qian/bei wang/ji lu",
    "habit" to "xi guan da ka/da ka/jian chi/zao qi",
    "quote" to "mei ri yi ju/mei ri/ju zi",
    "analog" to "biao pan shi zhong/biao pan/zhi zhen/shou biao",
    "water" to "he shui ti xing/he shui/yin shui/jian kang",
    "work" to "xia ban dao ji shi/xia ban/shang ban/da gong",
    "decision" to "jue ce zhuan pan/chou qian/chi shen me/xuan ze/jiu jie",
    "lottery" to "jin ri yun shi/yun shi/chou qian",
    "earphone" to "er ji dao/er ji/lan ya",
    "pet" to "jing yu chong wu/chong wu/xiao lan jing/he shui/bu shu/fan qie",
    "badge" to "gong pai/ming pai/shen fen",
    "salary" to "fa xin dao shu/gong zi/fa xin/qian",
    "ocean" to "hai yang zu jian/hai yang/hai lang/jing yu",
    "sticker" to "tie zhi")

// 原别名表没有的组件补中文说法，错字/子序列也能命中
private val EXTRA_ALIAS = mapOf(
    "pomo" to "番茄 专注 计时", "counter" to "计数",
    "note" to "备忘 记录", "quote" to "句子 每日",
    "lottery" to "运势 抽签",
    "ocean" to "海洋 鲸鱼 灯塔 贝壳",
    "sticker" to "贴纸",
"steps" to "计步 步数",
    "water" to "水杯 喝水", "weather" to "预报 天气",
    "badge" to "工牌 打卡", "calendar" to "日历 日程")

private fun norm(s: String): String =
    s.map { c -> when (c) {
        in 'Ａ'..'Ｚ' -> 'A' + (c - 'Ａ')
        in 'ａ'..'ｚ' -> 'a' + (c - 'ａ')
        in '０'..'９' -> '0' + (c - '０')
        else -> c } }.joinToString("")
        .lowercase().replace(" ", "").replace("'", "").replace("-", "")

// 子序列：query 的字按顺序出现在 target 里（如「恋纪」命中「恋爱纪念日」）
private fun isSubseq(q: String, t: String): Boolean {
    var i = 0
    for (c in t) if (i < q.length && c == q[i]) i++
    return i == q.length
}

// 编辑距离（错字/漏字/多字），超过 limit 提前返回 limit+1
private fun editDist(a: String, b: String, limit: Int): Int {
    if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1); cur[0] = i
        var rowMin = cur[0]
        for (j in 1..b.length) {
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1,
                prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            rowMin = minOf(rowMin, cur[j])
        }
        if (rowMin > limit) return limit + 1
        prev = cur
    }
    return prev[b.length]
}

// 相邻两字打反也算一步错（如 tainqi -> tianqi）
private fun isSwap(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    val diff = a.indices.filter { a[it] != b[it] }
    return diff.size == 2 && diff[1] == diff[0] + 1 &&
        a[diff[0]] == b[diff[1]] && a[diff[1]] == b[diff[0]]
}

internal fun fuzzyScore(queryRaw: String, id: String, name: String,
                        desc: String, cat: String, alias: String?): Int {
    val q = norm(queryRaw)
    if (q.isEmpty()) return 0
    val aliasAll = listOfNotNull(alias, EXTRA_ALIAS[id]).joinToString(" ")
    val aliasTokens = aliasAll.split(" ").filter { it.isNotBlank() }
    val phrases = (PINYIN[id] ?: "").split("/").filter { it.isNotBlank() }
    val fullPy = phrases.map { it.replace(" ", "") }
    val initials = phrases.map { p ->
        p.split(" ").joinToString("") { it.take(1) } }
    var best = 0
    fun hit(score: Int) { if (score > best) best = score }
    // 精确包含（两侧都 norm：大小写/全角对称）
    val nName = norm(name); val nDesc = norm(desc); val nCat = norm(cat)
    val nAlias = aliasTokens.map { norm(it) }
    if (nName.contains(q)) hit(100)
    if (nAlias.any { it.contains(q) }) hit(92)
    if (nDesc.contains(q) || nCat.contains(q)) hit(72)
    // 单字母不走 id/首字母包含，否则搜 s/a 返回几十个噪声
    if (q.length >= 2 && id.contains(q)) hit(88)
    if (fullPy.any { it.contains(q) }) hit(90)
    if (q.length >= 2 && initials.any { it.contains(q) }) hit(84)
    if (best >= 84) return best
    // 子序列（跳字输入）
    if (q.length >= 2) {
        if (isSubseq(q, name) || aliasTokens.any { isSubseq(q, it) }) hit(66)
        else if (fullPy.any { isSubseq(q, it) }) hit(62)
        else if (initials.any { isSubseq(q, it) }) hit(60)
        else if (isSubseq(q, desc)) hit(52)
    }
    if (best > 0) return best
    // 错字：与名字/别名/拼音词接近
    if (q.length >= 2) {
        val ascii = q.all { it.code < 128 }
        val limit = if (ascii && q.length >= 5) 2 else 1
        val targets = listOf(name) + aliasTokens + fullPy +
            if (q.length >= 3) initials else emptyList()
        for (t in targets) {
            if (t.length < 2) continue
            val d = if (isSwap(q, t)) 1 else editDist(q, t, limit)
            if (d in 1..limit) hit(50 - d * 6)
        }
    }
    return best
}

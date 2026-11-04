package com.nutrilens.engine

/**
 * 食品标准条目：帮助用户看懂包装上「执行标准」那一行。
 *
 * 只描述标准层面的要求与差异（产品分类、等级、关键指标），不评价具体品牌。
 * 版本以国家标准全文公开系统、国家卫健委公告等官方来源为准；无法确认的写进 [pending]，不写死。
 */
data class FoodStandard(
    /** 不含年份的标准号，例如 "GB 25190"、"GB/T 18186"。 */
    val code: String,
    /** 现行版本年份，例如 "2010"；未确认时为空。 */
    val year: String = "",
    val title: String,
    /** 品类，例如「乳制品」「调味品」「通用」。 */
    val category: String,
    /** 强制性国标 / 推荐性国标 / 行业标准 等。 */
    val kind: String,
    /** 适用范围，一句话。 */
    val scope: String,
    /** 和普通消费者有关的关键要求，2–5 条。 */
    val keyPoints: List<String> = emptyList(),
    /** 等级或分类说明（如特级/一级、发酵型/配制型），没有就空。 */
    val grades: String = "",
    /** 选购时怎么看，讲区别不打分。 */
    val howToPick: String = "",
    /** 同类里容易混淆的其他标准号（不含年份）。 */
    val related: List<String> = emptyList(),
    val sources: List<String> = emptyList(),
    /** 仍待核对的内容；为空表示已按官方来源核对。 */
    val pending: String = ""
) {
    val fullCode: String get() = if (year.isBlank()) code else "$code-$year"
}

object FoodStandardLibrary {

    // 必须先于 entries 初始化：数据去重时会调用 normalize()。
    private val CODE_REGEX = Regex(
        """(GB/T|GB|SB/T|NY/T|QB/T|LS/T|GH/T|T/[A-Z]+|DBS\d{2}|Q/[A-Z0-9]+)\s*[ /-]?\s*(\d+(?:\.\d+)?)(?:\s*[-—–]\s*(\d{4}))?""",
        RegexOption.IGNORE_CASE
    )

    @Volatile
    private var entries: List<FoodStandard> = FoodStandardsData.all

    /** 运行时由 AI 查证补充的条目（存 Room，不进内置数据文件）。 */
    @Volatile
    private var extras: List<FoodStandard> = emptyList()

    val all: List<FoodStandard> get() = if (extras.isEmpty()) entries else entries + extras

    /** 应用启动/数据变化时替换补充条目。 */
    fun setExtras(list: List<FoodStandard>) { extras = list }

    /** 该标准号是否来自 AI 补充（界面用来标注）。 */
    fun isExtra(code: String): Boolean {
        if (extras.isEmpty()) return false
        val key = normalize(code)
        return extras.any { normalize(it.code) == key }
    }

    /** 标准号是否像国标/行标/地标/企标，供工具写入前做基本校验。 */
    fun isValidCode(code: String): Boolean = CODE_REGEX.containsMatchIn(code)

    /** 测试用：替换数据源。 */
    internal fun replaceForTest(list: List<FoodStandard>) { entries = list }

    internal fun resetForTest() { entries = FoodStandardsData.all }

    /** 把「GB/T18186-2000」「gb 25190—2010」统一成「GB/T 18186」。 */
    fun normalize(code: String): String {
        // 容忍 GB/T、GBT、GB / T 等写法差异。
        val cleaned = code.trim()
            .replace(Regex("(?i)GB\\s*/?\\s*T"), "GB/T ")
            .replace(Regex("\\s+"), " ")
        val m = CODE_REGEX.find(cleaned) ?: return cleaned.uppercase()
        val prefix = m.groupValues[1].uppercase()
        return "$prefix ${m.groupValues[2]}"
    }

    /** 从「执行标准：GB/T 18186-2000（高盐稀态 特级）」里抽出所有标准号（去年份，去重保序）。 */
    fun extractCodes(text: String): List<String> =
        CODE_REGEX.findAll(text).map { "${it.groupValues[1].uppercase()} ${it.groupValues[2]}" }.distinct().toList()

    fun byCode(code: String): FoodStandard? {
        val key = normalize(code)
        return all.firstOrNull { normalize(it.code) == key }
    }

    /** 标签上的执行标准文字里，能在库里找到的条目。 */
    fun matchLabel(text: String): List<FoodStandard> = extractCodes(text).mapNotNull { byCode(it) }

    /** 搜索：标准号、名称、品类、适用范围。 */

    /** 面向消费者的食品品类，按常见选购场景排序；检索和浏览都以它为主。 */
    val browseCategories: List<String> = listOf(
        "全部", "通用标签与安全", "乳制品", "婴幼儿食品", "主食与烘焙", "零食与速冻",
        "调味品", "肉蛋水产", "豆制品", "饮料与饮用水", "酒类", "油脂与甜味", "包装材料"
    )

    /** 把数据里的细分类归到消费者能理解的品类。 */
    fun browseCategory(std: FoodStandard): String = when (std.category) {
        "乳制品" -> "乳制品"
        "婴幼儿食品" -> "婴幼儿食品"
        "主食", "粮油", "烘焙" -> "主食与烘焙"
        "零食", "冷饮", "速冻" -> "零食与速冻"
        "调味品" -> "调味品"
        "肉类", "蛋类", "水产" -> "肉蛋水产"
        "豆制品/淀粉" -> "豆制品"
        "饮料", "饮用水" -> "饮料与饮用水"
        "酒类" -> "酒类"
        "油脂", "甜味" -> "油脂与甜味"
        "包装" -> "包装材料"
        else -> "通用标签与安全"
    }

    fun byCategory(category: String): List<FoodStandard> =
        if (category == "全部") all else all.filter { browseCategory(it) == category }

    fun search(query: String, limit: Int = 50): List<FoodStandard> {
        val q = query.trim()
        if (q.isEmpty()) return all.take(limit)
        val codeKey = runCatching { normalize(q) }.getOrNull()
        return all.map { s ->
            val score = when {
                codeKey != null && normalize(s.code) == codeKey -> 100
                s.code.replace(" ", "").contains(q.replace(" ", ""), ignoreCase = true) -> 80
                s.title.contains(q) -> 70
                s.category.contains(q) -> 50
                s.scope.contains(q) -> 30
                s.keyPoints.any { it.contains(q) } -> 20
                else -> 0
            }
            s to score
        }.filter { it.second > 0 }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** 企业标准（Q/ 开头）不在库里，给一句通用说明。 */
    fun enterpriseNote(code: String): String? =
        if (normalize(code).startsWith("Q/")) "这是企业标准（Q/ 开头），由企业自行制定并备案，要求不能低于相应的食品安全国家标准；具体指标需查看企业公开的标准文本。" else null
}

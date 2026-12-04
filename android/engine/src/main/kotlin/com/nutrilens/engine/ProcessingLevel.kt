package com.nutrilens.engine

/**
 * 加工程度（NOVA 分类）的本地近似判断。
 *
 * 依据 NOVA 把食物分为四组：未加工/最低加工、加工烹饪原料、加工食品、超加工食品。
 * 真正的分类要看完整配方与工艺，这里只能用配料表和添加剂名做近似，所以结果标注为参考，
 * 并给出命中的标志物，让用户自己判断，而不是给一个「健康/不健康」的结论。
 */
enum class NovaGroup(val key: String, val label: String, val hint: String) {
    ONE("1", "未加工或最低加工", "完整食材，只经过清洗、切割、冷藏、干燥等"),
    TWO("2", "加工烹饪原料", "油、糖、盐、面粉等，用来在家做饭"),
    THREE("3", "加工食品", "以 1、2 类为原料，经腌制、发酵或烹调而成"),
    FOUR("4", "超加工食品", "含工业配方成分，如乳化剂、香精、色素、甜味剂等")
}

object ProcessingLevel {

    data class Finding(
        val group: NovaGroup,
        val markers: List<String>,
        val detail: String,
        /** 配料文本读不出可数的条目：[group] 此时只是中性占位，不代表判断结果。 */
        val insufficient: Boolean = false
    )

    /** 标志物分组：同一组内命中多个只算一次，避免「三种胶」被当成三种加工证据。 */
    private val MARKERS: List<Pair<String, List<String>>> = listOf(
        "防腐剂" to listOf("山梨酸", "苯甲酸", "丙酸", "脱氢乙酸", "亚硝酸", "乳酸链球菌素", "纳他霉素"),
        "乳化剂" to listOf("单硬脂酸甘油酯", "单双甘油脂肪酸酯", "聚山梨酯", "大豆磷脂", "卵磷脂", "蔗糖脂肪酸酯", "酪蛋白酸钠"),
        "增稠/稳定剂" to listOf("卡拉胶", "黄原胶", "瓜尔胶", "羧甲基纤维素", "结冷胶", "果胶", "海藻酸钠", "微晶纤维素", "磷酸盐"),
        "香精香料" to listOf("香精", "香料", "食用香精", "乙基麦芽酚"),
        "着色剂" to listOf("着色剂", "胭脂红", "柠檬黄", "日落黄", "亮蓝", "焦糖色", "红曲红", "诱惑红", "亮黑"),
        "甜味剂" to listOf("阿斯巴甜", "三氯蔗糖", "安赛蜜", "甜蜜素", "糖精", "纽甜", "甜菊糖苷", "罗汉果甜苷"),
        "改性淀粉" to listOf("变性淀粉", "改性淀粉", "羟丙基", "磷酸酯淀粉", "辛烯基琥珀酸"),
        "蛋白分离物" to listOf("分离蛋白", "蛋白粉", "大豆蛋白", "乳清蛋白", "胶原蛋白肽"),
        "氢化/精炼油脂" to listOf("氢化", "植脂末", "代可可脂", "起酥油", "人造奶油", "人造黄油", "麦淇淋"),
        "增味剂" to listOf("谷氨酸钠", "味精", "呈味核苷酸", "酵母提取物", "水解植物蛋白"),
        "膨松/抗结" to listOf("膨松剂", "抗结剂", "二氧化硅", "碳酸氢铵")
    )

    /** 本身就是烹饪原料（油、糖、盐、淀粉、面粉、醋）的名称结尾；只用于单一配料。 */
    private val CULINARY_SUFFIXES = listOf(
        "油", "盐", "砂糖", "白糖", "红糖", "黄糖", "冰糖", "黑糖", "蔗糖", "绵糖", "葡萄糖", "麦芽糖", "糖浆",
        "蜂蜜", "淀粉", "面粉", "小麦粉", "醋"
    )

    /** 单个字也能确定是什么的配料；其余单字多半是识别残缺。 */
    private val SINGLE_CHAR_FOODS = setOf("盐", "糖", "油", "水", "米", "蛋", "奶", "茶", "醋")

    /** 超过这个长度还拆不开，通常是分隔符没识别出来，而不是一个配料名。 */
    private const val MAX_SINGLE_NAME_CHARS = 12

    private val NOT_FOOD_NAME = Regex("^[\\d\\p{P}\\p{S}\\s]*$")
    private val INNER_SEPARATOR = Regex("[、，,；;]")
    private val ANNOTATION = Regex("[（(][^（）()]*[）)]|\\d+(\\.\\d+)?\\s*[%％]")

    private const val INSUFFICIENT_DETAIL = "配料信息不足，无法判断加工程度。"

    fun assess(ingredientText: String, additiveNames: List<String> = emptyList()): Finding {
        val haystack = "${ingredientText.lowercase()} ${additiveNames.joinToString(" ").lowercase()}"
        val markers = MARKERS.mapNotNull { (label, words) ->
            if (words.any { haystack.contains(it.lowercase()) }) label else null
        }
        val items = IngredientParser.parse(ingredientText).items.map { it.text }
        val ingredientCount = items.size
        // 只有一个条目时才需要它的名字；读不出可靠名字时为 null。
        val single = items.singleOrNull()
            ?.takeUnless { INNER_SEPARATOR.containsMatchIn(it) }
            ?.replace(ANNOTATION, "")?.trim()
        val compound = items.size == 1 && INNER_SEPARATOR.containsMatchIn(items[0])
        val readable = items.size >= 2 || compound || (single != null && isReadableName(single))

        // 没有标志物又数不清配料时，任何分组都缺依据。
        if (markers.isEmpty() && !readable) {
            return Finding(NovaGroup.THREE, emptyList(), INSUFFICIENT_DETAIL, insufficient = true)
        }
        val group = when {
            markers.size >= 3 -> NovaGroup.FOUR
            markers.size >= 2 && ingredientCount >= 8 -> NovaGroup.FOUR
            markers.isNotEmpty() -> NovaGroup.THREE
            single == null || additiveNames.isNotEmpty() -> NovaGroup.THREE
            isCulinaryIngredient(single) -> NovaGroup.TWO
            else -> NovaGroup.ONE
        }
        val detail = when {
            markers.isNotEmpty() ->
                "命中 ${markers.joinToString("、")}，按 NOVA 更接近${group.label}。分类只是参考，不等于有害。"
            group == NovaGroup.THREE -> "由多种配料或添加剂组成，按${group.label}看；没发现典型工业配方成分。"
            else -> "只有一种配料，更接近${group.label}。"
        }
        return Finding(group, markers, detail)
    }

    private fun isReadableName(name: String): Boolean = when {
        NOT_FOOD_NAME.matches(name) -> false
        name.length == 1 -> name in SINGLE_CHAR_FOODS
        // 空格分开的中文多半是几个配料连在一起
        name.any { it.isWhitespace() } && name.any { it.code > 0x2E7F } -> false
        else -> name.length <= MAX_SINGLE_NAME_CHARS
    }

    private fun isCulinaryIngredient(name: String): Boolean =
        !name.endsWith("酱油") && !name.endsWith("蚝油") && CULINARY_SUFFIXES.any { name.endsWith(it) }
}

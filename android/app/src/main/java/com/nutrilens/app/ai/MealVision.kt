package com.nutrilens.app.ai

/** 餐食里一项被识别到的食物：名称 + 大致分类 + 可选的属性标签，不携带任何营养、热量或份量数值。 */
data class MealFoodItem(
    val name: String,
    /** 粗分类，取值见 [MealCategories.ALL]。 */
    val category: String,
    val confidence: Double,
    val evidence: String = "",
    /** 仅瓶装水/瓶装饮料可见容量时填写（毫升），其余为 null。 */
    val volumeMl: Int? = null,
    /** 做法/加工方式等属性标签（取值见 [MealFoodTags.ALL]），用于膳食结构评估，不含数值。 */
    val tags: List<String> = emptyList()
)

/**
 * 识别模型可以给出的食物属性标签，与 engine 的 `FoodTag` 一一对应（用小写 key）。
 * 限定白名单，避免模型自由发挥出无法识别的标签。
 */
object MealFoodTags {
    const val WHOLE_GRAIN = "whole_grain"
    const val REFINED_GRAIN = "refined_grain"
    const val POTATO = "potato"
    const val DARK_VEG = "dark_veg"
    const val VEG = "veg"
    const val FRUIT = "fruit"
    const val DAIRY = "dairy"
    const val SOY = "soy"
    const val NUTS = "nuts"
    const val EGG = "egg"
    const val FISH = "fish"
    const val POULTRY = "poultry"
    const val RED_MEAT = "red_meat"
    const val PROCESSED_MEAT = "processed_meat"
    const val FRIED = "fried"
    const val PICKLED_SALTED = "pickled_salted"
    const val SUGARY_DRINK = "sugary_drink"
    const val DESSERT = "dessert"
    /** 清水类饮品（白开水/淡茶/蜂蜜水等），仅用于计入水分，不参与膳食结构维度。 */
    const val HYDRATING = "hydrating"

    val ALL = setOf(
        WHOLE_GRAIN, REFINED_GRAIN, POTATO, DARK_VEG, VEG, FRUIT, DAIRY, SOY, NUTS,
        EGG, FISH, POULTRY, RED_MEAT, PROCESSED_MEAT, FRIED, PICKLED_SALTED, SUGARY_DRINK, DESSERT,
        HYDRATING
    )

    /** 归一：小写、去空白，只保留白名单内的标签。 */
    fun normalize(raw: String?): String? {
        val t = raw?.trim()?.lowercase().orEmpty()
        return if (t in ALL) t else null
    }

    /** 值得在界面上额外提示的标签（做法/加工/全谷等），避免把「蛋/蔬菜」这类显而易见的信息也堆出来。 */
    val HIGHLIGHT = setOf(FRIED, PICKLED_SALTED, PROCESSED_MEAT, SUGARY_DRINK, DESSERT, WHOLE_GRAIN)

    fun label(key: String): String = when (key) {
        WHOLE_GRAIN -> "全谷粗粮"
        REFINED_GRAIN -> "精制米面"
        POTATO -> "薯类"
        DARK_VEG -> "深色蔬菜"
        VEG -> "蔬菜"
        FRUIT -> "水果"
        DAIRY -> "奶类"
        SOY -> "大豆制品"
        NUTS -> "坚果"
        EGG -> "蛋"
        FISH -> "鱼虾水产"
        POULTRY -> "禽肉"
        RED_MEAT -> "红肉"
        PROCESSED_MEAT -> "加工肉"
        FRIED -> "油炸/煎炸"
        PICKLED_SALTED -> "腌制/偏咸"
        SUGARY_DRINK -> "含糖饮料"
        DESSERT -> "甜点"
        HYDRATING -> "计作饮水"
        else -> key
    }

    /** 只保留值得提示的标签并转成中文，供界面展示。 */
    fun highlights(tags: Collection<String>): List<String> =
        tags.filter { it in HIGHLIGHT }.map(::label)
}

/** 一次识别同时返回食物清单与整餐的定性评价；不含任何营养数值。 */
data class MealVisionResult(
    val items: List<MealFoodItem>,
    val review: String = "",
    val notes: String = ""
)

/** 餐食记录的粗分类。只做「主食 / 蛋白质 / 蔬菜 / 水果 / 奶类 / 零食甜点 / 其他」七类。 */
object MealCategories {
    const val STAPLE = "主食"
    const val PROTEIN = "蛋白质"
    const val VEGETABLE = "蔬菜"
    const val FRUIT = "水果"
    /** 牛奶、酸奶、奶酪等；旧数据「奶饮」也会归一到这里。 */
    const val DAIRY = "奶类"
    /** @deprecated 旧名，等同 [DAIRY]；保留常量以免历史引用编译失败。 */
    @Deprecated("改用 DAIRY（奶类）", ReplaceWith("DAIRY"))
    const val DAIRY_DRINK = DAIRY
    const val SNACK = "零食甜点"
    const val OTHER = "其他"

    val ALL = listOf(STAPLE, PROTEIN, VEGETABLE, FRUIT, DAIRY, SNACK, OTHER)

    /** 把模型返回的分类归一到 [ALL] 之一；无法判断时归为「其他」。 */
    fun normalize(raw: String?): String {
        val t = raw?.trim().orEmpty()
        if (t in ALL) return t
        // 旧版「奶饮」与「奶类」同义；含糖饮料不要因带「饮」字进奶类。
        if (t == "奶饮") return DAIRY
        if (t.isEmpty()) return OTHER
        return when {
            listOf("零食", "甜", "糖", "蛋糕", "饼干", "薯片", "坚果", "巧克", "点心", "奶茶", "果汁", "可乐", "汽水", "饮料").any { t.contains(it) } -> SNACK
            listOf("牛奶", "酸奶", "奶酪", "芝士", "奶类", "纯奶", "豆浆").any { t.contains(it) } || t == "奶" -> DAIRY
            listOf("水果", "苹果", "香蕉", "橙", "葡萄", "西瓜", "梨", "桃", "莓", "柚", "橘", "荔枝", "芒果").any { t.contains(it) } -> FRUIT
            listOf("蔬", "菜", "菌", "菇", "西兰花", "萝卜", "茄").any { t.contains(it) } -> VEGETABLE
            listOf("肉", "蛋", "鱼", "虾", "豆", "鸡", "牛", "猪", "蟹", "贝", "蛋白").any { t.contains(it) } -> PROTEIN
            listOf("米", "面", "饭", "馒", "粥", "粉", "薯", "玉米", "面包", "饼", "燕麦", "麦", "主").any { t.contains(it) } -> STAPLE
            else -> OTHER
        }
    }

    /** 按 [ALL] 顺序排好的、确实出现过的分类，供界面稳定展示。 */
    fun orderedPresent(categories: Collection<String>): List<String> = ALL.filter { it in categories }
}

/**
 * 餐食识别：一次调用同时给出「吃了什么（名称 + 大致分类）」和「这一餐吃得怎么样（一句定性评价）」。
 * 明确不输出营养数值和份量档位——这些既估算不准，也会让用户花精力去纠正。
 */
object MealVision {

    const val USER_TEXT = "识别图片中可见的餐食，按约定 JSON 输出食物名称、大致分类和一句整体评价。"

    private val ROOT_KEYS = setOf("items", "review", "notes")
    private val ITEM_KEYS = setOf("name", "category", "confidence", "evidence", "volume_ml", "tags")

    /** 照片识别与文字记录共用的 JSON 结构。 */
    private const val OUTPUT_JSON = """只输出一个 JSON 对象，不要 Markdown 或外层包装，严格使用以下结构：
{
  "items": [
    {
      "name": "番茄炒蛋",
      "category": "蛋白质",
      "confidence": 0.9,
      "evidence": "盘中可见鸡蛋块与番茄",
      "volume_ml": null,
      "tags": ["egg", "dark_veg"]
    },
    {
      "name": "米饭",
      "category": "主食",
      "confidence": 0.95,
      "evidence": "碗中白米饭",
      "volume_ml": null,
      "tags": ["refined_grain"]
    }
  ],
  "review": "这一餐有蛋白质和蔬菜，结构比较均衡，油盐看着不算重。",
  "notes": ""
}
"""

    private const val COMMON_RULES = """
规则：
- 根对象必须包含 items 数组、review 字符串、notes 字符串。
- 每项必须包含 name、category、confidence、evidence；volume_ml 可选，只在能看清瓶/杯容量时填清水类饮品的毫升数，其余一律 null。
- category 只能从这七类里选一个：主食、蛋白质、蔬菜、水果、奶类、零食甜点、其他。拿不准就填「其他」。
- name 用日常叫法，尽量具体（如「番茄炒蛋」「白米饭」「全麦面包」），不要猜品牌或配方。
- 能看出主要食材的复合菜（如青椒肉丝、番茄炒蛋、牛肉面），拆成 2–4 个主要食材项分别输出（如「青椒」「肉丝」「面条」「牛肉」），同一食材不要重复出现；看不出主要成分时保留整体菜名，不要硬拆。
- tags 是可选数组，用来标注做法与食材属性，只能从这些 key 里选：whole_grain(全谷粗粮) refined_grain(精制米面) potato(薯类) dark_veg(深色蔬菜) veg(其他蔬菜) fruit(水果) dairy(奶类) soy(大豆制品) nuts(坚果) egg(蛋) fish(鱼虾水产) poultry(禽肉) red_meat(红肉) processed_meat(加工肉) fried(油炸/煎炸) pickled_salted(腌制/咸) sugary_drink(含糖饮料) dessert(甜点) hydrating(清水类饮品，可计入水分)。例如「炸鸡」tags 写 ["fried","poultry"]；「蜂蜜水」tags 写 ["hydrating","sugary_drink"]；「淡茶」tags 写 ["hydrating"]。判断不了就留空数组。
- review 用 1–2 句中文，直接给出这一餐的整体评价：结构是否均衡、有没有蔬菜和蛋白质、是否偏油或偏咸，语气温和具体；不写热量数字，不做疾病诊断，不给药物或剂量。
- 不要输出任何营养或份量数值：不要输出热量、能量、蛋白质克数、脂肪、碳水、糖、纤维、钠等营养数据，也不要输出克数、重量或「少/中/多」这类份量档位，不要新增数值字段。
- 水或饮品同样作为一项输出：白开水、瓶装水、淡茶、蜂蜜水、柠檬水等清水基质饮品用常用名，category 填「其他」，并在 tags 里加 hydrating；蜂蜜水等带糖的另加 sugary_drink。牛奶/酸奶填「奶类」，不要加 hydrating。奶茶、果汁、汽水、咖啡、汤、粥等不算清水类，不要加 hydrating；含糖饮料填「零食甜点」并加 sugary_drink。能看清容量时把清水类饮品的毫升数填进 volume_ml。
- evidence 简短写明依据；notes 只说明整体识别限制，没有则为空字符串。
"""

    val SYSTEM_PROMPT = """
你是餐食照片识别与评价助手。识别图片中可见的食物及其大致分类，并直接给出这一餐的整体定性评价。

""" + OUTPUT_JSON + """
""" + COMMON_RULES + """
- 图片中没有可辨认食物时输出 {"items": [], "review": "", "notes": "没有识别到可辨认的食物"}。
""".trimIndent()

    /** 纯文字记录餐食时使用：用户用文字描述，不涉及图片。JSON 结构与解析规则与照片识别一致。 */
    val TEXT_SYSTEM_PROMPT = """
你是餐食记录助手。用户会用文字描述刚吃或喝的东西，请据此拆分食物项、给出大致分类，并直接给出这一餐的整体定性评价。

""" + OUTPUT_JSON + COMMON_RULES + """
- 描述里没有可识别的食物或饮品时输出 {"items": [], "review": "", "notes": "没有识别到可描述的食物"}。
""".trimIndent()

    /** Returns null for invalid JSON or an invalid root; malformed food entries are excluded. */
    fun parse(text: String): MealVisionResult? {
        if (text.isBlank()) return null
        val json = extractJson(text) ?: return null
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        if (root.keys.any { it !in ROOT_KEYS }) return null
        val rawItems = root["items"] as? List<*> ?: return null
        val review = (root["review"] as? String)?.trim().orEmpty()
        val notes = (root["notes"] as? String)?.trim().orEmpty()
        val items = rawItems.mapNotNull(::parseItem)
        return MealVisionResult(items = items, review = review, notes = notes)
    }

    private fun parseItem(value: Any?): MealFoodItem? {
        val item = value as? Map<*, *> ?: return null
        if (item.keys.any { it !in ITEM_KEYS }) return null
        val name = (item["name"] as? String)?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val category = MealCategories.normalize(item["category"] as? String)
        val confidence = when (val c = item["confidence"]) {
            null -> 1.0
            is Number -> c.toDouble().takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
            else -> return null
        }
        val evidence = (item["evidence"] as? String)?.trim().orEmpty()
        val volumeMl = (item["volume_ml"] as? Number)?.toInt()?.takeIf { it in 50..5000 }
        val tags = (item["tags"] as? List<*>)
            ?.mapNotNull { MealFoodTags.normalize(it as? String) }
            ?.distinct()
            .orEmpty()
        return MealFoodItem(name, category, confidence, evidence, volumeMl, tags)
    }

    /** Extracts the first complete JSON object, matching the existing vision parser convention. */
    private fun extractJson(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return text.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }
}

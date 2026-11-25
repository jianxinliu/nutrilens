package com.nutrilens.app.ai

import com.nutrilens.engine.CookingMethod
import com.nutrilens.engine.FoodNutrition

/**
 * 餐食里一项被识别到的食物：名称 + 分类 + 属性标签 + 估算克数/烹饪方式/营养参考。
 * 数值字段均可空，缺省时由本地 [com.nutrilens.engine.MealNutritionEstimator] 结合本地食物表补全与校准。
 */
data class MealFoodItem(
    val name: String,
    /** 粗分类，取值见 [MealCategories.ALL]。 */
    val category: String,
    val confidence: Double,
    val evidence: String = "",
    /** 仅瓶装水/瓶装饮料可见容量时填写（毫升），其余为 null。 */
    val volumeMl: Int? = null,
    /** 做法/加工方式等属性标签（取值见 [MealFoodTags.ALL]），用于膳食结构评估。 */
    val tags: List<String> = emptyList(),
    /** AI 结合餐具/参照物估算的克数（1..2000），可空。 */
    val grams: Double? = null,
    /** 烹饪方式 key（steamed/stir_fry/braised/fried），可空。 */
    val cooking: String? = null,
    /** AI 对该份估算的营养参考，进入本地引擎与食物表交叉校验。 */
    val aiNutrition: FoodNutrition? = null,
    /** 照片里能读到营养成分表时为 label，其余为空。 */
    val nutritionBasis: String = ""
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

/** 一次识别同时返回食物清单（含份量与营养参考）和整餐评价。 */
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
 * 餐食识别：一次调用返回「食物名称 + 分类 + 参照物估算克数 + 烹饪方式 + 宏量参考 + 整餐评价」。
 * 估算值随后会送入 [com.nutrilens.engine.MealNutritionEstimator] 与本地食物成分表交叉校准。
 */
object MealVision {

    const val USER_TEXT = "识别图片中可见的餐食，结合餐具参照物估算克数与烹饪方式，按约定 JSON 输出食物清单和整餐评价。"

    private val ROOT_KEYS = setOf("items", "review", "notes")
    private val ITEM_KEYS = setOf(
        "name", "category", "confidence", "evidence", "volume_ml", "tags",
        "grams", "cooking", "kcal", "protein_g", "fat_g", "carb_g", "carbs_g", "fiber_g", "sodium_mg",
        "nutrition_basis"
    )

    /** 照片识别与文字记录共用的 JSON 结构。 */
    private const val OUTPUT_JSON = """只输出一个 JSON 对象，不要 Markdown 或外层包装，严格使用以下结构：
{
  "items": [
    {
      "name": "番茄炒蛋",
      "category": "蛋白质",
      "confidence": 0.9,
      "evidence": "中等餐盘约大半盘，鸡蛋约2个配番茄",
      "volume_ml": null,
      "tags": ["egg", "dark_veg"],
      "grams": 200,
      "cooking": "stir_fry",
      "kcal": 240,
      "protein_g": 13.5,
      "fat_g": 15.0,
      "carb_g": 11.0,
      "fiber_g": 1.8,
      "sodium_mg": 520
    },
    {
      "name": "米饭",
      "category": "主食",
      "confidence": 0.95,
      "evidence": "标准饭碗约八分满",
      "volume_ml": null,
      "tags": ["refined_grain"],
      "grams": 150,
      "cooking": "steamed",
      "kcal": 174,
      "protein_g": 3.9,
      "fat_g": 0.5,
      "carb_g": 38.8,
      "fiber_g": 0.5,
      "sodium_mg": 3
    }
  ],
  "review": "这一餐有蛋白质和深色蔬菜，结构比较均衡，油盐看着不算重。",
  "notes": ""
}
"""

    private const val COMMON_RULES = """
规则：
- 根对象必须包含 items 数组、review 字符串、notes 字符串。
- 每项必须包含 name、category、confidence、evidence；volume_ml 可选，只在能看清瓶/杯容量时填清水类饮品的毫升数，其余一律 null。
- category 只能从这七类里选一个：主食、蛋白质、蔬菜、水果、奶类、零食甜点、其他。拿不准就填「其他」。
- name 用日常叫法，尽量具体（如「番茄炒蛋」「白米饭」「清炒西兰花」），不要猜品牌。
- 能看出主要食材的复合菜（如青椒肉丝、牛肉面），拆成 2–4 个主要食材项分别输出（如「青椒」「肉丝」「面条」「牛肉」），同一食材不要重复出现；若为融合度很高的常见家常菜（如番茄炒蛋），可保留整道菜并在 evidence 中写出可见份量依据。
- 混合饮品和调配饮料按可见或名称中的主要食材拆开分析，不要只留一个饮料名。例如「姜黄柠檬饮」拆成「姜黄」和「柠檬」，各自估算这一份里的克数与营养；水只作基底，不单列。看不清或叫不出的成分不要编，留在 notes。
- 克数与营养估算（尽量准确、严守能量自洽）：
  1) 结合碗/盘/筷子/勺子/外卖盒等参照物，先估出合理的 edible grams（可食部克数，如一标准碗米饭≈150g、一个水煮蛋≈50g、一掌心肉≈100g）；纯水填 null。
  2) cooking 从 steamed(生吃/蒸煮) / stir_fry(常规炒) / braised(红烧/重油酱烧/水煮) / fried(油炸) 中选一个，不明确可填 null。
  3) kcal、protein_g、fat_g、carb_g、fiber_g、sodium_mg 填写该项这一份的估算值，满足 kcal ≈ 4*protein_g + 9*fat_g + 4*carb_g，炒菜/外卖菜请把实际烹调用油算进 fat_g。实在无法判断时可填 null，不要瞎编。
  4) 照片里能读到该食物包装或标签上的营养成分表时，按所吃份量直接抄表，nutrition_basis 填 label。看不清、没有表，或只是普通餐食时填 estimate，不要把估算写成 label。
- tags 是可选数组，只能从白名单 key 里选：whole_grain refined_grain potato dark_veg veg fruit dairy soy nuts egg fish poultry red_meat processed_meat fried pickled_salted sugary_drink dessert hydrating(清水类饮品，可计入水分)。判断不了留空数组。
- review 用 1–2 句中文，给出温和具体的整餐评价：结构是否均衡、油盐/蛋白/蔬果亮点与提醒，不制造热量焦虑，不做疾病诊断。
- 水或饮品同样作为一项输出：白开水、瓶装水、淡茶、蜂蜜水、柠檬水等清水基质饮品 category 填「其他」并加 hydrating；蜂蜜水等带糖另加 sugary_drink。牛奶/酸奶填「奶类」，不加 hydrating。奶茶、果汁、汽水、咖啡、汤、粥不算清水类，不加 hydrating。能看清容量时填 volume_ml。
- evidence 简短写明视觉/份量依据；notes 只说明整体识别限制，没有则为空字符串。
"""

    val SYSTEM_PROMPT = """
你是餐食照片识别与营养估算助手。识别图片中可见的食物，借助餐具参照物估算合理克数、烹饪方式与该份宏量营养，并给出温和具体的整餐评价。

""" + OUTPUT_JSON + """
""" + COMMON_RULES + """
- 图片中没有可辨认食物时输出 {"items": [], "review": "", "notes": "没有识别到可辨认的食物"}。
""".trimIndent()

    /** 纯文字记录餐食时使用：用户用文字描述，不涉及图片。JSON 结构与解析规则与照片识别一致。 */
    val TEXT_SYSTEM_PROMPT = """
你是餐食记录与营养估算助手。用户会用文字描述刚吃或喝的东西，请据此拆分食物项、估算合理克数与营养参考，并给出温和具体的整餐评价。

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
        val confidence = when (item["confidence"]) {
            null -> 1.0
            else -> asFinite(item["confidence"])?.takeIf { it in 0.0..1.0 } ?: return null
        }
        val evidence = (item["evidence"] as? String)?.trim().orEmpty()
        val volumeMl = parseNonNegative(item["volume_ml"], 5000.0)?.toInt()?.takeIf { it in 50..5000 }
        val tags = (item["tags"] as? List<*>)
            ?.mapNotNull { MealFoodTags.normalize(it as? String) }
            ?.distinct()
            .orEmpty()
        val grams = parsePositive(item["grams"], 1.0..2000.0)
        val cooking = CookingMethod.fromKey(item["cooking"] as? String)?.key
        val kcal = parseNonNegative(item["kcal"], 4000.0)
        val protein = parseNonNegative(item["protein_g"], 300.0)
        val fat = parseNonNegative(item["fat_g"], 300.0)
        val carb = parseNonNegative(item["carb_g"], 500.0) ?: parseNonNegative(item["carbs_g"], 500.0)
        val fiber = parseNonNegative(item["fiber_g"], 150.0)
        val sodium = parseNonNegative(item["sodium_mg"], 15000.0)
        val basis = (item["nutrition_basis"] as? String)?.trim()?.lowercase().orEmpty()
        val nutritionBasis = if (basis == "label") "label" else ""
        val aiNutrition = if (kcal != null || protein != null || fat != null || carb != null) {
            FoodNutrition(
                kcal = kcal ?: 0.0,
                protein = protein ?: 0.0,
                fat = fat ?: 0.0,
                carbs = carb ?: 0.0,
                fiber = fiber ?: 0.0,
                sodium = sodium ?: 0.0
            )
        } else null
        return MealFoodItem(
            name = name,
            category = category,
            confidence = confidence,
            evidence = evidence,
            volumeMl = volumeMl,
            tags = tags,
            grams = grams,
            cooking = cooking,
            aiNutrition = aiNutrition,
            nutritionBasis = nutritionBasis
        )
    }

    private fun parsePositive(raw: Any?, range: ClosedFloatingPointRange<Double>): Double? =
        asFinite(raw)?.takeIf { it in range }

    private fun parseNonNegative(raw: Any?, max: Double): Double? =
        asFinite(raw)?.takeIf { it in 0.0..max }

    /** 模型有时把数字写成字符串；只接受有限数值。 */
    private fun asFinite(raw: Any?): Double? {
        val value = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        } ?: return null
        return value.takeIf { it.isFinite() }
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

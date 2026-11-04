package com.nutrilens.app.ai

/** A single food candidate recognized from a meal photo. */
data class MealFoodItem(
    val name: String,
    val stdName: String,
    val portionTier: String,
    val confidence: Double,
    val ingredients: List<String>,
    val evidence: String = "",
    /** 仅瓶装水/瓶装饮料可见容量时填写（毫升），其余为 null。 */
    val volumeMl: Int? = null,
    /** 明确克数：用户给了重量/含量，或能按碗量估算出具体克数时填写；否则 null 交给档位。 */
    val grams: Double? = null
)

/** Structured meal-photo recognition output. Nutrition values are intentionally absent. */
data class MealVisionResult(
    val items: List<MealFoodItem>,
    val notes: String = ""
)

/** Prompt and defensive parser for meal-photo recognition. */
object MealVision {

    const val USER_TEXT = "识别图片中可见的餐食，按约定 JSON 输出。"

    private val PORTION_TIERS = setOf("small", "medium", "large")
    private val ROOT_KEYS = setOf("items", "notes")
    private val ITEM_KEYS = setOf("name", "std_name", "portion_tier", "confidence", "ingredients", "evidence", "volume_ml", "grams")

    val SYSTEM_PROMPT = """
你是餐食照片识别器。只识别图片中可见的食物和可观察到的份量线索，不评价饮食、不提供营养建议。

只输出一个 JSON 对象，不要 Markdown 或外层包装，严格使用以下结构：
{
  "items": [
    {
      "name": "白米饭",
      "std_name": "米饭",
      "portion_tier": "medium",
      "confidence": 0.92,
      "ingredients": ["大米"],
      "evidence": "白色颗粒状主食，盛于饭碗中",
      "volume_ml": null,
      "grams": null
    }
  ],
  "notes": ""
}

规则：
- 根对象必须包含 items 数组和 notes 字符串；每项必须包含 name、std_name、portion_tier、confidence、ingredients、evidence。
- name 写图片中食物的常用名称；std_name 写便于匹配食物库的标准候选名称。看不出更具体的菜名时使用可确认的通用名称，不要猜品牌或配方。
- 明确重量优先：用户或包装明确给出重量/含量时（如「生可可粉 5g」「牛奶 200ml」「一包 30 克」），把克数四舍五入填进 grams（ml 按 1ml≈1g），portion_tier 仍给最接近的档位。能按常见碗量/个数估算出具体克数时（如「米饭小半碗」≈100g、「一个鸡蛋」≈50g）也填 grams；完全估不出就填 null，由 App 用档位。
- portion_tier 只能是 small、medium、large 三者之一；依据可见的盘碗、参照物和食物占比给档位。无法可靠区分时仍选最接近的一档，并在 evidence 说明依据或不确定性。
- confidence 必须是 0 到 1 之间的数字，表示对该食物识别的把握，不是份量或营养估计。
- ingredients 仅列出图片或菜品外观能支持的食材线索；无法判断时使用空数组，不要臆测隐藏配料。
- evidence 简短描述支持识别或份量档位的可见线索；notes 只说明整张图片的识别限制，没有则为空字符串。
- 水也要识别：画面若是白开水、一杯水、水杯/玻璃杯装的水、瓶装水，都要作为一项输出（name 用「水」或「矿泉水/纯净水」等）。不要因为「没有食物」就返回空 items。
- 水要尽量估准实际水量，重点看两件事：①容器容量（瓶身/标签的「净含量 550ml」「1.5L」，或杯身刻度 300ml）；②杯中/瓶中实际有多少（液面高度占容器比例，如「约八成」）。
  实际水量 = 容器容量 × 液面占比，四舍五入到 10ml 填入 volume_ml（如 300ml 杯装八成 → 240；550ml 瓶剩一半 → 280）。evidence 里写清依据（例：「杯身刻度300ml，水位约八成」）。
  两者都看不出来时才填 null（App 会用记住的杯子容量估算），不要凭空臆测。
- 不要输出任何营养数值、热量、能量、蛋白质、脂肪、碳水、糖、纤维、钠或其他营养素数据；不要新增数值字段。营养计算由应用的数据层完成。
- 图片中没有可辨认食物时输出 {"items": [], "notes": "没有识别到可辨认的食物"}。
""".trimIndent()

    /** 纯文字记录餐食时使用：用户用文字描述，不涉及图片。JSON 结构与解析规则与照片识别一致。 */
    val TEXT_SYSTEM_PROMPT = """
你是餐食记录助手。用户会用文字描述刚吃或喝的东西，请据此拆分食物项并估算日常份量档位，不评价饮食、不提供营养建议。

只输出一个 JSON 对象，不要 Markdown 或外层包装，严格使用以下结构：
{
  "items": [
    {
      "name": "白米饭",
      "std_name": "米饭",
      "portion_tier": "medium",
      "confidence": 0.9,
      "ingredients": ["大米"],
      "evidence": "用户描述中提到米饭",
      "volume_ml": null,
      "grams": null
    }
  ],
  "notes": ""
}

规则：
- 根对象必须包含 items 数组和 notes 字符串；每项必须包含 name、std_name、portion_tier、confidence、ingredients、evidence。
- 从用户描述中拆分出每一样食物或饮品；name 用常用名称，std_name 用便于匹配食物库的标准名称。
- 明确重量优先：描述里只要出现「数字 + 单位」（g/克/kg/千克/ml/毫升/L/升/oz），就必须把这个数字换算成克填进 grams（ml 按 1ml≈1g，kg 乘 1000），不能因为名称不确定就丢掉数字；只说了碗量/个数时按常识估算克数填 grams（如「米饭小半碗」≈100g、「一个鸡蛋」≈50g）；完全没有份量信息才填 null。
- portion_tier 只能是 small、medium、large 三者之一；用户没说明份量时按日常一份填 medium，并在 evidence 注明「按日常一份估计」。
- confidence 是 0 到 1 之间的数字，表示对名称识别的把握。
- ingredients 写用户提到或该菜品常识性的主要食材，不确定时用空数组。
- evidence 简短写明依据，来源为用户描述。
- 可能一次收到多张照片，是同一餐/同一批食物的不同角度，请合并去重，按一份餐食输出 items，不要重复列出同一样食物。
- 水或饮品同样输出；能读到容量（如「一瓶 500ml 水」「一杯水」）就填 volume_ml（毫升，50–5000），否则 null。
- 不要输出任何营养数值、热量、能量、蛋白质、脂肪、碳水、糖、纤维、钠或其他营养素数据；不要新增数值字段。
- 描述里没有可识别的食物或饮品时输出 {"items": [], "notes": "没有识别到可描述的食物"}。
""".trimIndent()

    /** Returns null for invalid JSON or an invalid root; malformed food entries are excluded. */
    fun parse(text: String): MealVisionResult? {
        if (text.isBlank()) return null
        val json = extractJson(text) ?: return null
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        if (root.keys.any { it !in ROOT_KEYS }) return null
        val rawItems = root["items"] as? List<*> ?: return null
        val notes = root["notes"] as? String ?: return null
        val items = rawItems.mapNotNull(::parseItem)
        return MealVisionResult(items = items, notes = notes.trim())
    }

    private fun parseItem(value: Any?): MealFoodItem? {
        val item = value as? Map<*, *> ?: return null
        if (item.keys.any { it !in ITEM_KEYS }) return null
        val name = (item["name"] as? String)?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val stdName = (item["std_name"] as? String)?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val portionTier = (item["portion_tier"] as? String)?.trim()?.lowercase()
            ?.takeIf(PORTION_TIERS::contains) ?: return null
        val confidence = (item["confidence"] as? Number)?.toDouble()
            ?.takeIf { it.isFinite() && it in 0.0..1.0 } ?: return null
        val rawIngredients = item["ingredients"] as? List<*> ?: return null
        if (rawIngredients.any { it !is String }) return null
        val ingredients = rawIngredients.map { (it as String).trim() }.filter(String::isNotEmpty)
        val evidence = item["evidence"] as? String ?: return null
        val volumeMl = (item["volume_ml"] as? Number)?.toInt()?.takeIf { it in 50..5000 }
        val grams = (item["grams"] as? Number)?.toDouble()?.takeIf { it in 1.0..2000.0 }
        return MealFoodItem(name, stdName, portionTier, confidence, ingredients, evidence.trim(), volumeMl, grams)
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

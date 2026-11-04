package com.nutrilens.app.ai

import com.nutrilens.engine.FoodNutrition

/** AI 查证得到的一条食物营养（每 100g 估算值）。 */
data class LookedUpFood(
    val name: String,
    val aliases: List<String>,
    val category: String,
    val baseGrams: Double,
    val nutrition: FoodNutrition,
    val confidence: Double
)

/**
 * 本地库未收录食物时，让模型查证其每 100g 营养成分（可联网检索）。
 * 只返回结构化数据，最终是否入库/采用由界面与用户决定。
 */
object FoodLookup {
    const val TIMEOUT_MS = 45_000
    const val MAX_TOKENS = 1200
    const val CATEGORIES = "家常菜,主食面点,早餐,汤羹,肉蛋水产,蔬菜菌菇,水果,豆制品乳品,坚果零食,饮品,快餐外卖,其他"

    val SYSTEM_PROMPT = """
你是食物营养数据助手。用户给你一个食物名称，请给出它的营养成分估算。

要求：
- 输出严格 JSON，不要任何解释、不要 Markdown 代码块。
- 结构：{"foods":[{"name":"标准菜名","aliases":["常见别名"],"category":"分类","base_grams":150,"per100g":{"kcal":0,"protein":0,"fat":0,"carbs":0,"fiber":0,"sodium":0},"confidence":0.6}]}
- per100g 为每 100 克可食部的估算值：energy 用 kcal（千卡），protein/fat/carbs/fiber 用克，sodium 用毫克。
- base_grams 是一份（中份）的大致克数，普通家常菜约 150g，一碗米饭约 150g，一个苹果约 180g。
- category 从这些里选一个：$CATEGORIES。
- 优先采用《中国食物成分表》或权威公开数据；不确定时给合理估算并在 confidence 里体现（0~1）。
- 如果是复合菜（如鱼香肉丝、地三鲜），按常见做法估算，包含油的影响。
- 用户可能给英文名或口语说法：name 用中文标准名，aliases 里保留用户原说法与常见别名。
- 最多返回 2 条候选；无法判断时返回 {"foods":[]}。
""".trim()

    fun userText(name: String): String = "食物：$name\n请给出它每 100g 的营养成分估算。"

    fun parse(text: String): List<LookedUpFood> {
        val root = runCatching { MiniJson.parse(extractJsonObject(text)) }.getOrNull() as? Map<*, *> ?: return emptyList()
        val items = root["foods"] as? List<*> ?: return emptyList()
        return items.mapNotNull { raw ->
            val m = raw as? Map<*, *> ?: return@mapNotNull null
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val p = m["per100g"] as? Map<*, *> ?: return@mapNotNull null
            val kcal = num(p["kcal"]) ?: return@mapNotNull null
            val protein = num(p["protein"]) ?: 0.0
            val fat = num(p["fat"]) ?: 0.0
            val carbs = num(p["carbs"]) ?: 0.0
            val fiber = num(p["fiber"]) ?: 0.0
            val sodium = num(p["sodium"]) ?: 0.0
            if (listOf(kcal, protein, fat, carbs, fiber, sodium).any { !it.isFinite() || it < 0 }) return@mapNotNull null
            val aliases = (m["aliases"] as? List<*>)?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotBlank) }.orEmpty()
            val category = (m["category"] as? String)?.trim()?.takeIf { it in CATEGORIES.split(",") } ?: "其他"
            val base = num(m["base_grams"])?.takeIf { it in 5.0..800.0 } ?: 150.0
            val conf = num(m["confidence"])?.coerceIn(0.0, 1.0) ?: 0.5
            LookedUpFood(name, aliases, category, base, FoodNutrition(kcal, protein, fat, carbs, fiber, sodium), conf)
        }
    }

    /** 模型偶尔会包一层代码块或前言，截取第一个 { 到最后一个 }。 */
    private fun extractJsonObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }
}

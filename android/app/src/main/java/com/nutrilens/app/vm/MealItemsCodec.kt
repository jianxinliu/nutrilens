package com.nutrilens.app.vm

import com.nutrilens.app.ai.AskQuestions
import com.nutrilens.app.ai.MiniJson
import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier

/**
 * 餐食草稿条目与 itemsJson 之间的编解码。
 *
 * 抽成纯函数是为了让「保存 → 再编辑载入」这条链路能在 JVM 单测里覆盖：
 * [MainViewModel] 保存时写 itemsJson，再编辑时按 foodId 回填。此前这段逻辑内联在
 * ViewModel，依赖 Application 无法单测。这里只做字符串与数据类的转换，不碰 Context。
 */
internal object MealItemsCodec {

    data class Decoded(
        val foods: List<MealFoodEntry>,
        val unmatchedNames: List<String>,
        val rawJson: String
    )

    fun encode(foods: List<MealFoodEntry>, unmatchedNames: List<String>, rawJson: String): String {
        val quote = AskQuestions::quoteJsonString
        val items = foods.joinToString(",") { entry ->
            "{\"foodId\":${quote(entry.food.id)},\"name\":${quote(entry.food.name)}," +
                "\"tier\":${quote(entry.tier.name)},\"grams\":${entry.grams ?: (entry.food.baseGrams * entry.tier.factor)}," +
                "\"gramsOverride\":${entry.grams?.toString() ?: "null"}," +
                "\"confidence\":${entry.confidence},\"evidence\":${quote(entry.evidence)}}"
        }
        val unmatched = unmatchedNames.joinToString(",") { quote(it) }
        return "{\"items\":[$items],\"unmatchedNames\":[$unmatched],\"rawJson\":${quote(rawJson)}}"
    }

    fun decode(json: String): Decoded {
        val root = runCatching { MiniJson.parse(json) as? Map<*, *> }.getOrNull()
        val items = (root?.get("items") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
        val foods = items.mapNotNull { m ->
            // 库中已删除或改名的食物直接跳过，避免回填出空条目。
            val foodId = m["foodId"] as? String ?: return@mapNotNull null
            val food = MealCatalog.resolve(foodId) ?: return@mapNotNull null
            val tier = runCatching { PortionTier.valueOf((m["tier"] as? String ?: "").uppercase()) }
                .getOrDefault(PortionTier.MEDIUM)
            val confidence = (m["confidence"] as? Number)?.toDouble() ?: 1.0
            val gramsOverride = (m["gramsOverride"] as? Number)?.toDouble()?.takeIf { it in 1.0..2000.0 }
            MealFoodEntry(food, tier, confidence, m["evidence"] as? String ?: "", gramsOverride)
        }
        val unmatched = (root?.get("unmatchedNames") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val raw = root?.get("rawJson") as? String ?: ""
        return Decoded(foods, unmatched, raw)
    }
}

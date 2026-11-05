package com.nutrilens.app.vm

import com.nutrilens.app.ai.AskQuestions
import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.ai.MealFoodTags
import com.nutrilens.app.ai.MiniJson

/**
 * 餐食草稿条目与 itemsJson 之间的编解码。
 *
 * itemsJson 只保存「食物名称 + 大致分类 + 属性标签」以及整餐的定性评价，不含任何营养、热量或份量数值，
 * 因此解析不依赖本地食物库，也就不会出现「库里没有就丢条目」的问题。
 *
 * 抽成纯函数是为了让「保存 → 再编辑载入」这条链路能在 JVM 单测里覆盖，不碰 Context。
 */
internal object MealItemsCodec {

    data class Decoded(val foods: List<MealFoodEntry>, val review: String)

    fun encode(foods: List<MealFoodEntry>, review: String): String {
        val quote = AskQuestions::quoteJsonString
        val items = foods.joinToString(",") { entry ->
            val tags = entry.tags.joinToString(",") { quote(it) }
            "{\"name\":${quote(entry.name)},\"category\":${quote(entry.category)},\"tags\":[$tags]}"
        }
        return "{\"items\":[$items],\"review\":${quote(review)}}"
    }

    fun decode(json: String): Decoded {
        val root = runCatching { MiniJson.parse(json) as? Map<*, *> }.getOrNull()
        val items = (root?.get("items") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList()
        val foods = items.mapNotNull { m ->
            val name = (m["name"] as? String)?.trim()?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val category = MealCategories.normalize(m["category"] as? String)
            val tags = (m["tags"] as? List<*>)
                ?.mapNotNull { MealFoodTags.normalize(it as? String) }
                ?.distinct()
                .orEmpty()
            MealFoodEntry(name, category, tags.toSet())
        }
        val review = (root?.get("review") as? String)?.trim().orEmpty()
        return Decoded(foods, review)
    }
}

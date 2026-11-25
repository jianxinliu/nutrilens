package com.nutrilens.app.vm

import com.nutrilens.app.ai.AskQuestions
import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.ai.MealFoodTags
import com.nutrilens.app.ai.MiniJson
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.NutritionSource

/**
 * 餐食情境与餐后体感标签（全部可选，一键点选，0 强制门槛）。
 * 存入 itemsJson 根字段，与旧版本数据 100% 兼容，无需破坏性迁移。
 */
data class MealJournalMeta(
    /** 用餐场景：自制 / 外卖 / 堂食 / 聚餐 / 零食加餐。 */
    val context: String = "",
    /** 饱腹感：刚好 / 略饿 / 偏饱 / 撑了。 */
    val satiety: String = "",
    /** 餐后体感（多选）：精力好 / 犯困 / 胀气 / 胃不适 / 口渴 / 很满足。 */
    val feelings: Set<String> = emptySet(),
    /** 可选一句手账备注。 */
    val note: String = ""
) {
    val isEmpty: Boolean
        get() = context.isBlank() && satiety.isBlank() && feelings.isEmpty() && note.isBlank()

    fun shortSummary(): String = buildList {
        if (context.isNotBlank()) add(context)
        if (satiety.isNotBlank()) add(satiety)
        feelings.forEach { add(it) }
    }.joinToString(" · ")

    companion object {
        val CONTEXTS = listOf("自制", "外卖", "堂食", "聚餐", "加餐")
        val SATIETY_OPTIONS = listOf("刚好", "略饿", "偏饱", "撑了")
        val FEELING_OPTIONS = listOf("精力好", "很满足", "犯困", "胀气", "口渴", "胃不适")
    }
}

/**
 * 餐食草稿条目与 itemsJson 之间的编解码。
 *
 * 向后兼容：旧数据只有 name/category/tags/review，decode 时新字段自动保持默认空/null，
 * 新保存的记录附带 grams、nutrition、nutritionSource、cooking、kcalMin/Max 与 journalMeta。
 */
internal object MealItemsCodec {

    data class Decoded(
        val foods: List<MealFoodEntry>,
        val review: String,
        val journal: MealJournalMeta = MealJournalMeta()
    )

    fun encode(
        foods: List<MealFoodEntry>,
        review: String,
        journal: MealJournalMeta = MealJournalMeta()
    ): String {
        val quote = AskQuestions::quoteJsonString
        val items = foods.joinToString(",") { entry ->
            buildString {
                append("{\"name\":").append(quote(entry.name))
                append(",\"category\":").append(quote(entry.category))
                val tags = entry.tags.joinToString(",") { quote(it) }
                append(",\"tags\":[").append(tags).append("]")
                entry.grams?.takeIf { it.isFinite() && it > 0.0 }?.let { append(",\"grams\":").append(formatNum(it)) }
                entry.cooking?.takeIf { it.isNotBlank() }?.let { append(",\"cooking\":").append(quote(it)) }
                entry.volumeMl?.takeIf { it in 50..5000 }?.let { append(",\"volume_ml\":").append(it) }
                entry.nutrition?.let { n ->
                    append(",\"kcal\":").append(formatNum(n.kcal))
                    append(",\"protein\":").append(formatNum(n.protein))
                    append(",\"fat\":").append(formatNum(n.fat))
                    append(",\"carbs\":").append(formatNum(n.carbs))
                    append(",\"fiber\":").append(formatNum(n.fiber))
                    append(",\"sodium\":").append(formatNum(n.sodium))
                }
                entry.kcalMin?.takeIf { it.isFinite() && it >= 0.0 }?.let { append(",\"kcalMin\":").append(formatNum(it)) }
                entry.kcalMax?.takeIf { it.isFinite() && it >= 0.0 }?.let { append(",\"kcalMax\":").append(formatNum(it)) }
                entry.nutritionSource?.let { append(",\"nSource\":").append(quote(it.name)) }
                if (entry.nutritionNote.isNotBlank()) {
                    append(",\"nNote\":").append(quote(entry.nutritionNote))
                }
                if (entry.ingredients.isNotBlank()) {
                    append(",\"ingredients\":").append(quote(entry.ingredients))
                }
                append("}")
            }
        }
        return buildString {
            append("{\"items\":[").append(items).append("],\"review\":").append(quote(review))
            if (!journal.isEmpty) {
                if (journal.context.isNotBlank()) append(",\"context\":").append(quote(journal.context))
                if (journal.satiety.isNotBlank()) append(",\"satiety\":").append(quote(journal.satiety))
                if (journal.feelings.isNotEmpty()) {
                    val f = journal.feelings.joinToString(",") { quote(it) }
                    append(",\"feelings\":[").append(f).append("]")
                }
                if (journal.note.isNotBlank()) append(",\"note\":").append(quote(journal.note))
            }
            append("}")
        }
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
            val grams = finiteNonNegative(m["grams"])?.takeIf { it > 0.0 }
            val cooking = (m["cooking"] as? String)?.trim()?.takeIf(String::isNotEmpty)
            val volumeMl = finiteNonNegative(m["volume_ml"])?.toInt()?.takeIf { it in 50..5000 }
            val kcal = finiteNonNegative(m["kcal"])
            val nutrition = if (kcal != null) {
                FoodNutrition(
                    kcal = kcal,
                    protein = finiteNonNegative(m["protein"]) ?: 0.0,
                    fat = finiteNonNegative(m["fat"]) ?: 0.0,
                    carbs = finiteNonNegative(m["carbs"]) ?: 0.0,
                    fiber = finiteNonNegative(m["fiber"]) ?: 0.0,
                    sodium = finiteNonNegative(m["sodium"]) ?: 0.0
                )
            } else null
            val kcalMin = finiteNonNegative(m["kcalMin"])
            val kcalMax = finiteNonNegative(m["kcalMax"])
            val source = (m["nSource"] as? String)?.let { s ->
                runCatching { NutritionSource.valueOf(s) }.getOrNull()
            }
            val nNote = (m["nNote"] as? String)?.trim().orEmpty()
            val ingredients = (m["ingredients"] as? String)?.trim().orEmpty()
            MealFoodEntry(
                name = name,
                category = category,
                tags = tags.toSet(),
                grams = grams,
                cooking = cooking,
                volumeMl = volumeMl,
                nutrition = nutrition,
                kcalMin = kcalMin,
                kcalMax = kcalMax,
                nutritionSource = source,
                nutritionNote = nNote,
                ingredients = ingredients
            )
        }
        val review = (root?.get("review") as? String)?.trim().orEmpty()
        val journal = MealJournalMeta(
            context = (root?.get("context") as? String)?.trim().orEmpty(),
            satiety = (root?.get("satiety") as? String)?.trim().orEmpty(),
            feelings = (root?.get("feelings") as? List<*>)
                ?.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }
                ?.toSet()
                .orEmpty(),
            note = (root?.get("note") as? String)?.trim().orEmpty()
        )
        return Decoded(foods, review, journal)
    }

    private fun formatNum(v: Double): String {
        if (!v.isFinite()) return "0"
        val rounded = kotlin.math.round(v * 10.0) / 10.0
        return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString()
        else rounded.toString()
    }

    /** Number 或数字字符串都接受；NaN / Infinity / 负数丢弃。 */
    private fun finiteNonNegative(raw: Any?): Double? {
        val value = when (raw) {
            is Number -> raw.toDouble()
            is String -> raw.trim().toDoubleOrNull()
            else -> null
        } ?: return null
        return value.takeIf { it.isFinite() && it >= 0.0 }
    }
}

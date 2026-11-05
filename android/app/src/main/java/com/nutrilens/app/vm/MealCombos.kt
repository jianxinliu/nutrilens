package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity

/**
 * 从历史记录里找「常在一起吃」的组合，供一键重记。
 * 按餐次 + 食物名称集合分组，出现两次以上才算常吃；纯本地计算，不调用模型。
 */
object MealCombos {

    data class Combo(
        val mealType: String,
        val foods: List<MealFoodEntry>,
        val count: Int
    ) {
        val label: String get() = foods.joinToString(" + ") { it.name }
    }

    fun find(meals: List<MealEntity>, limit: Int = 3): List<Combo> {
        val groups = LinkedHashMap<String, MutableList<Pair<MealEntity, List<MealFoodEntry>>>>()
        meals.sortedByDescending { it.eatenAt }.forEach { meal ->
            val decoded = runCatching { MealItemsCodec.decode(meal.itemsJson).foods }.getOrDefault(emptyList())
            if (decoded.isEmpty()) return@forEach
            val signature = meal.mealType + "#" + decoded.map { it.name }.distinct().sorted().joinToString("|")
            groups.getOrPut(signature) { mutableListOf() } += meal to decoded
        }
        return groups.values
            .filter { it.size >= 2 }
            .map { rows ->
                val (latest, foods) = rows.first()
                Combo(mealType = latest.mealType, foods = foods, count = rows.size)
            }
            .sortedWith(compareByDescending<Combo> { it.count }.thenByDescending { it.foods.size })
            .take(limit)
    }
}

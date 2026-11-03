package com.nutrilens.app.vm

import com.nutrilens.engine.MealFood
import com.nutrilens.engine.MealLog

/**
 * 从历史餐食记录里统计「常吃」食物，供确认页快速添加。
 * 纯本地计算：解析每条记录的 itemsJson，按 foodId 计频次，取前 N 个仍能解析到的食物。
 */
internal object MealFrequentFoods {

    fun top(itemsJsons: List<String>, limit: Int = 8): List<MealFood> {
        val counts = LinkedHashMap<String, Int>()
        for (json in itemsJsons) {
            runCatching {
                MealItemsCodec.decode(json).foods.forEach { entry ->
                    counts[entry.food.id] = (counts[entry.food.id] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .mapNotNull { MealLog.resolveFood(it.key) }
            .take(limit)
    }
}

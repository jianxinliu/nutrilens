package com.nutrilens.app.vm

/**
 * 从历史餐食记录里统计「常吃」食物，供确认页快速添加。
 * 纯本地计算：解析每条记录的 itemsJson，按「名称 + 分类」计频次，取前 N 个。
 */
object MealFrequentFoods {

    data class FrequentFood(val name: String, val category: String)

    fun top(itemsJsons: List<String>, limit: Int = 8): List<FrequentFood> {
        val counts = LinkedHashMap<String, Pair<FrequentFood, Int>>()
        for (json in itemsJsons) {
            runCatching {
                MealItemsCodec.decode(json).foods.forEach { entry ->
                    val cur = counts[entry.name]
                    counts[entry.name] = if (cur == null) {
                        FrequentFood(entry.name, entry.category) to 1
                    } else {
                        cur.first to (cur.second + 1)
                    }
                }
            }
        }
        return counts.values
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
    }
}

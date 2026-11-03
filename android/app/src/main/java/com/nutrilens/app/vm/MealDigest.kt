package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DailyNutritionTarget

/**
 * 把当天已记录的餐食与饮水压缩成一段简短文字，供咨询对话的上下文使用。
 * 纯函数、只做本地汇总；不发送照片，也不替用户重算热量。
 */
internal object MealDigest {

    fun digest(meals: List<MealEntity>, target: DailyNutritionTarget, waterMl: Int = 0): String {
        if (meals.isEmpty() && waterMl <= 0) return ""
        val sb = StringBuilder()
        if (meals.isEmpty()) {
            sb.append("今日暂未记录餐食。")
        } else {
            val kcal = meals.sumOf { it.kcalMid ?: 0.0 }
            val protein = meals.sumOf { it.proteinG ?: 0.0 }
            val fat = meals.sumOf { it.fatG ?: 0.0 }
            val carb = meals.sumOf { it.carbG ?: 0.0 }
            val sodium = meals.sumOf { it.sodiumMg ?: 0.0 }
            val names = meals
                .flatMap { meal -> MealItemsCodec.decode(meal.itemsJson).foods.map { it.food.name } }
                .distinct()
                .take(12)
            val pct = if (target.kcal > 0) (kcal / target.kcal * 100).toInt() else 0
            sb.append("已记录 ").append(meals.size).append(" 餐，估算共 ")
                .append(kcal.toInt()).append(" 千卡")
            if (target.kcal > 0) sb.append("（目标 ").append(target.kcal.toInt()).append(" 千卡，约 ").append(pct).append("%）")
            sb.append("；蛋白质 ").append(protein.toInt()).append("g、脂肪 ").append(fat.toInt())
                .append("g、碳水 ").append(carb.toInt()).append("g、钠 ").append(sodium.toInt()).append("mg。")
            if (meals.size > 1) {
                // 多餐时给出分餐明细，方便模型按餐对比/画图；单餐时用主要食物即可
                val perMeal = meals.sortedBy { it.eatenAt }.joinToString("；") { m ->
                    val foods = MealItemsCodec.decode(m.itemsJson).foods.map { it.food.name }.take(4)
                    buildString {
                        append(m.mealType).append(" ").append((m.kcalMid ?: 0.0).toInt()).append(" 千卡")
                        if (foods.isNotEmpty()) append("（").append(foods.joinToString("、")).append("）")
                    }
                }
                sb.append("分餐：").append(perMeal).append("。")
            } else if (names.isNotEmpty()) {
                sb.append("主要食物：").append(names.joinToString("、")).append("。")
            }
        }
        if (waterMl > 0) {
            sb.append("今日饮水约 ").append(waterMl).append(" ml。")
        }
        return sb.toString()
    }
}

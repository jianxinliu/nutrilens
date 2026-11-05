package com.nutrilens.app.vm

import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.data.MealEntity
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.SpecialGroup

/**
 * 把当天已记录的餐食、饮水与膳食结构压缩成一段简短文字，供咨询对话的上下文使用。
 * 只描述吃了什么（名称 + 大致分类）、饮水与结构评估，不含热量估算；纯本地汇总，不发照片。
 */
internal object MealDigest {

    fun digest(meals: List<MealEntity>, waterMl: Int = 0, groups: Set<SpecialGroup> = emptySet()): String {
        if (meals.isEmpty() && waterMl <= 0) return ""
        val sb = StringBuilder()
        if (meals.isEmpty()) {
            sb.append("今日暂未记录餐食。")
        } else {
            sb.append("今日已记录 ").append(meals.size).append(" 餐：")
            val perMeal = meals.sortedBy { it.eatenAt }.joinToString("；") { meal ->
                val names = MealItemsCodec.decode(meal.itemsJson).foods.map { it.name }.take(6)
                buildString {
                    append(meal.mealType)
                    if (names.isNotEmpty()) append(" ").append(names.joinToString("、"))
                }
            }
            sb.append(perMeal).append("。")
            val cats = MealCategories.orderedPresent(
                meals.flatMap { MealItemsCodec.decode(it.itemsJson).foods }.map { it.category }.toSet()
            )
            if (cats.isNotEmpty()) sb.append("涉及分类：").append(cats.joinToString("、")).append("。")

            // 膳食结构摘要：只报多样性、需注意的维度与特定人群关注点，便于模型有据可依。
            val report = MealDayStats.compute(meals, waterMl, groups).report
            sb.append("食物种类约 ").append(report.foodKinds).append(" 种（每日建议 12 种以上）。")
            val warn = report.dimensions.filter { it.status == DietStatus.WARN }.map { it.title }
            if (warn.isNotEmpty()) sb.append("需注意：").append(warn.joinToString("、")).append("。")
            if (report.special.isNotEmpty()) {
                sb.append("特定人群关注：").append(report.special.joinToString("；") { "${it.title}（${it.detail}）" }).append("。")
            }
        }
        if (waterMl > 0) sb.append("今日饮水约 ").append(waterMl).append(" ml。")
        return sb.toString()
    }
}

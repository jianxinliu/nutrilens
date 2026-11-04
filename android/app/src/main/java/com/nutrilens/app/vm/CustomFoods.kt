package com.nutrilens.app.vm

import com.nutrilens.app.data.CustomFoodEntity
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.MealFood

/** 内置目录与 AI 补充目录的转换/合并工具。 */
internal object CustomFoods {

    fun normalizeName(text: String): String = text.trim().lowercase()
        .filterNot { it.isWhitespace() || it in "，。；：、,.!?！？()（）[]【】-_/·" }

    fun idFor(name: String): String = "ai_" + Integer.toHexString(normalizeName(name).hashCode())

    fun toEntity(food: MealFood, confidence: Double, now: Long = System.currentTimeMillis()): CustomFoodEntity {
        val n = food.per100g
        return CustomFoodEntity(
            id = food.id,
            normalizedName = normalizeName(food.name),
            name = food.name,
            aliasesJson = food.aliases.joinToString("\u0001"),
            category = food.category,
            baseGrams = food.baseGrams,
            kcal = n.kcal, proteinG = n.protein, fatG = n.fat, carbsG = n.carbs,
            fiberG = n.fiber, sodiumMg = n.sodium,
            source = "ai", confidence = confidence, createdAt = now
        )
    }

    fun toMealFood(e: CustomFoodEntity): MealFood = MealFood(
        id = e.id,
        name = e.name,
        aliases = e.aliasesJson.split("\u0001").filter { it.isNotBlank() },
        category = e.category,
        baseGrams = e.baseGrams,
        per100g = FoodNutrition(e.kcal, e.proteinG, e.fatG, e.carbsG, e.fiberG, e.sodiumMg)
    )

    fun merge(custom: List<CustomFoodEntity>): List<MealFood> =
        com.nutrilens.engine.MealLog.foods + custom.map(::toMealFood)
}

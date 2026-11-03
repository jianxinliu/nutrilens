package com.nutrilens.app.data

import com.nutrilens.app.ai.AskQuestions
import com.nutrilens.app.ai.MiniJson

/**
 * 餐食记录的备份序列化。备份文件的整体打包依赖 Android（Context / Zip），但单条记录的
 * 编解码是纯函数，抽出来以便单测；关键是 itemsJson 本身是一段 JSON 文本，必须正确转义。
 */
internal object MealBackupCodec {
    val MEAL_TYPES = setOf("早餐", "午餐", "晚餐", "加餐")

    fun encode(meal: MealEntity, imageName: String? = null): String = buildString {
        append('{')
        append("\"eatenAt\":").append(meal.eatenAt)
        append(",\"mealType\":").append(AskQuestions.quoteJsonString(meal.mealType))
        append(",\"itemsJson\":").append(AskQuestions.quoteJsonString(meal.itemsJson))
        appendNumber("kcalMid", meal.kcalMid)
        appendNumber("proteinG", meal.proteinG)
        appendNumber("fatG", meal.fatG)
        appendNumber("carbG", meal.carbG)
        appendNumber("fiberG", meal.fiberG)
        appendNumber("sodiumMg", meal.sodiumMg)
        append(",\"source\":").append(AskQuestions.quoteJsonString(meal.source))
        append(",\"createdAt\":").append(meal.createdAt)
        if (!imageName.isNullOrBlank()) append(",\"image\":").append(AskQuestions.quoteJsonString(imageName))
        append('}')
    }

    fun decode(json: String, imagePath: String?, now: Long = System.currentTimeMillis()): MealEntity {
        val map = MiniJson.parse(json) as? Map<*, *>
            ?: throw IllegalArgumentException("餐食记录格式无效：不是 JSON 对象")
        fun longOf(key: String, fallback: Long): Long = (map[key] as? Number)?.toLong() ?: fallback
        fun doubleOf(key: String): Double? = (map[key] as? Number)?.toDouble()?.takeIf { it.isFinite() }
        val type = (map["mealType"] as? String)?.takeIf { it in MEAL_TYPES } ?: "加餐"
        return MealEntity(
            eatenAt = longOf("eatenAt", longOf("createdAt", now)),
            mealType = type,
            imagePath = imagePath,
            itemsJson = (map["itemsJson"] as? String) ?: "{\"items\":[]}",
            kcalMid = doubleOf("kcalMid"),
            proteinG = doubleOf("proteinG"),
            fatG = doubleOf("fatG"),
            carbG = doubleOf("carbG"),
            fiberG = doubleOf("fiberG"),
            sodiumMg = doubleOf("sodiumMg"),
            source = (map["source"] as? String) ?: "backup",
            createdAt = longOf("createdAt", now)
        )
    }

    private fun StringBuilder.appendNumber(key: String, value: Double?) {
        if (value == null || !value.isFinite()) return
        append(",\"").append(key).append("\":").append(formatNumber(value))
    }

    private fun formatNumber(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
}

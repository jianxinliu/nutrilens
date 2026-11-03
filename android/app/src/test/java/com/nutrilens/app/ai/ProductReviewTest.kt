package com.nutrilens.app.ai

import org.junit.Assert.assertTrue
import org.junit.Test

class ProductReviewTest {
    @Test
    fun userTextContainsProductFacts() {
        val text = ProductReview.userText(
            ProductInfo("苏打饼干", "某厂", "GB/T 20980", "100g", "12个月", "阴凉干燥"),
            nutrition = null,
            ingredients = null,
            nutritionText = "",
            ingredientsRaw = "小麦粉，植物油，食盐"
        )
        assertTrue(text.contains("苏打饼干"))
        assertTrue(text.contains("某厂"))
        assertTrue(text.contains("GB/T 20980"))
        assertTrue(text.contains("小麦粉"))
        assertTrue(text.contains("是否值得购买"))
    }

    @Test
    fun systemPromptForbidsDiagnosis() {
        assertTrue(ProductReview.SYSTEM_PROMPT.contains("不"))
        assertTrue(ProductReview.SYSTEM_PROMPT.contains("值得买"))
    }
}

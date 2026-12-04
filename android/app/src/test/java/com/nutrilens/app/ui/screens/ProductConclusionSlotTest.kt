package com.nutrilens.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductConclusionSlotTest {

    private val nutrition = VerdictChip("比较均衡 ✅", "good")
    private val ingredients = VerdictChip("识别到常见食品添加剂", "low")

    @Test
    fun aiReviewLeadsAndLocalLabelsNameTheirScope() {
        val slot = conclusionSlot("结论：一般，可按需购买", false, nutrition, ingredients)
        assertTrue(slot.aiLeads)
        assertEquals(listOf("营养表：比较均衡", "配料：识别到常见食品添加剂"), slot.chips.map { it.text })
    }

    @Test
    fun withoutReviewLocalLabelsAreTheConclusion() {
        for (review in listOf(null, "", "  ")) {
            val slot = conclusionSlot(review, false, nutrition, null)
            assertFalse(slot.aiLeads)
            assertEquals(listOf(VerdictChip("比较均衡", "good")), slot.chips)
        }
    }

    @Test
    fun whileLoadingLocalLabelsStayAsConclusion() {
        assertFalse(conclusionSlot("旧解读", true, nutrition, null).aiLeads)
    }
}

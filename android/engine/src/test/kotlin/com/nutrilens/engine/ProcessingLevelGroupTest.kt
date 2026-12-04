package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProcessingLevelGroupTest {

    private fun assess(text: String, additives: List<String> = emptyList()) =
        ProcessingLevel.assess(text, additives)

    @Test
    fun multiIngredientProductWithoutMarkersIsAtLeastProcessed() {
        val f = assess("配料：黑米、黑豆、黑芝麻、黑糖、核桃、红枣、桑葚、燕麦、山药、莲子、枸杞")
        assertEquals(NovaGroup.THREE, f.group)
        assertFalse(f.insufficient)
    }

    @Test
    fun cookingIngredientsInsideAProductDoNotMakeItGroupTwo() {
        assertEquals(NovaGroup.THREE, assess("配料：小麦粉、植物油、白砂糖").group)
        assertEquals(NovaGroup.THREE, assess("配料：花生、食用盐").group)
        assertEquals(NovaGroup.THREE, assess("配料：复合调味料（白砂糖、食用盐）").group)
    }

    @Test
    fun singleRawFoodIsGroupOne() {
        for (text in listOf("配料：生牛乳", "配料：燕麦", "配料：水", "配料：牛油果")) {
            assertEquals(NovaGroup.ONE, assess(text).group, text)
        }
    }

    @Test
    fun singleCookingIngredientIsGroupTwo() {
        for (text in listOf("配料：白砂糖", "配料：食用盐", "配料：特级初榨橄榄油", "配料：小麦粉", "配料：盐")) {
            assertEquals(NovaGroup.TWO, assess(text).group, text)
        }
    }

    @Test
    fun singleIngredientWithAdditiveIsNotUnprocessed() {
        assertEquals(NovaGroup.THREE, assess("配料：果汁", listOf("维生素C")).group)
    }

    @Test
    fun markersStillDecideUltraProcessed() {
        val f = assess("配料：水、白砂糖、阿斯巴甜、柠檬黄、食用香精")
        assertEquals(NovaGroup.FOUR, f.group)
        assertFalse(f.insufficient)
    }

    @Test
    fun unreadableIngredientTextIsMarkedInsufficient() {
        val cases = listOf(
            "",
            "   ",
            "配料：",
            "配料：。、",
            "料",
            "配料：123",
            "配料：黑米 黑豆 黑芝麻 黑糖 核桃",
            "配料：黑米黑豆黑芝麻黑糖核桃红枣桑葚燕麦山药莲子枸杞"
        )
        for (text in cases) {
            val f = assess(text)
            assertTrue(f.insufficient, "应判为依据不足：「$text」得到 ${f.group}")
            assertTrue(f.detail.contains("配料信息不足，无法判断"), f.detail)
            assertTrue(f.group != NovaGroup.ONE && f.group != NovaGroup.TWO, "依据不足不给绿色分组")
        }
    }
}

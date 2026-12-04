package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NutritionLabelFocusTest {

    @Test
    fun `complete label has no missing items`() {
        val r = NutritionLabelFocus.assess(
            mapOf(
                "energy" to 2000.0, "protein" to 8.0, "fat" to 20.0, "saturatedFat" to 9.0,
                "carb" to 55.0, "sugar" to 24.0, "sodium" to 600.0
            )
        )
        assertTrue(r.complete)
        assertTrue(r.missing.isEmpty())
        assertEquals("高（>22.5 g/100g）", r.sugarLevel)
        assertEquals("高（>5 g/100g）", r.saturatedFatLevel)
    }

    @Test
    fun `old label missing sugar and saturated fat is explained`() {
        val r = NutritionLabelFocus.assess(mapOf("energy" to 1500.0, "protein" to 5.0, "fat" to 10.0, "carb" to 60.0, "sodium" to 300.0))
        assertFalse(r.complete)
        assertEquals(listOf("饱和脂肪", "糖"), r.missing)
        assertNull(r.sugarLevel)
        assertTrue(r.note.contains("看不到"))
        assertTrue(r.note.contains("不代表不合格"))
    }

    @Test
    fun `low sugar and low saturated fat`() {
        val r = NutritionLabelFocus.assess(mapOf("sugar" to 2.0, "saturatedFat" to 1.0))
        assertTrue(r.sugarLevel!!.startsWith("低"))
        assertTrue(r.saturatedFatLevel!!.startsWith("低"))
    }
}

class ProcessingLevelTest {

    @Test
    fun `long industrial ingredient list is ultra processed`() {
        val r = ProcessingLevel.assess(
            "小麦粉，白砂糖，植物油，全脂乳粉，麦芽糊精，食用盐，香精，单硬脂酸甘油酯，碳酸氢钠，柠檬酸"
        )
        assertEquals(NovaGroup.FOUR, r.group)
        assertTrue(r.markers.contains("乳化剂"))
        assertTrue(r.markers.contains("香精香料"))
    }

    @Test
    fun `single additive is processed not ultra`() {
        val r = ProcessingLevel.assess("高粱，水，食用盐，焦糖色")
        assertEquals(NovaGroup.THREE, r.group)
    }

    @Test
    fun `single food is one and multi ingredient product is at least three`() {
        val one = ProcessingLevel.assess("菠菜")
        assertEquals(NovaGroup.ONE, one.group)
        val three = ProcessingLevel.assess("小麦粉，饮用水，食用盐")
        assertEquals(NovaGroup.THREE, three.group)
    }

    @Test
    fun `empty ingredients does not guess`() {
        val r = ProcessingLevel.assess("")
        assertTrue(r.insufficient)
        assertTrue(r.detail.contains("无法判断"))
    }
}

class DrugFoodRulesTest {

    private val memory = "健康状况：高血压，在服用华法林；血脂偏高，吃阿托伐他汀"

    @Test
    fun `drugs are detected from memory text`() {
        val drugs = DrugFoodRules.drugsMentioned(memory).map { it.drug }
        assertTrue(drugs.contains("华法林"))
        assertTrue(drugs.contains("他汀类降脂药"))
    }

    @Test
    fun `spinach triggers warfarin alert`() {
        val alerts = DrugFoodRules.alerts(memory, "清炒菠菜")
        assertEquals(1, alerts.size)
        assertEquals("warfarin_vitk", alerts[0].ruleId)
        assertTrue(alerts[0].detail.contains("稳定"))
    }

    @Test
    fun `grapefruit triggers statin alert and is distinct from warfarin`() {
        val alerts = DrugFoodRules.alerts(memory, "葡萄柚汁，配料：葡萄柚")
        assertTrue(alerts.any { it.ruleId == "statin_grapefruit" })
        assertFalse(alerts.any { it.ruleId == "warfarin_vitk" })
    }

    @Test
    fun `no drug in memory means no alert`() {
        assertTrue(DrugFoodRules.alerts("喜欢清淡饮食", "清炒菠菜").isEmpty())
    }

    @Test
    fun `unrelated food does not alert`() {
        assertTrue(DrugFoodRules.alerts(memory, "白米饭").isEmpty())
    }
}

class MealBurdenTest {

    private fun food(name: String, category: String = "主食") = DietFood(name, category)

    @Test
    fun `small portion of rice is low burden`() {
        // 白米饭 GI 90，10 g 碳水 → GL 9，属低负荷
        val r = GlycemicRules.mealBurden(listOf(food("米饭")), 10.0)
        assertEquals(GlycemicGrade.LOW, r.grade)
        assertTrue(r.detail.contains("估算"))
    }

    @Test
    fun `large rice bowl is high burden`() {
        val r = GlycemicRules.mealBurden(listOf(food("米饭")), 80.0)
        assertEquals(GlycemicGrade.HIGH, r.grade)
        assertTrue(r.detail.contains("主食减半"))
    }

    @Test
    fun `unknown carbs or unknown foods do not guess`() {
        assertNull(GlycemicRules.mealBurden(listOf(food("米饭")), null).grade)
        assertNull(GlycemicRules.mealBurden(listOf(food("神秘料理")), 50.0).grade)
    }

    @Test
    fun `empty meal returns null grade`() {
        assertNull(GlycemicRules.mealBurden(emptyList(), 30.0).grade)
    }
}

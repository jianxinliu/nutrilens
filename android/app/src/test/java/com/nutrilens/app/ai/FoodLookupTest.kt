package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodLookupTest {

    @Test
    fun parsesSingleFood() {
        val json = """{"foods":[{"name":"鱼香肉丝","aliases":["鱼香肉丝盖饭"],"category":"家常菜","base_grams":180,"per100g":{"kcal":190,"protein":9,"fat":13,"carbs":10,"fiber":1.2,"sodium":600},"confidence":0.6}]}"""
        val list = FoodLookup.parse(json)
        assertEquals(1, list.size)
        val f = list.first()
        assertEquals("鱼香肉丝", f.name)
        assertEquals(listOf("鱼香肉丝盖饭"), f.aliases)
        assertEquals("家常菜", f.category)
        assertEquals(180.0, f.baseGrams, 0.001)
        assertEquals(190.0, f.nutrition.kcal, 0.001)
        assertEquals(600.0, f.nutrition.sodium, 0.001)
        assertEquals(0.6, f.confidence, 0.001)
    }

    @Test
    fun parsesJsonInsideCodeFenceOrProse() {
        val text = "以下是结果：\n```json\n{\"foods\":[{\"name\":\"烤红薯\",\"category\":\"其他\",\"per100g\":{\"kcal\":90,\"protein\":1.5,\"fat\":0.2,\"carbs\":21}}]}\n```\n"
        val list = FoodLookup.parse(text)
        assertEquals(1, list.size)
        assertEquals("烤红薯", list[0].name)
        assertEquals(150.0, list[0].baseGrams, 0.001)
    }

    @Test
    fun dropsEntriesWithoutNutrition() {
        val json = """{"foods":[{"name":"无营养"},"bad",{"name":"有效","per100g":{"kcal":50}}]}"""
        val list = FoodLookup.parse(json)
        assertEquals(1, list.size)
        assertEquals("有效", list[0].name)
    }

    @Test
    fun clampsConfidenceAndRejectsNegative() {
        val json = """{"foods":[{"name":"A","per100g":{"kcal":-5}},{"name":"B","per100g":{"kcal":10},"confidence":2}]}"""
        val list = FoodLookup.parse(json)
        assertEquals(1, list.size)
        assertEquals("B", list[0].name)
        assertEquals(1.0, list[0].confidence, 0.001)
    }

    @Test
    fun malformedJsonReturnsEmpty() {
        assertTrue(FoodLookup.parse("not json").isEmpty())
        assertTrue(FoodLookup.parse("").isEmpty())
    }
}

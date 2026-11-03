package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MealVisionTest {

    @Test
    fun parse_acceptsValidMealItemsAndFencedJson() {
        val parsed = MealVision.parse(
            """Result: ```json
                {"items":[{"name":"米饭","std_name":"米饭","portion_tier":"medium","confidence":0.87,"ingredients":["大米"],"evidence":"一碗米饭"}],"notes":""}
                ```"""
        )
        assertEquals(1, parsed?.items?.size)
        assertEquals("medium", parsed?.items?.single()?.portionTier)
        assertEquals(0.87, parsed?.items?.single()?.confidence ?: 0.0, 0.0001)
    }

    @Test
    fun parse_rejectsBlankInvalidRootAndMissingRequiredRootFields() {
        assertNull(MealVision.parse("  "))
        assertNull(MealVision.parse("not json"))
        assertNull(MealVision.parse("{}"))
        assertNull(MealVision.parse("""{"items": []}"""))
    }

    @Test
    fun parse_excludesMalformedItemsAndReturnsEmptyForUnknownTier() {
        val parsed = MealVision.parse(
            """{"items":[
                {"name":"菜","std_name":"菜","portion_tier":"huge","confidence":0.7,"ingredients":[],"evidence":"可见"},
                {"name":"","std_name":"菜","portion_tier":"small","confidence":0.7,"ingredients":[],"evidence":""},
                {"name":"汤","std_name":"汤","portion_tier":"small","confidence":0.7,"ingredients":[],"evidence":"碗"}
            ],"notes":"识别有限"}"""
        )
        assertEquals(1, parsed?.items?.size)
        assertEquals("汤", parsed?.items?.single()?.name)
    }

    @Test
    fun parse_rejectsNutritionFieldsAtRootOrInsideFoodItem() {
        val rootNutrition = MealVision.parse(
            """{"items":[],"notes":"","kcal":500}"""
        )
        val itemNutrition = MealVision.parse(
            """{"items":[{"name":"米饭","std_name":"米饭","portion_tier":"medium","confidence":0.8,"ingredients":[],"evidence":"一碗","kcal":250}],"notes":""}"""
        )
        assertNull(rootNutrition)
        assertTrue(itemNutrition?.items.orEmpty().isEmpty())
    }

    @Test
    fun parse_rejectsConfidenceOutsideRangeAndNonNumericConfidence() {
        val outOfRange = """{"items":[{"name":"菜","std_name":"菜","portion_tier":"small","confidence":1.1,"ingredients":[],"evidence":""}],"notes":""}"""
        val nonNumeric = """{"items":[{"name":"菜","std_name":"菜","portion_tier":"small","confidence":"high","ingredients":[],"evidence":""}],"notes":""}"""
        assertTrue(MealVision.parse(outOfRange)?.items.orEmpty().isEmpty())
        assertTrue(MealVision.parse(nonNumeric)?.items.orEmpty().isEmpty())
    }

    @Test
    fun promptDefinesStrictSchemaAndProhibitsNutritionNumbers() {
        assertTrue(MealVision.SYSTEM_PROMPT.contains("portion_tier"))
        assertTrue(MealVision.SYSTEM_PROMPT.contains("不要输出任何营养数值"))
        assertEquals("识别餐食", AiPurpose.label(AiPurpose.RECOGNIZE_MEAL))
    }
}

package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test
    fun parse_populatesEveryFieldOfASingleValidItem() {
        val parsed = MealVision.parse(
            """{"items":[{"name":"白米饭","std_name":"米饭","portion_tier":"large","confidence":0.91,"ingredients":["大米","水"],"evidence":"盛满整碗"}],"notes":"图片清晰"}"""
        )
        val item = parsed?.items?.single()
        assertNotNull(item)
        assertEquals("白米饭", item?.name)
        assertEquals("米饭", item?.stdName)
        assertEquals("large", item?.portionTier)
        assertEquals(0.91, item?.confidence ?: -1.0, 0.0001)
        assertEquals(listOf("大米", "水"), item?.ingredients)
        assertEquals("盛满整碗", item?.evidence)
        assertEquals("图片清晰", parsed?.notes)
    }

    @Test
    fun parse_missingItemsKeyRejectsRootWhileEmptyItemsArrayYieldsEmptyList() {
        // Current parser: a root without "items" is rejected (returns null); it never throws.
        assertNull(MealVision.parse("""{"notes":"没有识别到可辨认的食物"}"""))
        // An empty items array together with notes is a valid, empty result.
        val empty = MealVision.parse("""{"items":[],"notes":"没有识别到可辨认的食物"}""")
        assertNotNull(empty)
        assertTrue(empty!!.items.isEmpty())
    }

    @Test
    fun parse_dropsItemMissingNameAndKeepsWellFormedItems() {
        val parsed = MealVision.parse(
            """{"items":[
                {"std_name":"米饭","portion_tier":"medium","confidence":0.8,"ingredients":[],"evidence":"缺少 name"},
                {"name":"青菜","std_name":"小白菜","portion_tier":"small","confidence":0.7,"ingredients":["青菜"],"evidence":"一盘"}
            ],"notes":""}"""
        )
        assertEquals(1, parsed?.items?.size)
        assertEquals("青菜", parsed?.items?.single()?.name)
    }

    @Test
    fun parse_rejectsNutritionNumbersAtRootAndInsideItem() {
        // A nutrition key at the root makes the whole document invalid (returns null).
        assertNull(
            MealVision.parse(
                """{"items":[{"name":"米饭","std_name":"米饭","portion_tier":"medium","confidence":0.8,"ingredients":[],"evidence":""}],"notes":"","energy":500}"""
            )
        )
        // A nutrition key inside one item drops only that item; later valid items survive.
        val parsed = MealVision.parse(
            """{"items":[
                {"name":"鸡胸","std_name":"鸡胸肉","portion_tier":"medium","confidence":0.8,"ingredients":[],"evidence":"","protein":30},
                {"name":"米饭","std_name":"米饭","portion_tier":"medium","confidence":0.8,"ingredients":[],"evidence":""}
            ],"notes":""}"""
        )
        assertEquals(1, parsed?.items?.size)
        assertEquals("米饭", parsed?.items?.single()?.name)
    }

    @Test
    fun parse_returnsNullForPlainTextAndMalformedJsonWithoutThrowing() {
        assertNull(MealVision.parse("今天午饭吃了米饭和青菜"))
        assertNull(MealVision.parse("""{"items":[}"""))
    }

    @Test
    fun parsesBottledWaterVolume() {
        val text = """{"items":[{"name":"矿泉水","std_name":"矿泉水","portion_tier":"medium","confidence":0.9,"ingredients":[],"evidence":"瓶身印有500ml","volume_ml":500}],"notes":""}"""
        val r = MealVision.parse(text)!!
        assertEquals(500, r.items[0].volumeMl)
    }

    @Test
    fun volumeIsOptionalAndOutOfRangeIgnored() {
        val noVol = MealVision.parse("""{"items":[{"name":"米饭","std_name":"米饭","portion_tier":"medium","confidence":0.9,"ingredients":[],"evidence":""}],"notes":""}""")!!
        assertEquals(null, noVol.items[0].volumeMl)
        val bad = MealVision.parse("""{"items":[{"name":"矿泉水","std_name":"矿泉水","portion_tier":"medium","confidence":0.9,"ingredients":[],"evidence":"","volume_ml":99999}],"notes":""}""")!!
        assertEquals(null, bad.items[0].volumeMl)
    }

    @Test
    fun parsesExplicitGrams() {
        val json = """{"items":[{"name":"生可可粉","std_name":"可可粉","portion_tier":"small","confidence":0.8,"ingredients":[],"evidence":"用户写了 5g","grams":5}],"notes":""}"""
        val result = MealVision.parse(json)!!
        assertEquals(5.0, result.items.single().grams)
    }
}

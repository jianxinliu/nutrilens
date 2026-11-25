package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MealVisionTest {

    @Test
    fun parsesValidJsonWithItemsReviewAndNotes() {
        val parsed = MealVision.parse(
            """前缀 ```json
                {"items":[{"name":"番茄炒蛋","category":"蛋白质","confidence":0.9,"evidence":"可见鸡蛋","volume_ml":null}],"review":"结构均衡","notes":"图片清晰"}
                ``` 后缀"""
        )!!

        assertEquals(1, parsed.items.size)
        val item = parsed.items.single()
        assertEquals("番茄炒蛋", item.name)
        assertEquals("蛋白质", item.category)
        assertEquals(0.9, item.confidence, 0.0001)
        assertEquals("可见鸡蛋", item.evidence)
        assertNull(item.volumeMl)
        assertEquals("结构均衡", parsed.review)
        assertEquals("图片清晰", parsed.notes)
    }

    @Test
    fun normalizesCategoryOnParse() {
        val parsed = MealVision.parse(
            """{"items":[
                {"name":"苹果","category":"水果类","confidence":0.9},
                {"name":"神秘食物","category":"zzz","confidence":0.8},
                {"name":"清炒青菜","category":"菜","confidence":0.7}
            ],"review":"","notes":""}"""
        )!!

        assertEquals("水果", parsed.items[0].category)
        assertEquals("其他", parsed.items[1].category)
        assertEquals("蔬菜", parsed.items[2].category)
    }

    @Test
    fun extraRootFieldRejectsWholeDocument() {
        assertNull(MealVision.parse("""{"items":[],"review":"","notes":"","kcal":500}"""))
    }

    @Test
    fun extraItemFieldDropsOnlyThatItem() {
        val parsed = MealVision.parse(
            """{"items":[
                {"name":"鸡胸肉","category":"蛋白质","confidence":0.8,"unknown_field":250},
                {"name":"米饭","category":"主食","confidence":0.9}
            ],"review":"","notes":""}"""
        )!!

        assertEquals(1, parsed.items.size)
        assertEquals("米饭", parsed.items.single().name)
    }

    @Test
    fun parsesNutritionAndCookingFields() {
        val parsed = MealVision.parse(
            """{"items":[
                {"name":"清炒西兰花","category":"蔬菜","confidence":0.9,"grams":150,"cooking":"stir_fry","kcal":95,"protein_g":4.2,"fat_g":5.5,"carb_g":7.5,"fiber_g":3.5,"sodium_mg":320}
            ],"review":"清爽均衡","notes":""}"""
        )!!
        val item = parsed.items.single()
        assertEquals(150.0, item.grams!!, 0.01)
        assertEquals("stir_fry", item.cooking)
        assertEquals(95.0, item.aiNutrition!!.kcal, 0.01)
        assertEquals(4.2, item.aiNutrition!!.protein, 0.01)
        assertEquals(320.0, item.aiNutrition!!.sodium, 0.01)
    }

    @Test
    fun blankNonJsonAndMissingItemsReturnNull() {
        assertNull(MealVision.parse("  "))
        assertNull(MealVision.parse("not json"))
        assertNull(MealVision.parse("今天午饭吃了米饭和青菜"))
        assertNull(MealVision.parse("{}"))
        assertNull(MealVision.parse("""{"review":"缺少 items"}"""))
    }

    @Test
    fun emptyItemsArrayIsValidEmptyResult() {
        val parsed = MealVision.parse("""{"items":[],"review":"","notes":"没有识别到可辨认的食物"}""")!!

        assertTrue(parsed.items.isEmpty())
        assertEquals("没有识别到可辨认的食物", parsed.notes)
    }

    @Test
    fun volumeOutOfRangeBecomesNull() {
        val tooBig = MealVision.parse(
            """{"items":[{"name":"矿泉水","category":"其他","confidence":0.9,"volume_ml":99999}],"review":"","notes":""}"""
        )!!
        assertNull(tooBig.items.single().volumeMl)

        val tooSmall = MealVision.parse(
            """{"items":[{"name":"矿泉水","category":"其他","confidence":0.9,"volume_ml":10}],"review":"","notes":""}"""
        )!!
        assertNull(tooSmall.items.single().volumeMl)

        val ok = MealVision.parse(
            """{"items":[{"name":"矿泉水","category":"其他","confidence":0.9,"volume_ml":500}],"review":"","notes":""}"""
        )!!
        assertEquals(500, ok.items.single().volumeMl)
    }

    @Test
    fun confidenceOutOfRangeOrNonNumericDropsItem() {
        val outOfRange = MealVision.parse(
            """{"items":[{"name":"菜","category":"蔬菜","confidence":1.1}],"review":"","notes":""}"""
        )!!
        assertTrue(outOfRange.items.isEmpty())

        val nonNumeric = MealVision.parse(
            """{"items":[{"name":"菜","category":"蔬菜","confidence":"high"}],"review":"","notes":""}"""
        )!!
        assertTrue(nonNumeric.items.isEmpty())
    }

    @Test
    fun missingNameDropsItem() {
        val parsed = MealVision.parse(
            """{"items":[
                {"category":"主食","confidence":0.8},
                {"name":"米饭","category":"主食","confidence":0.9}
            ],"review":"","notes":""}"""
        )!!

        assertEquals(1, parsed.items.size)
        assertEquals("米饭", parsed.items.single().name)
    }

    @Test
    fun promptsDescribeStrictSchemaAndNutritionCalibration() {
        assertTrue(MealVision.SYSTEM_PROMPT.contains("items"))
        assertTrue(MealVision.SYSTEM_PROMPT.contains("grams"))
        assertTrue(MealVision.SYSTEM_PROMPT.contains("cooking"))
        assertTrue(MealVision.TEXT_SYSTEM_PROMPT.isNotBlank())
    }

    @Test
    fun parsesTagsAndDropsUnknownKeys() {
        val json = """{"items":[{"name":"炸鸡","category":"蛋白质","confidence":0.9,"tags":["fried","bogus","poultry"]}],"review":"","notes":""}"""
        val result = MealVision.parse(json)!!

        assertEquals(listOf("fried", "poultry"), result.items.single().tags)
    }

    @Test
    fun numericStringsAndCarbsAliasAreAccepted() {
        val json = """{"items":[{"name":"米饭","category":"主食","confidence":"0.8","grams":"180","carbs_g":"40"}],"review":"","notes":""}"""
        val item = MealVision.parse(json)!!.items.single()
        assertEquals(180.0, item.grams!!, 0.01)
        assertEquals(40.0, item.aiNutrition!!.carbs, 0.01)
    }

    @Test
    fun parsesHydratingTagForClearDrinks() {
        val json = """{"items":[{"name":"蜂蜜水","category":"其他","confidence":0.9,"tags":["hydrating","sugary_drink"],"volume_ml":250}],"review":"","notes":""}"""
        val item = MealVision.parse(json)!!.items.single()

        assertEquals(listOf("hydrating", "sugary_drink"), item.tags)
        assertEquals(250, item.volumeMl)
    }

    @Test
    fun promptsDescribeHydratingDrinkRules() {
        assertTrue(MealVision.SYSTEM_PROMPT.contains("hydrating"))
        assertTrue(MealVision.SYSTEM_PROMPT.contains("蜂蜜水"))
        assertTrue(MealVision.TEXT_SYSTEM_PROMPT.contains("hydrating"))
    }

    @Test
    fun readsLabelValuesWhenThePhotoShowsANutritionTable() {
        val json = """{"items":[{"name":"三明治","category":"主食","confidence":0.9,"grams":120,"kcal":286,"protein_g":11,"fat_g":12,"carb_g":32,"nutrition_basis":"label"}],"review":"","notes":""}"""
        val item = MealVision.parse(json)!!.items.single()

        assertEquals("label", item.nutritionBasis)
        assertEquals(286.0, item.aiNutrition!!.kcal, 0.01)
        assertTrue(MealVision.SYSTEM_PROMPT.contains("nutrition_basis"))
    }

    @Test
    fun tagHighlightsOnlyShowMeaningfulPrepTags() {
        assertEquals(listOf("油炸/煎炸"), MealFoodTags.highlights(listOf("fried", "egg")))
        assertTrue(MealFoodTags.highlights(listOf("egg", "veg")).isEmpty())
        // hydrating 只用于计水分，不在确认页高亮堆叠
        assertTrue(MealFoodTags.highlights(listOf("hydrating")).isEmpty())
    }
}

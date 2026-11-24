package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 覆盖「保存写 itemsJson → 再编辑回填」这条 ViewModel 关键路径。 */
class MealItemsCodecTest {

    @Test
    fun roundTripPreservesNameCategoryAndReview() {
        val foods = listOf(
            MealFoodEntry("米饭", "主食"),
            MealFoodEntry("番茄炒蛋", "蛋白质")
        )
        val decoded = MealItemsCodec.decode(MealItemsCodec.encode(foods, "这一餐有主食也有蛋白质。"))

        assertEquals(foods, decoded.foods)
        assertEquals("这一餐有主食也有蛋白质。", decoded.review)
    }

    @Test
    fun emptyFoodsRoundTrip() {
        val decoded = MealItemsCodec.decode(MealItemsCodec.encode(emptyList(), ""))

        assertTrue(decoded.foods.isEmpty())
        assertEquals("", decoded.review)
    }

    @Test
    fun emptyNameIsDroppedOnDecode() {
        val json = """{"items":[{"name":"","category":"主食"},{"name":"米饭","category":"主食"}],"review":""}"""
        val decoded = MealItemsCodec.decode(json)

        assertEquals(1, decoded.foods.size)
        assertEquals("米饭", decoded.foods.single().name)
    }

    @Test
    fun malformedJsonReturnsEmptyDecoded() {
        val decoded = MealItemsCodec.decode("not json at all")

        assertTrue(decoded.foods.isEmpty())
        assertEquals("", decoded.review)
    }

    @Test
    fun emptyJsonObjectYieldsEmptyDecoded() {
        val decoded = MealItemsCodec.decode("{}")

        assertTrue(decoded.foods.isEmpty())
        assertEquals("", decoded.review)
    }

    @Test
    fun categoryIsNormalizedOnDecode() {
        // decode 只按 name 非空保留条目，category 走 MealCategories.normalize：
        // 「水果类」→ 水果，未知值 → 其他。
        val json = """{"items":[{"name":"苹果","category":"水果类"},{"name":"神秘食物","category":"zzz"}],"review":""}"""
        val decoded = MealItemsCodec.decode(json)

        assertEquals(2, decoded.foods.size)
        assertEquals("水果", decoded.foods[0].category)
        assertEquals("其他", decoded.foods[1].category)
    }

    @Test
    fun roundTripPreservesAttributeTags() {
        val foods = listOf(
            MealFoodEntry("炸鸡", "蛋白质", setOf("fried", "poultry")),
            MealFoodEntry("燕麦粥", "主食", setOf("whole_grain"))
        )
        val decoded = MealItemsCodec.decode(MealItemsCodec.encode(foods, "有油炸也有全谷。"))

        assertEquals(foods, decoded.foods)
    }

    @Test
    fun decodeDropsUnknownTags() {
        val json = """{"items":[{"name":"炸鸡","category":"蛋白质","tags":["fried","bogus","poultry"]}],"review":""}"""
        val decoded = MealItemsCodec.decode(json)

        assertEquals(setOf("fried", "poultry"), decoded.foods.single().tags)
    }

    @Test
    fun roundTripPreservesNutritionAndJournalMeta() {
        val nut = com.nutrilens.engine.FoodNutrition(
            kcal = 285.0, protein = 24.0, fat = 8.5, carbs = 28.0, fiber = 3.2, sodium = 410.0
        )
        val foods = listOf(
            MealFoodEntry(
                name = "烤鸡胸沙拉",
                category = "蛋白质",
                tags = setOf("poultry", "dark_veg"),
                grams = 220.0,
                cooking = "stir_fry",
                nutrition = nut,
                kcalMin = 250.0,
                kcalMax = 320.0,
                nutritionSource = com.nutrilens.engine.NutritionSource.LOCAL_TABLE_CALIBRATED,
                nutritionNote = "按本地食物表校准"
            )
        )
        val journal = MealJournalMeta(
            context = "自制",
            satiety = "刚好",
            feelings = setOf("精力好", "很满足"),
            note = "下午状态不错"
        )
        val encoded = MealItemsCodec.encode(foods, "蛋白充足", journal)
        val decoded = MealItemsCodec.decode(encoded)

        assertEquals(foods, decoded.foods)
        assertEquals(journal, decoded.journal)
        assertTrue(decoded.journal.shortSummary().contains("自制"))
        assertTrue(decoded.journal.shortSummary().contains("精力好"))
    }

    @Test
    fun roundTripKeepsVolumeAndAcceptsNumericStrings() {
        val foods = listOf(MealFoodEntry(name = "蜂蜜水", category = "其他", volumeMl = 250))
        val decoded = MealItemsCodec.decode(MealItemsCodec.encode(foods, ""))
        assertEquals(250, decoded.foods.single().volumeMl)

        val json = """{"items":[{"name":"米饭","category":"主食","grams":"150","kcal":"180","protein":"3.5","fat":"0.4","carbs":"39","fiber":"0.6","sodium":"2"}],"review":""}"""
        val rice = MealItemsCodec.decode(json).foods.single()
        assertEquals(150.0, rice.grams!!, 0.01)
        assertEquals(180.0, rice.nutrition!!.kcal, 0.01)
        assertEquals(39.0, rice.nutrition!!.carbs, 0.01)
    }

    @Test
    fun nonFiniteNutritionIsDroppedRatherThanStored() {
        val bad = MealFoodEntry(
            name = "坏数据", category = "其他",
            nutrition = null,
            kcalMin = Double.NaN,
            kcalMax = Double.POSITIVE_INFINITY
        )
        val decoded = MealItemsCodec.decode(MealItemsCodec.encode(listOf(bad), ""))
        assertEquals(null, decoded.foods.single().kcalMin)
        assertEquals(null, decoded.foods.single().kcalMax)
    }
}

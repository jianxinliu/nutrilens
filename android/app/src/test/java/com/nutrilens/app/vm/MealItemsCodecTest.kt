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
}

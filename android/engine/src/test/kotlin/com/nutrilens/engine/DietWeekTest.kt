package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DietWeekTest {

    private fun meal(type: String, vararg foods: Pair<String, String>, at: Long = BASE) =
        DietMeal(type, at, foods.map { DietFood(it.first, it.second) })

    private fun day(key: String, meals: List<DietMeal>, waterMl: Int = 0) =
        DietWeekDay(key, DietQuality.analyzeDay(meals, waterMl))

    @Test
    fun `empty week returns empty report with guidance summary`() {
        val r = DietWeek.analyze(emptyList())
        assertFalse(r.hasContent)
        assertEquals(0, r.recordedDays)
        assertTrue(r.summary.contains("还没有"))
    }

    @Test
    fun `days without food kinds are ignored`() {
        val emptyDay = DietWeekDay("2026-11-01", DietQuality.analyzeDay(emptyList()))
        val r = DietWeek.analyze(listOf(emptyDay))
        assertFalse(r.hasContent)
    }

    @Test
    fun `warns when same dimension fails on three or more days`() {
        // 每天炸+腌，油盐才 WARN；奶茶覆盖添加糖维度
        val days = (1..5).map { i ->
            day(
                "2026-11-0$i",
                listOf(meal("午餐", "炸鸡" to "蛋白质", "榨菜" to "蔬菜", "奶茶" to "零食甜点", at = BASE + i))
            )
        }
        val r = DietWeek.analyze(days)
        assertEquals(5, r.recordedDays)
        assertTrue(r.concerns.any { it.contains("油盐") || it.contains("添加糖") })
        assertTrue(r.tips.isNotEmpty())
        val oil = r.dimensionStats.first { it.id == DietQuality.ID_OIL_SALT }
        assertTrue(oil.warnDays >= 3)
    }

    @Test
    fun `highlights consistent good dimensions`() {
        val days = (1..4).map { i ->
            day(
                "2026-11-0$i",
                listOf(
                    meal(
                        "午餐",
                        "糙米饭" to "主食",
                        "清炒菠菜" to "蔬菜",
                        "清蒸鱼" to "蛋白质",
                        "苹果" to "水果",
                        "无糖酸奶" to "奶类",
                        at = BASE + i
                    )
                ),
                waterMl = 1600
            )
        }
        val r = DietWeek.analyze(days)
        assertTrue(r.highlights.isNotEmpty())
        assertTrue(r.concerns.none { it.contains("油盐") })
    }

    @Test
    fun `unique food names override rough kind count and add weekly tip`() {
        val days = listOf(
            day("2026-11-01", listOf(meal("午餐", "米饭" to "主食", "青菜" to "蔬菜"))),
            day("2026-11-02", listOf(meal("午餐", "米饭" to "主食", "苹果" to "水果")))
        )
        val r = DietWeek.analyze(days, setOf("米饭", "青菜", "苹果"))
        assertEquals(3, r.totalFoodKinds)
        assertTrue(r.concerns.any { it.contains("25") } || r.tips.any { it.contains("25") })
        assertTrue(r.summary.contains("3 种"))
    }

    companion object {
        private const val BASE = 1_700_000_000_000L
    }
}

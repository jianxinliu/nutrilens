package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealWeekStatsTest {

    private fun nowNoon(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 12)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    private fun at(now: Long, daysAgo: Int, hour: Int = 12): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.add(Calendar.DAY_OF_MONTH, -daysAgo)
        c.set(Calendar.HOUR_OF_DAY, hour)
        return c.timeInMillis
    }

    private fun meal(id: Long, eatenAt: Long, foods: List<MealFoodEntry>) = MealEntity(
        id = id,
        eatenAt = eatenAt,
        mealType = "午餐",
        itemsJson = MealItemsCodec.encode(foods, ""),
        source = "ai",
        createdAt = eatenAt
    )

    @Test
    fun byDayReturnsSevenDaysIncludingTodayAscending() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 0), listOf(MealFoodEntry("米饭", "主食"))),
            meal(2, at(now, 0), listOf(MealFoodEntry("青菜", "蔬菜"))),
            meal(3, at(now, 6), listOf(MealFoodEntry("鸡蛋", "蛋白质")))
        )

        val days = MealWeekStats.byDay(meals, now)

        assertEquals(7, days.size)
        assertEquals(days.map { it.dateKey }, days.map { it.dateKey }.sorted())
        assertEquals(2, days.last().mealCount)                 // 今天
        assertEquals(listOf("米饭", "青菜"), days.last().foods.map { it.name })
        assertEquals(1, days.first().mealCount)                // 6 天前
        assertEquals("鸡蛋", days.first().foods.single().name)
        assertTrue(days.subList(1, 6).all { it.mealCount == 0 })
    }

    @Test
    fun insightsWithNoRecordsIsInfo() {
        val insights = MealWeekStats.insights(MealWeekStats.byDay(emptyList(), nowNoon()))

        assertEquals(1, insights.size)
        assertEquals(MealWeekStats.Tone.INFO, insights.single().tone)
    }

    @Test
    fun missingVegetableAndProteinWarnWhenThreeOrMoreDays() {
        val now = nowNoon()
        val meals = (0..2).map { d ->
            meal((d + 1).toLong(), at(now, d), listOf(MealFoodEntry("米饭", "主食")))
        }

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.any { it.tone == MealWeekStats.Tone.WARN && it.text.contains("蔬菜") })
        assertTrue(insights.any { it.tone == MealWeekStats.Tone.WARN && it.text.contains("蛋白") })
    }

    @Test
    fun balancedWeekHasNoVegOrProteinWarning() {
        val now = nowNoon()
        val meals = (0..2).map { d ->
            meal(
                (d + 1).toLong(),
                at(now, d),
                listOf(
                    MealFoodEntry("米饭", "主食"),
                    MealFoodEntry("青菜", "蔬菜"),
                    MealFoodEntry("鸡蛋", "蛋白质"),
                    MealFoodEntry("清蒸鱼", "蛋白质")
                )
            )
        }

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.none { it.text.contains("没吃到蔬菜") })
        assertTrue(insights.none { it.text.contains("蛋白来源不足") })
    }

    @Test
    fun fewRecordedDaysGiveInfoCountHint() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 0), listOf(
                MealFoodEntry("米饭", "主食"),
                MealFoodEntry("青菜", "蔬菜"),
                MealFoodEntry("鸡蛋", "蛋白质")
            ))
        )

        val insights = MealWeekStats.insights(MealWeekStats.byDay(meals, now))

        assertTrue(insights.any { it.tone == MealWeekStats.Tone.INFO && it.text.contains("只记录了 1 天") })
    }

    @Test
    fun weekReportDedupsFoodKindsAcrossDays() {
        val now = nowNoon()
        val meals = listOf(
            meal(1, at(now, 0), listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("青菜", "蔬菜"))),
            meal(2, at(now, 1), listOf(MealFoodEntry("米饭", "主食"), MealFoodEntry("苹果", "水果")))
        )
        val report = MealWeekStats.weekReport(MealWeekStats.byDay(meals, now))
        assertEquals(2, report.recordedDays)
        assertEquals(3, report.totalFoodKinds)
        assertTrue(report.summary.isNotBlank())
    }
}

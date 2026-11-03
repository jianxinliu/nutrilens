package com.nutrilens.app.vm

import com.nutrilens.engine.DailyNutritionTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealWeekStatsTest {

    private fun at(now: Long, daysAgo: Int, hour: Int = 12): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.add(Calendar.DAY_OF_MONTH, -daysAgo)
        c.set(Calendar.HOUR_OF_DAY, hour)
        return c.timeInMillis
    }

    private fun nowNoon(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 12)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    @Test
    fun aggregatesIntoSevenAscendingBuckets() {
        val now = nowNoon()
        val meals = listOf(
            at(now, 0) to Triple(600.0, 30.0, 800.0),
            at(now, 0) to Triple(400.0, 20.0, 500.0),
            at(now, 6) to Triple(700.0, 25.0, 1200.0)
        )
        val buckets = MealWeekStats.last7Days(meals, now)
        assertEquals(7, buckets.size)
        assertEquals(1000.0, buckets.last().kcal, 0.01)   // today
        assertEquals(700.0, buckets.first().kcal, 0.01)   // 6 days ago
        assertEquals(2, buckets.last().mealCount)
        assertEquals(0, buckets[3].mealCount)
    }

    @Test
    fun emptyWeekGivesInfoOnly() {
        val insights = MealWeekStats.insights(MealWeekStats.last7Days(emptyList(), nowNoon()), DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0))
        assertEquals(1, insights.size)
        assertEquals(MealWeekStats.Tone.INFO, insights.first().tone)
    }

    @Test
    fun highAverageKcalAndSodiumWarn() {
        val now = nowNoon()
        val meals = (0..2).map { at(now, it) to Triple(2600.0, 60.0, 2600.0) }
        val insights = MealWeekStats.insights(
            MealWeekStats.last7Days(meals, now),
            DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0)
        )
        assertTrue(insights.any { it.tone == MealWeekStats.Tone.WARN && it.text.contains("高于目标") })
        assertTrue(insights.any { it.tone == MealWeekStats.Tone.WARN && it.text.contains("钠偏高") })
    }

    @Test
    fun lowProteinIsFlagged() {
        val now = nowNoon()
        val meals = (0..2).map { at(now, it) to Triple(1500.0, 20.0, 800.0) }
        val insights = MealWeekStats.insights(
            MealWeekStats.last7Days(meals, now),
            DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0)
        )
        assertTrue(insights.any { it.text.contains("蛋白质") })
    }
}

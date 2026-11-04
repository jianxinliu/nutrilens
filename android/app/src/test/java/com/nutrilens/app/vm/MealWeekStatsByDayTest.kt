package com.nutrilens.app.vm

import com.nutrilens.app.data.MealEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MealWeekStatsByDayTest {

    private val now = 1_700_000_000_000L

    private fun meal(id: Long, at: Long, kcal: Double) = MealEntity(
        id = id, eatenAt = at, mealType = "午餐", itemsJson = "{}",
        kcalMid = kcal, proteinG = 10.0, sodiumMg = 500.0, source = "ai", createdAt = at
    )

    @Test
    fun byDayReturnsSevenDaysAscendingWithSums() {
        val days = MealWeekStats.byDay(listOf(meal(1, now, 600.0), meal(2, now - 60_000, 400.0), meal(3, now - 24 * 3_600_000L, 500.0)), now)
        assertEquals(7, days.size)
        assertEquals(days.map { it.dateKey }, days.map { it.dateKey }.sorted())
        assertEquals(1000.0, days.last().kcal, 0.01)
        assertEquals(2, days.last().meals.size)
        assertEquals(20.0, days.last().proteinG, 0.01)
        assertEquals(500.0, days[5].kcal, 0.01)
        assertTrue(days.take(5).all { it.meals.isEmpty() })
    }

    @Test
    fun emptyInputStillReturnsSevenEmptyDays() {
        val days = MealWeekStats.byDay(emptyList(), now)
        assertEquals(7, days.size)
        assertTrue(days.all { it.meals.isEmpty() && it.kcal == 0.0 })
    }

    @Test
    fun dayBoundaryRespectsLocalMidnight() {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val midnight = cal.timeInMillis
        val days = MealWeekStats.byDay(listOf(meal(1, midnight + 1, 100.0), meal(2, midnight - 1, 200.0)), now)
        assertEquals(100.0, days.last().kcal, 0.01)
        assertEquals(200.0, days[5].kcal, 0.01)
    }
}

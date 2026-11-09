package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Calendar

class MealClockTest {

    private fun at(hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `before breakfast no main meal is due`() {
        val phase = MealClock.phaseOf(at(8, 30))

        assertEquals("breakfast", phase.key)
        assertTrue(phase.dueMainMeals.isEmpty())
        assertEquals(listOf("早餐", "午餐", "晚餐"), phase.upcomingMainMeals)
    }

    @Test
    fun `noon only breakfast is due`() {
        val phase = MealClock.phaseOf(at(12, 30))

        assertEquals("lunch", phase.key)
        assertEquals(listOf("早餐"), phase.dueMainMeals)
        assertEquals(listOf("午餐", "晚餐"), phase.upcomingMainMeals)
    }

    @Test
    fun `afternoon breakfast and lunch are due`() {
        val phase = MealClock.phaseOf(at(15, 10))

        assertEquals("afternoon", phase.key)
        assertEquals(listOf("早餐", "午餐"), phase.dueMainMeals)
        assertEquals(listOf("晚餐"), phase.upcomingMainMeals)
    }

    @Test
    fun `late night all main meals are due`() {
        val phase = MealClock.phaseOf(at(22, 0))

        assertEquals("evening", phase.key)
        assertEquals(listOf("早餐", "午餐", "晚餐"), phase.dueMainMeals)
        assertTrue(phase.upcomingMainMeals.isEmpty())
    }

    @Test
    fun `time label is zero padded`() {
        assertEquals("08:05", MealClock.timeLabel(at(8, 5)))
    }
}

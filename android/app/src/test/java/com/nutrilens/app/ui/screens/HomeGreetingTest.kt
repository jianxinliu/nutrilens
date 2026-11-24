package com.nutrilens.app.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class HomeGreetingTest {

    private fun at(hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2026)
        set(Calendar.MONTH, Calendar.NOVEMBER)
        set(Calendar.DAY_OF_MONTH, 24)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test
    fun greetingMatchesAllDayPhases() {
        assertTrue(editorialGreeting(at(7, 30)).headline.contains("早安"))
        assertTrue(editorialGreeting(at(10, 30)).headline.contains("上午好"))
        val noon = editorialGreeting(at(12, 30)).headline
        assertTrue("expected lunch greeting at 12:30, got: $noon", noon.contains("午间好"))
        assertFalse(noon.contains("晚安"))
        assertTrue(editorialGreeting(at(15, 0)).headline.contains("下午好"))
        assertTrue(editorialGreeting(at(19, 0)).headline.contains("傍晚好"))
        assertTrue(editorialGreeting(at(22, 0)).headline.contains("晚上好"))
        assertTrue(editorialGreeting(at(1, 0)).headline.contains("夜深"))
    }
}

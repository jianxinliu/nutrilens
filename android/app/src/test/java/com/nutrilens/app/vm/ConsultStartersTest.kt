package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsultStartersTest {

    private fun at(hour: Int): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 4, hour, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun fallsBackToTimeOfDayQuestionsWhenNoData() {
        val morning = ConsultStarters.build(emptyList(), 0, 0.0, emptyList(), null, at(8))
        assertEquals(3, morning.size)
        assertTrue(morning.any { it.contains("早餐") })

        val night = ConsultStarters.build(emptyList(), 0, 0.0, emptyList(), null, at(23))
        assertEquals(3, night.size)
        assertTrue(night.any { it.contains("夜") || it.contains("睡") || it.contains("晚上") })
    }

    @Test
    fun mealHintFollowsTimeOfDay() {
        val noon = ConsultStarters.build(emptyList(), 1, 600.0, emptyList(), null, at(12))
        assertTrue(noon.any { it.contains("晚餐") })
        val morning = ConsultStarters.build(emptyList(), 1, 300.0, emptyList(), null, at(8))
        assertTrue(morning.any { it.contains("午餐") })
    }

    @Test
    fun usesRecentScanAndMeals() {
        val list = ConsultStarters.build(listOf("每日坚果混合装"), 2, 1200.0, emptyList(), null)
        assertTrue(list.first().contains("每日坚果"))
        assertTrue(list.any { it.contains("1200") })
        assertEquals(3, list.size)
    }

    @Test
    fun skipsNonFoodScanTitles() {
        val list = ConsultStarters.build(
            listOf("营养成分表", "配料表", "每日坚果混合装"),
            0, 0.0, emptyList(), null, at(8)
        )
        assertTrue(list.none { it.contains("营养成分表") || it.contains("配料表") })
        assertTrue(list.any { it.contains("每日坚果") })
    }

    @Test
    fun usesGoalAndHealthMemories() {
        val list = ConsultStarters.build(emptyList(), 1, 500.0, listOf("目标：减脂", "高血压，需要少盐"), null)
        assertTrue(list.any { it.contains("减脂") })
        assertTrue(list.any { it.contains("高血压") })
        assertEquals(3, list.size)
        assertEquals(3, list.distinct().size)
    }

    @Test
    fun neverExceedsThreeAndKeepsDistinctItems() {
        val list = ConsultStarters.build(
            listOf("全脂纯牛奶"), 3, 2000.0,
            listOf("目标：增肌", "乳糖不耐受"), "儿童含糖饮料选择"
        )
        assertEquals(3, list.size)
        assertEquals(list.size, list.distinct().size)
    }
}

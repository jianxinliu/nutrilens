package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsultStartersTest {

    @Test
    fun fallsBackToDefaultsWhenNoData() {
        val list = ConsultStarters.build(emptyList(), 0, 0.0, emptyList(), null)
        assertEquals(3, list.size)
        assertEquals(ConsultStarters.DEFAULT, list)
    }

    @Test
    fun usesRecentScanAndMeals() {
        val list = ConsultStarters.build(listOf("每日坚果混合装"), 2, 1200.0, emptyList(), null)
        assertTrue(list.first().contains("每日坚果"))
        assertTrue(list.any { it.contains("1200") })
        assertEquals(3, list.size)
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

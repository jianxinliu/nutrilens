package com.nutrilens.app.ui.screens

import com.nutrilens.app.data.HistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MealDayEntryTest {

    private fun record(id: Long, sample: Boolean = false) = HistoryEntity(
        id = id, createdAt = id, title = "食品$id", rawText = "", verdictLevel = "ok",
        verdictTitle = "", verdictSummary = "", energyKJ = 0, sodiumMg = 0, sugarG = 0.0, isSample = sample
    )

    @Test
    fun `从识别记录加入只列真实记录且最多 8 条`() {
        val history = listOf(record(1, sample = true)) + (2L..12L).map { record(it) }
        val picked = mealRecordPickableScans(history)
        assertEquals(8, picked.size)
        assertTrue(picked.none { it.isSample })
        assertEquals((2L..9L).toList(), picked.map { it.id })
    }

    @Test
    fun `只有示例记录时没有可选项`() {
        assertTrue(mealRecordPickableScans(listOf(record(1, sample = true))).isEmpty())
    }

    @Test
    fun `删除底层只在卡片被拖开时绘制`() {
        assertFalse(swipeRevealVisible(0f))
        assertTrue(swipeRevealVisible(-0.5f))
        assertTrue(swipeRevealVisible(-200f))
    }
}

package com.nutrilens.app.ui.screens

import com.nutrilens.app.data.MemoryEntity
import com.nutrilens.engine.MemoryCategory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class MemoryScreenLogicTest {

    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

    @Test
    fun relativeTimeBuckets() {
        val now = at(2026, 11, 2, 15, 30)
        assertEquals("刚刚", relativeTime(now, now - 30_000))
        assertEquals("5分钟前", relativeTime(now, now - 5 * 60_000))
        assertEquals("3小时前", relativeTime(now, at(2026, 11, 2, 12, 30)))
        assertEquals("昨天", relativeTime(now, at(2026, 11, 1, 23, 50)))
        assertEquals("3天前", relativeTime(now, at(2026, 10, 30)))
        assertEquals("2026年10月1日", relativeTime(now, at(2026, 10, 1)))
    }

    @Test
    fun groupsFollowCategoryOrderAndRecency() {
        fun m(id: Long, cat: String, last: Long) = MemoryEntity(id, cat, "c$id", "chat", 0, last)
        val groups = groupMemories(
            listOf(m(1, MemoryCategory.GOAL, 10), m(2, MemoryCategory.HEALTH, 5), m(3, MemoryCategory.HEALTH, 20))
        )
        assertEquals(listOf(MemoryCategory.HEALTH, MemoryCategory.GOAL), groups.map { it.first })
        assertEquals(listOf(3L, 2L), groups[0].second.map { it.id })
    }
}

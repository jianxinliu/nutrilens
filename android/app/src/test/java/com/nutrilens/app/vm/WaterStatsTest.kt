package com.nutrilens.app.vm

import com.nutrilens.app.data.WaterEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class WaterStatsTest {

    @Test
    fun emptyIsZero() {
        assertEquals(0, WaterStats.totalMl(emptyList()))
    }

    @Test
    fun sumsAllEntries() {
        assertEquals(750, WaterStats.totalMl(listOf(WaterEntity(at = 1, ml = 250), WaterEntity(at = 2, ml = 500))))
    }

    @Test
    fun defaultsAreSane() {
        assertEquals(250, WaterStats.DEFAULT_CUP_ML)
        assertEquals(2000, WaterStats.DEFAULT_GOAL_ML)
    }
}

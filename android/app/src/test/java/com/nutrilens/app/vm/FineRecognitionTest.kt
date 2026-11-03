package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FineRecognitionTest {

    @Test
    fun wideImageSplitsLeftRightWithOverlap() {
        val plan = FineRecognition.plan(1000, 600)
        assertEquals(2, plan.size)
        assertTrue(plan[0].right > 0.5f && plan[1].left < 0.5f)
        assertEquals(0f, plan[0].left, 0.0001f)
        assertEquals(1f, plan[1].right, 0.0001f)
        // 重叠宽度应接近 OVERLAP
        assertEquals(FineRecognition.OVERLAP, plan[0].right - plan[1].left, 0.0001f)
    }

    @Test
    fun tallImageSplitsTopBottom() {
        val plan = FineRecognition.plan(600, 1000)
        assertEquals(2, plan.size)
        assertTrue(plan[0].bottom > 0.5f && plan[1].top < 0.5f)
        assertEquals(0f, plan[0].top, 0.0001f)
        assertEquals(1f, plan[1].bottom, 0.0001f)
    }

    @Test
    fun invalidSizeReturnsEmpty() {
        assertTrue(FineRecognition.plan(0, 100).isEmpty())
    }
}

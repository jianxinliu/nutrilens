package com.nutrilens.app.vm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageEnhanceTest {

    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun darkLowContrastNeedsEnhance() {
        val px = IntArray(1000) { argb(40, 40, 40) }
        val s = ImageEnhance.stats(px)
        assertTrue(s.meanLuma < 60)
        assertTrue(ImageEnhance.needsEnhance(s))
    }

    @Test
    fun brightHighContrastDoesNotNeedEnhance() {
        val px = IntArray(1000) { i -> if (i % 2 == 0) argb(10, 10, 10) else argb(250, 250, 250) }
        val s = ImageEnhance.stats(px)
        assertFalse(ImageEnhance.needsEnhance(s))
    }

    @Test
    fun lutIsMonotonicAndStretchesRange() {
        val px = IntArray(1000) { i -> val v = 80 + (i % 41); argb(v, v, v) }
        val luts = ImageEnhance.buildLuts(px)
        val lut = luts[0]
        for (i in 1..255) assertTrue(lut[i] >= lut[i - 1])
        assertEquals(0, lut[80])
        assertEquals(255, lut[120])
    }

    @Test
    fun applyLutsKeepsAlphaAndMapsChannels() {
        val px = intArrayOf(argb(80, 80, 80))
        val luts = arrayOf(IntArray(256) { if (it == 80) 0 else it }, IntArray(256) { it }, IntArray(256) { it })
        val out = ImageEnhance.applyLuts(px, luts)
        assertEquals(0, (out[0] shr 16) and 0xFF)
        assertEquals(0xFF, (out[0] ushr 24) and 0xFF)
    }

    @Test
    fun emptyStatsSafe() {
        val s = ImageEnhance.stats(IntArray(0))
        assertEquals(0.0, s.meanLuma, 0.001)
        assertFalse(ImageEnhance.needsEnhance(s))
    }
}

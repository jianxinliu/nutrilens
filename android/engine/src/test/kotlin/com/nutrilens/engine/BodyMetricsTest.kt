package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BodyMetricsTest {

    private fun reading(kind: BodyMetricKind, v: Double, second: Double? = null, at: Long = 0L) =
        BodyMetricReading(1, kind, v, second, at)

    @Test
    fun `blood pressure bands`() {
        assertTrue(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 118.0, 76.0).contains("参考范围"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 135.0, 86.0).contains("略高"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 150.0, 95.0).contains("偏高"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 85.0, 55.0).contains("偏低"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 120.0, null).contains("舒张压"))
    }

    @Test
    fun `glucose and uric bands`() {
        assertTrue(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 3.5).contains("偏低"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 5.4).contains("参考范围"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 6.8).contains("复查"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 8.2).contains("就医"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.URIC, 380.0).contains("参考范围"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.URIC, 480.0).contains("高于常用参考"))
    }

    @Test
    fun `waist bands`() {
        assertTrue(BodyMetrics.interpret(BodyMetricKind.WAIST, 78.0).contains("参考范围"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.WAIST, 87.0).contains("接近常用上限"))
        assertTrue(BodyMetrics.interpret(BodyMetricKind.WAIST, 95.0).contains("高于常用参考"))
    }

    @Test
    fun `change compares last two readings`() {
        val a = reading(BodyMetricKind.WEIGHT, 70.0)
        val b = reading(BodyMetricKind.WEIGHT, 69.5)
        assertEquals("较上次 -0.5 kg", BodyMetrics.change(BodyMetricKind.WEIGHT, b, a))
        assertEquals("与上次持平", BodyMetrics.change(BodyMetricKind.WEIGHT, a, reading(BodyMetricKind.WEIGHT, 70.0)))
        assertNull(BodyMetrics.change(BodyMetricKind.WEIGHT, a, null))
        assertNull(BodyMetrics.change(BodyMetricKind.WEIGHT, a, reading(BodyMetricKind.WAIST, 80.0)))
    }

    @Test
    fun `blood pressure change uses both numbers`() {
        val a = reading(BodyMetricKind.BLOOD_PRESSURE, 130.0, 85.0)
        val b = reading(BodyMetricKind.BLOOD_PRESSURE, 126.0, 82.0)
        assertEquals("较上次 -4/-3 mmHg", BodyMetrics.change(BodyMetricKind.BLOOD_PRESSURE, b, a))
    }

    @Test
    fun `kind key round trip`() {
        BodyMetricKind.entries.forEach { assertEquals(it, BodyMetricKind.fromKey(it.key)) }
        assertNull(BodyMetricKind.fromKey("unknown"))
    }
}

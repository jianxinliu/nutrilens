package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * 标签数值里逗号既可能是千分位，也可能是小数逗号。两条解析链路必须用同一套判定，
 * 否则「钠 1,200mg」会被读成 1.2mg。
 */
class NumericTextTest {

    @Test
    fun `comma followed by three digits is a thousands separator`() {
        assertEquals("1200", NumericText.normalize("1,200"))
        assertEquals("2150", NumericText.normalize("2,150"))
        assertEquals("1234.5", NumericText.normalize("1,234.5"))
        assertEquals("1234567", NumericText.normalize("1,234,567"))
    }

    @Test
    fun `comma followed by one or two digits is a decimal comma`() {
        assertEquals("0.5", NumericText.normalize("0,5"))
        assertEquals("12.5", NumericText.normalize("12,5"))
    }

    @Test
    fun `leading zero with three digits is a decimal comma`() {
        // 千分位不会以 0 开头，"0,500" 只能是 0.5，不能读成 500
        assertEquals("0.500", NumericText.normalize("0,500"))
    }

    @Test
    fun `plain numbers and signs pass through`() {
        assertEquals("85", NumericText.normalize("85"))
        assertEquals("7.6", NumericText.normalize("7.6"))
        assertEquals("0.3", NumericText.normalize("0.3"))
    }

    @Test
    fun `blank and non numeric input returns null`() {
        assertNull(NumericText.normalize(""))
        assertNull(NumericText.normalize("  "))
        assertNull(NumericText.normalize("abc"))
        assertNull(NumericText.normalize("."))
    }
}

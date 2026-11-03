package com.nutrilens.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartSpecParserTest {

    @Test
    fun parsesBarsChart() {
        val spec = ChartSpecParser.parse(
            """{"kind":"bars","title":"今天各餐能量","unit":"千卡","data":[{"label":"早餐","value":290},{"label":"午餐","value":1428}]}"""
        )
        assertTrue(spec != null)
        assertEquals("bars", spec!!.kind)
        assertEquals("今天各餐能量", spec.title)
        assertEquals("千卡", spec.unit)
        assertEquals(2, spec.points.size)
        assertEquals("午餐", spec.points[1].label)
        assertEquals(1428.0, spec.points[1].value, 0.001)
    }

    @Test
    fun parsesProgressTargetAndColor() {
        val spec = ChartSpecParser.parse(
            """{"kind":"progress","data":[{"label":"能量","value":1718,"target":2000,"color":"primary"}]}"""
        )
        assertEquals("progress", spec!!.kind)
        assertEquals(2000.0, spec.points[0].target!!, 0.001)
        assertEquals("primary", spec.points[0].colorKey)
    }

    @Test
    fun parsesDonutAndSkipsInvalidPoints() {
        val spec = ChartSpecParser.parse(
            """{"kind":"donut","data":[{"label":"蛋白","value":40},{"label":"缺数值"},{"label":"脂肪","value":"x"},{"label":"碳水","value":120}]}"""
        )
        assertEquals("donut", spec!!.kind)
        assertEquals(2, spec.points.size)
        assertEquals("蛋白", spec.points[0].label)
        assertEquals("碳水", spec.points[1].label)
    }

    @Test
    fun parsesLineAndStacked() {
        val line = ChartSpecParser.parse("""{"kind":"line","unit":"千卡","data":[{"label":"周一","value":1800},{"label":"周二","value":2100}]}""")
        assertEquals("line", line!!.kind)
        assertEquals(2, line.points.size)
        val stacked = ChartSpecParser.parse("""{"kind":"stacked","data":[{"label":"蛋白","value":80},{"label":"脂肪","value":180},{"label":"碳水","value":900}]}""")
        assertEquals("stacked", stacked!!.kind)
        assertEquals(3, stacked.points.size)
    }

    @Test
    fun rejectsUnknownKind() {
        assertNull(ChartSpecParser.parse("""{"kind":"scatter","data":[{"label":"a","value":1}]}"""))
    }

    @Test
    fun rejectsMissingDataOrEmptyPoints() {
        assertNull(ChartSpecParser.parse("""{"kind":"bars"}"""))
        assertNull(ChartSpecParser.parse("""{"kind":"bars","data":[]}"""))
    }

    @Test
    fun rejectsMalformedJson() {
        assertNull(ChartSpecParser.parse("not json at all"))
        assertNull(ChartSpecParser.parse(""))
    }
}

package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlycemicLookupTest {

    @Test
    fun `parses verified entry`() {
        val json = """{"found":true,"name":"肠粉","category":"谷类主食","gi":78,"note":"米浆蒸制","source":"中国食物成分表（标准版）GI 附表"}"""
        val r = GlycemicLookup.parse(json)!!
        assertEquals("肠粉", r.name)
        assertEquals("谷类主食", r.category)
        assertEquals(78.0, r.gi, 0.001)
        assertEquals("中国食物成分表（标准版）GI 附表", r.source)
    }

    @Test
    fun `rejects entry without source`() {
        assertNull(GlycemicLookup.parse("""{"found":true,"name":"肠粉","category":"谷类主食","gi":78,"source":""}"""))
    }

    @Test
    fun `rejects not found and out of range`() {
        assertNull(GlycemicLookup.parse("""{"found":false}"""))
        assertNull(GlycemicLookup.parse("""{"found":true,"name":"肠粉","gi":-3,"source":"表"}"""))
        assertNull(GlycemicLookup.parse("""{"found":true,"name":"肠粉","gi":140,"source":"表"}"""))
    }

    @Test
    fun `unknown category falls back to other`() {
        val r = GlycemicLookup.parse("""{"found":true,"name":"肠粉","category":"小吃","gi":"78","source":"表"}""")!!
        assertEquals("其他", r.category)
        assertEquals(78.0, r.gi, 0.001)
    }
}

package com.nutrilens.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichBlocksParserTest {

    @Test
    fun parsesTableWithTitleAndNumbers() {
        val spec = TableSpecParser.parse(
            """{"title":"两种牛奶","columns":["项目","A","B"],"rows":[["能量",200,250],["蛋白质","3.2g","3.6g"]]}"""
        )!!
        assertEquals("两种牛奶", spec.title)
        assertEquals(listOf("项目", "A", "B"), spec.columns)
        assertEquals(2, spec.rows.size)
        assertEquals(listOf("能量", "200", "250"), spec.rows[0])
    }

    @Test
    fun tableDropsExtraColumnsAndRows() {
        val spec = TableSpecParser.parse(
            """{"columns":["a","b","c","d","e"],"rows":[${(1..12).joinToString(",") { "[\"$it\"]" }}]}"""
        )!!
        assertEquals(4, spec.columns.size)
        assertTrue(spec.rows.size <= 8)
        assertTrue(spec.rows.all { it.size == 4 })
    }

    @Test
    fun tableRejectsMissingColumnsOrEmptyRows() {
        assertNull(TableSpecParser.parse("""{"rows":[["1"]]}"""))
        assertNull(TableSpecParser.parse("""{"columns":["a"],"rows":[]}"""))
        assertNull(TableSpecParser.parse("not json"))
    }

    @Test
    fun parsesSourcesFromObjectsAndStrings() {
        val items = SourcesParser.parse(
            """[{"title":"WHO","url":"https://www.who.int/x"},"中国营养学会|http://www.cnsoc.org/y"]"""
        )
        assertEquals(2, items.size)
        assertEquals("WHO", items[0].title)
        assertEquals("https://www.who.int/x", items[0].url)
        assertEquals("中国营养学会", items[1].title)
        assertEquals("http://www.cnsoc.org/y", items[1].url)
    }

    @Test
    fun sourcesRejectNonHttpAndCapFour() {
        val items = SourcesParser.parse(
            """[{"title":"a","url":"ftp://x"},"b|javascript:alert(1)","c|https://c.com","d|https://d.com","e|https://e.com","f|https://f.com"]"""
        )
        assertEquals(4, items.size)
        assertTrue(items.all { it.url.startsWith("http") })
    }

    @Test
    fun sourcesFallsBackToHostWhenTitleMissing() {
        val items = SourcesParser.parse("""[{"url":"https://www.cdc.gov/a"}]""")
        assertEquals("cdc.gov", items[0].title)
    }
}

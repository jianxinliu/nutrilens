package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FoodStandardsTest {
    @Test
    fun `catalog has unique codes and complete entries`() {
        val all = FoodStandardLibrary.all
        assertTrue(all.size >= 40, "expected at least 40 standards, got ${all.size}")
        val keys = all.map { FoodStandardLibrary.normalize(it.code) }
        assertEquals(keys.size, keys.toSet().size, "duplicate standard codes")
        all.forEach {
            assertTrue(it.title.isNotBlank(), "title blank: ${it.code}")
            assertTrue(it.scope.isNotBlank(), "scope blank: ${it.code}")
            assertTrue(it.sources.isNotEmpty(), "sources empty: ${it.code}")
        }
    }

    @Test
    fun `extracts codes from label text with year and spacing variants`() {
        val codes = FoodStandardLibrary.extractCodes("产品标准代号：GB25190-2010  执行标准 GB/T 1354")
        assertTrue(codes.any { FoodStandardLibrary.normalize(it) == FoodStandardLibrary.normalize("GB 25190") })
        assertTrue(codes.any { FoodStandardLibrary.normalize(it) == FoodStandardLibrary.normalize("GB/T 1354") })
    }

    @Test
    fun `byCode and matchLabel resolve known standards`() {
        assertNotNull(FoodStandardLibrary.byCode("GB 25190-2010"))
        assertNotNull(FoodStandardLibrary.byCode("gb2717"))
        val hits = FoodStandardLibrary.matchLabel("执行标准：GB 2717-2018")
        assertEquals("GB 2717", hits.first().code)
    }

    @Test
    fun `search finds by category words and code`() {
        assertTrue(FoodStandardLibrary.search("酱油").any { it.code == "GB 2717" })
        assertTrue(FoodStandardLibrary.search("25190").any { it.code == "GB 25190" })
    }

    @Test
    fun `enterprise standards get an explanation and unknown codes return null`() {
        assertNotNull(FoodStandardLibrary.enterpriseNote("Q/ABC 0001S-2023"))
        assertNull(FoodStandardLibrary.byCode("GB 99999"))
    }

    @Test
    fun `browse categories cover every standard exactly once`() {
        val cats = FoodStandardLibrary.browseCategories.drop(1)
        val mapped = FoodStandardLibrary.all.map { FoodStandardLibrary.browseCategory(it) }
        assertTrue(mapped.all { it in cats }, "unknown browse category: " + mapped.filterNot { it in cats }.distinct())
        assertEquals(FoodStandardLibrary.all.size, cats.sumOf { FoodStandardLibrary.byCategory(it).size })
        assertTrue(FoodStandardLibrary.byCategory("乳制品").any { it.code == "GB 25190" })
    }
}

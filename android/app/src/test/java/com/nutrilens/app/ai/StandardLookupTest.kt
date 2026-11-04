package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StandardLookupTest {

    @Test
    fun parsesWuchangRiceStandard() {
        val json = """{"standards":[{"code":"GB/T 19266","year":"2008","title":"五常大米","category":"粮油","kind":"推荐性国家标准","scope":"适用于五常大米","key_points":["碎米率 ≤15%"],"grades":"","how_to_pick":"认准五常产地","related":["GB/T 1354"],"sources":["食品伙伴网目录"],"pending":"限值待核对"}]}"""
        val list = StandardLookup.parse(json)
        assertEquals(1, list.size)
        val s = list.first()
        assertEquals("GB/T 19266", s.code)
        assertEquals("2008", s.year)
        assertEquals("五常大米", s.title)
        assertEquals("粮油", s.category)
        assertEquals(listOf("碎米率 ≤15%"), s.keyPoints)
        assertEquals("限值待核对", s.pending)
    }

    @Test
    fun normalizesCodeAndDropsInvalid() {
        val json = """{"standards":[{"code":"GBT 19266","year":"2008","title":"五常大米","category":"粮油","kind":"推荐性国家标准","scope":"适用","key_points":[]},{"code":"不是标准号","title":"坏","category":"其他","scope":"x"},{"code":"GB 2762","title":"","category":"污染物与限量","scope":"全国"}]}"""
        val list = StandardLookup.parse(json)
        assertEquals(1, list.size)
        assertEquals("GB/T 19266", list[0].code)
    }

    @Test
    fun emptyOrMalformedReturnsEmpty() {
        assertTrue(StandardLookup.parse("").isEmpty())
        assertTrue(StandardLookup.parse("not json").isEmpty())
        assertTrue(StandardLookup.parse("{\"standards\":[]}").isEmpty())
    }

    @Test
    fun extractsJsonFromProse() {
        val text = "查到了：\n{\"standards\":[{\"code\":\"GB 28050\",\"year\":\"2025\",\"title\":\"预包装食品营养标签通则\",\"category\":\"标签与声称\",\"kind\":\"强制性国家标准\",\"scope\":\"预包装食品\",\"key_points\":[\"能量标示\"]}]}"
        val list = StandardLookup.parse(text)
        assertEquals(1, list.size)
        assertEquals("GB 28050", list[0].code)
    }
}

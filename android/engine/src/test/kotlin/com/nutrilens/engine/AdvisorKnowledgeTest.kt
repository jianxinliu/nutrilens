package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AdvisorKnowledgeTest {

    @Test
    fun `catalog covers schools lifestyle guidelines and faqs`() {
        val all = AdvisorKnowledgeLibrary.all
        assertEquals(14, all.count { it.kind == AdvisorTopicKind.DIET_SCHOOL })
        assertEquals(10, all.count { it.kind == AdvisorTopicKind.LIFESTYLE })
        assertEquals(6, all.count { it.kind == AdvisorTopicKind.GUIDELINE })
        assertEquals(8, all.count { it.kind == AdvisorTopicKind.FAQ })
        assertEquals(38, all.size)
        all.forEach { e ->
            assertTrue(e.id.isNotBlank(), e.id)
            assertTrue(e.title.isNotBlank(), e.id)
            assertTrue(e.summary.isNotBlank(), e.id)
            assertTrue(e.principles.isNotEmpty(), e.id)
            assertTrue(e.sources.isNotEmpty(), "sources required: ${e.id}")
            assertTrue(e.evidence.isNotBlank(), "evidence required: ${e.id}")
        }
        val ids = all.map { it.id }
        assertEquals(ids.size, ids.toSet().size, "duplicate ids")
    }

    @Test
    fun `search resolves common aliases`() {
        assertEquals("mediterranean", AdvisorKnowledgeLibrary.search("地中海饮食").first().id)
        assertEquals("dash", AdvisorKnowledgeLibrary.search("DASH 控压").first().id)
        assertEquals("keto", AdvisorKnowledgeLibrary.search("生酮").first().id)
        assertEquals("intermittent_fasting", AdvisorKnowledgeLibrary.search("16:8 轻断食").first().id)
        assertEquals("cns_dietary_guidelines_2022", AdvisorKnowledgeLibrary.search("中国居民膳食指南").first().id)
        assertEquals("hydration", AdvisorKnowledgeLibrary.search("喝水").first().id)
        assertEquals("sleep", AdvisorKnowledgeLibrary.search("熬夜 睡眠").first().id)
        assertEquals("mind", AdvisorKnowledgeLibrary.search("MIND 脑健康").first().id)
        assertEquals("low_fodmap", AdvisorKnowledgeLibrary.search("FODMAP").first().id)
        assertEquals("faq_takeout", AdvisorKnowledgeLibrary.search("外卖少油").first().id)
        assertEquals("faq_milk_tea", AdvisorKnowledgeLibrary.search("奶茶").first().id)
        assertEquals("faq_salt_blood_pressure", AdvisorKnowledgeLibrary.search("高血压少盐").first().id)
        assertEquals("sedentary_breaks", AdvisorKnowledgeLibrary.search("久坐").first().id)
        assertEquals("glycemic_index_basics", AdvisorKnowledgeLibrary.search("升糖指数").first().id)
        assertEquals("glycemic_load", AdvisorKnowledgeLibrary.search("血糖负荷").first().id)
        assertEquals("blood_sugar_diet", AdvisorKnowledgeLibrary.search("控糖饮食").first().id)
    }

    @Test
    fun `format and catalog digest are usable for tools`() {
        val keto = AdvisorKnowledgeLibrary.byId("keto")!!
        val text = AdvisorKnowledgeLibrary.format(keto)
        assertTrue(text.contains("生酮"))
        assertTrue(text.contains("依据："))
        assertTrue(text.contains("风险"))

        val digest = AdvisorKnowledgeLibrary.catalogDigest()
        assertTrue(digest.contains("地中海"))
        assertTrue(digest.contains("常见问答"))
        assertTrue(digest.contains("lookup_advisor_knowledge"))
        assertFalse(digest.contains("\n\n\n"))
    }

    @Test
    fun `empty query returns a short prefix of catalog`() {
        val hits = AdvisorKnowledgeLibrary.search("", limit = 3)
        assertEquals(3, hits.size)
    }

    @Test
    fun `related ids point to existing entries`() {
        val ids = AdvisorKnowledgeLibrary.all.map { it.id }.toSet()
        AdvisorKnowledgeLibrary.all.forEach { e ->
            e.related.forEach { rel ->
                assertTrue(ids.contains(rel), "${e.id} related missing: $rel")
            }
        }
    }
}

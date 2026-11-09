package com.nutrilens.app.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStatusTest {

    @Test
    fun note_emptyUntilRecorded() {
        val s = SessionStatus()
        assertTrue(s.note().isEmpty())
    }

    @Test
    fun record_andIngest_buildDeterministicNote() {
        val s = SessionStatus()
        s.record("web_search", "钠 每日上限 site:who.int")
        s.record("get_scan", "读取记录 #12")
        s.record("list_meals", "查看餐食 近7天")
        s.ingest(
            listOf(
                AiMessage("tool", "…", toolName = "lookup_additive", toolQuery = "查添加剂库：阿斯巴甜"),
                AiMessage("assistant", "结论")
            )
        )
        val n1 = s.note()
        val n2 = s.note()
        assertEqualsNote(n1, n2)
        assertTrue(n1.contains("【本会话已获取】"))
        assertTrue(n1.contains("已检索"))
        assertTrue(n1.contains("已读扫描"))
        assertTrue(n1.contains("已读饮食"))
        assertTrue(n1.contains("已查添加剂"))
        assertTrue(n1.contains("不要重复"))
    }

    @Test
    fun record_advisorKnowledge() {
        val s = SessionStatus()
        s.record("lookup_advisor_knowledge", "查顾问知识库：生酮")
        val n = s.note()
        assertTrue(n.contains("已查顾问知识"))
        assertTrue(n.contains("生酮"))
    }

    @Test
    fun clear_resets() {
        val s = SessionStatus()
        s.record("web_search", "糖 限量")
        assertFalse(s.note().isEmpty())
        s.clear()
        assertTrue(s.note().isEmpty())
    }

    private fun assertEqualsNote(a: String, b: String) {
        org.junit.Assert.assertEquals(a, b)
    }
}

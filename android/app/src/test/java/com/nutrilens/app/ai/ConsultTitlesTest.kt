package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConsultTitlesTest {

    private fun msg(role: String, text: String) = AiMessage(role = role, content = text)

    @Test
    fun stripsQuotesAndTrailingPunctuation() {
        assertEquals("儿童含糖饮料选择", ConsultTitles.parse("《儿童含糖饮料选择》。"))
        assertEquals("控糖早餐怎么吃", ConsultTitles.parse("\"控糖早餐怎么吃\"\n"))
    }

    @Test
    fun takesOnlyFirstNonBlankLine() {
        assertEquals("减脂期加餐", ConsultTitles.parse("\n\n减脂期加餐\n这里不该出现"))
    }

    @Test
    fun rejectsEmptyOrTooShort() {
        assertNull(ConsultTitles.parse(null))
        assertNull(ConsultTitles.parse("  \n"))
        assertNull(ConsultTitles.parse("好"))
    }

    @Test
    fun userTextSkipsHiddenAndToolMessages() {
        val text = ConsultTitles.userText(
            listOf(
                msg("user", "孩子能喝这款饮料吗"),
                AiMessage(role = "assistant", content = "内部工具结果", toolCalls = emptyList(), hidden = true),
                msg("assistant", "看配料表里的糖和咖啡因。")
            )
        )
        assertEquals(true, text.contains("用户：孩子能喝这款饮料吗"))
        assertEquals(true, text.contains("助手：看配料表里的糖和咖啡因。"))
        assertEquals(false, text.contains("内部工具结果"))
    }
}

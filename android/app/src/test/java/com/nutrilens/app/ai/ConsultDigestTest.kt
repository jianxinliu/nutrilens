package com.nutrilens.app.ai

import com.nutrilens.app.data.ConsultSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsultDigestTest {

    private fun msg(role: String, content: String) = AiMessage(role = role, content = content)

    @Test
    fun listIsEmptyWhenNoSessions() {
        assertEquals("", ConsultDigest.list(emptyList()))
    }

    @Test
    fun listShowsIdAndTitleAndNotesOverflow() {
        val sessions = (1..3).map {
            ConsultSessionEntity(id = it.toLong(), title = "会话$it", messagesJson = "[]", createdAt = 0L, updatedAt = 0L)
        }
        val text = ConsultDigest.list(sessions, limit = 2)
        assertTrue(text.contains("#1"))
        assertTrue(text.contains("会话1"))
        assertTrue(text.contains("还有 1 段更早"))
    }

    @Test
    fun detailCondensesQuestionAndAnswerAndSkipsBlank() {
        val messages = listOf(
            msg("user", "我想减脂，晚餐怎么吃比较好？"),
            msg("assistant", "   "),
            msg("assistant", "晚餐可以少油少主食，多加蔬菜和优质蛋白。"),
            msg("tool", "ignore me")
        )
        val detail = ConsultDigest.detail(messages)
        assertTrue(detail.contains("问：我想减脂"))
        assertTrue(detail.contains("答：晚餐可以少油少主食"))
        assertTrue(!detail.contains("ignore me"))
    }

    @Test
    fun firstQuestionFindsFirstUserLine() {
        val messages = listOf(msg("assistant", "hi"), msg("user", "第一个问题"), msg("user", "第二个"))
        assertEquals("第一个问题", ConsultDigest.firstQuestion(messages))
    }
}

package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 对话上下文压缩：丢掉思考/工具消息，较早轮次压成摘要，最近轮次保持原样。 */
class ChatContextTest {

    private fun turn(q: String, a: String): List<AiMessage> =
        listOf(AiMessage("user", q), AiMessage("assistant", a, reasoning = "长思考过程".repeat(50)))

    private fun history(turns: Int): List<AiMessage> {
        val out = ArrayList<AiMessage>()
        out += AiMessage("user", "请解读这款食品的营养成分表", imagePath = "/tmp/a.jpg")
        out += AiMessage("assistant", "结论：整体尚可，注意钠。")
        for (i in 2..turns) out += turn("问题$i", "回答$i：结论$i。补充说明$i。")
        return out
    }

    @Test
    fun shortHistory_keptVerbatimWithoutReasoning() {
        val out = ChatContext.compact(history(3))
        assertEquals(6, out.size)
        assertTrue(out.none { it.reasoning.isNotEmpty() })
        assertEquals("/tmp/a.jpg", out.first().imagePath)
        assertEquals("问题3", out[4].content)
        assertEquals("回答3：结论3。补充说明3。", out[5].content)
    }

    @Test
    fun longHistory_summarizesDroppedTurnsInsteadOfDroppingThem() {
        val out = ChatContext.compact(history(16))
        val summary = out.filter { it.role == "user" && it.content.startsWith("（较早的") }
        assertEquals(1, summary.size)
        val text = summary.first().content
        assertTrue("摘要要保留较早问题的关键内容", text.contains("问：问题"))
        assertTrue("摘要要保留较早回答的结论", text.contains("答：回答"))
        assertTrue(text.length <= ChatContext.SUMMARY_MAX_CHARS + 60)
        // 第一轮（带照片）与最近几轮仍在
        assertEquals("/tmp/a.jpg", out.first().imagePath)
        assertTrue(out.any { it.content == "问题16" })
        assertTrue(out.any { it.content == "问题14" })
    }

    @Test
    fun toolMessagesAndEmptyAssistant_removed() {
        val h = listOf(
            AiMessage("user", "问1"),
            AiMessage("assistant", "", toolCalls = listOf(AiToolCall("1", "web_search", "{}"))),
            AiMessage("tool", "检索结果", toolCallId = "1"),
            AiMessage("assistant", "答1。")
        )
        val out = ChatContext.compact(h)
        assertEquals(listOf("user", "assistant"), out.map { it.role })
        assertEquals("答1。", out.last().content)
    }

    @Test
    fun summaryIsDeterministic_forCacheStability() {
        val h = history(16)
        assertEquals(ChatContext.compact(h), ChatContext.compact(h))
    }

    @Test
    fun clean_stripsMarkdownAndCards() {
        val raw = """
            ## 【结论】
            **注意钠**：每100g含钠 497mg。
            - 每天不超过半块
            <cards>["孩子能吃吗？"]</cards>
        """.trimIndent()
        val c = ChatContext.clean(raw)
        assertFalse(c.contains("**"))
        assertFalse(c.contains("<cards>"))
        assertFalse(c.contains("#"))
        assertTrue(c.contains("注意钠"))
    }

    @Test
    fun clip_cutsAtSentenceBoundary() {
        val s = "第一句话。第二句话很长很长很长。第三句。"
        assertTrue(ChatContext.clip(s, 8).endsWith("。"))
        assertEquals("短句", ChatContext.clip("短句", 10))
    }

    @Test
    fun summary_keepsPriorityKeywordTurnsUnderBudget() {
        // 构造超预算：大量普通轮 + 靠前的过敏事实；预算紧张时过敏行仍应留下
        val turns = ArrayList<List<AiMessage>>()
        turns += listOf(
            AiMessage("user", "我对花生过敏，不能吃含花生的食品"),
            AiMessage("assistant", "已记下：花生过敏，避免含花生制品。")
        )
        repeat(40) { i ->
            turns += listOf(
                AiMessage("user", "普通问题$i 今天吃什么比较好"),
                AiMessage("assistant", "普通回答$i：均衡饮食即可，注意蔬菜。")
            )
        }
        val text = ChatContext.summaryText(turns, turns.size)
        assertTrue("优先保留过敏事实", text.contains("过敏") || text.contains("花生"))
        assertTrue(text.startsWith("（较早的"))
        // 同输入同输出，利于前缀缓存
        assertEquals(text, ChatContext.summaryText(turns, turns.size))
    }

    @Test
    fun summary_prefersRecentWhenWeakKeywordFloods() {
        // 「不吃」不再是优先词；预算紧张时应更偏向保留较新轮次，而不是最早几轮
        val turns = ArrayList<List<AiMessage>>()
        turns += listOf(
            AiMessage("user", "我不吃香菜，能推荐别的吗"),
            AiMessage("assistant", "可以，换西兰花或菠菜。")
        )
        repeat(35) { i ->
            turns += listOf(
                AiMessage("user", "普通问题$i 这周怎么吃"),
                AiMessage("assistant", "普通回答$i：均衡搭配即可。")
            )
        }
        turns += listOf(
            AiMessage("user", "最近想多吃深色蔬菜，有没有搭配建议"),
            AiMessage("assistant", "菠菜配鸡蛋、紫甘蓝配豆腐都不错。")
        )
        val text = ChatContext.summaryText(turns, turns.size)
        assertTrue("应保留较新内容", text.contains("深色蔬菜") || text.contains("菠菜"))
        assertTrue(text.startsWith("（较早的"))
    }
}

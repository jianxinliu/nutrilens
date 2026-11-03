package com.nutrilens.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsultChatCodecTest {

    @Test
    fun roundTripsDisplayFields() {
        val messages = listOf(
            AiMessage(role = "user", content = "中午吃了红烧肉", imagePath = "/x/y.jpg"),
            AiMessage(
                role = "assistant",
                content = "红烧肉偏油。",
                reasoning = "先看脂肪",
                sources = listOf(AiSource(title = "中国居民膳食指南", url = "https://example.org/a")),
                cards = listOf("怎么减油？", "推荐蔬菜")
            )
        )
        val decoded = ConsultChatCodec.decode(ConsultChatCodec.encode(messages))
        assertEquals(2, decoded.size)
        assertEquals("user", decoded[0].role)
        assertEquals("/x/y.jpg", decoded[0].imagePath)
        assertEquals("红烧肉偏油。", decoded[1].content)
        assertEquals("先看脂肪", decoded[1].reasoning)
        assertEquals(1, decoded[1].sources.size)
        assertEquals("https://example.org/a", decoded[1].sources[0].url)
        assertEquals(listOf("怎么减油？", "推荐蔬菜"), decoded[1].cards)
    }

    @Test
    fun hiddenMessagesAreNotPersisted() {
        val encoded = ConsultChatCodec.encode(
            listOf(
                AiMessage(role = "user", content = "问题"),
                AiMessage(role = "user", content = "隐藏指令", hidden = true)
            )
        )
        assertEquals(1, ConsultChatCodec.decode(encoded).size)
    }

    @Test
    fun escapesQuotesAndNewlines() {
        val text = "他说：\"少油\"\n第二行"
        val decoded = ConsultChatCodec.decode(ConsultChatCodec.encode(listOf(AiMessage("assistant", text))))
        assertEquals(text, decoded[0].content)
    }

    @Test
    fun malformedJsonReturnsEmpty() {
        assertTrue(ConsultChatCodec.decode("not json").isEmpty())
        assertTrue(ConsultChatCodec.decode("[]").isEmpty())
        assertTrue(ConsultChatCodec.decode("{}").isEmpty())
    }
}

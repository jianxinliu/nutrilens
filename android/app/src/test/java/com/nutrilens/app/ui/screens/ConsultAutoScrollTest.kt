package com.nutrilens.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsultAutoScrollTest {

    @Test
    fun `最后一项不可见时没有溢出值`() {
        assertNull(ConsultAutoScroll.overflowBelowViewport(10, lastVisibleIndex = 6, lastVisibleBottomPx = 900, viewportBottomPx = 1000))
        assertNull(ConsultAutoScroll.overflowBelowViewport(10, lastVisibleIndex = null, lastVisibleBottomPx = 0, viewportBottomPx = 1000))
    }

    @Test
    fun `最后一项可见时返回超出可视区的像素，完全露出为 0`() {
        assertEquals(350, ConsultAutoScroll.overflowBelowViewport(5, 4, lastVisibleBottomPx = 1350, viewportBottomPx = 1000))
        assertEquals(0, ConsultAutoScroll.overflowBelowViewport(5, 4, lastVisibleBottomPx = 800, viewportBottomPx = 1000))
    }

    @Test
    fun `空列表视为在底部`() {
        assertEquals(0, ConsultAutoScroll.overflowBelowViewport(0, null, 0, 1000))
        assertTrue(ConsultAutoScroll.isNearBottom(0, thresholdPx = 200))
    }

    @Test
    fun `离底部在阈值内算在底部，看不到最后一项不算`() {
        assertTrue(ConsultAutoScroll.isNearBottom(150, thresholdPx = 200))
        assertTrue(ConsultAutoScroll.isNearBottom(200, thresholdPx = 200))
        assertFalse(ConsultAutoScroll.isNearBottom(201, thresholdPx = 200))
        assertFalse(ConsultAutoScroll.isNearBottom(null, thresholdPx = 200))
    }

    @Test
    fun `用户上滑回看后，流式内容不再把列表拉到底`() {
        val following = ConsultAutoScroll.followingAfterScroll(wasUserScroll = true, previous = true, nearBottom = false)
        assertFalse(following)
        assertFalse(ConsultAutoScroll.shouldScroll(userSentNew = false, following = following))
    }

    @Test
    fun `用户滑回底部附近后恢复跟随`() {
        val following = ConsultAutoScroll.followingAfterScroll(wasUserScroll = true, previous = false, nearBottom = true)
        assertTrue(following)
        assertTrue(ConsultAutoScroll.shouldScroll(userSentNew = false, following = following))
    }

    @Test
    fun `程序自己滚动结束不改变跟随状态`() {
        // 内容增长快于滚动动画时，动画结束那一刻可能离底部还有距离，不能因此停止跟随
        assertTrue(ConsultAutoScroll.followingAfterScroll(wasUserScroll = false, previous = true, nearBottom = false))
        assertFalse(ConsultAutoScroll.followingAfterScroll(wasUserScroll = false, previous = false, nearBottom = true))
    }

    @Test
    fun `用户发出新消息时总是滚到底`() {
        assertTrue(ConsultAutoScroll.shouldScroll(userSentNew = true, following = false))
        assertTrue(ConsultAutoScroll.shouldScroll(userSentNew = true, following = true))
    }

    @Test
    fun `换到提问条数相同的另一段对话也算新对话`() {
        assertTrue(ConsultAutoScroll.isNewTurnOrConversation(userTurns = 2, lastUserTurns = 2, conversationId = 8, lastConversationId = 5))
        assertTrue(ConsultAutoScroll.isNewTurnOrConversation(userTurns = 0, lastUserTurns = 0, conversationId = null, lastConversationId = 5))
    }

    @Test
    fun `新对话第一次存进历史拿到编号不算换对话`() {
        assertFalse(ConsultAutoScroll.isNewTurnOrConversation(userTurns = 1, lastUserTurns = 1, conversationId = 9, lastConversationId = null))
        assertFalse(ConsultAutoScroll.isNewTurnOrConversation(userTurns = 3, lastUserTurns = 3, conversationId = 9, lastConversationId = 9))
    }

    @Test
    fun `提问条数变了就是新的一轮`() {
        assertTrue(ConsultAutoScroll.isNewTurnOrConversation(userTurns = 3, lastUserTurns = 2, conversationId = 9, lastConversationId = 9))
        assertTrue(ConsultAutoScroll.isNewTurnOrConversation(userTurns = 1, lastUserTurns = -1, conversationId = null, lastConversationId = null))
    }
}

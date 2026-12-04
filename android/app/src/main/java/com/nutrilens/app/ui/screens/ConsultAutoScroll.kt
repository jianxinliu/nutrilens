package com.nutrilens.app.ui.screens

/**
 * 咨询页流式回答的跟随滚动规则。
 * 用户停在底部附近时跟着新内容往下走；上滑回看时不再拉回，滑回底部后恢复跟随；
 * 用户自己发出新消息时总是滚到底。
 */
internal object ConsultAutoScroll {

    /** 离底部多近算「在底部」：留出一两行的余量，手指停得不准也算。 */
    const val NEAR_BOTTOM_DP = 72

    /**
     * 列表最后一项底边超出可视区底边的像素数；最后一项不可见时为 null。
     * [viewportBottomPx] 是可视区底边减去列表底部内边距后的位置。
     */
    fun overflowBelowViewport(
        totalItems: Int,
        lastVisibleIndex: Int?,
        lastVisibleBottomPx: Int,
        viewportBottomPx: Int
    ): Int? {
        if (totalItems <= 0) return 0
        if (lastVisibleIndex == null || lastVisibleIndex < totalItems - 1) return null
        return (lastVisibleBottomPx - viewportBottomPx).coerceAtLeast(0)
    }

    /** 当前位置是否算在底部附近；空列表视为在底部。 */
    fun isNearBottom(overflowPx: Int?, thresholdPx: Int): Boolean =
        overflowPx != null && overflowPx <= thresholdPx

    /**
     * 这次变化要不要无条件回到底部：用户发了新消息，或者换了一段对话。
     * 两段对话的提问条数可能相同，所以还要看会话编号；编号从空变成有值是新对话第一次存进历史，
     * 内容没有变，不算换对话。
     */
    fun isNewTurnOrConversation(
        userTurns: Int,
        lastUserTurns: Int,
        conversationId: Long?,
        lastConversationId: Long?
    ): Boolean = userTurns != lastUserTurns ||
        (lastConversationId != null && conversationId != lastConversationId)

    /**
     * 新内容到来时要不要滚到底。
     * [userSentNew]：这次变化是用户刚发出的新消息；[following]：用户上一次停手时在底部附近。
     */
    fun shouldScroll(userSentNew: Boolean, following: Boolean): Boolean = userSentNew || following

    /**
     * 用户手动滚动结束后的跟随状态：停在底部附近就恢复跟随，否则停止跟随。
     * 程序自己触发的滚动不改变跟随状态，避免内容增长过快时把自己判成「离开了底部」。
     */
    fun followingAfterScroll(wasUserScroll: Boolean, previous: Boolean, nearBottom: Boolean): Boolean =
        if (wasUserScroll) nearBottom else previous
}

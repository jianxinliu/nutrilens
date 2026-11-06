package com.nutrilens.app.ai

/**
 * 一次对话里工具能力的阶段划分。
 *
 * 之前的实现只把 `tool_choice` 设成 `none` 但仍继续把 tools 定义放在请求里，
 * 模型若坚持返回工具调用，循环就没有硬边界。这里把「本轮还能不能调用工具」
 * 显式建模，超出上限的轮次请求里不再带 tools，模型仍强行调用就终止对话。
 */
internal object ToolPolicy {

    /** 允许调用工具的轮次上限。 */
    const val MAX_ROUNDS = 4

    enum class Access {
        /** 正常提供工具，模型可以调用。 */
        NORMAL,

        /** 达到轮次上限：仍提供工具定义，但要求本轮不再调用（`tool_choice=none`）。 */
        DISABLED,

        /** 不再提供工具定义；模型仍请求调用即视为异常。 */
        UNAVAILABLE
    }

    /** 单次工具调用应当如何处理。 */
    enum class Run { LOCAL, REMOTE, REFUSE }

    fun access(useTools: Boolean, round: Int): Access = when {
        !useTools -> Access.UNAVAILABLE
        round < MAX_ROUNDS -> Access.NORMAL
        round == MAX_ROUNDS -> Access.DISABLED
        else -> Access.UNAVAILABLE
    }

    /**
     * 决定本次调用怎么执行。返回 null 表示本轮不应执行任何工具（调用方应终止对话）。
     * [allowed] 必须是本次请求实际带上的工具名集合，避免模型调用了本轮没有提供的工具。
     */
    fun decide(access: Access, name: String, allowed: Set<String>, localHandles: Boolean): Run? = when {
        access == Access.UNAVAILABLE -> null
        name !in allowed -> Run.REFUSE
        localHandles -> Run.LOCAL
        else -> Run.REMOTE
    }

    fun unavailableMessage(name: String): String =
        "工具不可用：$name（本轮对话未提供该工具）。请改用可用工具，或直接根据已有信息回答。"
}

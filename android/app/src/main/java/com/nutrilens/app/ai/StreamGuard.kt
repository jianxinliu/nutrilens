package com.nutrilens.app.ai

/**
 * 流式回答完整性判断。抽成纯函数是为了能在 JVM 单测里直接验证，
 * 不依赖 AiClient（后者初始化时用到 Android API）。
 */
internal object StreamGuard {

    /** 流结束是否代表回答不完整：命中 max_tokens，或服务端没有发结束标记。 */
    fun isTruncated(finishReason: String, sawDone: Boolean): Boolean =
        finishReason == "length" || !sawDone
}

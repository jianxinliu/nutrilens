package com.nutrilens.app.ai

/** 模型发起的一次工具调用（OpenAI tool_calls 格式）。 */
data class AiToolCall(val id: String, val name: String, val arguments: String)

/** 联网搜索返回的一条资料，用于界面展示和「参考来源」。 */
data class AiSource(
    val title: String,
    val url: String,
    val site: String = "",
    val date: String = "",
    /** DeepSeek Search 的权威度分级 0–4，≥3 为高权威；-1 未知。 */
    val authority: Int = -1
)

/**
 * 对话中的一条消息，和 OpenAI Chat Completions 的消息一一对应。
 *
 * - user：[imagePath] 不为空时随消息附带标签照片（仅支持视觉的模型）。
 * - assistant：[reasoning] 为思考过程；[toolCalls] 不为空表示这一轮在调用工具。
 *   带工具的多轮对话里，DeepSeek 要求把之前每一轮的 reasoning_content 原样传回，所以这里要保留。
 * - tool：[toolCallId] 对应调用；[sources] 是给界面展示的搜索结果，[content] 是给模型看的正文。
 */
data class AiMessage(
    val role: String,
    val content: String,
    val reasoning: String = "",
    val toolCalls: List<AiToolCall> = emptyList(),
    val toolCallId: String? = null,
    val toolName: String? = null,
    val toolQuery: String? = null,
    val sources: List<AiSource> = emptyList(),
    val imagePath: String? = null,
    /** 只用于发给模型、不在界面显示的消息（例如首轮的解读指令）。 */
    val hidden: Boolean = false,
    /** 本轮回答耗时（毫秒），只用于界面。 */
    val elapsedMs: Long = 0,
    /** 本次回答累计用量（只在最终回答上设置）。 */
    val usage: com.nutrilens.engine.AiUsage? = null,
    /** 本次回答估算费用（元）；未知价格为 null。 */
    val costYuan: Double? = null,
    /** 模型顺带生成的追问卡片（只在最终回答上）。 */
    val cards: List<String> = emptyList()
)

/** 一次 AI 操作结束时上报的用量记录，由 [AiClient.usageListener] 接收并入库。 */
/** 一轮对话的结果：正常结束时 ask 为空；模型请求提问时 ask 非空，需要用户回答后继续。 */
data class ConverseResult(
    val messages: List<AiMessage>,
    val ask: AskRequest? = null,
    /** 流被 max_tokens 截断，或结束时没有收到 [DONE]：界面需要提示「回答被截断」。 */
    val truncated: Boolean = false,
    /** 本轮累计估算费用（元）；ask 暂停 / 正常结束都带上，便于会话成本软上限计入。 */
    val costYuan: Double? = null
)

data class AiCallRecord(
    val purpose: String,
    val provider: String,
    val model: String,
    val usage: com.nutrilens.engine.AiUsage,
    val costYuan: Double?,
    val elapsedMs: Long,
    val ok: Boolean,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/** 用量记录的用途标识。 */
object AiPurpose {
    const val RECOGNIZE_NUTRITION = "recognize_nutrition"
    const val RECOGNIZE_INGREDIENTS = "recognize_ingredients"
    const val RECOGNIZE_MEAL = "recognize_meal"
    const val RECOGNIZE_PRODUCT = "recognize_product"
    const val LOOKUP_FOOD = "lookup_food"
    const val LOOKUP_STANDARD = "lookup_standard"
    const val LOOKUP_GI = "lookup_gi"
    const val REVIEW_PRODUCT = "review_product"

    /** 用一句话概括这段咨询，作为历史列表标题。 */
    const val CONSULT_TITLE = "consult_title"
    /** 咨询页空态三个开场问题。 */
    const val CONSULT_STARTERS = "consult_starters"
    const val REVIEW_MEAL = "review_meal"
    const val REVIEW_DAY = "review_day"
    /** 按常吃食物生成所选饮食流派的一日样例。 */
    const val DIET_SCHOOL_SAMPLE = "diet_school_sample"
    const val CONSULT_NUTRITION = "consult_nutrition"
    const val CONSULT_INGREDIENTS = "consult_ingredients"
    const val CONSULT_GENERAL = "consult_general"
    const val TEST = "test"

    fun label(p: String): String = when (p) {
        RECOGNIZE_NUTRITION -> "识别营养成分表"
        RECOGNIZE_INGREDIENTS -> "识别配料表"
        RECOGNIZE_MEAL -> "识别餐食"
        RECOGNIZE_PRODUCT -> "识别食品标签"
        LOOKUP_FOOD -> "查证食物营养"
        LOOKUP_STANDARD -> "查证食品标准"
        LOOKUP_GI -> "查证食物升糖指数"
        REVIEW_PRODUCT -> "食品综合解读"
        CONSULT_STARTERS -> "咨询开场问题"
        REVIEW_MEAL -> "单餐饮食点评"
        REVIEW_DAY -> "当日饮食总结"
        DIET_SCHOOL_SAMPLE -> "饮食流派一日样例"
        CONSULT_NUTRITION -> "营养解读 / 追问"
        CONSULT_INGREDIENTS -> "配料表解读 / 追问"
        CONSULT_GENERAL -> "健康咨询"
        TEST -> "测试连接"
        else -> p
    }
}

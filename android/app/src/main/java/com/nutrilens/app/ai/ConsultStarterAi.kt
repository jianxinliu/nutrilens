package com.nutrilens.app.ai

/**
 * 咨询页空态开场问题：由模型根据最近使用上下文总结出 3 条短问题。
 * 本地模板只作失败回落，避免再拼出「营养成分表适合经常吃吗」这类怪句。
 */
object ConsultStarterAi {
    const val TIMEOUT_MS = 20_000
    const val MAX_TOKENS = 180

    val SYSTEM_PROMPT = """
你为饮食健康 App 的咨询页生成 3 个开场问题按钮文案。
要求：
- 只输出严格 JSON：{"questions":["问题1","问题2","问题3"]}，不要解释、不要 Markdown。
- 每条 8–22 个汉字，像用户会点的短问句，用中文问号结尾。
- 必须结合下方上下文（最近扫过的食品名、今日已记热量、记忆里的目标/健康状况、当前时段）；没有某项就跳过该项，不要编造用户没做过的事。
- 禁止把「营养成分表」「配料表」「识别结果」「标签」这类非食品名当成食物来问。
- 三条角度尽量不同（例如：某款食品适不适合、今日怎么吃、结合目标/身体情况的建议）。
- 不要医疗诊断口吻，不要推销。
""".trim()

    fun userText(
        scanTitles: List<String>,
        mealCount: Int,
        mealKcal: Int,
        memoryTexts: List<String>,
        recentConsultTitle: String?,
        timeSlot: String
    ): String = buildString {
        appendLine("当前时段：$timeSlot")
        if (scanTitles.isNotEmpty()) appendLine("最近扫过的食品：" + scanTitles.take(5).joinToString("、"))
        if (mealCount > 0) appendLine("今天已记 $mealCount 餐，约 $mealKcal 千卡")
        if (memoryTexts.isNotEmpty()) appendLine("相关记忆：" + memoryTexts.take(4).joinToString("；"))
        if (!recentConsultTitle.isNullOrBlank()) appendLine("最近一次咨询：" + recentConsultTitle.take(20))
        if (scanTitles.isEmpty() && mealCount == 0 && memoryTexts.isEmpty()) {
            appendLine("用户几乎没有近期记录，请按当前时段给出通用但实用的 3 个问题。")
        }
        append("请输出 JSON。")
    }

    fun parse(text: String?): List<String> {
        val root = runCatching { MiniJson.parse(extractJsonObject(text.orEmpty())) }.getOrNull() as? Map<*, *> ?: return emptyList()
        val items = root["questions"] as? List<*> ?: return emptyList()
        return items.mapNotNull { (it as? String)?.trim()?.takeIf { q -> q.length in 4..40 } }
            .distinct()
            .take(3)
    }

    private fun extractJsonObject(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}

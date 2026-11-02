package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings

/**
 * 按当前 Provider 的能力追加到系统提示词后面的说明：能否看图、能否联网检索。
 * 两个顾问（营养 / 配料）共用。
 */
object AdvisorCapabilities {

    /** 只依赖配置，不含日期等易变内容：它在系统提示词里，必须保持稳定才能命中缓存。 */
    fun addendum(settings: AiSettings, hasImage: Boolean): String = buildString {
        appendLine()
        appendLine("## 附加：你在本次对话中的能力")
        if (hasImage && settings.supportsVision) {
            appendLine(
                """
- 用户的第一条消息附带了这款食品的标签照片。本地 OCR 文字可能有错字、漏行或串栏；当照片和 OCR 文字不一致时，以照片为准，并在回答里简短说明你更正了什么。
- 照片里如果还能看到产品名称、净含量、致敏物质提示、贮存条件、适用人群等信息，可以一并用上。
                """.trimIndent()
            )
        }
        if (settings.canUseWebSearch) {
            appendLine(
                """
- 你可以调用 web_search 联网检索，必要时用 fetch_url 读取网页正文。按下面的方式用：
  1. 需要具体数值、限量、ADI、标准条款、最新评估结论或你不确定的事实时，先检索再回答；常识性解释不需要检索。
  2. 优先采用权威度（authority）≥3 的来源：国家卫健委、国家食品安全风险评估中心、国家市场监管总局、WHO、FAO/JECFA、EFSA、中国营养学会，以及标准原文。自媒体、电商页面、论坛不能作为依据。
  3. 搜索词要具体，可用 site:（如 site:who.int、site:cfsa.net.cn、site:nhc.gov.cn）和中英文分别检索。每次回答检索一般不超过 3 次。
  4. 检索结果和你的记忆冲突时，以较新的权威来源为准，并注明日期。
  5. 「参考来源」里，检索到的资料写成「文件或页面全称（机构，年份）+ 链接」；没检索过的写全称与年份即可。不要编造链接。
                """.trimIndent()
            )
        } else {
            appendLine("- 本次不能联网检索。只引用你确定真实存在的资料，不要给出链接。")
        }
        appendLine("- 回答用简单 Markdown：保留上面规定的【】小节标题，每个小节单独一行；要点用「- 」开头，关键结论可以加粗。手机屏幕窄，不要用表格。")
        appendLine("- 追问时直接回答问题，不必重复完整的小节结构。")
    }
}

package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings

/**
 * 本次对话的能力说明（能否看图、能否联网）。
 * 放在第二条 system 消息里，不动第一条静态提示词，保证所有对话共用同一个缓存前缀。
 */
object AdvisorCapabilities {

    fun note(settings: AiSettings, hasImage: Boolean): String = buildString {
        appendLine("【本次对话的能力】")
        if (hasImage && settings.supportsVision) {
            appendLine("- 用户第一条消息附带了标签照片。识别文字和照片不一致时以照片为准，并简短指出更正。")
        }
        appendLine("- 本地有顾问知识库（饮食流派 / 生活方式 / 膳食指南要点 / 常见问答），工具名 lookup_advisor_knowledge；谈这些话题时先查库。")
        if (settings.canUseWebSearch) {
            appendLine("- 本地没有或要最新数值时，再用 web_search / fetch_url 核对权威资料。只用权威来源：mayoclinic.org、msdmanuals.cn、who.int、nhs.uk、cdc.gov、fda.gov、efsa.europa.eu、thelancet.com 及国内卫健委/中国营养学会官网；检索时加上 site: 限定，例如「钠 每日上限 site:who.int」或「site:thelancet.com」。")
        } else {
            appendLine("- 本次不能联网：优先用本地顾问知识库与已给资料；没有依据就说明资料不足，不要编链接。")
        }
    }
}

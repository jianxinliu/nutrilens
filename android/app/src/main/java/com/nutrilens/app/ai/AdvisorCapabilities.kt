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
        if (settings.canUseWebSearch) {
            appendLine("- 可以用 web_search / fetch_url 联网核对权威资料。")
        } else {
            appendLine("- 本次不能联网，只引用你确定真实存在的资料，不要给链接。")
        }
    }
}

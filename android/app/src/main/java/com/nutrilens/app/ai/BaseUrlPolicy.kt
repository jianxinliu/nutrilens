package com.nutrilens.app.ai

import java.net.URI

/**
 * AI 服务地址的明文传输策略。
 *
 * 本机与局域网内的自建服务（Ollama、OpenAI 兼容网关）通常只有 http，
 * 公网服务必须走 https：明文会把 API Key 与对话内容暴露给同网络的人。
 */
internal object BaseUrlPolicy {

    fun validate(baseUrl: String): String? {
        val raw = baseUrl.trim()
        if (raw.isEmpty()) return "Base URL 不能为空"
        val declared = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://").find(raw)?.groupValues?.get(1)?.lowercase()
        if (declared != null && declared !in setOf("http", "https")) return "Base URL 只支持 http/https"
        val withScheme = if (declared == null) "https://$raw" else raw
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return "Base URL 格式无效"
        if (uri.scheme !in setOf("http", "https")) return "Base URL 只支持 http/https"
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) return "Base URL 缺少主机名"
        if (uri.scheme == "https") return null
        if (host == "localhost" || host.endsWith(".localhost") || UrlPolicy.isPrivateHost(host)) return null
        return "http 只允许本机或局域网地址；公网地址请改用 https。"
    }
}

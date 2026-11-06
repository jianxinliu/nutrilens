package com.nutrilens.app.ai

import java.net.URI

/**
 * fetch_url 只接受公网 http(s) 地址。
 *
 * 抓取请求由服务商代为执行，本机做同样的校验是为了避免让服务商去访问内网或本机地址，
 * 也避免把带用户名密码的 URL 发给第三方。
 */
internal object UrlPolicy {

    fun validate(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return "url 不能为空"
        if (!url.startsWith("http://") && !url.startsWith("https://")) return "只支持 http/https 地址"
        val uri = runCatching { URI(url) }.getOrNull() ?: return "url 格式无效"
        val host = uri.host?.lowercase() ?: return "url 缺少主机名"
        if (!uri.userInfo.isNullOrBlank()) return "url 不能包含用户名或密码"
        if (host == "localhost" || host.endsWith(".localhost")) return "不能抓取本机地址"
        if (host.endsWith(".local") || host.endsWith(".internal")) return "不能抓取内网地址"
        if (isPrivateHost(host)) return "不能抓取内网地址"
        return null
    }

    internal fun isPrivateHost(host: String): Boolean {
        val h = host.trim().removePrefix("[").removeSuffix("]").lowercase()
        // 只有含冒号才按 IPv6 判断：否则 fda.gov、fcc.gov 这类域名会被前缀误伤
        if (h.contains(':')) {
            return h == "::1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")
        }
        val parts = h.split('.')
        if (parts.size != 4) return false
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return when {
            nums[0] == 0 || nums[0] == 10 || nums[0] == 127 -> true
            nums[0] == 169 && nums[1] == 254 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            nums[0] == 100 && nums[1] in 64..127 -> true
            else -> false
        }
    }
}

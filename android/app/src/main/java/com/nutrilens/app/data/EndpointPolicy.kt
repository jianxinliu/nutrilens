package com.nutrilens.app.data

/**
 * 备份恢复时的服务端配置合并规则。
 *
 * 备份文件可能被转发或存进云盘，因此不能把备份里的服务地址和本机已有的 API Key 拼在一起：
 * 地址不同时只保留本机配置；地址相同时才采用备份里的 provider/model；
 * Key 优先用备份里的，备份没带 Key 时保留本机的。
 */
internal object EndpointPolicy {

    data class Destination(
        val provider: String,
        val baseUrl: String,
        val model: String,
        val apiKey: String
    )

    private fun normalize(url: String): String = url.trim().trimEnd('/').lowercase()

    fun sameEndpoint(imported: String, current: String): Boolean =
        normalize(imported) == normalize(current)

    fun merge(current: Destination, imported: Destination): Destination {
        // 本机还没配过地址（全新安装、换机后第一次恢复）：没有本地配置需要保护，
        // 直接采用备份里的端点；否则换机后 AI 配置永远恢复不回来。
        if (current.baseUrl.isBlank()) {
            return Destination(
                provider = imported.provider.ifBlank { current.provider },
                baseUrl = imported.baseUrl,
                model = imported.model.ifBlank { current.model },
                apiKey = imported.apiKey.ifBlank { current.apiKey }
            )
        }
        if (!sameEndpoint(imported.baseUrl, current.baseUrl)) return current
        return Destination(
            provider = imported.provider.ifBlank { current.provider },
            baseUrl = imported.baseUrl,
            model = imported.model.ifBlank { current.model },
            apiKey = imported.apiKey.ifBlank { current.apiKey }
        )
    }
}

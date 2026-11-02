package com.nutrilens.app.ai

import com.nutrilens.app.data.AiSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 极简 OpenAI Chat Completions 客户端（不引入额外网络库）。
 *
 * 兼容 OpenAI / DeepSeek / 通义千问 / Kimi / 本地 Ollama 等 OpenAI 兼容接口。
 * 只发送文本（营养数据），绝不上传图片。
 */
object AiClient {

    suspend fun chat(settings: AiSettings, messages: List<AiMessage>): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching { postChat(settings, messages, settings.maxTokens) }
        }

    /** 设置页「测试连接」：只发一条极短消息，确认地址 / Key / 模型可用。 */
    suspend fun test(settings: AiSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            postChat(
                settings = settings.copy(temperature = 0.0),
                messages = listOf(AiMessage("user", "这是一次连通性测试，请只回复：OK")),
                maxTokens = 16
            )
        }
    }

    private fun postChat(settings: AiSettings, messages: List<AiMessage>, maxTokens: Int): String {
        require(settings.baseUrl.isNotBlank()) { "Base URL 不能为空" }
        require(settings.model.isNotBlank()) { "模型名称不能为空" }

        val rawBase = settings.baseUrl.trim()
        val base = if (rawBase.startsWith("http://") || rawBase.startsWith("https://")) rawBase else "https://$rawBase"
        val endpoint = if (base.endsWith("/chat/completions")) base else base.trimEnd('/') + "/chat/completions"

        val payload = JSONObject().apply {
            put("model", settings.model)
            put("temperature", settings.temperature)
            put("max_tokens", maxTokens)
            put("stream", false)
            put("messages", JSONArray().apply {
                messages.forEach { m ->
                    put(JSONObject().apply {
                        put("role", m.role)
                        put("content", m.content)
                    })
                }
            })
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            if (settings.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
            }
        }

        try {
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code：${extractError(body)}")
            }
            return parseContent(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseContent(body: String): String {
        if (body.isBlank()) throw IllegalStateException("AI 返回为空")
        val obj = runCatching { JSONObject(body) }.getOrElse {
            throw IllegalStateException("无法解析 AI 返回：${body.take(300)}")
        }
        val choices = obj.optJSONArray("choices")
        if (choices == null || choices.length() == 0) {
            val err = obj.optJSONObject("error")?.optString("message")
            throw IllegalStateException(err?.takeIf { it.isNotBlank() } ?: "AI 返回中没有 choices")
        }
        val message = choices.optJSONObject(0)?.optJSONObject("message")
        val content = message?.optString("content").orEmpty()
        val reasoning = message?.optString("reasoning_content").orEmpty()
        val out = content.ifBlank { reasoning }.trim()
        if (out.isBlank()) throw IllegalStateException("AI 返回内容为空")
        return out
    }

    private fun extractError(body: String): String {
        if (body.isBlank()) return "（无错误详情）"
        val fromJson = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("message")
        }.getOrNull()
        return fromJson?.takeIf { it.isNotBlank() } ?: body.take(300)
    }
}

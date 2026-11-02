package com.nutrilens.app.ai

import android.graphics.Bitmap
import android.util.Base64
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.data.ScanImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * OpenAI Chat Completions 兼容客户端（不引入额外网络库）。
 *
 * - 流式输出（SSE），思考过程和回答边生成边显示；
 * - DeepSeek 官方接口：思考模式（thinking + reasoning_effort）、联网搜索/抓取工具（Search & Fetch API）；
 * - 视觉模型：user 消息可附带标签照片。
 */
object AiClient {

    /** 一次回答最多几轮工具调用，避免无限搜索。 */
    private const val MAX_TOOL_ROUNDS = 4
    private const val SEARCH_COUNT = 6
    private const val TOOL_RESULT_CHARS = 6_000
    private const val FETCH_RESULT_CHARS = 8_000
    /** 思考模式下 max_tokens 同时包含思考和回答，太小会截断。 */
    private const val MIN_TOKENS_THINKING = 8_000
    private const val CHAT_IMAGE_SIDE = 1600
    const val RECOGNIZE_IMAGE_SIDE = 1600

    // ---------------------------------------------------------------- 咨询（流式 + 工具）

    /**
     * 进行一次回答：可能先思考、调用若干次工具，最后给出回答。
     *
     * @param history 发给模型的完整消息（system + 对话）。
     * @param onProgress 每收到一段输出就回调，参数是本次回答新增的全部消息（含正在生成的那条）。
     * @return 本次回答新增的消息：assistant(工具调用) → tool → … → assistant(最终回答)。
     */
    suspend fun converse(
        settings: AiSettings,
        history: List<AiMessage>,
        onProgress: (List<AiMessage>) -> Unit
    ): Result<List<AiMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val produced = mutableListOf<AiMessage>()
            val useTools = settings.canUseWebSearch
            var round = 0
            val started = System.currentTimeMillis()
            var answer: List<AiMessage>? = null
            while (answer == null) {
                currentCoroutineContext().ensureActive()
                val allowTools = useTools && round < MAX_TOOL_ROUNDS
                val msg = streamChat(
                    settings = settings,
                    messages = history + produced,
                    tools = useTools,
                    toolChoiceNone = useTools && !allowTools
                ) { partial -> onProgress(produced + partial) }
                if (msg.toolCalls.isEmpty()) {
                    val final = msg.copy(elapsedMs = System.currentTimeMillis() - started)
                    if (final.content.isBlank()) {
                        throw IllegalStateException(
                            if (final.reasoning.isNotBlank()) "回答在思考阶段被截断，请在设置里调大 Max tokens 后重试" else "AI 返回内容为空"
                        )
                    }
                    produced += final
                    onProgress(produced.toList())
                    answer = produced.toList()
                } else {
                    produced += msg
                    for (call in msg.toolCalls) {
                        val pending = AiMessage(
                            role = "tool", content = "", toolCallId = call.id, toolName = call.name,
                            toolQuery = describeCall(call)
                        )
                        onProgress(produced + pending)
                        produced += runTool(settings, call, pending)
                        onProgress(produced.toList())
                    }
                    round++
                }
            }
            answer!!
        }
    }

    /** 设置页「测试连接」：只发一条极短消息，确认地址 / Key / 模型可用。 */
    suspend fun test(settings: AiSettings): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = basePayload(settings.copy(thinking = AiSettings.THINKING_OFF, temperature = 0.0), 16).apply {
                put("stream", false)
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "这是一次连通性测试，请只回复：OK")))
            }
            val body = post(settings, "/chat/completions", payload, readTimeoutMs = 30_000)
            val message = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val out = message?.optStringOrNull("content").orEmpty().ifBlank { message?.optStringOrNull("reasoning_content").orEmpty() }
            buildString {
                append(out.trim().ifBlank { "（空回复）" })
                if (settings.supportsVision) append(" · 支持看图识别")
                if (settings.canUseWebSearch) append(" · 支持联网检索")
            }
        }
    }

    // ---------------------------------------------------------------- 看图识别（非流式、JSON）

    /**
     * 让视觉模型直接读标签照片，返回模型输出的 JSON 文本。
     * 识别是转录任务，关闭思考模式（实测关思考 1.5–3.5 秒，开思考 6–11 秒且准确率没有提升）。
     */
    suspend fun recognize(
        settings: AiSettings,
        bitmap: Bitmap,
        systemPrompt: String,
        userText: String,
        timeoutMs: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val image = encodeBitmap(bitmap, RECOGNIZE_IMAGE_SIDE)
            val payload = basePayload(settings.copy(thinking = AiSettings.THINKING_OFF, temperature = 0.0), 4000).apply {
                put("stream", false)
                put("response_format", JSONObject().put("type", "json_object"))
                put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", JSONArray()
                        .put(imagePart(image))
                        .put(JSONObject().put("type", "text").put("text", userText)))))
            }
            val body = post(settings, "/chat/completions", payload, readTimeoutMs = timeoutMs, connectTimeoutMs = minOf(timeoutMs, 8_000))
            val content = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optStringOrNull("content").orEmpty()
            if (content.isBlank()) throw IllegalStateException("AI 识别返回为空")
            content
        }
    }

    // ---------------------------------------------------------------- 请求构造

    private fun basePayload(settings: AiSettings, maxTokens: Int): JSONObject = JSONObject().apply {
        put("model", settings.model)
        val thinkingOn = settings.thinking != AiSettings.THINKING_OFF
        if (settings.isDeepSeek) {
            put("thinking", JSONObject().put("type", if (thinkingOn) "enabled" else "disabled"))
            if (thinkingOn) put("reasoning_effort", settings.thinking) else put("temperature", settings.temperature)
            put("max_tokens", if (thinkingOn) maxOf(maxTokens, MIN_TOKENS_THINKING) else maxTokens)
        } else {
            put("temperature", settings.temperature)
            put("max_tokens", maxTokens)
        }
    }

    private fun streamChat(
        settings: AiSettings,
        messages: List<AiMessage>,
        tools: Boolean,
        toolChoiceNone: Boolean,
        onPartial: (AiMessage) -> Unit
    ): AiMessage {
        val imageCache = HashMap<String, String?>()
        val payload = basePayload(settings, settings.maxTokens).apply {
            put("stream", true)
            put("stream_options", JSONObject().put("include_usage", true))
            put("messages", JSONArray().apply {
                messages.forEach { put(toJson(settings, it, imageCache)) }
            })
            if (tools) {
                put("tools", TOOLS)
                if (toolChoiceNone) put("tool_choice", "none")
            }
        }
        val conn = open(settings, "/chat/completions", readTimeoutMs = 120_000, connectTimeoutMs = 15_000)
        try {
            conn.setRequestProperty("Accept", "text/event-stream")
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                throw IllegalStateException("HTTP $code：${extractError(err)}")
            }
            val reasoning = StringBuilder()
            val content = StringBuilder()
            val calls = sortedMapOf<Int, Triple<StringBuilder, StringBuilder, StringBuilder>>() // id, name, args
            var lastEmit = 0L
            fun snapshot() = AiMessage(
                role = "assistant",
                content = content.toString(),
                reasoning = reasoning.toString(),
                toolCalls = calls.values.map { (id, name, args) -> AiToolCall(id.toString(), name.toString(), args.toString()) }
            )

            val isSse = conn.contentType?.contains("event-stream") != false
            val reader = conn.inputStream.bufferedReader(Charsets.UTF_8)
            if (!isSse) {
                // 个别兼容服务忽略 stream=true，直接返回整段 JSON
                val obj = JSONObject(reader.use { it.readText() })
                val m = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    ?: throw IllegalStateException(obj.optJSONObject("error")?.optString("message") ?: "AI 返回中没有 choices")
                content.append(m.optStringOrNull("content").orEmpty())
                reasoning.append(m.optStringOrNull("reasoning_content").orEmpty())
                m.optJSONArray("tool_calls")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val tc = arr.getJSONObject(i)
                        val f = tc.optJSONObject("function")
                        calls[i] = Triple(StringBuilder(tc.optString("id")), StringBuilder(f?.optString("name").orEmpty()), StringBuilder(f?.optString("arguments").orEmpty()))
                    }
                }
                return snapshot().also(onPartial)
            }
            reader.use { r ->
                while (true) {
                    val line = r.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") break
                    if (data.isEmpty()) continue
                    val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    obj.optJSONObject("error")?.let { throw IllegalStateException(it.optString("message", "AI 返回错误")) }
                    val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                    val delta = choice.optJSONObject("delta") ?: continue
                    delta.optStringOrNull("reasoning_content")?.let { reasoning.append(it) }
                    delta.optStringOrNull("content")?.let { content.append(it) }
                    delta.optJSONArray("tool_calls")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val tc = arr.getJSONObject(i)
                            val idx = tc.optInt("index", i)
                            val entry = calls.getOrPut(idx) { Triple(StringBuilder(), StringBuilder(), StringBuilder()) }
                            tc.optStringOrNull("id")?.let { entry.first.setLength(0); entry.first.append(it) }
                            tc.optJSONObject("function")?.let { f ->
                                f.optStringOrNull("name")?.let { entry.second.append(it) }
                                f.optStringOrNull("arguments")?.let { entry.third.append(it) }
                            }
                        }
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastEmit > 80) {
                        lastEmit = now
                        onPartial(snapshot())
                    }
                }
            }
            return snapshot().also(onPartial)
        } finally {
            conn.disconnect()
        }
    }

    private fun toJson(settings: AiSettings, m: AiMessage, imageCache: HashMap<String, String?>): JSONObject {
        val o = JSONObject().put("role", m.role)
        when (m.role) {
            "user" -> {
                val img = m.imagePath?.takeIf { settings.supportsVision }?.let { path ->
                    imageCache.getOrPut(path) { ScanImageStore.decode(path, CHAT_IMAGE_SIDE)?.let { encodeBitmap(it, CHAT_IMAGE_SIDE) } }
                }
                if (img != null) {
                    o.put("content", JSONArray().put(imagePart(img)).put(JSONObject().put("type", "text").put("text", m.content)))
                } else {
                    o.put("content", m.content)
                }
            }
            "assistant" -> {
                o.put("content", m.content)
                // 带 tools 的多轮对话里，DeepSeek 要求原样传回之前每一轮的思考内容
                if (settings.isDeepSeek && m.reasoning.isNotEmpty()) o.put("reasoning_content", m.reasoning)
                if (m.toolCalls.isNotEmpty()) {
                    o.put("tool_calls", JSONArray().apply {
                        m.toolCalls.forEach { c ->
                            put(JSONObject().put("id", c.id).put("type", "function")
                                .put("function", JSONObject().put("name", c.name).put("arguments", c.arguments)))
                        }
                    })
                }
            }
            "tool" -> {
                o.put("tool_call_id", m.toolCallId)
                o.put("content", m.content)
            }
            else -> o.put("content", m.content)
        }
        return o
    }

    private fun imagePart(dataUrl: String) = JSONObject().put("type", "image_url")
        .put("image_url", JSONObject().put("url", dataUrl).put("detail", "high"))

    fun encodeBitmap(src: Bitmap, maxSide: Int): String {
        val long = maxOf(src.width, src.height)
        val bmp = if (long > maxSide) {
            val s = maxSide.toFloat() / long
            Bitmap.createScaledBitmap(src, (src.width * s).toInt().coerceAtLeast(1), (src.height * s).toInt().coerceAtLeast(1), true)
        } else src
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // ---------------------------------------------------------------- 工具：DeepSeek Search / Fetch

    private val TOOLS: JSONArray = JSONArray()
        .put(JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "web_search")
            .put("description", "联网搜索，用于核实或引用权威资料：食品安全国家标准原文、国家卫健委/国家食品安全风险评估中心公告、WHO、JECFA、EFSA、中国营养学会指南、同行评议研究。返回标题、链接、发布日期、权威度(0-4，≥3 为高权威)和摘要。支持 site:、after: 等搜索语法。")
            .put("parameters", JSONObject().put("type", "object")
                .put("properties", JSONObject()
                    .put("query", JSONObject().put("type", "string").put("description", "搜索词，128 字以内，中文或英文")))
                .put("required", JSONArray().put("query")))))
        .put(JSONObject().put("type", "function").put("function", JSONObject()
            .put("name", "fetch_url")
            .put("description", "读取一个网页的正文（Markdown）。只在搜索摘要不足以确认关键数值或条款时使用。")
            .put("parameters", JSONObject().put("type", "object")
                .put("properties", JSONObject()
                    .put("url", JSONObject().put("type", "string").put("description", "http(s) 链接")))
                .put("required", JSONArray().put("url")))))

    private fun describeCall(call: AiToolCall): String {
        val args = runCatching { JSONObject(call.arguments) }.getOrNull()
        return when (call.name) {
            "web_search" -> args?.optString("query").orEmpty()
            "fetch_url" -> args?.optString("url").orEmpty()
            else -> call.arguments.take(120)
        }
    }

    private fun runTool(settings: AiSettings, call: AiToolCall, pending: AiMessage): AiMessage {
        val args = runCatching { JSONObject(call.arguments) }.getOrNull()
        return try {
            when (call.name) {
                "web_search" -> {
                    val q = args?.optString("query").orEmpty().trim().take(128)
                    require(q.isNotEmpty()) { "query 为空" }
                    val body = postWithRetry(settings, "/v1/tools/search", JSONObject().put("query", q).put("count", SEARCH_COUNT))
                    val results = JSONObject(body).optJSONArray("results") ?: JSONArray()
                    val sources = mutableListOf<AiSource>()
                    val forModel = JSONArray()
                    for (i in 0 until results.length()) {
                        val r = results.getJSONObject(i)
                        val src = AiSource(
                            title = r.optString("title"),
                            url = r.optString("url"),
                            site = r.optStringOrNull("site_name").orEmpty(),
                            date = r.optStringOrNull("date")?.take(10).orEmpty(),
                            authority = r.optInt("authority", -1)
                        )
                        sources += src
                        forModel.put(JSONObject()
                            .put("title", src.title).put("url", src.url).put("site", src.site)
                            .put("date", src.date).put("authority", src.authority)
                            .put("summary", r.optString("summary").ifBlank { r.optString("snippet") }))
                    }
                    pending.copy(
                        content = if (results.length() == 0) "没有搜索结果。" else forModel.toString().take(TOOL_RESULT_CHARS),
                        sources = sources
                    )
                }
                "fetch_url" -> {
                    val url = args?.optString("url").orEmpty().trim()
                    require(url.startsWith("http")) { "url 无效" }
                    val obj = JSONObject(postWithRetry(settings, "/v1/tools/fetch", JSONObject().put("url", url)))
                    val title = obj.optString("title")
                    pending.copy(
                        content = ("# $title\n" + obj.optString("content")).take(FETCH_RESULT_CHARS),
                        sources = listOf(AiSource(title = title.ifBlank { url }, url = url))
                    )
                }
                else -> pending.copy(content = "未知工具：${call.name}")
            }
        } catch (e: Exception) {
            pending.copy(content = "工具调用失败：${e.message ?: e.javaClass.simpleName}。请不要依赖这次结果。")
        }
    }

    private fun postWithRetry(settings: AiSettings, path: String, body: JSONObject): String {
        var last: Exception? = null
        repeat(3) { attempt ->
            try {
                return post(settings, path, body, readTimeoutMs = 30_000, root = true)
            } catch (e: RetryableException) {
                last = e
                Thread.sleep(600L * (attempt + 1))
            }
        }
        throw last ?: IllegalStateException("请求失败")
    }

    // ---------------------------------------------------------------- HTTP

    private class RetryableException(msg: String) : Exception(msg)

    private fun endpoint(settings: AiSettings, path: String, root: Boolean): String {
        val raw = settings.baseUrl.trim()
        var base = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        base = base.trimEnd('/').removeSuffix("/chat/completions")
        if (root) {
            // Search / Fetch 挂在域名根下：https://api.deepseek.com/v1/tools/search
            val u = URL(base)
            return "${u.protocol}://${u.authority}$path"
        }
        return base + path
    }

    private fun open(settings: AiSettings, path: String, readTimeoutMs: Int, connectTimeoutMs: Int = 15_000, root: Boolean = false): HttpURLConnection {
        require(settings.baseUrl.isNotBlank()) { "Base URL 不能为空" }
        require(settings.model.isNotBlank()) { "模型名称不能为空" }
        return (URL(endpoint(settings, path, root)).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (settings.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
        }
    }

    private fun post(
        settings: AiSettings,
        path: String,
        payload: JSONObject,
        readTimeoutMs: Int,
        connectTimeoutMs: Int = 15_000,
        root: Boolean = false
    ): String {
        val conn = open(settings, path, readTimeoutMs, connectTimeoutMs, root)
        try {
            conn.setRequestProperty("Accept", "application/json")
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code == 408 || code == 429 || code >= 500) throw RetryableException("HTTP $code：${extractError(body)}")
            if (code !in 200..299) throw IllegalStateException("HTTP $code：${extractError(body)}")
            if (body.isBlank()) throw IllegalStateException("AI 返回为空")
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun extractError(body: String): String {
        if (body.isBlank()) return "（无错误详情）"
        val fromJson = runCatching {
            val obj = JSONObject(body)
            obj.optJSONObject("error")?.optString("message") ?: obj.optString("message")
        }.getOrNull()
        return fromJson?.takeIf { it.isNotBlank() } ?: body.take(300)
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key) else null
}

package com.nutrilens.app.ai

import android.graphics.Bitmap
import android.util.Base64
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.ScanImageStore
import com.nutrilens.engine.AiPricing
import com.nutrilens.engine.AiUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

    private const val SEARCH_COUNT = 6
    /** 每条检索结果只给模型看摘要前半部分，省 token；需要细节时模型会用 fetch_url。 */
    private const val SUMMARY_CHARS = 450
    private const val TOOL_RESULT_CHARS = 6_000
    private const val FETCH_RESULT_CHARS = 8_000
    private const val MAX_HTTP_BODY_CHARS = 4 * 1024 * 1024
    /** 思考模式下 max_tokens 同时包含思考和回答，太小会截断。 */
    private const val MIN_TOKENS_THINKING = 8_000
    private const val CHAT_IMAGE_SIDE = 1600
    private const val TOOL_FAILED = "工具调用失败"
    private const val INVALID_ARGS_RESULT = "参数无效：工具参数不是合法的 JSON 对象，请重新给出合法 JSON 后再调用。"
    const val RECOGNIZE_IMAGE_SIDE = 1600

    /** 每次 AI 操作结束（成功、失败或取消）都会回调一次，用于记录 token 与费用。 */
    @Volatile var usageListener: ((AiCallRecord) -> Unit)? = null

    /**
     * 对话失败/停止时回调本轮已发生费用（成功与 ask 暂停走 [ConverseResult.costYuan]）。
     * 供会话成本软上限计入，避免只统计正常结束轮次。
     */
    @Volatile var failedConverseSpendListener: ((purpose: String, costYuan: Double) -> Unit)? = null

    /**
     * 有些模型会把自己的工具入参在正文里再复述一遍（例如 {"category":"health","content":"…"}），
     * 这类整行 JSON 对用户没有意义，展示前去掉。
     */
    private val TOOL_ARGS_LINE = Regex(
        """^\s*\{\s*"(category|content|query|name|id|limit|kind|url)"\s*:.*\}\s*$""",
        RegexOption.MULTILINE
    )

    private fun cleanContent(text: String): String =
        text.replace(TOOL_ARGS_LINE, "").replace(Regex("\n{3,}"), "\n\n").trim()

    private fun report(settings: AiSettings, purpose: String, usage: AiUsage, startedAt: Long, ok: Boolean, note: String): Double? {
        val cost = AiPricing.costYuan(settings.model, settings.isDeepSeek, usage, startedAt)
        val rec = AiCallRecord(
            purpose = purpose, provider = settings.providerLabel, model = settings.model, usage = usage,
            costYuan = cost, elapsedMs = System.currentTimeMillis() - startedAt, ok = ok, note = note.take(200),
            createdAt = startedAt
        )
        runCatching { usageListener?.invoke(rec) }
        return cost
    }

    /** 解析 usage 对象（OpenAI / DeepSeek 兼容）。 */
    private fun parseUsage(u: JSONObject?): AiUsage {
        if (u == null) return AiUsage(requests = 1)
        val prompt = u.optLong("prompt_tokens")
        val hit = u.optLong("prompt_cache_hit_tokens", u.optJSONObject("prompt_tokens_details")?.optLong("cached_tokens") ?: 0L)
        val miss = if (u.has("prompt_cache_miss_tokens")) u.optLong("prompt_cache_miss_tokens") else (prompt - hit).coerceAtLeast(0)
        return AiUsage(
            requests = 1,
            promptTokens = prompt,
            cacheHitTokens = hit,
            cacheMissTokens = miss,
            completionTokens = u.optLong("completion_tokens"),
            reasoningTokens = u.optJSONObject("completion_tokens_details")?.optLong("reasoning_tokens") ?: 0L
        )
    }

    /** streamChat 的出参：用量与是否被截断。 */
    private class UsageBox {
        var usage: AiUsage = AiUsage(requests = 1)
        var truncated = false
    }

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
        purpose: String,
        localTools: AgentTools? = null,
        onProgress: (List<AiMessage>) -> Unit
    ): Result<ConverseResult> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        var total = AiUsage.EMPTY
        var ok = false
        var note = ""
        try {
          runCatching {
            val produced = mutableListOf<AiMessage>()
            // 工具列表在一次对话里保持不变（工具定义也在缓存前缀里）
            val toolSpecs: JSONArray? = JSONArray().apply {
                if (settings.canUseWebSearch) for (i in 0 until TOOLS.length()) put(TOOLS.get(i))
                localTools?.specsFor(purpose)?.let { s -> for (i in 0 until s.length()) put(s.get(i)) }
                if (localTools != null && purpose.startsWith("consult_")) put(org.json.JSONObject(AskQuestions.SPEC))
            }.takeIf { it.length() > 0 }
            val useTools = toolSpecs != null
            var round = 0
            var answer: ConverseResult? = null
            while (answer == null) {
                currentCoroutineContext().ensureActive()
                val access = ToolPolicy.access(useTools, round)
                // UNAVAILABLE 时请求里不再带 tools：只发 tool_choice=none 仍会让模型继续请求工具，
                // 工具循环就没有硬边界。
                val offeredTools = if (access == ToolPolicy.Access.UNAVAILABLE) null else toolSpecs
                // 模型可能调用本轮没有提供的工具（例如联网开关关闭时请求 web_search），
                // 白名单以本次实际发送的定义为准。
                val allowedNames: Set<String> = offeredTools?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.optJSONObject("function")
                            ?.optString("name")?.takeIf(String::isNotEmpty)
                    }.toSet()
                }.orEmpty()
                val box = UsageBox()
                val msg = try {
                    streamChat(
                        settings = settings,
                        messages = history + produced,
                        tools = offeredTools,
                        toolChoiceNone = access == ToolPolicy.Access.DISABLED,
                        usageOut = box
                    ) { partial ->
                        val (body, _) = AgentPrompt.splitCards(partial.content)
                        onProgress(produced + partial.copy(content = cleanContent(body)))
                    }
                } finally {
                    total += box.usage
                }
                if (msg.toolCalls.isEmpty()) {
                    val cost = AiPricing.costYuan(settings.model, settings.isDeepSeek, total, started)
                    val (body, cards) = AgentPrompt.splitCards(msg.content)
                    val final = msg.copy(
                        content = cleanContent(body), cards = cards,
                        // 多轮检索会把每次搜索的结果都带在消息上，展示前按链接/标题去重，最多留 5 条
                        sources = msg.sources
                            .distinctBy { it.url.substringBefore('#') }
                            // 同一个 PDF 常被多个站点索引，标题相同就只留一条；短标题（如栏目名）不参与去重
                            .distinctBy { if (it.title.length >= 12) it.title.lowercase().take(80) else it.url }
                            .take(5),
                        elapsedMs = System.currentTimeMillis() - started, usage = total, costYuan = cost
                    )
                    if (final.content.isBlank()) {
                        throw IllegalStateException(
                            if (final.reasoning.isNotBlank()) "回答在思考阶段被截断，请在设置里调大 Max tokens 后重试" else "AI 返回内容为空"
                        )
                    }
                    produced += final
                    onProgress(produced.toList())
                    answer = ConverseResult(produced.toList(), null, box.truncated, cost)
                } else {
                    if (access == ToolPolicy.Access.UNAVAILABLE) {
                        throw IllegalStateException(
                            "工具调用轮次已超过上限（${ToolPolicy.MAX_ROUNDS} 轮），本轮已停止。请重新提问。"
                        )
                    }
                    produced += msg
                    // 模型可能同时调用了别的工具：先执行其余工具，提问工具留到用户作答后回传
                    val askCall = msg.toolCalls.firstOrNull {
                        it.name == AskQuestions.TOOL_NAME && it.name in allowedNames
                    }
                    val askQuestions = askCall?.let { AskQuestions.parse(it.arguments) }.orEmpty()
                    for (call in msg.toolCalls) {
                        if (askCall != null && call.id == askCall.id && askQuestions.isNotEmpty()) continue
                        val pending = AiMessage(
                            role = "tool", content = "", toolCallId = call.id, toolName = call.name,
                            toolQuery = describeCall(call)
                        )
                        onProgress(produced + pending)
                        val decision = ToolPolicy.decide(
                            access = access,
                            name = call.name,
                            allowed = allowedNames,
                            localHandles = localTools != null && localTools.handles(purpose, call.name)
                        )
                        // 参数不是合法 JSON 时不要带默认值执行，回一条错误让模型重新给参数
                        val argsInvalid = call.arguments.isNotBlank() &&
                            runCatching { JSONObject(call.arguments) }.isFailure
                        val result = if (argsInvalid) {
                            pending.copy(content = INVALID_ARGS_RESULT)
                        } else when (decision) {
                            ToolPolicy.Run.LOCAL -> {
                                val out = runCatching { localTools!!.run(call.name, call.arguments) }
                                    .getOrElse { "$TOOL_FAILED${it.message ?: it.javaClass.simpleName}" }
                                pending.copy(content = out)
                            }
                            ToolPolicy.Run.REMOTE -> runTool(settings, call, pending)
                            ToolPolicy.Run.REFUSE, null ->
                                pending.copy(content = ToolPolicy.unavailableMessage(call.name))
                        }
                        // 未实际执行的调用不计入检索用量
                        if (!argsInvalid && (decision == ToolPolicy.Run.LOCAL || decision == ToolPolicy.Run.REMOTE)) {
                            if (!result.content.startsWith(TOOL_FAILED)) {
                                total += when (call.name) {
                                    "web_search" -> AiUsage(searchCalls = 1)
                                    "fetch_url" -> AiUsage(fetchCalls = 1)
                                    else -> AiUsage.EMPTY
                                }
                            }
                        }
                        produced += result
                        onProgress(produced.toList())
                    }
                    if (askCall != null && askQuestions.isNotEmpty()) {
                        val askCost = AiPricing.costYuan(settings.model, settings.isDeepSeek, total, started)
                        answer = ConverseResult(
                            produced.toList(),
                            AskRequest(askCall.id, askQuestions, history + produced),
                            box.truncated,
                            askCost
                        )
                        break
                    }
                    round++
                }
            }
            ok = true
            answer!!
          }.onFailure { note = if (it is kotlinx.coroutines.CancellationException) "已停止" else (it.message ?: it.javaClass.simpleName) }
        } finally {
            val reported = report(settings, purpose, total, started, ok, note)
            if (!ok && reported != null && reported > 0.0) {
                runCatching { failedConverseSpendListener?.invoke(purpose, reported) }
            }
        }
    }

    /**
     * 设置页模型下拉：GET <baseUrl>/models（OpenAI 兼容），返回去重排序后的模型 id。
     * 不计入用量记录（列模型不消耗 token）。baseUrl 不带 /v1 且 /models 拉不到时，再试一次 /v1/models。
     */
    suspend fun listModels(settings: AiSettings): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(settings.baseUrl.isNotBlank()) { "Base URL 不能为空" }
            BaseUrlPolicy.validate(settings.baseUrl)?.let { throw IllegalArgumentException(it) }
            val base = endpoint(settings, "", root = false).trimEnd('/')
            val candidates = buildList {
                add("$base/models")
                if (!Regex("/v\\d+$").containsMatchIn(base)) add("$base/v1/models")
            }
            var lastError: Throwable? = null
            for (url in candidates) {
                val result = runCatching { fetchModels(url, settings.apiKey) }
                result.onSuccess { if (it.isNotEmpty()) return@runCatching it }
                lastError = result.exceptionOrNull() ?: lastError
            }
            throw lastError ?: IllegalStateException("提供商没有返回模型列表")
        }
    }

    private fun fetchModels(url: String, apiKey: String): List<String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { readBounded(it, MAX_HTTP_BODY_CHARS) }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code：${extractError(body)}")
            val data = JSONObject(body).optJSONArray("data") ?: throw IllegalStateException("返回里没有 data 字段")
            return (0 until data.length())
                .mapNotNull { data.optJSONObject(it)?.optStringOrNull("id")?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()
                .sorted()
        } finally {
            conn.disconnect()
        }
    }

    /** 设置页「测试连接」：只发一条极短消息，确认地址 / Key / 模型可用。 */
    suspend fun test(settings: AiSettings): Result<String> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        var usage = AiUsage(requests = 1)
        runCatching {
            val payload = basePayload(settings.copy(thinking = AiSettings.THINKING_OFF, temperature = 0.0), 16).apply {
                put("stream", false)
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "这是一次连通性测试，请只回复：OK")))
            }
            val body = post(settings, "/chat/completions", payload, readTimeoutMs = 30_000)
            usage = parseUsage(JSONObject(body).optJSONObject("usage"))
            val message = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val out = message?.optStringOrNull("content").orEmpty().ifBlank { message?.optStringOrNull("reasoning_content").orEmpty() }
            buildString {
                append(out.trim().ifBlank { "（空回复）" })
                if (settings.supportsVision) append(" · 支持看图识别")
                if (settings.canUseWebSearch) append(" · 支持联网检索")
            }
        }.also { r -> report(settings, AiPurpose.TEST, usage, started, r.isSuccess, r.exceptionOrNull()?.message.orEmpty()) }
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
        timeoutMs: Int,
        purpose: String,
        thinking: String = AiSettings.THINKING_OFF
    ): Result<String> = recognize(settings, listOf(bitmap), systemPrompt, userText, timeoutMs, purpose, thinking)

    /**
     * 多图版本：一次请求可携带多张照片（同一件东西的不同角度/面），
     * 由模型合并成一份结果。其余行为与单图一致。
     */
    suspend fun recognize(
        settings: AiSettings,
        bitmaps: List<Bitmap>,
        systemPrompt: String,
        userText: String,
        timeoutMs: Int,
        purpose: String,
        thinking: String = AiSettings.THINKING_OFF
    ): Result<String> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        var usage = AiUsage(requests = 1)
        runCatching {
            require(bitmaps.isNotEmpty()) { "没有可识别的图片" }
            val images = bitmaps.map { encodeBitmap(it, RECOGNIZE_IMAGE_SIDE) }
            // 系统提示词放最前且不变，多次识别可以命中前缀缓存；图片和变化的文字放在 user 消息里
            val payload = basePayload(settings.copy(thinking = thinking, temperature = 0.0), 4000).apply {
                put("stream", false)
                put("response_format", JSONObject().put("type", "json_object"))
                put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", JSONArray().apply {
                        images.forEach { put(imagePart(it)) }
                        put(JSONObject().put("type", "text").put("text", userText))
                    })))
            }
            val body = post(settings, "/chat/completions", payload, readTimeoutMs = timeoutMs, connectTimeoutMs = minOf(timeoutMs, 8_000))
            usage = parseUsage(JSONObject(body).optJSONObject("usage"))
            val content = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optStringOrNull("content").orEmpty()
            if (content.isBlank()) throw IllegalStateException("AI 识别返回为空")
            content
        }.also { r -> report(settings, purpose, usage, started, r.isSuccess, r.exceptionOrNull()?.message.orEmpty()) }
    }

    // ---------------------------------------------------------------- 纯文本（非流式）

    /**
     * 一次非流式文本请求，返回模型正文。用于餐食点评这类「输入已是结构化数据、只要一段话」的场景：
     * 不需要图片、不需要 JSON、不需要工具循环。
     */
    suspend fun completeText(
        settings: AiSettings,
        systemPrompt: String,
        userText: String,
        maxTokens: Int,
        timeoutMs: Int,
        purpose: String,
        thinking: String = AiSettings.THINKING_OFF
    ): Result<String> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        var usage = AiUsage(requests = 1)
        runCatching {
            val payload = basePayload(settings.copy(thinking = thinking), maxTokens).apply {
                put("stream", false)
                put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userText)))
            }
            val job = currentCoroutineContext()[Job]
            val body = post(
                settings,
                "/chat/completions",
                payload,
                readTimeoutMs = timeoutMs,
                connectTimeoutMs = minOf(timeoutMs, 8_000),
                onConnection = { conn ->
                    // 阻塞读不响应协程取消：调用方取消时主动断开，避免白等到超时还照常计费
                    job?.invokeOnCompletion { runCatching { conn.disconnect() } }
                }
            )
            usage = parseUsage(JSONObject(body).optJSONObject("usage"))
            val message = JSONObject(body).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            val content = message?.optStringOrNull("content").orEmpty().trim()
            if (content.isBlank()) throw IllegalStateException("AI 返回为空")
            content
        }.also { r -> report(settings, purpose, usage, started, r.isSuccess, r.exceptionOrNull()?.message.orEmpty()) }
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

    private suspend fun streamChat(
        settings: AiSettings,
        messages: List<AiMessage>,
        tools: JSONArray?,
        toolChoiceNone: Boolean,
        usageOut: UsageBox,
        onPartial: (AiMessage) -> Unit
    ): AiMessage {
        val imageCache = HashMap<String, String?>()
        val payload = basePayload(settings, settings.maxTokens).apply {
            put("stream", true)
            put("stream_options", JSONObject().put("include_usage", true))
            put("messages", JSONArray().apply {
                messages.forEach { put(toJson(settings, it, imageCache)) }
            })
            if (tools != null) {
                put("tools", tools)
                if (toolChoiceNone) put("tool_choice", "none")
            }
        }
        val conn = open(settings, "/chat/completions", readTimeoutMs = 120_000, connectTimeoutMs = 15_000)
        // 停止生成时协程被取消，但阻塞在 readLine() 上不会自己返回；取消时断开连接，
        // 让读操作立即失败，服务端也能停止计费。
        val onCancel = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
            ?.invokeOnCompletion { conn.disconnect() }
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
                usageOut.usage = parseUsage(obj.optJSONObject("usage"))
                val m = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                    ?: throw IllegalStateException(obj.optJSONObject("error")?.optString("message") ?: "AI 返回中没有 choices")
                if (obj.optJSONArray("choices")?.optJSONObject(0)?.optString("finish_reason") == "length") {
                    usageOut.truncated = true
                }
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
            var sawDone = false
            var finishReason = ""
            reader.use { r ->
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val line = try {
                        r.readLine()
                    } catch (e: java.io.IOException) {
                        // 取消时由上面的回调断开连接，读操作抛 IOException：这里按取消处理，不当作网络错误
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        throw e
                    } ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.substring(5).trim()
                    if (data == "[DONE]") { sawDone = true; break }
                    if (data.isEmpty()) continue
                    val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                    obj.optJSONObject("error")?.let { throw IllegalStateException(it.optString("message", "AI 返回错误")) }
                    // include_usage：最后一个分片带 usage，choices 为空
                    obj.optJSONObject("usage")?.let { usageOut.usage = parseUsage(it) }
                    val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                    choice.optStringOrNull("finish_reason")?.let { finishReason = it }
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
            // finish_reason=length 或没有结束标记：这条回答不完整，交给界面提示
            if (StreamGuard.isTruncated(finishReason, sawDone)) usageOut.truncated = true
            return snapshot().also(onPartial)
        } finally {
            // 流正常结束时也要解绑，否则每次请求都会在 Job 上留下一个回调
            onCancel?.dispose()
            conn.disconnect()
        }
    }

    private fun toJson(settings: AiSettings, m: AiMessage, imageCache: HashMap<String, String?>): JSONObject {
        val o = JSONObject().put("role", m.role)
        when (m.role) {
            "user" -> {
                val img = ImagePaths.primary(m.imagePath)?.takeIf { settings.supportsVision }?.let { path ->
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
            .put("description", "联网搜索，用于核实或引用权威资料：食品安全国家标准原文、国家卫健委/国家食品安全风险评估中心公告、WHO、JECFA、EFSA、中国营养学会指南、《柳叶刀》（thelancet.com）等同行评议研究。返回标题、链接、发布日期、权威度(0-4，≥3 为高权威)和摘要。支持 site:、after: 等搜索语法。")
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

    private fun mealToolQuery(args: JSONObject?, verb: String): String {
        if (args == null) return verb
        val from = args.optString("from").trim()
        val to = args.optString("to").trim()
        if (from.isNotEmpty() || to.isNotEmpty()) return "$verb $from～$to".trim()
        val date = args.optString("date").trim()
        if (date.isNotEmpty()) return "$verb $date"
        if (args.has("days")) return "$verb 近${args.optInt("days")}天"
        return "$verb 今天"
    }

    private fun describeCall(call: AiToolCall): String {
        val args = runCatching { JSONObject(call.arguments) }.getOrNull()
        return when (call.name) {
            "web_search" -> args?.optString("query").orEmpty()
            "fetch_url" -> args?.optString("url").orEmpty()
            "list_scans" -> "查看扫描记录"
            "get_scan" -> "读取记录 #" + (args?.optString("id").orEmpty())
            "list_meals" -> mealToolQuery(args, "查看餐食")
            "get_day_diet" -> mealToolQuery(args, "查看膳食结构")
            "lookup_additive" -> "查添加剂库：" + args?.optString("name").orEmpty()
            "lookup_advisor_knowledge" -> "查顾问知识库：" + args?.optString("query").orEmpty()
            "lookup_standard" -> "查食品标准：" + args?.optString("query").orEmpty()
            "nutrient_reference" -> "查营养素参考值：" + args?.optString("name").orEmpty()
            "ask_user_question" -> "向你确认情况"
            "save_memory" -> "记住：" + args?.optString("content").orEmpty()
            "list_memories" -> "查看我的记忆"
            else -> call.name
        }
    }

    private suspend fun runTool(settings: AiSettings, call: AiToolCall, pending: AiMessage): AiMessage {
        val args = runCatching { JSONObject(call.arguments) }.getOrNull()
        return try {
            when (call.name) {
                "web_search" -> {
                    val q = args?.optString("query").orEmpty().trim().take(128)
                    require(q.isNotEmpty()) { "query 为空" }
                    val body = postWithRetry(settings, "/v1/tools/search", JSONObject().put("query", q).put("count", SEARCH_COUNT))
                    val results = JSONObject(body).optJSONArray("results") ?: JSONArray()
                    val parsed = mutableListOf<AiSource>()
                    val summaries = mutableMapOf<String, String>()
                    for (i in 0 until results.length()) {
                        val r = results.getJSONObject(i)
                        // 搜索接口的 title/snippet 常带 <em> 高亮与 HTML 实体，落在界面上很脏，统一清掉
                        val title = ToolText.cleanText(r.optString("title")).take(120)
                        val url = r.optString("url").trim()
                        if (!ToolText.isUsableUrl(url) || title.isBlank()) continue
                        val src = AiSource(
                            title = title,
                            url = url,
                            site = ToolText.cleanSite(r.optStringOrNull("site_name").orEmpty()),
                            date = r.optStringOrNull("date")?.take(10).orEmpty(),
                            authority = r.optInt("authority", -1)
                        )
                        parsed += src
                        summaries[url] = ToolText.clipWithNotice(
                            ToolText.cleanText(r.optString("summary").ifBlank { r.optString("snippet") }),
                            SUMMARY_CHARS
                        )
                    }
                    // 只把可信度够、链接可用、站点不重复的结果展示给用户（低质结果点开常是 404 或跳转页）
                    val sources = parsed
                        .filter { it.authority >= 2 }
                        .map { it.copy(title = ToolText.displayTitle(it.title, it.site.ifBlank { it.url.substringAfter("//").substringBefore('/') })) }
                        .filter { it.title.isNotBlank() }
                        .distinctBy { it.url.substringBefore('#') }
                        .distinctBy { it.site.ifBlank { it.url.substringBefore('/').substringAfter("//") } }
                        .take(4)
                    val forModel = JSONArray()
                    for (src in sources) {
                        forModel.put(JSONObject()
                            .put("title", src.title).put("url", src.url).put("site", src.site)
                            .put("date", src.date).put("authority", src.authority)
                            .put("summary", summaries[src.url].orEmpty()))
                    }
                    pending.copy(
                        content = if (forModel.length() == 0) {
                            "没有可用的搜索结果。"
                        } else {
                            ToolText.clipWithNotice(forModel.toString(), TOOL_RESULT_CHARS)
                        },
                        sources = sources
                    )
                }
                "fetch_url" -> {
                    val url = args?.optString("url").orEmpty().trim()
                    UrlPolicy.validate(url)?.let { throw IllegalArgumentException(it) }
                    val obj = JSONObject(postWithRetry(settings, "/v1/tools/fetch", JSONObject().put("url", url)))
                    val title = ToolText.cleanText(obj.optString("title")).take(120)
                    pending.copy(
                        content = ToolText.clipWithNotice("# $title\n" + obj.optString("content"), FETCH_RESULT_CHARS),
                        sources = listOf(AiSource(title = title.ifBlank { url }, url = url))
                    )
                }
                else -> pending.copy(content = "未知工具：${call.name}")
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            pending.copy(content = TOOL_FAILED + "：${e.message ?: e.javaClass.simpleName}。请不要依赖这次结果。")
        }
    }


    private suspend fun postWithRetry(settings: AiSettings, path: String, body: JSONObject): String {
        var last: Exception? = null
        repeat(3) { attempt ->
            try {
                return post(settings, path, body, readTimeoutMs = 30_000, root = true)
            } catch (e: RetryableException) {
                last = e
                // 用 delay 而不是 Thread.sleep：停止生成时能立刻中断退避等待
                kotlinx.coroutines.delay(600L * (attempt + 1))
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
        BaseUrlPolicy.validate(settings.baseUrl)?.let { throw IllegalArgumentException(it) }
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
        root: Boolean = false,
        /** 拿到连接后的回调，用于注册「协程取消时断开连接」，否则阻塞读会跑完整个超时。 */
        onConnection: ((HttpURLConnection) -> Unit)? = null
    ): String {
        val conn = open(settings, path, readTimeoutMs, connectTimeoutMs, root)
        onConnection?.invoke(conn)
        try {
            conn.setRequestProperty("Accept", "application/json")
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { readBounded(it, MAX_HTTP_BODY_CHARS) }.orEmpty()
            if (code == 408 || code == 429 || code >= 500) throw RetryableException("HTTP $code：${extractError(body)}")
            if (code !in 200..299) throw IllegalStateException("HTTP $code：${extractError(body)}")
            if (body.isBlank()) throw IllegalStateException("AI 返回为空")
            return body
        } finally {
            conn.disconnect()
        }
    }

    /** 限制单次响应体大小，避免异常大的响应把整段内容读进内存。超过上限视为请求失败。 */
    private fun readBounded(reader: java.io.Reader, limit: Int): String {
        val sb = StringBuilder(minOf(limit, 16_384))
        val buf = CharArray(8_192)
        while (true) {
            val n = reader.read(buf)
            if (n < 0) break
            if (sb.length + n > limit) throw IllegalStateException("AI 响应过大（超过 ${limit / 1024} KB）")
            sb.append(buf, 0, n)
        }
        return sb.toString()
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

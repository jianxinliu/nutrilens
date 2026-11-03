package com.nutrilens.app.ai

/**
 * 模型向用户发起的结构化提问（单选 / 多选 / 滑块）。
 *
 * 目的是少用一段文字反问，改用可点的组件收集信息，答案再作为工具结果回传给模型。
 */
data class AskQuestion(
    val id: String,
    val title: String,
    /** single = 单选；multi = 多选；scale = 滑块；text = 自由填写 */
    val type: String,
    val options: List<String> = emptyList(),
    val min: Int = 1,
    val max: Int = 10,
    val step: Int = 1,
    val unit: String = "",
    val hint: String = "",
    /** 重要问题：用户跳过后，后续每次回答都要提醒，直到回答或提醒满 5 次。 */
    val important: Boolean = false
)

/** 一次提问请求：toolCallId 用于把答案作为工具结果回传；replay 是提交后继续对话所需的历史。 */
data class AskRequest(
    val toolCallId: String,
    val questions: List<AskQuestion>,
    val replay: List<AiMessage>
)

object AskQuestions {

    const val TOOL_NAME = "ask_user_question"

    /** 将字符串转成 JSON 字面量，供工具结果和其它模块复用。 */
    internal fun quoteJsonString(value: String): String = quote(value)

    /** 给模型看的工具定义（JSON 文本，直接放进 tools 数组）。 */
    val SPEC: String = """
    {
      "type": "function",
      "function": {
        "name": "ask_user_question",
        "description": "向用户提出 1-3 个结构化问题。能枚举的用单选/多选/滑块（用户在界面上点选）；开放性的（口味偏好、忌口的具体食物、常吃的菜、作息等）用 text 让用户自己写，不要硬凑选项。需要了解用户情况才能给出准确建议时使用。",
        "parameters": {
          "type": "object",
          "properties": {
            "questions": {
              "type": "array",
              "minItems": 1,
              "maxItems": 3,
              "items": {
                "type": "object",
                "properties": {
                  "id": {"type": "string", "description": "英文短 id，如 age, goal"},
                  "title": {"type": "string", "description": "问题，12 字以内"},
                  "type": {"type": "string", "enum": ["single", "multi", "scale", "text"]},
                  "options": {"type": "array", "items": {"type": "string"}, "description": "single/multi 的选项，2-6 个，每个 8 字以内；text 类型留空"},
                  "min": {"type": "integer", "description": "scale 最小值，默认 1"},
                  "max": {"type": "integer", "description": "scale 最大值，默认 10"},
                  "step": {"type": "integer", "description": "scale 步长，默认 1"},
                  "unit": {"type": "string", "description": "scale 单位，如 次/天、碗"},
                  "hint": {"type": "string", "description": "补充说明，20 字以内"},
                  "important": {"type": "boolean", "description": "是否关键信息（年龄/性别/过敏/疾病等）。为 true 时用户跳过会被多次提醒"}
                },
                "required": ["id", "title", "type"]
              }
            }
          },
          "required": ["questions"]
        }
      }
    }
    """.trimIndent()

    /** 解析模型给的参数；格式有问题时返回空列表，让上层退化成普通文本回复。 */
    fun parse(argsJson: String): List<AskQuestion> {
        val root = runCatching { MiniJson.parse(argsJson) }.getOrNull() as? Map<*, *> ?: return emptyList()
        val arr = root["questions"] as? List<*> ?: return emptyList()
        val out = ArrayList<AskQuestion>()
        for (item in arr.take(3)) {
            val o = item as? Map<*, *> ?: continue
            val title = (o["title"] as? String)?.trim().orEmpty()
            if (title.isBlank()) continue
            val rawType = (o["type"] as? String) ?: "single"
            val type = if (rawType in setOf("single", "multi", "scale", "text")) rawType else "single"
            val options = (o["options"] as? List<*>).orEmpty()
                .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
                .take(6)
            if (type == "single" || type == "multi") { if (options.isEmpty()) continue }
            val min = (o["min"] as? Number)?.toInt() ?: 1
            val max = ((o["max"] as? Number)?.toInt() ?: 10).coerceAtLeast(min + 1)
            out.add(
                AskQuestion(
                    id = (o["id"] as? String)?.takeIf { it.isNotBlank() } ?: "q${out.size}",
                    title = title.take(24),
                    type = type,
                    options = options,
                    min = min,
                    max = max,
                    step = ((o["step"] as? Number)?.toInt() ?: 1).coerceAtLeast(1),
                    unit = (o["unit"] as? String).orEmpty(),
                    hint = (o["hint"] as? String).orEmpty(),
                    important = (o["important"] as? Boolean) ?: (o["important"] as? String)?.equals("true", true) ?: false
                )
            )
        }
        return out
    }

    /** 把用户的选择整理成模型易读的工具结果。 */
    fun answerJson(questions: List<AskQuestion>, answers: Map<String, String>): String {
        val parts = ArrayList<String>()
        for (q in questions) {
            val v = answers[q.id]?.trim().orEmpty()
            if (v.isBlank()) continue
            val shown = if (q.type == "scale" && q.unit.isNotBlank()) "$v ${q.unit}" else v
            parts.add("""{"question":${quote(q.title)},"answer":${quote(shown)}}""")
        }
        if (parts.isEmpty()) return "用户跳过了这次提问，没有回答。请直接按已有信息给出建议，不要重复追问。"
        return """{"answers":[${parts.joinToString(",")}]}"""
    }

    /** 工具结果的文字形态：一问一答，模型读到和不读 UI 组件完全一样。 */
    fun answerText(questions: List<AskQuestion>, answers: Map<String, String>): String {
        val lines = questions.mapNotNull { q ->
            val v = answers[q.id]?.trim().orEmpty()
            if (v.isBlank()) null else "问：${q.title}\n答：" + if (q.type == "scale" && q.unit.isNotBlank()) "$v ${q.unit}" else v
        }
        if (lines.isEmpty()) return "用户没有回答这个提问，请按已有信息继续，不要重复追问。"
        return lines.joinToString("\n")
    }

    /** 用户直接打字作答时，把这句话作为整组问题的回答。 */
    fun freeAnswerText(questions: List<AskQuestion>, text: String): String =
        "问：" + questions.joinToString("；") { it.title } + "\n答：" + text.trim()

    /** 会话里展示的记录：一行一个问题，便于快速扫读。 */
    fun summary(questions: List<AskQuestion>, answers: Map<String, String>): String {
        if (questions.isEmpty()) return "问答：已跳过"
        val lines = questions.map { q ->
            val v = answers[q.id]?.trim().orEmpty()
            q.title + " = " + if (v.isBlank()) "未答" else v
        }
        return "问答：\n" + lines.joinToString("\n")
    }

    /** 用户直接打字作答时的记录摘要，同样一行一个问题。 */
    fun typedSummary(questions: List<AskQuestion>, text: String): String {
        val t = text.trim().take(24)
        if (questions.size <= 1) return "问答：\n" + (questions.firstOrNull()?.title ?: "提问") + " = " + t
        return "问答：\n" + questions.joinToString("\n") { it.title + " = " + t }
    }

    private fun quote(s: String): String = buildString {
        append('"')
        for (c in s) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}

/** 极简 JSON 解析：只支持对象/数组/字符串/数字/布尔/null，够解析模型参数即可（避免测试依赖 org.json）。 */
internal object MiniJson {

    fun parse(text: String): Any? {
        val p = P(text.trim())
        val v = p.value()
        p.skipWs()
        require(p.i >= p.s.length) { "JSON 尾部有多余内容" }
        return v
    }

    private class P(val s: String) {
        var i = 0
        fun skipWs() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            skipWs()
            if (i >= s.length) throw IllegalArgumentException("JSON 意外结束")
            return when (s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> num()
            }
        }
        private fun <T> lit(word: String, v: T): T {
            require(s.startsWith(word, i)) { "非法字面量" }
            i += word.length
            return v
        }
        private fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            i++ // {
            skipWs()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                skipWs()
                val k = str()
                skipWs()
                require(i < s.length && s[i] == ':') { "缺少冒号" }
                i++
                m[k] = value()
                skipWs()
                if (i < s.length && s[i] == ',') { i++; continue }
                require(i < s.length && s[i] == '}') { "对象未闭合" }
                i++
                return m
            }
        }
        private fun arr(): List<Any?> {
            val l = ArrayList<Any?>()
            i++ // [
            skipWs()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                l.add(value())
                skipWs()
                if (i < s.length && s[i] == ',') { i++; continue }
                require(i < s.length && s[i] == ']') { "数组未闭合" }
                i++
                return l
            }
        }
        private fun str(): String {
            require(i < s.length && s[i] == '"') { "应为字符串" }
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        require(i < s.length) { "转义不完整" }
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                require(i + 4 <= s.length) { "\\u 不完整" }
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalArgumentException("非法转义 \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("字符串未闭合")
        }
        private fun num(): Number {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "-+.eE")) i++
            val t = s.substring(start, i)
            require(t.isNotEmpty()) { "非法字符 ${s.getOrNull(start)}" }
            return t.toDoubleOrNull()?.let { if (it == it.toLong().toDouble()) it.toLong() else it }
                ?: throw IllegalArgumentException("非法数字 $t")
        }
    }
}

package com.nutrilens.app.ai

/**
 * 搜索结果/抓取页面的文本清洗、标题整理与链接校验。
 * 单独成对象是为了能在纯 JVM 单测里直接测，不依赖 Android 运行时。
 */
object ToolText {

    private val SCRIPT = Regex("(?is)<(script|style)[^>]*>.*?</(script|style)>")
    private val BLOCK_TAG = Regex("(?i)</?(br|p|div|li|tr|td|th|h[1-6]|table)\\s*/?>")
    private val ANY_TAG = Regex("(?s)<[^>]+>")
    private val CONTROL = Regex("[\\u0000-\\u001f]+")
    private val SPACES = Regex("\\s+")

    private val NAMED_ENTITIES = mapOf(
        "&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"",
        "&#39;" to "'", "&apos;" to "'", "&nbsp;" to " ", "&mdash;" to "—",
        "&ndash;" to "–", "&hellip;" to "…", "&middot;" to "·"
    )
    private val DEC_ENTITY = Regex("&#(\\d{1,5});")
    private val HEX_ENTITY = Regex("&#x([0-9a-fA-F]{1,4});")

    /**
     * 把超长工具结果截到 [maxChars]，并追加显式截断说明，避免模型误以为看到了全文。
     * 未超长时原样返回。截断说明本身不计入 [maxChars]，宁可略超也不静默裁切。
     */
    fun clipWithNotice(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        return text.take(maxChars).trimEnd() +
            "\n（已截断，共 ${text.length} 字，当前展示前 $maxChars 字；可要求读取更多或指定范围）"
    }

    /** 去掉搜索/抓取结果里夹带的 HTML 标签与常见实体，避免把 <em>、<table> 之类原样显示到界面。 */
    fun cleanText(raw: String): String {
        if (raw.isBlank()) return ""
        var t = raw.replace(SCRIPT, " ").replace(BLOCK_TAG, " ").replace(ANY_TAG, "")
        for ((k, v) in NAMED_ENTITIES) t = t.replace(k, v, ignoreCase = true)
        t = DEC_ENTITY.replace(t) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0xFFFF) code.toChar().toString() else " "
        }
        t = HEX_ENTITY.replace(t) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0xFFFF) code.toChar().toString() else " "
        }
        return t.replace(CONTROL, " ").replace(SPACES, " ").trim()
    }

    private val SITE_TAIL = Regex("\\s*[|｜].*$")

    /** 站名常带「| (.gov)」这类尾巴或重复括号，清掉后更好读。 */
    fun cleanSite(raw: String): String =
        cleanText(raw).replace(SITE_TAIL, "").trim().take(60)

    /** 链接必须是可直接打开的绝对 http(s) 地址，否则点开只会是错误页。 */
    fun isUsableUrl(raw: String): Boolean {
        val u = raw.trim()
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return false
        val host = u.removePrefix("https://").removePrefix("http://").substringBefore('/')
        return host.contains('.') && !host.contains(' ') && host.length <= 253
    }

    private val LATEX_PAREN = Regex("\\\\\\([^)]*\\\\\\)")
    private val LATEX_BRACKET = Regex("\\\\\\[[^\\]]*\\\\\\]")
    private val LATEX_TEXT = Regex("\\\\text\\{([^}]*)\\}")
    private val LATEX_CMD = Regex("\\\\[a-zA-Z]+")
    private val MATH_CHARS = Regex("[{}^_$]+")
    private val LEAD_NUMBER = Regex("^\\s*\\d+[.、)]\\s*")
    private val DATE_ONLY = Regex("(?i)^\\d{1,2}\\s+[a-z]{3,9}\\s+\\d{4}$")
    private val NUMBER_ONLY = Regex("^[\\d\\s.,%-]+$")
    private val HOST_LIKE = Regex("(?i)^(https?://)?([a-z0-9-]+\\.)+[a-z]{2,}(/.*)?$")
    private val ALL_CAPS_WORDS = Regex("^[A-Z0-9 &|·.,'’()\\-–]+$")

    /**
     * PDF/网页抓来的标题常是日期、编号行或 LaTeX 残片，换成能读的展示标题；实在没有可读内容就用站点名。
     * 参考资料是给用户点开看的，宁可只显示站点名，也不要显示 "26 November 2026" 这类噪声。
     */
    fun displayTitle(rawTitle: String, site: String): String {
        var t = cleanText(rawTitle)
            .replace(LATEX_PAREN, " ")
            .replace(LATEX_BRACKET, " ")
            .replace(LATEX_TEXT, "$1")
            .replace(LATEX_CMD, " ")
            .replace(MATH_CHARS, " ")
            .replace(LEAD_NUMBER, "")
        t = t.replace(SPACES, " ").trim()
        val useless = t.length < 6 ||
            DATE_ONLY.matches(t) ||
            HOST_LIKE.matches(t) ||
            (ALL_CAPS_WORDS.matches(t) && t.length <= 24) ||
            NUMBER_ONLY.matches(t) ||
            t.startsWith("–") || t.startsWith("-") ||
            t.contains("Working Group Members", ignoreCase = true) ||
            t.contains("Declarations of Interest", ignoreCase = true)
        if (useless) return site.trim()
        return if (t.length > 90) t.take(88).trimEnd() + "…" else t
    }
}

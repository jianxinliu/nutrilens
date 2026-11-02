package com.nutrilens.engine

/** 配料表中的一个条目（可能是单一配料，也可能是“食品添加剂（…）”这种组合）。 */
data class IngredientItem(
    val text: String,
    val additives: List<Additive>
)

/** 配料表识别与添加剂匹配结果。 */
data class IngredientAnalysis(
    val ok: Boolean,
    val rawText: String,
    val block: String,
    val items: List<IngredientItem>,
    val additives: List<Additive>,
    val notes: List<String>,
    val verdictLevel: String,
    val verdictTitle: String,
    val verdictSummary: String,
    /** 配料本身的判断：糖/油/盐排位、反式脂肪风险、甜味剂、致敏物质等。 */
    val insights: IngredientInsights = IngredientInsights.EMPTY
)

/**
 * 配料表解析：
 * - 从 OCR 文本中找到“配料/配料表/原料/成分”段落；
 * - 按顶层顿号/逗号/分号拆分（保留括号内的组合，如“食品添加剂（苯甲酸钠、山梨酸钾）”）；
 * - 用 AdditiveLibrary 做长名优先匹配；
 * - 输出科学、克制的提示：只说明“识别到什么、常见于什么食品、需要留意什么”，
 *   不根据配料表推断“有毒/致癌/不能吃”。
 */
object IngredientParser {

    private val HEADER = Regex("^(配料表|配料|原料表|原料|成分|配料及成分)\\s*[:：]?\\s*")
    private val STOP = Regex("^(营养成分表|营养成分|净含量|规格|保质期|生产日期|贮存条件|储存条件|贮存方法|食用方法|产品标准|执行标准|生产商|制造商|地址|电话|服务热线|过敏原|温馨提示|注意事项)")

    fun parse(rawText: String): IngredientAnalysis {
        val block = extractBlock(rawText)
        val tokens = splitTopLevel(block)
            .map { cleanToken(it) }
            .filter { it.isNotBlank() && !isStopToken(it) }

        val items = ArrayList<IngredientItem>()
        val additives = LinkedHashSet<Additive>()
        for (t in tokens) {
            // 单独一行“食品添加剂”不是具体配料，但保留为条目也无害；这里跳过纯标题。
            if (t == "食品添加剂" || t == "添加剂") continue
            val matched = AdditiveLibrary.findAllIn(t)
            items.add(IngredientItem(t, matched))
            additives.addAll(matched)
        }

        val notes = ArrayList<String>()
        for (ad in additives) {
            if (ad.risk != AdditiveRisk.LOW) {
                val who = if (ad.sensitiveGroups.isNotEmpty()) "（${ad.sensitiveGroups.joinToString("、")}）" else ""
                notes.add("${ad.name}${who}：${ad.safetyNote}")
            }
        }

        val caution = additives.filter { it.risk == AdditiveRisk.CAUTION }
        val note = additives.filter { it.risk == AdditiveRisk.NOTE }
        val level: String
        val title: String
        val summary: String
        when {
            caution.isNotEmpty() -> {
                level = "caution"
                title = "有需要特别留意的添加剂"
                summary = "共识别到 ${additives.size} 种食品添加剂，其中 ${caution.joinToString("、") { it.name }} 需要结合个人情况留意。" +
                    "这不等于产品有害：合规使用要同时看使用范围、实际添加量和个人敏感情况。"
            }
            note.isNotEmpty() -> {
                level = "note"
                title = "有需要了解的添加剂"
                summary = "共识别到 ${additives.size} 种食品添加剂，其中 ${note.joinToString("、") { it.name }} 有一些需要了解的信息。" +
                    "是否适合你，取决于实际摄入量和个人情况；按 GB 2760 合规使用的产品通常风险较低。"
            }
            additives.isNotEmpty() -> {
                level = "low"
                title = "识别到常见食品添加剂"
                summary = "共识别到 ${additives.size} 种常见食品添加剂。它们都在 GB 2760 的使用范围内管理；" +
                    "但“合规”不等于“无限量安全”，日常仍应注意整体饮食结构和摄入量。"
            }
            else -> {
                level = "unknown"
                title = "未识别到本库收录的食品添加剂"
                summary = "可能是产品确实未添加，也可能是 OCR 未识别完整，或该添加剂尚未收录。请以包装上的配料表原文为准。"
            }
        }

        return IngredientAnalysis(
            ok = items.isNotEmpty(),
            rawText = rawText,
            block = block,
            items = items,
            additives = additives.toList(),
            notes = notes,
            verdictLevel = level,
            verdictTitle = title,
            verdictSummary = summary,
            insights = IngredientJudge.judge(items, additives.toList())
        )
    }

    /** 用于 OCR 候选排序：配料条目越多、命中添加剂越多，越可能是正确转写。 */
    fun quickScore(text: String): Int {
        if (text.isBlank()) return 0
        val block = extractBlock(text)
        val tokens = splitTopLevel(block).map { cleanToken(it) }.filter { it.isNotBlank() && !isStopToken(it) }
        if (tokens.isEmpty()) return 0
        // 找到「配料」标题是最强的信号：有标题的候选总是优先于没有标题的
        val header = hasHeader(text)
        var score = tokens.count { it.length >= 2 }.coerceAtMost(if (header) 12 else 3)
        score += AdditiveLibrary.findAllIn(block).size * 2
        if (header) score += 20
        return score
    }

    /** 带冒号的「配料：」可以出现在行中间（多栏包装 OCR 后会和其它栏拼在同一行）。 */
    private val HEADER_COLON = Regex("(配\\s*料\\s*表|配\\s*料|原\\s*料\\s*表|原\\s*料|配料及成分|(?<!营养)成\\s*分)\\s*[:：]\\s*")
    /** OCR 漏掉冒号时（如「配料姜黄…」），只认行首。 */
    private val HEADER_LINE_START = Regex("^(配\\s*料\\s*表|配\\s*料|原\\s*料\\s*表|原\\s*料)\\s*")
    /** 配料段之后常见的其它栏目，出现在行内任意位置都截断。 */
    private val STOP_ANY = Regex("(营养成分表|营养成分|净含量|规格[:：]|保质期|生产日期|贮存|储存|食用方法|产品标准|执行标准|生产商|制造商|生产许可|地址[:：]|电话[:：]|服务热线|产品名称|产品类型|产地[:：]|温馨提示|注意事项|致敏物质|过敏原|原产国|原产地)")
    /** 营养成分表数据行（多栏 OCR 会把它们拼到配料后面）。 */
    private val NUTRITION_ROW = Regex("^(项目|能量|蛋白质|脂肪|碳水化合物|钠|NRV)")

    private val SPLIT_TAIL = Regex("^料\\s*表?\\s*[:：]\\s*")
    private const val MAX_HEADERLESS_LINES = 6

    /** 是否找到了「配料」类标题（OCR 候选排序用）。 */
    fun hasHeader(text: String): Boolean {
        val lines = text.lines().map { it.trim() }
        return lines.any { HEADER_COLON.containsMatchIn(it) || HEADER_LINE_START.containsMatchIn(it) } ||
            splitHeaderLine(lines) >= 0
    }

    private val LONE_HEAD = Regex("^[配原]$")

    /** 返回「料：…」所在行号（其上一行或下一行是单独的「配」/「原」），没有则 -1。 */
    private fun splitHeaderLine(lines: List<String>): Int = lines.indices.firstOrNull { i ->
        SPLIT_TAIL.containsMatchIn(lines[i]) &&
            (LONE_HEAD.matches(lines.getOrNull(i - 1) ?: "") || LONE_HEAD.matches(lines.getOrNull(i + 1) ?: ""))
    } ?: -1

    private fun cutAtStop(s: String): Pair<String, Boolean> {
        val m = STOP_ANY.find(s) ?: return Pair(s, false)
        return Pair(s.substring(0, m.range.first), true)
    }

    private fun extractBlock(raw: String): String {
        if (raw.isBlank()) return ""
        val normalized = raw.replace('\u00A0', ' ').replace("\r", "")
        val lines = normalized.lines().map { it.trim() }
        // 优先找带冒号的「配料：」，避免把「营养成分表」「配料只有甜菜根」之类误当成配料段起点
        var start = lines.indexOfFirst { HEADER_COLON.containsMatchIn(it) }
        var first: String
        if (start >= 0) {
            val line = lines[start]
            first = line.substring(HEADER_COLON.find(line)!!.range.last + 1)
        } else {
            start = lines.indexOfFirst { HEADER_LINE_START.containsMatchIn(it) }
            if (start < 0) {
                // 拆字：「配」被 OCR 单独识别成一行，和「料：可可豆」相邻（顺序可能颠倒）。
                // 这种情况下相邻行的阅读顺序不可靠，只取这一行。
                val split = splitHeaderLine(lines)
                if (split >= 0) {
                    val l = lines[split]
                    return cutAtStop(l.substring(SPLIT_TAIL.find(l)!!.range.last + 1)).first.trim()
                } else {
                    // 没有「配料」标题：只有短文本（手动粘贴的配料表）才整段当配料，
                    // 整张包装的 OCR 文本不能这么做，否则产品名、地址都会变成「配料」
                    val nonBlank = lines.count { it.isNotBlank() }
                    return if (nonBlank <= MAX_HEADERLESS_LINES && !STOP_ANY.containsMatchIn(normalized)) normalized.trim() else ""
                }
            } else {
                first = lines[start].replaceFirst(HEADER_LINE_START, "")
            }
        }
        val parts = ArrayList<String>()
        val (head, stopped) = cutAtStop(first)
        if (head.isNotBlank()) parts.add(head.trim())
        if (!stopped && !endsSentence(head)) {
            for (i in start + 1 until lines.size) {
                val line = lines[i]
                if (line.isBlank()) continue
                if (NUTRITION_ROW.containsMatchIn(line) || VALUE_ONLY.matches(line)) break
                val (part, hit) = cutAtStop(line)
                if (part.isNotBlank()) parts.add(part.trim())
                // 配料表以「。」结尾，后面是「水果馅：…」「产品中…添加量…」这类说明，不再并入
                if (hit || endsSentence(part)) break
            }
        }
        return joinWrapped(parts)
    }

    /** 只有数值/单位/百分比的行（按列重组时营养表单元格会混进来，如「18%」「1484干焦」）。 */
    private val VALUE_ONLY = Regex("^[<>≤≥]?\\s*\\d+(?:[.,]\\d+)?\\s*(千焦|干焦|kJ|kcal|千卡|克|g|毫克|mg|微克|μg|%)?\\s*(\\d+(?:\\.\\d+)?\\s*%)?$", RegexOption.IGNORE_CASE)

    private fun endsSentence(s: String): Boolean = s.trimEnd().endsWith("。")

    /**
     * 包装上配料表是按栏宽换行的，换行常落在词中间（「特级初 / 榨橄榄油」「碳 / 酸氢钠」）。
     * 只要配料段用了分隔符，换行就不是分隔，把各行直接接上；
     * 一个分隔符都没有的（手工输入、每行一个配料）仍按行拆。
     */
    private fun joinWrapped(parts: List<String>): String {
        if (parts.isEmpty()) return ""
        val hasSep = parts.any { p -> p.any { it in "、,，;；" } }
        return (if (hasSep) parts.joinToString("") else parts.joinToString("\n")).trim()
    }

    /** 只按顶层分隔符拆分，保留括号内的“食品添加剂（A、B）”结构。 */
    private fun splitTopLevel(text: String): List<String> {
        // OCR 常丢右括号（「菠萝丁(蜜饯、水、…」），不配对的左括号不计深度，否则后面整段会变成一个条目
        val unmatched = HashSet<Int>()
        run {
            val stack = ArrayList<Int>()
            for (i in text.indices) when (text[i]) {
                '（', '(' -> stack.add(i)
                '）', ')' -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
            }
            unmatched.addAll(stack)
        }
        val out = ArrayList<String>()
        var depth = 0
        var start = 0
        for (i in text.indices) {
            when (val c = text[i]) {
                '（', '(' -> if (i !in unmatched) depth++
                '）', ')' -> if (depth > 0) depth--
                '、', ',', '，', ';', '；', '\n' -> {
                    if (depth == 0) {
                        out.add(text.substring(start, i))
                        start = i + 1
                    }
                }
            }
        }
        if (start < text.length) out.add(text.substring(start))
        return out
    }

    private fun cleanToken(s: String): String {
        var t = s.trim()
        t = t.replace(Regex("^[\\s·•\\-—*\\d.．、]+"), "")
        t = t.replace(Regex("[\\s。；;]+$"), "")
        return t.trim()
    }

    private fun isStopToken(t: String): Boolean =
        STOP.matches(t) || t.startsWith("营养成分表")
}

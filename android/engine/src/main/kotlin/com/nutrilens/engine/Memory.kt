package com.nutrilens.engine

import java.util.Locale

/**
 * 用户记忆的本地规则模块。
 *
 * 只做「根据用户自己记录过的信息，在扫描食品时给出提示」，不提供医疗建议。
 * 判断依据主要取自 [MemoryEntry.content] 的关键词，分类只作补充：
 * 过敏类提醒还要求内容明确表达过敏/不耐/禁忌（或分类为 allergy），避免把「早餐喝牛奶」当成牛奶过敏；
 * FAMILY 分类描述的是家人，不参与针对本人的提醒。
 */
object MemoryCategory {
    const val PROFILE = "profile"      // 用户基本信息：年龄、性别、身高体重、职业等
    const val HEALTH = "health"        // 健康状况：高血压要少盐、痛风、糖尿病
    const val GOAL = "goal"            // 饮食目标：减脂、增肌、备孕
    const val KNOWLEDGE = "knowledge"  // 反复问过的知识
    const val ALLERGY = "allergy"      // 过敏与不耐受
    const val STAGE = "stage"          // 身体阶段：孕期、哺乳期、儿童
    const val DIET = "diet"            // 饮食限制与口味：素食、清真、不吃辣
    const val LOG = "log"              // 饮食记录（按周汇总）
    const val FAMILY = "family"        // 家人信息

    val all: List<String> = listOf(PROFILE, HEALTH, GOAL, KNOWLEDGE, ALLERGY, STAGE, DIET, LOG, FAMILY)

    fun label(key: String): String = when (key) {
        PROFILE -> "个人信息"
        HEALTH -> "健康状况"
        GOAL -> "饮食目标"
        KNOWLEDGE -> "知识"
        ALLERGY -> "过敏与不耐受"
        STAGE -> "身体阶段"
        DIET -> "饮食限制与口味"
        LOG -> "饮食记录"
        FAMILY -> "家人信息"
        else -> key
    }

    fun isValid(key: String): Boolean = all.contains(key)
}

/** 一条记忆的只读视图，由 app 层从数据库映射而来。 */
data class MemoryEntry(
    val id: Long,
    val category: String,
    val content: String,
    val firstSeenAt: Long,   // epoch millis
    val lastSeenAt: Long,
    val mentions: Int
)

object MemoryRules {

    data class Alert(
        val memoryId: Long,
        val level: String,   // "bad" / "warn" / "info"
        val title: String,   // 例如「钠偏高」
        val detail: String   // 例如「你记录过高血压、需要少盐；这份每 100g 含钠 620mg（NRV 31%）」
    )

    // ---- 关键词表：全部依据记忆 content 判断，不依赖 category ----

    /** 钠相关（少盐 / 高血压 / 水肿 / 肾病 等）。 */
    private val SODIUM_KEYWORDS = listOf("少盐", "低盐", "控盐", "限盐", "高血压", "降压", "水肿", "肾病")

    /** 糖相关（控糖 / 糖尿病 / 血糖 等）。 */
    private val SUGAR_KEYWORDS = listOf("控糖", "少糖", "低糖", "糖尿病", "血糖", "戒糖", "减糖")

    /** 脂肪 / 能量相关。 */
    private val FAT_KEYWORDS = listOf("减脂", "减肥", "控制体重", "低脂", "少油", "高血脂", "血脂")

    /** 减重类目标（用于「能量偏高」提示）。 */
    private val WEIGHT_KEYWORDS = listOf("减脂", "减肥", "控制体重")

    /** 蛋白相关（当前营养维度没有蛋白数值入参，仅用于归类与摘要，不单独产生 Alert）。 */
    @Suppress("unused")
    private val PROTEIN_KEYWORDS = listOf("增肌", "蛋白质")

    /** 过敏相关的显式表达。只有出现这些词，记忆才会被当成「用户过敏史」，见 [ingredientAlerts]。 */
    private val ALLERGY_HINTS = listOf("过敏", "不耐", "禁忌", "忌口", "不能吃", "禁食")

    /** 过敏原词表：contentWords 用于从记忆里识别「对什么过敏」，ingredientWords 用于匹配配料原文。 */
    private data class Allergen(
        val name: String,
        val contentWords: List<String>,
        val ingredientWords: List<String>,
        val contentExcludes: List<String> = emptyList(),
        val ingredientExcludes: List<String> = emptyList()
    )

    private val ALLERGENS: List<Allergen> = listOf(
        Allergen(
            "花生", listOf("花生"), listOf("花生"),
            ingredientExcludes = listOf("花生四烯酸")
        ),
        Allergen(
            "坚果",
            listOf("坚果", "核桃", "腰果", "杏仁", "榛子", "开心果", "松子", "巴旦木", "夏威夷果", "碧根果"),
            listOf("核桃", "腰果", "杏仁", "榛子", "开心果", "松子", "巴旦木", "夏威夷果", "碧根果")
        ),
        Allergen(
            "牛奶及乳制品",
            listOf("牛奶", "奶制品", "乳制品", "乳"),
            listOf("牛奶", "奶粉", "乳粉", "乳清", "奶酪", "干酪", "奶油", "黄油", "炼乳", "酪蛋白", "乳"),
            contentExcludes = listOf("乳糖", "乳化", "乳酸", "乳制品不耐"),
            ingredientExcludes = listOf(
                "乳化剂", "乳化", "乳酸", "乳酸钙", "乳酸链球菌素", "乳糖醇",
                "椰乳", "椰奶", "燕麦奶", "豆奶", "杏仁奶", "核桃奶", "豆乳", "植物奶"
            )
        ),
        Allergen(
            "鸡蛋",
            listOf("鸡蛋", "蛋类", "蛋"),
            listOf("鸡蛋", "蛋", "蛋黄", "蛋清", "全蛋"),
            contentExcludes = listOf("蛋白质", "蛋白粉", "蛋白"),
            ingredientExcludes = listOf("蛋白质", "蛋白粉", "蛋白糖")
        ),
        Allergen(
            "小麦及麸质",
            listOf("小麦", "麸质", "面筋"),
            listOf("小麦", "面粉", "麸质", "面筋", "大麦", "黑麦", "燕麦")
        ),
        Allergen(
            "大豆",
            listOf("大豆", "黄豆", "豆制品"),
            listOf("大豆", "黄豆", "豆浆", "豆腐", "豆粉", "大豆卵磷脂", "酱油")
        ),
        Allergen("虾", listOf("虾"), listOf("虾"), ingredientExcludes = listOf("虾青素")),
        Allergen("蟹", listOf("蟹"), listOf("蟹")),
        Allergen(
            "海鲜/贝类",
            listOf("海鲜", "贝类", "贝", "蛤", "牡蛎", "扇贝"),
            listOf("虾", "蟹", "贝", "蛤", "牡蛎", "扇贝", "蚌")
        ),
        Allergen("鱼", listOf("鱼"), listOf("鱼"), ingredientExcludes = listOf("鱼腥草")),
        Allergen("芝麻", listOf("芝麻"), listOf("芝麻")),
        Allergen("芒果", listOf("芒果"), listOf("芒果"))
    )

    /** 素食 / 纯素 / 不吃肉 触发的动物性配料词。 */
    private val MEAT_TOKENS = listOf(
        "肉", "牛", "猪", "鸡", "鸭", "鱼", "虾", "蟹", "明胶", "鱼露", "蚝油", "猪油", "牛油", "动物油"
    )
    private val MEAT_EXCLUDES = listOf(
        "肉桂", "果肉", "肉豆蔻",
        "牛奶", "牛乳", "牛磺酸", "牛油果", "牛蒡", "牛轧糖",
        "鸡蛋", "蛋", "鸡精", "鱼腥草"
    )

    /** 乳糖不耐 触发的乳制品配料词。 */
    private val LACTOSE_TOKENS = listOf("乳", "奶", "乳粉", "奶油", "乳清")
    private val LACTOSE_EXCLUDES = listOf(
        "乳化剂", "乳化", "乳酸", "乳酸钙", "乳酸链球菌素", "乳糖醇",
        "椰乳", "椰奶", "燕麦奶", "豆奶", "杏仁奶", "核桃奶", "豆乳", "植物奶"
    )

    /** 痛风 / 尿酸高 触发的高嘌呤配料词（仅配料维度）。 */
    private val PURINE_TOKENS = listOf(
        "内脏", "肝", "肾", "腰子", "脑", "海鲜", "虾", "蟹", "贝", "蛤", "牡蛎", "扇贝",
        "沙丁鱼", "凤尾鱼", "浓汤", "高汤", "肉汤", "啤酒", "酵母"
    )

    // ---- 营养维度 ----

    /**
     * 营养维度的提醒。sodiumMg/sugarG/satFatG/energyKJ 均为「每 100g（或每 100ml）」的值，
     * 为 null 表示未识别到该营养素。只有相应记忆存在且营养素达到阈值时才产生 Alert。
     */
    fun nutritionAlerts(
        entries: List<MemoryEntry>,
        sodiumMg: Double?,
        sugarG: Double?,
        satFatG: Double?,
        energyKJ: Double?,
        sodiumNrvPercent: Int? = null,
        sugarNrvPercent: Int? = null
    ): List<Alert> {
        if (entries.isEmpty()) return emptyList()
        val out = ArrayList<Alert>()

        for (entry in entries) {
            val content = entry.content
            // 每条记忆一次判断最多一条 Alert：先收集候选，再按严重度选一条。
            val candidates = ArrayList<Alert>()

            if (sodiumMg != null && hasAny(content, SODIUM_KEYWORDS)) {
                when {
                    sodiumMg >= 600.0 -> candidates += Alert(
                        entry.id, "bad", "钠偏高",
                        buildNutrientDetail(content, "钠", fmt(sodiumMg) + "mg", sodiumNrvPercent, "偏高")
                    )
                    sodiumMg >= 400.0 -> candidates += Alert(
                        entry.id, "warn", "钠略高",
                        buildNutrientDetail(content, "钠", fmt(sodiumMg) + "mg", sodiumNrvPercent, "需要留意")
                    )
                }
            }

            if (sugarG != null && hasAny(content, SUGAR_KEYWORDS)) {
                when {
                    sugarG >= 15.0 -> candidates += Alert(
                        entry.id, "bad", "糖偏高",
                        buildNutrientDetail(content, "糖", fmt(sugarG) + "g", sugarNrvPercent, "偏高")
                    )
                    sugarG >= 10.0 -> candidates += Alert(
                        entry.id, "warn", "糖略高",
                        buildNutrientDetail(content, "糖", fmt(sugarG) + "g", sugarNrvPercent, "需要留意")
                    )
                }
            }

            if (satFatG != null && satFatG >= 5.0 && hasAny(content, FAT_KEYWORDS)) {
                candidates += Alert(
                    entry.id, "warn", "饱和脂肪偏高",
                    buildNutrientDetail(content, "饱和脂肪", fmt(satFatG) + "g", null, "偏高")
                )
            }

            if (energyKJ != null && energyKJ >= 1600.0 && hasAny(content, WEIGHT_KEYWORDS)) {
                val kcal = energyKJ / 4.184
                candidates += Alert(
                    entry.id, "warn", "能量偏高",
                    "你记录过「$content」；这份每 100g 能量 ${fmt(energyKJ)}kJ（约 ${fmt(kcal)}kcal），" +
                        "对减重目标来说偏高，可留意食用量。"
                )
            }

            selectOne(candidates)?.let { out += it }
        }

        return sortAlerts(out)
    }

    // ---- 配料维度 ----

    /** 配料维度：过敏原、饮食限制（素食）、乳糖不耐、痛风高嘌呤。 */
    fun ingredientAlerts(entries: List<MemoryEntry>, ingredientText: String): List<Alert> {
        if (entries.isEmpty() || ingredientText.isBlank()) return emptyList()
        val out = ArrayList<Alert>()

        for (entry in entries) {
            // 家人信息描述的是别人，不能当成用户本人的过敏或饮食限制来提醒
            if (entry.category == MemoryCategory.FAMILY) continue
            val content = entry.content
            val candidates = ArrayList<Alert>()

            // 过敏原：命中的多个过敏原合并成一条。
            // 只有明确表达过敏/不耐/禁忌的条目才算，否则「早餐喝牛奶」会被当成牛奶过敏。
            val matched = LinkedHashMap<String, List<String>>()
            val allergyEvidence = entry.category == MemoryCategory.ALLERGY ||
                ALLERGY_HINTS.any { content.contains(it) }
            if (allergyEvidence) {
                for (allergen in ALLERGENS) {
                    if (!hasAny(content, allergen.contentWords, allergen.contentExcludes)) continue
                    val hits = allergen.ingredientWords.filter {
                        containsToken(ingredientText, it, allergen.ingredientExcludes)
                    }
                    if (hits.isNotEmpty()) matched[allergen.name] = hits.distinct()
                }
            }
            if (matched.isNotEmpty()) {
                val names = matched.keys.joinToString("、")
                val allHits = matched.values.flatten().distinct().joinToString("、")
                candidates += Alert(
                    entry.id, "bad", "含过敏原：$names",
                    "你记录过对「$names」过敏；配料里出现「$allHits」。如确实过敏请避免食用，并留意包装上的致敏物质提示。"
                )
            }

            // 乳糖不耐。
            if (hasAny(content, listOf("乳糖不耐", "乳制品不耐", "乳糖不耐受"))) {
                val hits = LACTOSE_TOKENS.filter { containsToken(ingredientText, it, LACTOSE_EXCLUDES) }
                if (hits.isNotEmpty()) {
                    candidates += Alert(
                        entry.id, "warn", "含乳制品",
                        "你记录过「$content」；配料里出现「${hits.distinct().joinToString("、")}」，可能含乳糖，需留意。"
                    )
                }
            }

            // 素食 / 纯素 / 不吃肉。
            if (hasAny(content, listOf("素食", "纯素", "不吃肉"))) {
                val hits = MEAT_TOKENS.filter { containsToken(ingredientText, it, MEAT_EXCLUDES) }
                if (hits.isNotEmpty() && matched.isEmpty()) {
                    candidates += Alert(
                        entry.id, "warn", "含动物性成分",
                        "你记录过「$content」；配料里出现「${hits.distinct().joinToString("、")}」，与素食/不吃肉的偏好不符。"
                    )
                }
            }

            // 痛风 / 尿酸高：只做配料维度的高嘌呤提示。
            if (hasAny(content, listOf("痛风", "尿酸高", "高尿酸", "嘌呤"))) {
                val hits = PURINE_TOKENS.filter { containsToken(ingredientText, it, emptyList()) }
                if (hits.isNotEmpty()) {
                    candidates += Alert(
                        entry.id, "info", "可能含高嘌呤食材",
                        "你记录过「$content」；配料里出现「${hits.distinct().joinToString("、")}」，这类食材嘌呤偏高，建议适量。"
                    )
                }
            }

            selectOne(candidates)?.let { out += it }
        }

        return sortAlerts(out)
    }

    // ---- 内部辅助 ----

    private fun buildNutrientDetail(
        content: String,
        nutrient: String,
        valueText: String,
        nrvPercent: Int?,
        tone: String
    ): String {
        val nrv = nrvPercent?.let { "（NRV $it%）" } ?: ""
        return "你记录过「$content」；这份每 100g 含$nutrient $valueText$nrv，$tone。可考虑控制食用量或选择更合适的产品。"
    }

    /** 一条记忆的多个候选里选严重度最高的一条；同严重度按候选加入顺序（即固定优先级）取第一条。 */
    private fun selectOne(candidates: List<Alert>): Alert? {
        var best: Alert? = null
        for (candidate in candidates) {
            if (best == null || levelRank(candidate.level) < levelRank(best.level)) best = candidate
        }
        return best
    }

    private fun sortAlerts(alerts: List<Alert>): List<Alert> =
        alerts.sortedWith(compareBy({ levelRank(it.level) }, { it.memoryId }))

    private fun levelRank(level: String): Int = when (level) {
        "bad" -> 0
        "warn" -> 1
        "info" -> 2
        else -> 3
    }

    private fun hasAny(text: String, words: List<String>, excludes: List<String> = emptyList()): Boolean {
        if (words.isEmpty()) return false
        val clean = maskExcludes(text, excludes)
        return words.any { clean.contains(it) }
    }

    private fun containsToken(text: String, token: String, excludes: List<String>): Boolean {
        if (token.isEmpty()) return false
        return maskExcludes(text, excludes).contains(token)
    }

    private fun maskExcludes(text: String, excludes: List<String>): String {
        var result = text
        for (ex in excludes) {
            if (ex.isNotEmpty()) result = result.replace(ex, "□")
        }
        return result
    }

    private fun fmt(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return v.toString()
        return if (v == Math.floor(v) && Math.abs(v) < 1e9) {
            v.toLong().toString()
        } else {
            String.format(Locale.US, "%.1f", v)
        }
    }
}

object MemoryDigest {

    /**
     * 把记忆压成一段给模型看的摘要（中文，分行，总长不超过 maxChars），
     * 按分类分组、按最近提及时间倒序。空列表返回 ""。
     */
    fun build(entries: List<MemoryEntry>, maxChars: Int = 600): String {
        if (entries.isEmpty() || maxChars <= 0) return ""
        val now = System.currentTimeMillis()

        val byCategory = entries.groupBy { it.category }
        val categoryOrder = ArrayList<String>()
        MemoryCategory.all.forEach { if (byCategory.containsKey(it)) categoryOrder.add(it) }
        byCategory.keys.forEach { if (it !in MemoryCategory.all) categoryOrder.add(it) }

        fun render(list: List<MemoryEntry>, truncated: Boolean): String {
            val sb = StringBuilder()
            sb.append("用户记忆（共 ${entries.size} 条）：")
            for (category in categoryOrder) {
                val items = list.filter { it.category == category }.sortedByDescending { it.lastSeenAt }
                for (entry in items) {
                    sb.append('\n').append(formatLine(entry, now))
                }
            }
            if (truncated) sb.append("\n…")
            return sb.toString()
        }

        val full = render(entries, false)
        if (full.length <= maxChars) return full

        // 优先保证每类至少一条（取该分类最近的一条），再按最近提及时间补足。
        val selected = LinkedHashSet<MemoryEntry>()
        for (category in categoryOrder) {
            byCategory[category]?.maxByOrNull { it.lastSeenAt }?.let { selected.add(it) }
        }

        fun resultOf(set: Set<MemoryEntry>): String =
            render(set.toList(), set.size < entries.size)

        // 连「每类一条」都放不下时，退化为纯按时间截断。
        if (resultOf(selected).length > maxChars) {
            selected.clear()
        }

        val remaining = entries.filter { it !in selected }.sortedByDescending { it.lastSeenAt }
        for (entry in remaining) {
            selected.add(entry)
            if (resultOf(selected).length > maxChars) {
                selected.remove(entry)
                break
            }
        }

        var result = resultOf(selected)
        if (result.length > maxChars) {
            result = result.take((maxChars - 1).coerceAtLeast(0)) + "…"
        }
        return result
    }

    private fun formatLine(entry: MemoryEntry, now: Long): String {
        val time = relativeTime(entry.lastSeenAt, now)
        val times = if (entry.mentions > 1) "，共${entry.mentions}次" else ""
        val label = MemoryCategory.label(entry.category)
        return "[$label] ${entry.content}（$time$times）"
    }

    private fun relativeTime(lastSeenAt: Long, now: Long): String {
        val diff = (now - lastSeenAt).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = diff / 3_600_000L
        val days = diff / 86_400_000L
        return when {
            minutes < 1L -> "刚刚提到"
            minutes < 60L -> "${minutes}分钟前提到"
            hours < 24L -> "${hours}小时前提到"
            days == 1L -> "昨天提到"
            days < 30L -> "${days}天前提到"
            days < 365L -> "${days / 30L}个月前提到"
            else -> "${days / 365L}年前提到"
        }
    }
}

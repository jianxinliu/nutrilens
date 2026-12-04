package com.nutrilens.engine

/**
 * 记忆整理（去重合并 / 冲突提示 / 过期归档）的纯函数实现。
 *
 * 设计为无副作用、无系统时间依赖：所有判断所需的时间一律由调用方通过参数传入，
 * 便于单测与「同一时刻多次整理结果一致」。只负责产出整理计划（[MemoryConsolidator.Plan]），
 * 真正的删除 / 归档 / 内容改写由 app 层按计划执行。
 */
data class MemoryRecord(
    val id: Long,
    val category: String,
    val content: String,
    val firstSeenAt: Long,
    val lastSeenAt: Long,
    val mentions: Int
)

object MemoryConsolidator {

    /** 合并一组：保留 keepId，删除 dropIds，内容取最完整的。 */
    data class Merge(
        val keepId: Long,
        val dropIds: List<Long>,
        val content: String,
        val mentions: Int,
        val lastSeenAt: Long
    )

    /** 整理计划。 */
    data class Plan(
        val merges: List<Merge>,          // 需要合并的组
        val archiveIds: List<Long>,       // 需要归档（不删除）的记忆
        val conflictNotes: Map<Long, String> // id -> 需要在内容后追加的提示（内容已截断到 80 字内）
    ) {
        val changed: Boolean get() = merges.isNotEmpty() || archiveIds.isNotEmpty() || conflictNotes.isNotEmpty()

        /** 整理后仍有效的条数 = 输入数 - 合并删除数 - 归档数 */
        fun survivedCount(total: Int): Int =
            total - merges.sumOf { it.dropIds.size } - archiveIds.size
    }

    const val STALE_DAYS = 90
    const val MAX_CONTENT_CHARS = 80

    private const val MILLIS_PER_DAY = 86_400_000L

    private const val MIN_VERSION_KEY_CHARS = 3

    private val MEDICATION_WORDS = listOf("药", "服用", "注射")

    /** 数字用来区分对象而不是表示数量：B12、第2胎、3号楼、1型。 */
    private val IDENTIFYING_NUMBER = Regex("[A-Za-z第]\\s*\\d|\\d\\s*[型号期级册楼]")

    /** 永不归档的分类：健康、过敏、身体阶段必须 100% 保留。 */
    private val NEVER_ARCHIVE = setOf(
        MemoryCategory.PROFILE,
        MemoryCategory.HEALTH,
        MemoryCategory.ALLERGY,
        MemoryCategory.STAGE
    )

    /** 需要做「否定 vs 肯定」冲突检测的分类。 */
    private val CONFLICT_CATEGORIES = setOf(
        MemoryCategory.DIET,
        MemoryCategory.GOAL,
        MemoryCategory.HEALTH
    )

    /** 否定词前缀集合。按长度降序排列，尽量先剥离更长的否定词。 */
    private val NEGATION_PREFIXES = listOf(
        "不能", "不要", "不吃", "不喝", "避免", "不", "别", "勿", "无", "忌"
    ).sortedByDescending { it.length }

    fun plan(records: List<MemoryRecord>, now: Long, staleDays: Int = STALE_DAYS): Plan {
        if (records.isEmpty()) {
            return Plan(emptyList(), emptyList(), LinkedHashMap())
        }

        val n = records.size
        val normalized = records.map { normalize(it.content) }

        // ---- 1) 同分类内按「归一化键相同 / 包含（被包含者 >= 3 字）」合并成组 ----
        val parent = IntArray(n) { it }
        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) root = parent[root]
            var cur = x
            while (parent[cur] != cur) {
                val next = parent[cur]
                parent[cur] = root
                cur = next
            }
            return root
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        // 按分类分桶，只在同分类内两两比较。
        val byCategory = LinkedHashMap<String, MutableList<Int>>()
        records.forEachIndexed { index, record ->
            byCategory.getOrPut(record.category) { ArrayList() }.add(index)
        }

        for (indices in byCategory.values) {
            for (i in indices.indices) {
                for (j in i + 1 until indices.size) {
                    val a = indices[i]
                    val b = indices[j]
                    val na = normalized[a]
                    val nb = normalized[b]
                    if (na.isEmpty() || nb.isEmpty()) continue
                    // 相反说法（吃牛肉 / 不吃牛肉）在字面上互为包含，若在此合并，
                    // 后续冲突检测就再也看不到这对矛盾，因此合并阶段直接跳过。
                    if (isOpposite(na, nb)) continue
                    if (na == nb) {
                        union(a, b)
                    } else if (na.length >= nb.length && na.contains(nb) && nb.length >= 3) {
                        union(a, b)
                    } else if (nb.length >= na.length && nb.contains(na) && na.length >= 3) {
                        union(a, b)
                    }
                }
            }
        }

        val groups = LinkedHashMap<Int, MutableList<Int>>()
        for (idx in 0 until n) {
            groups.getOrPut(find(idx)) { ArrayList() }.add(idx)
        }

        // ---- 2) 为每个规模 >= 2 的组产出 Merge ----
        val merges = ArrayList<Merge>()
        val mergedIndices = HashSet<Int>()   // 参与了合并（保留或删除）的下标
        for (group in groups.values) {
            if (group.size < 2) continue
            mergedIndices.addAll(group)

            val keepIdx = pickKeepIndex(records, group)
            val longestIdx = pickLongestContentIndex(records, group)

            val keepId = records[keepIdx].id
            val dropIds = group
                .filter { it != keepIdx }
                .map { records[it].id }
                .sorted()

            merges.add(
                Merge(
                    keepId = keepId,
                    dropIds = dropIds,
                    content = truncate(records[longestIdx].content, MAX_CONTENT_CHARS),
                    mentions = group.sumOf { records[it].mentions },
                    lastSeenAt = group.maxOf { records[it].lastSeenAt }
                )
            )
        }
        merges.sortBy { it.keepId }

        // 被合并删掉的下标：不再参与冲突提示，也不参与归档。
        val droppedIndices = HashSet<Int>()
        for (group in groups.values) {
            if (group.size < 2) continue
            val keepIdx = pickKeepIndex(records, group)
            group.forEach { if (it != keepIdx) droppedIndices.add(it) }
        }

        // ---- 2.5) 同一事实的数字更新：较旧的版本归档 ----
        val supersededIndices = findSuperseded(records, mergedIndices)

        // ---- 3) 冲突提示：同分类 DIET/GOAL/HEALTH，否定 vs 肯定同一短语 ----
        val conflictNotes = LinkedHashMap<Long, String>()
        val conflictPartners = HashMap<Int, MutableList<Int>>()
        for (indices in byCategory.values) {
            // 仅取未被合并删掉、且分类需要检测的记录。
            val eligible = indices.filter {
                it !in droppedIndices &&
                    it !in supersededIndices &&
                    records[it].category in CONFLICT_CATEGORIES &&
                    normalized[it].isNotEmpty()
            }
            for (i in eligible.indices) {
                for (j in i + 1 until eligible.size) {
                    val a = eligible[i]
                    val b = eligible[j]
                    if (isOpposite(normalized[a], normalized[b])) {
                        conflictPartners.getOrPut(a) { ArrayList() }.add(b)
                        conflictPartners.getOrPut(b) { ArrayList() }.add(a)
                    }
                }
            }
        }
        // 按 id 升序输出，保证稳定。
        val orderedIds = conflictPartners.keys.sortedBy { records[it].id }
        for (idx in orderedIds) {
            val own = records[idx]
            val others = conflictPartners.getValue(idx).sortedBy { records[it].id }
            val sb = StringBuilder(own.content)
            for (otherIdx in others) {
                sb.append("（与记忆「").append(records[otherIdx].content).append("」说法相反，请确认）")
            }
            conflictNotes[own.id] = truncate(sb.toString(), MAX_CONTENT_CHARS)
        }

        // ---- 4) 归档：mentions <= 1 且过期，且非健康/过敏/阶段、未参与合并 ----
        val archiveIds = ArrayList<Long>()
        supersededIndices.forEach { archiveIds.add(records[it].id) }
        val staleMillis = staleDays.toLong() * MILLIS_PER_DAY
        records.forEachIndexed { index, record ->
            if (index in mergedIndices || index in supersededIndices) return@forEachIndexed
            if (record.category in NEVER_ARCHIVE) return@forEachIndexed
            if (record.mentions >= 2) return@forEachIndexed
            if (now - record.lastSeenAt > staleMillis) {
                archiveIds.add(record.id)
            }
        }
        archiveIds.sort()

        return Plan(merges, archiveIds, conflictNotes)
    }

    /**
     * 同分类内去掉数字后文字完全相同的记忆，视为同一事实的新旧版本，返回其中较旧者的下标。
     * 以下情况无法确定是不是同一事实，保持原样：永不归档的分类、参与了合并的记录、
     * 数字是名称或序号的一部分、用药记录（不同时间点可以同时成立）、记录时间相同。
     */
    private fun findSuperseded(records: List<MemoryRecord>, excluded: Set<Int>): Set<Int> {
        val versions = records.indices
            .filter { it !in excluded && records[it].category !in NEVER_ARCHIVE }
            .mapNotNull { index -> versionKey(records[index].content)?.let { (records[index].category to it) to index } }
            .groupBy({ it.first }, { it.second })
        val superseded = HashSet<Int>()
        for (indices in versions.values) {
            val newest = indices.maxOf { records[it].lastSeenAt }
            indices.filterTo(superseded) { records[it].lastSeenAt < newest }
        }
        return superseded
    }

    /**
     * 永不归档的分类里，去掉数字后文字相同、内容却不同的记忆：多半是同一件事的新旧说法。
     * 这几类不自动取舍，只找出来交给用户选。每组至少两条，组内与各组之间都按最近提及从新到旧；
     * 内容完全相同的重复项由 [plan] 的合并处理，这里只留最近的一条。
     */
    fun versionConflicts(records: List<MemoryRecord>): List<List<MemoryRecord>> {
        val newestFirst = compareByDescending<MemoryRecord> { it.lastSeenAt }.thenByDescending { it.id }
        return records
            .filter { it.category in NEVER_ARCHIVE }
            .mapNotNull { record -> versionKey(record.content)?.let { (record.category to it) to record } }
            .groupBy({ it.first }, { it.second })
            .values
            .map { group -> group.sortedWith(newestFirst).distinctBy { normalize(it.content) } }
            .filter { it.size >= 2 }
            .sortedWith(compareByDescending<List<MemoryRecord>> { it.first().lastSeenAt }.thenByDescending { it.first().id })
    }

    /** 去掉数字、标点和空白后的文本；不适合按版本比较时返回 null。 */
    private fun versionKey(content: String): String? {
        if (content.none { it.isDigit() }) return null
        if (MEDICATION_WORDS.any { content.contains(it) }) return null
        if (IDENTIFYING_NUMBER.containsMatchIn(content)) return null
        val key = normalize(content).filterNot { it.isDigit() }
        return key.takeIf { it.length >= MIN_VERSION_KEY_CHARS }
    }

    /** 保留规则：mentions 最多 → 内容最长 → lastSeenAt 最新 → id 最小（保证稳定）。 */
    private fun pickKeepIndex(records: List<MemoryRecord>, group: List<Int>): Int {
        var keep = group[0]
        for (idx in group) {
            if (idx == keep) continue
            val a = records[idx]
            val b = records[keep]
            val better = when {
                a.mentions != b.mentions -> a.mentions > b.mentions
                a.content.length != b.content.length -> a.content.length > b.content.length
                a.lastSeenAt != b.lastSeenAt -> a.lastSeenAt > b.lastSeenAt
                else -> a.id < b.id
            }
            if (better) keep = idx
        }
        return keep
    }

    /** 合并内容取组内最长的一条；长度相同取 id 最小者，保证稳定。 */
    private fun pickLongestContentIndex(records: List<MemoryRecord>, group: List<Int>): Int {
        var longest = group[0]
        for (idx in group) {
            if (idx == longest) continue
            val a = records[idx]
            val b = records[longest]
            if (a.content.length > b.content.length ||
                (a.content.length == b.content.length && a.id < b.id)
            ) {
                longest = idx
            }
        }
        return longest
    }

    /**
     * 归一化比较键：去掉空白与常见标点，英文转小写，只保留中文、字母与数字。
     * [Char.isLetterOrDigit] 对中文字符返回 true，因此中文会被保留。
     */
    private fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch.isLetterOrDigit()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * 判断两条归一化内容是否「否定 vs 肯定」同一短语：
     * 一条去掉否定前缀后与另一条完全相同，且一条有否定词、另一条没有。
     */
    private fun isOpposite(a: String, b: String): Boolean {
        val aNeg = hasNegationPrefix(a)
        val bNeg = hasNegationPrefix(b)
        if (aNeg == bNeg) return false
        return if (aNeg) {
            negationStrippedKeys(a).contains(b)
        } else {
            negationStrippedKeys(b).contains(a)
        }
    }

    private fun hasNegationPrefix(text: String): Boolean =
        NEGATION_PREFIXES.any { text.startsWith(it) && text.length > it.length }

    /** 去掉任一否定前缀后剩下的归一化短语（可能多个，因为否定词存在前缀包含关系）。 */
    private fun negationStrippedKeys(text: String): Set<String> {
        val keys = HashSet<String>()
        for (prefix in NEGATION_PREFIXES) {
            if (text.startsWith(prefix) && text.length > prefix.length) {
                keys.add(text.substring(prefix.length))
            }
        }
        return keys
    }

    private fun truncate(text: String, max: Int): String =
        if (text.length <= max) text else text.substring(0, max)
}

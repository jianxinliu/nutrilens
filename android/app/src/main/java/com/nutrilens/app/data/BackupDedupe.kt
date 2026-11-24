package com.nutrilens.app.data

/**
 * 备份导入与本地清理用的去重键。
 *
 * 覆盖安装后再「追加导入」会把同一条记录写两遍；按内容指纹跳过/删除重复，
 * 保留 id 更小（通常是先写入）的那条。不看 imagePath：恢复时图片会换新路径。
 */
internal object BackupDedupe {

    fun historyKey(createdAt: Long, kind: String, title: String, rawText: String): String =
        "$createdAt\u0000$kind\u0000$title\u0000$rawText"

    fun historyKey(entity: HistoryEntity): String =
        historyKey(entity.createdAt, entity.kind, entity.title, entity.rawText)

    /**
     * 示例记录的内容键：新设备首次启动会自己播入同样的示例（生成时间不同），
     * 恢复时按内容去重，避免恢复后看到两份一模一样的示例。
     */
    fun sampleHistoryKey(kind: String, title: String, rawText: String): String =
        "sample\u0000$kind\u0000$title\u0000$rawText"

    fun mealKey(eatenAt: Long, mealType: String, itemsJson: String): String =
        "$eatenAt\u0000$mealType\u0000$itemsJson"

    fun mealKey(entity: MealEntity): String =
        mealKey(entity.eatenAt, entity.mealType, entity.itemsJson)

    /**
     * 餐食稳定身份键：同一条记录改过内容后仍能对上，避免重复导入产生双份。
     * 只靠创建时间、用餐时间和餐次会把同一次连续记下的两餐合成一条，所以带上首项食物名。
     */
    fun mealIdentityKey(createdAt: Long, eatenAt: Long, mealType: String, firstFoodName: String): String =
        "$createdAt\u0000$eatenAt\u0000$mealType\u0000$firstFoodName"

    fun mealIdentityKey(entity: MealEntity): String =
        mealIdentityKey(entity.createdAt, entity.eatenAt, entity.mealType, firstFoodName(entity.itemsJson))

    /** 身份键只取第一项食物名。解析失败时退回空名，不再把两条不同的餐合成一条。 */
    internal fun firstFoodName(itemsJson: String): String {
        val marker = "\"name\":"
        val at = itemsJson.indexOf(marker)
        if (at < 0) return ""
        val start = at + marker.length
        if (start >= itemsJson.length || itemsJson[start] != '"') return ""
        val end = itemsJson.indexOf('"', start + 1)
        if (end <= start) return ""
        return itemsJson.substring(start + 1, end).trim()
    }

    /** 与本地 findSimilar 一致：同分类同内容视为一条。 */
    fun memoryKey(category: String, content: String): String =
        "$category\u0000${content.trim()}"

    fun memoryKey(entity: MemoryEntity): String =
        memoryKey(entity.category, entity.content)

    fun consultKey(createdAt: Long, title: String, messagesJson: String): String =
        "$createdAt\u0000$title\u0000$messagesJson"

    fun consultKey(entity: ConsultSessionEntity): String =
        consultKey(entity.createdAt, entity.title, entity.messagesJson)

    /** 一次 AI 调用：同一时刻、同一用途、同一调用次数视为同一条。 */
    fun usageKey(createdAt: Long, purpose: String, requests: Int): String =
        "$createdAt\u0000$purpose\u0000$requests"

    fun usageKey(entity: AiUsageEntity): String =
        usageKey(entity.createdAt, entity.purpose, entity.requests)

    fun waterKey(at: Long, ml: Int): String = "$at\u0000$ml"

    fun waterKey(entity: WaterEntity): String = waterKey(entity.at, entity.ml)

    /**
     * 同一内容键下多于一条时，保留 id 最小的，其余 id 进入返回列表（待删除）。
     */
    /** 示例记录按内容去重：同一份示例只留一条，不看生成时间。 */
    fun duplicateHistoryIds(records: List<HistoryEntity>): List<Long> =
        duplicateIds(
            records,
            keyOf = { h ->
                if (h.isSample) sampleHistoryKey(h.kind, h.title, h.rawText) else historyKey(h)
            },
            idOf = { it.id }
        )

    fun duplicateMealIds(records: List<MealEntity>): List<Long> =
        duplicateIds(records, ::mealKey) { it.id }

    fun duplicateMemoryIds(records: List<MemoryEntity>): List<Long> =
        duplicateIds(records, ::memoryKey) { it.id }

    fun duplicateConsultIds(records: List<ConsultSessionEntity>): List<Long> =
        duplicateIds(records, ::consultKey) { it.id }

    fun duplicateWaterIds(records: List<WaterEntity>): List<Long> =
        duplicateIds(records, ::waterKey) { it.id }

    private fun <T> duplicateIds(
        records: List<T>,
        keyOf: (T) -> String,
        idOf: (T) -> Long
    ): List<Long> =
        records
            .groupBy(keyOf)
            .values
            .flatMap { group ->
                if (group.size <= 1) emptyList()
                else group.sortedBy(idOf).drop(1).map(idOf)
            }
}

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

    fun mealKey(eatenAt: Long, mealType: String, itemsJson: String): String =
        "$eatenAt\u0000$mealType\u0000$itemsJson"

    fun mealKey(entity: MealEntity): String =
        mealKey(entity.eatenAt, entity.mealType, entity.itemsJson)

    /** 与本地 findSimilar 一致：同分类同内容视为一条。 */
    fun memoryKey(category: String, content: String): String =
        "$category\u0000${content.trim()}"

    fun memoryKey(entity: MemoryEntity): String =
        memoryKey(entity.category, entity.content)

    fun consultKey(createdAt: Long, title: String, messagesJson: String): String =
        "$createdAt\u0000$title\u0000$messagesJson"

    fun consultKey(entity: ConsultSessionEntity): String =
        consultKey(entity.createdAt, entity.title, entity.messagesJson)

    fun waterKey(at: Long, ml: Int): String = "$at\u0000$ml"

    fun waterKey(entity: WaterEntity): String = waterKey(entity.at, entity.ml)

    /**
     * 同一内容键下多于一条时，保留 id 最小的，其余 id 进入返回列表（待删除）。
     */
    fun duplicateHistoryIds(records: List<HistoryEntity>): List<Long> =
        duplicateIds(records, ::historyKey) { it.id }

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

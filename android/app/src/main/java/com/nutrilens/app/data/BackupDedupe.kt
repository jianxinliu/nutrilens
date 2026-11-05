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

    /**
     * 同一内容键下多于一条时，保留 id 最小的，其余 id 进入返回列表（待删除）。
     */
    fun duplicateHistoryIds(records: List<HistoryEntity>): List<Long> =
        records
            .groupBy(::historyKey)
            .values
            .flatMap { group ->
                if (group.size <= 1) emptyList()
                else group.sortedBy { it.id }.drop(1).map { it.id }
            }

    fun duplicateMealIds(records: List<MealEntity>): List<Long> =
        records
            .groupBy(::mealKey)
            .values
            .flatMap { group ->
                if (group.size <= 1) emptyList()
                else group.sortedBy { it.id }.drop(1).map { it.id }
            }
}

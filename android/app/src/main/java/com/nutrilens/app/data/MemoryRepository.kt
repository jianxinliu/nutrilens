package com.nutrilens.app.data

import com.nutrilens.engine.MemoryCategory
import com.nutrilens.engine.MemoryConsolidator
import com.nutrilens.engine.MemoryDigest
import com.nutrilens.engine.MemoryEntry
import com.nutrilens.engine.MemoryRecord
import kotlinx.coroutines.flow.Flow

/** 一次整理的统计。 */
data class MemoryTidyResult(val merged: Int, val archived: Int, val conflicts: Int) {
    val changed: Boolean get() = merged > 0 || archived > 0 || conflicts > 0
}

/** 用户记忆的读写入口。相同分类 + 相同内容只保留一条，重复提及时累加次数。 */
class MemoryRepository(private val dao: MemoryDao) {

    val memories: Flow<List<MemoryEntity>> = dao.observeActive()

    suspend fun remember(
        category: String,
        content: String,
        source: String = "chat",
        now: Long = System.currentTimeMillis()
    ): MemoryEntity {
        require(MemoryCategory.isValid(category)) { "未知的记忆分类：$category（可选：${MemoryCategory.all}）" }
        val text = normalize(content)
        require(text.isNotEmpty()) { "记忆内容为空（分类 $category）" }

        val existing = dao.findSimilar(category, text)
        if (existing != null) {
            // 已归档的同内容记忆被再次提到，说明又相关了，恢复为 active
            val updated = existing.copy(
                mentions = existing.mentions + 1,
                lastSeenAt = now,
                status = MemoryEntity.STATUS_ACTIVE
            )
            dao.update(updated)
            return updated
        }
        val entity = MemoryEntity(
            category = category, content = text, source = source,
            firstSeenAt = now, lastSeenAt = now
        )
        val id = dao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun updateContent(id: Long, content: String, now: Long = System.currentTimeMillis()) {
        val text = normalize(content)
        require(text.isNotEmpty()) { "记忆内容为空（id $id）" }
        val existing = dao.findById(id) ?: throw IllegalArgumentException("记忆不存在：id $id")
        dao.update(existing.copy(content = text, lastSeenAt = now))
    }

    suspend fun allActive(): List<MemoryEntity> = dao.allActive()

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun clear() = dao.clearAll()

    /**
     * 整理记忆：合并重复与包含关系、归档长期未再提的条目、给互相矛盾的条目标注。
     * 健康、过敏、身体阶段三类永不归档。只操作本地数据，不联网。
     */
    suspend fun consolidate(now: Long = System.currentTimeMillis()): MemoryTidyResult {
        val active = dao.allActive()
        if (active.size < 2) return MemoryTidyResult(0, 0, 0)
        val plan = MemoryConsolidator.plan(
            active.map { MemoryRecord(it.id, it.category, it.content, it.firstSeenAt, it.lastSeenAt, it.mentions) },
            now
        )
        var merged = 0
        for (m in plan.merges) {
            val keep = dao.findById(m.keepId) ?: continue
            dao.update(keep.copy(content = m.content, mentions = m.mentions, lastSeenAt = m.lastSeenAt))
            for (id in m.dropIds) dao.deleteById(id)
            merged += m.dropIds.size
        }
        for (id in plan.archiveIds) {
            dao.findById(id)?.let { dao.update(it.copy(status = MemoryEntity.STATUS_ARCHIVED)) }
        }
        for ((id, content) in plan.conflictNotes) {
            // MemoryConsolidator 返回的是「原内容 + 提示」的完整新内容，直接覆盖，避免重复拼接
            dao.findById(id)?.let { e ->
                dao.update(e.copy(content = content.take(MAX_CONTENT_CHARS).trimEnd()))
            }
        }
        return MemoryTidyResult(merged, plan.archiveIds.size, plan.conflictNotes.size)
    }

    /** 给 AI 请求用的记忆摘要。 */
    suspend fun digest(): String =
        MemoryDigest.build(
            dao.allActive().map {
                MemoryEntry(it.id, it.category, it.content, it.firstSeenAt, it.lastSeenAt, it.mentions)
            }
        )

    companion object {
        const val MAX_CONTENT_CHARS = 80
        private val WHITESPACE = Regex("\\s+")
        private val TRAILING_PERIODS = Regex("[。．.]+$")

        /** 去首尾空白、合并连续空白、去结尾句号、截断到 [MAX_CONTENT_CHARS] 字。 */
        fun normalize(content: String): String {
            val collapsed = content.trim().replace(WHITESPACE, " ")
            val noPeriod = collapsed.replace(TRAILING_PERIODS, "").trimEnd()
            return if (noPeriod.length > MAX_CONTENT_CHARS) noPeriod.take(MAX_CONTENT_CHARS).trimEnd() else noPeriod
        }
    }
}

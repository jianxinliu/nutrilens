package com.nutrilens.app.data

import com.nutrilens.engine.MemoryCategory
import com.nutrilens.engine.MemoryDigest
import com.nutrilens.engine.MemoryEntry
import kotlinx.coroutines.flow.Flow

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

    suspend fun updateContent(id: Long, content: String) {
        val text = normalize(content)
        require(text.isNotEmpty()) { "记忆内容为空（id $id）" }
        val existing = dao.findById(id) ?: throw IllegalArgumentException("记忆不存在：id $id")
        dao.update(existing.copy(content = text))
    }

    suspend fun allActive(): List<MemoryEntity> = dao.allActive()

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun clear() = dao.clearAll()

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

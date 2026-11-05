package com.nutrilens.app.data

import com.nutrilens.engine.MemoryCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeMemoryDao : MemoryDao {
    val rows = MutableStateFlow<List<MemoryEntity>>(emptyList())
    private var nextId = 1L

    override fun observeActive(): Flow<List<MemoryEntity>> =
        rows.map { l -> l.filter { it.status == "active" }.sortedByDescending { it.lastSeenAt } }
    override suspend fun all(): List<MemoryEntity> = rows.value
    override suspend fun allActive() = rows.value.filter { it.status == "active" }.sortedByDescending { it.lastSeenAt }
    override suspend fun findSimilar(category: String, content: String) =
        rows.value.firstOrNull { it.category == category && it.content == content }
    override suspend fun findById(id: Long) = rows.value.firstOrNull { it.id == id }
    override suspend fun insert(entity: MemoryEntity): Long {
        val id = nextId++
        rows.value = rows.value + entity.copy(id = id)
        return id
    }
    override suspend fun update(entity: MemoryEntity) {
        rows.value = rows.value.map { if (it.id == entity.id) entity else it }
    }
    override suspend fun deleteById(id: Long) { rows.value = rows.value.filterNot { it.id == id } }
    override suspend fun clearAll() { rows.value = emptyList() }
}

class MemoryRepositoryTest {

    @Test
    fun normalizeCleansWhitespaceTrailingPeriodAndLength() {
        assertEquals("高血压 需要少盐", MemoryRepository.normalize("  高血压 \n\t 需要少盐。 "))
        assertEquals("对花生过敏", MemoryRepository.normalize("对花生过敏..."))
        assertEquals(80, MemoryRepository.normalize("字".repeat(120)).length)
    }

    @Test
    fun rememberInsertsThenMergesDuplicate() = runBlocking {
        val dao = FakeMemoryDao()
        val repo = MemoryRepository(dao)
        val first = repo.remember(MemoryCategory.HEALTH, "高血压，需要少盐", now = 1000)
        assertEquals(1, first.mentions)
        assertTrue(first.id > 0)

        val again = repo.remember(MemoryCategory.HEALTH, " 高血压，需要少盐。", now = 5000)
        assertEquals(first.id, again.id)
        assertEquals(2, again.mentions)
        assertEquals(1000, again.firstSeenAt)
        assertEquals(5000, again.lastSeenAt)
        assertEquals(1, dao.rows.value.size)

        // 同内容不同分类视为不同记忆
        repo.remember(MemoryCategory.GOAL, "高血压，需要少盐", now = 6000)
        assertEquals(2, dao.rows.value.size)
    }

    @Test
    fun rememberRejectsInvalidCategoryAndBlankContent() {
        val repo = MemoryRepository(FakeMemoryDao())
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.remember("unknown", "内容") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.remember(MemoryCategory.HEALTH, "  。") } }
    }

    @Test
    fun updateDeleteClear() = runBlocking {
        val dao = FakeMemoryDao()
        val repo = MemoryRepository(dao)
        val a = repo.remember(MemoryCategory.ALLERGY, "对花生过敏", now = 1)
        val b = repo.remember(MemoryCategory.GOAL, "减脂", now = 2)
        repo.updateContent(a.id, "对花生和腰果过敏。", now = 3)
        assertEquals("对花生和腰果过敏", dao.findById(a.id)!!.content)
        assertEquals(3L, dao.findById(a.id)!!.lastSeenAt)
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repo.updateContent(999, "x") } }

        repo.delete(b.id)
        assertEquals(listOf(a.id), dao.rows.value.map { it.id })
        assertTrue(repo.digest().isNotBlank())
        repo.clear()
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun consolidateMergesDuplicateAndContainedEntries() = runBlocking {
        val dao = FakeMemoryDao()
        val repo = MemoryRepository(dao)
        val day = 1_000L * 60 * 60 * 24
        val now = 300 * day
        val hi = repo.remember(MemoryCategory.HEALTH, "高血压，需要少盐", now = now - day)
        val hiShort = repo.remember(MemoryCategory.HEALTH, "高血压", now = now - day)
        val fresh = repo.remember(MemoryCategory.GOAL, "减脂", now = now - day)

        val r = repo.consolidate(now)
        assertEquals(1, r.merged)              // 「高血压」并入「高血压，需要少盐」
        assertEquals(0, r.archived)            // 未过期
        val rows = dao.rows.value
        assertEquals(2, rows.size)
        val kept = rows.first { it.id == hi.id }
        assertEquals("高血压，需要少盐", kept.content)
        assertEquals(2, kept.mentions)         // 合并累加
        assertTrue(rows.none { it.id == hiShort.id })
        assertEquals(MemoryEntity.STATUS_ACTIVE, rows.first { it.id == fresh.id }.status)
    }

    @Test
    fun consolidateArchivesStaleKnowledgeButNotHealth() = runBlocking {
        val dao = FakeMemoryDao()
        val repo = MemoryRepository(dao)
        val day = 1_000L * 60 * 60 * 24
        val now = 300 * day
        val old = repo.remember(MemoryCategory.KNOWLEDGE, "旧笔记：少喝奶茶", now = now - 200 * day)
        val oldHealth = repo.remember(MemoryCategory.HEALTH, "高血压", now = now - 200 * day)
        repo.remember(MemoryCategory.GOAL, "增肌", now = now - day)

        val r = repo.consolidate(now)
        assertEquals(1, r.archived)
        assertEquals(2, dao.rows.value.count { it.status == MemoryEntity.STATUS_ACTIVE })
        assertEquals(MemoryEntity.STATUS_ARCHIVED, dao.rows.value.first { it.id == old.id }.status)
        assertEquals(MemoryEntity.STATUS_ACTIVE, dao.rows.value.first { it.id == oldHealth.id }.status)
    }

    @Test
    fun consolidateLeavesFiveOrFewerUntouched() = runBlocking {
        val dao = FakeMemoryDao()
        val repo = MemoryRepository(dao)
        repo.remember(MemoryCategory.DIET, "素食", now = 1)
        val r = repo.consolidate(now = 1)
        assertEquals(MemoryTidyResult(0, 0, 0), r)
        assertEquals(1, dao.rows.value.size)
    }
}

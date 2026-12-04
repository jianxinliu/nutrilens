package com.nutrilens.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MemoryConsolidatorTest {

    private val now = 1_700_000_000_000L
    private val day = 86_400_000L

    private fun rec(
        id: Long,
        content: String,
        category: String = MemoryCategory.HEALTH,
        lastSeenAt: Long = now,
        mentions: Int = 1,
        firstSeenAt: Long = lastSeenAt
    ) = MemoryRecord(
        id = id,
        category = category,
        content = content,
        firstSeenAt = firstSeenAt,
        lastSeenAt = lastSeenAt,
        mentions = mentions
    )

    // ---------------- 重复合并 ----------------

    @Test
    fun exactDuplicate_mergesIntoOne_mentionsSummed() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "高血压", mentions = 1),
                rec(2, "高血压", mentions = 2)
            ),
            now
        )

        assertEquals(1, plan.merges.size)
        val merge = plan.merges[0]
        // mentions 最多者（id=2）保留
        assertEquals(2L, merge.keepId)
        assertEquals(listOf(1L), merge.dropIds)
        assertEquals("高血压", merge.content)
        assertEquals(3, merge.mentions)          // 1 + 2
        assertEquals(now, merge.lastSeenAt)
        assertTrue(plan.changed)
    }

    @Test
    fun containment_keepsLongerContent() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "高血压，需要少盐"),
                rec(2, "高血压")
            ),
            now
        )

        assertEquals(1, plan.merges.size)
        val merge = plan.merges[0]
        assertEquals(1L, merge.keepId)                    // 内容更长者保留
        assertEquals(listOf(2L), merge.dropIds)
        assertEquals("高血压，需要少盐", merge.content)
    }

    @Test
    fun normalization_ignoresWhitespacePunctuationAndCase() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "High-Salt!"),
                rec(2, " high salt ")
            ),
            now
        )
        assertEquals(1, plan.merges.size)
        // " high salt " 更长，保留 id=2，删除 id=1
        assertEquals(2L, plan.merges[0].keepId)
        assertEquals(listOf(1L), plan.merges[0].dropIds)
    }

    @Test
    fun differentCategory_sameContent_notMerged() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "多喝水", category = MemoryCategory.HEALTH),
                rec(2, "多喝水", category = MemoryCategory.DIET)
            ),
            now
        )
        assertTrue(plan.merges.isEmpty())
        assertFalse(plan.changed)
    }

    // ---------------- 冲突提示 ----------------

    @Test
    fun conflict_oppositeSamePhrase_bothGetNotesUnder80() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "吃素", category = MemoryCategory.DIET),
                rec(2, "不吃素", category = MemoryCategory.DIET)
            ),
            now
        )

        // 「吃素」与「不吃素」不是包含（被包含者仅 2 字），不合并。
        assertTrue(plan.merges.isEmpty())
        assertEquals(2, plan.conflictNotes.size)
        assertEquals("吃素（与记忆「不吃素」说法相反，请确认）", plan.conflictNotes[1L])
        assertEquals("不吃素（与记忆「吃素」说法相反，请确认）", plan.conflictNotes[2L])
        plan.conflictNotes.values.forEach { assertTrue(it.length <= MemoryConsolidator.MAX_CONTENT_CHARS, it) }
    }

    @Test
    fun conflict_oppositeContainment_isNotMergedAsDuplicate() {
        // 「吃牛肉」被「不吃牛肉」包含，先前的包含合并会把两条并成一条，
        // 导致冲突检测再也看不到这对相反说法。
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "吃牛肉", category = MemoryCategory.DIET),
                rec(2, "不吃牛肉", category = MemoryCategory.DIET)
            ),
            now
        )

        assertTrue(plan.merges.isEmpty(), "相反说法不能被当作重复合并")
        assertEquals(2, plan.conflictNotes.size)
        assertEquals("吃牛肉（与记忆「不吃牛肉」说法相反，请确认）", plan.conflictNotes[1L])
        assertEquals("不吃牛肉（与记忆「吃牛肉」说法相反，请确认）", plan.conflictNotes[2L])
    }

    @Test
    fun conflict_onlyForDietGoalHealthCategories() {
        // KNOWLEDGE 分类即使一正一反也不产生冲突提示
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "吃素", category = MemoryCategory.KNOWLEDGE),
                rec(2, "不吃素", category = MemoryCategory.KNOWLEDGE)
            ),
            now
        )
        assertTrue(plan.conflictNotes.isEmpty())
    }

    @Test
    fun conflict_droppedRecordDoesNotProduceNote() {
        // id=2 与 id=3 完全重复会被合并掉，因此 id=3 不参与冲突；id=1「不吃素」与 id=2「吃素」冲突。
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "不吃素", category = MemoryCategory.DIET, mentions = 1),
                rec(2, "吃素", category = MemoryCategory.DIET, mentions = 1),
                rec(3, "吃素", category = MemoryCategory.DIET, mentions = 1)
            ),
            now
        )
        // id=2 与 id=3 合并（保留 id=2，删除 id=3）
        assertEquals(1, plan.merges.size)
        assertEquals(2L, plan.merges[0].keepId)
        assertEquals(listOf(3L), plan.merges[0].dropIds)
        // 只有 id=1 与 id=2 产生冲突提示，被合并掉的 id=3 没有提示
        assertFalse(plan.conflictNotes.containsKey(3L))
        assertTrue(plan.conflictNotes.containsKey(1L))
        assertTrue(plan.conflictNotes.containsKey(2L))
    }

    // ---------------- 归档 ----------------

    @Test
    fun staleKnowledge_mentionsOne_isArchived() {
        val plan = MemoryConsolidator.plan(
            listOf(rec(1, "一条旧知识", category = MemoryCategory.KNOWLEDGE, lastSeenAt = now - 100 * day, mentions = 1)),
            now
        )
        assertEquals(listOf(1L), plan.archiveIds)
        assertTrue(plan.changed)
    }

    @Test
    fun healthNeverArchived() {
        val plan = MemoryConsolidator.plan(
            listOf(rec(1, "高血压", category = MemoryCategory.HEALTH, lastSeenAt = now - 100 * day, mentions = 1)),
            now
        )
        assertTrue(plan.archiveIds.isEmpty())
    }

    @Test
    fun allergyAndStageNeverArchived() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "花生过敏", category = MemoryCategory.ALLERGY, lastSeenAt = now - 100 * day, mentions = 1),
                rec(2, "孕期", category = MemoryCategory.STAGE, lastSeenAt = now - 100 * day, mentions = 1)
            ),
            now
        )
        assertTrue(plan.archiveIds.isEmpty())
    }

    @Test
    fun mentionsAtLeastTwo_neverArchived() {
        val plan = MemoryConsolidator.plan(
            listOf(rec(1, "常问的知识", category = MemoryCategory.KNOWLEDGE, lastSeenAt = now - 100 * day, mentions = 2)),
            now
        )
        assertTrue(plan.archiveIds.isEmpty())
    }

    @Test
    fun freshRecord_notArchived() {
        val plan = MemoryConsolidator.plan(
            listOf(rec(1, "新知识", category = MemoryCategory.KNOWLEDGE, lastSeenAt = now - 10 * day, mentions = 1)),
            now
        )
        assertTrue(plan.archiveIds.isEmpty())
    }

    @Test
    fun archiveIds_sortedAscending() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(5, "旧知识B", category = MemoryCategory.LOG, lastSeenAt = now - 200 * day),
                rec(2, "旧知识A", category = MemoryCategory.LOG, lastSeenAt = now - 200 * day)
            ),
            now
        )
        assertEquals(listOf(2L, 5L), plan.archiveIds)
    }

    // ---------------- 同一事实的数字更新 ----------------

    private fun superseded(
        old: String,
        new: String,
        category: String = MemoryCategory.GOAL,
        newCategory: String = category,
        oldSeen: Long = now - 5 * day
    ) = MemoryConsolidator.plan(
        listOf(
            rec(1, old, category = category, lastSeenAt = oldSeen, mentions = 3),
            rec(2, new, category = newCategory, lastSeenAt = now)
        ),
        now
    )

    @Test
    fun sameTextWithDifferentNumbers_archivesOlder() {
        val plan = superseded("每天喝水 1500 毫升", "每天喝水2000毫升。")
        assertEquals(listOf(1L), plan.archiveIds)
        assertTrue(plan.merges.isEmpty())
        assertEquals(listOf(1L), superseded("早上7:30起床", "早上6:45起床").archiveIds)
    }

    @Test
    fun threeVersions_keepOnlyNewest() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "每天走6000步", category = MemoryCategory.GOAL, lastSeenAt = now),
                rec(2, "每天走7000步", category = MemoryCategory.GOAL, lastSeenAt = now - day),
                rec(3, "每天走8000步", category = MemoryCategory.GOAL, lastSeenAt = now - 2 * day)
            ),
            now
        )
        assertEquals(listOf(2L, 3L), plan.archiveIds)
    }

    @Test
    fun differentWording_orCategory_isLeftAlone() {
        assertTrue(superseded("每天喝水1500毫升", "运动日喝水2000毫升").archiveIds.isEmpty())
        assertTrue(
            superseded("每天喝水1500毫升", "每天喝水2000毫升", newCategory = MemoryCategory.DIET)
                .archiveIds.isEmpty()
        )
    }

    @Test
    fun numbersThatNameDifferentThings_areLeftAlone() {
        assertTrue(superseded("关注维生素B1摄入", "关注维生素B12摄入").archiveIds.isEmpty())
        assertTrue(superseded("在看第1册菜谱", "在看第2册菜谱").archiveIds.isEmpty())
        assertTrue(superseded("住在3号楼", "住在5号楼").archiveIds.isEmpty())
        assertTrue(superseded("早上8点服药", "早上12点服药").archiveIds.isEmpty())
    }

    @Test
    fun sameTimestamp_isLeftAlone() {
        assertTrue(superseded("每天喝水1500毫升", "每天喝水2000毫升", oldSeen = now).archiveIds.isEmpty())
    }

    @Test
    fun protectedCategories_areNeverSuperseded() {
        for (category in listOf(
            MemoryCategory.PROFILE, MemoryCategory.HEALTH, MemoryCategory.ALLERGY, MemoryCategory.STAGE
        )) {
            assertTrue(superseded("记录值100", "记录值120", category = category).archiveIds.isEmpty(), category)
        }
    }

    // ---------------- 受保护分类：两个版本交给用户选 ----------------

    @Test
    fun versionConflicts_groupProtectedRecordsNewestFirst_withoutChangingThePlan() {
        val records = listOf(
            rec(1, "记录值 100", category = MemoryCategory.PROFILE, lastSeenAt = now - 5 * day),
            rec(2, "记录值120。", category = MemoryCategory.PROFILE, lastSeenAt = now),
            rec(3, "记录值 110", category = MemoryCategory.PROFILE, lastSeenAt = now - 2 * day)
        )
        val groups = MemoryConsolidator.versionConflicts(records)
        assertEquals(listOf(listOf(2L, 3L, 1L)), groups.map { group -> group.map { it.id } })

        val plan = MemoryConsolidator.plan(records, now)
        assertTrue(plan.archiveIds.isEmpty())
        assertTrue(plan.merges.isEmpty())
        assertTrue(plan.conflictNotes.isEmpty())
    }

    @Test
    fun versionConflicts_coverAllFourProtectedCategories_andOnlyThose() {
        for (category in listOf(
            MemoryCategory.PROFILE, MemoryCategory.HEALTH, MemoryCategory.ALLERGY, MemoryCategory.STAGE
        )) {
            val groups = MemoryConsolidator.versionConflicts(
                listOf(
                    rec(1, "记录值100", category = category, lastSeenAt = now - day),
                    rec(2, "记录值120", category = category, lastSeenAt = now)
                )
            )
            assertEquals(1, groups.size, category)
        }
        assertTrue(
            MemoryConsolidator.versionConflicts(
                listOf(
                    rec(1, "每天喝水1500毫升", category = MemoryCategory.GOAL, lastSeenAt = now - day),
                    rec(2, "每天喝水2000毫升", category = MemoryCategory.GOAL, lastSeenAt = now)
                )
            ).isEmpty()
        )
    }

    @Test
    fun versionConflicts_leaveUnrelatedRecordsAlone() {
        fun none(a: String, b: String, categoryB: String = MemoryCategory.HEALTH) = assertTrue(
            MemoryConsolidator.versionConflicts(
                listOf(rec(1, a, lastSeenAt = now - day), rec(2, b, category = categoryB, lastSeenAt = now))
            ).isEmpty(),
            "$a / $b"
        )
        none("记录值100", "另一项120")
        none("记录值100", "记录值120", categoryB = MemoryCategory.PROFILE)
        none("早上8点服药", "早上12点服药")
        none("关注维生素B1摄入", "关注维生素B12摄入")
        none("记录值偏高", "记录值偏低")
        // 内容相同只算重复，不算两个版本。
        none("记录值100", "记录值 100。")
    }

    @Test
    fun versionConflicts_sameTimestampStillAsksTheUser_andSortsGroupsByRecency() {
        val groups = MemoryConsolidator.versionConflicts(
            listOf(
                rec(1, "记录值100", lastSeenAt = now),
                rec(2, "记录值120", lastSeenAt = now),
                rec(3, "另一项 30", category = MemoryCategory.STAGE, lastSeenAt = now + day),
                rec(4, "另一项 40", category = MemoryCategory.STAGE, lastSeenAt = now - day),
                rec(5, "记录值120", lastSeenAt = now - 3 * day)
            )
        )
        assertEquals(listOf(listOf(3L, 4L), listOf(2L, 1L)), groups.map { group -> group.map { it.id } })
    }

    // ---------------- 边界 ----------------

    @Test
    fun emptyInput_returnsEmptyPlan() {
        val plan = MemoryConsolidator.plan(emptyList(), now)
        assertTrue(plan.merges.isEmpty())
        assertTrue(plan.archiveIds.isEmpty())
        assertTrue(plan.conflictNotes.isEmpty())
        assertFalse(plan.changed)
        assertEquals(0, plan.survivedCount(0))
    }

    @Test
    fun singleRecord_noActions() {
        val plan = MemoryConsolidator.plan(listOf(rec(1, "单条")), now)
        assertFalse(plan.changed)
        assertTrue(plan.merges.isEmpty())
        assertTrue(plan.archiveIds.isEmpty())
        assertTrue(plan.conflictNotes.isEmpty())
        assertEquals(1, plan.survivedCount(1))
    }

    @Test
    fun negativeTime_doesNotCrash_andArchives() {
        val plan = MemoryConsolidator.plan(
            listOf(rec(7, "负时间知识", category = MemoryCategory.KNOWLEDGE, lastSeenAt = -1000L, mentions = 1)),
            now
        )
        assertTrue(plan.archiveIds.contains(7L))
    }

    @Test
    fun duplicateIds_doNotCrash() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(9, "甲", category = MemoryCategory.HEALTH),
                rec(9, "乙", category = MemoryCategory.DIET)
            ),
            now
        )
        assertNotNull(plan)
    }

    // ---------------- survivedCount ----------------

    @Test
    fun survivedCount_subtractsMergeDropsAndArchives() {
        val plan = MemoryConsolidator.plan(
            listOf(
                rec(1, "高血压", mentions = 1),
                rec(2, "高血压", mentions = 1),
                rec(3, "旧知识", category = MemoryCategory.KNOWLEDGE, lastSeenAt = now - 100 * day, mentions = 1)
            ),
            now
        )
        assertEquals(1, plan.merges.size)          // 合并删除 1 条
        assertEquals(1, plan.merges[0].dropIds.size)
        assertEquals(listOf(3L), plan.archiveIds)  // 归档 1 条
        // 输入 3 - 合并删除 1 - 归档 1 = 1
        assertEquals(1, plan.survivedCount(3))
    }
}

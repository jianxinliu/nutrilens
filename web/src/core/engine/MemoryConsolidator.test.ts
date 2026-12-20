import { describe, expect, test } from 'vitest'
import { MemoryCategory } from './Memory'
import { MemoryConsolidator } from './MemoryConsolidator'
import type { MemoryRecord } from './MemoryConsolidator'

describe('MemoryConsolidatorTest', () => {
  const now = 1_700_000_000_000
  const day = 86_400_000

  interface RecOptions {
    category?: string
    lastSeenAt?: number
    mentions?: number
    firstSeenAt?: number
  }

  const rec = (
    id: number,
    content: string,
    {
      category = MemoryCategory.HEALTH,
      lastSeenAt = now,
      mentions = 1,
      firstSeenAt = lastSeenAt
    }: RecOptions = {}
  ): MemoryRecord => ({
    id,
    category,
    content,
    firstSeenAt,
    lastSeenAt,
    mentions
  })

  // ---------------- 重复合并 ----------------

  test('exactDuplicate_mergesIntoOne_mentionsSummed', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, '高血压', { mentions: 1 }), rec(2, '高血压', { mentions: 2 })],
      now
    )

    expect(plan.merges).toHaveLength(1)
    const merge = plan.merges[0]
    // mentions 最多者（id=2）保留
    expect(merge.keepId).toBe(2)
    expect(merge.dropIds).toEqual([1])
    expect(merge.content).toBe('高血压')
    expect(merge.mentions).toBe(3) // 1 + 2
    expect(merge.lastSeenAt).toBe(now)
    expect(plan.changed).toBe(true)
  })

  test('containment_keepsLongerContent', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, '高血压，需要少盐'), rec(2, '高血压')],
      now
    )

    expect(plan.merges).toHaveLength(1)
    const merge = plan.merges[0]
    expect(merge.keepId).toBe(1) // 内容更长者保留
    expect(merge.dropIds).toEqual([2])
    expect(merge.content).toBe('高血压，需要少盐')
  })

  test('normalization_ignoresWhitespacePunctuationAndCase', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, 'High-Salt!'), rec(2, ' high salt ')],
      now
    )
    expect(plan.merges).toHaveLength(1)
    // " high salt " 更长，保留 id=2，删除 id=1
    expect(plan.merges[0].keepId).toBe(2)
    expect(plan.merges[0].dropIds).toEqual([1])
  })

  test('differentCategory_sameContent_notMerged', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '多喝水', { category: MemoryCategory.HEALTH }),
        rec(2, '多喝水', { category: MemoryCategory.DIET })
      ],
      now
    )
    expect(plan.merges).toEqual([])
    expect(plan.changed).toBe(false)
  })

  // ---------------- 冲突提示 ----------------

  test('conflict_oppositeSamePhrase_bothGetNotesUnder80', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '吃素', { category: MemoryCategory.DIET }),
        rec(2, '不吃素', { category: MemoryCategory.DIET })
      ],
      now
    )

    // 「吃素」与「不吃素」不是包含（被包含者仅 2 字），不合并。
    expect(plan.merges).toEqual([])
    expect(plan.conflictNotes.size).toBe(2)
    expect(plan.conflictNotes.get(1)).toBe('吃素（与记忆「不吃素」说法相反，请确认）')
    expect(plan.conflictNotes.get(2)).toBe('不吃素（与记忆「吃素」说法相反，请确认）')
    for (const note of plan.conflictNotes.values()) {
      expect(note.length).toBeLessThanOrEqual(MemoryConsolidator.MAX_CONTENT_CHARS)
    }
  })

  test('conflict_oppositeContainment_isNotMergedAsDuplicate', () => {
    // 「吃牛肉」被「不吃牛肉」包含，先前的包含合并会把两条并成一条，
    // 导致冲突检测再也看不到这对相反说法。
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '吃牛肉', { category: MemoryCategory.DIET }),
        rec(2, '不吃牛肉', { category: MemoryCategory.DIET })
      ],
      now
    )

    expect(plan.merges, '相反说法不能被当作重复合并').toEqual([])
    expect(plan.conflictNotes.size).toBe(2)
    expect(plan.conflictNotes.get(1)).toBe('吃牛肉（与记忆「不吃牛肉」说法相反，请确认）')
    expect(plan.conflictNotes.get(2)).toBe('不吃牛肉（与记忆「吃牛肉」说法相反，请确认）')
  })

  test('conflict_onlyForDietGoalHealthCategories', () => {
    // KNOWLEDGE 分类即使一正一反也不产生冲突提示
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '吃素', { category: MemoryCategory.KNOWLEDGE }),
        rec(2, '不吃素', { category: MemoryCategory.KNOWLEDGE })
      ],
      now
    )
    expect(plan.conflictNotes.size).toBe(0)
  })

  test('conflict_droppedRecordDoesNotProduceNote', () => {
    // id=2 与 id=3 完全重复会被合并掉，因此 id=3 不参与冲突；id=1「不吃素」与 id=2「吃素」冲突。
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '不吃素', { category: MemoryCategory.DIET, mentions: 1 }),
        rec(2, '吃素', { category: MemoryCategory.DIET, mentions: 1 }),
        rec(3, '吃素', { category: MemoryCategory.DIET, mentions: 1 })
      ],
      now
    )
    // id=2 与 id=3 合并（保留 id=2，删除 id=3）
    expect(plan.merges).toHaveLength(1)
    expect(plan.merges[0].keepId).toBe(2)
    expect(plan.merges[0].dropIds).toEqual([3])
    // 只有 id=1 与 id=2 产生冲突提示，被合并掉的 id=3 没有提示
    expect(plan.conflictNotes.has(3)).toBe(false)
    expect(plan.conflictNotes.has(1)).toBe(true)
    expect(plan.conflictNotes.has(2)).toBe(true)
  })

  // ---------------- 归档 ----------------

  test('staleKnowledge_mentionsOne_isArchived', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, '一条旧知识', { category: MemoryCategory.KNOWLEDGE, lastSeenAt: now - 100 * day, mentions: 1 })],
      now
    )
    expect(plan.archiveIds).toEqual([1])
    expect(plan.changed).toBe(true)
  })

  test('healthNeverArchived', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, '高血压', { category: MemoryCategory.HEALTH, lastSeenAt: now - 100 * day, mentions: 1 })],
      now
    )
    expect(plan.archiveIds).toEqual([])
  })

  test('allergyAndStageNeverArchived', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '花生过敏', { category: MemoryCategory.ALLERGY, lastSeenAt: now - 100 * day, mentions: 1 }),
        rec(2, '孕期', { category: MemoryCategory.STAGE, lastSeenAt: now - 100 * day, mentions: 1 })
      ],
      now
    )
    expect(plan.archiveIds).toEqual([])
  })

  test('mentionsAtLeastTwo_neverArchived', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, '常问的知识', { category: MemoryCategory.KNOWLEDGE, lastSeenAt: now - 100 * day, mentions: 2 })],
      now
    )
    expect(plan.archiveIds).toEqual([])
  })

  test('freshRecord_notArchived', () => {
    const plan = MemoryConsolidator.plan(
      [rec(1, '新知识', { category: MemoryCategory.KNOWLEDGE, lastSeenAt: now - 10 * day, mentions: 1 })],
      now
    )
    expect(plan.archiveIds).toEqual([])
  })

  test('archiveIds_sortedAscending', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(5, '旧知识B', { category: MemoryCategory.LOG, lastSeenAt: now - 200 * day }),
        rec(2, '旧知识A', { category: MemoryCategory.LOG, lastSeenAt: now - 200 * day })
      ],
      now
    )
    expect(plan.archiveIds).toEqual([2, 5])
  })

  // ---------------- 同一事实的数字更新 ----------------

  const superseded = (
    old: string,
    next: string,
    {
      category = MemoryCategory.GOAL,
      newCategory,
      oldSeen = now - 5 * day
    }: { category?: string; newCategory?: string; oldSeen?: number } = {}
  ) =>
    MemoryConsolidator.plan(
      [
        rec(1, old, { category, lastSeenAt: oldSeen, mentions: 3 }),
        rec(2, next, { category: newCategory ?? category, lastSeenAt: now })
      ],
      now
    )

  test('sameTextWithDifferentNumbers_archivesOlder', () => {
    const plan = superseded('每天喝水 1500 毫升', '每天喝水2000毫升。')
    expect(plan.archiveIds).toEqual([1])
    expect(plan.merges).toEqual([])
    expect(superseded('早上7:30起床', '早上6:45起床').archiveIds).toEqual([1])
  })

  test('threeVersions_keepOnlyNewest', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '每天走6000步', { category: MemoryCategory.GOAL, lastSeenAt: now }),
        rec(2, '每天走7000步', { category: MemoryCategory.GOAL, lastSeenAt: now - day }),
        rec(3, '每天走8000步', { category: MemoryCategory.GOAL, lastSeenAt: now - 2 * day })
      ],
      now
    )
    expect(plan.archiveIds).toEqual([2, 3])
  })

  test('differentWording_orCategory_isLeftAlone', () => {
    expect(superseded('每天喝水1500毫升', '运动日喝水2000毫升').archiveIds).toEqual([])
    expect(
      superseded('每天喝水1500毫升', '每天喝水2000毫升', { newCategory: MemoryCategory.DIET }).archiveIds
    ).toEqual([])
  })

  test('numbersThatNameDifferentThings_areLeftAlone', () => {
    expect(superseded('关注维生素B1摄入', '关注维生素B12摄入').archiveIds).toEqual([])
    expect(superseded('在看第1册菜谱', '在看第2册菜谱').archiveIds).toEqual([])
    expect(superseded('住在3号楼', '住在5号楼').archiveIds).toEqual([])
    expect(superseded('早上8点服药', '早上12点服药').archiveIds).toEqual([])
  })

  test('sameTimestamp_isLeftAlone', () => {
    expect(superseded('每天喝水1500毫升', '每天喝水2000毫升', { oldSeen: now }).archiveIds).toEqual([])
  })

  test('protectedCategories_areNeverSuperseded', () => {
    for (const category of [
      MemoryCategory.PROFILE,
      MemoryCategory.HEALTH,
      MemoryCategory.ALLERGY,
      MemoryCategory.STAGE
    ]) {
      expect(
        superseded('记录值100', '记录值120', { category }).archiveIds,
        category
      ).toEqual([])
    }
  })

  // ---------------- 受保护分类：两个版本交给用户选 ----------------

  test('versionConflicts_groupProtectedRecordsNewestFirst_withoutChangingThePlan', () => {
    const records = [
      rec(1, '记录值 100', { category: MemoryCategory.PROFILE, lastSeenAt: now - 5 * day }),
      rec(2, '记录值120。', { category: MemoryCategory.PROFILE, lastSeenAt: now }),
      rec(3, '记录值 110', { category: MemoryCategory.PROFILE, lastSeenAt: now - 2 * day })
    ]
    const groups = MemoryConsolidator.versionConflicts(records)
    expect(groups.map((group) => group.map((record) => record.id))).toEqual([[2, 3, 1]])

    const plan = MemoryConsolidator.plan(records, now)
    expect(plan.archiveIds).toEqual([])
    expect(plan.merges).toEqual([])
    expect(plan.conflictNotes.size).toBe(0)
  })

  test('versionConflicts_coverAllFourProtectedCategories_andOnlyThose', () => {
    for (const category of [
      MemoryCategory.PROFILE,
      MemoryCategory.HEALTH,
      MemoryCategory.ALLERGY,
      MemoryCategory.STAGE
    ]) {
      const groups = MemoryConsolidator.versionConflicts([
        rec(1, '记录值100', { category, lastSeenAt: now - day }),
        rec(2, '记录值120', { category, lastSeenAt: now })
      ])
      expect(groups.length, category).toBe(1)
    }
    expect(
      MemoryConsolidator.versionConflicts([
        rec(1, '每天喝水1500毫升', { category: MemoryCategory.GOAL, lastSeenAt: now - day }),
        rec(2, '每天喝水2000毫升', { category: MemoryCategory.GOAL, lastSeenAt: now })
      ]).length
    ).toBe(0)
  })

  test('versionConflicts_leaveUnrelatedRecordsAlone', () => {
    const none = (a: string, b: string, categoryB: string = MemoryCategory.HEALTH): void => {
      expect(
        MemoryConsolidator.versionConflicts([
          rec(1, a, { lastSeenAt: now - day }),
          rec(2, b, { category: categoryB, lastSeenAt: now })
        ]).length,
        `${a} / ${b}`
      ).toBe(0)
    }
    none('记录值100', '另一项120')
    none('记录值100', '记录值120', MemoryCategory.PROFILE)
    none('早上8点服药', '早上12点服药')
    none('关注维生素B1摄入', '关注维生素B12摄入')
    none('记录值偏高', '记录值偏低')
    // 内容相同只算重复，不算两个版本。
    none('记录值100', '记录值 100。')
  })

  test('versionConflicts_sameTimestampStillAsksTheUser_andSortsGroupsByRecency', () => {
    const groups = MemoryConsolidator.versionConflicts([
      rec(1, '记录值100', { lastSeenAt: now }),
      rec(2, '记录值120', { lastSeenAt: now }),
      rec(3, '另一项 30', { category: MemoryCategory.STAGE, lastSeenAt: now + day }),
      rec(4, '另一项 40', { category: MemoryCategory.STAGE, lastSeenAt: now - day }),
      rec(5, '记录值120', { lastSeenAt: now - 3 * day })
    ])
    expect(groups.map((group) => group.map((record) => record.id))).toEqual([[3, 4], [2, 1]])
  })

  // ---------------- 边界 ----------------

  test('emptyInput_returnsEmptyPlan', () => {
    const plan = MemoryConsolidator.plan([], now)
    expect(plan.merges).toEqual([])
    expect(plan.archiveIds).toEqual([])
    expect(plan.conflictNotes.size).toBe(0)
    expect(plan.changed).toBe(false)
    expect(plan.survivedCount(0)).toBe(0)
  })

  test('singleRecord_noActions', () => {
    const plan = MemoryConsolidator.plan([rec(1, '单条')], now)
    expect(plan.changed).toBe(false)
    expect(plan.merges).toEqual([])
    expect(plan.archiveIds).toEqual([])
    expect(plan.conflictNotes.size).toBe(0)
    expect(plan.survivedCount(1)).toBe(1)
  })

  test('negativeTime_doesNotCrash_andArchives', () => {
    const plan = MemoryConsolidator.plan(
      [rec(7, '负时间知识', { category: MemoryCategory.KNOWLEDGE, lastSeenAt: -1000, mentions: 1 })],
      now
    )
    expect(plan.archiveIds).toContain(7)
  })

  test('duplicateIds_doNotCrash', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(9, '甲', { category: MemoryCategory.HEALTH }),
        rec(9, '乙', { category: MemoryCategory.DIET })
      ],
      now
    )
    expect(plan).not.toBeNull()
  })

  // ---------------- survivedCount ----------------

  test('survivedCount_subtractsMergeDropsAndArchives', () => {
    const plan = MemoryConsolidator.plan(
      [
        rec(1, '高血压', { mentions: 1 }),
        rec(2, '高血压', { mentions: 1 }),
        rec(3, '旧知识', { category: MemoryCategory.KNOWLEDGE, lastSeenAt: now - 100 * day, mentions: 1 })
      ],
      now
    )
    expect(plan.merges).toHaveLength(1) // 合并删除 1 条
    expect(plan.merges[0].dropIds).toHaveLength(1)
    expect(plan.archiveIds).toEqual([3]) // 归档 1 条
    // 输入 3 - 合并删除 1 - 归档 1 = 1
    expect(plan.survivedCount(3)).toBe(1)
  })
})

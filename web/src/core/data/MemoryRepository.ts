import { MemoryCategory, MemoryDigest, type MemoryEntry } from '../engine/Memory'
import { MemoryConsolidator, type MemoryRecord } from '../engine/MemoryConsolidator'
import type { MemoryDao } from './AppDatabase'
import { MEMORY_STATUS, type MemoryEntity } from './Entities'

/** 一次整理的统计。 */
export class MemoryTidyResult {
  constructor(
    readonly merged: number,
    readonly archived: number,
    readonly conflicts: number
  ) {}

  get changed(): boolean {
    return this.merged > 0 || this.archived > 0 || this.conflicts > 0
  }
}

const MAX_CONTENT_CHARS = 80
const WHITESPACE = /\s+/g
const TRAILING_PERIODS = /[。．.]+$/

/**
 * 用户记忆的读写入口。相同分类 + 相同内容只保留一条，重复提及时累加次数。
 * 与 Kotlin 版一样，所有方法在内存 DAO 上同步完成；持久化由 AppDatabase 快照负责。
 */
export class MemoryRepository {
  static readonly MAX_CONTENT_CHARS = MAX_CONTENT_CHARS

  constructor(private readonly dao: MemoryDao) {}

  /** 当前活动记忆（lastSeenAt DESC）；替代 Android 的 `memories: Flow`。 */
  memories(): MemoryEntity[] {
    return this.dao.allActive()
  }

  remember(
    category: string,
    content: string,
    source: string = 'chat',
    now: number = Date.now()
  ): MemoryEntity {
    if (!MemoryCategory.isValid(category)) {
      throw new Error(`未知的记忆分类：${category}（可选：[${MemoryCategory.all.join(', ')}]）`)
    }
    const text = MemoryRepository.normalize(content)
    if (text.length === 0) throw new Error(`记忆内容为空（分类 ${category}）`)

    const existing = this.dao.findSimilar(category, text)
    if (existing) {
      // 已归档的同内容记忆被再次提到，说明又相关了，恢复为 active
      const updated: MemoryEntity = {
        ...existing,
        mentions: existing.mentions + 1,
        lastSeenAt: now,
        status: MEMORY_STATUS.ACTIVE
      }
      this.dao.update(updated)
      return updated
    }
    const entity = this.dao.insert({
      category,
      content: text,
      source,
      firstSeenAt: now,
      lastSeenAt: now,
      mentions: 1,
      status: MEMORY_STATUS.ACTIVE
    })
    const inserted = this.dao.findById(entity)
    if (!inserted) throw new Error(`记忆写入失败：id ${entity}`)
    return inserted
  }

  updateContent(id: number, content: string, now: number = Date.now()): void {
    const text = MemoryRepository.normalize(content)
    if (text.length === 0) throw new Error(`记忆内容为空（id ${id}）`)
    const existing = this.dao.findById(id)
    if (!existing) throw new Error(`记忆不存在：id ${id}`)
    this.dao.update({ ...existing, content: text, lastSeenAt: now })
  }

  allActive(): MemoryEntity[] {
    return this.dao.allActive()
  }

  delete(id: number): void {
    this.dao.deleteById(id)
  }

  clear(): void {
    this.dao.clearAll()
  }

  /**
   * 整理记忆：合并重复与包含关系、归档长期未再提的条目、给互相矛盾的条目标注。
   * 健康、过敏、身体阶段三类永不归档。只操作本地数据，不联网。
   */
  consolidate(now: number = Date.now()): MemoryTidyResult {
    const active = this.dao.allActive()
    if (active.length < 2) return new MemoryTidyResult(0, 0, 0)
    const records: MemoryRecord[] = active.map((it) => ({
      id: it.id,
      category: it.category,
      content: it.content,
      firstSeenAt: it.firstSeenAt,
      lastSeenAt: it.lastSeenAt,
      mentions: it.mentions
    }))
    const plan = MemoryConsolidator.plan(records, now)
    let merged = 0
    for (const m of plan.merges) {
      const keep = this.dao.findById(m.keepId)
      if (!keep) continue
      this.dao.update({ ...keep, content: m.content, mentions: m.mentions, lastSeenAt: m.lastSeenAt })
      for (const id of m.dropIds) this.dao.deleteById(id)
      merged += m.dropIds.length
    }
    for (const id of plan.archiveIds) {
      const e = this.dao.findById(id)
      if (e) this.dao.update({ ...e, status: MEMORY_STATUS.ARCHIVED })
    }
    for (const [id, content] of plan.conflictNotes) {
      const e = this.dao.findById(id)
      if (e) this.dao.update({ ...e, content: content.slice(0, MAX_CONTENT_CHARS).trimEnd() })
    }
    return new MemoryTidyResult(merged, plan.archiveIds.length, plan.conflictNotes.size)
  }

  /** 给 AI 请求用的记忆摘要。 */
  digest(): string {
    const entries: MemoryEntry[] = this.dao.allActive().map((it) => ({
      id: it.id,
      category: it.category,
      content: it.content,
      firstSeenAt: it.firstSeenAt,
      lastSeenAt: it.lastSeenAt,
      mentions: it.mentions
    }))
    return MemoryDigest.build(entries)
  }

  /** 去首尾空白、合并连续空白、去结尾句号、截断到 80 字。 */
  static normalize(content: string): string {
    const collapsed = content.trim().replace(WHITESPACE, ' ')
    const noPeriod = collapsed.replace(TRAILING_PERIODS, '').trimEnd()
    return noPeriod.length > MAX_CONTENT_CHARS ? noPeriod.slice(0, MAX_CONTENT_CHARS).trimEnd() : noPeriod
  }
}

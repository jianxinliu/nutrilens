import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { AppDatabase } from './AppDatabase'
import { MemoryRepository } from './MemoryRepository'

let seq = 0
const names: string[] = []
const dbs: AppDatabase[] = []

async function openRepo(): Promise<{ db: AppDatabase; repo: MemoryRepository }> {
  const name = `nutrilens-memory-test-${Date.now()}-${seq++}`
  names.push(name)
  const db = await AppDatabase.open({ databaseName: name })
  dbs.push(db)
  return { db, repo: new MemoryRepository(db.memory) }
}

afterEach(async () => {
  for (const db of dbs.splice(0)) await db.close().catch(() => undefined)
  for (const name of names.splice(0)) await AppDatabase.destroy(name)
})

describe('MemoryRepository 读写', () => {
  it('remember 校验分类与内容，规范化空白/句号并截断到 80 字', async () => {
    const { repo } = await openRepo()
    expect(() => repo.remember('not_a_category', '内容')).toThrow(/未知的记忆分类/)
    expect(() => repo.remember('health', '   ')).toThrow(/记忆内容为空/)
    expect(() => repo.remember('health', '。。。')).toThrow(/记忆内容为空/)

    const item = repo.remember('diet', '  不吃    香菜。 ', 'user', 1000)
    expect(item.content).toBe('不吃 香菜')
    expect(item.source).toBe('user')
    expect(item.mentions).toBe(1)
    expect(item.firstSeenAt).toBe(1000)
    expect(item.lastSeenAt).toBe(1000)
    expect(item.status).toBe('active')

    const long = repo.remember('knowledge', '长'.repeat(100), 'chat', 2000)
    expect(long.content.length).toBe(80)
    expect(repo.allActive()).toHaveLength(2)
  })

  it('同分类相同内容只保留一条，累加 mentions 并刷新时间；已归档的重新提及会恢复', async () => {
    const { repo, db } = await openRepo()
    const first = repo.remember('diet', '喜欢喝咖啡', 'chat', 1000)
    const again = repo.remember('diet', '喜欢喝咖啡', 'chat', 2000)
    expect(again.id).toBe(first.id)
    expect(again.mentions).toBe(2)
    expect(again.firstSeenAt).toBe(1000)
    expect(again.lastSeenAt).toBe(2000)
    expect(repo.allActive()).toHaveLength(1)

    // remember 只认完全相同的（分类 + 内容）；包含关系留给 consolidate 合并
    const longer = repo.remember('diet', '喜欢喝咖啡不加糖', 'chat', 3000)
    expect(longer.id).not.toBe(first.id)
    expect(longer.mentions).toBe(1)
    expect(repo.allActive()).toHaveLength(2)

    // 同内容不同分类不合并
    const other = repo.remember('goal', '喜欢喝咖啡不加糖', 'chat', 4000)
    expect(other.id).not.toBe(longer.id)
    expect(repo.allActive()).toHaveLength(3)

    // 归档后再次 remember：恢复 active 并加一次提及
    db.memory.update({ ...again, status: 'archived' })
    expect(repo.memories().map((m) => m.id)).not.toContain(first.id)
    const revived = repo.remember('diet', '喜欢喝咖啡', 'chat', 5000)
    expect(revived.id).toBe(first.id)
    expect(revived.status).toBe('active')
    expect(revived.mentions).toBe(3)
  })

  it('updateContent 校验 id 与空内容；delete 与 clear 生效', async () => {
    const { repo } = await openRepo()
    expect(() => repo.updateContent(999, '内容')).toThrow(/记忆不存在/)
    const item = repo.remember('profile', '身高 175cm', 'user', 1000)
    expect(() => repo.updateContent(item.id, '   ')).toThrow(/记忆内容为空/)

    repo.updateContent(item.id, '身高 176cm。', 2000)
    const updated = repo.memories()[0]
    expect(updated.content).toBe('身高 176cm')
    expect(updated.lastSeenAt).toBe(2000)
    expect(updated.firstSeenAt).toBe(1000)

    repo.delete(item.id)
    expect(repo.memories()).toEqual([])
    repo.remember('profile', '男性', 'user', 3000)
    repo.clear()
    expect(repo.allActive()).toEqual([])
  })

  it('digest 生成给模型用的记忆摘要，空库返回空串', async () => {
    const { repo } = await openRepo()
    expect(repo.digest()).toBe('')
    repo.remember('allergy', '对花生过敏', 'user', 1000)
    expect(repo.digest()).toContain('对花生过敏')
  })
})

describe('MemoryRepository.consolidate 整理', () => {
  it('同分类重复/包含内容合并：保留提及更多/内容更长的条目，取最长内容、mentions 相加、最近提及取最大', async () => {
    const { repo, db } = await openRepo()
    db.memory.insert({ category: 'diet', content: '喜欢喝咖啡', source: 'chat', firstSeenAt: 1000, lastSeenAt: 1000, mentions: 1 })
    db.memory.insert({ category: 'diet', content: '喜欢喝咖啡不加糖', source: 'chat', firstSeenAt: 2000, lastSeenAt: 3000, mentions: 2 })
    db.memory.insert({ category: 'diet', content: '完全不同的偏好', source: 'chat', firstSeenAt: 4000, lastSeenAt: 4000, mentions: 1 })

    const result = repo.consolidate(5000)
    expect(result.merged).toBe(1)
    expect(result.archived).toBe(0)
    expect(result.changed).toBe(true)

    const items = repo.allActive()
    expect(items).toHaveLength(2)
    const merged = items.find((m) => m.category === 'diet' && m.content.includes('咖啡')) as (typeof items)[number]
    expect(merged.content).toBe('喜欢喝咖啡不加糖')
    expect(merged.mentions).toBe(3)
    expect(merged.lastSeenAt).toBe(3000)
    // 合并保留的是 mentions 更多的第二条；firstSeenAt 保留被保留条目的值
    expect(merged.id).toBe(2)
    expect(merged.firstSeenAt).toBe(2000)
  })

  it('超过 90 天未再提且只提过一次的条目归档；health/allergy/stage/profile 永不归档', async () => {
    const { repo, db } = await openRepo()
    const now = 1_000_000_000_000
    const old = now - 91 * 86_400_000
    const recent = now - 89 * 86_400_000

    db.memory.insert({ category: 'knowledge', content: '旧知识', source: 'chat', firstSeenAt: old, lastSeenAt: old, mentions: 1 })
    db.memory.insert({ category: 'health', content: '高血压', source: 'user', firstSeenAt: old, lastSeenAt: old, mentions: 1 })
    db.memory.insert({ category: 'allergy', content: '花生过敏', source: 'user', firstSeenAt: old, lastSeenAt: old, mentions: 1 })
    db.memory.insert({ category: 'stage', content: '孕期', source: 'user', firstSeenAt: old, lastSeenAt: old, mentions: 1 })
    db.memory.insert({ category: 'profile', content: '年龄 30 岁', source: 'user', firstSeenAt: old, lastSeenAt: old, mentions: 1 })
    db.memory.insert({ category: 'knowledge', content: '常提知识', source: 'chat', firstSeenAt: old, lastSeenAt: old, mentions: 2 })
    db.memory.insert({ category: 'knowledge', content: '新知识', source: 'chat', firstSeenAt: recent, lastSeenAt: recent, mentions: 1 })

    const result = repo.consolidate(now)
    expect(result.archived).toBe(1)
    expect(result.merged).toBe(0)
    const active = repo.allActive()
    expect(active.map((m) => m.content)).not.toContain('旧知识')
    expect(active.map((m) => m.content)).toContain('高血压')
    expect(active.map((m) => m.content)).toContain('花生过敏')
    expect(active.map((m) => m.content)).toContain('孕期')
    expect(active.map((m) => m.content)).toContain('年龄 30 岁')
    expect(active.map((m) => m.content)).toContain('常提知识')
    expect(active.map((m) => m.content)).toContain('新知识')
    expect(repo.memories().length).toBe(active.length)
  })

  it('同分类肯定/否定矛盾会标注冲突，不合并也不归档', async () => {
    const { repo, db } = await openRepo()
    db.memory.insert({ category: 'diet', content: '吃辣', source: 'user', firstSeenAt: 1, lastSeenAt: 1, mentions: 1 })
    db.memory.insert({ category: 'diet', content: '不吃辣', source: 'user', firstSeenAt: 2, lastSeenAt: 2, mentions: 1 })

    const result = repo.consolidate(5000)
    expect(result.conflicts).toBeGreaterThanOrEqual(1)
    expect(result.merged).toBe(0)
    const active = repo.allActive()
    expect(active).toHaveLength(2)
    expect(active.some((m) => m.content.includes('说法相反'))).toBe(true)
    expect(result.changed).toBe(true)
  })

  it('少于两条活动记忆时不做整理；归档后的回忆不参与', async () => {
    const { repo } = await openRepo()
    const single = repo.remember('knowledge', '只有一条旧知识', 'chat', 1)
    expect(repo.consolidate(1_000_000_000_000).changed).toBe(false)
    expect(repo.allActive().map((m) => m.id)).toEqual([single.id])
  })
})

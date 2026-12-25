/* [INPUT]: 依赖 fake-indexeddb/auto、vitest、../data 的 AppDatabase/MemoryRepository、./AgentTools 的 AgentTools/AgentToolsDeps
 * [OUTPUT]: 本地工具提供者测试：15 个工具定义与用途白名单、空库回退文案、查询/记忆确认/标准写入/咨询读取
 * [POS]: src/core/ai 的 AgentTools 回归用例（fake-indexeddb 真实 DAO，不联网）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/ai/CLAUDE.md
 */
import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { AppDatabase } from '../data/AppDatabase'
import { MemoryRepository } from '../data/MemoryRepository'
import { AgentTools } from './AgentTools'
import type { AgentToolsDeps } from './AgentTools'

let seq = 0
const opened: Array<{ db: AppDatabase; name: string }> = []

async function openTools(overrides: Partial<AgentToolsDeps> = {}): Promise<{ db: AppDatabase; tools: AgentTools; deps: AgentToolsDeps }> {
  const name = `nutrilens-agenttools-test-${Date.now()}-${seq++}`
  const db = await AppDatabase.open({ databaseName: name })
  opened.push({ db, name })
  const deps: AgentToolsDeps = {
    historyDao: db.history,
    memoryRepo: new MemoryRepository(db.memory),
    consultDao: db.consultSession,
    customStandardDao: db.customStandard,
    mealDao: db.meal,
    waterDao: db.water,
    ...overrides,
  }
  return { db, tools: new AgentTools(deps), deps }
}

afterEach(async () => {
  while (opened.length > 0) {
    const item = opened.pop()!
    await item.db.close()
    await AppDatabase.destroy(item.name)
  }
})

describe('AgentTools 定义与白名单', () => {
  it('提供 18 个本地工具（不含 ask_user_question）', async () => {
    const { tools } = await openTools()
    const names = tools.namesFor('other')
    const specs = tools.specsFor('other') as Array<{ function: { name: string; parameters: { type: string } } }>
    expect(names).toHaveLength(18)
    expect(names).not.toContain('ask_user_question')
    expect(new Set(names).size).toBe(18)
    expect(specs).toHaveLength(18)
    for (const spec of specs) {
      const f = spec.function
      expect(names).toContain(f.name)
      expect(f.parameters.type).toBe('object')
    }
  })

  it('按用途裁剪工具白名单，未知用途回退全量', async () => {
    const { tools } = await openTools()
    const nutrition = tools.namesFor('consult_nutrition')
    expect(nutrition).toContain('nutrient_reference')
    expect(nutrition).toContain('get_day_diet')
    expect(nutrition).toContain('get_food_frequency')
    expect(nutrition).toContain('list_body_metrics')
    expect(nutrition).not.toContain('lookup_additive')
    expect(tools.handles('consult_nutrition', 'list_meals')).toBe(true)
    expect(tools.handles('consult_nutrition', 'lookup_additive')).toBe(false)

    const ingredients = tools.namesFor('consult_ingredients')
    expect(ingredients).toContain('lookup_additive')
    expect(ingredients).toContain('lookup_food_herb_safety')
    expect(ingredients).toContain('save_standard')
    expect(ingredients).not.toContain('list_consults')

    const general = tools.namesFor('consult_general')
    expect(general).toContain('list_consults')
    expect(general).toContain('get_consult')
    expect(general).toContain('get_food_frequency')
    expect(general).toContain('lookup_food_herb_safety')
    expect(general).toContain('list_body_metrics')
    expect(general).toContain('save_memory')
    expect(general).not.toContain('update_memory')

    expect(tools.namesFor('other')).toHaveLength(18)
    expect(tools.specsFor('consult_ingredients')).toHaveLength(ingredients.length)
  })
})

describe('AgentTools 查询与回退文案', () => {
  it('空库查询返回明确回退文案，参数解析失败按空对象处理', async () => {
    const { tools } = await openTools()
    expect(await tools.run('list_scans', '')).toBe('没有扫描记录。')
    expect(await tools.run('list_scans', '{bad json')).toBe('没有扫描记录。')
    expect(await tools.run('lookup_additive', '{}')).toBe('请提供添加剂名称。')
    expect(await tools.run('lookup_standard', '{}')).toBe('请提供标准号、名称或品类。')
    expect(await tools.run('list_memories', '{}')).toBe('用户还没有任何记忆。')
    expect(await tools.run('list_consults', '{}')).toBe('用户还没有历史咨询对话。')
    expect(await tools.run('get_consult', '{"id":99}')).toContain('找不到编号为 99')
    expect(await tools.run('get_scan', '{"id":42}')).toContain('找不到编号为 42')
    expect(await tools.run('nutrient_reference', '{"name":"不存在的营养素X"}')).toContain('未收录「不存在的营养素X」')
  })

  it('nutrient_reference 命中本地 NRV 表', async () => {
    const { tools } = await openTools()
    const out = await tools.run('nutrient_reference', '{"name":"钠"}')
    expect(out).toContain('钠')
    expect(out).toContain('NRV')
    expect(out).toContain('GB 28050-2011')
  })

  it('lookup_additive 与 lookup_advisor_knowledge 对未知关键词给出回退说明', async () => {
    const { tools } = await openTools()
    const additive = await tools.run('lookup_additive', '{"name":"完全不存在的添加剂ZZZ"}')
    expect(additive).toContain('未收录')
    expect(additive).toContain('完全不存在的添加剂ZZZ')
    const adv = await tools.run('lookup_advisor_knowledge', '{"query":"完全不存在的主题ZZZ"}')
    expect(adv).toContain('未收录')
  })

  it('list_scans 按类型过滤并输出扫描批次行，get_scan 返回完整文字', async () => {
    const { db, tools } = await openTools()
    const now = Date.now()
    const raw = '营养成分表\n能量 800kJ 10%\n钠 400mg 20%'
    const id = db.history.insert({
      createdAt: now,
      title: '原味饼干',
      rawText: raw,
      verdictLevel: 'info',
      verdictTitle: '大体可以',
      verdictSummary: '本地规则通过',
      energyKJ: 800,
      sodiumMg: 400,
      sugarG: 3.5,
      kind: 'nutrition',
      source: 'manual',
    })
    const out = await tools.run('list_scans', '{"limit":5,"kind":"nutrition"}')
    expect(out).toContain(`#${id}`)
    expect(out).toContain('原味饼干')
    expect(out).toContain('营养表')
    expect(out).toContain('每100g 能量800kJ 钠400mg 糖3.5g')
    expect(await tools.run('list_scans', '{"kind":"ingredients"}')).toBe('没有扫描记录。')
    const full = await tools.run('get_scan', JSON.stringify({ id }))
    expect(full).toContain('原味饼干')
    expect(full).toContain('本地规则通过')
    expect(full).toContain('能量 800kJ')
  })

  it('list_meals / get_day_diet 查询当天餐食并按日期窗口校验', async () => {
    const { db, tools } = await openTools()
    const day = new Date(2026, 11, 20, 12, 0, 0).getTime()
    db.meal.insert({
      eatenAt: day,
      mealType: '午餐',
      itemsJson: '[]',
      source: 'manual',
      createdAt: day,
    })
    const date = '2026-12-20'
    const list = await tools.run('list_meals', JSON.stringify({ date }))
    expect(list).toContain('2026-12-20')
    expect(list).toContain('午餐')
    const invalid = await tools.run('get_day_diet', JSON.stringify({ from: '2026-12-20' }))
    expect(invalid.length).toBeGreaterThan(0)
    expect(invalid).toMatch(/to|成对|日期/)
  })
})

describe('AgentTools 写入确认流', () => {
  it('save_memory 校验分类与内容，合法时回调待确认候选', async () => {
    const seen: Array<[string, string]> = []
    const { tools } = await openTools({ onMemoryCandidate: (c, t) => seen.push([c, t]) })
    expect(await tools.run('save_memory', '{"category":"bad","content":"x"}')).toContain('分类无效')
    expect(await tools.run('save_memory', '{"category":"health","content":"   "}')).toBe('内容为空，未保存。')
    expect(seen).toHaveLength(0)
    const ok = await tools.run('save_memory', '{"category":"allergy","content":"对花生过敏"}')
    expect(ok).toContain('已提请用户确认')
    expect(seen).toEqual([['allergy', '对花生过敏']])
  })

  it('没有回调时 save_memory 回退存储不可用文案', async () => {
    const { tools } = await openTools({ onMemoryCandidate: undefined })
    expect(await tools.run('save_memory', '{"category":"allergy","content":"对花生过敏"}')).toBe('当前没有可用的记忆存储。')
  })

  it('update_memory / delete_memory 依赖用户确认，拒绝时保持原样，确认后生效', async () => {
    const name = `nutrilens-agenttools-mem-${Date.now()}-${seq++}`
    const db = await AppDatabase.open({ databaseName: name })
    opened.push({ db, name })
    const repo = new MemoryRepository(db.memory)
    const entry = repo.remember('health', '血压偏高', 'user')
    let allow = false
    const asks: Array<[string, string]> = []
    const tools = new AgentTools({
      historyDao: db.history,
      memoryRepo: repo,
      onConfirmWrite: async (title, detail) => {
        asks.push([title, detail])
        return allow
      },
    })
    const updated = await tools.run('update_memory', JSON.stringify({ id: entry.id, content: '血压偏高，需要少盐' }))
    expect(updated).toContain('用户没有确认修改')
    expect(repo.memories()[0].content).toBe('血压偏高')
    allow = true
    const updated2 = await tools.run('update_memory', JSON.stringify({ id: entry.id, content: '血压偏高，需要少盐' }))
    expect(updated2).toContain(`已更新 #${entry.id}`)
    expect(repo.memories()[0].content).toBe('血压偏高，需要少盐')
    const listed = await tools.run('list_memories', '{}')
    expect(listed).toContain(`#${entry.id}`)
    expect(listed).toContain('血压偏高，需要少盐')
    const removed = await tools.run('delete_memory', JSON.stringify({ id: entry.id }))
    expect(removed).toContain(`已删除 #${entry.id}`)
    expect(repo.memories()).toHaveLength(0)
    expect(asks.length).toBe(3)
    expect(asks[0][0]).toContain('修改记忆')
    expect(asks[2][0]).toContain('删除记忆')
    expect(await tools.run('update_memory', '{"id":999,"content":"x"}')).toContain('没有找到 #999')
  })

  it('save_standard 校验标准号与必填字段，确认后才写入本地标准库', async () => {
    const name = `nutrilens-agenttools-std-${Date.now()}-${seq++}`
    const db = await AppDatabase.open({ databaseName: name })
    opened.push({ db, name })
    let allow = false
    const tools = new AgentTools({
      historyDao: db.history,
      customStandardDao: db.customStandard,
      onConfirmWrite: async () => allow,
    })
    expect(await tools.run('save_standard', '{"code":""}')).toBe('请提供标准号。')
    expect(await tools.run('save_standard', '{"code":"NOT-A-CODE","title":"t"}')).toContain('不像有效的标准号')
    const args = {
      code: 'GB/T 1354',
      title: '大米',
      category: '主食与烘焙',
      scope: '食用稻谷加工的大米',
      key_points: '碎米率≤15%；加工精度为精碾',
      sources: '国家标准全文公开系统',
    }
    expect(await tools.run('save_standard', JSON.stringify({ ...args, title: '' }))).toContain('都需要填写')
    expect(await tools.run('save_standard', JSON.stringify(args))).toContain('用户没有确认写入')
    expect(db.customStandard.all()).toHaveLength(0)
    allow = true
    const ok = await tools.run('save_standard', JSON.stringify(args))
    expect(ok).toContain('已写入本地标准库')
    const rows = db.customStandard.all()
    expect(rows).toHaveLength(1)
    expect(rows[0].code).toBe('GB/T 1354')
    expect(rows[0].title).toBe('大米')
    expect(rows[0].keyPointsJson).toContain('碎米率')
    expect(rows[0].sourcesJson).toContain('国家标准全文公开系统')
  })
})

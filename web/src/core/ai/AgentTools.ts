/* [INPUT]: 依赖 ../data 的 DAO 与实体类型、../data/CustomStandards 等，../logic/MealDietQuery、../ai/ConsultDigest、../ai/ToolText、../engine 的知识库与规则
 * [OUTPUT]: 导出 AgentTools 类（AiLocalToolProvider）与 AgentToolsDeps：15 个本地工具的定义、用途白名单与精简文本结果（不含 ask_user_question）
 * [POS]: src/core/ai 的本地工具提供者，对应 Android ai/AgentTools.kt；通过构造注入 DAO/回调，不反向引用 app 层
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/ai/CLAUDE.md
 */
import type { AiLocalToolProvider } from './AiClient'
import { ConsultChatCodec } from './ConsultChatCodec'
import { ConsultDigest } from './ConsultDigest'
import { ToolText } from './ToolText'
import type { BodyMetricDao, ConsultSessionDao, CustomStandardDao, HistoryDao, MealDao, WaterDao } from '../data/AppDatabase'
import type { HistoryEntity } from '../data/Entities'
import { MEMORY_STATUS } from '../data/Entities'
import type { MemoryEntity } from '../data/Entities'
import type { MemoryRepository } from '../data/MemoryRepository'
import { ScanSessions } from '../data/ScanSessions'
import { MealDietQuery } from '../logic/MealDietQuery'
import { AdditiveLibrary } from '../engine/Additives'
import { AdvisorKnowledgeLibrary } from '../engine/AdvisorKnowledge'
import { DietGroupRules } from '../engine/DietQuality'
import type { SpecialGroup } from '../engine/DietQuality'
import { FoodFrequencyGuard, type FoodFrequencyReport } from '../engine/FoodFrequencyGuard'
import { FoodHerbSafety } from '../engine/FoodHerbSafety'
import { FoodStandardLibrary, fullCode } from '../engine/FoodStandards'
import { HealthProfile } from '../engine/HealthProfile'
import { MemoryCategory } from '../engine/Memory'
import type { MemoryEntry } from '../engine/Memory'
import { NUTRIENTS } from '../engine/NutritionData'

type Args = Record<string, unknown>

/** 本地工具的运行依赖；未提供的 dao 按 Android 的空依赖回退文案处理。 */
export interface AgentToolsDeps {
  historyDao: HistoryDao
  memoryRepo?: MemoryRepository | null
  /** 模型想记住一条用户信息时回调给界面，由界面请用户确认。 */
  onMemoryCandidate?: (category: string, content: string) => void
  consultDao?: ConsultSessionDao | null
  customStandardDao?: CustomStandardDao | null
  mealDao?: MealDao | null
  waterDao?: WaterDao | null
  bodyMetricDao?: BodyMetricDao | null
  /** 读取近期食物重复频次报告（供 get_food_frequency 工具返回）。 */
  getFoodFrequencyReport?: () => FoodFrequencyReport | null
  /** 读取当前进食节律配置（用于 get_day_diet 与当日规律评估保持口径一致）。 */
  getEatingSchedule?: () => import('../engine/EatingMethod').EatingScheduleInput | null
  /** 写操作前请用户确认；未提供时一律按拒绝处理。 */
  onConfirmWrite?: (title: string, detail: string) => Promise<boolean>
}

const TOOL_NAMES = [
  'list_scans', 'get_scan', 'lookup_additive', 'lookup_standard', 'lookup_advisor_knowledge',
  'lookup_food_herb_safety', 'get_food_frequency', 'list_body_metrics',
  'nutrient_reference', 'save_memory', 'list_memories', 'update_memory', 'delete_memory',
  'list_consults', 'get_consult', 'save_standard', 'list_meals', 'get_day_diet',
] as const

const NUTRITION_NAMES = [
  'nutrient_reference', 'lookup_advisor_knowledge', 'lookup_food_herb_safety', 'get_food_frequency',
  'list_body_metrics', 'list_scans', 'get_scan', 'list_meals',
  'get_day_diet', 'save_memory', 'list_memories', 'update_memory', 'delete_memory',
]
const INGREDIENT_NAMES = [
  'lookup_additive', 'lookup_standard', 'lookup_food_herb_safety', 'save_standard', 'get_scan', 'save_memory', 'list_memories',
]
const GENERAL_NAMES = [
  'list_consults', 'get_consult', 'list_scans', 'get_scan', 'list_meals', 'get_day_diet',
  'get_food_frequency', 'list_body_metrics',
  'lookup_additive', 'lookup_standard', 'lookup_food_herb_safety', 'save_standard', 'lookup_advisor_knowledge',
  'nutrient_reference', 'save_memory', 'list_memories',
]

function prop(type: string, description: string): Record<string, unknown> {
  return { type, description }
}

function fn(
  name: string,
  description: string,
  properties: Record<string, unknown>,
  required: string[] = [],
): Record<string, unknown> {
  const parameters: Record<string, unknown> = { type: 'object', properties }
  if (required.length > 0) parameters.required = required
  return { type: 'function', function: { name, description, parameters } }
}

function mealRangeProps(): Record<string, unknown> {
  return {
    date: prop('string', '单日，格式 YYYY-MM-DD；与 from/to、days 三选一，缺省为今天'),
    from: prop('string', '区间起点，格式 YYYY-MM-DD；须与 to 成对，最多 31 天'),
    to: prop('string', '区间终点，格式 YYYY-MM-DD；须与 from 成对'),
    days: prop('integer', '含今天在内的最近 N 天，1–31；查近一周用 7'),
  }
}

function buildSpecs(): Record<string, unknown>[] {
  return [
    fn('list_scans', '列出用户最近的食品扫描记录（营养成分表/配料表），含编号、日期、名称、本地评级和关键数值。用户问到自己吃过/扫过的东西、要比较几款食品、或想整体看饮食时使用。', {
      limit: prop('integer', '返回条数，默认 10，最多 30'),
      kind: prop('string', 'nutrition | ingredients | all，默认 all'),
    }),
    fn('get_scan', '读取某条扫描记录的完整标签文字（营养成分或配料）。先用 list_scans 拿到编号。', {
      id: prop('integer', '记录编号'),
    }, ['id']),
    fn('lookup_additive', '查本地食品添加剂库：类别、作用、ADI、使用说明、安全提示、敏感人群、依据。支持中文名、别名或 INS 编号。', {
      name: prop('string', '添加剂名称或 INS 编号'),
    }, ['name']),
    fn('lookup_standard', '查本地食品标准库：标准号、名称、性质（强制/推荐/企业）、适用范围、关键要求、等级、选购建议与依据。支持标准号（如 GB 25190、GB/T 1354）、名称或品类（如 纯牛奶、酱油）。', {
      query: prop('string', '标准号、标准名称或产品品类'),
    }, ['query']),
    fn('save_standard', '把已联网核对过的食品标准写入本地标准库（内置目录覆盖不到的细分品类、地方标准或更新版本）。只在用户想了解某个标准、且你确认了标准号与关键要求时调用；具体限值不确定就写进 key_points 的说明里，不要编造。', {
      code: prop('string', '标准号，如 GB 25190、GB/T 1354、DBS52/056'),
      title: prop('string', '标准名称'),
      category: prop('string', '品类，如 乳制品/主食与烘焙/调味品/饮料与饮用水'),
      scope: prop('string', '适用范围，一句话'),
      key_points: prop('string', '关键要求，用；分隔，2–5 条，尽量写具体限值或条件'),
      grades: prop('string', '等级或分类说明，可为空'),
      how_to_pick: prop('string', '选购建议，讲区别、不打分'),
      year: prop('string', '版本年份，可为空'),
      related: prop('string', '相关标准号，用；分隔，可为空'),
      sources: prop('string', '依据来源，用；分隔，可为空'),
    }, ['code', 'title', 'category', 'scope', 'key_points']),
    fn('nutrient_reference', '查营养素参考值（GB 28050-2011 附录 A 的 NRV），用于换算 NRV% 或比较含量。', {
      name: prop('string', '营养素名称，如 钠、膳食纤维、维生素C'),
    }, ['name']),
    fn('lookup_advisor_knowledge', '查本地营养顾问知识库：饮食流派（东方健康膳食/地中海/DASH/MIND/北欧/控碳/生酮/轻断食/素食/高蛋白/抗炎/低FODMAP/孕期等）、中式风味补偿、传统体感科学解释、生活方式、常见问答与《中国居民膳食指南》要点。谈这些话题必须先查再答；本地没有或要最新数值再联网。', {
      query: prop('string', '流派名、生活方式主题、指南关键词，如 东方健康膳食、生酮、地中海、减盐、上火、食用油、睡眠'),
    }, ['query']),
    fn('lookup_food_herb_safety', '查本地「药食同源（国家卫健委食药物质目录，如山药/陈皮/枸杞/红枣/甘草/薏米等）」的入菜做法、现代营养与用药禁忌，以及家庭餐桌食安红线（农残清洗、剩菜2小时冷藏、木耳泡发、四季豆熟透、厨房用油轮换、隐形钠）。', {
      query: prop('string', '食药物质名或家庭食安关键词，如 山药、陈皮、甘草、木耳、隔夜菜、食用油'),
    }, ['query']),
    fn('get_food_frequency', '查看用户近 14 天常吃食物的重复频次分析：区分「需注意别养成高频习惯」「单一重复建议换花样」「可以放心多吃的安心好食材」。问最近是不是老吃一样东西、哪些吃太频、哪些可以多吃时调用。', {}),
    fn('list_body_metrics', '读取用户在「身体指标」里记录的体重、腰围、血压、空腹血糖、尿酸最新读数、变化趋势与最近明细。结合身体变化调整饮食建议时调用。', {
      limit: prop('integer', '返回最近记录条数，默认 15，最多 30'),
    }),
    fn('save_memory', '把用户长期有效的信息记下来，以后回答和扫描提醒都会用到。只在用户明确说出自己的基本信息、疾病/忌口、饮食目标、过敏、饮食限制、家人情况，或反复关心同一个问题时调用；一次只记一条，内容用一句简短的中文陈述，不要把临时话题或一次性的食物记下来。', {
      category: prop('string', 'profile（年龄/性别/身高体重/职业/地区/家庭构成）、health（疾病/忌口）、goal（饮食目标）、knowledge（反复问的知识）、allergy（过敏与不耐受）、stage（孕期/哺乳/年龄阶段）、diet（素食/清真/口味）、family（家人）'),
      content: prop('string', '一句话，例如「高血压，需要少盐」'),
    }, ['category', 'content']),
    fn('update_memory', '修改一条已有记忆的内容（先用 list_memories 拿到编号）。只在用户指出记错、要改说法时使用；改完保持一条一句的中性陈述。', {
      id: prop('integer', '记忆条目编号，来自 list_memories 的 #编号'),
      content: prop('string', '改后的内容'),
    }, ['id', 'content']),
    fn('delete_memory', '删除一条记忆条目。只在用户明确说「别记这个」「删掉」时使用；不确定时先问用户。', {
      id: prop('integer', '记忆条目编号，来自 list_memories 的 #编号'),
    }, ['id']),
    fn('list_memories', '列出用户当前所有有效的记忆条目。需要确认自己知道什么、或要更新旧记忆前先查。', {}),
    fn('list_consults', '列出用户最近的健康咨询对话历史（编号、时间、标题、首句提问）。用户提到以前问过/聊过什么时使用；要具体内容再用 get_consult。', {
      limit: prop('integer', '返回条数，默认 8，最多 20'),
    }),
    fn('get_consult', '读取某次咨询对话的详情摘要（问答要点）。先用 list_consults 拿到编号。', {
      id: prop('integer', '对话编号'),
    }, ['id']),
    fn('list_meals', '列出用户本地餐食记录（餐次、食物名与分类、饮水），按日分组。系统消息里的【今日饮食】只覆盖今天；问昨天、某天或近几天时必须调用本工具。参数优先级：from+to > date > days > 今天。查近一周用 days=7 一次取齐，不要按天连调。不含热量。', mealRangeProps()),
    fn('get_day_diet', '读取某日或一段日期的膳食结构摘要（多样性、需注意维度、特定人群关注；多日时含亮点/需注意/建议与分日一行）。问「今天吃得怎么样」「上周结构」时用。参数与 list_meals 相同：from+to > date > days > 今天。不含热量。', mealRangeProps()),
  ]
}

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function fmtDate(ms: number, withYear: boolean, padMonth = true): string {
  const d = new Date(ms)
  const month = padMonth ? pad2(d.getMonth() + 1) : String(d.getMonth() + 1)
  const day = pad2(d.getDate())
  const hm = `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
  if (withYear) return `${d.getFullYear()}-${month}-${day} ${hm}`
  return `${month}-${day} ${hm}`
}

function fmtScanDay(ms: number): string {
  const d = new Date(ms)
  return `${d.getMonth() + 1}月${d.getDate()}日 ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

function encodeList(list: string[]): string {
  return JSON.stringify(list)
}

function splitList(value: string): string[] {
  return value.split(/[；;\n]/).map((s) => s.trim()).filter((s) => s !== '')
}

function optString(a: Args, key: string, fallback = ''): string {
  const v = a[key]
  if (typeof v === 'string') return v
  if (typeof v === 'number' && Number.isFinite(v)) return String(v)
  if (typeof v === 'boolean') return String(v)
  return fallback
}

function optInt(a: Args, key: string, fallback: number): number {
  const v = a[key]
  if (typeof v === 'number' && Number.isFinite(v)) return Math.trunc(v)
  if (typeof v === 'string' && v.trim() !== '') {
    const n = Number(v.trim())
    if (Number.isFinite(n)) return Math.trunc(n)
  }
  return fallback
}

/**
 * App 提供给模型的本地工具：模型需要用户数据或本地知识库时自己去取，不必把全部记录塞进上下文。
 * 与 Android AgentTools 对齐的 15 个工具；结构化提问 ask_user_question 由 AiClient 处理。
 */
export class AgentTools implements AiLocalToolProvider {
  private readonly specs = buildSpecs()
  private readonly names: ReadonlySet<string> = new Set(TOOL_NAMES)

  constructor(private readonly deps: AgentToolsDeps) {}

  namesFor(purpose: string): string[] {
    switch (purpose) {
      case 'consult_nutrition':
        return [...NUTRITION_NAMES]
      case 'consult_ingredients':
        return [...INGREDIENT_NAMES]
      case 'consult_general':
        return [...GENERAL_NAMES]
      default:
        return [...this.names]
    }
  }

  specsFor(purpose: string): unknown[] {
    const allow = new Set(this.namesFor(purpose))
    return this.specs.filter((spec) => {
      const f = spec.function as { name: string }
      return allow.has(f.name)
    })
  }

  handles(purpose: string, name: string): boolean {
    return this.namesFor(purpose).includes(name)
  }

  async run(name: string, argsJson: string): Promise<string> {
    let a: Args = {}
    try {
      const parsed: unknown = JSON.parse(argsJson)
      if (typeof parsed === 'object' && parsed !== null && !Array.isArray(parsed)) a = parsed as Args
    } catch {
      a = {}
    }
    try {
      switch (name) {
        case 'list_scans':
          return this.listScans(Math.min(30, Math.max(1, optInt(a, 'limit', 10))), optString(a, 'kind', 'all'))
        case 'get_scan':
          return this.getScan(optInt(a, 'id', -1))
        case 'lookup_additive':
          return this.lookupAdditive(optString(a, 'name'))
        case 'lookup_standard':
          return this.lookupStandard(optString(a, 'query'))
        case 'lookup_advisor_knowledge':
          return this.lookupAdvisorKnowledge(optString(a, 'query'))
        case 'lookup_food_herb_safety':
          return ToolText.clipWithNotice(FoodHerbSafety.lookupForAgent(optString(a, 'query')), 1400)
        case 'get_food_frequency':
          return this.getFoodFrequency()
        case 'list_body_metrics':
          return this.listBodyMetrics(Math.min(30, Math.max(1, optInt(a, 'limit', 15))))
        case 'nutrient_reference':
          return this.nutrientRef(optString(a, 'name'))
        case 'save_memory':
          return this.saveMemory(optString(a, 'category'), optString(a, 'content'))
        case 'list_memories':
          return this.listMemories()
        case 'update_memory':
          return await this.updateMemory(optInt(a, 'id', -1), optString(a, 'content'))
        case 'delete_memory':
          return await this.deleteMemory(optInt(a, 'id', -1))
        case 'list_consults':
          return this.listConsults(Math.min(20, Math.max(1, optInt(a, 'limit', 8))))
        case 'get_consult':
          return this.getConsult(optInt(a, 'id', -1))
        case 'save_standard':
          return await this.saveStandard(a)
        case 'list_meals':
          return this.listMeals(a)
        case 'get_day_diet':
          return this.getDayDiet(a)
        default:
          return `未知工具：${name}`
      }
    } catch (e) {
      return `工具执行失败：${e instanceof Error ? e.message : String(e)}`
    }
  }

  private mealRangePropsFor(a: Args): { date: string | null; from: string | null; to: string | null; days: number | null } {
    const date = optString(a, 'date').trim()
    const from = optString(a, 'from').trim()
    const to = optString(a, 'to').trim()
    const days = Object.prototype.hasOwnProperty.call(a, 'days') ? optInt(a, 'days', 0) : null
    return { date: date === '' ? null : date, from: from === '' ? null : from, to: to === '' ? null : to, days }
  }

  private resolveMealWindow(a: Args): ReturnType<typeof MealDietQuery.resolve> {
    const r = this.mealRangePropsFor(a)
    return MealDietQuery.resolve(r.date, r.from, r.to, r.days)
  }

  private dietGroupsFromMemory(): Set<SpecialGroup> {
    const repo = this.deps.memoryRepo
    if (!repo) return new Set<SpecialGroup>()
    const active = repo.allActive().filter((it) => it.status === MEMORY_STATUS.ACTIVE)
    const entries: MemoryEntry[] = active.map((it) => ({
      id: it.id,
      category: it.category,
      content: it.content,
      firstSeenAt: it.firstSeenAt,
      lastSeenAt: it.lastSeenAt,
      mentions: it.mentions,
    }))
    return DietGroupRules.detect(entries)
  }

  private listScans(limit: number, kind: string): string {
    const all = this.deps.historyDao.observeAll()
    const rows = all
      .filter((it) => {
        if (kind === 'nutrition') return it.kind !== 'ingredients'
        if (kind === 'ingredients') return it.kind === 'ingredients'
        return true
      })
      .slice(0, limit)
    if (rows.length === 0) return '没有扫描记录。'
    const sessions = ScanSessions.group(rows)
    const lines: string[] = [`共 ${all.length} 条记录，最近 ${rows.length} 条，按扫描批次分组：`]
    for (const s of sessions) {
      lines.push(`【${ScanSessions.title(s)}，${s.items.length} 件】`)
      for (const h of s.items) lines.push(scanLine(h))
    }
    return lines.join('\n').trim()
  }

  private getScan(id: number): string {
    const h = this.deps.historyDao.observeAll().find((it) => it.id === id)
    if (!h) return `找不到编号为 ${id} 的记录。`
    return [
      scanLine(h, true),
      `本地判断：${h.verdictTitle} —— ${h.verdictSummary}`,
      '标签文字：',
      ToolText.clipWithNotice(h.rawText, 1500),
    ].join('\n')
  }

  private lookupAdditive(q: string): string {
    if (q.trim() === '') return '请提供添加剂名称。'
    const hits = AdditiveLibrary.search(q).slice(0, 2)
    if (hits.length === 0) return `本地添加剂库未收录「${q}」。需要时可联网检索。`
    return hits.map((d) => {
      const out: string[] = []
      let head = `${d.name}`
      if (d.ins.trim() !== '') head += `（INS ${d.ins}）`
      head += `：${d.category}；${d.function}`
      out.push(head)
      out.push(`ADI：${d.adi}`)
      if (d.useNote.trim() !== '') out.push(`使用：${d.useNote}`)
      if (d.safetyNote.trim() !== '') out.push(`安全：${d.safetyNote}`)
      if (d.sensitiveGroups.length > 0) out.push(`敏感人群：${d.sensitiveGroups.join('、')}`)
      out.push(`依据：${d.sources.join('；')}`)
      return out.join('\n')
    }).join('\n\n')
  }

  private lookupStandard(q: string): string {
    if (q.trim() === '') return '请提供标准号、名称或品类。'
    const enterprise = FoodStandardLibrary.enterpriseNote(q)
    const hits = FoodStandardLibrary.search(q, 3)
    if (hits.length === 0) {
      return enterprise ?? `本地食品标准库未收录「${q}」。可以说明这是标准号还是品类；如果用户想了解，可联网核对官方来源后调用 save_standard 写入本地库。`
    }
    const parts: string[] = []
    if (enterprise !== null) parts.push(enterprise)
    const blocks = hits.map((d) => {
      const out: string[] = []
      out.push(`${fullCode(d)} ${d.title}（${d.kind}，${d.category}）`)
      out.push(`范围：${d.scope}`)
      if (d.keyPoints.length > 0) out.push(`关键要求：${d.keyPoints.join('；')}`)
      if (d.grades.trim() !== '') out.push(`等级/分类：${d.grades}`)
      if (d.howToPick.trim() !== '') out.push(`怎么挑：${d.howToPick}`)
      if (d.related.length > 0) out.push(`相关：${d.related.join('、')}`)
      if (d.pending.trim() !== '') out.push(`待核对：${d.pending}`)
      out.push(`依据：${d.sources.join('；')}`)
      return out.join('\n')
    })
    parts.push(blocks.join('\n\n'))
    return parts.join('\n')
  }

  private lookupAdvisorKnowledge(q: string): string {
    if (q.trim() === '') return '请提供流派名、生活方式主题或指南关键词，例如：生酮、地中海、轻断食、睡眠、控盐、膳食指南。'
    const hits = AdvisorKnowledgeLibrary.search(q, 3)
    if (hits.length === 0) {
      return `本地顾问知识库未收录「${q}」。可换关键词再查；若涉及最新限量或本库没有的专题，再用 web_search 限定权威站点核对。`
    }
    return AdvisorKnowledgeLibrary.formatHits(hits)
  }

  private nutrientRef(q: string): string {
    const n = q.trim()
    const defs = Object.values(NUTRIENTS)
    const lower = n.toLowerCase()
    let d = defs.find((it) => it.name === n || it.key.toLowerCase() === lower)
    if (!d) {
      d = defs.find((it) => it.name.includes(n) || n.includes(it.name) ||
        it.aliases.some((a) => a.includes(n) || n.includes(a)))
    }
    if (!d) return `未收录「${q}」的参考值。`
    const nrv = d.nrv !== null
      ? `NRV ${numberText(d.nrv)}${d.nrvUnit}（GB 28050-2011 附录 A）`
      : 'GB 28050-2011 未设 NRV'
    return `${d.name}：${nrv}`
  }

  private saveMemory(category: string, content: string): string {
    const cat = category.trim()
    const text = content.trim()
    if (!MemoryCategory.all.includes(cat)) {
      return '分类无效，请使用 profile / health / goal / knowledge / allergy / stage / diet / family 之一。'
    }
    if (text === '') return '内容为空，未保存。'
    const hook = this.deps.onMemoryCandidate
    if (!hook) return '当前没有可用的记忆存储。'
    hook(cat, text.slice(0, 80))
    return '已提请用户确认（5 秒内可撤销），确认后这条记忆才会生效。'
  }

  private listMemories(): string {
    const repo = this.deps.memoryRepo
    if (!repo) return '当前没有可用的记忆存储。'
    const all = repo.allActive()
    if (all.length === 0) return '用户还没有任何记忆。'
    return all.map((it) => `#${it.id} [${MemoryCategory.label(it.category)}] ${it.content}（共 ${it.mentions} 次）`).join('\n')
  }

  private async confirmWrite(title: string, detail: string): Promise<boolean> {
    const cb = this.deps.onConfirmWrite
    if (!cb) return false
    return await cb(title, detail).catch(() => false)
  }

  private async updateMemory(id: number, content: string): Promise<string> {
    const repo = this.deps.memoryRepo
    if (!repo) return '当前没有可用的记忆存储。'
    const text = content.trim()
    if (text === '') return '内容为空，未修改。'
    const old = repo.allActive().find((it) => it.id === id)
    if (!old) return `没有找到 #${id}，先用 list_memories 查一下编号。`
    const ok = await this.confirmWrite(`修改记忆 #${id}`, `原：「${clip(old.content, 60)}」\n新：「${clip(text, 60)}」`)
    if (!ok) return `用户没有确认修改，#${id} 保持原样。`
    repo.updateContent(id, clip(text, 120))
    return `已更新 #${id}。`
  }

  private async deleteMemory(id: number): Promise<string> {
    const repo = this.deps.memoryRepo
    if (!repo) return '当前没有可用的记忆存储。'
    const entry = repo.allActive().find((it) => it.id === id)
    if (!entry) return `没有找到 #${id}，先用 list_memories 查一下编号。`
    const ok = await this.confirmWrite(`删除记忆 #${id}`, `「${clip(entry.content, 80)}」\n删除后无法恢复。`)
    if (!ok) return `用户没有确认删除，#${id} 仍在。`
    repo.delete(id)
    return `已删除 #${id}。`
  }

  private listConsults(limit: number): string {
    const dao = this.deps.consultDao
    if (!dao) return '当前没有可用的咨询记录。'
    const all = dao.observeAll()
    if (all.length === 0) return '用户还没有历史咨询对话。'
    const lines = [`共 ${all.length} 个咨询对话，最近 ${Math.min(limit, all.length)} 个（详情用 get_consult）：`]
    for (const s of all.slice(0, limit)) {
      const msgs = ConsultChatCodec.decode(s.messagesJson)
      lines.push(`#${s.id} ${fmtDate(s.updatedAt, false)} ${s.title}｜首问：${ConsultDigest.firstQuestion(msgs)}`)
    }
    return lines.join('\n').trim()
  }

  private getConsult(id: number): string {
    const dao = this.deps.consultDao
    if (!dao) return '当前没有可用的咨询记录。'
    const s = dao.observeAll().find((it) => it.id === id)
    if (!s) return `找不到编号为 ${id} 的咨询对话。`
    const msgs = ConsultChatCodec.decode(s.messagesJson)
    const detail = ConsultDigest.detail(msgs)
    return `【咨询 #${s.id}｜${s.title}】\n${detail.trim() === '' ? '（没有可读内容）' : detail}`
  }

  private async saveStandard(a: Args): Promise<string> {
    const dao = this.deps.customStandardDao
    if (!dao) return '当前没有可用的标准库。'
    const raw = optString(a, 'code').trim()
    if (raw === '') return '请提供标准号。'
    if (!FoodStandardLibrary.isValidCode(raw)) {
      return `「${raw}」不像有效的标准号（应形如 GB 25190、GB/T 1354、DBS52/056、Q/XXX）。`
    }
    const code = FoodStandardLibrary.normalize(raw)
    const title = optString(a, 'title').trim()
    const scope = optString(a, 'scope').trim()
    const category = optString(a, 'category').trim()
    if (title === '' || scope === '' || category === '') return '标题、品类、适用范围都需要填写。'
    const ok = await this.confirmWrite('写入本地标准库', `${code} ${title}\n写入后会像内置条目一样在「食品标准百科」里展示。`)
    if (!ok) return '用户没有确认写入，标准库未改动。'
    const kind = optString(a, 'kind').trim()
    const entity = {
      code,
      year: optString(a, 'year').trim(),
      title,
      category,
      kind: kind === '' ? '国家标准' : kind,
      scope,
      keyPointsJson: encodeList(splitList(optString(a, 'key_points'))),
      grades: optString(a, 'grades').trim(),
      howToPick: optString(a, 'how_to_pick').trim(),
      relatedJson: encodeList(splitList(optString(a, 'related'))),
      sourcesJson: encodeList(splitList(optString(a, 'sources'))),
      createdAt: Date.now(),
    }
    dao.insert(entity)
    return `已写入本地标准库：${code} ${title}。之后用户可以直接在「食品标准百科」里查到。`
  }

  private listMeals(a: Args): string {
    const dao = this.deps.mealDao
    if (!dao) return '当前没有可用的餐食记录。'
    const resolved = this.resolveMealWindow(a)
    if (resolved.kind === 'err') return resolved.message
    const w = resolved.window
    const meals = dao.observeBetween(w.startInclusive, w.endExclusive)
    const water = this.deps.waterDao?.observeBetween(w.startInclusive, w.endExclusive) ?? []
    return MealDietQuery.formatList(w, meals, MealDietQuery.waterMlByDay(water))
  }

  private getDayDiet(a: Args): string {
    const dao = this.deps.mealDao
    if (!dao) return '当前没有可用的餐食记录。'
    const resolved = this.resolveMealWindow(a)
    if (resolved.kind === 'err') return resolved.message
    const w = resolved.window
    const meals = dao.observeBetween(w.startInclusive, w.endExclusive)
    const water = this.deps.waterDao?.observeBetween(w.startInclusive, w.endExclusive) ?? []
    const groups = this.dietGroupsFromMemory()
    return MealDietQuery.formatDiet(w, meals, MealDietQuery.waterMlByDay(water), groups, Date.now(), this.deps.getEatingSchedule?.() ?? null)
  }

  private getFoodFrequency(): string {
    const report = this.deps.getFoodFrequencyReport?.() ?? null
    if (report === null || report.totalMeals === 0) {
      return '近期还没有足够的餐食记录用于频次分析。引导用户先记录几餐，同时可说明「非淀粉深色蔬菜、菌菇、清蒸鱼虾、原生豆制品、无糖奶与淡茶」平时多吃一点没问题。'
    }
    const text = FoodFrequencyGuard.digest(report)
    const generousTips = FoodFrequencyGuard.generousGuides()
      .map((g) => `- ${g.title}（${g.examples}）`)
      .join('\n')
    return ToolText.clipWithNotice(`${text}\n\n【可放心多吃的常见基础食材】\n${generousTips}`, 1400)
  }

  private listBodyMetrics(limit: number): string {
    const dao = this.deps.bodyMetricDao
    if (!dao) return '当前没有可用的身体指标记录。'
    const readings = dao.observeAll()
    return ToolText.clipWithNotice(HealthProfile.formatBodyMetricsForTool(readings, limit), 1400)
  }
}

function clip(text: string, max: number): string {
  return text.length <= max ? text : text.slice(0, max)
}

function numberText(n: number): string {
  if (!Number.isFinite(n)) return String(n)
  if (Number.isInteger(n)) return String(n)
  return n.toFixed(6).replace(/0+$/, '').replace(/\.$/, '')
}

function scanLine(h: HistoryEntity, withDay = false): string {
  const date = withDay ? fmtScanDay(h.createdAt) : fmtDate(h.createdAt, false)
  if (h.kind === 'ingredients') {
    return `#${h.id} ${date} 配料表｜${h.title}｜${h.verdictTitle}｜${h.subtitle}`
  }
  return `#${h.id} ${date} 营养表｜${h.title}｜${h.verdictTitle}｜每100g 能量${h.energyKJ}kJ 钠${h.sodiumMg}mg 糖${h.sugarG.toFixed(1)}g`
}

/** 供测试检查：15 个工具的基准名。 */
export const AGENT_TOOL_NAMES: readonly string[] = [...TOOL_NAMES]
export type { MemoryEntity }

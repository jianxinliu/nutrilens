/**
 * 用户记忆的本地规则模块。
 *
 * 只做「根据用户自己记录过的信息，在扫描食品时给出提示」，不提供医疗建议。
 * 判断依据主要取自 MemoryEntry.content 的关键词，分类只作补充：
 * 过敏类提醒还要求内容明确表达过敏/不耐/禁忌（或分类为 allergy），避免把「早餐喝牛奶」当成牛奶过敏；
 * FAMILY 分类描述的是家人，不参与针对本人的提醒。
 */

export const MemoryCategory = {
  PROFILE: 'profile', // 用户基本信息：年龄、性别、身高体重、职业等
  HEALTH: 'health', // 健康状况：高血压要少盐、痛风、糖尿病
  GOAL: 'goal', // 饮食目标：减脂、增肌、备孕
  KNOWLEDGE: 'knowledge', // 反复问过的知识
  ALLERGY: 'allergy', // 过敏与不耐受
  STAGE: 'stage', // 身体阶段：孕期、哺乳期、儿童
  DIET: 'diet', // 饮食限制与口味：素食、清真、不吃辣
  LOG: 'log', // 饮食记录（按周汇总）
  FAMILY: 'family', // 家人信息

  all: ['profile', 'health', 'goal', 'knowledge', 'allergy', 'stage', 'diet', 'log', 'family'] as string[],

  label(key: string): string {
    switch (key) {
      case 'profile':
        return '个人信息'
      case 'health':
        return '健康状况'
      case 'goal':
        return '饮食目标'
      case 'knowledge':
        return '知识'
      case 'allergy':
        return '过敏与不耐受'
      case 'stage':
        return '身体阶段'
      case 'diet':
        return '饮食限制与口味'
      case 'log':
        return '饮食记录'
      case 'family':
        return '家人信息'
      default:
        return key
    }
  },

  isValid(key: string): boolean {
    return MemoryCategory.all.includes(key)
  }
}

/** 一条记忆的只读视图，由 app 层从数据库映射而来。 */
export interface MemoryEntry {
  id: number
  category: string
  content: string
  firstSeenAt: number // epoch millis
  lastSeenAt: number
  mentions: number
}

/** 一条记忆触发的提醒。 */
export interface MemoryRulesAlert {
  memoryId: number
  level: string // "bad" / "warn" / "info"
  title: string // 例如「钠偏高」
  detail: string // 例如「你记录过高血压、需要少盐；这份每 100g 含钠 620mg（NRV 31%）」
}

// ---- 关键词表：全部依据记忆 content 判断，不依赖 category ----

/** 钠相关（少盐 / 高血压 / 水肿 / 肾病 等）。 */
const SODIUM_KEYWORDS = ['少盐', '低盐', '控盐', '限盐', '高血压', '降压', '水肿', '肾病']

/** 糖相关（控糖 / 糖尿病 / 血糖 等）。 */
const SUGAR_KEYWORDS = ['控糖', '少糖', '低糖', '糖尿病', '血糖', '戒糖', '减糖']

/** 脂肪 / 能量相关。 */
const FAT_KEYWORDS = ['减脂', '减肥', '控制体重', '低脂', '少油', '高血脂', '血脂']

/** 减重类目标（用于「能量偏高」提示）。 */
const WEIGHT_KEYWORDS = ['减脂', '减肥', '控制体重']

/** 蛋白相关（当前营养维度没有蛋白数值入参，仅用于归类与摘要，不单独产生 Alert）。 */
const PROTEIN_KEYWORDS = ['增肌', '蛋白质']

/** 过敏相关的显式表达。只有出现这些词，记忆才会被当成「用户过敏史」，见 ingredientAlerts。 */
const ALLERGY_HINTS = ['过敏', '不耐', '禁忌', '忌口', '不能吃', '禁食']

/** 过敏原词表：contentWords 用于从记忆里识别「对什么过敏」，ingredientWords 用于匹配配料原文。 */
interface Allergen {
  name: string
  contentWords: string[]
  ingredientWords: string[]
  contentExcludes: string[]
  ingredientExcludes: string[]
}

function allergen(
  name: string,
  contentWords: string[],
  ingredientWords: string[],
  excludes: { content?: string[]; ingredient?: string[] } = {}
): Allergen {
  return {
    name,
    contentWords,
    ingredientWords,
    contentExcludes: excludes.content ?? [],
    ingredientExcludes: excludes.ingredient ?? []
  }
}

const ALLERGENS: Allergen[] = [
  allergen('花生', ['花生'], ['花生'], { ingredient: ['花生四烯酸'] }),
  allergen(
    '坚果',
    ['坚果', '核桃', '腰果', '杏仁', '榛子', '开心果', '松子', '巴旦木', '夏威夷果', '碧根果'],
    ['核桃', '腰果', '杏仁', '榛子', '开心果', '松子', '巴旦木', '夏威夷果', '碧根果']
  ),
  allergen(
    '牛奶及乳制品',
    ['牛奶', '奶制品', '乳制品', '乳'],
    ['牛奶', '奶粉', '乳粉', '乳清', '奶酪', '干酪', '奶油', '黄油', '炼乳', '酪蛋白', '乳'],
    {
      content: ['乳糖', '乳化', '乳酸', '乳制品不耐'],
      ingredient: [
        '乳化剂', '乳化', '乳酸', '乳酸钙', '乳酸链球菌素', '乳糖醇',
        '椰乳', '椰奶', '燕麦奶', '豆奶', '杏仁奶', '核桃奶', '豆乳', '植物奶'
      ]
    }
  ),
  allergen(
    '鸡蛋',
    ['鸡蛋', '蛋类', '蛋'],
    ['鸡蛋', '蛋', '蛋黄', '蛋清', '全蛋'],
    {
      content: ['蛋白质', '蛋白粉', '蛋白'],
      ingredient: ['蛋白质', '蛋白粉', '蛋白糖']
    }
  ),
  allergen(
    '小麦及麸质',
    ['小麦', '麸质', '面筋'],
    ['小麦', '面粉', '麸质', '面筋', '大麦', '黑麦', '燕麦']
  ),
  allergen(
    '大豆',
    ['大豆', '黄豆', '豆制品'],
    ['大豆', '黄豆', '豆浆', '豆腐', '豆粉', '大豆卵磷脂', '酱油']
  ),
  allergen('虾', ['虾'], ['虾'], { ingredient: ['虾青素'] }),
  allergen('蟹', ['蟹'], ['蟹']),
  allergen(
    '海鲜/贝类',
    ['海鲜', '贝类', '贝', '蛤', '牡蛎', '扇贝'],
    ['虾', '蟹', '贝', '蛤', '牡蛎', '扇贝', '蚌']
  ),
  allergen('鱼', ['鱼'], ['鱼'], { ingredient: ['鱼腥草'] }),
  allergen('芝麻', ['芝麻'], ['芝麻']),
  allergen('芒果', ['芒果'], ['芒果'])
]

/** 素食 / 纯素 / 不吃肉 触发的动物性配料词。 */
const MEAT_TOKENS = [
  '肉', '牛', '猪', '鸡', '鸭', '鱼', '虾', '蟹', '明胶', '鱼露', '蚝油', '猪油', '牛油', '动物油'
]
const MEAT_EXCLUDES = [
  '肉桂', '果肉', '肉豆蔻',
  '牛奶', '牛乳', '牛磺酸', '牛油果', '牛蒡', '牛轧糖',
  '鸡蛋', '蛋', '鸡精', '鱼腥草'
]

/** 乳糖不耐 触发的乳制品配料词。 */
const LACTOSE_TOKENS = ['乳', '奶', '乳粉', '奶油', '乳清']
const LACTOSE_EXCLUDES = [
  '乳化剂', '乳化', '乳酸', '乳酸钙', '乳酸链球菌素', '乳糖醇',
  '椰乳', '椰奶', '燕麦奶', '豆奶', '杏仁奶', '核桃奶', '豆乳', '植物奶'
]

/** 痛风 / 尿酸高 触发的高嘌呤配料词（仅配料维度）。 */
const PURINE_TOKENS = [
  '内脏', '肝', '肾', '腰子', '脑', '海鲜', '虾', '蟹', '贝', '蛤', '牡蛎', '扇贝',
  '沙丁鱼', '凤尾鱼', '浓汤', '高汤', '肉汤', '啤酒', '酵母'
]

// ---- 营养维度 ----

/**
 * 营养维度的提醒。sodiumMg/sugarG/satFatG/energyKJ 均为「每 100g（或每 100ml）」的值，
 * 为 null 表示未识别到该营养素。只有相应记忆存在且营养素达到阈值时才产生 Alert。
 */
function nutritionAlerts(
  entries: MemoryEntry[],
  sodiumMg: number | null,
  sugarG: number | null,
  satFatG: number | null,
  energyKJ: number | null,
  sodiumNrvPercent: number | null = null,
  sugarNrvPercent: number | null = null
): MemoryRulesAlert[] {
  if (entries.length === 0) return []
  const out: MemoryRulesAlert[] = []

  for (const entry of entries) {
    const content = entry.content
    // 每条记忆一次判断最多一条 Alert：先收集候选，再按严重度选一条。
    const candidates: MemoryRulesAlert[] = []

    if (sodiumMg !== null && hasAny(content, SODIUM_KEYWORDS)) {
      if (sodiumMg >= 600.0) {
        candidates.push({
          memoryId: entry.id,
          level: 'bad',
          title: '钠偏高',
          detail: buildNutrientDetail(content, '钠', fmt(sodiumMg) + 'mg', sodiumNrvPercent, '偏高')
        })
      } else if (sodiumMg >= 400.0) {
        candidates.push({
          memoryId: entry.id,
          level: 'warn',
          title: '钠略高',
          detail: buildNutrientDetail(content, '钠', fmt(sodiumMg) + 'mg', sodiumNrvPercent, '需要留意')
        })
      }
    }

    if (sugarG !== null && hasAny(content, SUGAR_KEYWORDS)) {
      if (sugarG >= 15.0) {
        candidates.push({
          memoryId: entry.id,
          level: 'bad',
          title: '糖偏高',
          detail: buildNutrientDetail(content, '糖', fmt(sugarG) + 'g', sugarNrvPercent, '偏高')
        })
      } else if (sugarG >= 10.0) {
        candidates.push({
          memoryId: entry.id,
          level: 'warn',
          title: '糖略高',
          detail: buildNutrientDetail(content, '糖', fmt(sugarG) + 'g', sugarNrvPercent, '需要留意')
        })
      }
    }

    if (satFatG !== null && satFatG >= 5.0 && hasAny(content, FAT_KEYWORDS)) {
      candidates.push({
        memoryId: entry.id,
        level: 'warn',
        title: '饱和脂肪偏高',
        detail: buildNutrientDetail(content, '饱和脂肪', fmt(satFatG) + 'g', null, '偏高')
      })
    }

    if (energyKJ !== null && energyKJ >= 1600.0 && hasAny(content, WEIGHT_KEYWORDS)) {
      const kcal = energyKJ / 4.184
      candidates.push({
        memoryId: entry.id,
        level: 'warn',
        title: '能量偏高',
        detail:
          `你记录过「${content}」；这份每 100g 能量 ${fmt(energyKJ)}kJ（约 ${fmt(kcal)}kcal），` +
          '对减重目标来说偏高，可留意食用量。'
      })
    }

    const selected = selectOne(candidates)
    if (selected !== null) out.push(selected)
  }

  return sortAlerts(out)
}

// ---- 配料维度 ----

/** 配料维度：过敏原、饮食限制（素食）、乳糖不耐、痛风高嘌呤。 */
function ingredientAlerts(entries: MemoryEntry[], ingredientText: string): MemoryRulesAlert[] {
  if (entries.length === 0 || isBlank(ingredientText)) return []
  const out: MemoryRulesAlert[] = []

  for (const entry of entries) {
    // 家人信息描述的是别人，不能当成用户本人的过敏或饮食限制来提醒
    if (entry.category === MemoryCategory.FAMILY) continue
    const content = entry.content
    const candidates: MemoryRulesAlert[] = []

    // 过敏原：命中的多个过敏原合并成一条。
    // 只有明确表达过敏/不耐/禁忌的条目才算，否则「早餐喝牛奶」会被当成牛奶过敏。
    const matched = new Map<string, string[]>()
    const allergyEvidence =
      entry.category === MemoryCategory.ALLERGY ||
      ALLERGY_HINTS.some((hint) => content.includes(hint))
    if (allergyEvidence) {
      for (const allergen of ALLERGENS) {
        if (!hasAny(content, allergen.contentWords, allergen.contentExcludes)) continue
        const hits = allergen.ingredientWords.filter((word) =>
          containsToken(ingredientText, word, allergen.ingredientExcludes)
        )
        if (hits.length > 0) matched.set(allergen.name, distinct(hits))
      }
    }
    if (matched.size > 0) {
      const names = [...matched.keys()].join('、')
      const allHits = distinct([...matched.values()].flat()).join('、')
      candidates.push({
        memoryId: entry.id,
        level: 'bad',
        title: `含过敏原：${names}`,
        detail: `你记录过对「${names}」过敏；配料里出现「${allHits}」。如确实过敏请避免食用，并留意包装上的致敏物质提示。`
      })
    }

    // 乳糖不耐。
    if (hasAny(content, ['乳糖不耐', '乳制品不耐', '乳糖不耐受'])) {
      const hits = LACTOSE_TOKENS.filter((word) =>
        containsToken(ingredientText, word, LACTOSE_EXCLUDES)
      )
      if (hits.length > 0) {
        candidates.push({
          memoryId: entry.id,
          level: 'warn',
          title: '含乳制品',
          detail: `你记录过「${content}」；配料里出现「${distinct(hits).join('、')}」，可能含乳糖，需留意。`
        })
      }
    }

    // 素食 / 纯素 / 不吃肉。
    if (hasAny(content, ['素食', '纯素', '不吃肉'])) {
      const hits = MEAT_TOKENS.filter((word) =>
        containsToken(ingredientText, word, MEAT_EXCLUDES)
      )
      if (hits.length > 0 && matched.size === 0) {
        candidates.push({
          memoryId: entry.id,
          level: 'warn',
          title: '含动物性成分',
          detail: `你记录过「${content}」；配料里出现「${distinct(hits).join('、')}」，与素食/不吃肉的偏好不符。`
        })
      }
    }

    // 痛风 / 尿酸高：只做配料维度的高嘌呤提示。
    if (hasAny(content, ['痛风', '尿酸高', '高尿酸', '嘌呤'])) {
      const hits = PURINE_TOKENS.filter((word) =>
        containsToken(ingredientText, word, [])
      )
      if (hits.length > 0) {
        candidates.push({
          memoryId: entry.id,
          level: 'info',
          title: '可能含高嘌呤食材',
          detail: `你记录过「${content}」；配料里出现「${distinct(hits).join('、')}」，这类食材嘌呤偏高，建议适量。`
        })
      }
    }

    const selected = selectOne(candidates)
    if (selected !== null) out.push(selected)
  }

  return sortAlerts(out)
}

// ---- 内部辅助 ----

function buildNutrientDetail(
  content: string,
  nutrient: string,
  valueText: string,
  nrvPercent: number | null,
  tone: string
): string {
  const nrv = nrvPercent !== null ? `（NRV ${nrvPercent}%）` : ''
  return `你记录过「${content}」；这份每 100g 含${nutrient} ${valueText}${nrv}，${tone}。可考虑控制食用量或选择更合适的产品。`
}

/** 一条记忆的多个候选里选严重度最高的一条；同严重度按候选加入顺序（即固定优先级）取第一条。 */
function selectOne(candidates: MemoryRulesAlert[]): MemoryRulesAlert | null {
  let best: MemoryRulesAlert | null = null
  for (const candidate of candidates) {
    if (best === null || levelRank(candidate.level) < levelRank(best.level)) best = candidate
  }
  return best
}

function sortAlerts(alerts: MemoryRulesAlert[]): MemoryRulesAlert[] {
  return [...alerts].sort(
    (a, b) => levelRank(a.level) - levelRank(b.level) || a.memoryId - b.memoryId
  )
}

function levelRank(level: string): number {
  switch (level) {
    case 'bad':
      return 0
    case 'warn':
      return 1
    case 'info':
      return 2
    default:
      return 3
  }
}

function hasAny(text: string, words: string[], excludes: string[] = []): boolean {
  if (words.length === 0) return false
  const clean = maskExcludes(text, excludes)
  return words.some((word) => clean.includes(word))
}

function containsToken(text: string, token: string, excludes: string[]): boolean {
  if (token.length === 0) return false
  return maskExcludes(text, excludes).includes(token)
}

function maskExcludes(text: string, excludes: string[]): string {
  let result = text
  for (const exclude of excludes) {
    if (exclude.length > 0) result = result.split(exclude).join('□')
  }
  return result
}

function distinct(values: string[]): string[] {
  return [...new Set(values)]
}

/** Kotlin String.isBlank()：Character.isWhitespace || isSpaceChar，含 Zs/Zl/Zp 与 0x1C–0x1F。 */
const BLANK_TEXT = /^[\t\n\u000B\f\r\u001C-\u001F\p{Zs}\p{Zl}\p{Zp}]*$/u

function isBlank(text: string): boolean {
  return BLANK_TEXT.test(text)
}

function fmt(v: number): string {
  if (Number.isNaN(v) || !Number.isFinite(v)) return String(v)
  if (v === Math.floor(v) && Math.abs(v) < 1e9) return String(Math.trunc(v))
  return v.toFixed(1)
}

export const MemoryRules = {
  nutritionAlerts,
  ingredientAlerts
}

/**
 * 把记忆压成一段给模型看的摘要（中文，分行，总长不超过 maxChars），
 * 按分类分组、按最近提及时间倒序。空列表返回 ""。
 */
function build(entries: MemoryEntry[], maxChars: number = 600): string {
  if (entries.length === 0 || maxChars <= 0) return ''
  const now = Date.now()

  const byCategory = new Map<string, MemoryEntry[]>()
  for (const entry of entries) {
    const bucket = byCategory.get(entry.category)
    if (bucket === undefined) byCategory.set(entry.category, [entry])
    else bucket.push(entry)
  }
  const categoryOrder: string[] = []
  for (const category of MemoryCategory.all) {
    if (byCategory.has(category)) categoryOrder.push(category)
  }
  for (const category of byCategory.keys()) {
    if (!MemoryCategory.all.includes(category)) categoryOrder.push(category)
  }

  const render = (list: MemoryEntry[], truncated: boolean): string => {
    let sb = `用户记忆（共 ${entries.length} 条）：`
    for (const category of categoryOrder) {
      const items = list
        .filter((entry) => entry.category === category)
        .sort((a, b) => b.lastSeenAt - a.lastSeenAt)
      for (const entry of items) {
        sb += '\n' + formatLine(entry, now)
      }
    }
    if (truncated) sb += '\n…'
    return sb
  }

  const full = render(entries, false)
  if (full.length <= maxChars) return full

  // 优先保证每类至少一条（取该分类最近的一条），再按最近提及时间补足。
  // 这里用与 Kotlin data class 结构相等的比较模拟 LinkedHashSet<MemoryEntry>。
  const selected: MemoryEntry[] = []
  const selectedContains = (entry: MemoryEntry): boolean =>
    selected.some((item) => sameEntry(item, entry))
  const selectedAdd = (entry: MemoryEntry): boolean => {
    if (selectedContains(entry)) return false
    selected.push(entry)
    return true
  }
  const selectedRemove = (entry: MemoryEntry): void => {
    const index = selected.findIndex((item) => sameEntry(item, entry))
    if (index >= 0) selected.splice(index, 1)
  }
  for (const category of categoryOrder) {
    const group = byCategory.get(category)
    if (group === undefined) continue
    const latest = maxByOrNull(group, (entry) => entry.lastSeenAt)
    if (latest !== null) selectedAdd(latest)
  }

  const resultOf = (set: MemoryEntry[]): string =>
    render(set, set.length < entries.length)

  // 连「每类一条」都放不下时，退化为纯按时间截断。
  if (resultOf(selected).length > maxChars) {
    selected.length = 0
  }

  const remaining = entries
    .filter((entry) => !selectedContains(entry))
    .sort((a, b) => b.lastSeenAt - a.lastSeenAt)
  for (const entry of remaining) {
    selectedAdd(entry)
    if (resultOf(selected).length > maxChars) {
      selectedRemove(entry)
      break
    }
  }

  let result = resultOf(selected)
  if (result.length > maxChars) {
    result = result.slice(0, Math.max(maxChars - 1, 0)) + '…'
  }
  return result
}

function sameEntry(a: MemoryEntry, b: MemoryEntry): boolean {
  return (
    a.id === b.id &&
    a.category === b.category &&
    a.content === b.content &&
    a.firstSeenAt === b.firstSeenAt &&
    a.lastSeenAt === b.lastSeenAt &&
    a.mentions === b.mentions
  )
}

/** 与 Kotlin maxByOrNull 一致：并列最大时取最先出现的元素。 */
function maxByOrNull(entries: MemoryEntry[], selector: (entry: MemoryEntry) => number): MemoryEntry | null {
  if (entries.length === 0) return null
  let maxEntry = entries[0]
  let maxValue = selector(maxEntry)
  for (let i = 1; i < entries.length; i++) {
    const entry = entries[i]
    const value = selector(entry)
    if (value > maxValue) {
      maxEntry = entry
      maxValue = value
    }
  }
  return maxEntry
}

function formatLine(entry: MemoryEntry, now: number): string {
  const time = relativeTime(entry.lastSeenAt, now)
  const times = entry.mentions > 1 ? `，共${entry.mentions}次` : ''
  const label = MemoryCategory.label(entry.category)
  return `[${label}] ${entry.content}（${time}${times}）`
}

function relativeTime(lastSeenAt: number, now: number): string {
  const diff = Math.max(0, now - lastSeenAt)
  const minutes = Math.floor(diff / 60_000)
  const hours = Math.floor(diff / 3_600_000)
  const days = Math.floor(diff / 86_400_000)
  if (minutes < 1) return '刚刚提到'
  if (minutes < 60) return `${minutes}分钟前提到`
  if (hours < 24) return `${hours}小时前提到`
  if (days === 1) return '昨天提到'
  if (days < 30) return `${days}天前提到`
  if (days < 365) return `${Math.floor(days / 30)}个月前提到`
  return `${Math.floor(days / 365)}年前提到`
}

export const MemoryDigest = { build }

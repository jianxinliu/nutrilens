import { FoodStandardsData } from './FoodStandardsData'

/**
 * 食品标准条目：帮助用户看懂包装上「执行标准」那一行。
 *
 * 只描述标准层面的要求与差异（产品分类、等级、关键指标），不评价具体品牌。
 * 版本以国家标准全文公开系统、国家卫健委公告等官方来源为准；无法确认的写进 [pending]，不写死。
 */
export interface FoodStandard {
  /** 不含年份的标准号，例如 "GB 25190"、"GB/T 18186"。 */
  code: string
  /** 现行版本年份，例如 "2010"；未确认时为空。 */
  year: string
  title: string
  /** 品类，例如「乳制品」「调味品」「通用」。 */
  category: string
  /** 强制性国标 / 推荐性国标 / 行业标准 等。 */
  kind: string
  /** 适用范围，一句话。 */
  scope: string
  /** 和普通消费者有关的关键要求，2–5 条。 */
  keyPoints: string[]
  /** 等级或分类说明（如特级/一级、发酵型/配制型），没有就空。 */
  grades: string
  /** 选购时怎么看，讲区别不打分。 */
  howToPick: string
  /** 同类里容易混淆的其他标准号（不含年份）。 */
  related: string[]
  sources: string[]
  /** 仍待核对的内容；为空表示已按官方来源核对。 */
  pending: string
}

export type FoodStandardInput = Pick<FoodStandard, 'code' | 'title' | 'category' | 'kind' | 'scope'> &
  Partial<
    Pick<
      FoodStandard,
      'year' | 'keyPoints' | 'grades' | 'howToPick' | 'related' | 'sources' | 'pending'
    >
  >

/** Kotlin data class 的命名默认参数在 TS 里用工厂函数补齐。 */
export function FoodStandard(init: FoodStandardInput): FoodStandard {
  return {
    code: init.code,
    year: init.year ?? '',
    title: init.title,
    category: init.category,
    kind: init.kind,
    scope: init.scope,
    keyPoints: init.keyPoints ?? [],
    grades: init.grades ?? '',
    howToPick: init.howToPick ?? '',
    related: init.related ?? [],
    sources: init.sources ?? [],
    pending: init.pending ?? ''
  }
}

/** Kotlin `fullCode` 计算属性：年份为空时省略连字符。 */
export function fullCode(std: FoodStandard): string {
  return std.year.trim().length === 0 ? std.code : `${std.code}-${std.year}`
}

const CODE_REGEX_SOURCE =
  '(GB/T|GB|SB/T|NY/T|QB/T|LS/T|GH/T|T/[A-Z]+|DBS\\d{2}|Q/[A-Z0-9]+)\\s*[ /-]?\\s*(\\d+(?:\\.\\d+)?)(?:\\s*[-—–]\\s*(\\d{4}))?'

// Kotlin 的 Regex 不可变；这里每次新建实例，避免 g 标志的 lastIndex 状态串扰。
function codeRegex(): RegExp {
  return new RegExp(CODE_REGEX_SOURCE, 'i')
}

function codeRegexAll(): RegExp {
  return new RegExp(CODE_REGEX_SOURCE, 'gi')
}

let entries: FoodStandard[] = []

/** 运行时由 AI 查证补充的条目（存持久层，不进内置数据文件）。 */
let extras: FoodStandard[] = []

const BROWSE_CATEGORIES: string[] = [
  '全部',
  '通用标签与安全',
  '乳制品',
  '婴幼儿食品',
  '主食与烘焙',
  '零食与速冻',
  '调味品',
  '肉蛋水产',
  '豆制品',
  '饮料与饮用水',
  '酒类',
  '油脂与甜味',
  '包装材料'
]

function currentAll(): FoodStandard[] {
  return extras.length === 0 ? entries : entries.concat(extras)
}

/** 把「GB/T18186-2000」「gb 25190—2010」统一成「GB/T 18186」。 */
function normalize(code: string): string {
  // 容忍 GB/T、GBT、GB / T 等写法差异。
  const cleaned = code
    .trim()
    .replace(/GB\s*\/?\s*T/gi, 'GB/T ')
    .replace(/\s+/g, ' ')
  const m = codeRegex().exec(cleaned)
  if (m === null) return cleaned.toUpperCase()
  const prefix = m[1].toUpperCase()
  return `${prefix} ${m[2]}`
}

/** 从「执行标准：GB/T 18186-2000（高盐稀态 特级）」里抽出所有标准号（去年份，去重保序）。 */
function extractCodes(text: string): string[] {
  const out: string[] = []
  for (const m of text.matchAll(codeRegexAll())) {
    out.push(`${m[1].toUpperCase()} ${m[2]}`)
  }
  return Array.from(new Set(out))
}

/** 标准号是否像国标/行标/地标/企标，供工具写入前做基本校验。 */
function isValidCode(code: string): boolean {
  return codeRegex().test(code)
}

/** 把数据里的细分类归到消费者能理解的品类。 */
function browseCategory(std: FoodStandard): string {
  switch (std.category) {
    case '乳制品':
      return '乳制品'
    case '婴幼儿食品':
      return '婴幼儿食品'
    case '主食':
    case '粮油':
    case '烘焙':
      return '主食与烘焙'
    case '零食':
    case '冷饮':
    case '速冻':
      return '零食与速冻'
    case '调味品':
      return '调味品'
    case '肉类':
    case '蛋类':
    case '水产':
      return '肉蛋水产'
    case '豆制品/淀粉':
      return '豆制品'
    case '饮料':
    case '饮用水':
      return '饮料与饮用水'
    case '酒类':
      return '酒类'
    case '油脂':
    case '甜味':
      return '油脂与甜味'
    case '包装':
      return '包装材料'
    default:
      return '通用标签与安全'
  }
}

function byCode(code: string): FoodStandard | null {
  const key = normalize(code)
  return currentAll().find((it) => normalize(it.code) === key) ?? null
}

/** 标签上的执行标准文字里，能在库里找到的条目。 */
function matchLabel(text: string): FoodStandard[] {
  return extractCodes(text).flatMap((code) => {
    const hit = byCode(code)
    return hit === null ? [] : [hit]
  })
}

function byCategory(category: string): FoodStandard[] {
  const all = currentAll()
  return category === '全部' ? all : all.filter((it) => browseCategory(it) === category)
}

/** 搜索：标准号、名称、品类、适用范围。 */
function search(query: string, limit = 50): FoodStandard[] {
  const q = query.trim()
  const all = currentAll()
  if (q.length === 0) return takeLimit(all, limit)
  const codeKey = normalize(q)
  const ranked = all
    .map((s) => {
      let score = 0
      if (normalize(s.code) === codeKey) score = 100
      else if (
        s.code.replaceAll(' ', '').toLowerCase().includes(q.replaceAll(' ', '').toLowerCase())
      )
        score = 80
      else if (s.title.includes(q)) score = 70
      else if (s.category.includes(q)) score = 50
      else if (s.scope.includes(q)) score = 30
      else if (s.keyPoints.some((it) => it.includes(q))) score = 20
      return { s, score }
    })
    .filter((it) => it.score > 0)
    .sort((a, b) => b.score - a.score)
  return takeLimit(ranked, limit).map((it) => it.s)
}

/** 与 Kotlin `List.take(limit)` 一致：负的 limit 是调用错误。 */
function takeLimit<T>(list: T[], limit: number): T[] {
  if (limit < 0) throw new RangeError(`Requested element count ${limit} is less than zero.`)
  return list.slice(0, limit)
}

/** 企业标准（Q/ 开头）不在库里，给一句通用说明。 */
function enterpriseNote(code: string): string | null {
  return normalize(code).startsWith('Q/')
    ? '这是企业标准（Q/ 开头），由企业自行制定并备案，要求不能低于相应的食品安全国家标准；具体指标需查看企业公开的标准文本。'
    : null
}

/** 应用启动/数据变化时替换补充条目。 */
function setExtras(list: FoodStandard[]): void {
  extras = list
}

/** 该标准号是否来自 AI 补充（界面用来标注）。 */
function isExtra(code: string): boolean {
  if (extras.length === 0) return false
  const key = normalize(code)
  return extras.some((it) => normalize(it.code) === key)
}

/** 测试用：替换数据源。 */
function replaceForTest(list: FoodStandard[]): void {
  entries = list
}

function resetForTest(): void {
  entries = FoodStandardsData.all
}

export const FoodStandardLibrary = {
  get all(): FoodStandard[] {
    return currentAll()
  },
  setExtras,
  isExtra,
  isValidCode,
  replaceForTest,
  resetForTest,
  normalize,
  extractCodes,
  byCode,
  matchLabel,
  /** 面向消费者的食品品类，按常见选购场景排序；检索和浏览都以它为主。 */
  browseCategories: BROWSE_CATEGORIES,
  browseCategory,
  byCategory,
  search,
  enterpriseNote
}

// entries 必须在 FoodStandardLibrary 定义之后装载：数据去重会调用 normalize()。
entries = FoodStandardsData.all

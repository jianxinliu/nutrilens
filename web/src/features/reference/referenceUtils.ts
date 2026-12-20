/**
 * [INPUT]: 依赖 core/engine 的 Additives、FoodStandards、GlycemicIndex、BodyMetrics 与 ScanMode、BodyMetricEntity 类型
 * [OUTPUT]: 导出参考/工具页的纯函数与常量：添加剂检索与初始命中、食品标准检索/分组/徽标、升糖指数筛选/分组、身体指标解析/格式化/历史分组、手动输入文案选择
 * [POS]: features/reference 的纯逻辑层，供五个 ScreenView 与 referenceUtils.test.ts 使用，不依赖 React 或 DOM
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { AdditiveLibrary, AdditiveRisk, type Additive } from '../../core/engine/Additives'
import {
  FoodStandardLibrary,
  type FoodStandard,
} from '../../core/engine/FoodStandards'
import {
  GlycemicGrade,
  GlycemicIndex,
  type GlycemicFood,
} from '../../core/engine/GlycemicIndex'
import {
  BODY_METRIC_KIND_INFO,
  BodyMetricKind,
  BodyMetrics,
  type BodyMetricReading,
} from '../../core/engine/BodyMetrics'
import { ScanMode } from '../../core/app/Navigation'
import type { BodyMetricEntity } from '../../core/data/Entities'

/** 与 ui/components 的 StatusTone 字面量一致；纯逻辑层不反向依赖组件模块。 */
export type ReferenceTone = 'SUCCESS' | 'WARNING' | 'DANGER' | 'INFO' | 'NEUTRAL'

// ── 添加剂百科 ────────────────────────────────────────────────

export const ADDITIVE_RISK_ORDER: readonly AdditiveRisk[] = [
  AdditiveRisk.LOW,
  AdditiveRisk.NOTE,
  AdditiveRisk.CAUTION,
]

export const ADDITIVE_RISK_LABEL: Record<AdditiveRisk, string> = {
  [AdditiveRisk.LOW]: '常规使用',
  [AdditiveRisk.NOTE]: '需了解',
  [AdditiveRisk.CAUTION]: '特别留意',
}

export function additiveRiskTone(risk: AdditiveRisk): ReferenceTone {
  switch (risk) {
    case AdditiveRisk.LOW:
      return 'SUCCESS'
    case AdditiveRisk.NOTE:
      return 'WARNING'
    case AdditiveRisk.CAUTION:
      return 'DANGER'
    default:
      return 'NEUTRAL'
  }
}

/** 关键词搜索后按风险等级过滤；risk 为 null 表示全部。 */
export function filterAdditives(query: string, risk: AdditiveRisk | null): Additive[] {
  return AdditiveLibrary.search(query).filter((item) => risk === null || item.risk === risk)
}

/** 风险筛选芯片的切换：再次点已选项取消筛选。 */
export function toggleAdditiveRisk(current: AdditiveRisk | null, next: AdditiveRisk): AdditiveRisk | null {
  return current === next ? null : next
}

/** 从来源页带入的名称/别名词找到要展开的条目；完全相同优先，其次首条包含命中。 */
export function initialAdditiveId(raw: string | null): string | null {
  const q = raw?.trim() ?? ''
  if (q === '') return null
  const lower = q.toLowerCase()
  const hits = AdditiveLibrary.search(q)
  const exact = hits.find(
    (item) =>
      item.name.toLowerCase() === lower ||
      item.aliases.some((alias) => alias.toLowerCase() === lower),
  )
  return (exact ?? hits[0])?.id ?? null
}

// ── 食品标准百科 ──────────────────────────────────────────────

export const STANDARD_NOTE_DEFAULT =
  '对照包装上的标准号查看要求。GB 强制，GB/T 推荐；条款以标准原文为准。'

/** 预填检索词：本地已有条目用规范化标准号，未知标准号保留用户给的原文。 */
export function initialStandardQuery(raw: string | null): string {
  const code = raw?.trim() ?? ''
  if (code === '') return ''
  return FoodStandardLibrary.byCode(code)?.code ?? code
}

/** 初始展开的标准：本地已有条目直接展开，未知标准号等补充条目到达后再展开。 */
export function initialStandardExpanded(raw: string | null): string | null {
  const code = raw?.trim() ?? ''
  if (code === '') return null
  return FoodStandardLibrary.byCode(code)?.code ?? null
}

/** 顶部标准说明：企业标准（Q/ 开头）给专属说明，其余用通用说明。 */
export function standardNote(raw: string | null): string {
  const code = raw?.trim() ?? ''
  return (code === '' ? null : FoodStandardLibrary.enterpriseNote(code)) ?? STANDARD_NOTE_DEFAULT
}

/** 徽标短名：去掉「国家标准」后缀，保留「强制性 / 推荐性」；其它类型原样显示。 */
export function standardKindLabel(kind: string): string {
  const trimmed = kind.trim()
  const short = trimmed.replace(/国家标准$/, '')
  return short === '' ? trimmed : short
}

/** 徽标语义：强制→INFO，推荐→SUCCESS，其余中性。 */
export function standardKindTone(kind: string): ReferenceTone {
  if (kind.startsWith('强制')) return 'INFO'
  if (kind.startsWith('推荐')) return 'SUCCESS'
  return 'NEUTRAL'
}

/** 命中补充库或正在补查时进入搜索态（隐藏品类芯片与标准说明）。 */
export function isStandardSearching(query: string, lookupLoading: boolean): boolean {
  return query.trim() !== '' || lookupLoading
}

/** 标准号/名称/品类检索，受当前品类筛选约束；空关键词不返回整库。 */
export function searchStandards(query: string, category: string, limit = 200): FoodStandard[] {
  const q = query.trim()
  if (q === '') return []
  return FoodStandardLibrary.search(q, limit).filter(
    (std) => category === '全部' || FoodStandardLibrary.browseCategory(std) === category,
  )
}

export interface StandardSection {
  category: string
  items: FoodStandard[]
}

/** 浏览态分组：按查食品品类顺序，跳过「全部」与空分组。 */
export function browseStandardSections(category: string): StandardSection[] {
  return FoodStandardLibrary.browseCategories
    .filter((cat) => cat !== '全部' && (category === '全部' || cat === category))
    .map((cat) => ({ category: cat, items: FoodStandardLibrary.byCategory(cat) }))
    .filter((section) => section.items.length > 0)
}

export interface RelatedStandard {
  code: string
  exists: boolean
}

/** 相关标准：本地有对应条目才可点击跳转，缺项只展示标准号。 */
export function relatedStandards(std: FoodStandard): RelatedStandard[] {
  return std.related.map((code) => ({ code, exists: FoodStandardLibrary.byCode(code) !== null }))
}

// ── 食物升糖指数 ──────────────────────────────────────────────

export const GI_GRADE_ORDER: readonly GlycemicGrade[] = [
  GlycemicGrade.LOW,
  GlycemicGrade.MEDIUM,
  GlycemicGrade.HIGH,
]

export function filterGlycemic(query: string, grade: GlycemicGrade | null): GlycemicFood[] {
  return GlycemicIndex.search(query).filter(
    (food) => grade === null || food.grade.key === grade.key,
  )
}

/** 空搜索且无分级筛选时按品类分组浏览；一旦搜索或筛选就拉平成结果列表。 */
export function isGlycemicGrouped(query: string, grade: GlycemicGrade | null): boolean {
  return query.trim() === '' && grade === null
}

/** 点击已选分级取消筛选；点「全部」回到无分级。 */
export function nextGlycemicGrade(
  current: GlycemicGrade | null,
  picked: GlycemicGrade | null,
): GlycemicGrade | null {
  if (picked === null) return null
  return current !== null && current.key === picked.key ? null : picked
}

export function glycemicGradeTone(grade: GlycemicGrade): ReferenceTone {
  switch (grade.key) {
    case GlycemicGrade.LOW.key:
      return 'SUCCESS'
    case GlycemicGrade.MEDIUM.key:
      return 'WARNING'
    case GlycemicGrade.HIGH.key:
      return 'DANGER'
    default:
      return 'NEUTRAL'
  }
}

export interface GlycemicSection {
  category: string
  items: GlycemicFood[]
}

/** 浏览态品类分组：固定按内置品类顺序，组内沿用常用优先、GI 升序的展示顺序。 */
export function browseGlycemicSections(): GlycemicSection[] {
  return GlycemicIndex.categories
    .map((category) => ({ category, items: GlycemicIndex.byCategory(category) }))
    .filter((section) => section.items.length > 0)
}

export function glycemicMatchLabel(count: number): string {
  return count === 0 ? '没有匹配的食物' : `匹配 ${count} 条 · 点开看怎么换`
}

// ── 身体指标 ──────────────────────────────────────────────────

export const BODY_METRIC_KINDS: readonly BodyMetricKind[] = BodyMetricKind.entries

export function metricLabel(kind: BodyMetricKind): string {
  return BODY_METRIC_KIND_INFO[kind].label
}

export function metricUnit(kind: BodyMetricKind): string {
  return BODY_METRIC_KIND_INFO[kind].unit
}

export function metricHint(kind: BodyMetricKind): string {
  return BODY_METRIC_KIND_INFO[kind].hint
}

/** 主数值输入框标签：血压用「收缩压」，其余用类型名，统一带单位。 */
export function metricValueFieldLabel(kind: BodyMetricKind): string {
  const name = kind === BodyMetricKind.BLOOD_PRESSURE ? '收缩压' : metricLabel(kind)
  return `${name}（${metricUnit(kind)}）`
}

export function metricSecondFieldLabel(kind: BodyMetricKind): string {
  return `舒张压（${metricUnit(kind)}）`
}

/** 只保留数字与第一个小数点，与 Android 录入过滤一致。 */
export function sanitizeDecimalInput(raw: string): string {
  let out = ''
  let dotSeen = false
  for (const ch of raw) {
    if (ch >= '0' && ch <= '9') {
      out += ch
    } else if (ch === '.' && !dotSeen) {
      out += ch
      dotSeen = true
    }
  }
  return out
}

/** 解析正数；空串、单独的小数点、0 与 Infinity 均视为无效，末尾小数点按进行中输入处理。 */
export function parseDecimal(raw: string): number | null {
  const text = raw.trim()
  if (!/^\d+(\.\d*)?$/.test(text)) return null
  const value = Number(text)
  if (!Number.isFinite(value) || value <= 0) return null
  return value
}

export interface MetricInput {
  kind: BodyMetricKind
  value: number
  second: number | null
}

/**
 * 组装一次保存：主数值必填且为正数；血压的舒张压选填，填了就必须有效。
 * 舒张压未填时保留 null，由 BodyMetrics.interpret 提示缺少舒张压。
 */
export function parseMetricInput(
  kind: BodyMetricKind,
  valueText: string,
  secondText: string,
): MetricInput | null {
  const value = parseDecimal(valueText)
  if (value === null) return null
  let second: number | null = null
  if (kind === BodyMetricKind.BLOOD_PRESSURE && secondText.trim() !== '') {
    second = parseDecimal(secondText)
    if (second === null) return null
  }
  return { kind, value, second }
}

/** 输入过程中的就地校验提示；未输入或不完整时返回 null，不提前报错。 */
export function metricInputError(
  kind: BodyMetricKind,
  valueText: string,
  secondText: string,
): string | null {
  if (valueText.trim() !== '' && parseDecimal(valueText) === null) {
    return '请输入大于 0 的数值'
  }
  if (
    kind === BodyMetricKind.BLOOD_PRESSURE &&
    secondText.trim() !== '' &&
    parseDecimal(secondText) === null
  ) {
    return '舒张压请输入大于 0 的数值'
  }
  return null
}

export const METRIC_NOTE_MAX = 60

export function clampMetricNote(raw: string): string {
  return raw.slice(0, METRIC_NOTE_MAX)
}

function trimMetricNumber(value: number): string {
  return Number.isInteger(value) ? String(value) : value.toFixed(1)
}

/** 数值展示：整数不带小数，其余保留一位；血压有舒张压时写成 收缩压/舒张压。 */
export function formatMetricReading(
  kind: BodyMetricKind,
  value: number,
  second: number | null,
): string {
  const main = trimMetricNumber(value)
  if (kind === BodyMetricKind.BLOOD_PRESSURE && second !== null) {
    return `${main}/${trimMetricNumber(second)}`
  }
  return `${main} ${metricUnit(kind)}`
}

export function formatMetricAt(at: number): string {
  const date = new Date(at)
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  return `${date.getMonth() + 1}月${date.getDate()}日 ${hh}:${mm}`
}

function toReading(kind: BodyMetricKind, entity: BodyMetricEntity): BodyMetricReading {
  return {
    id: entity.id,
    kind,
    value: entity.value,
    second: entity.second,
    at: entity.at,
    note: entity.note,
  }
}

function sortNewestFirst(a: BodyMetricEntity, b: BodyMetricEntity): number {
  return b.at - a.at || b.id - a.id
}

export interface MetricHistoryGroup {
  kind: BodyMetricKind
  items: BodyMetricEntity[]
}

/** 按指标类型固定顺序分组，组内按测量时间倒序（同一时间以 id 倒序稳定排序）。 */
export function groupBodyMetrics(records: readonly BodyMetricEntity[]): MetricHistoryGroup[] {
  const groups: MetricHistoryGroup[] = []
  for (const kind of BodyMetricKind.entries) {
    const items = records
      .filter((row) => row.kind === BodyMetricKind.key(kind))
      .slice()
      .sort(sortNewestFirst)
    if (items.length > 0) groups.push({ kind, items })
  }
  return groups
}

/** 最新一条相对上一条的变化说明；只有一条记录时为 null。 */
export function metricChange(
  kind: BodyMetricKind,
  latest: BodyMetricEntity,
  previous: BodyMetricEntity | null,
): string | null {
  const mapped = BodyMetricKind.key(kind)
  if (latest.kind !== mapped) return null
  const previousReading =
    previous === null || previous.kind !== mapped ? null : toReading(kind, previous)
  return BodyMetrics.change(kind, toReading(kind, latest), previousReading)
}

/** 最新一条读数落在常用参考范围的哪一段。 */
export function metricInterpretation(kind: BodyMetricKind, latest: BodyMetricEntity): string {
  return BodyMetrics.interpret(kind, latest.value, latest.second)
}

// ── 手动输入 ──────────────────────────────────────────────────

export const MANUAL_SAMPLE_NUTRITION = [
  '营养成分表',
  '项目 每100g NRV%',
  '能量 1950kJ 23%',
  '蛋白质 8.5g 14%',
  '脂肪 22.0g 37%',
  '  饱和脂肪 9.0g 45%',
  '碳水化合物 60.0g 20%',
  '  糖 25.0g',
  '钠 800mg 40%',
].join('\n')

export const MANUAL_SAMPLE_INGREDIENTS =
  '配料：水、白砂糖、浓缩苹果汁、柠檬酸、苯甲酸钠、食用香精'

export interface ManualCopy {
  isIngredient: boolean
  title: string
  description: string
  placeholder: string
  sample: string
}

/** 手动输入文案：配料表模式与营养成分模式各一套，非配料模式（含条码）都按营养成分处理。 */
export function manualCopy(mode: ScanMode): ManualCopy {
  if (mode === ScanMode.INGREDIENTS) {
    return {
      isIngredient: true,
      title: '手动输入配料表',
      description: '按包装原样输入配料表，例如「水、白砂糖、柠檬酸」。',
      placeholder: '在此粘贴或输入配料表文本…',
      sample: MANUAL_SAMPLE_INGREDIENTS,
    }
  }
  return {
    isIngredient: false,
    title: '手动输入营养成分',
    description: '按行输入营养成分，例如「能量 1950kJ 23%」「钠 800mg 40%」。',
    placeholder: '在此粘贴或输入营养成分表文本…',
    sample: MANUAL_SAMPLE_NUTRITION,
  }
}

export type ManualSubmitKind = 'nutrition' | 'ingredients'

/** 提交分派：空白文本不提交；配料表模式走配料解析，其余走营养文本解析。 */
export function manualSubmitKind(mode: ScanMode, text: string): ManualSubmitKind | null {
  if (text.trim() === '') return null
  return mode === ScanMode.INGREDIENTS ? 'ingredients' : 'nutrition'
}

/**
 * [INPUT]: 依赖 DietQuality 膳食结构引擎、MealClock 时段、ScanSessions 扫描分组与三个本地百科库
 * [OUTPUT]: 导出首页/记录页的纯计算辅助函数与类型（问候、膳食汇总、速查、筛选、格式化）
 * [POS]: 首页与记录页的纯逻辑层；不依赖 React 与 AppModel，便于 vitest 单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import {
  DietQuality,
  FoodTag,
  type DietDayReport,
  type DietDimension,
  type DietMeal,
  type SpecialGroup,
} from '../../core/engine/DietQuality'
import { EatingMethod, type EatingMealPlan, type EatingScheduleInput } from '../../core/engine/EatingMethod'
import { MealClock } from '../../core/engine/MealClock'
import { AdditiveLibrary } from '../../core/engine/Additives'
import { FoodStandardLibrary, fullCode } from '../../core/engine/FoodStandards'
import { FoodHerbSafety } from '../../core/engine/FoodHerbSafety'
import { GlycemicIndex } from '../../core/engine/GlycemicIndex'
import { SeasonalVegetables } from '../../core/engine/SeasonalVegetables'
import type { HistoryEntity, MealEntity, WaterEntity } from '../../core/data/Entities'
import { ScanSessions } from '../../core/data/ScanSessions'

export const WATER_GOAL_ML = 1700

const GREETINGS: Record<string, string> = {
  breakfast: '早安，好好吃顿早餐',
  morning: '上午好，今天想吃点什么？',
  lunch: '午间好，好好吃顿饭',
  afternoon: '下午好，记得补水加餐',
  dinner: '傍晚好，看看今日搭配',
  evening: '晚上好，回看今天的饮食',
  late_night: '夜深了，早点休息',
}

export interface HomeGreeting {
  eyebrow: string
  title: string
}

/** 按时段、进食节律与用户称呼给问候，连续记录 ≥2 天时在 eyebrow 带上天数。 */
export function greetingFor(
  now: number,
  streakDays = 0,
  eatingPlan?: EatingMealPlan | null,
  userNickname?: string,
): HomeGreeting {
  const phase = MealClock.phaseOf(now)
  let title = GREETINGS[phase.key] ?? GREETINGS.late_night
  if (eatingPlan && eatingPlan.active) {
    if (eatingPlan.fastingBeforeOpen) {
      if (phase.key === 'breakfast') title = '早安，空腹期记得多喝水'
      else if (phase.key === 'morning') title = '上午好，空腹期记得补水'
      else title = '空腹期记得补水，开窗再好好吃'
    } else if (eatingPlan.eatingClosedToday) {
      if (phase.key === 'afternoon') title = '下午好，已关窗记得补水'
      else if (phase.key === 'dinner') title = '傍晚好，空腹期记得多喝水'
      else if (phase.key === 'evening') title = '晚上好，回看今天的饮食'
    } else if (eatingPlan.skippedMainMeals.includes('晚餐') && phase.key === 'afternoon') {
      title = '下午好，记得补水，留意关窗时间'
    }
  }
  const nick = (userNickname ?? '').trim()
  const baseEyebrow = nick ? `食鉴 · ${nick}的饮食手账` : '食鉴 · 饮食手账'
  const eyebrow = streakDays >= 2 ? `${baseEyebrow} · 连续 ${streakDays} 天` : baseEyebrow
  return { eyebrow, title }
}

/** 餐食条目解码后的最少字段：名称、分类与结构评估需要的标签/做法。 */
export interface DecodedMealFood {
  name: string
  category: string
  tagHints: Set<FoodTag>
  cooking: string | null
}

/**
 * 从 itemsJson 里解码食物条目。格式损坏或旧数据缺少字段时不抛错，直接跳过不可用条目；
 * 保存前的内容解析由确认页负责，这里只服务首页的结构汇总。
 */
export function decodeMealFoods(itemsJson: string): DecodedMealFood[] {
  if (!itemsJson.trim()) return []
  let root: unknown
  try {
    root = JSON.parse(itemsJson)
  } catch {
    return []
  }
  if (typeof root !== 'object' || root === null) return []
  const rawItems = (root as { items?: unknown }).items
  if (!Array.isArray(rawItems)) return []

  const foods: DecodedMealFood[] = []
  for (const raw of rawItems) {
    if (typeof raw !== 'object' || raw === null) continue
    const record = raw as Record<string, unknown>
    if (typeof record.name !== 'string') continue
    const name = record.name.trim()
    if (!name) continue
    const tagHints = new Set<FoodTag>()
    if (Array.isArray(record.tags)) {
      for (const tag of record.tags) {
        if (typeof tag !== 'string') continue
        const normalized = FoodTag.fromKey(tag)
        if (normalized) tagHints.add(normalized)
      }
    }
    const rawCategory = typeof record.category === 'string' ? record.category.trim() : ''
    const rawCooking = typeof record.cooking === 'string' ? record.cooking.trim() : ''
    foods.push({
      name,
      category: rawCategory,
      tagHints,
      cooking: rawCooking || null,
    })
  }
  return foods
}

export interface HomeDaySummary {
  report: DietDayReport
  mealCount: number
  foodNames: string[]
  waterMl: number
  totalKcal: number | null
  photoPaths: string[]
  hint: string
}

/** 今日膳食结构的定性汇总：不显示零值指标，只汇总记录到的食物、饮水与照片。 */
export function buildHomeDaySummary(
  meals: MealEntity[],
  water: WaterEntity[],
  groups: ReadonlySet<SpecialGroup>,
  now: number,
  eatingSchedule?: EatingScheduleInput | null,
): HomeDaySummary {
  const sorted = [...meals].sort((a, b) => a.eatenAt - b.eatenAt)
  const decoded = sorted.map((meal) => ({ meal, foods: decodeMealFoods(meal.itemsJson) }))
  const dietMeals: DietMeal[] = decoded.map(({ meal, foods }) => ({
    mealType: meal.mealType,
    eatenAt: meal.eatenAt,
    foods: foods.map((food) => ({
      name: food.name,
      category: food.category,
      tagHints: food.tagHints,
      cooking: food.cooking,
    })),
  }))

  const waterMl = water.reduce((sum, entry) => sum + (Number.isFinite(entry.ml) && entry.ml > 0 ? entry.ml : 0), 0)
  const report = DietQuality.analyzeDay(dietMeals, waterMl, new Set(groups), now, false, eatingSchedule)
  const plan = eatingSchedule ? EatingMethod.plan(eatingSchedule, sorted, now) : null

  const foodNames: string[] = []
  const seen = new Set<string>()
  for (const { foods } of decoded) {
    for (const food of foods) {
      if (seen.has(food.name)) continue
      seen.add(food.name)
      foodNames.push(food.name)
    }
  }

  let kcalSum = 0
  let kcalCount = 0
  for (const meal of sorted) {
    if (typeof meal.kcalMid === 'number' && Number.isFinite(meal.kcalMid) && meal.kcalMid > 0) {
      kcalSum += meal.kcalMid
      kcalCount += 1
    }
  }

  const photoPaths: string[] = []
  for (const meal of sorted) {
    const primary = (meal.imagePath ?? '')
      .split(/\r?\n/)
      .map((part) => part.trim())
      .find((part) => part.length > 0)
    if (primary) photoPaths.push(primary)
  }

  return {
    report,
    mealCount: sorted.length,
    foodNames,
    waterMl,
    totalKcal: kcalCount > 0 ? kcalSum : null,
    photoPaths,
    hint: mealHint(report, plan),
  }
}

/** 首页结构卡的一行补法：优先用引擎给的具体小贴士，否则按需注意维度归纳。 */
export function mealHint(
  report: Pick<DietDayReport, 'tips' | 'dimensions'>,
  eatingPlan?: EatingMealPlan | null,
): string {
  const tip = report.tips.find((item) => item.trim().length > 0)
  if (tip) {
    const prefix =
      eatingPlan && eatingPlan.active && eatingPlan.eatingClosedToday
        ? `${eatingPlan.tomorrowFirstMealLabel}小贴士：`
        : '下一餐小贴士：'
    return `${prefix}${tip.trim()}`
  }
  const warnTitles = report.dimensions
    .filter((dim) => dim.status === DietStatusWarn)
    .map((dim) => dim.title)
  if (warnTitles.length === 0) return '今天膳食结构比较均衡，继续保持'
  if (warnTitles.length <= 2) return `可补齐：${warnTitles.join('、')}`
  return `可补齐：${warnTitles.slice(0, 2).join('、')} 等 ${warnTitles.length} 项`
}

const DietStatusWarn = 'WARN'

const DIMENSION_SHORT_LABELS: Record<string, string> = {
  diversity: '多样',
  veg_fruit: '蔬果',
  dairy_soy_nuts: '奶豆',
  whole_grain: '全谷',
  protein: '蛋白',
  oil_salt: '油盐',
  sugar: '控糖',
  glycemic: '升糖',
  regularity: '规律',
  water: '饮水',
}

export function shortDimensionLabel(id: string): string {
  return DIMENSION_SHORT_LABELS[id] ?? id.slice(0, 2)
}

const DIMENSION_ORDER: Record<string, number> = { WARN: 0, INFO: 1, GOOD: 2 }

/** 结构卡胶囊排序：需注意在前，其次留意，最后良好；同级保持引擎顺序。 */
export function sortDimensionsForDisplay(dimensions: readonly DietDimension[]): DietDimension[] {
  return dimensions
    .map((dim, index) => ({ dim, index }))
    .sort((a, b) => {
      const rank = (DIMENSION_ORDER[a.dim.status] ?? 3) - (DIMENSION_ORDER[b.dim.status] ?? 3)
      return rank !== 0 ? rank : a.index - b.index
    })
    .map(({ dim }) => dim)
}

/** 饮水卡从底部漫起的比例：无记录也给一点水色，不把空记录画成满杯。 */
export function waterFillFraction(ml: number): number {
  if (!Number.isFinite(ml) || ml <= 0) return 0.14
  return Math.min(1, Math.max(0.18, ml / WATER_GOAL_ML))
}

export type QuickHitKind = 'additive' | 'standard' | 'gi' | 'vegetable' | 'herb_safety'

export interface QuickHit {
  key: string
  kind: QuickHitKind
  title: string
  subtitle: string
  /** 传给对应页面的查询词：添加剂名 / 标准号 / 食物名 / 蔬菜名 / 食养食安关键词。 */
  query: string
  /** 可选缩略图路径（目前用于蔬菜百科条目）。 */
  imageUrl?: string
}

export interface QuickSearchResult {
  hits: QuickHit[]
  empty: boolean
}

/** 全局速查：空白查询没有命中；每个库最多取 3 条，保持添加剂→国标→当季蔬菜→升糖→食养食安的顺序。 */
export function quickSearch(raw: string, now: number = Date.now()): QuickSearchResult {
  const q = raw.trim()
  if (!q) return { hits: [], empty: false }
  const hits: QuickHit[] = []
  for (const additive of AdditiveLibrary.search(q).slice(0, 3)) {
    hits.push({
      key: `additive:${additive.id}`,
      kind: 'additive',
      title: `添加剂 · ${additive.name}`,
      subtitle: `${additive.category} · ${additive.function}`,
      query: additive.name,
    })
  }
  for (const standard of FoodStandardLibrary.search(q).slice(0, 3)) {
    hits.push({
      key: `standard:${standard.code}`,
      kind: 'standard',
      title: `国标 · ${fullCode(standard)}`,
      subtitle: `${standard.title}（${standard.kind}）`,
      query: standard.code,
    })
  }
  const month = SeasonalVegetables.currentMonth(now)
  for (const veg of SeasonalVegetables.search(q, { season: 'all', now }).slice(0, 3)) {
    const status = SeasonalVegetables.seasonStatus(veg, month)
    const gi = SeasonalVegetables.resolveGlycemic(veg)
    const seasonTag =
      status === 'off_season'
        ? `${month}月反季（应季 ${SeasonalVegetables.formatMonths(veg.months)}）`
        : status === 'peak'
          ? `${month}月正当时`
          : `${month}月应季`
    hits.push({
      key: `vegetable:${veg.id}`,
      kind: 'vegetable',
      title: `${status === 'off_season' ? '反季菜' : '当季菜'} · ${veg.name}`,
      subtitle: `${seasonTag} · GI ${GlycemicIndex.formatGi(gi.gi)}（${gi.grade.label}）`,
      query: veg.name,
      imageUrl: SeasonalVegetables.imageUrl(veg),
    })
  }
  for (const food of GlycemicIndex.search(q).slice(0, 3)) {
    hits.push({
      key: `gi:${food.id}`,
      kind: 'gi',
      title: `升糖 · ${food.name}`,
      subtitle: `GI ${GlycemicIndex.formatGi(food.gi)} · ${food.category}`,
      query: food.name,
      imageUrl: GlycemicIndex.imageUrl(food),
    })
  }
  for (const herb of FoodHerbSafety.searchHerbs(q).slice(0, 2)) {
    hits.push({
      key: `herb:${herb.id}`,
      kind: 'herb_safety',
      title: `药食同源 · ${herb.name}`,
      subtitle: `${herb.group} · ${herb.tastyWays.slice(0, 24)}`,
      query: herb.name,
    })
  }
  for (const tip of FoodHerbSafety.searchSafety(q).slice(0, 2)) {
    hits.push({
      key: `safety:${tip.id}`,
      kind: 'herb_safety',
      title: `家庭食安 · ${tip.title}`,
      subtitle: `${tip.category} · ${tip.summary.slice(0, 24)}`,
      query: q,
    })
  }
  return { hits, empty: hits.length === 0 }
}

export const HISTORY_FILTERS = [
  { key: 'ALL', label: '全部' },
  { key: 'GOOD', label: '较均衡' },
  { key: 'ATTENTION', label: '需留意' },
] as const

export type HistoryFilterKey = (typeof HISTORY_FILTERS)[number]['key']

export interface HistoryCounts {
  all: number
  good: number
  attention: number
}

export function historyCounts(items: readonly HistoryEntity[]): HistoryCounts {
  let good = 0
  let attention = 0
  for (const item of items) {
    if (item.verdictLevel === 'good') good += 1
    else if (item.verdictLevel === 'warn' || item.verdictLevel === 'bad') attention += 1
  }
  return { all: items.length, good, attention }
}

export function filterHistory(
  items: readonly HistoryEntity[],
  query: string,
  filter: HistoryFilterKey,
): HistoryEntity[] {
  const byName = ScanSessions.filterByName([...items], query)
  if (filter === 'GOOD') return byName.filter((item) => item.verdictLevel === 'good')
  if (filter === 'ATTENTION') {
    return byName.filter((item) => item.verdictLevel === 'warn' || item.verdictLevel === 'bad')
  }
  return byName
}

/** 记录页默认只展开前两天的分组，更早的收起。 */
export function initialCollapsedDayKeys(days: ReadonlyArray<{ key: number }>): Set<number> {
  return new Set(days.slice(2).map((day) => day.key))
}

export function dayListKey(days: ReadonlyArray<{ key: number }>): string {
  return days.map((day) => day.key).join(',')
}

export function isSearching(query: string, filter: HistoryFilterKey): boolean {
  return query.trim().length > 0 || filter !== 'ALL'
}

/** 「从识别记录加入」的可选项：示例记录不算真实吃过，只取最近 limit 条。 */
export function mealRecordPickableScans(
  history: readonly HistoryEntity[],
  limit = 8,
): HistoryEntity[] {
  return history.filter((item) => !item.isSample).slice(0, limit)
}

/** 记录时间：24 小时内只显示时分，更早的带日期。 */
export function formatHistoryTime(ts: number, now: number): string {
  const date = new Date(ts)
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  const diff = now - ts
  if (diff >= 0 && diff < 86_400_000) return `${hh}:${mm}`
  return `${date.getMonth() + 1}月${date.getDate()}日 ${hh}:${mm}`
}

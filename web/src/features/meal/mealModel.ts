/* [INPUT]: 依赖 core/logic 的 MealItemsCodec/MealDayStats 与 core 的饮食类型（纯函数，不依赖 React/DOM） */
/* [OUTPUT]: 导出饮食页的纯函数：本地日期时间换算、餐次默认值、时间线排序、结构/流派/周报展示文案与餐盘扇区计算 */
/* [POS]: features/meal 的纯逻辑层，供四个页面、子组件与 node 环境 vitest 单测复用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md */

import type { MealFoodEntry, MealJournalMeta } from '../../core/app/Navigation'
import { MealCategories } from '../../core/ai/MealVision'
import type { MealEntity, WaterEntity } from '../../core/data/Entities'
import { DietStatus, type DietDayReport, type DietDimension } from '../../core/engine/DietQuality'
import type { DietSchoolGap } from '../../core/engine/DietSchoolFit'
import type { DietWeekReport } from '../../core/engine/DietWeek'
import type { GlycemicGrade } from '../../core/engine/GlycemicIndex'
import { NutritionSource } from '../../core/engine/MealNutritionEstimator'
import { glycemicBurden, resolvedNutrition } from '../../core/logic/MealDayStats'
import { MealItemsCodec } from '../../core/logic/MealItemsCodec'
import type { DayDetail } from '../../core/logic/MealWeekStats'

export const MEAL_TYPE_OPTIONS = ['早餐', '午餐', '晚餐', '加餐'] as const

const MINUTE = 60_000
const HOUR = 3_600_000
const DAY = 86_400_000

function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

function localDayNumber(ts: number): number {
  const d = new Date(ts)
  return Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / DAY
}

/** 按当前小时给出默认餐次（与 Android 文字记餐的默认一致）。 */
export function defaultMealType(ts: number = Date.now()): string {
  const hour = new Date(ts).getHours()
  if (hour >= 5 && hour <= 10) return '早餐'
  if (hour >= 11 && hour <= 14) return '午餐'
  if (hour >= 17 && hour <= 21) return '晚餐'
  return '加餐'
}

/** 本地 HH:mm。 */
export function formatClock(ts: number): string {
  const d = new Date(ts)
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

/** 本地 MM/DD。 */
export function formatMonthDay(ts: number): string {
  const d = new Date(ts)
  return `${pad2(d.getMonth() + 1)}/${pad2(d.getDate())}`
}

/** 日期选择行的展示文案：当年「12月21日」，跨年带年份。 */
export function formatDateTitle(ts: number, now: number = Date.now()): string {
  const d = new Date(ts)
  const monthDay = `${d.getMonth() + 1}月${d.getDate()}日`
  return d.getFullYear() === new Date(now).getFullYear() ? monthDay : `${d.getFullYear()}年${monthDay}`
}

/** 日期 input 的 value（YYYY-MM-DD，本地时区）。 */
export function toDateInputValue(ts: number): string {
  const d = new Date(ts)
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
}

/** 时间 input 的 value（HH:mm，本地时区）。 */
export function toTimeInputValue(ts: number): string {
  return formatClock(ts)
}

function parseDateInput(value: string): { y: number; m: number; d: number } | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value.trim())
  if (match === null) return null
  const y = Number(match[1])
  const m = Number(match[2])
  const d = Number(match[3])
  if (m < 1 || m > 12 || d < 1 || d > 31) return null
  const check = new Date(y, m - 1, d)
  if (check.getFullYear() !== y || check.getMonth() !== m - 1 || check.getDate() !== d) return null
  return { y, m, d }
}

function parseTimeInput(value: string): { hh: number; mm: number } | null {
  const match = /^(\d{2}):(\d{2})$/.exec(value.trim())
  if (match === null) return null
  const hh = Number(match[1])
  const mm = Number(match[2])
  if (hh < 0 || hh > 23 || mm < 0 || mm > 59) return null
  return { hh, mm }
}

/** 用选中的本地日期替换时间戳的日期，保留原来的时和分；非法输入返回 null。 */
export function applyDateInput(ts: number, value: string): number | null {
  const date = parseDateInput(value)
  if (date === null) return null
  const current = new Date(ts)
  const next = new Date(date.y, date.m - 1, date.d, current.getHours(), current.getMinutes(), 0, 0)
  return Number.isFinite(next.getTime()) ? next.getTime() : null
}

/** 用选中的本地时间替换时间戳的时和分，保留原来的日期；非法输入返回 null。 */
export function applyTimeInput(ts: number, value: string): number | null {
  const time = parseTimeInput(value)
  if (time === null) return null
  const current = new Date(ts)
  const next = new Date(current.getFullYear(), current.getMonth(), current.getDate(), time.hh, time.mm, 0, 0)
  return Number.isFinite(next.getTime()) ? next.getTime() : null
}

/** 相对「今天」的天数差，按本地日历日计算（不用毫秒差，避免夏令时把一天算成 23/25 小时）。 */
export function localDaysAgo(ts: number, now: number = Date.now()): number {
  return Math.round(localDayNumber(now) - localDayNumber(ts))
}

/** 某日期（YYYY-MM-DD）距离今天几天前；非法输入返回 null。 */
export function daysAgoFromDateInput(value: string, now: number = Date.now()): number | null {
  const date = parseDateInput(value)
  if (date === null) return null
  const selected = new Date(date.y, date.m - 1, date.d).getTime()
  return Math.round(localDayNumber(now) - localDayNumber(selected))
}

/** N 天前对应的日期 input value（0 = 今天）。 */
export function dateInputForDaysAgo(daysAgo: number, now: number = Date.now()): string {
  const d = new Date(now)
  d.setHours(12, 0, 0, 0)
  d.setDate(d.getDate() - Math.max(0, Math.trunc(daysAgo)))
  return toDateInputValue(d.getTime())
}

/** 相对日期口语标签：今天 / 昨天 / 前天 / N 天前。 */
export function relativeDayLabel(daysAgo: number): string {
  if (daysAgo <= 0) return '今天'
  if (daysAgo === 1) return '昨天'
  if (daysAgo === 2) return '前天'
  return `${daysAgo} 天前`
}

// —— 单餐与时间线 ——

export interface MealTimelineItem {
  kind: 'meal'
  at: number
  meal: MealEntity
  /** 上一餐（只看餐食，不看饮水）的时间，用于「距上一餐」文案。 */
  prevMealAt: number | null
}

export interface WaterTimelineItem {
  kind: 'water'
  at: number
  water: WaterEntity
}

export type TimelineItem = MealTimelineItem | WaterTimelineItem

/** 餐食与饮水按时间升序排成一条线；同一时间戳按「餐食在前、饮水在后」，再保持原顺序。 */
export function buildTimeline(meals: readonly MealEntity[], waters: readonly WaterEntity[]): TimelineItem[] {
  const sortedMeals = [...meals].sort((a, b) => a.eatenAt - b.eatenAt || a.id - b.id)
  const mealItems: MealTimelineItem[] = sortedMeals.map((meal, index) => ({
    kind: 'meal',
    at: meal.eatenAt,
    meal,
    prevMealAt: index > 0 ? sortedMeals[index - 1]!.eatenAt : null,
  }))
  const waterItems: WaterTimelineItem[] = waters.map((water) => ({ kind: 'water', at: water.at, water }))
  return [...mealItems, ...waterItems]
    .map((item, index) => ({ item, index }))
    .sort((a, b) => a.item.at - b.item.at || Number(a.item.kind === 'water') - Number(b.item.kind === 'water') || a.index - b.index)
    .map((entry) => entry.item)
}

/** 两餐间隔文案；45 分钟内不提示。 */
export function mealGapText(prevAt: number | null, at: number): string {
  if (prevAt === null) return ''
  const gap = at - prevAt
  if (gap < 45 * MINUTE) return ''
  const minutes = Math.round(gap / MINUTE)
  if (minutes < 90) return `距上一餐约 ${minutes} 分钟`
  const hours = gap / HOUR
  const text = hours < 10 ? hours.toFixed(1).replace(/\.0$/, '') : String(Math.round(hours))
  return `距上一餐约 ${text} 小时`
}

/** 食物名按出现顺序去重（空白名忽略）。 */
export function distinctFoodNames(foods: readonly Pick<MealFoodEntry, 'name'>[]): string[] {
  const seen = new Set<string>()
  const out: string[] = []
  for (const food of foods) {
    const name = food.name.trim()
    if (name === '' || seen.has(name)) continue
    seen.add(name)
    out.push(name)
  }
  return out
}

/** 食物名合并成「、」分隔的一行；limit > 0 时超出加「等」。 */
export function foodNamesLine(foods: readonly Pick<MealFoodEntry, 'name'>[], limit = 0): string {
  const names = distinctFoodNames(foods)
  if (names.length === 0) return ''
  if (limit > 0 && names.length > limit) return `${names.slice(0, limit).join('、')} 等 ${names.length} 种`
  return names.join('、')
}

export function categoriesLine(categories: readonly string[]): string {
  return categories.filter((it) => it.trim() !== '').join(' · ')
}

/** 一餐里所有食物（解码 itemsJson）；损坏数据返回空列表。 */
export function mealFoods(meal: MealEntity): MealFoodEntry[] {
  return MealItemsCodec.decode(meal.itemsJson).foods
}

export function mealReview(meal: MealEntity): string {
  return MealItemsCodec.decode(meal.itemsJson).review
}

export function mealJournal(meal: MealEntity): MealJournalMeta {
  return MealItemsCodec.decode(meal.itemsJson).journal
}

/** 一餐可展示的热量文案（没有估算时返回空串，不假装是 0）。 */
export function mealKcalText(meal: MealEntity): string {
  const nutrition = resolvedNutrition(meal)
  if (nutrition === null || !(nutrition.kcal > 0)) return ''
  return `约 ${Math.round(nutrition.kcal)} kcal`
}

export function mealProteinText(meal: MealEntity): string {
  const nutrition = resolvedNutrition(meal)
  if (nutrition === null || !(nutrition.protein > 0)) return ''
  return `蛋白 ${Math.round(nutrition.protein)} g`
}

/** 升糖标签：低/中/高；没有对应食物时为 null。 */
export function glycemicTag(meal: MealEntity): string | null {
  const burden = glycemicBurden(meal)
  if (burden.grade === null) return null
  return `升糖${gradeLabel(burden.grade)}`
}

function gradeLabel(grade: GlycemicGrade): string {
  switch (grade.key) {
    case 'low':
      return '低'
    case 'medium':
      return '中'
    default:
      return '高'
  }
}

/** 营养估算来源的简短标签（对齐 engine 的 confidenceLabel）。 */
export function nutritionSourceLabel(source: NutritionSource | null | undefined): string {
  switch (source) {
    case NutritionSource.PACKAGED_EXACT:
      return '包装精确'
    case NutritionSource.LOCAL_TABLE_CALIBRATED:
      return '本地表校准'
    case NutritionSource.AI_ESTIMATED:
      return 'AI 估算'
    case NutritionSource.LOCAL_DEFAULT:
      return '常份参考'
    default:
      return ''
  }
}

/** 一餐里出现过的营养来源（按可信度从高到低排序、去重）。 */
export function mealNutritionSources(foods: readonly MealFoodEntry[]): NutritionSource[] {
  const order: NutritionSource[] = [
    NutritionSource.PACKAGED_EXACT,
    NutritionSource.LOCAL_TABLE_CALIBRATED,
    NutritionSource.AI_ESTIMATED,
    NutritionSource.LOCAL_DEFAULT,
  ]
  const present = new Set<NutritionSource>()
  for (const food of foods) {
    if (food.nutritionSource !== null) present.add(food.nutritionSource)
  }
  return order.filter((source) => present.has(source))
}

/** 整餐估算来源的一句话：单一来源给标签，多种来源给「混合估算」。 */
export function mealSourceText(foods: readonly MealFoodEntry[]): string {
  const sources = mealNutritionSources(foods)
  if (sources.length === 0) return ''
  if (sources.length === 1) return nutritionSourceLabel(sources[0])
  return '混合估算'
}

// —— 膳食结构 / 餐盘 ——

/** 状态口语标签：良好 / 留意 / 需补。 */
export function dietStatusLabel(status: string): string {
  if (status === DietStatus.WARN) return '需补'
  if (status === DietStatus.INFO) return '留意'
  return '良好'
}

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

/** 十维短标签（图例小字），未知维度回退到标题前几个字。 */
export function dimensionShortLabel(id: string, title = ''): string {
  return DIMENSION_SHORT_LABELS[id] ?? (title.trim().slice(0, 4) || id)
}

/** 只列需补（WARN）的维度；特别关注优先，常规维度随后。 */
export function notableGaps(report: DietDayReport): DietDimension[] {
  const specialWarn = report.special.filter((it) => it.status === DietStatus.WARN)
  const normalWarn = report.dimensions.filter((it) => it.status === DietStatus.WARN)
  return [...specialWarn, ...normalWarn]
}

export function specialWarns(report: DietDayReport): DietDimension[] {
  return report.special.filter((it) => it.status === DietStatus.WARN)
}

export function warnCount(dimensions: readonly DietDimension[]): number {
  return dimensions.filter((it) => it.status === DietStatus.WARN).length
}

/** 结构结论文案：无缺口时「结构良好」，否则「N 项待补」。 */
export function structureSummaryText(report: DietDayReport): string {
  const count = warnCount(report.dimensions)
  if (count === 0) return report.foodKinds > 0 ? '结构良好' : '还没有可评估的餐食'
  return `${count} 项待补`
}

/** 流派对照里需要补的缺口（只列 WARN）。 */
export function schoolWarnGaps(gaps: readonly DietSchoolGap[]): DietSchoolGap[] {
  return gaps.filter((it) => it.status === DietStatus.WARN)
}

export function schoolFitSummaryText(schoolTitle: string, warnGaps: number): string {
  return warnGaps === 0 ? `相对「${schoolTitle}」：今天大体贴近` : `相对「${schoolTitle}」：${warnGaps} 项可调整`
}

export interface PlateSegment {
  category: string
  count: number
  /** 归一化后的起止位置（0–1），相邻扇区在数组内首尾相接。 */
  start: number
  end: number
}

/** 餐盘扇区：按出现过的分类（MealCategories 顺序）统计食物条目数。 */
export function plateSegments(
  foods: readonly Pick<MealFoodEntry, 'category'>[],
  fallbackOrder: readonly string[] = MealCategories.ALL,
): PlateSegment[] {
  const counts = new Map<string, number>()
  for (const food of foods) {
    if (food.category.trim() === '') continue
    counts.set(food.category, (counts.get(food.category) ?? 0) + 1)
  }
  const total = [...counts.values()].reduce((sum, it) => sum + it, 0)
  if (total === 0) return []
  const ordered = fallbackOrder.filter((category) => counts.has(category))
  for (const category of counts.keys()) {
    if (!ordered.includes(category)) ordered.push(category)
  }
  let cursor = 0
  const out: PlateSegment[] = []
  for (const category of ordered) {
    const count = counts.get(category) ?? 0
    const start = cursor / total
    cursor += count
    out.push({ category, count, start, end: cursor / total })
  }
  return out
}

/** 中心数字：按去重后的食物名称数（与「食物种类 X / 12 种」口径一致）。 */
export function foodKindCount(foods: readonly Pick<MealFoodEntry, 'name'>[]): number {
  return distinctFoodNames(foods).length
}

// —— 周报 ——

export function hasWeekContent(report: DietWeekReport | null | undefined): boolean {
  return report !== null && report !== undefined && report.recordedDays > 0
}

/** 一天里需要补的常规维度个数（记录不全不判缺口）。 */
export function dayWarnCount(day: DayDetail): number {
  if (day.report.recordIncomplete) return 0
  return warnCount(day.report.dimensions)
}

/** 周报里一天的维度圆点（用于折叠头部一行显示）。 */
export function dayDimensionDots(day: DayDetail): { id: string; title: string; status: string }[] {
  return day.report.dimensions.map((it) => ({ id: it.id, title: it.title, status: it.status }))
}

/** 周报按天的标题副文案。 */
export function dayStatusText(day: DayDetail): string {
  if (day.report.recordIncomplete) return '这天记录不全'
  const warns = dayWarnCount(day)
  if (warns === 0) return day.mealCount > 0 ? '结构良好' : '未记录'
  return `${warns} 项待补`
}

// —— 确认页草稿辅助 ——

export function draftHasNamedFood(foods: readonly Pick<MealFoodEntry, 'name'>[]): boolean {
  return foods.some((food) => food.name.trim() !== '')
}

/** 克数夹在 1–2000 的整数；非法值返回 null（供输入框提交时判断）。 */
export function clampGrams(grams: number): number {
  if (!Number.isFinite(grams)) return 1
  return Math.min(2000, Math.max(1, Math.round(grams)))
}

export type GramsAction = 'minus' | 'plus' | 'half' | 'double'

/** 克数微调：-25g / +25g / ×0.5 / ×1.5；没有克数时返回 null（不凭空创建）。 */
export function adjustGrams(current: number | null | undefined, action: GramsAction): number | null {
  if (current === null || current === undefined || !Number.isFinite(current) || current <= 0) return null
  switch (action) {
    case 'minus':
      return clampGrams(current - 25)
    case 'plus':
      return clampGrams(current + 25)
    case 'half':
      return clampGrams(current * 0.5)
    case 'double':
      return clampGrams(current * 1.5)
  }
}

/** 解析克数输入框：只接受 1–2000 的整数（允许前后空白）。 */
export function parseGramsInput(raw: string): number | null {
  const text = raw.trim()
  if (!/^\d{1,4}$/.test(text)) return null
  const value = Number(text)
  if (value < 1 || value > 2000) return null
  return value
}

/** 保存按钮是否可用：至少一条食物有名字，且当前不在保存中。 */
export function canSaveDraft(foods: readonly Pick<MealFoodEntry, 'name'>[], saving: boolean): boolean {
  return !saving && draftHasNamedFood(foods)
}

/** 文字记餐（未拍实景照）的暖底餐食兜底图：按食物关键词与餐次挑最贴近的 8 种常见餐型之一。 */
export function mealFallbackImageUrl(meal: Pick<MealEntity, 'mealType' | 'itemsJson'>): string {
  const foods = MealItemsCodec.decode(meal.itemsJson).foods
  const text = foods.map((f) => `${f.name} ${f.category}`).join(' ')
  const hasAny = (re: RegExp): boolean => re.test(text)

  if (hasAny(/沙拉|轻食|牛油果|鸡胸|波奇|生菜拌|羽衣甘蓝/)) return '/meals/salad_light.jpg'
  if (hasAny(/面条|拉面|牛肉面|汤面|拌面|炸酱面|热干面|挂面|米粉|河粉|米线|螺蛳粉|粉丝|乌冬|意面|荞麦面/)) {
    return '/meals/noodles.jpg'
  }
  if (hasAny(/粥|小米粥|燕麦粥|汤|银耳|糊|胡辣汤|豆腐脑/)) return '/meals/soup_porridge.jpg'
  if (hasAny(/饺子|水饺|煎饺|包子|小笼包|馄饨|抄手|烧麦|锅贴|生煎|便当|盒饭|汉堡|三明治|披萨/)) {
    return '/meals/fast_meal.jpg'
  }
  if (
    foods.length > 0 &&
    foods.every((f) => /饮料|饮品|咖啡|拿铁|美式|奶茶|茶|豆浆|牛奶|酸奶|果汁|可乐|雪碧|气泡水/.test(`${f.name} ${f.category}`))
  ) {
    return '/meals/drink.jpg'
  }
  if (
    foods.length > 0 &&
    foods.every((f) => /水果|坚果|苹果|香蕉|橙|柑|梨|葡萄|草莓|蓝莓|猕猴桃|西瓜|桃|芒|杏仁|核桃|腰果|开心果|零食|加餐/.test(`${f.name} ${f.category}`))
  ) {
    return '/meals/fruit_snack.jpg'
  }
  if (meal.mealType === '早餐' || hasAny(/吐司|面包|鸡蛋|荷包蛋|水煮蛋|油条|煎饼|麦片|燕麦/)) {
    return '/meals/breakfast.jpg'
  }
  if (meal.mealType === '加餐') return '/meals/fruit_snack.jpg'
  return '/meals/home_cook.jpg'
}

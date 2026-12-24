/**
 * [INPUT]: 依赖 ./MealItemsCodec、./MealDayStats 的 toDietMeal/resolvedNutrition/toCompanionRecord、./WaterStats、../ai/MealVision 的 MealCategories、../app/Navigation 的 MealFoodEntry、../data/Entities 的 MealEntity/WaterEntity、../engine/DietQuality 的 DietQuality/DietStatus、../engine/DietWeek 的 DietWeek/DietWeekDay/DietWeekReport、../engine/MealClock 的 MealClock、../engine/MealCompanion 的 MealCompanion、../engine/MealLog 的 FoodNutrition/DailyNutritionTarget、../engine/MealCompanion 的 PersonalPattern
 * [OUTPUT]: 导出 dayDetail 工厂、DayDetail、Insight、MealWeekTone、WeekIntake、DaySegmentRecorded/DaySegmentEmpty/DaySegment 类型与 MealWeekStats（byDay、isCompleteDay、weekIntake、daySegments、foldedGoodLabel、weekReport、personalPatterns、streakDays、insights）
 * [POS]: 近 7 天饮食汇总（膳食结构 + 营养趋势 + 个人体感/场景规律）（对应 Android vm/MealWeekStats.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { MealCategories } from '../ai/MealVision'
import type { MealFoodEntry } from '../app/Navigation'
import type { MealEntity, WaterEntity } from '../data/Entities'
import { DietQuality, DietStatus } from '../engine/DietQuality'
import type { SpecialGroup } from '../engine/DietQuality'
import type { DietDayReport } from '../engine/DietQuality'
import { DietWeek, DietWeekDay } from '../engine/DietWeek'
import type { DietWeekReport } from '../engine/DietWeek'
import { EatingMethod } from '../engine/EatingMethod'
import { MealClock } from '../engine/MealClock'
import { MealCompanion } from '../engine/MealCompanion'
import type { PersonalPattern } from '../engine/MealCompanion'
import type { DailyNutritionTarget } from '../engine/MealLog'
import { FoodNutrition } from '../engine/MealLog'
import { MealItemsCodec } from './MealItemsCodec'
import { resolvedNutrition, toCompanionRecord, toDietMeal } from './MealDayStats'
import { WaterStats } from './WaterStats'

export interface DayDetail {
  dateKey: string
  label: string
  mealCount: number
  foods: MealFoodEntry[]
  meals: MealEntity[]
  /** 当天的膳食结构评估；无记录时为空报告。 */
  report: DietDayReport
  /** 当天估算营养总计（若该天记录含营养估算）。 */
  nutrition: FoodNutrition | null
  /** 这天的记录可以代表整天的摄入，见 isCompleteDay；只有这样的天才计入日均。 */
  completeRecord: boolean
  categories: string[]
  hasVegetable: boolean
  hasProtein: boolean
  statusOf(dimensionId: string): DietStatus
}

export interface Insight {
  text: string
  tone: MealWeekTone
}

/** 对应 Kotlin MealWeekStats.Tone（嵌套枚举按仓库约定展平为 MealWeekTone）。 */
export enum MealWeekTone {
  INFO = 'INFO',
  WARN = 'WARN',
  GOOD = 'GOOD',
}

/**
 * 近 7 天的日均估算摄入。avgKcal/avgProtein 只按记录完整的 completeDays 天计算，
 * 没有完整日时为 null。
 */
export interface WeekIntake {
  avgKcal: number | null
  avgProtein: number | null
  completeDays: number
}

/** 周报列表的一段：有记录的一天，或连续几天都没有记录（压成一行显示）。 */
export interface DaySegmentRecorded {
  kind: 'recorded'
  day: DayDetail
}

export interface DaySegmentEmpty {
  kind: 'empty'
  days: DayDetail[]
  label: string
}

export type DaySegment = DaySegmentRecorded | DaySegmentEmpty

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function dayKey(ts: number): string {
  const d = new Date(ts)
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
}

function dayLabel(ts: number): string {
  const d = new Date(ts)
  return `${pad2(d.getMonth() + 1)}/${pad2(d.getDate())}`
}

function startOfDay(ts: number): number {
  const d = new Date(ts)
  d.setHours(0, 0, 0, 0)
  return d.getTime()
}

/**
 * DayDetail 工厂：对齐 Kotlin 数据类构造参数与默认值（report 默认空日评估，nutrition=null，completeRecord=false）；
 * categories/hasVegetable/hasProtein 与 statusOf 为派生成员。
 */
export function dayDetail(
  dateKey: string,
  label: string,
  mealCount: number,
  foods: MealFoodEntry[],
  meals: MealEntity[],
  report: DietDayReport = DietQuality.analyzeDay([]),
  nutrition: FoodNutrition | null = null,
  completeRecord = false,
): DayDetail {
  const categories = MealCategories.orderedPresent(new Set(foods.map((it) => it.category)))
  return {
    dateKey,
    label,
    mealCount,
    foods,
    meals,
    report,
    nutrition,
    completeRecord,
    categories,
    hasVegetable: categories.includes(MealCategories.VEGETABLE),
    hasProtein: categories.includes(MealCategories.PROTEIN),
    statusOf(dimensionId: string): DietStatus {
      return report.dimensions.find((it) => it.id === dimensionId)?.status ?? DietStatus.INFO
    },
  }
}

/**
 * 近 7 天饮食汇总（膳食结构 + 营养趋势 + 个人体感/场景规律）。纯本地计算，不调用模型。
 */
export const MealWeekStats = {
  /**
   * 近 days 天（含今天）每天一条，带上当天记录、结构评估与营养总计，按时间升序。
   * waters 按记录时间归到各天，作为当天的饮水量参与评估；不传则各天都按没有饮水记录处理。
   */
  byDay(
    meals: readonly MealEntity[],
    now: number,
    groups: ReadonlySet<SpecialGroup> = new Set<SpecialGroup>(),
    days = 7,
    waters: readonly WaterEntity[] = [],
    eatingSchedule?: import('../engine/EatingMethod').EatingScheduleInput | null,
  ): DayDetail[] {
    const window = Math.min(14, Math.max(1, Math.trunc(days)))
    const grouped = new Map<string, MealEntity[]>()
    for (const m of meals) {
      const key = dayKey(m.eatenAt)
      const list = grouped.get(key)
      if (list) list.push(m)
      else grouped.set(key, [m])
    }
    const waterByDay = new Map<string, number>()
    const waterGroups = new Map<string, WaterEntity[]>()
    for (const w of waters) {
      const key = dayKey(w.at)
      const list = waterGroups.get(key)
      if (list) list.push(w)
      else waterGroups.set(key, [w])
    }
    for (const [key, list] of waterGroups) waterByDay.set(key, WaterStats.totalMl(list))
    const todayKey = dayKey(now)
    const cal = new Date(startOfDay(now))
    cal.setDate(cal.getDate() - (window - 1))
    const out: DayDetail[] = []
    for (let i = 0; i < window; i += 1) {
      const ts = cal.getTime()
      const key = dayKey(ts)
      const list = (grouped.get(key) ?? []).slice().sort((a, b) => a.eatenAt - b.eatenAt)
      const foods = list.flatMap((it) => MealItemsCodec.decode(it.itemsJson).foods)
      const dietMeals = list.map(toDietMeal)
      // 今天可能还没过完：只按已过用餐时间的正餐判断规律；过去的日子正餐不足两顿时标为记录不全。
      const report = DietQuality.analyzeDay(
        dietMeals,
        waterByDay.get(key) ?? 0,
        new Set<SpecialGroup>(groups),
        key === todayKey ? now : null,
        true,
        eatingSchedule,
      )
      const mealNuts: FoodNutrition[] = []
      for (const m of list) {
        const n = resolvedNutrition(m)
        if (n !== null) mealNuts.push(n)
      }
      const nut = mealNuts.length > 0 ? mealNuts.reduce((a, b) => a.plus(b), FoodNutrition.ZERO) : null
      const complete = MealWeekStats.isCompleteDay(report, key === todayKey, now, eatingSchedule, list)
      out.push(dayDetail(key, dayLabel(ts), list.length, foods, list, report, nut, complete))
      cal.setDate(cal.getDate() + 1)
    }
    return out
  },

  /**
   * 这天的记录能否代表整天摄入：至少记了 DietQuality.COMPLETE_DAY_MAIN_MEALS 顿正餐；
   * 今天还要等计划内餐次的用餐时间或进食窗口结束，否则半天合计会把日均拉低。
   */
  isCompleteDay(
    report: DietDayReport,
    isToday: boolean,
    now: number,
    eatingSchedule?: import('../engine/EatingMethod').EatingScheduleInput | null,
    todayMeals: readonly MealEntity[] = [],
  ): boolean {
    if (report.mainMealCount < DietQuality.COMPLETE_DAY_MAIN_MEALS) return false
    if (!isToday) return true
    const plan = eatingSchedule ? EatingMethod.plan(eatingSchedule, todayMeals, now) : null
    return MealClock.phaseOf(now, plan && plan.active ? plan : null).upcomingMainMeals.length === 0
  },

  /** 近 7 天一条营养估算都没有时返回 null（界面不显示日均区域）。 */
  weekIntake(days: readonly DayDetail[]): WeekIntake | null {
    const estimated = days.filter((it) => it.mealCount > 0 && (it.nutrition?.kcal ?? 0.0) > 0.0)
    if (estimated.length === 0) return null
    const complete = estimated.filter((it) => it.completeRecord)
    const avgKcal =
      complete.length > 0
        ? Math.round(complete.reduce((sum, it) => sum + it.nutrition!.kcal, 0.0) / complete.length)
        : null
    const avgProtein =
      complete.length > 0
        ? Math.round(complete.reduce((sum, it) => sum + it.nutrition!.protein, 0.0) / complete.length)
        : null
    return { avgKcal, avgProtein, completeDays: complete.length }
  },

  /** 按时间顺序把连续的未记录日合并成一段，有记录的日子各自一段。 */
  daySegments(days: readonly DayDetail[]): DaySegment[] {
    const out: DaySegment[] = []
    let pendingEmpty: DayDetail[] = []
    const flush = (): void => {
      if (pendingEmpty.length > 0) {
        const list = pendingEmpty
        const label =
          list.length === 1 ? list[0]!.label : `${list[0]!.label}–${list[list.length - 1]!.label}`
        out.push({ kind: 'empty', days: list, label })
        pendingEmpty = []
      }
    }
    for (const d of days) {
      if (d.mealCount > 0) {
        flush()
        out.push({ kind: 'recorded', day: d })
      } else {
        pendingEmpty.push(d)
      }
    }
    flush()
    return out
  },

  /** 展开一天时折叠起来的「良好」维度入口文案。 */
  foldedGoodLabel(notableCount: number, goodCount: number): string {
    return notableCount === 0 ? `${goodCount} 项都良好` : `另有 ${goodCount} 项良好`
  },

  /**
   * 近 7 天膳食结构周报：把每天的 DayDetail.report 聚合成亮点 / 需注意 / 下周补法。
   * 纯本地，食物种类按名称跨天去重。
   */
  weekReport(days: readonly DayDetail[]): DietWeekReport {
    const weekDays = days.map((it) => DietWeekDay(it.dateKey, it.report))
    const names = new Set(
      days.flatMap((it) => it.foods.map((f) => f.name.trim())).filter((it) => it !== ''),
    )
    return DietWeek.analyze(weekDays, names)
  },

  /** 个人规律发现（结合场景、饱腹感、餐后体感与热量/蛋白节奏）。今天未过完时不计入多日均值。 */
  personalPatterns(
    days: readonly DayDetail[],
    target: DailyNutritionTarget | null = null,
    todayDateKey: string | null = null,
    nowMillis = 0,
    eatingSchedule?: import('../engine/EatingMethod').EatingScheduleInput | null,
  ): PersonalPattern[] {
    const records = days.flatMap((day) => day.meals.map((it) => toCompanionRecord(it, day.dateKey)))
    const todayMeals =
      todayDateKey !== null ? (days.find((d) => d.dateKey === todayDateKey)?.meals ?? []) : []
    return MealCompanion.analyzePatterns(
      records,
      target,
      todayDateKey,
      nowMillis,
      eatingSchedule,
      todayMeals,
    )
  },

  /** 连续记录天数。传入的天数窗口决定上限，调用方可用 14 天而不是只看近 7 天。 */
  streakDays(days: readonly DayDetail[]): number {
    const recorded = new Set(days.filter((it) => it.mealCount > 0).map((it) => it.dateKey))
    const desc = days.map((it) => it.dateKey).reverse()
    return MealCompanion.computeStreak(recorded, desc)
  },

  /** 基于结构评估的定性提示。 */
  insights(days: readonly DayDetail[]): Insight[] {
    const recorded = days.filter((it) => it.mealCount > 0)
    if (recorded.length === 0) {
      return [{ text: '近 7 天还没有餐食记录，先从拍下第一餐开始吧。', tone: MealWeekTone.INFO }]
    }
    const out: Insight[] = []
    if (recorded.length < 3) {
      out.push({ text: `近 7 天只记录了 ${recorded.length} 天，坚持记录更能看出规律。`, tone: MealWeekTone.INFO })
    }
    // 只记了一顿的过去日，缺蔬菜、缺蛋白多半是没记，不拿来下结构结论。
    const assessed = recorded.filter((it) => !it.report.recordIncomplete)
    const incomplete = recorded.length - assessed.length
    if (incomplete > 0) {
      out.push({ text: `有 ${incomplete} 天记录不全，没有计入结构统计。`, tone: MealWeekTone.INFO })
    }
    const warnDays = assessed.filter((it) => it.report.hasWarn).length
    if (warnDays > 0) {
      out.push({
        text: `有 ${warnDays} 天在膳食结构上有需要注意的地方，具体见每天的结构评估。`,
        tone: warnDays >= 3 ? MealWeekTone.WARN : MealWeekTone.INFO,
      })
    }
    const noVegFruit = assessed.filter((it) => it.statusOf(DietQuality.ID_VEG_FRUIT) === DietStatus.WARN).length
    if (noVegFruit > 0) {
      out.push({
        text: `有 ${noVegFruit} 天没吃到蔬菜或水果，注意补充绿叶菜与新鲜水果。`,
        tone: noVegFruit >= 3 ? MealWeekTone.WARN : MealWeekTone.INFO,
      })
    }
    const noProtein = assessed.filter((it) => it.statusOf(DietQuality.ID_PROTEIN) !== DietStatus.GOOD).length
    if (noProtein > 0) {
      out.push({
        text: `有 ${noProtein} 天蛋白来源不足或偏单一，可换着吃鱼、蛋、豆制品和瘦肉。`,
        tone: noProtein >= 3 ? MealWeekTone.WARN : MealWeekTone.INFO,
      })
    }
    if (out.length === 0) {
      out.push({
        text: `过去一周有 ${recorded.length} 天记录，膳食结构比较齐全，继续保持。`,
        tone: MealWeekTone.GOOD,
      })
    }
    return out
  },
}

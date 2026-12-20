import { DietQuality, DietStatus, type DietDayReport } from './DietQuality'

/**
 * 一周里某一天的结构快照，供周报聚合使用。
 * dateKey 是日期标识，便于跨层对账；report 是当天 DietQuality.analyzeDay 的结果。
 */
export interface DietWeekDay {
  dateKey: string
  report: DietDayReport
}

export function DietWeekDay(dateKey: string, report: DietDayReport): DietWeekDay {
  return { dateKey, report }
}

/** 单个维度在一周内的出现频次。 */
export interface DietWeekDimensionStat {
  id: string
  title: string
  warnDays: number
  goodDays: number
  infoDays: number
  readonly recordedDays: number
}

export function DietWeekDimensionStat(
  id: string,
  title: string,
  warnDays: number,
  goodDays: number,
  infoDays: number,
): DietWeekDimensionStat {
  return {
    id,
    title,
    warnDays,
    goodDays,
    infoDays,
    get recordedDays(): number {
      return this.warnDays + this.goodDays + this.infoDays
    },
  }
}

/**
 * 近 7 天膳食结构周报。纯本地、不含热量/克数。
 *
 * highlights 是做得好的地方，concerns 是反复出现的缺口，tips 是下周可执行的补法，
 * 都由规则生成，保证口径稳定可复现。
 */
export interface DietWeekReport {
  recordedDays: number
  totalFoodKinds: number
  dimensionStats: DietWeekDimensionStat[]
  highlights: string[]
  concerns: string[]
  tips: string[]
  summary: string
  /** 有记录但记录不全（见 DietDayReport.recordIncomplete）、没有计入维度统计的天数。 */
  incompleteDays: number
  readonly hasContent: boolean
}

export function DietWeekReport(
  recordedDays: number,
  totalFoodKinds: number,
  dimensionStats: DietWeekDimensionStat[],
  highlights: string[],
  concerns: string[],
  tips: string[],
  summary: string,
  incompleteDays = 0,
): DietWeekReport {
  return {
    recordedDays,
    totalFoodKinds,
    dimensionStats,
    highlights,
    concerns,
    tips,
    summary,
    incompleteDays,
    get hasContent(): boolean {
      return this.recordedDays > 0
    },
  }
}

/** 指南建议每周食物种类 ≥25。 */
const WEEKLY_KIND_TARGET = 25

/** 某维 WARN 天数达到此阈值才进入「需注意」。 */
const WARN_DAY_THRESHOLD = 3

function tipsFor(stats: DietWeekDimensionStat[]): string[] {
  const map: Record<string, string> = {
    [DietQuality.ID_DIVERSITY]: '每天多加 1–2 样不同食物，凑够 12 种',
    [DietQuality.ID_VEG_FRUIT]: '保证每天有一份深色蔬菜或一份水果',
    [DietQuality.ID_DAIRY_SOY_NUTS]: '每天留一杯奶、一份豆制品或一小把坚果',
    [DietQuality.ID_WHOLE_GRAIN]: '主食里固定换一份全谷杂粮或薯类',
    [DietQuality.ID_PROTEIN]: '蛋白换着吃鱼、禽、蛋、豆，少选加工肉',
    [DietQuality.ID_OIL_SALT]: '少油炸、少腌制，清淡几餐',
    [DietQuality.ID_SUGAR]: '含糖饮料换成白水或无糖茶',
    [DietQuality.ID_GLYCEMIC]: '主食掺点糙米、燕麦或杂豆，少油炸甜饮',
    [DietQuality.ID_REGULARITY]: '三餐尽量按点，别连续漏餐',
    [DietQuality.ID_WATER]: '记得补水，一天大约 1500 ml',
  }
  return stats
    .filter((it) => it.warnDays >= WARN_DAY_THRESHOLD)
    .map((it) => map[it.id])
    .filter((tip): tip is string => tip !== undefined)
}

function buildSummary(
  recordedDays: number,
  kinds: number,
  concerns: string[],
  highlights: string[],
  incompleteDays: number,
): string {
  const head = `近 7 天记了 ${recordedDays} 天，约 ${kinds} 种食物。`
  const note = incompleteDays > 0 ? `其中 ${incompleteDays} 天记录不全，未计入结构统计。` : ''
  if (incompleteDays >= recordedDays) return head + note
  const focus = concerns[0] ?? highlights[0]
  return head + note + (focus !== undefined ? `${focus}。` : '结构大体平稳，继续保持。')
}

/**
 * 周报聚合：输入近 7 天每天的结构评估，输出「亮点 / 需注意 / 下周补法」。
 * 只统计有记录的天；无记录时返回空周报，不编造结论。
 * 记录不全的过去日只计入「记了几天、吃了几种」，不计入各维度的良好/需补天数。
 */
export const DietWeek = {
  WEEKLY_KIND_TARGET,
  WARN_DAY_THRESHOLD,

  analyze(days: DietWeekDay[], uniqueFoodNames?: Set<string>): DietWeekReport {
    if (uniqueFoodNames === undefined) return analyzeDays(days)

    const base = analyzeDays(days)
    if (!base.hasContent) return base
    const kinds = new Set(
      [...uniqueFoodNames].map((it) => it.trim()).filter((it) => it !== ''),
    ).size
    const kindsToUse = kinds > 0 ? kinds : base.totalFoodKinds
    const summary = buildSummary(
      base.recordedDays,
      kindsToUse,
      base.concerns,
      base.highlights,
      base.incompleteDays,
    )
    const highlights = base.highlights.slice()
    if (
      kindsToUse >= WEEKLY_KIND_TARGET &&
      !highlights.some((it) => it.includes('种类'))
    ) {
      highlights.unshift(`一周吃了约 ${kindsToUse} 种食物，达到指南建议`)
    } else if (
      kindsToUse > 0 &&
      kindsToUse < WEEKLY_KIND_TARGET &&
      !highlights.some((it) => it.includes('种类'))
    ) {
      // 种类不足不算 highlight，留给 concerns/tips
    }
    const concerns = base.concerns.slice()
    if (
      kindsToUse >= 1 &&
      kindsToUse < WEEKLY_KIND_TARGET &&
      !concerns.some((it) => it.includes('种类'))
    ) {
      concerns.unshift(`一周约 ${kindsToUse} 种食物，指南建议每周 ≥${WEEKLY_KIND_TARGET} 种`)
    }
    return DietWeekReport(
      base.recordedDays,
      kindsToUse,
      base.dimensionStats,
      highlights.slice(0, 3),
      concerns.slice(0, 4),
      mergeKindTip(base.tips, kindsToUse),
      summary,
      base.incompleteDays,
    )
  },
}

function mergeKindTip(tips: string[], kinds: number): string[] {
  if (kinds >= WEEKLY_KIND_TARGET) return tips
  // 周报界面在每条补法前加「下周试试：」，补法本身不写「下周」，免得重复。
  const tip = `多换几种食物，朝每周 ${WEEKLY_KIND_TARGET} 种靠近`
  const merged: string[] = []
  for (const t of [tip, ...tips]) {
    if (!merged.includes(t)) merged.push(t)
  }
  return merged.slice(0, 3)
}

function analyzeDays(days: DietWeekDay[]): DietWeekReport {
  const recorded = days.filter((it) => it.report.foodKinds > 0)
  if (recorded.length === 0) {
    return DietWeekReport(
      0,
      0,
      [],
      [],
      [],
      [],
      '近 7 天还没有餐食记录，先从拍下第一餐开始吧。',
    )
  }

  // 默认用每天种类数求和作为「粗种类」；真正跨天去重由 analyze(days, uniqueFoodNames) 覆盖。
  const roughKinds = recorded.reduce((sum, it) => sum + it.report.foodKinds, 0)
  const assessed = recorded.filter((it) => !it.report.recordIncomplete)
  const incompleteDays = recorded.length - assessed.length

  const titleById = new Map<string, string>()
  for (const day of assessed) {
    for (const d of day.report.dimensions) {
      if (!titleById.has(d.id)) titleById.set(d.id, d.title)
    }
  }
  const stats: DietWeekDimensionStat[] = []
  for (const [id, title] of titleById) {
    let warn = 0
    let good = 0
    let info = 0
    for (const day of assessed) {
      const status = day.report.dimensions.find((it) => it.id === id)?.status
      if (status === DietStatus.WARN) warn++
      else if (status === DietStatus.GOOD) good++
      else if (status === DietStatus.INFO) info++
    }
    stats.push(DietWeekDimensionStat(id, title, warn, good, info))
  }

  const highlights: string[] = []
  const concerns: string[] = []
  for (const s of stats) {
    if (s.goodDays >= WARN_DAY_THRESHOLD && s.warnDays === 0) {
      highlights.push(`${s.title}有 ${s.goodDays} 天表现良好`)
    }
    if (s.warnDays >= WARN_DAY_THRESHOLD) {
      concerns.push(`${s.title}有 ${s.warnDays} 天需要注意`)
    }
  }
  if (recorded.length >= 5) {
    highlights.unshift(`这周坚持记录了 ${recorded.length} 天`)
  }

  const tips = tipsFor(stats).slice(0, 3)
  const summary = buildSummary(recorded.length, roughKinds, concerns, highlights, incompleteDays)

  return DietWeekReport(
    recorded.length,
    roughKinds,
    stats,
    highlights.slice(0, 3),
    concerns.slice(0, 4),
    tips,
    summary,
    incompleteDays,
  )
}

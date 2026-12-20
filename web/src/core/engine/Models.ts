import type { LabelCheckIssue } from './LabelCheck'

/** 解析出的单行营养素。 */
export interface ParsedRow {
  key: string
  name: string
  value: number
  unit: string
  rawValue: number
  rawUnit: string
  cmp: string
  nrvPercent: number | null
  raw: string
  assumedUnit: boolean
  converted: boolean
  fromFallback: boolean
}

/** 解析结果。 */
export interface ParsedLabel {
  ok: boolean
  basis: string
  basisLabel: string
  servingSize: number | null
  servingUnit: string
  nutrients: Record<string, number>
  rows: ParsedRow[]
  warnings: string[]
  rawText: string
}

/** 供能比单项检查。 */
export interface RatioCheck {
  key: string
  label: string
  percent: number
  rangeMin: number
  rangeMax: number
  ok: boolean
  severity: string
  msg: string
}

/** 供能比分析。 */
export interface EnergyAnalysis {
  totalKJ: number
  labelKJ: number | null
  computedKJ: number
  ratios: Record<string, number>
  checks: RatioCheck[]
}

/** 营养声称。 */
export interface Claim {
  type: string
  label: string
  severity: string
}

/** 营养表明细行。 */
export interface NutrientRow {
  key: string
  name: string
  unit: string
  per100: number
  nrvPercent: number | null
  nrv: number | null
  claim: Claim | null
}

/** 警示/提示项。 */
export interface Advisory {
  key: string
  name: string
  msg: string
  severity: string
  value: number
}

/** 每日上限单项。 */
export interface DailyLimitItem {
  key: string
  name: string
  per100: number
  unit: string
  limit: number
  limitUnit: string
  maxGrams: number
  advice: string
}

/** 每日上限结论。 */
export interface DailyLimit {
  items: DailyLimitItem[]
  binding: DailyLimitItem | null
  servingSize: number | null
  maxGrams: number | null
  maxServings: number | null
}

/**
 * 综合判定。
 *
 * missingCore 是 GB 28050 强制标示项（能量、蛋白质、脂肪、碳水化合物、钠）中未读到的项；
 * partial 为 true 表示只缺 1 项、结论基于部分数据，需要向用户标明。
 */
export interface Verdict {
  level: string
  title: string
  summary: string
  missingCore: string[]
  partial: boolean
}

/** 分析总结果。 */
export interface AnalysisResult {
  ok: boolean
  basis: string
  basisLabel: string
  servingSize: number | null
  normalizable: boolean
  per100: Record<string, number>
  energy: EnergyAnalysis
  nutrientRows: NutrientRow[]
  ratioChecks: RatioCheck[]
  warnings: Advisory[]
  dailyLimit: DailyLimit
  verdict: Verdict
  suggestions: string[]
  parseWarnings: string[]
  /** 标签内部一致性校验结果（severe 表示几乎可以肯定读错了）。 */
  labelIssues: LabelCheckIssue[]
}

export function hasSevereIssue(result: AnalysisResult): boolean {
  return result.labelIssues.some((issue) => issue.severe)
}

/**
 * 单独看标签里的糖与饱和脂肪：这两项最容易被忽略，很多包装又还没标。
 *
 * 这里只做两件事：核对强制项是否齐全、把糖与饱和脂肪放到可比较的档位。
 * 不判断「合不合规」——标签是否合规由监管认定，本模块只提醒用户少了哪几行、数值大概什么水平。
 */

export interface NutritionLabelFocusItem {
  key: string
  name: string
  present: boolean
  per100: number | null
}

export interface NutritionLabelFocusReport {
  items: NutritionLabelFocusItem[]
  /** 未标示的强制项名称，顺序同 REQUIRED。 */
  missing: string[]
  sugarPer100: number | null
  saturatedFatPer100: number | null
  /** 糖的档位描述，未标示时为 null。 */
  sugarLevel: string | null
  saturatedFatLevel: string | null
  note: string
}

const REQUIRED: ReadonlyArray<readonly [string, string]> = [
  ['energy', '能量'],
  ['protein', '蛋白质'],
  ['fat', '脂肪'],
  ['saturatedFat', '饱和脂肪'],
  ['carb', '碳水化合物'],
  ['sugar', '糖'],
  ['sodium', '钠']
]

/** 每 100 g 的粗档位，阈值取自常见「低糖/高糖」判定习惯，只用于比较，不是国标声称。 */
function sugarLevel(v: number): string {
  if (v <= 5.0) return '低（≤5 g/100g）'
  if (v <= 22.5) return '中（5–22.5 g/100g）'
  return '高（>22.5 g/100g）'
}

function saturatedFatLevel(v: number): string {
  if (v <= 1.5) return '低（≤1.5 g/100g）'
  if (v <= 5.0) return '中（1.5–5 g/100g）'
  return '高（>5 g/100g）'
}

export const NutritionLabelFocus = {
  assess(per100: Record<string, number>): NutritionLabelFocusReport {
    const items: NutritionLabelFocusItem[] = REQUIRED.map(([key, name]) => {
      const raw = per100[key]
      const v = raw !== undefined && Number.isFinite(raw) && raw >= 0.0 ? raw : null
      return { key, name, present: v !== null, per100: v }
    })
    const missing = items.filter((it) => !it.present).map((it) => it.name)
    const sugar = items.find((it) => it.key === 'sugar')?.per100 ?? null
    const sat = items.find((it) => it.key === 'saturatedFat')?.per100 ?? null
    const note =
      missing.length === 0
        ? '糖与饱和脂肪都有标，按含量看分档即可。'
        : `缺 ${missing.join('、')}。很多包装目前只标能量和四大项，看不到不代表不合格，只是这两项没法判断。`
    return {
      items,
      missing,
      sugarPer100: sugar,
      saturatedFatPer100: sat,
      sugarLevel: sugar === null ? null : sugarLevel(sugar),
      saturatedFatLevel: sat === null ? null : saturatedFatLevel(sat),
      note
    }
  }
}

/** Kotlin `Report.complete`：强制项缺失列表为空即齐全。 */
export function isComplete(report: NutritionLabelFocusReport): boolean {
  return report.missing.length === 0
}

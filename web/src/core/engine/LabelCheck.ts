import { NUTRIENTS, EnergyFactors } from './NutritionData'
import type { ParsedLabel } from './Models'

/**
 * 营养标签的内部一致性校验，用来发现识别错误（串行、错位、小数点丢失、单位错）。
 *
 * - 能量与宏量营养素折算值是否吻合（GB 28050 折算系数：蛋白质/碳水 17、脂肪 37、膳食纤维 8 kJ/g）；
 * - 子项不应大于母项：饱和/反式/单不饱和/多不饱和脂肪 ≤ 脂肪，糖 ≤ 碳水化合物；
 * - 每 100g 中蛋白质 + 脂肪 + 碳水 不应超过 100g；
 * - 印刷的 NRV% 与数值是否对得上。
 *
 * severe = 几乎可以肯定读错了（用于触发 AI 重新核对）；否则只作提示。
 */

export interface LabelCheckIssue {
  severe: boolean
  message: string
}

function fmt(v: number): string {
  return Number.isFinite(v) && v === Math.floor(v) && v < 1e9 ? String(Math.trunc(v)) : v.toFixed(1)
}

function check(parsed: ParsedLabel): LabelCheckIssue[] {
  if (!parsed.ok) return []
  const out: LabelCheckIssue[] = []
  const n = parsed.nutrients
  const p = n['protein']
  const f = n['fat']
  const c = n['carb']
  const fib = n['fiber'] ?? 0.0
  const e = n['energy']

  // 1) 能量 vs 宏量营养素（同一计量基准下比较，不必换算到每100g）
  if (e !== undefined && p !== undefined && f !== undefined && c !== undefined) {
    const computed = p * EnergyFactors.PROTEIN + f * EnergyFactors.FAT + c * EnergyFactors.CARB + fib * EnergyFactors.FIBER
    if (computed >= 80 || e >= 80) {
      const ratio = computed > 0 ? e / computed : Number.MAX_VALUE
      if (ratio < 0.5 || ratio > 1.6) {
        out.push({ severe: true, message: `能量 ${fmt(e)}kJ 与蛋白质/脂肪/碳水折算的 ${fmt(computed)}kJ 相差过大，可能有数值读错` })
      } else if (ratio < 0.75 || ratio > 1.3) {
        out.push({ severe: false, message: `能量 ${fmt(e)}kJ 与宏量营养素折算的 ${fmt(computed)}kJ 有出入（含糖醇、酒精、有机酸的食品属正常）` })
      }
    }
  }

  // 2) 子项 ≤ 母项
  const sub = (child: string, parent: string, label: string): void => {
    const cv = n[child]
    const pv = n[parent]
    if (cv === undefined || pv === undefined) return
    // GB 28050 允许 ≤0.5g 标 0（如脂肪 0g、饱和脂肪 0.4g），留 0.5g 余量
    if (cv > pv * 1.02 + 0.5) {
      const parentName = (NUTRIENTS[parent] as { name: string } | undefined)?.name ?? parent
      out.push({ severe: true, message: `${label} ${fmt(cv)}g 大于${parentName} ${fmt(pv)}g，不合理` })
    }
  }
  sub('saturatedFat', 'fat', '饱和脂肪')
  sub('transFat', 'fat', '反式脂肪')
  sub('monoUnsatFat', 'fat', '单不饱和脂肪')
  sub('polyUnsatFat', 'fat', '多不饱和脂肪')
  sub('sugar', 'carb', '糖')
  const parts = [n['saturatedFat'], n['transFat'], n['monoUnsatFat'], n['polyUnsatFat']]
    .filter((value): value is number => value !== undefined)
    .reduce((sum, value) => sum + value, 0)
  if (f !== undefined && parts > f * 1.05 + 0.3) {
    out.push({ severe: false, message: `各类脂肪之和 ${fmt(parts)}g 大于脂肪 ${fmt(f)}g` })
  }

  // 3) 每 100g 宏量营养素之和 ≤ 100g
  if (parsed.basis === 'per100g') {
    const sum = (p ?? 0.0) + (f ?? 0.0) + (c ?? 0.0)
    if (sum > 102) out.push({ severe: true, message: `每100g 中蛋白质+脂肪+碳水合计 ${fmt(sum)}g，超过 100g` })
    const sodium = n['sodium']
    if (sodium !== undefined && sodium > 40_000) {
      out.push({ severe: true, message: `钠 ${fmt(sodium)}mg/100g 超过纯食盐含量，可能单位或小数点读错` })
    }
  }

  // 4) NRV% 与数值
  for (const row of parsed.rows) {
    const printed = row.nrvPercent
    if (printed === null) continue
    const ref = NUTRIENTS[row.key]?.nrv
    if (ref === undefined || ref === null) continue
    if (row.cmp.length > 0 || printed <= 0) continue
    const expect = (row.value / ref) * 100
    const diff = Math.abs(expect - printed)
    if (diff > Math.max(3.0, printed * 0.35)) {
      out.push({
        severe: diff > Math.max(10.0, printed * 0.8),
        message: `${row.name} ${fmt(row.rawValue)}${row.rawUnit} 对应 NRV 约 ${fmt(expect)}%，标签印的是 ${fmt(printed)}%`
      })
    }
  }
  return out
}

export const LabelCheck = { check }

/**
 * 营养成分表解析：把 OCR 原始文本 → 结构化 ParsedLabel。
 * 纯 TypeScript，无平台依赖。
 */

import { NUTRIENT_KEYS, NUTRIENTS } from './NutritionData'
import { NumericText } from './NumericText'
import type { ParsedLabel, ParsedRow } from './Models'

/**
 * 匹配顺序：名字是别的营养素前缀/子串的放后面，
 * 如「单不饱和脂肪酸」先于「饱和脂肪」，「维生素B12」先于「维生素B1」。
 */
const MATCH_PRIORITY: string[] = (() => {
  const first = [
    'monoUnsatFat', 'polyUnsatFat', 'saturatedFat', 'transFat', 'sugar', 'fiber', 'cholesterol',
    'protein', 'fat', 'carb', 'energy', 'vitaminB12'
  ]
  return first.concat(NUTRIENT_KEYS.filter((key) => !first.includes(key)))
})()

function normalizeText(raw: string | null): string {
  if (raw === null) return ''
  let sb = ''
  for (let i = 0; i < raw.length; i++) {
    const ch = raw[i]
    const code = ch.charCodeAt(0)
    let c: string
    if (code >= 0xff10 && code <= 0xff19) c = String.fromCharCode(code - 0xfee0) // 全角数字
    else if (ch === '\uFF0E' || ch === '\u3002') c = '.' // 全角句点/中文句号
    else if (ch === '\uFF0C') c = ',' // 全角逗号
    else if (ch === '：') c = ':'
    else if (ch === '（') c = '('
    else if (ch === '）') c = ')'
    else if (ch === '％') c = '%'
    else if (ch === '\u00A0') c = ' '
    else c = ch
    sb += c
  }
  return fixOcrConfusions(sb)
}

const LETTER_OR_DIGIT = /[\p{L}\p{Nd}]/u

/**
 * 短拉丁别名（k / ca / fe / zn）必须自成词。
 *
 * 否则「维生素K 25μg」会先被钾的别名 k 命中，把 25μg 换算成钾 0.025mg，
 * 真正的维生素 K 行反而读不到。判定：前一个字符不能是字母或数字，
 * 后一个字符不能是拉丁字母（避免把「kcal」「cafe」这类词内部当成别名）。
 */
function isStandaloneShortAlias(line: string, idx: number, alias: string): boolean {
  if (alias.length > 2) return true
  for (let i = 0; i < alias.length; i++) {
    if (alias.charCodeAt(i) > 127) return true
  }
  const before = line[idx - 1]
  if (before !== undefined && LETTER_OR_DIGIT.test(before)) return false
  const after = line[idx + alias.length]
  if (after !== undefined && after.charCodeAt(0) < 128 && /[A-Za-z]/.test(after)) return false
  return true
}

/** OCR 常见形近字误识（如「千焦」→「干焦」、「毫克」→「亳克」），在解析前纠正。 */
const OCR_CONFUSIONS: Array<[RegExp, string]> = [
  [/(\d\s*)[干于千午]\s*[焦集]/g, '$1千焦'],
  [/(\d\s*)[干于]\s*卡/g, '$1千卡'],
  [/(\d\s*)[亳毛]\s*克/g, '$1毫克'],
  [/(\d\s*)[徽傲]\s*克/g, '$1微克']
]

function fixOcrConfusions(s: string): string {
  return OCR_CONFUSIONS.reduce((acc, [re, rep]) => acc.replace(re, rep), s)
}

function toDoubleOrNull(s: string): number | null {
  if (s.trim() === '') return null
  const n = Number(s)
  return Number.isNaN(n) ? null : n
}

function cleanNumber(numStr: string): number | null {
  const normalized = NumericText.normalize(numStr)
  if (normalized === null) return null
  return toDoubleOrNull(normalized)
}

interface BasisInfo {
  basis: string
  basisLabel: string
  servingSize: number | null
  servingUnit: string
}

function parseBasis(text: string): BasisInfo {
  const t = text.replace(/\s+/g, '')
  {
    const m = /serving\s*size[:\s]*(\d+(?:\.\d+)?)\s*(g|克|ml|毫升)?/i.exec(t)
    if (m !== null) {
      return {
        basis: 'perServing',
        basisLabel: '每份',
        servingSize: toDoubleOrNull(m[1]),
        servingUnit: m[2] || 'g'
      }
    }
  }
  {
    const m = /每份[（(]?\s*(\d+(?:\.\d+)?)\s*(g|克|ml|毫升)?/i.exec(t)
    if (m !== null) {
      return {
        basis: 'perServing',
        basisLabel: '每份',
        servingSize: toDoubleOrNull(m[1]),
        servingUnit: m[2] || 'g'
      }
    }
  }
  if (/每份|per\s*serving/i.test(t)) return { basis: 'perServing', basisLabel: '每份', servingSize: null, servingUnit: 'g' }
  if (/每\s*100\s*(ml|毫升)/i.test(t)) return { basis: 'per100ml', basisLabel: '每100mL', servingSize: null, servingUnit: 'ml' }
  if (/每\s*100\s*(g|克)/i.test(t)) return { basis: 'per100g', basisLabel: '每100g', servingSize: null, servingUnit: 'g' }
  {
    const m = /per\s*100\s*(g|ml)/i.exec(t)
    if (m !== null) {
      const u = m[1]
      const isMl = u.toLowerCase() === 'ml'
      return {
        basis: isMl ? 'per100ml' : 'per100g',
        basisLabel: `每100${u}`,
        servingSize: null,
        servingUnit: u
      }
    }
  }
  return { basis: 'unknown', basisLabel: '未标注（默认按每100g处理）', servingSize: null, servingUnit: 'g' }
}

interface FoundValue {
  value: number
  unit: string
  cmp: string
  rest: string
  raw: string
}

function findValueWithUnit(s: string): FoundValue | null {
  const re = /([<>≤≥]?)\s*(\d+(?:[.,]\d+)?)\s*(kj|kcal|千焦|千卡|大卡|mg|毫克|g|克|μg|ug|mcg|微克|ml|毫升)?\s*(?:\(\s*(\d+(?:\.\d+)?)\s*%\s*\))?/i
  const m = re.exec(s)
  if (m === null) return null
  const cmp = m[1] ?? ''
  const num = cleanNumber(m[2])
  if (num === null) return null
  const unit = (m[3] ?? '').toLowerCase()
  const rest = s.slice(m.index + m[0].length)
  return { value: num, unit, cmp, rest, raw: m[0] }
}

/** 判断某行是否「只是一个带单位的数值」（如 “600毫克”），用于名称与数值被拆到相邻两行的兜底。 */
function isUnitValueLine(s: string): boolean {
  if (s.trim().length === 0) return false
  const re = /^\s*[<>≤≥]?\s*\d+(?:[.,]\d+)?\s*(kj|kcal|千焦|千卡|大卡|mg|毫克|g|克|μg|ug|mcg|微克|ml|毫升)\s*(?:\(\s*\d+(?:\.\d+)?\s*%\s*\)|\d+(?:\.\d+)?\s*%)?\s*$/i
  return re.test(s)
}

interface Conv {
  value: number
  unit: string
  assumed: boolean
  converted: boolean
}

function convertUnit(key: string, value: number, unit: string): Conv {
  const spec = NUTRIENTS[key]!
  const target = spec.unit
  if (unit.length === 0) return { value, unit: target, assumed: true, converted: false }
  const u = unit.toLowerCase()
  const massToMg = new Map<string, number>([
    ['g', 1000.0], ['克', 1000.0], ['mg', 1.0], ['毫克', 1.0],
    ['μg', 0.001], ['ug', 0.001], ['mcg', 0.001], ['微克', 0.001]
  ])
  const massToG = new Map<string, number>([
    ['g', 1.0], ['克', 1.0], ['mg', 0.001], ['毫克', 0.001],
    ['μg', 0.000001], ['ug', 0.000001], ['mcg', 0.000001], ['微克', 0.000001]
  ])

  if (key === 'energy') {
    if (u === 'kj' || u === '千焦') return { value, unit: 'kJ', assumed: false, converted: false }
    if (u === 'kcal' || u === '千卡' || u === '大卡') {
      return { value: value * 4.184, unit: 'kJ', assumed: false, converted: true }
    }
    return { value, unit: target, assumed: true, converted: false }
  }
  if (target === 'mg') {
    const factor = massToMg.get(u)
    if (factor !== undefined) {
      return { value: value * factor, unit: 'mg', assumed: false, converted: !(u === 'mg' || u === '毫克') }
    }
    return { value, unit: target, assumed: true, converted: false }
  }
  if (target === 'g') {
    const factor = massToG.get(u)
    if (factor !== undefined) {
      return { value: value * factor, unit: 'g', assumed: false, converted: !(u === 'g' || u === '克') }
    }
    return { value, unit: target, assumed: true, converted: false }
  }
  if (target.includes('μg')) {
    if (u === 'μg' || u === 'ug' || u === 'mcg' || u === '微克') {
      return { value, unit: target, assumed: false, converted: false }
    }
    if (u === 'mg' || u === '毫克') {
      return { value: value * 1000.0, unit: target, assumed: false, converted: true }
    }
    const factor = massToG.get(u)
    if (factor !== undefined) {
      return { value: value * factor * 1e6, unit: target, assumed: false, converted: true }
    }
    return { value, unit: target, assumed: true, converted: false }
  }
  return { value, unit: target, assumed: true, converted: false }
}

function parse(rawText: string | null): ParsedLabel {
  const safeRaw = rawText ?? ''
  const text = normalizeText(safeRaw)
  const warnings: string[] = []
  const basisInfo = parseBasis(text)
  if (basisInfo.basis === 'unknown') {
    warnings.push('未识别到计量基准（每100g/每份），已默认按“每100g”估算，请核对。')
  }

  const lines = text.split(/[\n\r]+/).map((line) => line.trim()).filter((line) => line.length > 0)
  const assigned = new Map<string, ParsedRow>()

  const tryLine = (line: string, lineIdx: number): boolean => {
    for (const key of MATCH_PRIORITY) {
      if (assigned.has(key)) continue
      const spec = NUTRIENTS[key]!
      for (const alias of spec.aliases) {
        if (key === 'fat' && /饱和|反式/.test(line)) continue
        if (key === 'saturatedFat' && line.includes('不饱和')) continue
        if (key === 'vitaminB1' && /b1[0-9２]/i.test(line)) continue
        if (key === 'carb' && line.includes('糖') && !line.includes('碳水')) continue
        const idx = line.toLowerCase().indexOf(alias.toLowerCase())
        if (idx === -1) continue
        if (!isStandaloneShortAlias(line, idx, alias)) continue
        const after = line.substring(idx + alias.length)
        let found: FoundValue | null = findValueWithUnit(after)
        let nrvText = after
        // 邻行兜底：本行只有名称、没有数值，但相邻行是「纯数值+单位」（表格单元格被拆行）
        if (found === null) {
          const cands = [lines[lineIdx - 1], lines[lineIdx + 1]].filter(
            (line): line is string => line !== undefined
          )
          for (const cand of cands) {
            if (isUnitValueLine(cand)) {
              const f = findValueWithUnit(cand)
              if (f !== null) {
                found = f
                nrvText = cand
                break
              }
            }
          }
        }
        if (found === null) continue
        const fv = found
        let nrvPercent: number | null = null
        const paren = /\(\s*(\d+(?:\.\d+)?)\s*%\s*\)/.exec(nrvText)
        if (paren !== null) nrvPercent = toDoubleOrNull(paren[1])
        else {
          const pct = /(\d+(?:\.\d+)?)\s*%/.exec(fv.rest)
          if (pct !== null) nrvPercent = toDoubleOrNull(pct[1])
        }
        const conv = convertUnit(key, fv.value, fv.unit)
        assigned.set(key, {
          key,
          name: spec.name,
          value: conv.value,
          unit: conv.unit,
          rawValue: fv.value,
          rawUnit: fv.unit,
          cmp: fv.cmp,
          nrvPercent,
          raw: line,
          assumedUnit: conv.assumed,
          converted: conv.converted,
          fromFallback: false
        })
        return true
      }
    }
    return false
  }

  for (let i = 0; i < lines.length; i++) tryLine(lines[i], i)

  // 整段兜底：一行可能含多个营养素，或 OCR 丢失换行
  if (!assigned.has('energy') || assigned.size < 3) {
    for (const key of MATCH_PRIORITY) {
      if (assigned.has(key)) continue
      const spec = NUTRIENTS[key]!
      for (const alias of spec.aliases) {
        const idx = text.toLowerCase().indexOf(alias.toLowerCase())
        if (idx === -1) continue
        const start = idx + alias.length
        const end = Math.min(start + 20, text.length)
        const after = text.substring(start, end)
        const found = findValueWithUnit(after)
        if (found === null) continue
        const conv = convertUnit(key, found.value, found.unit)
        const pctMatch = /\(\s*(\d+(?:\.\d+)?)\s*%\s*\)/.exec(after) ?? /(\d+(?:\.\d+)?)\s*%/.exec(after)
        assigned.set(key, {
          key,
          name: spec.name,
          value: conv.value,
          unit: conv.unit,
          rawValue: found.value,
          rawUnit: found.unit,
          cmp: found.cmp,
          nrvPercent: pctMatch !== null ? toDoubleOrNull(pctMatch[1]) : null,
          raw: alias + after.slice(0, 16),
          assumedUnit: conv.assumed,
          converted: conv.converted,
          fromFallback: true
        })
        break
      }
    }
  }

  const rows: ParsedRow[] = []
  for (const key of NUTRIENT_KEYS) {
    const row = assigned.get(key)
    if (row !== undefined) rows.push(row)
  }

  if (rows.length === 0) warnings.push('未解析出任何营养素，请确认图片清晰或改用手动录入。')
  const energyRow = assigned.get('energy')
  if (energyRow !== undefined && energyRow.assumedUnit) {
    warnings.push('能量的单位未识别，已按 kJ 处理，请核对（若为 kcal 数值会偏小）。')
  }

  const nutrients: Record<string, number> = {}
  for (const key of NUTRIENT_KEYS) {
    const row = assigned.get(key)
    if (row !== undefined) nutrients[key] = row.value
  }

  return {
    ok: rows.length > 0,
    basis: basisInfo.basis,
    basisLabel: basisInfo.basisLabel,
    servingSize: basisInfo.servingSize,
    servingUnit: basisInfo.servingUnit,
    nutrients,
    rows,
    warnings,
    rawText: safeRaw
  }
}

/**
 * OCR 候选排序用的「可信营养素个数」：识别到的个数减去明显不合理的值。
 * 多栏包装按列重组时，数值常错配到别的营养素上（能量=8、碳水=2411、钠=8500），
 * 只数个数会让这种候选胜出。分值尺度与个数一致（引擎里的阈值 5/6/8 仍然适用）。
 */
function plausibilityScore(p: ParsedLabel): number {
  const n = p.nutrients
  const keys = Object.keys(n)
  if (keys.length === 0) return 0
  const perServing = p.basis === 'perServing'
  let bad = 0
  for (const [key, v] of Object.entries(n)) {
    const spec = NUTRIENTS[key]
    if (spec === undefined) continue
    const unit = spec.unit
    const implausible =
      v < 0 ? true
        : key === 'energy' ? v > 4000 && !perServing
          : key === 'sodium' ? v > 40_000
            : unit === 'g' ? v > 100 && !perServing
              : unit === 'mg' ? v > 100_000
                : false
    if (implausible) bad++
  }
  if (!perServing) {
    const macro = ['protein', 'fat', 'carb'].reduce((sum, key) => sum + (n[key] ?? 0.0), 0)
    if (macro > 105) bad++
    const e = n['energy']
    const pr = n['protein']
    const f = n['fat']
    const c = n['carb']
    // GB 28050 能量系数：蛋白质/碳水 17 kJ/g、脂肪 37 kJ/g；三大营养素齐全时才校验能量
    if (e !== undefined && pr !== undefined && f !== undefined && c !== undefined) {
      const calc = 17 * pr + 37 * f + 17 * c
      if (calc > 50 && (e < 0.5 * calc || e > 1.6 * calc)) bad += 2
    }
  }
  return Math.max(keys.length - 2 * bad, 0)
}

/** 便捷：直接解析文本。 */
function parseNutritionLabel(rawText: string | null): ParsedLabel {
  return parse(rawText)
}

export const LabelParser = {
  parse,
  plausibilityScore,
  parseNutritionLabel
}

/**
 * 营养分析引擎：解析结果 → 每100g归一化 / 供能比 / 声称 / 警示 / 每日上限 / 综合判定。
 * 纯 TypeScript，无平台依赖。
 */

import {
  CLAIM_THRESHOLDS,
  DAILY_ADVICE,
  ENERGY_RATIO_RANGE,
  EnergyFactors,
  NUTRIENTS,
  Severity
} from './NutritionData'
import { LabelCheck } from './LabelCheck'
import type {
  Advisory,
  AnalysisResult,
  Claim,
  DailyLimit,
  DailyLimitItem,
  EnergyAnalysis,
  NutrientRow,
  ParsedLabel,
  RatioCheck,
  Verdict
} from './Models'

function r1(v: number): number {
  return Math.floor(v * 10.0 + 0.5) / 10.0
}

function r0(v: number): number {
  return Math.floor(v + 0.5)
}

/** 数值美化：整数不带小数点，否则保留一位。 */
function fmt(v: number): string {
  if (v === Math.floor(v)) return Math.trunc(v).toString()
  return r1(v).toString()
}

export interface Normalized {
  per100: Record<string, number>
  normalizable: boolean
  reason: string | null
}

function normalizePer100(parsed: ParsedLabel): Normalized {
  const nutrients = parsed.nutrients
  if (parsed.basis === 'per100g' || parsed.basis === 'per100ml') {
    return { per100: { ...nutrients }, normalizable: true, reason: null }
  }
  const ss = parsed.servingSize
  if (parsed.basis === 'perServing' && ss !== null && ss > 0) {
    const p: Record<string, number> = {}
    for (const [k, v] of Object.entries(nutrients)) p[k] = (v * 100.0) / ss
    return { per100: p, normalizable: true, reason: null }
  }
  return {
    per100: { ...nutrients },
    normalizable: false,
    reason: '营养成分按“每份”标注但未识别每份重量，无法换算成每100g；以下按“每份”数值直接评估。'
  }
}

function analyzeEnergy(per100: Record<string, number>): EnergyAnalysis {
  const p = per100['protein'] ?? 0.0
  const f = per100['fat'] ?? 0.0
  const c = per100['carb'] ?? 0.0
  const fib = per100['fiber'] ?? 0.0
  const sug = per100['sugar'] ?? 0.0

  const eP = p * EnergyFactors.PROTEIN
  const eF = f * EnergyFactors.FAT
  const eC = c * EnergyFactors.CARB
  const eFib = fib * EnergyFactors.FIBER
  const computed = eP + eF + eC + eFib
  const labelKJ = per100['energy']
  const total = labelKJ !== undefined && labelKJ > 0 ? labelKJ : computed

  const pct = (e: number): number => (total > 0 ? (e / total) * 100.0 : 0.0)

  const ratios: Record<string, number> = {
    protein: pct(eP),
    fat: pct(eF),
    carb: pct(eC),
    sugar: pct(sug * EnergyFactors.CARB),
    fiber: pct(eFib)
  }

  const checks: RatioCheck[] = []
  const evalRatio = (key: string): void => {
    const range = ENERGY_RATIO_RANGE[key]
    if (range === undefined) return
    if (total <= 0) return
    const v = ratios[key] ?? 0.0
    const ok = v >= range.min && v <= range.max
    let sev: string = Severity.GOOD
    // 主食类（米饭/馒头/面条）：蛋白、脂肪都很低而碳水很高，碳水供能比高是正常的
    const stapleLike = key === 'carb' && v > range.max &&
      (ratios['protein'] ?? 0.0) < 15.0 &&
      (ratios['fat'] ?? 0.0) < 15.0 &&
      (ratios['sugar'] ?? 0.0) < 10.0
    // 供能比只作结构参考：偏离不代表"不能吃"（坚果、巧克力、主食的供能结构天然如此），
    // 因此这里不再给出 WARN/BAD，真正的好坏由绝对含量与食材性质决定。
    if (!ok && !stapleLike) sev = Severity.GOOD
    const msg = ok || stapleLike
      ? stapleLike
        ? `${range.label} ${fmt(r1(v))}%，这是主食/碳水类食物的正常结构（米饭、馒头、面条都这样），不用当成问题。`
        : `${range.label} ${fmt(r1(v))}%，在建议范围 ${fmt(range.min)}–${fmt(range.max)}% 内。`
      : `${range.label} ${fmt(r1(v))}%，${v > range.max ? '高于' : '低于'}常见参考范围 ${fmt(range.min)}–${fmt(range.max)}%；供能比只说明结构，不单独作为好坏判断。`
    checks.push({
      key,
      label: range.label,
      percent: r1(v),
      rangeMin: range.min,
      rangeMax: range.max,
      ok,
      severity: sev,
      msg
    })
  }
  ;['protein', 'fat', 'carb', 'sugar'].forEach(evalRatio)

  return {
    totalKJ: r0(total),
    labelKJ: labelKJ !== undefined ? r0(labelKJ) : null,
    computedKJ: r0(computed),
    ratios,
    checks
  }
}

function claimFor(key: string, v: number | null): Claim | null {
  if (v === null) return null
  const t = CLAIM_THRESHOLDS[key]
  if (t === undefined) return null
  if (t.none !== null && v <= t.none) {
    const label = key === 'sodium' ? '无钠' : key === 'sugar' ? '无糖' : '不含/极低'
    return { type: 'none', label, severity: Severity.GOOD }
  }
  if (t.low !== null && v <= t.low) {
    const label = key === 'fat' ? '低脂' : key === 'sugar' ? '低糖' : key === 'sodium' ? '低钠' : '低'
    return { type: 'low', label, severity: Severity.GOOD }
  }
  if (t.high !== null && v >= t.high) {
    const label = key === 'fiber' ? '高纤维'
      : key === 'protein' ? '高蛋白'
        : key === 'sodium' ? '高钠(警示)'
          : key === 'saturatedFat' ? '饱和脂肪偏高' : '偏高'
    const sev = key === 'sodium' || key === 'saturatedFat' ? Severity.WARN : Severity.GOOD
    return { type: 'high', label, severity: sev }
  }
  return null
}

// 天然食材识别：避免把坚果、乳制品、可可、纯肉这类整食当成"高脂高能量的问题食品"。
const NATURAL_HINTS: Record<string, string[]> = {
  坚果籽类: ['坚果', '巴旦木', '杏仁', '核桃', '腰果', '榛子', '花生', '开心果', '松子', '芝麻', '瓜子', '奇亚籽', '亚麻籽'],
  乳制品: ['生牛乳', '牛乳', '牛奶', '乳粉', '奶粉', '奶酪', '芝士', '酸奶', '稀奶油'],
  可可制品: ['可可液块', '可可脂', '可可粉', '可可膏', '黑巧克力'],
  蛋类: ['鸡蛋', '蛋黄', '蛋清'],
  肉蛋水产: ['猪肉', '牛肉', '鸡肉', '羊肉', '鱼肉', '虾', '三文鱼', '金枪鱼'],
  豆类: ['大豆', '黄豆', '黑豆', '鹰嘴豆', '豌豆', '扁豆'],
  谷物薯类: ['小麦粉', '大米', '糙米', '燕麦', '玉米', '荞麦', '藜麦', '红薯', '紫薯', '马铃薯'],
  果蔬: ['苹果', '香蕉', '草莓', '蓝莓', '番茄', '胡萝卜', '菠菜', '橙']
}

function naturalFoods(parsed: ParsedLabel): Set<string> {
  const text = parsed.rawText
  if (text.trim().length === 0) return new Set<string>()
  const out = new Set<string>()
  for (const [tag, words] of Object.entries(NATURAL_HINTS)) {
    if (words.some((word) => text.includes(word))) out.add(tag)
  }
  return out
}

function hasAddedFatBlend(parsed: ParsedLabel): boolean {
  return ['植脂末', '代可可脂', '起酥油', '人造奶油', '氢化'].some((word) => parsed.rawText.includes(word))
}

function buildWarnings(
  per100: Record<string, number>,
  energy: EnergyAnalysis,
  natural: Set<string>,
  blend: boolean
): Advisory[] {
  const w: Advisory[] = []
  const push = (key: string, name: string, msg: string, severity: string, value: number): void => {
    w.push({ key, name, msg, severity, value })
  }

  const naturalText = natural.size === 0 ? '' : `（${[...natural].join('、')}属于天然食材，这类成分高是正常的）`

  const na = per100['sodium']
  if (na !== undefined) {
    if (na >= 1000) {
      push(
        'sodium', '钠',
        `每100g含钠 ${fmt(r0(na))}mg，盐分很高；平时做菜和零食都要算进去，吃的时候注意份量。`,
        Severity.BAD, na
      )
    } else if (na >= 600) {
      push(
        'sodium', '钠',
        `每100g含钠 ${fmt(r0(na))}mg，偏高；口重的人尤其注意，适量吃、别同时搭配其他咸味食物。`,
        Severity.WARN, na
      )
    }
  }
  const sug = per100['sugar']
  if (sug !== undefined) {
    if (sug >= 22.5) {
      push(
        'sugar', '糖',
        `每100g含糖 ${fmt(r1(sug))}g，含糖量高；偶尔吃没问题，平时注意少喝含糖饮料、少吃甜点。`,
        Severity.WARN, sug
      )
    } else if (sug >= 10) {
      push(
        'sugar', '糖',
        `每100g含糖 ${fmt(r1(sug))}g，有一定糖分；如果是乳制品或水果里的天然糖，不用太紧张，注意总摄入即可。`,
        Severity.INFO, sug
      )
    }
  }
  const sf = per100['saturatedFat']
  if (sf !== undefined) {
    if (sf >= 5) {
      push(
        'saturatedFat', '饱和脂肪',
        natural.size > 0
          ? `每100g含饱和脂肪 ${fmt(r1(sf))}g${naturalText}，适量吃没问题；如果当天还吃了其他高脂食物，注意总量。`
          : `每100g含饱和脂肪 ${fmt(r1(sf))}g，偏高；可参考膳食指南把饱和脂肪控制在总能量的 10% 以内。`,
        natural.size > 0 ? Severity.INFO : Severity.WARN, sf
      )
    }
  }
  const tf = per100['transFat']
  if (tf !== undefined) {
    if (tf > 0.3) {
      push('transFat', '反式脂肪', `含反式脂肪 ${fmt(r1(tf))}g/100g，这类成分对心血管不利，建议尽量少吃（每日<2g）。`, Severity.BAD, tf)
    } else if (tf > 0) {
      push('transFat', '反式脂肪', `含微量反式脂肪 ${fmt(r1(tf))}g/100g，少量吃问题不大，别长期大量吃。`, Severity.INFO, tf)
    }
  }
  const fat = per100['fat']
  if (fat !== undefined) {
    if (fat >= 20) {
      push(
        'fat', '脂肪',
        blend
          ? `每100g含脂肪 ${fmt(r1(fat))}g，且配料里有植脂末/代可可脂/起酥油这类加工油脂，注意频率和份量。`
          : natural.size > 0
            ? `每100g含脂肪 ${fmt(r1(fat))}g${naturalText}，适量吃是正常的。`
            : `每100g含脂肪 ${fmt(r1(fat))}g，偏高；注意份量，搭配蔬菜和全谷物。`,
        blend ? Severity.WARN : Severity.INFO, fat
      )
    }
  }
  const lk = energy.labelKJ
  if (lk !== null) {
    if (lk >= 2000) {
      push(
        'energy', '能量',
        `每100g能量 ${fmt(lk)}kJ（约 ${fmt(r0(lk / 4.184))}kcal）；能量密度高，注意一次吃多少。`,
        Severity.INFO, lk
      )
    }
  }
  return w
}

function buildDailyLimit(per100: Record<string, number>, parsed: ParsedLabel): DailyLimit {
  const items: DailyLimitItem[] = []
  const considers: Array<{ key: string; adviceKey: string; value: number | undefined }> = [
    { key: 'energy', adviceKey: 'energy', value: per100['energy'] },
    { key: 'sugar', adviceKey: 'sugar', value: per100['sugar'] },
    { key: 'sodium', adviceKey: 'sodium', value: per100['sodium'] },
    { key: 'fat', adviceKey: 'fat', value: per100['fat'] },
    { key: 'saturatedFat', adviceKey: 'satFat', value: per100['saturatedFat'] },
    { key: 'transFat', adviceKey: 'transFat', value: per100['transFat'] }
  ]
  for (const c of considers) {
    const val0 = c.value
    if (val0 === undefined || val0 <= 0) continue
    const adv = DAILY_ADVICE[c.adviceKey]
    if (adv === undefined) continue
    const rawMax = (adv.limit * 100.0) / val0
    items.push({
      key: c.key,
      name: NUTRIENTS[c.key]?.name ?? c.key,
      per100: r1(val0),
      unit: c.key === 'energy' ? 'kJ' : 'g',
      limit: adv.limit,
      limitUnit: adv.unit,
      maxGrams: r0(rawMax),
      advice: adv.text
    })
  }
  items.sort((a, b) => a.maxGrams - b.maxGrams)

  const servingSize = parsed.servingSize !== null && parsed.servingSize > 0 ? parsed.servingSize : null
  const binding = items.length > 0 ? items[0] : null
  const maxServings = binding !== null && servingSize !== null
    ? Math.floor((binding.maxGrams / servingSize) * 10.0) / 10.0
    : null

  return {
    items,
    binding,
    servingSize,
    maxGrams: binding?.maxGrams ?? null,
    maxServings
  }
}

/**
 * GB 28050 对预包装食品强制标示的营养素（业内称「1+4」）。
 * 缺项过多时剩余数据不足以支撑健康结论，只能说明信息不完整。
 */
const CORE_NUTRIENTS: Array<[string, string]> = [
  ['energy', '能量'],
  ['protein', '蛋白质'],
  ['fat', '脂肪'],
  ['carb', '碳水化合物'],
  ['sodium', '钠']
]

/** 返回强制标示项中未解析到数值的项目名称，保持 GB 28050 的列出顺序。 */
function missingCoreNutrients(per100: Record<string, number>): string[] {
  return CORE_NUTRIENTS.filter(([key]) => per100[key] === undefined).map(([, name]) => name)
}

function buildVerdict(
  warnings: Advisory[],
  ratioChecks: RatioCheck[],
  rowsCount: number,
  missingCore: string[]
): Verdict {
  // 判定只看绝对含量与食材性质，不看供能比：供能比高的天然食物（坚果、可可、主食）不该被判为"不健康"。
  const bad = warnings.filter((warning) => warning.severity === Severity.BAD).length
  const warns = warnings.filter((warning) => warning.severity === Severity.WARN)
  if (rowsCount === 0) {
    return { level: 'unknown', title: '无法评估', summary: '未识别到有效营养数据。', missingCore, partial: false }
  }
  // 强制标示项缺 2 项及以上：不给健康结论，避免只用个别指标就下「比较均衡」的判断。
  if (missingCore.length >= 2) {
    const read = CORE_NUTRIENTS.length - missingCore.length
    return {
      level: 'unknown',
      title: '信息不完整',
      summary: `营养成分表缺少${missingCore.join('、')}，GB 28050 强制标示的能量、蛋白质、脂肪、碳水化合物、钠只读到 ${read} 项，无法判断整体是否均衡。标签可能没读全，建议重拍或手动输入。`,
      missingCore,
      partial: false
    }
  }
  // 只缺 1 项：仍按现有规则给结论，但标明基于部分数据。
  const partial = missingCore.length === 1
  const partialNote = partial ? `（基于部分数据：未读到${missingCore[0]}，结论仅供参考。）` : ''
  if (bad > 0) {
    return {
      level: 'bad',
      title: '有需要特别注意的地方',
      summary: `有 ${bad} 项指标确实偏高，注意频率和份量就好；偶尔吃一次不用有负担，整体饮食结构更重要。${partialNote}`,
      missingCore,
      partial
    }
  }
  if (warns.length >= 2) {
    return {
      level: 'warn',
      title: '适量就好',
      summary: `有 ${warns.length} 项（${warns.map((warning) => warning.name).join('、')}）偏高，适量吃、注意搭配即可。${partialNote}`,
      missingCore,
      partial
    }
  }
  if (warns.length === 1) {
    return {
      level: 'warn',
      title: '大体可以',
      summary: `只有${warns[0].name}一项偏高，平时适量吃没问题，不用因此忌口。${partialNote}`,
      missingCore,
      partial
    }
  }
  return {
    level: 'good',
    title: '比较均衡',
    summary: `各项指标没有明显问题，可以正常吃。${partialNote}`,
    missingCore,
    partial
  }
}

function buildSuggestions(
  warnings: Advisory[],
  ratioChecks: RatioCheck[],
  dailyLimit: DailyLimit,
  parsed: ParsedLabel
): string[] {
  const out: string[] = []
  for (const w of warnings) if (w.severity !== Severity.GOOD) out.push(w.msg)
  for (const c of ratioChecks) {
    if (c.severity !== Severity.GOOD) {
      const extra = c.key === 'fat' ? '如果经常吃，可以选脂肪更低的同类产品。'
        : c.key === 'sugar' ? '注意控制添加糖摄入。'
          : c.key === 'carb' ? '注意总碳水摄入。'
            : ''
      out.push(c.msg + extra)
    }
  }
  const b = dailyLimit.binding
  if (b !== null) {
    let sb = `若以本商品为当天唯一来源，${b.name}一项就把你限制在每天约 ${fmt(b.maxGrams)}g 以内`
    if (dailyLimit.maxServings !== null && dailyLimit.servingSize !== null) {
      sb += `（约 ${fmt(dailyLimit.maxServings)} 份，每份 ${fmt(r0(dailyLimit.servingSize))}g）`
    }
    sb += '。'
    out.push(sb)
  }
  if (out.length === 0) out.push('没有发现需要特别留意的点，按平时的量吃就好。')
  out.push('提示：以上基于营养标签与膳食指南估算，不能替代医生或营养师建议。')
  return out
}

function analyze(parsed: ParsedLabel): AnalysisResult {
  const norm = normalizePer100(parsed)
  const per100 = norm.per100
  const energy = analyzeEnergy(per100)

  const nutrientRows: NutrientRow[] = []
  for (const [key, spec] of Object.entries(NUTRIENTS)) {
    const v = per100[key]
    if (v === undefined) continue
    const claim = claimFor(key, v)
    const nrvPercent = spec.nrv !== null ? r1((v / spec.nrv) * 100.0) : null
    nutrientRows.push({
      key,
      name: spec.name,
      unit: spec.unit,
      per100: r1(v),
      nrvPercent,
      nrv: spec.nrv,
      claim
    })
  }

  const natural = naturalFoods(parsed)
  const warnings = buildWarnings(per100, energy, natural, hasAddedFatBlend(parsed))
  const dailyLimit = buildDailyLimit(per100, parsed)
  const missingCore = missingCoreNutrients(per100)
  const verdict = buildVerdict(warnings, energy.checks, nutrientRows.length, missingCore)
  const suggestions = buildSuggestions(warnings, energy.checks, dailyLimit, parsed)

  const parseWarnings: string[] = []
  if (!norm.normalizable && norm.reason !== null) parseWarnings.push(norm.reason)
  parseWarnings.push(...parsed.warnings)
  const issues = LabelCheck.check(parsed)
  for (const issue of issues) parseWarnings.push(issue.message)
  if (nutrientRows.length > 0 && per100['energy'] === undefined) {
    parseWarnings.push('未读到能量值，供能比按宏量营养素折算，可能有误差。')
  }

  return {
    ok: nutrientRows.length > 0,
    basis: parsed.basis,
    basisLabel: parsed.basisLabel,
    servingSize: parsed.servingSize,
    normalizable: norm.normalizable,
    per100,
    energy,
    nutrientRows,
    ratioChecks: energy.checks,
    warnings,
    dailyLimit,
    verdict,
    suggestions,
    parseWarnings,
    labelIssues: issues
  }
}

export const Analyzer = {
  normalizePer100,
  missingCoreNutrients,
  analyze
}

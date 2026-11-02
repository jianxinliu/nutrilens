/**
 * analysis.js
 * 营养分析与建议引擎：把解析后的营养表转成
 *   - 每 100g 归一化数据
 *   - 三大营养素供能比 & 是否符合膳食指南区间
 *   - 高/低/无 营养声称判定
 *   - 超标警示
 *   - “一天最多吃多少”的上限推算与建议文案
 * 纯函数，浏览器 / Node 共用。
 */

import {
  NUTRIENTS, ENERGY_FACTORS, CLAIM_THRESHOLDS, DAILY_ADVICE,
  ENERGY_RATIO_RANGE, SEVERITY,
} from './nutrition-data.js';

const r1 = (v) => Math.round(v * 10) / 10;
const r0 = (v) => Math.round(v);

/** 把解析结果归一化到“每 100 g（或 100 mL）” */
export function normalizePer100(parsed) {
  const { basis, servingSize, nutrients } = parsed;
  const per100 = {};
  const canNormalize = basis === 'per100g' || basis === 'per100ml';
  if (canNormalize) {
    for (const [k, v] of Object.entries(nutrients)) per100[k] = v;
    return { per100, normalizable: true, reason: null };
  }
  if (basis === 'perServing' && servingSize && servingSize > 0) {
    for (const [k, v] of Object.entries(nutrients)) per100[k] = (v * 100) / servingSize;
    return { per100, normalizable: true, reason: null };
  }
  // 每份但无份量：无法换算到每100g
  return {
    per100: { ...nutrients }, normalizable: false,
    reason: '营养成分按“每份”标注但未识别每份重量，无法换算成每100g；以下按“每份”数值直接评估。',
  };
}

/** 供能比分析 */
function analyzeEnergy(per100) {
  const p = per100.protein || 0;
  const f = per100.fat || 0;
  const c = per100.carb || 0;
  const fib = per100.fiber || 0;
  const sug = per100.sugar || 0;

  const eP = p * ENERGY_FACTORS.protein;
  const eF = f * ENERGY_FACTORS.fat;
  const eC = c * ENERGY_FACTORS.carb;
  const eFib = fib * ENERGY_FACTORS.fiber;
  const computed = eP + eF + eC + eFib;
  const labelKJ = per100.energy || null;
  const total = labelKJ && labelKJ > 0 ? labelKJ : computed;

  const pct = (e) => (total > 0 ? (e / total) * 100 : 0);
  const ratios = {
    protein: pct(eP),
    fat: pct(eF),
    carb: pct(eC),
    sugar: pct(sug * ENERGY_FACTORS.carb),
    fiber: pct(eFib),
  };

  const checks = [];
  const evalRatio = (key) => {
    const range = ENERGY_RATIO_RANGE[key];
    const v = ratios[key];
    if (!range || total <= 0) return;
    let ok = v >= range.min && v <= range.max;
    let sev = SEVERITY.GOOD;
    if (!ok) {
      const dist = v < range.min ? range.min - v : v - range.max;
      sev = dist > 8 ? SEVERITY.BAD : SEVERITY.WARN;
      if (key === 'sugar') sev = v > 15 ? SEVERITY.BAD : SEVERITY.WARN;
    }
    checks.push({
      key, label: range.label, percent: r1(v),
      range: [range.min, range.max], ok,
      severity: sev,
      msg: ok
        ? `${range.label} ${r1(v)}%，在建议范围 ${range.min}–${range.max}% 内。`
        : `${range.label} ${r1(v)}%，${v > range.max ? '高于' : '低于'}建议范围 ${range.min}–${range.max}%。`,
    });
  };
  ['protein', 'fat', 'carb', 'sugar'].forEach(evalRatio);

  return { totalKJ: r0(total), labelKJ: labelKJ ? r0(labelKJ) : null, computedKJ: r0(computed), ratios, checks };
}

/** 营养声称判定（每100g） */
function claimFor(key, per100v) {
  const t = CLAIM_THRESHOLDS[key];
  if (!t || per100v == null) return null;
  if (t.none != null && per100v <= t.none) return { type: 'none', label: key === 'sodium' ? '无钠' : key === 'sugar' ? '无糖' : '不含/极低', severity: SEVERITY.GOOD };
  if (t.low != null && per100v <= t.low) return { type: 'low', label: key === 'fat' ? '低脂' : key === 'sugar' ? '低糖' : key === 'sodium' ? '低钠' : '低', severity: SEVERITY.GOOD };
  if (t.high != null && per100v >= t.high) {
    const highLabel = { fiber: '高纤维', protein: '高蛋白', sodium: '高钠(警示)', saturatedFat: '饱和脂肪偏高' }[key] || '偏高';
    return { type: 'high', label: highLabel, severity: key === 'sodium' || key === 'saturatedFat' ? SEVERITY.WARN : SEVERITY.GOOD };
  }
  return null;
}

/** 超标/注意警示（基于每100g） */
function buildWarnings(per100, energy) {
  const w = [];
  const push = (key, name, msg, severity, value) => w.push({ key, name, msg, severity, value });

  const na = per100.sodium;
  if (na != null) {
    if (na >= 600) push('sodium', '钠', `每100g含钠 ${r0(na)}mg，属高钠食品（≥600mg/100g），多吃易超标。`, na >= 900 ? SEVERITY.BAD : SEVERITY.WARN, na);
  }
  const sug = per100.sugar;
  if (sug != null) {
    if (sug >= 22.5) push('sugar', '糖', `每100g含糖 ${r1(sug)}g，糖含量很高。`, SEVERITY.BAD, sug);
    else if (sug >= 10) push('sugar', '糖', `每100g含糖 ${r1(sug)}g，糖含量偏高。`, SEVERITY.WARN, sug);
  }
  const sf = per100.saturatedFat;
  if (sf != null && sf >= 5) push('saturatedFat', '饱和脂肪', `每100g含饱和脂肪 ${r1(sf)}g，偏高，建议控制。`, SEVERITY.WARN, sf);
  const tf = per100.transFat;
  if (tf != null && tf > 0.3) push('transFat', '反式脂肪', `含反式脂肪 ${r1(tf)}g/100g，应尽量避免（每日<2g）。`, SEVERITY.BAD, tf);
  else if (tf != null && tf > 0) push('transFat', '反式脂肪', `含微量反式脂肪 ${r1(tf)}g/100g，尽量少吃。`, SEVERITY.WARN, tf);
  const fat = per100.fat;
  if (fat != null && fat >= 20) push('fat', '脂肪', `每100g含脂肪 ${r1(fat)}g，属高脂食品。`, SEVERITY.WARN, fat);
  if (energy.labelKJ && energy.labelKJ >= 2000) push('energy', '能量', `每100g能量 ${energy.labelKJ}kJ（约 ${r0(energy.labelKJ / 4.184)}kcal），属高能量食品。`, SEVERITY.WARN, energy.labelKJ);
  return w;
}

/** 每日上限推算：结合 DAILY_ADVICE，算“只吃这一种、其余清淡”时的最大克数 */
function buildDailyLimit(per100, parsed) {
  const items = [];
  const consider = [
    ['energy', DAILY_ADVICE.energy, per100.energy],
    ['sugar', DAILY_ADVICE.sugar, per100.sugar],
    ['sodium', DAILY_ADVICE.sodium, per100.sodium],
    ['fat', DAILY_ADVICE.fat, per100.fat],
    ['saturatedFat', DAILY_ADVICE.satFat, per100.saturatedFat],
    ['transFat', DAILY_ADVICE.transFat, per100.transFat],
  ];
  for (const [key, adv, val] of consider) {
    if (val == null || val <= 0 || !adv) continue;
    const maxGrams = (adv.limit * 100) / val; // 达到每日上限所需的克数
    items.push({
      key,
      name: NUTRIENTS[key] ? NUTRIENTS[key].name : key,
      per100: r1(val),
      unit: key === 'energy' ? 'kJ' : 'g',
      limit: adv.limit,
      limitUnit: adv.unit || 'g',
      maxGrams: r0(maxGrams),
      advice: adv.text,
    });
  }
  items.sort((a, b) => a.maxGrams - b.maxGrams);

  const servingSize = parsed.servingSize && parsed.servingSize > 0 ? parsed.servingSize : null;
  const binding = items[0] || null;
  let maxServings = null;
  if (binding && servingSize) maxServings = Math.max(0, Math.floor((binding.maxGrams / servingSize) * 10) / 10);

  return {
    items,
    binding,
    servingSize,
    maxGrams: binding ? binding.maxGrams : null,
    maxServings,
  };
}

/** 汇总判定 */
function buildVerdict(warnings, ratioChecks, rowsCount) {
  const bad = warnings.filter((x) => x.severity === SEVERITY.BAD).length
    + ratioChecks.filter((x) => x.severity === SEVERITY.BAD).length;
  const warn = warnings.filter((x) => x.severity === SEVERITY.WARN).length
    + ratioChecks.filter((x) => x.severity === SEVERITY.WARN).length;

  if (rowsCount === 0) return { level: 'unknown', title: '无法评估', summary: '未识别到有效营养数据。' };
  if (bad > 0) return { level: 'bad', title: '不太理想 ⚠️', summary: `发现 ${bad} 项明显超标/比例失衡，建议少吃或避免。` };
  if (warn > 0) return { level: 'warn', title: '需要注意', summary: `有 ${warn} 项偏高或比例偏离建议，适量食用。` };
  return { level: 'good', title: '比较合理 ✅', summary: '各项指标基本在建议范围内，可正常食用。' };
}

/** 生成建议文案列表 */
function buildSuggestions(warnings, ratioChecks, dailyLimit, parsed) {
  const out = [];
  for (const w of warnings) if (w.severity !== SEVERITY.GOOD) out.push(w.msg);
  for (const c of ratioChecks) if (!c.ok) out.push(c.msg + (c.key === 'fat' ? '建议选择脂肪更低的产品。' : c.key === 'sugar' ? '注意控制添加糖摄入。' : c.key === 'carb' ? '注意总碳水摄入。' : ''));

  if (dailyLimit.binding) {
    const b = dailyLimit.binding;
    let msg = `若以本商品为当天唯一来源，${b.name}一项就把你限制在每天约 ${b.maxGrams}g 以内`;
    if (dailyLimit.maxServings != null) msg += `（约 ${dailyLimit.maxServings} 份，每份 ${r0(dailyLimit.servingSize)}g）`;
    msg += `。`;
    out.push(msg);
  }
  if (out.length === 0) out.push('暂无明显风险点，保持均衡饮食即可。');
  out.push('提示：以上基于营养标签与膳食指南估算，不能替代医生或营养师建议。');
  return out;
}

/**
 * 主入口：分析解析结果
 * @param {object} parsed parseNutritionLabel() 的返回
 */
export function analyze(parsed) {
  const { per100, normalizable, reason } = normalizePer100(parsed);
  const energy = analyzeEnergy(per100);

  // 营养素明细（带声称）
  const nutrientRows = [];
  for (const [key, spec] of Object.entries(NUTRIENTS)) {
    if (per100[key] == null) continue;
    const claim = claimFor(key, per100[key]);
    nutrientRows.push({
      key, name: spec.name, unit: spec.unit,
      per100: r1(per100[key]),
      nrvPercent: spec.nrv ? r1((per100[key] / spec.nrv) * 100) : null,
      nrv: spec.nrv, claim,
    });
  }

  const warnings = buildWarnings(per100, energy);
  const dailyLimit = buildDailyLimit(per100, parsed);
  const verdict = buildVerdict(warnings, energy.checks, nutrientRows.length);
  const suggestions = buildSuggestions(warnings, energy.checks, dailyLimit, parsed);

  const extraWarnings = [];
  if (!normalizable && reason) extraWarnings.push(reason);
  for (const w of parsed.warnings || []) extraWarnings.push(w);
  if (nutrientRows.length > 0 && (per100.energy == null)) extraWarnings.push('未读到能量值，供能比按宏量营养素折算，可能有误差。');

  return {
    ok: nutrientRows.length > 0,
    basis: parsed.basis,
    basisLabel: parsed.basisLabel,
    servingSize: parsed.servingSize,
    normalizable,
    per100,
    energy,
    nutrientRows,
    ratioChecks: energy.checks,
    warnings,
    dailyLimit,
    verdict,
    suggestions,
    parseWarnings: extraWarnings,
  };
}

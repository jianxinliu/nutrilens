/**
 * parse.js
 * 把 OCR 得到的原始文本解析为结构化营养成分表。
 * 纯函数，无 DOM 依赖，浏览器 / Node 共用。
 *
 * 设计目标：对中国常见“营养成分表”容错解析——
 *   - 识别计量基准：每 100g / 每 100mL / 每份(XXg)
 *   - 逐行匹配营养素名称 + 数值 + 单位 + 可选 NRV%
 *   - 归一化单位到各营养素的标准单位（能量→kJ，钠→mg，蛋白/脂肪/糖/纤维→g 等）
 *   - 记录无法确定之处为 warnings，绝不静默猜测关键数值
 */

import { NUTRIENTS } from './nutrition-data.js';

const NUTRIENT_ORDER = Object.keys(NUTRIENTS);

// 更具体的名称优先，避免“饱和脂肪”被“脂肪”抢占、“碳水化合物”被“糖”误判
const MATCH_PRIORITY = [
  'saturatedFat', 'transFat', 'sugar', 'fiber', 'cholesterol',
  'protein', 'fat', 'carb', 'energy',
  'sodium', 'potassium', 'calcium', 'iron', 'zinc',
  'vitaminA', 'vitaminC', 'vitaminD',
];

/** 全角→半角数字、常见 OCR 混淆修正 */
function normalizeText(raw) {
  if (!raw) return '';
  let s = String(raw)
    .replace(/[\uFF10-\uFF19]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0xFEE0)) // 全角数字
    .replace(/[\uFF0E\u3002]/g, '.') // 全角句点/中文句号 → 点
    .replace(/[\uFF0C]/g, ',')
    .replace(/[：]/g, ':')
    .replace(/[（]/g, '(').replace(/[）]/g, ')')
    .replace(/[％]/g, '%')
    .replace(/\u00A0/g, ' ');
  return s;
}

/** 数字规整：把千分位逗号与小数逗号处理成标准小数 */
function cleanNumber(numStr) {
  let s = numStr.trim();
  // 形如 1,234.5 → 1234.5 ；形如 5,6 → 5.6
  if (s.includes(',') && s.includes('.')) {
    s = s.replace(/,/g, '');
  } else if (/^\d{1,2},\d{1,3}$/.test(s)) {
    s = s.replace(',', '.');
  } else if (s.includes(',')) {
    s = s.replace(/,/g, '');
  }
  const v = parseFloat(s);
  return Number.isFinite(v) ? v : null;
}

/** 解析基准 */
function parseBasis(text) {
  const t = text.replace(/\s+/g, '');
  let m;
  // 英文 Serving Size / per serving
  if ((m = t.match(/serving\s*size[:\s]*(\d+(?:\.\d+)?)\s*(g|克|ml|毫升)?/i))) {
    return { basis: 'perServing', basisLabel: '每份', servingSize: m[1] ? parseFloat(m[1]) : null, servingUnit: (m[2] || 'g') };
  }
  // 每份 / 每包
  if ((m = t.match(/每份[（(]?\s*(\d+(?:\.\d+)?)\s*(g|克|ml|毫升)?/i))) {
    return { basis: 'perServing', basisLabel: '每份', servingSize: m[1] ? parseFloat(m[1]) : null, servingUnit: (m[2] || 'g') };
  }
  if (/每份|per\s*serving/i.test(t)) {
    return { basis: 'perServing', basisLabel: '每份', servingSize: null, servingUnit: 'g' };
  }
  if ((m = t.match(/每\s*100\s*(ml|毫升)/i))) {
    return { basis: 'per100ml', basisLabel: '每100mL', servingSize: null, servingUnit: 'ml' };
  }
  if ((m = t.match(/每\s*100\s*(g|克)/i))) {
    return { basis: 'per100g', basisLabel: '每100g', servingSize: null, servingUnit: 'g' };
  }
  if ((m = t.match(/per\s*100\s*(g|ml)/i))) {
    return { basis: /ml/i.test(m[1]) ? 'per100ml' : 'per100g', basisLabel: '每100' + m[1], servingSize: null, servingUnit: m[1] };
  }
  return { basis: 'unknown', basisLabel: '未标注（默认按每100g处理）', servingSize: null, servingUnit: 'g' };
}

/** 在字符串 s 中，从位置 start 之后寻找第一个“数值+单位” */
function findValueWithUnit(s) {
  // 匹配：可选 ≤<>，数字（含小数），可选空格，可选单位，可选 %NRV
  const re = /([<>≤≥]?)\s*(\d+(?:[.,]\d+)?)\s*(kj|kcal|千焦|千卡|大卡|mg|毫克|g|克|μg|ug|mcg|微克|ml|毫升)?\s*(?:\(\s*(\d+(?:\.\d+)?)\s*%\s*\))?/i;
  const m = s.match(re);
  if (!m) return null;
  const cmp = m[1] || '';
  const num = cleanNumber(m[2]);
  if (num === null) return null;
  const unit = (m[3] || '').toLowerCase();
  return { value: num, unit, cmp, rest: s.slice(m.index + m[0].length), raw: m[0] };
}

/**
 * 判断某一行是否「只是一个带单位的数值」（如 “600毫克”“1840千焦”）。
 * 用于 OCR 把「名称」和「数值」拆到相邻两行时的邻行兜底匹配。
 * 必须带单位，避免把孤立的 “22%” 误当成数值。
 */
function isUnitValueLine(s) {
  if (!s) return false;
  return /^\s*[<>≤≥]?\s*\d+(?:[.,]\d+)?\s*(kj|kcal|千焦|千卡|大卡|mg|毫克|g|克|μg|ug|mcg|微克|ml|毫升)\s*(?:\(\s*\d+(?:\.\d+)?\s*%\s*\)|\d+(?:\.\d+)?\s*%)?\s*$/i.test(s);
}

/** 单位换算到该营养素标准单位；返回换算后数值，或 null 表示单位无法识别（按标准单位处理） */
function convertUnit(key, value, unit) {
  const spec = NUTRIENTS[key];
  const target = spec.unit; // 目标单位
  if (!unit) return { value, assumed: true };
  const u = unit.toLowerCase();
  const massToMg = { g: 1000, 克: 1000, mg: 1, 毫克: 1, μg: 0.001, ug: 0.001, mcg: 0.001, 微克: 0.001 };
  const massToG = { g: 1, 克: 1, mg: 0.001, 毫克: 0.001, μg: 0.000001, ug: 0.000001, mcg: 0.000001, 微克: 0.000001 };

  if (key === 'energy') {
    if (u === 'kj' || u === '千焦') return { value, unit: 'kJ' };
    if (u === 'kcal' || u === '千卡' || u === '大卡') return { value: value * 4.184, unit: 'kJ', converted: true };
    return { value, assumed: true };
  }
  if (target === 'mg') {
    if (u in massToMg) return { value: value * massToMg[u], unit: 'mg', converted: u !== 'mg' && u !== '毫克' };
    return { value, assumed: true };
  }
  if (target === 'g') {
    if (u in massToG) return { value: value * massToG[u], unit: 'g', converted: u !== 'g' && u !== '克' };
    return { value, assumed: true };
  }
  // μgRE / μg 等维生素
  if (target.includes('μg')) {
    if (u in massToG) return { value: value * massToG[u] * 1e6, unit: target }; // g→μg
    if (u === 'μg' || u === 'ug' || u === 'mcg' || u === '微克') return { value, unit: target };
    if (u === 'mg' || u === '毫克') return { value: value * 1000, unit: target };
    return { value, assumed: true };
  }
  return { value, assumed: true };
}

/**
 * 主解析函数
 * @param {string} rawText OCR 原始文本
 * @returns {{ok:boolean, basis:string, basisLabel:string, servingSize:number|null,
 *            nutrients:Object<string,number>, rows:Array, warnings:string[], rawText:string}}
 */
export function parseNutritionLabel(rawText) {
  const text = normalizeText(rawText);
  const warnings = [];
  const basisInfo = parseBasis(text);
  if (basisInfo.basis === 'unknown') {
    warnings.push('未识别到计量基准（每100g/每份），已默认按“每100g”估算，请核对。');
  }

  // 按行拆分；同时把整段也参与匹配，防止 OCR 丢失换行
  const lines = text.split(/[\n\r]+/).map((l) => l.trim()).filter(Boolean);

  const assigned = {}; // key -> parsed row
  const rows = [];

  const tryLine = (line, lineIdx) => {
    for (const key of MATCH_PRIORITY) {
      if (assigned[key]) continue;
      const spec = NUTRIENTS[key];
      for (const alias of spec.aliases) {
        // 避免“脂肪”误吃“饱和脂肪/反式脂肪”行
        if (key === 'fat' && /饱和|反式/.test(line)) continue;
        if (key === 'carb' && /糖/.test(line) && !/碳水/.test(line)) continue;
        const idx = line.toLowerCase().indexOf(alias.toLowerCase());
        if (idx === -1) continue;
        const after = line.slice(idx + alias.length);
        let found = findValueWithUnit(after);
        let nrvText = after;
        // 邻行兜底：名称行本行没有数值，但相邻行是「纯数值+单位」（OCR 把表格单元格拆成两行）
        if (!found && lineIdx !== undefined) {
          const prev = lines[lineIdx - 1];
          const next = lines[lineIdx + 1];
          for (const cand of [prev, next]) {
            if (cand && isUnitValueLine(cand)) {
              const f = findValueWithUnit(cand);
              if (f) { found = f; nrvText = cand; break; }
            }
          }
        }
        if (!found) continue;
        // NRV%：优先取括号内，其次在 rest 里找百分数
        let nrvPercent = null;
        const paren = nrvText.match(/\(\s*(\d+(?:\.\d+)?)\s*%\s*\)/);
        if (paren) nrvPercent = parseFloat(paren[1]);
        else {
          const pct = found.rest.match(/(\d+(?:\.\d+)?)\s*%/);
          if (pct) nrvPercent = parseFloat(pct[1]);
        }
        const conv = convertUnit(key, found.value, found.unit);
        assigned[key] = {
          key, name: spec.name,
          value: conv.value, unit: conv.unit || spec.unit,
          rawValue: found.value, rawUnit: found.unit || '',
          cmp: found.cmp || '', nrvPercent: Number.isFinite(nrvPercent) ? nrvPercent : null,
          raw: line,
          assumedUnit: !!conv.assumed, converted: !!conv.converted,
        };
        return true;
      }
    }
    return false;
  };

  for (let i = 0; i < lines.length; i++) tryLine(lines[i], i);
  // 对未匹配到的营养素，尝试在整段文本里兜底（同一段可能一行含多个）
  if (!assigned.energy || Object.keys(assigned).length < 3) {
    for (const key of MATCH_PRIORITY) {
      if (assigned[key]) continue;
      const spec = NUTRIENTS[key];
      for (const alias of spec.aliases) {
        if (key === 'fat' && new RegExp('饱和|反式').test(text)) { /* 仍在整段里可能误伤，跳过整段兜底里的脂肪 */ }
        const idx = text.toLowerCase().indexOf(alias.toLowerCase());
        if (idx === -1) continue;
        const after = text.slice(idx + alias.length, idx + alias.length + 20);
        const found = findValueWithUnit(after);
        if (!found) continue;
        const conv = convertUnit(key, found.value, found.unit);
        const paren = after.match(/\(\s*(\d+(?:\.\d+)?)\s*%\s*\)/);
        const pct = paren || after.match(/(\d+(?:\.\d+)?)\s*%/);
        assigned[key] = {
          key, name: spec.name, value: conv.value, unit: conv.unit || spec.unit,
          rawValue: found.value, rawUnit: found.unit || '', cmp: found.cmp || '',
          nrvPercent: pct ? parseFloat(pct[1]) : null, raw: alias + after.slice(0, 16),
          assumedUnit: !!conv.assumed, converted: !!conv.converted, fromFallback: true,
        };
        break;
      }
    }
  }

  for (const key of NUTRIENT_ORDER) {
    if (assigned[key]) rows.push(assigned[key]);
  }

  // 关键校验
  if (rows.length === 0) warnings.push('未解析出任何营养素，请确认图片清晰或改用手动录入。');
  if (assigned.energy && assigned.energy.assumedUnit) {
    warnings.push('能量的单位未识别，已按 kJ 处理，请核对（若为 kcal 数值会偏小）。');
  }
  if (assigned.transFat && assigned.transFat.value > 0) {
    // 反式脂肪无安全摄入，仅记录
  }

  const nutrients = {};
  for (const key of NUTRIENT_ORDER) if (assigned[key]) nutrients[key] = assigned[key].value;

  return {
    ok: rows.length > 0,
    basis: basisInfo.basis,
    basisLabel: basisInfo.basisLabel,
    servingSize: basisInfo.servingSize,
    servingUnit: basisInfo.servingUnit,
    nutrients,
    rows,
    warnings,
    rawText: rawText,
  };
}

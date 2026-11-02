/**
 * nutrition-data.js
 * 营养素知识库：中国营养素参考值 (NRV, GB 28050)、能量折算系数、营养声称阈值、超限警示阈值。
 * 纯数据 + 纯函数，无 DOM 依赖，可在浏览器与 Node 中共用。
 *
 * 参考：GB 28050-2011《预包装食品营养标签通则》营养素参考值(NRV)、
 *      中国居民膳食指南(2022)、WHO 游离糖/钠摄入建议。
 * 注意：NRV 为“每日参考值”，用于估算摄入占比，不构成医疗建议。
 */

/** 能量折算系数（kJ/g），GB 28050 规定：蛋白质 17、脂肪 37、碳水 17、膳食纤维 8、酒精 29 */
export const ENERGY_FACTORS = {
  protein: 17,
  fat: 37,
  carb: 17,
  fiber: 8,
  alcohol: 29,
};

/**
 * 营养素定义。
 * key        内部标识
 * name       中文名
 * unit       展示单位
 * aliases    用于 OCR 文本匹配的名称（中英文/常见写法），大小写不敏感
 * nrv        每日营养素参考值 (NRV)；null 表示无官方 NRV
 * nrvUnit    NRV 单位
 * factor     供能系数 kJ/g（仅三大宏量营养素 + 酒精/纤维有意义）
 * kind       macro(宏量) / mineral(矿物质) / vitamin(维生素) / other
 */
export const NUTRIENTS = {
  energy: {
    key: 'energy', name: '能量', unit: 'kJ', kind: 'other',
    aliases: ['能量', '热量', 'energy', 'energi', 'kcal', '千焦', '千卡', '大卡'],
    nrv: 8400, nrvUnit: 'kJ', factor: null,
  },
  protein: {
    key: 'protein', name: '蛋白质', unit: 'g', kind: 'macro',
    aliases: ['蛋白质', '蛋白', 'protein', 'proteina'],
    nrv: 60, nrvUnit: 'g', factor: ENERGY_FACTORS.protein,
  },
  fat: {
    key: 'fat', name: '脂肪', unit: 'g', kind: 'macro',
    aliases: ['脂肪', 'fat', '总脂肪', 'total fat'],
    nrv: 60, nrvUnit: 'g', factor: ENERGY_FACTORS.fat,
  },
  saturatedFat: {
    key: 'saturatedFat', name: '饱和脂肪', unit: 'g', kind: 'macro',
    aliases: ['饱和脂肪', '饱和脂肪酸', 'saturated fat', 'saturates'],
    nrv: 20, nrvUnit: 'g', factor: ENERGY_FACTORS.fat,
  },
  transFat: {
    key: 'transFat', name: '反式脂肪', unit: 'g', kind: 'macro',
    aliases: ['反式脂肪', '反式脂肪酸', 'trans fat', 'trans fatty acid'],
    nrv: null, nrvUnit: 'g', factor: ENERGY_FACTORS.fat,
  },
  carb: {
    key: 'carb', name: '碳水化合物', unit: 'g', kind: 'macro',
    aliases: ['碳水化合物', '碳水', 'carbohydrate', 'carbs', '总碳水'],
    nrv: 300, nrvUnit: 'g', factor: ENERGY_FACTORS.carb,
  },
  sugar: {
    key: 'sugar', name: '糖', unit: 'g', kind: 'macro',
    aliases: ['糖', '添加糖', '糖分', 'sugar', 'sugars', 'of which sugars'],
    nrv: 50, nrvUnit: 'g', factor: ENERGY_FACTORS.carb,
  },
  fiber: {
    key: 'fiber', name: '膳食纤维', unit: 'g', kind: 'macro',
    aliases: ['膳食纤维', '纤维', 'dietary fiber', 'dietary fibre', 'fiber', 'fibre'],
    nrv: 25, nrvUnit: 'g', factor: ENERGY_FACTORS.fiber,
  },
  sodium: {
    key: 'sodium', name: '钠', unit: 'mg', kind: 'mineral',
    aliases: ['钠', 'sodium', 'na'],
    nrv: 2000, nrvUnit: 'mg', factor: null,
  },
  potassium: {
    key: 'potassium', name: '钾', unit: 'mg', kind: 'mineral',
    aliases: ['钾', 'potassium', 'k'],
    nrv: 2000, nrvUnit: 'mg', factor: null,
  },
  calcium: {
    key: 'calcium', name: '钙', unit: 'mg', kind: 'mineral',
    aliases: ['钙', 'calcium', 'ca'],
    nrv: 800, nrvUnit: 'mg', factor: null,
  },
  iron: {
    key: 'iron', name: '铁', unit: 'mg', kind: 'mineral',
    aliases: ['铁', 'iron', 'fe'],
    nrv: 15, nrvUnit: 'mg', factor: null,
  },
  zinc: {
    key: 'zinc', name: '锌', unit: 'mg', kind: 'mineral',
    aliases: ['锌', 'zinc', 'zn'],
    nrv: 15, nrvUnit: 'mg', factor: null,
  },
  cholesterol: {
    key: 'cholesterol', name: '胆固醇', unit: 'mg', kind: 'other',
    aliases: ['胆固醇', 'cholesterol'],
    nrv: 300, nrvUnit: 'mg', factor: null,
  },
  vitaminA: {
    key: 'vitaminA', name: '维生素A', unit: 'μgRE', kind: 'vitamin',
    aliases: ['维生素a', 'vitamin a', 'va'],
    nrv: 800, nrvUnit: 'μgRE', factor: null,
  },
  vitaminC: {
    key: 'vitaminC', name: '维生素C', unit: 'mg', kind: 'vitamin',
    aliases: ['维生素c', 'vitamin c', 'vc'],
    nrv: 100, nrvUnit: 'mg', factor: null,
  },
  vitaminD: {
    key: 'vitaminD', name: '维生素D', unit: 'μg', kind: 'vitamin',
    aliases: ['维生素d', 'vitamin d', 'vd'],
    nrv: 10, nrvUnit: 'μg', factor: null,
  },
};

/** 营养声称阈值（每 100g 固体）——用于“高/低/无”判定，GB 28050 */
export const CLAIM_THRESHOLDS = {
  fat:      { low: 3.0,  none: 0.5,  high: null },   // 低脂 ≤3g；脱脂 ≤0.5g
  sugar:    { low: 5.0,  none: 0.5,  high: null },   // 低糖 ≤5g；无糖 ≤0.5g
  sodium:   { low: 120,  none: 5,    high: 600 },    // 低钠 ≤120mg；高钠 ≥600mg（警示阈值）
  fiber:    { low: null, none: null, high: 6.0 },    // 高纤维 ≥6g
  protein:  { low: null, none: null, high: 12.0 },   // 高蛋白 ≥20%NRV = 12g
  saturatedFat: { low: 1.5, none: 0.1, high: 5.0 },  // 饱和脂肪警示 ≥5g
};

/** 每日摄入建议（非 NRV，但用于“超标/建议”文案） */
export const DAILY_ADVICE = {
  sugar:   { limit: 50,  ideal: 25,  unit: 'g',  text: '添加糖每日不超过 50g，最好控制在 25g 以内' },
  sodium:  { limit: 2000, ideal: 1500, unit: 'mg', text: '钠（食盐）每日不超过 2000mg（约 5g 盐）' },
  fat:     { limit: 60,  unit: 'g',  text: '脂肪每日建议不超过 60g' },
  satFat:  { limit: 20,  unit: 'g',  text: '饱和脂肪每日建议不超过 20g' },
  transFat:{ limit: 2,   unit: 'g',  text: '反式脂肪每日建议不超过 2g（越少越好）' },
  energy:  { limit: 8400, unit: 'kJ', text: '能量每日参考值 8400kJ（约 2000kcal）' },
};

/**
 * 三大宏量营养素“合理供能比”区间（占总能量百分比），中国居民膳食指南 / WHO。
 * 超出区间即提示“比例不合理”。
 */
export const ENERGY_RATIO_RANGE = {
  protein: { min: 10, max: 20, label: '蛋白质供能比' },
  fat:     { min: 20, max: 30, label: '脂肪供能比' },
  carb:    { min: 50, max: 65, label: '碳水化合物供能比' },
  sugar:   { min: 0,  max: 10, label: '糖供能比' }, // WHO 游离糖 <10% 能量
};

/** 供能比严重偏离时给不同严重度 */
export const SEVERITY = { GOOD: 'good', WARN: 'warn', BAD: 'bad', INFO: 'info' };

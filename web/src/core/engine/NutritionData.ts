/**
 * 营养素知识库（中国 NRV / GB 28050 / 中国居民膳食指南 2022 / WHO）。
 * 纯数据 + 纯函数，无任何平台依赖，可单独编译与单测。
 */

export const EnergyFactors = {
  PROTEIN: 17.0,
  FAT: 37.0,
  CARB: 17.0,
  FIBER: 8.0,
  ALCOHOL: 29.0
} as const

export type NutrientKind = 'MACRO' | 'MINERAL' | 'VITAMIN' | 'OTHER'

export interface NutrientDef {
  key: string
  name: string
  unit: string
  kind: NutrientKind
  aliases: string[]
  nrv: number | null
  nrvUnit: string
  factor: number | null
}

const def = (
  key: string,
  name: string,
  unit: string,
  kind: NutrientKind,
  aliases: string[],
  nrv: number | null,
  nrvUnit: string,
  factor: number | null
): NutrientDef => ({ key, name, unit, kind, aliases, nrv, nrvUnit, factor })

/** 顺序即展示顺序。 */
export const NUTRIENTS: Record<string, NutrientDef> = {
  energy: def('energy', '能量', 'kJ', 'OTHER',
    ['能量', '热量', 'energy', 'energi', 'kcal', '千焦', '千卡', '大卡'], 8400.0, 'kJ', null),
  protein: def('protein', '蛋白质', 'g', 'MACRO',
    ['蛋白质', '蛋白', 'protein', 'proteina'], 60.0, 'g', EnergyFactors.PROTEIN),
  fat: def('fat', '脂肪', 'g', 'MACRO',
    ['脂肪', 'fat', '总脂肪', 'total fat'], 60.0, 'g', EnergyFactors.FAT),
  saturatedFat: def('saturatedFat', '饱和脂肪', 'g', 'MACRO',
    ['饱和脂肪', '饱和脂肪酸', 'saturated fat', 'saturates'], 20.0, 'g', EnergyFactors.FAT),
  transFat: def('transFat', '反式脂肪', 'g', 'MACRO',
    ['反式脂肪', '反式脂肪酸', 'trans fat', 'trans fatty acid'], null, 'g', EnergyFactors.FAT),
  carb: def('carb', '碳水化合物', 'g', 'MACRO',
    ['碳水化合物', '碳水', 'carbohydrate', 'carbs', '总碳水'], 300.0, 'g', EnergyFactors.CARB),
  sugar: def('sugar', '糖', 'g', 'MACRO',
    ['糖', '添加糖', '糖分', 'sugar', 'sugars', 'of which sugars'], 50.0, 'g', EnergyFactors.CARB),
  fiber: def('fiber', '膳食纤维', 'g', 'MACRO',
    ['膳食纤维', '纤维', 'dietary fiber', 'dietary fibre', 'fiber', 'fibre'], 25.0, 'g', EnergyFactors.FIBER),
  // 不饱和脂肪酸：不计入 NRV，单独展示
  monoUnsatFat: def('monoUnsatFat', '单不饱和脂肪酸', 'g', 'MACRO',
    ['单不饱和脂肪酸', '单不饱和脂肪', 'monounsaturated'], null, 'g', null),
  polyUnsatFat: def('polyUnsatFat', '多不饱和脂肪酸', 'g', 'MACRO',
    ['多不饱和脂肪酸', '多不饱和脂肪', 'polyunsaturated'], null, 'g', null),
  cholesterol: def('cholesterol', '胆固醇', 'mg', 'OTHER',
    ['胆固醇', 'cholesterol'], 300.0, 'mg', null),

  // ---- 矿物质（NRV 取自 GB 28050-2011 附录 A 表 A.1）----
  sodium: def('sodium', '钠', 'mg', 'MINERAL',
    ['钠', 'sodium', 'na'], 2000.0, 'mg', null),
  potassium: def('potassium', '钾', 'mg', 'MINERAL',
    ['钾', 'potassium', 'k'], 2000.0, 'mg', null),
  calcium: def('calcium', '钙', 'mg', 'MINERAL',
    ['钙', 'calcium', 'ca'], 800.0, 'mg', null),
  phosphorus: def('phosphorus', '磷', 'mg', 'MINERAL',
    ['磷', 'phosphorus'], 700.0, 'mg', null),
  magnesium: def('magnesium', '镁', 'mg', 'MINERAL',
    ['镁', 'magnesium'], 300.0, 'mg', null),
  iron: def('iron', '铁', 'mg', 'MINERAL',
    ['铁', 'iron', 'fe'], 15.0, 'mg', null),
  zinc: def('zinc', '锌', 'mg', 'MINERAL',
    ['锌', 'zinc', 'zn'], 15.0, 'mg', null),
  iodine: def('iodine', '碘', 'μg', 'MINERAL',
    ['碘', 'iodine'], 150.0, 'μg', null),
  selenium: def('selenium', '硒', 'μg', 'MINERAL',
    ['硒', 'selenium'], 50.0, 'μg', null),
  copper: def('copper', '铜', 'mg', 'MINERAL',
    ['铜', 'copper'], 1.5, 'mg', null),
  manganese: def('manganese', '锰', 'mg', 'MINERAL',
    ['锰', 'manganese'], 3.0, 'mg', null),
  chromium: def('chromium', '铬', 'μg', 'MINERAL',
    ['铬', 'chromium'], 50.0, 'μg', null),
  molybdenum: def('molybdenum', '钼', 'μg', 'MINERAL',
    ['钼', 'molybdenum'], 40.0, 'μg', null),
  fluoride: def('fluoride', '氟', 'mg', 'MINERAL',
    ['氟', 'fluoride'], 1.0, 'mg', null),

  // ---- 维生素（NRV 取自 GB 28050-2011 附录 A 表 A.1）----
  vitaminA: def('vitaminA', '维生素A', 'μgRE', 'VITAMIN',
    ['维生素a', 'vitamin a', 'va'], 800.0, 'μgRE', null),
  vitaminD: def('vitaminD', '维生素D', 'μg', 'VITAMIN',
    ['维生素d', 'vitamin d', 'vd'], 5.0, 'μg', null),
  vitaminE: def('vitaminE', '维生素E', 'mg', 'VITAMIN',
    ['维生素e', 'vitamin e', '生育酚当量'], 14.0, 'mg', null),
  vitaminK: def('vitaminK', '维生素K', 'μg', 'VITAMIN',
    ['维生素k', 'vitamin k'], 80.0, 'μg', null),
  vitaminB1: def('vitaminB1', '维生素B1', 'mg', 'VITAMIN',
    ['维生素b1', '硫胺素', 'vitamin b1', 'thiamin'], 1.4, 'mg', null),
  vitaminB2: def('vitaminB2', '维生素B2', 'mg', 'VITAMIN',
    ['维生素b2', '核黄素', 'vitamin b2', 'riboflavin'], 1.4, 'mg', null),
  vitaminB6: def('vitaminB6', '维生素B6', 'mg', 'VITAMIN',
    ['维生素b6', 'vitamin b6'], 1.4, 'mg', null),
  vitaminB12: def('vitaminB12', '维生素B12', 'μg', 'VITAMIN',
    ['维生素b12', 'vitamin b12', '钴胺素'], 2.4, 'μg', null),
  vitaminC: def('vitaminC', '维生素C', 'mg', 'VITAMIN',
    ['维生素c', 'vitamin c', 'vc'], 100.0, 'mg', null),
  niacin: def('niacin', '烟酸', 'mg', 'VITAMIN',
    ['烟酸', '尼克酸', 'niacin', '维生素b3'], 14.0, 'mg', null),
  folate: def('folate', '叶酸', 'μg', 'VITAMIN',
    ['叶酸', 'folate', 'folic acid', '维生素b9'], 400.0, 'μg', null),
  pantothenicAcid: def('pantothenicAcid', '泛酸', 'mg', 'VITAMIN',
    ['泛酸', 'pantothenic', '维生素b5'], 5.0, 'mg', null),
  biotin: def('biotin', '生物素', 'μg', 'VITAMIN',
    ['生物素', 'biotin', '维生素h', '维生素b7'], 30.0, 'μg', null),
  choline: def('choline', '胆碱', 'mg', 'VITAMIN',
    ['胆碱', 'choline'], 450.0, 'mg', null)
}

export const NUTRIENT_KEYS: string[] = Object.keys(NUTRIENTS)

export interface ClaimThreshold {
  low: number | null
  none: number | null
  high: number | null
}

export const CLAIM_THRESHOLDS: Record<string, ClaimThreshold> = {
  fat: { low: 3.0, none: 0.5, high: null },
  sugar: { low: 5.0, none: 0.5, high: null },
  sodium: { low: 120.0, none: 5.0, high: 600.0 },
  fiber: { low: null, none: null, high: 6.0 },
  protein: { low: null, none: null, high: 12.0 },
  saturatedFat: { low: 1.5, none: 0.1, high: 5.0 }
}

export interface DailyAdvice {
  limit: number
  ideal: number | null
  unit: string
  text: string
}

export const DAILY_ADVICE: Record<string, DailyAdvice> = {
  sugar: { limit: 50.0, ideal: 25.0, unit: 'g', text: '添加糖每日不超过 50g，最好控制在 25g 以内' },
  sodium: { limit: 2000.0, ideal: 1500.0, unit: 'mg', text: '钠（食盐）每日不超过 2000mg（约 5g 盐）' },
  fat: { limit: 60.0, ideal: null, unit: 'g', text: '脂肪每日建议不超过 60g' },
  satFat: { limit: 20.0, ideal: null, unit: 'g', text: '饱和脂肪每日建议不超过 20g' },
  transFat: { limit: 2.0, ideal: null, unit: 'g', text: '反式脂肪每日建议不超过 2g（越少越好）' },
  energy: { limit: 8400.0, ideal: null, unit: 'kJ', text: '能量每日参考值 8400kJ（约 2000kcal）' }
}

export interface RatioRange {
  min: number
  max: number
  label: string
}

export const ENERGY_RATIO_RANGE: Record<string, RatioRange> = {
  protein: { min: 10.0, max: 20.0, label: '蛋白质供能比' },
  fat: { min: 20.0, max: 30.0, label: '脂肪供能比' },
  carb: { min: 50.0, max: 65.0, label: '碳水化合物供能比' },
  sugar: { min: 0.0, max: 10.0, label: '糖供能比' }
}

export const Severity = {
  GOOD: 'good',
  WARN: 'warn',
  BAD: 'bad',
  INFO: 'info'
} as const

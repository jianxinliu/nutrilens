import { describe, expect, test } from 'vitest'
import { Analyzer } from './Analyzer'
import { LabelParser } from './LabelParser'
import { Severity } from './NutritionData'

function approx(a: number, b: number, tol = 0.11): boolean {
  return Math.abs(a - b) <= tol
}

/**
 * 引擎单元测试：标签解析、每100g 归一化、判定与警示的基础用例。
 */
describe('Engine', () => {
  // ---------- 用例 1：标准 per100g 中文标签 ----------
  const L1 = [
    '营养成分表',
    '项目 每100g NRV%',
    '能量 1234kJ 15%',
    '蛋白质 8.0g 13%',
    '脂肪 20.0g 33%',
    '碳水化合物 50.0g 17%',
    '糖 15.0g',
    '膳食纤维 3.0g 12%',
    '钠 800mg 40%'
  ].join('\n')

  test('case1_basisIsPer100g', () => {
    expect(LabelParser.parseNutritionLabel(L1).basis).toBe('per100g')
  })

  test('case1_parsesKeyNutrients', () => {
    const p = LabelParser.parseNutritionLabel(L1)
    expect(p.nutrients['energy']!).toBeCloseTo(1234.0, 3)
    expect(p.nutrients['protein']!).toBeCloseTo(8.0, 3)
    expect(p.nutrients['fat']!).toBeCloseTo(20.0, 3)
    expect(p.nutrients['carb']!).toBeCloseTo(50.0, 3)
    expect(p.nutrients['sugar']!).toBeCloseTo(15.0, 3)
    expect(p.nutrients['fiber']!).toBeCloseTo(3.0, 3)
    expect(p.nutrients['sodium']!).toBeCloseTo(800.0, 3)
  })

  test('case1_sodiumUnitIsMg', () => {
    const p = LabelParser.parseNutritionLabel(L1)
    expect(p.rows.find((row) => row.key === 'sodium')!.unit).toBe('mg')
  })

  test('case1_fatEnergyRatioHigh', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
    const fat = a.ratioChecks.find((check) => check.key === 'fat')
    expect(fat, '无脂肪检查').toBeDefined()
    expect(fat!.ok, '脂肪应判为不合理').toBe(false)
    expect(fat!.percent > 55 && fat!.percent < 65, `脂肪供能比异常: ${fat!.percent}`).toBe(true)
  })

  test('case1_proteinRatioOk', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
    expect(a.ratioChecks.find((check) => check.key === 'protein')!.ok, '蛋白质应合理').toBe(true)
  })

  test('case1_sodiumWarning', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
    expect(a.warnings.some((warning) => warning.key === 'sodium'), '缺少钠警示').toBe(true)
  })

  test('case1_sugarWarning', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
    expect(a.warnings.some((warning) => warning.key === 'sugar'), '缺少糖警示').toBe(true)
  })

  test('case1_dailyLimitBoundedBySodium', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
    expect(a.dailyLimit.binding!.key).toBe('sodium')
    expect(approx(a.dailyLimit.maxGrams!, 250.0, 2.0), `maxGrams=${a.dailyLimit.maxGrams}`).toBe(true)
  })

  test('case1_verdictNotGood', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L1))
    expect(a.verdict.level, '钠偏高时不应判为「均衡」').not.toBe('good')
    expect(a.verdict.summary.trim().length).toBeGreaterThan(0)
    expect(a.verdict.summary).not.toContain('避免')
  })

  // ---------- 用例 2：kcal 能量换算 + 每份 ----------
  const L2 = [
    'Nutrition Facts',
    'Serving Size 30g',
    'Energy 200kcal',
    'Protein 5g',
    'Fat 10g',
    'Carbohydrate 20g',
    'Sugars 8g',
    'Sodium 0.2g'
  ].join('\n')

  test('case2_perServing30g', () => {
    const p = LabelParser.parseNutritionLabel(L2)
    expect(p.basis).toBe('perServing')
    expect(p.servingSize!).toBeCloseTo(30.0, 3)
  })

  test('case2_kcalToKJ', () => {
    const p = LabelParser.parseNutritionLabel(L2)
    expect(approx(p.nutrients['energy']!, 836.8, 0.5), `energy=${p.nutrients['energy']}`).toBe(true)
  })

  test('case2_sodiumGramsToMg', () => {
    const p = LabelParser.parseNutritionLabel(L2)
    expect(approx(p.nutrients['sodium']!, 200.0, 0.5), `sodium=${p.nutrients['sodium']}`).toBe(true)
  })

  test('case2_normalizePerServingTo100g', () => {
    const p = LabelParser.parseNutritionLabel(L2)
    const n = Analyzer.normalizePer100(p)
    expect(approx(n.per100['protein']!, 16.67, 0.1), `protein/100g=${n.per100['protein']}`).toBe(true)
    expect(n.normalizable).toBe(true)
  })

  // ---------- 用例 3：OCR 粘连、无 NRV 列 ----------
  const L3 = '营养成分表 项目 每100克 能量 1800千焦 蛋白质 6.5克 脂肪 12克 碳水化合物 60克 钠 450毫克'

  test('case3_parsesFourPlusNutrients', () => {
    const p = LabelParser.parseNutritionLabel(L3)
    expect(Object.keys(p.nutrients).length, `nutrients=${JSON.stringify(p.nutrients)}`).toBeGreaterThanOrEqual(4)
  })

  test('case3_energyInKJ', () => {
    const p = LabelParser.parseNutritionLabel(L3)
    expect(approx(p.nutrients['energy']!, 1800.0, 1.0), `energy=${p.nutrients['energy']}`).toBe(true)
  })

  // ---------- 用例 4：饱和脂肪不被普通脂肪误吃 ----------
  const L4 = [
    '能量 900kJ',
    '蛋白质 3g',
    '脂肪 5g',
    '-饱和脂肪 3g',
    '碳水化合物 10g',
    '钠 100mg'
  ].join('\n')

  test('case4_saturatedFatIndependent', () => {
    const p = LabelParser.parseNutritionLabel(L4)
    expect(p.nutrients['fat']!).toBeCloseTo(5.0, 3)
    expect(p.nutrients['saturatedFat']!).toBeCloseTo(3.0, 3)
  })

  // ---------- 用例 5：健康食品无警告 ----------
  const L5 = [
    '能量 400kJ',
    '蛋白质 3g',
    '脂肪 1g',
    '碳水化合物 15g',
    '膳食纤维 5g',
    '钠 50mg'
  ].join('\n')

  test('case5_noBadWarnings', () => {
    const a = Analyzer.analyze(LabelParser.parseNutritionLabel(L5))
    expect(a.warnings.some((warning) => warning.severity === Severity.BAD), '不应有 bad 级警示').toBe(false)
  })

  // ---------- 用例 6：数值与名称被 OCR 拆到相邻两行（表格单元格换行） ----------
  const L6 = [
    '营养成分表',
    '每100克 NRV%',
    '项目 22%',
    '能量 1840千焦 11%',
    '蛋白质 6.5克 20%',
    '脂肪 12.0克 25%',
    '饱和脂肪 5.0克 18%',
    '碳水化合物 55.0克 22%',
    '糖 22.0克 12%',
    '膳食纤维 3.0克 30%',
    '600毫克',
    '钠'
  ].join('\n')

  test('case6_valueOnPrevLine', () => {
    const p = LabelParser.parseNutritionLabel(L6)
    expect(p.basis).toBe('per100g')
    expect(p.nutrients['energy']!).toBeCloseTo(1840.0, 3)
    expect(p.nutrients['sugar']!).toBeCloseTo(22.0, 3)
    expect(p.nutrients['carb']!).toBeCloseTo(55.0, 3)
    // 钠的名称与数值被拆成相邻两行，应通过邻行兜底解析出 600mg
    expect(p.nutrients['sodium']!).toBeCloseTo(600.0, 3)
  })

  // ---------- 用例：真机 OCR 形近字（千焦→干焦、毫克→亳克），来自盒马生可可粉实拍 ----------
  test('ocrConfusion_ganJiao', () => {
    const t = [
      '营养成分表',
      '项目 每100克 NRV%',
      '能量 1484干焦 18%',
      '蛋白质 21.9克 36%',
      '脂肪 17.2克 29%',
      '碳水化合物 9.1克 3%',
      '膳食纤维 40.1克 160%',
      '钠 22亳克 1%'
    ].join('\n')
    const p = LabelParser.parse(t)
    expect(p.nutrients['energy']!).toBeCloseTo(1484.0, 2)
    expect(p.nutrients['sodium']!).toBeCloseTo(22.0, 2)
    expect(p.rows.find((row) => row.key === 'energy')!.assumedUnit).toBe(false)
  })

  test('fortifiedNutrients_vitaminsMinerals', () => {
    const t = [
      '营养成分表',
      '项目 每100克 NRV%',
      '能量 1600千焦 19%',
      '蛋白质 20.0克 33%',
      '脂肪 10.0克 17%',
      '饱和脂肪 3.0克 15%',
      '单不饱和脂肪酸 4.0克',
      '多不饱和脂肪酸 2.5克',
      '碳水化合物 50.0克 17%',
      '钠 300毫克 15%',
      '维生素E 7.0毫克 50%',
      '维生素B1 0.70毫克 50%',
      '维生素B12 1.2微克 50%',
      '叶酸 200微克 50%',
      '磷 350毫克 50%',
      '镁 150毫克 50%',
      '碘 75微克 50%',
      '硒 25微克 50%'
    ].join('\n')
    const p = LabelParser.parseNutritionLabel(t)
    const n = p.nutrients
    expect(n['saturatedFat'], '单不饱和不应覆盖饱和脂肪').toBeCloseTo(3.0, 3)
    expect(n['monoUnsatFat']).toBeCloseTo(4.0, 3)
    expect(n['polyUnsatFat']).toBeCloseTo(2.5, 3)
    expect(n['vitaminB1']).toBeCloseTo(0.70, 3)
    expect(n['vitaminB12'], 'B12 不应被 B1 吃掉').toBeCloseTo(1.2, 3)
    expect(n['vitaminE']).toBeCloseTo(7.0, 3)
    expect(n['folate']).toBeCloseTo(200.0, 3)
    expect(n['phosphorus']).toBeCloseTo(350.0, 3)
    expect(n['magnesium']).toBeCloseTo(150.0, 3)
    expect(n['iodine']).toBeCloseTo(75.0, 3)
    expect(n['selenium']).toBeCloseTo(25.0, 3)
    const a = Analyzer.analyze(p)
    const b1 = a.nutrientRows.find((row) => row.key === 'vitaminB1')!
    expect(b1.nrvPercent, 'NRV 应按 GB 28050 的 1.4mg 计算').toBeCloseTo(50.0, 3)
  })

  test('naturalFoods_highFatIsInfoNotWarn', () => {
    const text = [
      '营养成分表',
      '项目 每100g NRV%',
      '能量 2500kJ 30%',
      '蛋白质 21g 35%',
      '脂肪 50g 83%',
      '碳水化合物 20g 7%',
      '钠 10mg 1%',
      '配料：巴旦木'
    ].join('\n')
    const r = Analyzer.analyze(LabelParser.parse(text))
    const fat = r.warnings.find((warning) => warning.key === 'fat')!
    expect(fat.severity, '天然坚果的高脂肪不该判为警告').toBe(Severity.INFO)
    expect(r.verdict.level).not.toBe('bad')
  })

  test('processedOilBlend_isWarned', () => {
    const text = [
      '营养成分表',
      '项目 每100g NRV%',
      '能量 2300kJ 27%',
      '蛋白质 5g 8%',
      '脂肪 30g 50%',
      '碳水化合物 60g 20%',
      '钠 200mg 10%',
      '配料：小麦粉、植脂末、白砂糖'
    ].join('\n')
    const r = Analyzer.analyze(LabelParser.parse(text))
    const fat = r.warnings.find((warning) => warning.key === 'fat')!
    expect(fat.severity, '含植脂末的加工油脂应给警告').toBe(Severity.WARN)
  })

  test('stapleFood_highCarbRatioIsNormal', () => {
    const text = [
      '营养成分表',
      '项目 每100g NRV%',
      '能量 970kJ 12%',
      '蛋白质 7.0g 12%',
      '脂肪 1.1g 2%',
      '碳水化合物 47.0g 16%',
      '钠 160mg 8%'
    ].join('\n')
    const r = Analyzer.analyze(LabelParser.parse(text))
    const carb = r.energy.checks.find((check) => check.key === 'carb')!
    expect(carb.severity).toBe('good')
    expect(carb.msg).toContain('主食')
  })
})

import { describe, expect, test } from 'vitest'
import { AiLabelText } from './AiLabelText'
import { Analyzer } from './Analyzer'
import { IngredientParser } from './IngredientParser'
import { LabelParser } from './LabelParser'

function row(k: string, n: string, v: string, u: string, nrv = ''): AiLabelText.Row {
  return { key: k, name: n, value: v, unit: u, nrv }
}

function expectClose(actual: number | undefined, expected: number, delta: number): void {
  expect(actual).toBeDefined()
  expect(Math.abs(actual! - expected)).toBeLessThanOrEqual(delta)
}

describe('AiLabelText', () => {
  test('visionRows_parseToSameNutrients', () => {
    // godiva 实测：AI 读出的营养表（本地 OCR 在这张双栏图上全错）
    const text = AiLabelText.nutritionText('每100克', [
      row('energy', '能量', '2411', 'kJ', '29'),
      row('protein', '蛋白质', '7.6', 'g', '13'),
      row('fat', '脂肪', '39.5', 'g', '66'),
      row('saturatedFat', '饱和脂肪', '21.0', 'g', '105'),
      row('carb', '碳水化合物', '47.9', 'g', '16'),
      row('sugar', '糖', '40.2', 'g', ''),
      row('sodium', '钠', '85', 'mg', '4')
    ])
    const r = Analyzer.analyze(LabelParser.parse(text))
    expect(r.ok).toBe(true)
    expectClose(r.per100['energy'], 2411.0, 0.5)
    expectClose(r.per100['fat'], 39.5, 0.01)
    expectClose(r.per100['saturatedFat'], 21.0, 0.01)
    expectClose(r.per100['sugar'], 40.2, 0.01)
    expectClose(r.per100['sodium'], 85.0, 0.5)
  })

  test('perServingBasis_andChineseUnits', () => {
    const text = AiLabelText.nutritionText('每份(30克)', [
      row('energy', '能量', '500', '千焦'),
      row('protein', '蛋白质', '3', '克'),
      row('sodium', '钠', '120', '毫克'),
      row('vitaminD', '维生素D', '2.5', '微克')
    ])
    expect(text.includes('每份(30g)')).toBe(true)
    const r = Analyzer.analyze(LabelParser.parse(text))
    expect(r.ok).toBe(true)
    expectClose(r.per100['protein'], 10.0, 0.1)
    expectClose(r.per100['sodium'], 400.0, 1.0)
  })

  test('ingredientRaw_isParsed', () => {
    const raw = '白砂糖，可可脂，全脂乳粉，可液块，乳化剂（大豆磷脂），食用香精'
    const a = IngredientParser.parse(AiLabelText.ingredientText(raw))
    expect(a.ok).toBe(true)
    expect(a.items[0]!.text).toBe('白砂糖')
    expect(a.items.length).toBe(6)
    // 糖排第一只提醒适量
    expect(a.insights.level).toBe('warn')
  })

  test('thousandsSeparators_areNotReadAsDecimals', () => {
    // 中文标签习惯写「钠 1,200mg」「能量 2,150kJ」；逗号是千分位，不能当小数点
    const text = AiLabelText.nutritionText('每100g', [
      row('energy', '能量', '2,150', 'kJ', '26'),
      row('sodium', '钠', '1,200', 'mg', '60')
    ])
    const r = Analyzer.analyze(LabelParser.parse(text))
    expect(r.ok).toBe(true)
    expectClose(r.per100['energy'], 2150.0, 0.5)
    expectClose(r.per100['sodium'], 1200.0, 0.5)
  })

  test('emptyValues_skipped', () => {
    const text = AiLabelText.nutritionText('每100g', [
      row('transFat', '反式脂肪', '', 'g'),
      row('energy', '能量', '100', 'kJ')
    ])
    expect(text.includes('反式')).toBe(false)
  })
})

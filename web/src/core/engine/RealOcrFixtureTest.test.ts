import { describe, expect, test } from 'vitest'
// @ts-expect-error -- web 不依赖 @types/node；Vitest 在 Node 中运行，运行时存在。
import { readFileSync } from 'node:fs'
import { IngredientParser } from './IngredientParser'
import type { IngredientAnalysis } from './IngredientParser'
import { LabelParser } from './LabelParser'
import type { ParsedLabel } from './Models'

/**
 * 真实包装照片的本地 OCR 文本（桌面端与 App 同款 det/rec 模型 + 同样的后处理，
 * rec 宽度动态、竖长框按邻列切分）。rows = 按行重组，cols = 按列重组；
 * App 用 plausibilityScore / quickScore 在两者中挑一个。期望值取自 AI 看图识别的结果。
 */
function fx(n: string): string {
  return readFileSync(
    new URL(`../../../../android/engine/src/test/resources/ocr/${n}`, import.meta.url),
    'utf8'
  )
}

/** 模拟 OnnxOcrEngine.chooseText 的营养表候选选择。 */
function nutrition(img: string): ParsedLabel {
  const row = LabelParser.parse(fx(`w2400_${img}_rows.txt`))
  const col = LabelParser.parse(fx(`w2400_${img}_cols.txt`))
  return LabelParser.plausibilityScore(col) > LabelParser.plausibilityScore(row) ? col : row
}

function ingredients(img: string): IngredientAnalysis {
  const row = fx(`w2400_${img}_rows.txt`)
  const col = fx(`w2400_${img}_cols.txt`)
  return IngredientParser.parse(
    IngredientParser.quickScore(col) > IngredientParser.quickScore(row) ? col : row
  )
}

function names(a: IngredientAnalysis): string[] {
  return a.items.map((it) => it.text)
}

describe('RealOcrFixture', () => {
  test('godiva_twoColumnTable_notMispaired', () => {
    const p = nutrition('godiva')
    expect(p.nutrients['energy']).toBe(2411.0)
    expect(p.nutrients['protein']).toBe(8.5)
    expect(p.nutrients['fat']).toBe(37.5)
    expect(p.nutrients['carb']).toBe(51.7)
    expect(p.nutrients['sodium']).toBe(151.0)
    // 按列重组的候选（能量=8、碳水=2411、钠=8500）必须被判为不可信
    expect(LabelParser.plausibilityScore(LabelParser.parse(fx('w2400_godiva_cols.txt')))).toBe(0)
  })

  test('godiva_ingredients', () => {
    const n = names(ingredients('godiva'))
    expect(n.length).toBe(15)
    expect(n[0]).toBe('白砂糖')
    expect(n).toContain('麦芽糊精') // 跨行「麦芽 / 糊精」已接回
    expect(n.some((it) => it === '食用' || it === '盐')).toBe(false)
  })

  test('mooncake_sugarAndSodium_fromMergedNameColumn', () => {
    const p = nutrition('mooncake')
    expect(p.nutrients['energy']).toBe(1384.0)
    expect(p.nutrients['saturatedFat']).toBe(2.8)
    expect(p.nutrients['carb']).toBe(62.7)
    expect(p.nutrients['sugar']).toBe(31.5)
    expect(p.nutrients['sodium']).toBe(80.0)
  })

  test('mooncake_longIngredientLines', () => {
    const a = ingredients('mooncake')
    const n = names(a)
    expect(n.length).toBeGreaterThanOrEqual(20)
    expect(n).toContain('食用小麦淀粉')
    expect(n.includes('山梨酸钾') && n.includes('柠檬酸') && n.includes('食用香精')).toBe(true)
    expect(n.some((it) => it.includes('水果馅') || it.includes('致敏'))).toBe(false)
    expect(a.additives.some((it) => it.name.includes('山梨酸'))).toBe(true)
  })

  test('tuna_ingredientBlockStopsAtNote', () => {
    const p = nutrition('tuna')
    expect(p.nutrients['energy']).toBe(2150.0)
    expect(p.nutrients['sodium']).toBe(804.0)
    expect(p.nutrients['sugar']).toBe(23.9)
    const n = names(ingredients('tuna'))
    expect(n[0]).toBe('小麦粉')
    expect(n[n.length - 1]).toBe('碳酸氢钠')
    expect(n).toContain('干贝复合调味料')
    expect(
      n.some((it) => it.includes('过敏') || it.includes('花生') || it === '料' || it === '碳')
    ).toBe(false)
  })

  test('bread_wrappedWordsJoined', () => {
    const n = names(ingredients('bread'))
    expect(n).toEqual([
      '小麦粉',
      '水',
      '酸面团',
      '酵母',
      '特级初榨橄榄油1.34%',
      '食用盐',
      '小麦麦芽粉（实际以包装信息为准）'
    ])
    expect(nutrition('bread').nutrients['sodium']).toBe(497.0)
  })

  test('shrimp_nutritionOnly', () => {
    const p = nutrition('shrimp')
    expect(p.nutrients['energy']).toBe(281.0)
    expect(p.nutrients['sodium']).toBe(230.0)
    expect(p.nutrients['carb']).toBe(0.0)
    expect(ingredients('shrimp').ok).toBe(false)
  })

  test('hema_noRegression', () => {
    expect(Object.keys(nutrition('beet').nutrients).length).toBe(9)
    expect(Object.keys(nutrition('turmeric').nutrients).length).toBeGreaterThanOrEqual(10)
    expect(Object.keys(nutrition('kale').nutrients).length).toBeGreaterThanOrEqual(10)
    expect(Object.keys(nutrition('cocoa').nutrients).length).toBeGreaterThanOrEqual(10)
    expect(nutrition('turmeric').nutrients['sodium']).toBe(10.0)
    expect(nutrition('cocoa').nutrients['sodium']).toBe(22.0)
    expect(names(ingredients('beet'))).toEqual(['甜菜根'])
    expect(names(ingredients('turmeric')).length).toBe(6)
    expect(names(ingredients('kale'))).toEqual(['羽衣甘蓝'])
    expect(names(ingredients('cocoa'))).toEqual(['可可豆'])
  })
})

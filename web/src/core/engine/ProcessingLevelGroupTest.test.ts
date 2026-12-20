import { describe, expect, test } from 'vitest'
import { NovaGroup, ProcessingLevel } from './ProcessingLevel'

function assess(text: string, additives: string[] = []) {
  return ProcessingLevel.assess(text, additives)
}

describe('ProcessingLevelGroup', () => {
  test('multiIngredientProductWithoutMarkersIsAtLeastProcessed', () => {
    const f = assess('配料：黑米、黑豆、黑芝麻、黑糖、核桃、红枣、桑葚、燕麦、山药、莲子、枸杞')
    expect(f.group).toBe(NovaGroup.THREE)
    expect(f.insufficient).toBe(false)
  })

  test('cookingIngredientsInsideAProductDoNotMakeItGroupTwo', () => {
    expect(assess('配料：小麦粉、植物油、白砂糖').group).toBe(NovaGroup.THREE)
    expect(assess('配料：花生、食用盐').group).toBe(NovaGroup.THREE)
    expect(assess('配料：复合调味料（白砂糖、食用盐）').group).toBe(NovaGroup.THREE)
  })

  test('singleRawFoodIsGroupOne', () => {
    for (const text of ['配料：生牛乳', '配料：燕麦', '配料：水', '配料：牛油果']) {
      expect(assess(text).group, text).toBe(NovaGroup.ONE)
    }
  })

  test('singleCookingIngredientIsGroupTwo', () => {
    for (const text of ['配料：白砂糖', '配料：食用盐', '配料：特级初榨橄榄油', '配料：小麦粉', '配料：盐']) {
      expect(assess(text).group, text).toBe(NovaGroup.TWO)
    }
  })

  test('singleIngredientWithAdditiveIsNotUnprocessed', () => {
    expect(assess('配料：果汁', ['维生素C']).group).toBe(NovaGroup.THREE)
  })

  test('markersStillDecideUltraProcessed', () => {
    const f = assess('配料：水、白砂糖、阿斯巴甜、柠檬黄、食用香精')
    expect(f.group).toBe(NovaGroup.FOUR)
    expect(f.insufficient).toBe(false)
  })

  test('unreadableIngredientTextIsMarkedInsufficient', () => {
    const cases = [
      '',
      '   ',
      '配料：',
      '配料：。、',
      '料',
      '配料：123',
      '配料：黑米 黑豆 黑芝麻 黑糖 核桃',
      '配料：黑米黑豆黑芝麻黑糖核桃红枣桑葚燕麦山药莲子枸杞'
    ]
    for (const text of cases) {
      const f = assess(text)
      expect(f.insufficient, `应判为依据不足：「${text}」得到 ${f.group}`).toBe(true)
      expect(f.detail.includes('配料信息不足，无法判断')).toBe(true)
      expect(f.group !== NovaGroup.ONE && f.group !== NovaGroup.TWO, '依据不足不给绿色分组').toBe(true)
    }
  })
})

/** 对应 Kotlin `HealthRulesTest.kt` 中的 `ProcessingLevelTest`。 */
describe('ProcessingLevelTest', () => {
  test('long industrial ingredient list is ultra processed', () => {
    const r = ProcessingLevel.assess(
      '小麦粉，白砂糖，植物油，全脂乳粉，麦芽糊精，食用盐，香精，单硬脂酸甘油酯，碳酸氢钠，柠檬酸'
    )
    expect(r.group).toBe(NovaGroup.FOUR)
    expect(r.markers).toContain('乳化剂')
    expect(r.markers).toContain('香精香料')
  })

  test('single additive is processed not ultra', () => {
    const r = ProcessingLevel.assess('高粱，水，食用盐，焦糖色')
    expect(r.group).toBe(NovaGroup.THREE)
  })

  test('single food is one and multi ingredient product is at least three', () => {
    const one = ProcessingLevel.assess('菠菜')
    expect(one.group).toBe(NovaGroup.ONE)
    const three = ProcessingLevel.assess('小麦粉，饮用水，食用盐')
    expect(three.group).toBe(NovaGroup.THREE)
  })

  test('empty ingredients does not guess', () => {
    const r = ProcessingLevel.assess('')
    expect(r.insufficient).toBe(true)
    expect(r.detail.includes('无法判断')).toBe(true)
  })
})

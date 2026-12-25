import { describe, expect, test } from 'vitest'
import { DietFood, DietMeal, DietStatus } from './DietQuality'
import { GlycemicAdvice, GlycemicFood, GlycemicGrade, GlycemicIndex } from './GlycemicIndex'
import { GlycemicRules } from './GlycemicRules'

describe('GlycemicIndexTest', () => {
  test('grade boundaries follow cnss 018', () => {
    expect(GlycemicGrade.of(55.0)).toEqual(GlycemicGrade.LOW)
    expect(GlycemicGrade.of(55.1)).toEqual(GlycemicGrade.MEDIUM)
    expect(GlycemicGrade.of(70.0)).toEqual(GlycemicGrade.MEDIUM)
    expect(GlycemicGrade.of(70.1)).toEqual(GlycemicGrade.HIGH)
    expect(GlycemicGrade.of(1.0)).toEqual(GlycemicGrade.LOW)
  })

  test('find prefers precise dish over generic staple', () => {
    expect(GlycemicIndex.find('米饭+鱼')?.gi).toBe(37.0)
    expect(GlycemicIndex.find('一碗白米饭')?.gi).toBe(90.0)
    expect(GlycemicIndex.find('土豆泥')?.gi).toBe(87.0)
    expect(GlycemicIndex.find('土豆')?.gi).toBe(66.0)
    expect(GlycemicIndex.find('蒸红薯')?.gi).toBe(77.0)
  })

  test('find returns null instead of guessing', () => {
    expect(GlycemicIndex.find('八宝粥')).toBeNull()
    expect(GlycemicIndex.find('不知道是什么')).toBeNull()
    expect(GlycemicIndex.find('')).toBeNull()
  })

  test('search matches name alias category and note', () => {
    expect(GlycemicIndex.search('土豆').some((it) => it.id === 'potato_boiled')).toBe(true)
    expect(GlycemicIndex.search('水果').every((it) => it.category === GlycemicIndex.CATEGORY_FRUIT)).toBe(true)
    expect(GlycemicIndex.search('糙米').some((it) => it.id === 'rice_brown')).toBe(true)
    const all = GlycemicIndex.search('')
    expect(all.length).toBe(GlycemicIndex.entries.length)
    expect(all).toEqual(GlycemicIndex.sortForDisplay(GlycemicIndex.entries))
    // 常用食物排在前面：白米饭比黑米饭更常查。
    expect(all.findIndex((it) => it.id === 'rice_japonica')).toBeLessThan(
      all.findIndex((it) => it.id === 'rice_black'),
    )
  })

  test('entries have unique ids and valid categories', () => {
    const ids = GlycemicIndex.entries.map((it) => it.id)
    expect(new Set(ids).size).toBe(ids.length)
    expect(GlycemicIndex.entries.length).toBeGreaterThan(0)
    expect(GlycemicIndex.entries.every((it) => it.gi > 0.0 && it.gi <= 110.0)).toBe(true)
    expect(GlycemicIndex.entries.every((it) => GlycemicIndex.categories.includes(it.category))).toBe(true)
    expect(GlycemicIndex.byId('rice_japonica')).not.toBeNull()
  })

  test('formatGi keeps one decimal only when needed', () => {
    expect(GlycemicIndex.formatGi(90.0)).toBe('90')
    expect(GlycemicIndex.formatGi(27.6)).toBe('27.6')
  })

  function meal(foods: Array<[string, string]>, cooking: string | null = null): DietMeal {
    return DietMeal(
      '午餐',
      0,
      foods.map(([name, category]) => DietFood(name, category, new Set(), cooking)),
    )
  }

  test('empty day is info without findings', () => {
    const f = GlycemicRules.assess([])
    expect(f.status).toBe(DietStatus.INFO)
    expect(f.detail).toContain('还没有记录')
  })

  test('sugary drink alone is info even with low gi', () => {
    const f = GlycemicRules.assess([meal([['可乐', '饮料']])])
    expect(f.status).toBe(DietStatus.INFO)
    expect(f.detail).toContain('升糖负担')
  })

  test('deep fried high gi staple is warn and mentions cooking', () => {
    // CookingMethod.DEEP_FRIED.key
    const f = GlycemicRules.assess([
      meal([['大米饭', '主食'], ['馒头', '主食']], 'fried'),
    ])
    expect(f.status).toBe(DietStatus.WARN)
    expect(f.detail).toContain('油炸')
  })
})

describe('GlycemicAdviceTest', () => {
  test('advice follows category and grade', () => {
    const rice = GlycemicIndex.byId('rice_japonica')!
    expect(GlycemicAdvice.swap(rice)).toContain('糙米')

    const melon = GlycemicIndex.byId('watermelon')!
    expect(GlycemicAdvice.swap(melon).includes('份量') || GlycemicAdvice.swap(melon).includes('少吃')).toBe(true)

    const cola = GlycemicIndex.byId('cola')!
    expect(GlycemicAdvice.swap(cola)).toContain('水')

    const tofu = GlycemicIndex.byId('tofu')!
    expect(GlycemicAdvice.swap(tofu)).toContain('总量')
  })

  test('display sort keeps popular foods first and gi ascending within group', () => {
    const grains = GlycemicIndex.byCategory(GlycemicIndex.CATEGORY_GRAIN)
    // 最常查的四种主食排在最前，这一层内部按 GI 升序。
    expect(grains.slice(0, 4).map((it) => it.id)).toEqual([
      'noodle_thin',
      'congee_rice',
      'mantou',
      'rice_japonica',
    ])
    // 没有常用度加权的条目，按 GI 升序排列。
    const popular = new Set([
      'rice_japonica', 'mantou', 'congee_rice', 'noodle_thin', 'rice_indica',
      'bread_white', 'bread_whole', 'oats_porridge', 'rice_glutinous',
      'noodle_dried', 'corn_sweet', 'soda_cracker',
    ])
    const rest = grains.filter((it) => !popular.has(it.id)).map((it) => it.gi)
    expect(rest).toEqual(rest.slice().sort((a, b) => a - b))
  })

  test('extras are merged and shadow duplicate names', () => {
    const extra = GlycemicFood(
      'ai_changfen',
      '肠粉',
      GlycemicIndex.CATEGORY_GRAIN,
      78.0,
      '米浆蒸制',
      [],
      'AI 联网补充',
    )
    const clash = GlycemicFood(
      'ai_rice_clash',
      '米饭',
      GlycemicIndex.CATEGORY_GRAIN,
      1.0,
      '',
      [],
      'AI 联网补充',
    )
    try {
      GlycemicIndex.setExtras([extra, clash])
      expect(GlycemicIndex.find('半份肠粉')?.gi ?? 0.0).toBeCloseTo(78.0, 3)
      expect(GlycemicIndex.find('肠粉')?.source).toBe('AI 联网补充')
      // 与内置同名时以内置为准，避免两套数值互相打架
      expect(GlycemicIndex.find('米饭')?.gi ?? 0.0).toBeCloseTo(90.0, 3)
      expect(GlycemicIndex.search('肠粉').length).toBeGreaterThan(0)
    } finally {
      GlycemicIndex.setExtras([])
    }
    expect(GlycemicIndex.find('肠粉')).toBeNull()
  })

  test('所有内置升糖食物及 AI 补充兜底均有对应缩略图文件', () => {
    const foodAssets = new Set(Object.keys(import.meta.glob('/public/foods/*.jpg')))
    const vegAssets = new Set(Object.keys(import.meta.glob('/public/vegetables/*.jpg')))
    const allAssets = new Set([...foodAssets, ...vegAssets])
    for (const food of GlycemicIndex.entries) {
      const url = GlycemicIndex.imageUrl(food)
      expect(allAssets.has(`/public${url}`), `缺少 GI 食物图片：/public${url} (${food.id})`).toBe(true)
    }
    const customUrl = GlycemicIndex.imageUrl('ai_custom_unknown')
    expect(customUrl).toBe('/foods/custom_default.jpg')
    expect(allAssets.has(`/public${customUrl}`)).toBe(true)
  })
})

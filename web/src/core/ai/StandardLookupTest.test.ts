import { describe, expect, test } from 'vitest'
import { StandardLookup } from './StandardLookup'

describe('StandardLookup', () => {
  test('parsesWuchangRiceStandard', () => {
    const json = `{"standards":[{"code":"GB/T 19266","year":"2008","title":"五常大米","category":"粮油","kind":"推荐性国家标准","scope":"适用于五常大米","key_points":["碎米率 ≤15%"],"grades":"","how_to_pick":"认准五常产地","related":["GB/T 1354"],"sources":["食品伙伴网目录"],"pending":"限值待核对"}]}`
    const list = StandardLookup.parse(json)
    expect(list.length).toBe(1)
    const s = list[0]
    expect(s.code).toBe('GB/T 19266')
    expect(s.year).toBe('2008')
    expect(s.title).toBe('五常大米')
    expect(s.category).toBe('粮油')
    expect(s.keyPoints).toEqual(['碎米率 ≤15%'])
    expect(s.pending).toBe('限值待核对')
  })

  test('normalizesCodeAndDropsInvalid', () => {
    const json = `{"standards":[{"code":"GBT 19266","year":"2008","title":"五常大米","category":"粮油","kind":"推荐性国家标准","scope":"适用","key_points":[]},{"code":"不是标准号","title":"坏","category":"其他","scope":"x"},{"code":"GB 2762","title":"","category":"污染物与限量","scope":"全国"}]}`
    const list = StandardLookup.parse(json)
    expect(list.length).toBe(1)
    expect(list[0].code).toBe('GB/T 19266')
  })

  test('emptyOrMalformedReturnsEmpty', () => {
    expect(StandardLookup.parse('').length).toBe(0)
    expect(StandardLookup.parse('not json').length).toBe(0)
    expect(StandardLookup.parse('{"standards":[]}').length).toBe(0)
  })

  test('extractsJsonFromProse', () => {
    const text = `查到了：\n{"standards":[{"code":"GB 28050","year":"2025","title":"预包装食品营养标签通则","category":"标签与声称","kind":"强制性国家标准","scope":"预包装食品","key_points":["能量标示"]}]}`
    const list = StandardLookup.parse(text)
    expect(list.length).toBe(1)
    expect(list[0].code).toBe('GB 28050')
  })
})

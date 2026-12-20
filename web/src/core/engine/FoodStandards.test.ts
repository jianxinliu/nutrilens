import { describe, expect, test } from 'vitest'
import { FoodStandardLibrary } from './FoodStandards'

describe('FoodStandardLibrary', () => {
  test('catalog has unique codes and complete entries', () => {
    const all = FoodStandardLibrary.all
    expect(all.length, `expected at least 40 standards, got ${all.length}`).toBeGreaterThanOrEqual(40)
    const keys = all.map((it) => FoodStandardLibrary.normalize(it.code))
    expect(new Set(keys).size, 'duplicate standard codes').toBe(keys.length)
    for (const it of all) {
      expect(it.title.trim().length, `title blank: ${it.code}`).toBeGreaterThan(0)
      expect(it.scope.trim().length, `scope blank: ${it.code}`).toBeGreaterThan(0)
      expect(it.sources.length, `sources empty: ${it.code}`).toBeGreaterThan(0)
    }
  })

  test('extracts codes from label text with year and spacing variants', () => {
    const codes = FoodStandardLibrary.extractCodes(
      '产品标准代号：GB25190-2010  执行标准 GB/T 1354'
    )
    expect(
      codes.some(
        (it) => FoodStandardLibrary.normalize(it) === FoodStandardLibrary.normalize('GB 25190')
      )
    ).toBe(true)
    expect(
      codes.some(
        (it) => FoodStandardLibrary.normalize(it) === FoodStandardLibrary.normalize('GB/T 1354')
      )
    ).toBe(true)
  })

  test('byCode and matchLabel resolve known standards', () => {
    expect(FoodStandardLibrary.byCode('GB 25190-2010')).not.toBeNull()
    expect(FoodStandardLibrary.byCode('gb2717')).not.toBeNull()
    const hits = FoodStandardLibrary.matchLabel('执行标准：GB 2717-2018')
    expect(hits[0].code).toBe('GB 2717')
  })

  test('search finds by category words and code', () => {
    expect(FoodStandardLibrary.search('酱油').some((it) => it.code === 'GB 2717')).toBe(true)
    expect(FoodStandardLibrary.search('25190').some((it) => it.code === 'GB 25190')).toBe(true)
  })

  test('enterprise standards get an explanation and unknown codes return null', () => {
    expect(FoodStandardLibrary.enterpriseNote('Q/ABC 0001S-2023')).not.toBeNull()
    expect(FoodStandardLibrary.byCode('GB 99999')).toBeNull()
  })

  test('browse categories cover every standard exactly once', () => {
    const cats = FoodStandardLibrary.browseCategories.slice(1)
    const mapped = FoodStandardLibrary.all.map((it) => FoodStandardLibrary.browseCategory(it))
    const unknown = Array.from(new Set(mapped.filter((it) => !cats.includes(it))))
    expect(mapped.every((it) => cats.includes(it)), 'unknown browse category: ' + unknown).toBe(
      true
    )
    expect(
      cats.reduce((sum, it) => sum + FoodStandardLibrary.byCategory(it).length, 0)
    ).toBe(FoodStandardLibrary.all.length)
    expect(FoodStandardLibrary.byCategory('乳制品').some((it) => it.code === 'GB 25190')).toBe(
      true
    )
  })
})

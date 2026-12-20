import { afterEach, describe, expect, test } from 'vitest'
import { FoodStandard, FoodStandardLibrary } from './FoodStandards'

describe('FoodStandardLibrary extras', () => {
  const extra = FoodStandard({
    code: 'GB/T 19266',
    year: '2008',
    title: '地理标志产品 五常大米',
    category: '主食',
    kind: '推荐性国家标准',
    scope: '五常大米的地理标志产品要求。',
    keyPoints: ['限定产区为黑龙江省五常市', '直链淀粉 15%–20%'],
    pending: '由 AI 联网补充'
  })

  afterEach(() => {
    FoodStandardLibrary.setExtras([])
  })

  test('extrasParticipateInLookupAndSearch', () => {
    const before = FoodStandardLibrary.all.length
    FoodStandardLibrary.setExtras([extra])
    expect(FoodStandardLibrary.all.length).toBe(before + 1)
    expect(FoodStandardLibrary.byCode('gbt 19266')).not.toBeNull()
    expect(FoodStandardLibrary.search('五常').some((it) => it.code === 'GB/T 19266')).toBe(true)
    expect(FoodStandardLibrary.isExtra('GB/T 19266')).toBe(true)
    expect(FoodStandardLibrary.isExtra('GB 25190')).toBe(false)
  })

  test('extrasCanBeReplacedAndCleared', () => {
    FoodStandardLibrary.setExtras([extra])
    FoodStandardLibrary.setExtras([])
    expect(FoodStandardLibrary.byCode('GB/T 19266')).toBeNull()
    expect(FoodStandardLibrary.isExtra('GB/T 19266')).toBe(false)
  })

  test('validatesStandardCodes', () => {
    expect(FoodStandardLibrary.isValidCode('GB 25190')).toBe(true)
    expect(FoodStandardLibrary.isValidCode('GB/T 1354-2018')).toBe(true)
    expect(FoodStandardLibrary.isValidCode('DBS52/056')).toBe(true)
    expect(FoodStandardLibrary.isValidCode('随便写的')).toBe(false)
  })
})

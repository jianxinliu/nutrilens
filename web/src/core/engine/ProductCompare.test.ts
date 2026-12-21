import { describe, expect, test } from 'vitest'
import type { HistoryEntity } from '../data/Entities'
import { ProductCompare } from './ProductCompare'

function makeHistory(overrides: Partial<HistoryEntity>): HistoryEntity {
  return {
    id: 1,
    createdAt: 1000,
    title: '示例商品',
    rawText: '',
    verdictLevel: 'ok',
    verdictTitle: '大体可以',
    verdictSummary: '',
    energyKJ: 800,
    sodiumMg: 200,
    sugarG: 5,
    imagePath: null,
    kind: 'nutrition',
    subtitle: '',
    isSample: false,
    source: '',
    ...overrides,
  }
}

describe('ProductCompare', () => {
  test('低糖低钠且结论更优的商品胜出', () => {
    const a = makeHistory({ id: 1, title: '无糖酸奶', verdictLevel: 'good', verdictTitle: '比较均衡', sugarG: 3.5, sodiumMg: 60 })
    const b = makeHistory({ id: 2, title: '风味酸奶', verdictLevel: 'warn', verdictTitle: '适量就好', sugarG: 14, sodiumMg: 180 })
    const res = ProductCompare.compare(a, b)
    expect(res.winner).toBe('a')
    expect(res.headline).toContain('无糖酸奶')
    expect(res.summary).toContain('糖更低')
    expect(res.summary).toContain('钠更低')
  })

  test('旗鼓相当时给出各有侧重结论', () => {
    const a = makeHistory({ id: 1, title: 'A款', verdictLevel: 'ok', sugarG: 4, sodiumMg: 500 })
    const b = makeHistory({ id: 2, title: 'B款', verdictLevel: 'ok', sugarG: 12, sodiumMg: 100 })
    const res = ProductCompare.compare(a, b)
    expect(res.winner).toBe('tie')
    expect(res.headline).toContain('各有侧重')
  })
})

import { describe, expect, test } from 'vitest'
import { AiPricing, AiUsage } from './AiPricing'

/** 与 Kotlin 测试的 Calendar(Asia/Shanghai) 相同：按北京时间字段取毫秒。 */
function beijing(y: number, m: number, d: number, h: number, min = 0): number {
  return Date.UTC(y, m - 1, d, h, min) - 8 * 60 * 60 * 1000
}

function expectDelta(actual: number | null, expected: number, delta = 1e-9): void {
  expect(actual).not.toBeNull()
  expect(Math.abs((actual as number) - expected)).toBeLessThanOrEqual(delta)
}

describe('AiPricing', () => {
  test('peakHours_beijingWeekdays', () => {
    expect(AiPricing.isPeak(beijing(2026, 11, 2, 10))).toBe(true) // 周一 10:00
    expect(AiPricing.isPeak(beijing(2026, 11, 2, 17, 59))).toBe(true)
    expect(AiPricing.isPeak(beijing(2026, 11, 2, 12, 30))).toBe(false)
    expect(AiPricing.isPeak(beijing(2026, 11, 2, 18))).toBe(false)
    expect(AiPricing.isPeak(beijing(2026, 11, 1, 10))).toBe(false) // 周日
  })

  test('flashCost_peakAndIdle', () => {
    const u = AiUsage.of({
      requests: 1,
      promptTokens: 1_000_000,
      cacheHitTokens: 500_000,
      cacheMissTokens: 500_000,
      completionTokens: 1_000_000
    })
    // 高峰：0.5*0.04 + 0.5*2 + 1*8 = 9.02
    expectDelta(AiPricing.costYuan('deepseek-flash', true, u, beijing(2026, 11, 2, 10)), 9.02)
    expectDelta(AiPricing.costYuan('deepseek-flash', true, u, beijing(2026, 11, 2, 20)), 4.51)
  })

  test('toolCalls_andMissingCacheSplit', () => {
    const u = AiUsage.of({ requests: 1, promptTokens: 1000, completionTokens: 0, searchCalls: 2, fetchCalls: 1 })
    // 没有命中拆分 → 全部按未命中：1000 * 2 / 1e6 = 0.002（高峰），检索 3 * 0.005
    expectDelta(AiPricing.costYuan('deepseek-chat', true, u, beijing(2026, 11, 2, 10)), 0.002 + 0.015)
  })

  test('unknownProvider_hasNoPrice', () => {
    expect(AiPricing.costYuan('gpt-4o-mini', false, AiUsage.of({ promptTokens: 100 }), 0)).toBeNull()
    expectDelta(AiPricing.rateFor('deepseek-v4-pro', true)!.output, 27.0)
  })
})

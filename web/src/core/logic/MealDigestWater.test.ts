/**
 * [INPUT]: 依赖 ./MealDigest
 * [OUTPUT]: 无导出；仅饮水与空输入摘要 2 个用例（对应 Android MealDigestWaterTest.kt）
 * [POS]: MealDigest 在只有饮水记录时不产生空摘要的单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { MealDigest } from './MealDigest'

describe('MealDigestWaterTest', () => {
  test('waterOnlyProducesDigest', () => {
    const text = MealDigest.digest([], 750)

    expect(text).toContain('今日暂未记录餐食')
    expect(text).toContain('750 ml')
  })

  test('noMealsNoWaterIsEmpty', () => {
    expect(MealDigest.digest([], 0)).toBe('')
  })
})

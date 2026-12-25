import { describe, expect, test } from 'vitest'
import { ConsultStarters } from './ConsultStarters'

/** 本地时区的固定时刻，对齐 Kotlin 测试里 Calendar.getInstance 的 2026-11-04。 */
function at(hour: number): number {
  return new Date(2026, 10, 4, hour, 0, 0, 0).getTime()
}

describe('ConsultStarters', () => {
  test('fallsBackToTimeOfDayQuestionsWhenNoData', () => {
    const morning = ConsultStarters.build([], 0, [], null, at(8))
    expect(morning).toHaveLength(3)
    expect(morning.some((s) => s.includes('早餐'))).toBe(true)

    const night = ConsultStarters.build([], 0, [], null, at(23))
    expect(night).toHaveLength(3)
    expect(night.some((s) => s.includes('夜') || s.includes('睡') || s.includes('晚上'))).toBe(true)
  })

  test('mealHintFollowsTimeOfDay', () => {
    const noon = ConsultStarters.build([], 1, [], null, at(12))
    expect(noon.some((s) => s.includes('晚餐'))).toBe(true)
    const morning = ConsultStarters.build([], 1, [], null, at(8))
    expect(morning.some((s) => s.includes('午餐'))).toBe(true)
  })

  test('usesRecentScanAndMeals', () => {
    const list = ConsultStarters.build(['每日坚果混合装'], 2, [], null)
    expect(list[0]).toContain('每日坚果')
    expect(list.some((s) => s.includes('2 餐'))).toBe(true)
    expect(list).toHaveLength(3)
  })

  test('skipsNonFoodScanTitles', () => {
    const list = ConsultStarters.build(['营养成分表', '配料表', '每日坚果混合装'], 0, [], null, at(8))
    expect(list.some((s) => s.includes('营养成分表') || s.includes('配料表'))).toBe(false)
    expect(list.some((s) => s.includes('每日坚果'))).toBe(true)
  })

  test('usesGoalAndHealthMemories', () => {
    const list = ConsultStarters.build([], 1, ['目标：减脂', '高血压，需要少盐'], null)
    expect(list.some((s) => s.includes('减脂'))).toBe(true)
    expect(list.some((s) => s.includes('高血压'))).toBe(true)
    expect(list).toHaveLength(3)
    expect(new Set(list).size).toBe(3)
  })

  test('neverExceedsThreeAndKeepsDistinctItems', () => {
    const list = ConsultStarters.build(['全脂纯牛奶'], 3, ['目标：增肌', '乳糖不耐受'], '儿童含糖饮料选择')
    expect(list).toHaveLength(3)
    expect(new Set(list).size).toBe(list.length)
  })

  test('shuffleVariantRotatesFreshQuestions', () => {
    const first = ConsultStarters.build([], 0, [], null, at(12), null, 0)
    const second = ConsultStarters.build([], 0, [], null, at(12), null, 1)
    expect(first).toHaveLength(3)
    expect(second).toHaveLength(3)
    expect(second.join('|')).not.toBe(first.join('|'))
  })
})

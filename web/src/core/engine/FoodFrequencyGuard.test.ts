import { describe, expect, test } from 'vitest'
import { DietFood, FoodTag } from './DietQuality'
import { FoodFrequencyGuard, type FrequencyMealSample } from './FoodFrequencyGuard'

describe('FoodFrequencyGuard', () => {
  test('偶发吃一次解馋食物不触发习惯告警，计入偶尝', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-20', foods: [DietFood('奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
      { dateKey: '2026-12-21', foods: [DietFood('西兰花', '蔬菜'), DietFood('清蒸鲈鱼', '肉蛋')] },
      { dateKey: '2026-12-22', foods: [DietFood('嫩豆腐', '蛋奶豆'), DietFood('菠菜', '蔬菜')] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-22', month: 12 })
    expect(report.habitAlerts).toHaveLength(0)
    expect(report.occasionalIndulgenceCount).toBe(1)
    expect(report.generousHits.map((g) => g.name)).toEqual(expect.arrayContaining(['西兰花', '清蒸鲈鱼', '嫩豆腐', '菠菜']))
  })

  test('高糖/油炸/加工肉连续 2 天或近 7 天 >=3 次触发习惯提醒并附美味替代', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-20', foods: [DietFood('珍珠奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
      { dateKey: '2026-12-21', foods: [DietFood('珍珠奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
      { dateKey: '2026-12-22', foods: [DietFood('炸鸡', '肉蛋', new Set([FoodTag.FRIED]), 'fried')] },
      { dateKey: '2026-12-24', foods: [DietFood('炸鸡', '肉蛋', new Set([FoodTag.FRIED]), 'fried')] },
      { dateKey: '2026-12-25', foods: [DietFood('炸鸡', '肉蛋', new Set([FoodTag.FRIED]), 'fried')] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-25', month: 12 })
    expect(report.habitAlerts.length).toBeGreaterThanOrEqual(2)
    const milkTea = report.habitAlerts.find((a) => a.foodName.includes('奶茶'))
    const friedChicken = report.habitAlerts.find((a) => a.foodName.includes('炸鸡'))
    expect(milkTea?.maxConsecutiveDays).toBe(2)
    expect(milkTea?.swapTip).toContain('鲜奶')
    expect(friedChicken?.recent7dCount).toBe(3)
    expect(friedChicken?.swapTip).toContain('空气炸锅')
  })

  test('普通食物连续多天单一重复触发温和轮换提醒', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-21', foods: [DietFood('白米饭', '主食'), DietFood('鸡胸肉', '肉蛋')] },
      { dateKey: '2026-12-22', foods: [DietFood('白米饭', '主食'), DietFood('鸡胸肉', '肉蛋')] },
      { dateKey: '2026-12-23', foods: [DietFood('白米饭', '主食'), DietFood('鸡胸肉', '肉蛋')] },
      { dateKey: '2026-12-24', foods: [DietFood('白米饭', '主食')] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-24', month: 12 })
    expect(report.habitAlerts).toHaveLength(0)
    expect(report.varietyAlerts.map((a) => a.foodName)).toEqual(expect.arrayContaining(['白米饭', '鸡胸肉']))
    const rice = report.varietyAlerts.find((a) => a.foodName === '白米饭')
    expect(rice?.tone).toBe('INFO')
    expect(rice?.swapTip).toContain('糙米')
  })

  test('安心多吃区食材被正向归入 generousHits，单一品种连吃 4 天才温和建议换同类应季菜', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-21', foods: [DietFood('菠菜', '蔬菜', new Set([FoodTag.DARK_VEG]))] },
      { dateKey: '2026-12-22', foods: [DietFood('菠菜', '蔬菜', new Set([FoodTag.DARK_VEG]))] },
      { dateKey: '2026-12-23', foods: [DietFood('菠菜', '蔬菜', new Set([FoodTag.DARK_VEG]))] },
      { dateKey: '2026-12-24', foods: [DietFood('菠菜', '蔬菜', new Set([FoodTag.DARK_VEG]))] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-24', month: 12 })
    expect(report.generousHits.some((g) => g.name === '菠菜')).toBe(true)
    const spinach = report.varietyAlerts.find((a) => a.foodName === '菠菜')
    expect(spinach).toBeDefined()
    expect(spinach?.headline).toContain('常吃很好')
    expect(spinach?.swapTip).toContain('应季')
  })

  test('同一餐重复录入同名不重复计数，且白开水不进入重复提醒', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-21', foods: [DietFood('白开水', '饮品'), DietFood('炸鸡', '肉蛋'), DietFood('炸鸡', '肉蛋')] },
      { dateKey: '2026-12-22', foods: [DietFood('白开水', '饮品')] },
      { dateKey: '2026-12-23', foods: [DietFood('白开水', '饮品')] },
      { dateKey: '2026-12-24', foods: [DietFood('白开水', '饮品')] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-24', month: 12 })
    expect(report.habitAlerts).toHaveLength(0)
    expect(report.varietyAlerts).toHaveLength(0)
    expect(FoodFrequencyGuard.generousGuides().length).toBeGreaterThanOrEqual(4)
  })

  test('同一天内多次吃高糖/油炸食物会提醒避免单日过量', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-24', foods: [DietFood('奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
      { dateKey: '2026-12-24', foods: [DietFood('奶茶', '饮品', new Set([FoodTag.SUGARY_DRINK]))] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-24', month: 12 })
    expect(report.habitAlerts).toHaveLength(1)
    expect(report.habitAlerts[0]?.headline).toContain('单日吃了 2 次')
  })

  test('digest 输出紧凑可读文本供咨询与工具使用', () => {
    const records: FrequencyMealSample[] = [
      { dateKey: '2026-12-22', foods: [DietFood('烤肠', '肉蛋'), DietFood('西兰花', '蔬菜')] },
      { dateKey: '2026-12-23', foods: [DietFood('烤肠', '肉蛋'), DietFood('豆腐', '蛋奶豆')] },
    ]
    const report = FoodFrequencyGuard.analyze(records, { todayDateKey: '2026-12-23', month: 12 })
    const text = FoodFrequencyGuard.digest(report)
    expect(text).toContain('烤肠')
    expect(text).toContain('安心好食材')
  })
})

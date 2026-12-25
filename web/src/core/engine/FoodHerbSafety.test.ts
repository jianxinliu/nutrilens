import { describe, expect, test } from 'vitest'
import { FoodHerbSafety } from './FoodHerbSafety'

describe('FoodHerbSafety', () => {
  test('内置 20 条食药物质与 10 条家庭食安红线且均可检索', () => {
    expect(FoodHerbSafety.herbs().length).toBeGreaterThanOrEqual(20)
    expect(FoodHerbSafety.safetyTips().length).toBeGreaterThanOrEqual(10)

    const yam = FoodHerbSafety.searchHerbs('山药')
    expect(yam.some((e) => e.id === 'shanyao')).toBe(true)
    const peel = FoodHerbSafety.searchHerbs('广陈皮')
    expect(peel.some((e) => e.id === 'chenpi')).toBe(true)

    const leftover = FoodHerbSafety.searchSafety('隔夜菜')
    expect(leftover.some((t) => t.id === 'leftover_2h')).toBe(true)
  })

  test('checkMealSafety 识别需彻底熟透或防久泡食材并去重', () => {
    const alerts = FoodHerbSafety.checkMealSafety(['干煸四季豆', '凉拌黑木耳', '清炒木耳', '番茄炒蛋'])
    expect(alerts.map((a) => a.id)).toEqual(['ms_green_bean', 'ms_wood_ear'])
  })

  test('condimentSodiumHint 把酱油/蚝油钠含量换算为一瓷勺折盐量', () => {
    // 典型生抽：每 100g 约 6000mg 钠 → 15g 含 900mg 钠 ≈ 2.3g 盐（45% 全天上限）
    const hint = FoodHerbSafety.condimentSodiumHint('特级生抽酱油', 6000)
    expect(hint).not.toBeNull()
    expect(hint?.sodiumMgPerServing).toBe(900)
    expect(hint?.saltGramsPerServing).toBe(2.3)
    expect(hint?.dailySaltPct).toBe(45)
    expect(hint?.headline).toContain('1 瓷勺')

    // 非调味品不触发
    expect(FoodHerbSafety.condimentSodiumHint('全脂纯牛奶', 50)).toBeNull()
    expect(FoodHerbSafety.condimentSodiumHint('海苔零食', 1200)).toBeNull()
  })

  test('lookupForAgent 联合检索食药物质与家庭食安', () => {
    const r1 = FoodHerbSafety.lookupForAgent('甘草')
    expect(r1).toContain('地高辛')
    const r2 = FoodHerbSafety.lookupForAgent('木耳')
    expect(r2).toContain('米酵菌酸')
  })
})

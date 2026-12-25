import { describe, expect, test } from 'vitest'
import { DietFood, DietMeal, DietQuality } from './DietQuality'
import { CRAVING_PRESETS, FlavorAndDecision, MEAL_DECISION_SCENES } from './FlavorAndDecision'

describe('FlavorAndDecision', () => {
  test('生成 4 种真实场景的美味方案并包含风味技巧与当季菜', () => {
    const report = DietQuality.analyzeDay(
      [
        DietMeal('午餐', Date.now(), [
          DietFood('红烧排骨', '肉蛋', new Set(), 'braised'),
          DietFood('炸春卷', '主食', new Set(), 'fried'),
          DietFood('白米饭', '主食'),
        ]),
      ],
      300,
    )
    const ideas = FlavorAndDecision.ideasForNextMeal({
      report,
      schoolId: 'eastern_balanced',
      month: 12,
    })
    expect(MEAL_DECISION_SCENES).toHaveLength(4)
    expect(ideas.home_cook.menu).toContain('蒜蓉')
    expect(ideas.home_cook.flavorTip).toContain('提鲜')
    expect(ideas.home_cook.seasonalVegs.length).toBeGreaterThan(0)
    expect(ideas.takeout.menu.length).toBeGreaterThan(10)
    expect(ideas.canteen.menu).toContain('两素一荤')
    expect(ideas.craving.menu).toContain('不连吃两天')
  })

  test('素食模式自动给出不含肉鱼的美味中式搭法', () => {
    const report = DietQuality.analyzeDay(
      [DietMeal('早餐', Date.now(), [DietFood('燕麦', '主食')])],
      200,
    )
    const ideas = FlavorAndDecision.ideasForNextMeal({
      report,
      schoolId: 'vegetarian_flexitarian',
      isVegetarian: true,
      month: 6,
    })
    expect(ideas.home_cook.menu).toContain('豆腐')
    expect(ideas.home_cook.menu).not.toContain('牛腩')
    expect(ideas.takeout.menu).not.toContain('牛肉')
  })

  test('餐前决策 prompt 覆盖冰箱配菜、解馋救场与全家同桌', () => {
    expect(CRAVING_PRESETS.length).toBeGreaterThanOrEqual(6)
    const fridge = FlavorAndDecision.buildPreMealPrompt({
      mode: 'fridge',
      mealLabel: '晚餐',
      ingredientsText: '番茄、豆腐、鸡蛋',
      seasonalVegs: ['菠菜'],
    })
    expect(fridge).toContain('番茄、豆腐、鸡蛋')
    expect(fridge).toContain('15 分钟')

    const craving = FlavorAndDecision.buildPreMealPrompt({
      mode: 'craving',
      mealLabel: '晚餐',
      cravingId: 'hotpot',
    })
    expect(craving).toContain('火锅')
    expect(craving).toContain('偶尔吃')

    const family = FlavorAndDecision.buildPreMealPrompt({
      mode: 'family',
      mealLabel: '晚餐',
      familyNote: '爸控盐控糖，娃长身体',
    })
    expect(family).toContain('一锅同源')
    expect(family).toContain('爸控盐控糖')
  })
})

import { describe, expect, test } from 'vitest'
import { DayMealInput, DayReviewInput, MealReview } from './MealReview'

const eatenAt = 1_762_000_000_000

function at(hour: number, minute = 0): number {
  const d = new Date()
  d.setHours(hour, minute, 0, 0)
  return d.getTime()
}

function meal(
  mealType = '午餐',
  foods: string[] = ['米饭', '番茄炒蛋'],
  categories: string[] = ['主食', '蛋白质']
): DayMealInput {
  return DayMealInput({
    mealType,
    eatenAt,
    foods,
    categories,
    review: '结构不错'
  })
}

describe('MealReview', () => {
  test('dayUserTextContainsMealTypeFoodsCategoriesAndWater', () => {
    const input = DayReviewInput({ dateLabel: '2026-11-05', meals: [meal()], waterMl: 550 })

    const text = MealReview.dayUserText(input)

    expect(text).toContain('2026-11-05')
    expect(text).toContain('午餐')
    expect(text).toContain('米饭')
    expect(text).toContain('番茄炒蛋')
    expect(text).toContain('（主食、蛋白质）')
    expect(text).toContain('饮水：约 550 ml')
  })

  test('emptyMealsGiveNoRecordText', () => {
    const text = MealReview.dayUserText(DayReviewInput({ dateLabel: '2026-11-05', meals: [] }))

    expect(text).toContain('今天还没有记录任何餐食')
  })

  test('emptyFoodsFallBackToPlaceholder', () => {
    const text = MealReview.dayUserText(
      DayReviewInput({ dateLabel: '2026-11-05', meals: [meal('午餐', [], [])] })
    )

    expect(text).toContain('未记录具体食物')
  })

  test('signatureIsStableForSameInput', () => {
    const input = DayReviewInput({ dateLabel: '2026-11-05', meals: [meal()], waterMl: 300 })

    expect(MealReview.daySignature(input)).toBe(
      MealReview.daySignature({ ...input, meals: [meal()] })
    )
  })

  test('signatureSensitiveToDateFoodsCategoriesAndWater', () => {
    const base = DayReviewInput({ dateLabel: '2026-11-05', meals: [meal()], waterMl: 300 })
    const baseSig = MealReview.daySignature(base)

    expect(baseSig).not.toBe(MealReview.daySignature({ ...base, dateLabel: '2026-11-06' }))
    expect(baseSig).not.toBe(
      MealReview.daySignature({ ...base, meals: [meal('午餐', ['米饭'], ['主食', '蛋白质'])] })
    )
    expect(baseSig).not.toBe(
      MealReview.daySignature({ ...base, meals: [meal('午餐', ['米饭', '番茄炒蛋'], ['主食'])] })
    )
    expect(baseSig).not.toBe(MealReview.daySignature({ ...base, waterMl: 301 }))
  })

  test('systemPromptIsNonEmptyAndSetsBoundaries', () => {
    const prompt = MealReview.systemPrompt()

    expect(prompt.trim() !== '').toBe(true)
    expect(prompt).toContain('不做疾病诊断')
    expect(prompt).toContain('不超过 120 字')
  })

  test('dayUserTextIncludesStructureSummaryAndSignatureSensitiveToIt', () => {
    const base = DayReviewInput({
      dateLabel: '2026-11-05',
      meals: [meal()],
      structureSummary: '多样性 3 种，蔬菜偏少'
    })
    const text = MealReview.dayUserText(base)

    expect(text).toContain('膳食结构评估：多样性 3 种')
    expect(MealReview.daySignature(base)).not.toBe(
      MealReview.daySignature({ ...base, structureSummary: '多样性 2 种' })
    )
  })

  test('partialDayTextNamesCurrentTimeAndFutureMeals', () => {
    const input = DayReviewInput({
      dateLabel: '2026-11-05',
      meals: [meal('早餐', ['牛奶'], ['奶饮'])],
      nowMillis: at(12, 30)
    })

    const text = MealReview.dayUserText(input)

    expect(text).toContain('现在是 12:30（午餐），今天还没过完')
    expect(text).toContain('还没到时间的餐次：午餐、晚餐（不要当成漏餐或没吃）')
    expect(text).toContain('后面几顿（午餐、晚餐）怎么补')
  })

  test('signatureChangesAcrossDayPhasesButNotWithinOne', () => {
    const base = DayReviewInput({ dateLabel: '2026-11-05', meals: [meal()], nowMillis: at(12, 30) })

    expect(MealReview.daySignature(base)).toBe(
      MealReview.daySignature({ ...base, nowMillis: at(12, 55) })
    )
    expect(MealReview.daySignature(base)).not.toBe(
      MealReview.daySignature({ ...base, nowMillis: at(15, 10) })
    )
  })

  test('systemPromptCoversPartialDayAndMedicationTiming', () => {
    const prompt = MealReview.systemPrompt()

    expect(prompt).toContain('今天还没过完')
    expect(prompt).toContain('不要重复提醒服药')
  })

  test('dayUserTextAndSignatureIncludeProfile', () => {
    const base = DayReviewInput({
      dateLabel: '2026-11-05',
      meals: [meal()],
      profile: '人群：孕期；目标：控糖'
    })
    const text = MealReview.dayUserText(base)
    expect(text).toContain('孕期')
    expect(text).toContain('控糖')
    const noProfile = DayReviewInput({ dateLabel: '2026-11-05', meals: [meal()] })
    expect(MealReview.daySignature(base) !== MealReview.daySignature(noProfile)).toBe(true)
  })
})

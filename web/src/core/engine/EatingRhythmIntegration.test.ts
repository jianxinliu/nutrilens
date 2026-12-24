import 'fake-indexeddb/auto'
import { describe, expect, test } from 'vitest'
import { DietFood, DietMeal, DietQuality, DietStatus } from './DietQuality'
import { EatingMethod, type EatingScheduleInput } from './EatingMethod'
import { MealClock } from './MealClock'
import { MealCompanion, MealCompanionRecord } from './MealCompanion'
import { FoodNutrition, type DailyNutritionTarget } from './MealLog'
import { DayMealInput, DayReviewInput, MealReview } from '../ai/MealReview'
import { DietSchoolSample } from '../ai/DietSchoolSample'
import { DietSchoolFit } from './DietSchoolFit'
import { ConsultStarters } from '../logic/ConsultStarters'
import { greetingFor, mealHint } from '../../features/home/homeModel'
import { MemorySettingsStorage, SettingsStore } from '../data/SettingsStore'
import { AppModel } from '../app/AppModel'
import { AppDatabase } from '../data/AppDatabase'

function at(hour: number, minute = 0): number {
  return new Date(2026, 11, 24, hour, minute, 0, 0).getTime()
}

describe('进食方法 × 饮食流派 × 时间窗联动', () => {
  test('早吃型 16+8（08:00–16:00 不吃晚餐）：时钟、规律评估、下一餐、AI 小结与开场问题均不推荐晚餐', () => {
    const schedule: EatingScheduleInput = { methodId: 'tre_16_8', startMinutes: 8 * 60 }
    const meals = [
      DietMeal('早餐', at(8, 15), [DietFood('鸡蛋', '蛋白质'), DietFood('全麦面包', '主食')]),
      DietMeal('午餐', at(12, 30), [DietFood('米饭', '主食'), DietFood('鸡胸肉', '蛋白质')]),
    ]

    // 1) 14:30（窗口内，距 16:15 关窗还有 1h45m）：不推晚餐，改为关窗前轻量补餐
    const inWinNow = at(14, 30)
    const inWinPlan = EatingMethod.plan(schedule, meals, inWinNow)
    const inWinPhase = MealClock.phaseOf(inWinNow, inWinPlan)
    expect(inWinPhase.upcomingMainMeals).not.toContain('晚餐')

    const inWinReport = DietQuality.analyzeDay(meals, 1000, new Set(), inWinNow, false, schedule)
    const regInWin = inWinReport.dimensions.find((d) => d.id === DietQuality.ID_REGULARITY)!
    expect(regInWin.status).toBe(DietStatus.GOOD)
    expect(regInWin.detail).not.toContain('晚餐')

    const nextInWin = MealCompanion.suggestNextMeal(
      inWinReport,
      null,
      null,
      inWinNow,
      null,
      new Set(['早餐', '午餐']),
      schedule,
      meals,
    )!
    expect(nextInWin.mealLabel).toBe('关窗前轻量补餐')
    expect(nextInWin.headline).not.toContain('晚餐')

    // 2) 18:30（窗口已关闭）：下一餐指向明日早餐，AI 小结明确禁止推荐今晚进食
    const closedNow = at(18, 30)
    const closedPlan = EatingMethod.plan(schedule, meals, closedNow)
    expect(closedPlan.eatingClosedToday).toBe(true)

    const closedReport = DietQuality.analyzeDay(meals, 1500, new Set(), closedNow, false, schedule)
    expect(closedReport.dimensions.find((d) => d.id === DietQuality.ID_REGULARITY)!.status).toBe(DietStatus.GOOD)

    const nextClosed = MealCompanion.suggestNextMeal(
      closedReport,
      null,
      null,
      closedNow,
      null,
      new Set(['早餐', '午餐']),
      schedule,
      meals,
    )!
    expect(nextClosed.mealLabel).toBe('明日早餐')
    expect(nextClosed.reason).toContain('窗口已收口')

    const reviewInput = DayReviewInput({
      dateLabel: '12月24日',
      meals: [
        DayMealInput({ mealType: '早餐', eatenAt: at(8, 15), foods: ['鸡蛋'], categories: ['蛋白质'] }),
        DayMealInput({ mealType: '午餐', eatenAt: at(12, 30), foods: ['米饭', '鸡胸肉'], categories: ['主食', '蛋白质'] }),
      ],
      nowMillis: closedNow,
      eatingSchedule: schedule,
      dietSchoolTitle: '地中海饮食',
    })
    const reviewText = MealReview.dayUserText(reviewInput)
    expect(reviewText).toContain('今日进食窗口已收口')
    expect(reviewText).toContain('不安排晚餐')
    expect(reviewText).not.toContain('后面几顿（晚餐）')

    // 切换窗口时间会刷新小结缓存签名
    const sigEarly = MealReview.daySignature(reviewInput)
    const sigLate = MealReview.daySignature({
      ...reviewInput,
      eatingSchedule: { methodId: 'tre_16_8', startMinutes: 12 * 60 },
    })
    expect(sigEarly).not.toBe(sigLate)

    // 咨询开场问题不出现「晚餐怎么安排」「晚上饿了能吃什么」
    const starters = ConsultStarters.build([], 2, [], null, closedNow, closedPlan)
    for (const q of starters) {
      expect(q).not.toContain('晚餐怎么安排')
      expect(q).not.toContain('晚上饿了能吃什么')
    }

    // 首页问候与小贴士贴合已关窗状态
    expect(greetingFor(at(16, 30), 0, EatingMethod.plan(schedule, meals, at(16, 30))).title).not.toContain('加餐')
    expect(mealHint(closedReport, closedPlan)).toContain('明日早餐小贴士')
  })

  test('晚吃型 16+8（12:00–20:00 不吃早餐）：上午空腹不催早餐，晚间收口后指向「明日首餐（午餐）」', () => {
    const schedule: EatingScheduleInput = { methodId: 'tre_16_8', startMinutes: 12 * 60 }

    // 上午 08:30 空腹期
    const morningNow = at(8, 30)
    const morningPlan = EatingMethod.plan(schedule, [], morningNow)
    expect(morningPlan.fastingBeforeOpen).toBe(true)
    expect(greetingFor(morningNow, 0, morningPlan).title).toContain('空腹期')
    expect(greetingFor(morningNow, 0, morningPlan).title).not.toContain('早餐')

    // 中午 12:30 吃午餐后，规律评估不应报「早餐已过用餐时间还没记录」
    const lunchMeals = [DietMeal('午餐', at(12, 30), [DietFood('清蒸鱼', '蛋白质'), DietFood('西兰花', '蔬菜')])]
    const reportAtNoon = DietQuality.analyzeDay(lunchMeals, 800, new Set(), at(13, 0), false, schedule)
    const reg = reportAtNoon.dimensions.find((d) => d.id === DietQuality.ID_REGULARITY)!
    expect(reg.detail).not.toContain('早餐已过用餐时间')

    // 吃完午晚两餐后 20:30 关窗，明日首餐应是「明日首餐（午餐）」而非「明日早餐」
    const fullMeals = [
      ...lunchMeals,
      DietMeal('晚餐', at(18, 30), [DietFood('豆腐', '蛋白质'), DietFood('米饭', '主食')]),
    ]
    const eveningNow = at(20, 30)
    const eveningReport = DietQuality.analyzeDay(fullMeals, 1500, new Set(), eveningNow, false, schedule)
    const next = MealCompanion.suggestNextMeal(
      eveningReport,
      null,
      null,
      eveningNow,
      null,
      new Set(['午餐', '晚餐']),
      schedule,
      fullMeals,
    )!
    expect(next.mealLabel).toBe('明日首餐（午餐）')
  })

  test('饮食流派协同：生酮/低碳不硬推杂粮主食，素食不推肉鱼，进餐顺序带控糖提醒', () => {
    const meals = [DietMeal('午餐', at(12, 0), [DietFood('鸡蛋', '蛋白质')])]
    const report = DietQuality.analyzeDay(meals, 1000, new Set(), at(14, 0))

    // 生酮流派不应把「全谷杂粮」塞进下一餐示例
    const ketoFit = DietSchoolFit.analyzeDay('keto', meals, 1000)
    const ketoNext = MealCompanion.suggestNextMeal(
      report,
      null,
      null,
      at(14, 0),
      ketoFit,
      new Set(['午餐']),
      { methodId: 'none', dietSchoolId: 'keto' },
      meals,
    )!
    expect(ketoNext.example).not.toContain('杂粮饭')
    expect(ketoNext.example).not.toContain('燕麦')

    // 素食流派不推鱼虾瘦肉
    const vegFit = DietSchoolFit.analyzeDay('vegetarian_flexitarian', meals, 1000)
    const vegNext = MealCompanion.suggestNextMeal(
      report,
      null,
      null,
      at(14, 0),
      vegFit,
      new Set(['午餐']),
      { methodId: 'eat_order', dietSchoolId: 'vegetarian_flexitarian' },
      meals,
    )!
    expect(vegNext.example).not.toContain('鱼虾')
    expect(vegNext.reason).toContain('先菜 → 再蛋肉豆 → 最后主食')

    // 一日食谱样例在早吃型 16+8 下明确要求省略晚餐
    const school = DietSchoolFit.schoolOrDefault('mediterranean')
    const samplePrompt = DietSchoolSample.userText(school, [['鸡蛋', '蛋白质']], [], {
      methodId: 'tre_16_8',
      startMinutes: 8 * 60,
    })
    expect(samplePrompt).toContain('08:00–16:00')
    expect(samplePrompt).toContain('必须省略以下餐次（不要排进食谱）：晚餐')
  })

  test('SettingsStore 兼容旧版整点小时并持久化分钟级窗口与戒夜宵时间', () => {
    const storage = new MemorySettingsStorage()
    const store = new SettingsStore(storage)
    // 旧版仅写了整点小时 10
    storage.setItem('eating_window_start', '10')
    expect(store.eatingWindowStartMinutes()).toBe(10 * 60)

    // 新版写入 07:30 与 19:30
    store.setEatingWindowStartMinutes(7 * 60 + 30)
    store.setEatingCutoffMinutes(19 * 60 + 30)
    expect(store.eatingWindowStartMinutes()).toBe(450)
    expect(store.eatingWindowStartHour()).toBe(7)
    expect(store.eatingCutoffMinutes()).toBe(19 * 60 + 30)
    const exported = store.exportSettings(false)
    expect(exported.eatingWindowStartMinutes).toBe(450)
    expect(exported.eatingCutoffMinutes).toBe(19 * 60 + 30)
  })

  test('review 回归：00:15 不被误当成 15:00；今日首餐偏移不改变明日首餐与目标摘要', async () => {
    const dbName = `nutrilens-rhythm-reg-${Date.now()}`
    const db = await AppDatabase.open({ databaseName: dbName })
    try {
      const settings = new SettingsStore(new MemorySettingsStorage())
      const app = await AppModel.open({ database: db, settings, seedExamples: false })
      app.setEatingMethod('tre_16_8', { startMinutes: 15, cutoffMinutes: 19 * 60 + 30 })
      expect(app.eatingWindowStartMinutes).toBe(15)
      expect(app.eatingCutoffMinutes).toBe(19 * 60 + 30)
      expect(settings.eatingWindowStartMinutes()).toBe(15)
      app.dispose()
    } finally {
      await db.close()
      await AppDatabase.destroy(dbName)
    }

    // 目标 08:00–16:00，但今天只记了 11:30 午餐：明日首餐与目标摘要仍忠于 08:00–16:00
    const shiftedPlan = EatingMethod.plan(
      { methodId: 'tre_16_8', startMinutes: 8 * 60 },
      [{ eatenAt: at(11, 30) }],
      at(15, 0),
    )
    expect(shiftedPlan.targetWindowText).toBe('08:00–16:00')
    expect(shiftedPlan.tomorrowFirstMealLabel).toBe('明日早餐')
    expect(shiftedPlan.scheduleSummary).toContain('16:00')
    expect(shiftedPlan.scheduleSummary).not.toContain('19:30')
  })

  test('review 回归：含晚餐的晚间窗口在 21:15 不误报「不安排常规晚餐」，且关窗后纳入多日趋势', () => {
    // 14:00–22:00 窗口包含晚餐，21:15 仍在窗口内但不应说「今日不安排常规晚餐」
    const lateWin: EatingScheduleInput = { methodId: 'tre_16_8', startMinutes: 14 * 60 }
    const review = MealReview.dayUserText(
      DayReviewInput({
        dateLabel: '12月24日',
        meals: [
          DayMealInput({ mealType: '午餐', eatenAt: at(14, 15), foods: ['鸡胸肉'], categories: ['蛋白质'] }),
          DayMealInput({ mealType: '晚餐', eatenAt: at(19, 0), foods: ['西兰花'], categories: ['蔬菜'] }),
        ],
        nowMillis: at(21, 15),
        eatingSchedule: lateWin,
      }),
    )
    expect(review).not.toContain('今日不安排常规晚餐')
    expect(review).toContain('关窗前轻量补充')

    // 早吃型 16+8（08:00–16:00）在 17:00 已收口，今天应计入多日趋势（共 3 个完整日触发蛋白偏低提醒）
    const earlyWin: EatingScheduleInput = { methodId: 'tre_16_8', startMinutes: 8 * 60 }
    const lowNut = new FoodNutrition(1200, 30, 30, 180, 10, 1200)
    const target: DailyNutritionTarget = {
      kcal: 1900,
      proteinGrams: 90,
      fatGrams: 60,
      carbsGrams: 220,
      fiberGrams: 25,
      sodiumMg: 2000,
    }
    const mk = (dateKey: string) =>
      MealCompanionRecord(dateKey, '午餐', at(12, 0), [DietFood('米饭', '主食')], '', '', new Set(), lowNut)
    const records = [mk('2026-12-22'), mk('2026-12-23'), mk('2026-12-24')]
    const todayMeals = [{ eatenAt: at(8, 0) }, { eatenAt: at(12, 0) }]
    const patternsWithEarly = MealCompanion.analyzePatterns(
      records,
      target,
      '2026-12-24',
      at(17, 0),
      earlyWin,
      todayMeals,
    )
    expect(patternsWithEarly.some((p) => p.id === 'macro_trend')).toBe(true)
    const patternsDefault = MealCompanion.analyzePatterns(records, target, '2026-12-24', at(17, 0))
    expect(patternsDefault.some((p) => p.id === 'macro_trend')).toBe(false)

    // 仅选「间歇性禁食」饮食流派（未开进食方法）在晚间不推「晚上饿了能吃什么」
    const fastingOnlyPlan = EatingMethod.plan({ methodId: 'none', dietSchoolId: 'intermittent_fasting' }, [], at(20, 30))
    const starters = ConsultStarters.build([], 2, [], null, at(20, 30), fastingOnlyPlan)
    for (const q of starters) {
      expect(q).not.toContain('晚上饿了能吃什么')
    }
  })
})

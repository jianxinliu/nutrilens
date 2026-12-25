import { describe, expect, it } from 'vitest'
import { mealFoodEntry, mealJournalMeta, type MealFoodEntry } from '../../core/app/Navigation'
import type { MealEntity } from '../../core/data/Entities'
import { DietStatus } from '../../core/engine/DietQuality'
import { MealItemsCodec } from '../../core/logic/MealItemsCodec'
import {
  adjustGrams,
  applyDateInput,
  applyTimeInput,
  buildTimeline,
  canSaveDraft,
  clampGrams,
  dateInputForDaysAgo,
  dayStatusText,
  daysAgoFromDateInput,
  defaultMealType,
  dietStatusLabel,
  dimensionShortLabel,
  distinctFoodNames,
  formatDateTitle,
  foodNamesLine,
  hasWeekContent,
  localDaysAgo,
  mealFallbackImageUrl,
  mealGapText,
  mealKcalText,
  mealProteinText,
  mealSourceText,
  notableGaps,
  parseGramsInput,
  plateSegments,
  relativeDayLabel,
  schoolFitSummaryText,
  schoolWarnGaps,
  structureSummaryText,
  toDateInputValue,
  toTimeInputValue,
  type PlateSegment,
} from './mealModel'
import { DietWeekReport } from '../../core/engine/DietWeek'
import type { DayDetail } from '../../core/logic/MealWeekStats'

function makeFood(name: string, category: string, init: Partial<MealFoodEntry> = {}): MealFoodEntry {
  return mealFoodEntry({ name, category, ...init })
}

function makeMeal(
  id: number,
  eatenAt: number,
  foods: MealFoodEntry[],
  extra: Partial<MealEntity> = {},
  journal = mealJournalMeta(),
): MealEntity {
  return {
    id,
    eatenAt,
    mealType: '午餐',
    imagePath: null,
    itemsJson: MealItemsCodec.encode(foods, '评价', journal),
    kcalMid: null,
    proteinG: null,
    fatG: null,
    carbG: null,
    fiberG: null,
    sodiumMg: null,
    source: '',
    createdAt: eatenAt,
    updatedAt: eatenAt,
    ...extra,
  }
}

describe('本地日期与时间', () => {
  it('日期选择行当年显示月日、跨年显示年份', () => {
    const now = new Date(2026, 11, 21, 15, 0).getTime()
    expect(formatDateTitle(new Date(2026, 11, 21).getTime(), now)).toBe('12月21日')
    expect(formatDateTitle(new Date(2025, 11, 31).getTime(), now)).toBe('2025年12月31日')
  })

  const now = new Date(2026, 11, 20, 12, 30).getTime()

  it('日期/时间 input 与时间戳按本地时区往返', () => {
    expect(toDateInputValue(now)).toBe('2026-12-20')
    expect(toTimeInputValue(now)).toBe('12:30')
    const atNoon = applyTimeInput(now, '08:05')
    expect(atNoon).not.toBeNull()
    expect(toTimeInputValue(atNoon!)).toBe('08:05')
    expect(toDateInputValue(atNoon!)).toBe('2026-12-20')
    const yesterday = applyDateInput(now, '2026-12-19')
    expect(toDateInputValue(yesterday!)).toBe('2026-12-19')
    expect(toTimeInputValue(yesterday!)).toBe('12:30')
  })

  it('非法日期与时间输入返回 null，不产生 Invalid Date', () => {
    expect(applyDateInput(now, '2026-02-31')).toBeNull()
    expect(applyDateInput(now, 'not-a-date')).toBeNull()
    expect(applyTimeInput(now, '24:00')).toBeNull()
    expect(applyTimeInput(now, '12:60')).toBeNull()
  })

  it('跨年与跨月按本地日历日计算天数差', () => {
    const newYear = new Date(2026, 0, 1, 8, 0).getTime()
    const eve = new Date(2025, 11, 31, 23, 0).getTime()
    expect(localDaysAgo(eve, newYear)).toBe(1)
    expect(daysAgoFromDateInput('2025-12-31', newYear)).toBe(1)
    expect(daysAgoFromDateInput('2026-01-02', newYear)).toBe(-1)
    expect(daysAgoFromDateInput('bad', newYear)).toBeNull()
    expect(dateInputForDaysAgo(2, newYear)).toBe('2025-12-30')
    expect(relativeDayLabel(0)).toBe('今天')
    expect(relativeDayLabel(1)).toBe('昨天')
    expect(relativeDayLabel(2)).toBe('前天')
    expect(relativeDayLabel(5)).toBe('5 天前')
  })

  it('默认餐次按当前时段给出', () => {
    expect(defaultMealType(new Date(2026, 11, 20, 7, 0).getTime())).toBe('早餐')
    expect(defaultMealType(new Date(2026, 11, 20, 12, 0).getTime())).toBe('午餐')
    expect(defaultMealType(new Date(2026, 11, 20, 19, 0).getTime())).toBe('晚餐')
    expect(defaultMealType(new Date(2026, 11, 20, 15, 0).getTime())).toBe('加餐')
  })
})

describe('时间线', () => {
  const t0 = new Date(2026, 11, 20, 8, 0).getTime()
  const meals = [
    makeMeal(2, t0 + 4 * 3_600_000, [makeFood('米饭', '主食')]),
    makeMeal(1, t0, [makeFood('鸡蛋', '蛋白质')]),
  ]
  const waters = [
    { id: 1, at: t0 + 2 * 3_600_000, ml: 250 },
    { id: 2, at: t0, ml: 300 },
  ]

  it('餐食与饮水按时间升序排成一条线，同一时间餐食在前', () => {
    const timeline = buildTimeline(meals, waters)
    expect(timeline.map((it) => it.kind)).toEqual(['meal', 'water', 'water', 'meal'])
    expect(timeline.map((it) => it.at)).toEqual([
      t0,
      t0,
      t0 + 2 * 3_600_000,
      t0 + 4 * 3_600_000,
    ])
    const firstMeal = timeline[0]
    const lastMeal = timeline[3]
    expect(firstMeal.kind === 'meal' && firstMeal.meal.id).toBe(1)
    expect(lastMeal.kind === 'meal' && lastMeal.prevMealAt).toBe(t0)
  })

  it('间隔文案：45 分钟内不提示，间隔长时用小时', () => {
    expect(mealGapText(null, t0)).toBe('')
    expect(mealGapText(t0, t0 + 30 * 60_000)).toBe('')
    expect(mealGapText(t0, t0 + 75 * 60_000)).toBe('距上一餐约 75 分钟')
    expect(mealGapText(t0, t0 + 4 * 3_600_000)).toBe('距上一餐约 4 小时')
  })
})

describe('餐食展示文案', () => {
  it('热量/蛋白没有估算时不显示 0 值', () => {
    const meal = makeMeal(1, Date.now(), [makeFood('米饭', '主食')])
    expect(mealKcalText(meal)).toBe('')
    expect(mealProteinText(meal)).toBe('')
  })

  it('有 kcalMid/proteinG 时显示四舍五入的估算文案', () => {
    const meal = makeMeal(1, Date.now(), [makeFood('米饭', '主食')], {
      kcalMid: 321.4,
      proteinG: 12.6,
    })
    expect(mealKcalText(meal)).toBe('约 321 kcal')
    expect(mealProteinText(meal)).toBe('蛋白 13 g')
  })

  it('来源文案：单一来源给标签，多种来源给混合估算', () => {
    expect(mealSourceText([makeFood('a', '主食')])).toBe('')
    const packaged = makeFood('a', '主食', { nutritionSource: 'PACKAGED_EXACT' as MealFoodEntry['nutritionSource'] })
    expect(mealSourceText([packaged])).toBe('包装精确')
    const local = makeFood('b', '蔬菜', { nutritionSource: 'LOCAL_TABLE_CALIBRATED' as MealFoodEntry['nutritionSource'] })
    expect(mealSourceText([packaged, local])).toBe('混合估算')
  })

  it('食物名去重、忽略空白、支持限长并提示总数', () => {
    const foods = [makeFood('米饭', '主食'), makeFood('米饭', '主食'), makeFood('  ', '其他'), makeFood('鸡蛋', '蛋白质')]
    expect(distinctFoodNames(foods)).toEqual(['米饭', '鸡蛋'])
    expect(foodNamesLine([])).toBe('')
    expect(foodNamesLine(foods)).toBe('米饭、鸡蛋')
    expect(foodNamesLine([...foods, makeFood('青菜', '蔬菜'), makeFood('苹果', '水果')], 2)).toBe('米饭、鸡蛋 等 4 种')
  })
})

describe('膳食结构', () => {
  const dim = (id: string, status: string, title = id) => ({ id, title, status: status as never, detail: '', advice: '' })
  const report = {
    foodKinds: 3,
    foodKindTarget: 12,
    dimensions: [dim('veg_fruit', 'WARN'), dim('water', 'INFO'), dim('diversity', 'GOOD')],
    special: [dim('pregnancy', 'WARN'), dim('pregnancy', 'GOOD')],
    tips: [],
    isToday: true,
    mainMealCount: 2,
    recordIncomplete: false,
    warnCount: 1,
    hasWarn: true,
    specialWarnCount: 1,
    summary: '',
  }

  it('缺口只列 WARN，且特别关注排在前面', () => {
    const gaps = notableGaps(report as never)
    expect(gaps.map((it) => it.id)).toEqual(['pregnancy', 'veg_fruit'])
    expect(notableGaps({ ...report, special: [report.special[1]!] } as never).map((it) => it.id)).toEqual(['veg_fruit'])
  })

  it('结论文案与状态标签', () => {
    expect(structureSummaryText(report as never)).toBe('1 项待补')
    expect(structureSummaryText({ ...report, dimensions: [dim('veg_fruit', 'GOOD')] } as never)).toBe('结构良好')
    expect(structureSummaryText({ ...report, dimensions: [], foodKinds: 0 } as never)).toBe('还没有可评估的餐食')
    expect(dietStatusLabel(DietStatus.WARN)).toBe('需补')
    expect(dietStatusLabel(DietStatus.INFO)).toBe('留意')
    expect(dietStatusLabel(DietStatus.GOOD)).toBe('良好')
    expect(dimensionShortLabel('whole_grain')).toBe('全谷')
    expect(dimensionShortLabel('unknown_x', '特别关注')).toBe('特别关注')
  })

  it('流派缺口只列 WARN，并给出对照标题', () => {
    const gaps = [dim('a', 'WARN'), dim('b', 'INFO'), dim('c', 'GOOD')]
    expect(schoolWarnGaps(gaps as never).map((it) => it.id)).toEqual(['a'])
    expect(schoolFitSummaryText('地中海', 0)).toContain('大体贴近')
    expect(schoolFitSummaryText('地中海', 2)).toContain('2 项可调整')
  })
})

describe('餐盘扇区', () => {
  const foods = [
    makeFood('米饭', '主食'),
    makeFood('面条', '主食'),
    makeFood('鸡蛋', '蛋白质'),
    makeFood('青菜', '蔬菜'),
    makeFood('青菜', '蔬菜'),
  ]

  it('按分类计数、按 MealCategories 顺序排列，起止位置首尾相接覆盖 1', () => {
    const segments = plateSegments(foods)
    expect(segments.map((it) => [it.category, it.count])).toEqual([
      ['主食', 2],
      ['蛋白质', 1],
      ['蔬菜', 2],
    ])
    expect(segments[0]!.start).toBe(0)
    for (let i = 1; i < segments.length; i += 1) {
      expect(segments[i]!.start).toBeCloseTo(segments[i - 1]!.end, 10)
    }
    expect(segments[segments.length - 1]!.end).toBeCloseTo(1, 10)
    const total = segments.reduce((sum, it) => sum + (it.end - it.start), 0)
    expect(total).toBeCloseTo(1, 10)
  })

  it('空食物返回空扇区；未知分类排在后面', () => {
    expect(plateSegments([])).toEqual([])
    const segments = plateSegments([makeFood('自制汤', '其他'), makeFood('米饭', '主食')])
    expect(segments.map((it: PlateSegment) => it.category)).toEqual(['主食', '其他'])
  })
})

describe('周报辅助', () => {
  const day = {
    dateKey: '2026-12-19',
    label: '12/19',
    mealCount: 2,
    foods: [],
    meals: [],
    report: {
      recordIncomplete: false,
      dimensions: [
        { id: 'veg_fruit', title: '蔬果', status: 'WARN', detail: '', advice: '' },
        { id: 'water', title: '饮水', status: 'GOOD', detail: '', advice: '' },
      ],
    },
    nutrition: null,
    completeRecord: false,
    categories: [],
    hasVegetable: false,
    hasProtein: false,
    statusOf: () => 'GOOD',
  } as unknown as DayDetail

  it('记录不全的日子不判缺口；有缺口给出个数', () => {
    expect(dayStatusText(day)).toBe('1 项待补')
    expect(dayStatusText({ ...day, report: { ...day.report, recordIncomplete: true } } as DayDetail)).toBe('这天记录不全')
    expect(dayStatusText({ ...day, report: { ...day.report, dimensions: [] } } as DayDetail)).toBe('结构良好')
    expect(dayStatusText({ ...day, mealCount: 0, report: { ...day.report, dimensions: [] } } as DayDetail)).toBe('未记录')
  })

  it('周报是否有内容按 recordedDays 判断', () => {
    const empty = DietWeekReport(0, 0, [], [], [], [], '', 0)
    expect(hasWeekContent(empty)).toBe(false)
    expect(hasWeekContent(null)).toBe(false)
    const one = DietWeekReport(1, 4, [], ['蔬菜稳定'], [], [], '有 1 天记录', 2)
    expect(hasWeekContent(one)).toBe(true)
  })
})

describe('确认页克数与保存条件', () => {
  it('克数微调夹在 1–2000', () => {
    expect(adjustGrams(100, 'minus')).toBe(75)
    expect(adjustGrams(100, 'plus')).toBe(125)
    expect(adjustGrams(100, 'half')).toBe(50)
    expect(adjustGrams(100, 'double')).toBe(150)
    expect(adjustGrams(5, 'minus')).toBe(1)
    expect(adjustGrams(1900, 'plus')).toBe(1925)
    expect(adjustGrams(null, 'plus')).toBeNull()
    expect(clampGrams(0)).toBe(1)
    expect(clampGrams(99999)).toBe(2000)
  })

  it('只接受 1–2000 的整数输入', () => {
    expect(parseGramsInput(' 120 ')).toBe(120)
    expect(parseGramsInput('0')).toBeNull()
    expect(parseGramsInput('2001')).toBeNull()
    expect(parseGramsInput('12.5')).toBeNull()
    expect(parseGramsInput('abc')).toBeNull()
    expect(parseGramsInput('')).toBeNull()
  })

  it('没有一条有名字的食物或正在保存时不可保存', () => {
    const foods = [makeFood('', '主食'), makeFood('米饭', '主食')]
    expect(canSaveDraft(foods, false)).toBe(true)
    expect(canSaveDraft(foods, true)).toBe(false)
    expect(canSaveDraft([makeFood('  ', '主食')], false)).toBe(false)
  })
})

describe('文字记餐默认兜底图', () => {
  const sampleMeal = (mealType: string, items: Array<[string, string]>) => ({
    mealType,
    itemsJson: MealItemsCodec.encode(items.map(([name, cat]) => makeFood(name, cat)), ''),
  })

  it('按食物类型与餐次映射到 8 张现有暖底兜底图', () => {
    const mealAssets = new Set(Object.keys(import.meta.glob('/public/meals/*.jpg')))
    expect(mealAssets.size).toBe(8)

    const cases: Array<[ReturnType<typeof sampleMeal>, string]> = [
      [sampleMeal('午餐', [['牛油果鸡胸沙拉', '蔬菜']]), '/meals/salad_light.jpg'],
      [sampleMeal('午餐', [['红烧牛肉面', '主食']]), '/meals/noodles.jpg'],
      [sampleMeal('早餐', [['小米粥', '主食']]), '/meals/soup_porridge.jpg'],
      [sampleMeal('晚餐', [['三鲜水饺', '主食']]), '/meals/fast_meal.jpg'],
      [sampleMeal('加餐', [['冰美式咖啡', '饮品']]), '/meals/drink.jpg'],
      [sampleMeal('加餐', [['苹果', '水果'], ['核桃', '坚果']]), '/meals/fruit_snack.jpg'],
      [sampleMeal('早餐', [['全麦面包', '主食'], ['水煮蛋', '蛋白质']]), '/meals/breakfast.jpg'],
      [sampleMeal('晚餐', [['米饭', '主食'], ['清炒菠菜', '蔬菜'], ['红烧排骨', '蛋白质']]), '/meals/home_cook.jpg'],
    ]

    for (const [m, expected] of cases) {
      const url = mealFallbackImageUrl(m)
      expect(url).toBe(expected)
      expect(mealAssets.has(`/public${url}`), `缺少餐食兜底图：/public${url}`).toBe(true)
    }
  })
})

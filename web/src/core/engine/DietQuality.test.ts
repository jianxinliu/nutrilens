import { describe, expect, test } from 'vitest'
import { CookingMethod } from './MealNutritionEstimator'
import { MemoryCategory } from './Memory'
import type { MemoryEntry } from './Memory'
import {
  DietFood,
  DietGroupRules,
  DietMeal,
  DietQuality,
  DietStatus,
  FoodTag,
  FoodTagger,
  SpecialGroup,
} from './DietQuality'
import type { DietDayReport } from './DietQuality'

const BASE = 1_700_000_000_000
const HOUR = 3_600_000

function meal(type: string, foods: [string, string][] = [], at: number = BASE): DietMeal {
  return DietMeal(type, at, foods.map(([name, category]) => DietFood(name, category)))
}

function report(meals: DietMeal[], waterMl = 0): DietDayReport {
  return DietQuality.analyzeDay(meals, waterMl)
}

/** 周报口径：过去的日子按记录完整度判断。 */
function pastDay(meals: DietMeal[]): DietDayReport {
  return DietQuality.analyzeDay(meals, 0, new Set(), null, true)
}

function dim(r: DietDayReport, id: string) {
  return r.dimensions.find((it) => it.id === id)!
}

function mem(category: string, content: string): MemoryEntry {
  return { id: 1, category, content, firstSeenAt: BASE, lastSeenAt: BASE, mentions: 1 }
}

/** 今天某一时刻（默认时区），用于「今天还没过完」的用例。 */
function clockAt(hour: number, minute = 0): number {
  const d = new Date()
  d.setHours(hour, minute, 0, 0)
  return d.getTime()
}

describe('DietQualityTest', () => {
  // ---- FoodTagger ----

  test('tagger recognises dark vegetable, grain, dairy, processed meat', () => {
    expect(FoodTagger.tags('清炒菠菜', '蔬菜')).toContain(FoodTag.DARK_VEG)
    expect(FoodTagger.tags('清炒菠菜', '蔬菜')).toContain(FoodTag.VEG)
    expect(FoodTagger.tags('糙米饭', '主食')).toContain(FoodTag.WHOLE_GRAIN)
    expect(FoodTagger.tags('无糖酸奶', '奶类')).toContain(FoodTag.DAIRY)
    expect(FoodTagger.tags('香肠', '蛋白质')).toContain(FoodTag.PROCESSED_MEAT)
  })

  test('tagger falls back to category when name has no keyword', () => {
    expect(FoodTagger.tags('神秘小炒', '蔬菜')).toContain(FoodTag.VEG)
    expect(FoodTagger.tags('神秘食物', '水果')).toContain(FoodTag.FRUIT)
    expect(FoodTagger.tags('神秘饮品', '奶类')).toContain(FoodTag.DAIRY)
    expect(FoodTagger.tags('神秘主食', '主食')).toContain(FoodTag.REFINED_GRAIN)
  })

  test('tagger flags fried sugary drink and dessert', () => {
    expect(FoodTagger.tags('炸鸡', '蛋白质')).toContain(FoodTag.FRIED)
    expect(FoodTagger.tags('珍珠奶茶', '零食甜点')).toContain(FoodTag.SUGARY_DRINK)
    expect(FoodTagger.tags('奶油蛋糕', '零食甜点')).toContain(FoodTag.DESSERT)
  })

  // ---- analyzeDay 结构与状态 ----

  test('empty day gives a single info diversity dimension', () => {
    const r = report([])
    expect(r.foodKinds).toBe(0)
    expect(r.dimensions.length).toBe(1)
    expect(r.dimensions[0].status).toBe(DietStatus.INFO)
  })

  test('diversity status follows kind count thresholds', () => {
    const few = report([meal('午餐', [['米饭', '主食']])])
    expect(dim(few, DietQuality.ID_DIVERSITY).status).toBe(DietStatus.WARN)

    const mid = report([
      meal('午餐', [
        ['米饭', '主食'],
        ['炒青菜', '蔬菜'],
        ['鸡胸肉', '蛋白质'],
        ['苹果', '水果'],
        ['酸奶', '奶类'],
        ['豆腐', '蛋白质'],
      ]),
    ])
    expect(mid.foodKinds).toBe(6)
    expect(dim(mid, DietQuality.ID_DIVERSITY).status).toBe(DietStatus.INFO)

    const many: [string, string][] = Array.from({ length: 12 }, (_, i) => [
      `食物${i + 1}`,
      '其他',
    ])
    const rich = report([meal('午餐', many)])
    expect(dim(rich, DietQuality.ID_DIVERSITY).status).toBe(DietStatus.GOOD)
  })

  test('veg fruit warns when neither present and good when both plus dark', () => {
    const none = report([meal('午餐', [['米饭', '主食']])])
    expect(dim(none, DietQuality.ID_VEG_FRUIT).status).toBe(DietStatus.WARN)

    const onlyVeg = report([meal('午餐', [['炒青菜', '蔬菜']])])
    expect(dim(onlyVeg, DietQuality.ID_VEG_FRUIT).status).toBe(DietStatus.INFO)

    const both = report([
      meal('午餐', [
        ['炒菠菜', '蔬菜'],
        ['苹果', '水果'],
      ]),
    ])
    expect(dim(both, DietQuality.ID_VEG_FRUIT).status).toBe(DietStatus.GOOD)
    expect(dim(both, DietQuality.ID_VEG_FRUIT).detail).toContain('深色')
  })

  test('dairy soy nuts counts present groups', () => {
    const zero = report([meal('午餐', [['米饭', '主食']])])
    expect(dim(zero, DietQuality.ID_DAIRY_SOY_NUTS).status).toBe(DietStatus.WARN)

    const one = report([meal('午餐', [['牛奶', '奶类']])])
    expect(dim(one, DietQuality.ID_DAIRY_SOY_NUTS).status).toBe(DietStatus.INFO)

    const two = report([
      meal('加餐', [
        ['牛奶', '奶类'],
        ['核桃', '零食甜点'],
      ]),
    ])
    expect(dim(two, DietQuality.ID_DAIRY_SOY_NUTS).status).toBe(DietStatus.GOOD)
  })

  test('whole grain good, refined only info', () => {
    const refined = report([meal('午餐', [['白米饭', '主食']])])
    expect(dim(refined, DietQuality.ID_WHOLE_GRAIN).status).toBe(DietStatus.INFO)

    const whole = report([meal('午餐', [['糙米饭', '主食']])])
    expect(dim(whole, DietQuality.ID_WHOLE_GRAIN).status).toBe(DietStatus.GOOD)
  })

  test('processed meat warns and multiple sources are good', () => {
    const processed = report([
      meal('午餐', [
        ['香肠', '蛋白质'],
        ['鸡蛋', '蛋白质'],
      ]),
    ])
    expect(dim(processed, DietQuality.ID_PROTEIN).status).toBe(DietStatus.WARN)

    const multi = report([
      meal('午餐', [
        ['鸡蛋', '蛋白质'],
        ['清蒸鱼', '蛋白质'],
      ]),
    ])
    expect(dim(multi, DietQuality.ID_PROTEIN).status).toBe(DietStatus.GOOD)
  })

  test('oil salt escalates with fried and pickled', () => {
    const clean = report([meal('午餐', [['白灼虾', '蛋白质']])])
    expect(dim(clean, DietQuality.ID_OIL_SALT).status).toBe(DietStatus.GOOD)

    // 单次炸或腌只 INFO；≥2 次才 WARN。不因「煎蛋」「咸菜」这类宽词误伤。
    const onePickled = report([meal('午餐', [['榨菜', '蔬菜']])])
    expect(dim(onePickled, DietQuality.ID_OIL_SALT).status).toBe(DietStatus.INFO)

    const oneFried = report([meal('午餐', [['炸鸡', '蛋白质']])])
    expect(dim(oneFried, DietQuality.ID_OIL_SALT).status).toBe(DietStatus.INFO)

    const both = report([
      meal('午餐', [
        ['炸鸡', '蛋白质'],
        ['榨菜', '蔬菜'],
      ]),
    ])
    expect(dim(both, DietQuality.ID_OIL_SALT).status).toBe(DietStatus.WARN)

    expect(dim(report([meal('早餐', [['煎蛋', '蛋白质']])]), DietQuality.ID_OIL_SALT).status).toBe(
      DietStatus.GOOD,
    )
  })

  test('sugar warns only when present', () => {
    expect(dim(report([meal('午餐', [['米饭', '主食']])]), DietQuality.ID_SUGAR).status).toBe(
      DietStatus.GOOD,
    )
    expect(dim(report([meal('加餐', [['奶茶', '零食甜点']])]), DietQuality.ID_SUGAR).status).toBe(
      DietStatus.WARN,
    )
  })

  test('regularity depends on main meals covered', () => {
    const one = report([meal('午餐', [['米饭', '主食']])])
    expect(dim(one, DietQuality.ID_REGULARITY).status).toBe(DietStatus.WARN)

    const three = report([
      meal('早餐', [['牛奶', '奶类']], BASE),
      meal('午餐', [['米饭', '主食']], BASE + 4 * HOUR),
      meal('晚餐', [['青菜', '蔬菜']], BASE + 9 * HOUR),
    ])
    expect(dim(three, DietQuality.ID_REGULARITY).status).toBe(DietStatus.GOOD)
    expect(dim(three, DietQuality.ID_REGULARITY).detail).toContain('9 小时')
  })

  test('partial day regularity ignores meals that are not due yet', () => {
    // 中午只有早餐记录：晚餐、午餐都还没到时间，不能算漏餐。
    const noon = clockAt(12, 30)
    const one = DietQuality.analyzeDay(
      [meal('早餐', [['牛奶', '奶饮']])],
      0,
      new Set(),
      noon,
    )
    const noonDim = dim(one, DietQuality.ID_REGULARITY)
    expect(noonDim.status).toBe(DietStatus.GOOD)
    expect(noonDim.detail).toContain('午餐、晚餐还没到时候，不算漏餐')
    expect(noonDim.detail).not.toContain('晚餐已过用餐时间')

    // 下午已过午餐时间但没记录午餐：提醒漏的这一餐，而不是三餐都不齐。
    const afternoon = DietQuality.analyzeDay(
      [meal('早餐', [['牛奶', '奶饮']])],
      0,
      new Set(),
      clockAt(15, 10),
    )
    const afternoonDim = dim(afternoon, DietQuality.ID_REGULARITY)
    expect(afternoonDim.status).toBe(DietStatus.INFO)
    expect(afternoonDim.detail).toContain('午餐已过用餐时间还没记录')
  })

  test('partial day regularity does not call a recorded meal not due yet', () => {
    // 12:30 午餐还没过用餐时间，但已经记了：只剩晚餐算「还没到时候」。
    const r = DietQuality.analyzeDay(
      [meal('午餐', [['米饭', '主食']])],
      0,
      new Set(),
      clockAt(12, 30),
    )
    const detail = dim(r, DietQuality.ID_REGULARITY).detail
    expect(detail).toContain('今天已记录午餐')
    expect(detail).toContain('，晚餐还没到时候，不算漏餐')
    expect(detail).not.toContain('午餐、晚餐还没到时候')
  })

  test('partial day regularity becomes good when due meals are covered', () => {
    const r = DietQuality.analyzeDay(
      [
        meal('早餐', [['牛奶', '奶饮']]),
        meal('午餐', [['米饭', '主食']]),
      ],
      0,
      new Set(),
      clockAt(15, 10),
    )
    expect(dim(r, DietQuality.ID_REGULARITY).status).toBe(DietStatus.GOOD)
  })

  test('after dinner time partial day matches full day rule', () => {
    const late = DietQuality.analyzeDay(
      [meal('午餐', [['米饭', '主食']])],
      0,
      new Set(),
      clockAt(21, 30),
    )
    expect(dim(late, DietQuality.ID_REGULARITY).status).toBe(DietStatus.WARN)
    expect(dim(late, DietQuality.ID_REGULARITY).detail).not.toContain('还没到时候')
  })

  test('water thresholds', () => {
    expect(dim(report([meal('午餐', [['米饭', '主食']])], 0), DietQuality.ID_WATER).status).toBe(
      DietStatus.INFO,
    )
    expect(dim(report([meal('午餐', [['米饭', '主食']])], 500), DietQuality.ID_WATER).status).toBe(
      DietStatus.WARN,
    )
    expect(dim(report([meal('午餐', [['米饭', '主食']])], 1600), DietQuality.ID_WATER).status).toBe(
      DietStatus.GOOD,
    )
  })

  test('report has ten dimensions and summary reflects warnings', () => {
    const r = report([
      meal('午餐', [
        ['炸鸡', '蛋白质'],
        ['奶茶', '零食甜点'],
      ]),
    ])
    expect(r.dimensions.length).toBe(10)
    expect(r.hasWarn).toBe(true)
    expect(r.summary).toContain('种食物')
    expect(r.summary.trim()).not.toBe('')
  })

  // ---- 特定人群 ----

  test('detect pregnancy lactation elderly child teen vegetarian from memories', () => {
    expect(DietGroupRules.detect([mem(MemoryCategory.STAGE, '怀孕 20 周')])).toEqual(
      new Set([SpecialGroup.PREGNANCY]),
    )
    expect(DietGroupRules.detect([mem(MemoryCategory.STAGE, '哺乳期')])).toEqual(
      new Set([SpecialGroup.LACTATION]),
    )
    expect(DietGroupRules.detect([mem(MemoryCategory.PROFILE, '68 岁')])).toEqual(
      new Set([SpecialGroup.ELDERLY]),
    )
    expect(DietGroupRules.detect([mem(MemoryCategory.PROFILE, '6 岁')])).toEqual(
      new Set([SpecialGroup.CHILD]),
    )
    expect(DietGroupRules.detect([mem(MemoryCategory.PROFILE, '15岁')])).toEqual(
      new Set([SpecialGroup.TEEN]),
    )
    expect(DietGroupRules.detect([mem(MemoryCategory.DIET, '吃素')])).toEqual(
      new Set([SpecialGroup.VEGETARIAN]),
    )
  })

  test('age bands are child 1-11 teen 12-17 adult 18-64 elderly 65+', () => {
    const groupsFor = (age: number) =>
      DietGroupRules.detect([mem(MemoryCategory.PROFILE, `${age} 岁`)])

    expect(groupsFor(11)).toEqual(new Set([SpecialGroup.CHILD]))
    expect(groupsFor(12)).toEqual(new Set([SpecialGroup.TEEN]))
    expect(groupsFor(17)).toEqual(new Set([SpecialGroup.TEEN]))
    expect(groupsFor(18).size).toBe(0)
    expect(groupsFor(35).size).toBe(0)
    expect(groupsFor(64).size).toBe(0)
    expect(groupsFor(65)).toEqual(new Set([SpecialGroup.ELDERLY]))
  })

  test('detect ignores family category and unrelated profile', () => {
    expect(DietGroupRules.detect([mem(MemoryCategory.FAMILY, '女儿 5 岁')]).size).toBe(0)
    expect(DietGroupRules.detect([mem(MemoryCategory.PROFILE, '身高 175cm')]).size).toBe(0)
  })

  test('pregnancy adds special dimensions when passed', () => {
    const r = DietQuality.analyzeDay(
      [
        meal('午餐', [
          ['牛奶', '奶类'],
          ['炒菠菜', '蔬菜'],
        ]),
      ],
      0,
      new Set([SpecialGroup.PREGNANCY]),
    )
    expect(r.special.length).toBe(2)
    expect(r.special.some((it) => it.id === 'g_pregnancy_nutrition')).toBe(true)
    expect(r.special.find((it) => it.id === 'g_pregnancy_nutrition')!.status).toBe(
      DietStatus.GOOD,
    )
  })

  test('elderly warns when protein sources are missing', () => {
    const r = DietQuality.analyzeDay(
      [meal('午餐', [['白粥', '主食']])],
      0,
      new Set([SpecialGroup.ELDERLY]),
    )
    expect(r.special.find((it) => it.id === 'g_elderly')!.status).toBe(DietStatus.WARN)
  })

  test('no groups means no special dimensions', () => {
    const r = report([meal('午餐', [['米饭', '主食']])])
    expect(r.special.length).toBe(0)
  })

  test('tagHintsCanSupplyProcessingAndDarkVeg', () => {
    const m = DietMeal('午餐', BASE, [
      DietFood('自制鸡腿', '蛋白质', new Set([FoodTag.FRIED])),
      DietFood('米饭', '主食'),
      DietFood('时蔬', '蔬菜', new Set([FoodTag.DARK_VEG])),
    ])
    const r = DietQuality.analyzeDay([m])
    // tagHints 提供 FRIED；单次炸只 INFO（≥2 才 WARN）
    expect(dim(r, DietQuality.ID_OIL_SALT).status).toBe(DietStatus.INFO)
    expect(dim(r, DietQuality.ID_VEG_FRUIT).status).not.toBe(DietStatus.WARN)

    const withPickled = DietMeal('午餐', BASE, [
      DietFood('自制鸡腿', '蛋白质', new Set([FoodTag.FRIED])),
      DietFood('榨菜', '蔬菜', new Set([FoodTag.PICKLED_SALTED])),
    ])
    expect(
      dim(DietQuality.analyzeDay([withPickled]), DietQuality.ID_OIL_SALT).status,
    ).toBe(DietStatus.WARN)
  })

  // ---- 升糖倾向 ----

  test('glycemic dimension warns when two high GI staples in one day', () => {
    const r = report([
      meal('午餐', [
        ['大米饭', '主食'],
        ['馒头', '主食'],
      ]),
    ])
    const g = dim(r, DietQuality.ID_GLYCEMIC)
    expect(g.status).toBe(DietStatus.WARN)
    expect(g.detail).toContain('GI')
    // 位置紧跟添加糖之后、规律进餐之前，界面按此顺序展示
    expect(r.dimensions.findIndex((it) => it.id === DietQuality.ID_GLYCEMIC)).toBe(7)
  })

  test('glycemic dimension is good when matched foods are all low GI', () => {
    const g = dim(
      report([
        meal('早餐', [
          ['苹果', '水果'],
          ['牛奶', '奶类'],
        ]),
      ]),
      DietQuality.ID_GLYCEMIC,
    )
    expect(g.status).toBe(DietStatus.GOOD)
    expect(g.detail).toContain('低 GI')
  })

  test('same meal protein buffers high GI staple into info', () => {
    const g = dim(
      report([
        meal('午餐', [
          ['米饭', '主食'],
          ['牛奶', '奶类'],
        ]),
      ]),
      DietQuality.ID_GLYCEMIC,
    )
    expect(g.status).toBe(DietStatus.INFO)
    expect(g.detail).toContain('同餐')
  })

  test('braised cooking alone counts toward oil salt', () => {
    const m = DietMeal('午餐', BASE, [
      DietFood('红烧肉', '蛋白质', new Set(), CookingMethod.BRAISED.key),
    ])
    expect(dim(DietQuality.analyzeDay([m]), DietQuality.ID_OIL_SALT).status).toBe(DietStatus.INFO)
  })

  test('tipsSuggestFixesForWarnedDimensions', () => {
    const m = DietMeal('午餐', BASE, [
      DietFood('炸鸡', '蛋白质', new Set([FoodTag.FRIED])),
      DietFood('可乐', '零食甜点', new Set([FoodTag.SUGARY_DRINK])),
    ])
    const r = DietQuality.analyzeDay([m])
    expect(r.hasWarn).toBe(true)
    expect(r.tips.length > 0).toBe(true)
    expect(Math.min(r.tips.length, 3)).toBe(3)
  })

  // ---- 过去日期与记录完整度 ----

  test('past day wording says this day instead of today', () => {
    const past = DietQuality.analyzeDay([
      meal('早餐', [['牛奶', '奶类']], BASE),
      meal(
        '午餐',
        [
          ['米饭', '主食'],
          ['青菜', '蔬菜'],
        ],
        BASE + 4 * HOUR,
      ),
    ])
    const texts = [...past.dimensions.map((it) => it.detail), past.summary]
    expect(texts.some((it) => it.includes('今天'))).toBe(false)
    expect(dim(past, DietQuality.ID_DIVERSITY).detail.startsWith('这天')).toBe(true)
    expect(dim(past, DietQuality.ID_WATER).detail).toBe('这天没有饮水记录。')
    expect(past.summary.startsWith('这天吃了')).toBe(true)
  })

  test('today keeps today wording', () => {
    const today = DietQuality.analyzeDay(
      [meal('早餐', [['牛奶', '奶类']])],
      0,
      new Set(),
      clockAt(12),
    )
    expect(dim(today, DietQuality.ID_DIVERSITY).detail.startsWith('今天')).toBe(true)
    expect(dim(today, DietQuality.ID_WATER).detail).toBe('今天还没有饮水记录。')
  })

  test('past day with fewer than two main meals is incomplete and has no warn', () => {
    const r = pastDay([meal('早餐', [['米饭', '主食']])])
    expect(r.hasWarn).toBe(false)
    expect(r.summary).toContain('记录不全')
    expect(r.tips.length).toBe(0)
  })

  test('complete past day still warns and today with one meal is not incomplete', () => {
    const past = pastDay([
      meal('早餐', [['奶茶', '零食甜点']], BASE),
      meal('午餐', [['米饭', '主食']], BASE + 4 * HOUR),
    ])
    expect(past.recordIncomplete).toBe(false)
    expect(past.mainMealCount).toBe(2)
    expect(dim(past, DietQuality.ID_SUGAR).status).toBe(DietStatus.WARN)

    const today = DietQuality.analyzeDay(
      [meal('早餐', [['奶茶', '零食甜点']])],
      0,
      new Set(),
      clockAt(9),
      true,
    )
    expect(today.recordIncomplete).toBe(false)
    expect(dim(today, DietQuality.ID_SUGAR).status).toBe(DietStatus.WARN)
  })

  test('sparse water log on a past day is not judged as a shortfall', () => {
    const meals = [
      meal('早餐', [['鸡蛋', '蛋白质']], BASE),
      meal('午餐', [['米饭', '主食']], BASE + 4 * HOUR),
    ]
    const past = DietQuality.analyzeDay(meals, 250, new Set(), null, true)
    expect(past.recordIncomplete).toBe(false)
    expect(dim(past, DietQuality.ID_WATER).status).toBe(DietStatus.INFO)
    expect(dim(past, DietQuality.ID_WATER).detail).toBe('这天只记了约 250 ml 饮水，可能没记全。')

    // 记够了照常算良好；一杯没记和记了一杯同样是「留意」，多记不会让评价变差。
    expect(
      dim(DietQuality.analyzeDay(meals, 1600, new Set(), null, true), DietQuality.ID_WATER).status,
    ).toBe(DietStatus.GOOD)
    expect(
      dim(DietQuality.analyzeDay(meals, 0, new Set(), null, true), DietQuality.ID_WATER).status,
    ).toBe(DietStatus.INFO)

    // 今天、以及没打开开关的调用方，仍按饮水量阈值判「需补」。
    const today = DietQuality.analyzeDay(meals, 250, new Set(), clockAt(20), true)
    expect(dim(today, DietQuality.ID_WATER).status).toBe(DietStatus.WARN)
    expect(dim(today, DietQuality.ID_WATER).detail).toBe('今天饮水约 250 ml。')
    expect(dim(DietQuality.analyzeDay(meals, 250), DietQuality.ID_WATER).status).toBe(
      DietStatus.WARN,
    )
  })

  test('without the flag a past day is judged as a whole day', () => {
    // 饮食页、咨询工具等调用方不传开关：只记一顿的日子也照整天逐项评估。
    const r = report([
      meal('午餐', [
        ['炸鸡', '蛋白质'],
        ['榨菜', '蔬菜'],
      ]),
    ])
    expect(r.recordIncomplete).toBe(false)
    expect(dim(r, DietQuality.ID_OIL_SALT).status).toBe(DietStatus.WARN)
  })

  test('incomplete past day with only snacks says so', () => {
    const r = pastDay([meal('加餐', [['苹果', '水果']])])
    expect(r.recordIncomplete).toBe(true)
    expect(r.mainMealCount).toBe(0)
    expect(r.summary).toBe('这天只记了加餐，记录不全，不逐项评估。')
  })

  test('past empty day does not say today', () => {
    const r = DietQuality.analyzeDay([])
    expect(r.summary).toBe('这天没有记录。')
    expect(
      DietQuality.analyzeDay([], 0, new Set(), clockAt(9)).summary,
    ).toBe('今天还没有记录，先记一餐看看结构吧。')
  })

  test('veg fruit wording reads naturally', () => {
    const detail = (...foods: [string, string][]) =>
      dim(report([meal('午餐', foods)]), DietQuality.ID_VEG_FRUIT).detail
    expect(detail(['炒菠菜', '蔬菜'])).toBe('有蔬菜且含深色蔬菜，但没记录到水果。')
    expect(detail(['炒菠菜', '蔬菜'], ['苹果', '水果'])).toBe('有蔬菜且含深色蔬菜，也有水果。')
    expect(detail(['炒冬瓜', '蔬菜'], ['苹果', '水果'])).toBe(
      '有蔬菜和水果，但没看到深色蔬菜。',
    )
    expect(detail(['炒冬瓜', '蔬菜'])).toBe('有蔬菜，但没看到深色蔬菜，也没记录到水果。')
    expect(detail(['苹果', '水果'])).toBe('有水果，但没记录到蔬菜。')
    expect(detail(['米饭', '主食'])).toBe('没记录到蔬菜和水果。')
  })
})

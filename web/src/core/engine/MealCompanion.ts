import { DietStatus, DietQuality, FoodTagger, FoodTag, type DietDayReport } from './DietQuality'
import { EatingMethod, formatDuration, formatMinutes, type EatingMealPlan, type EatingScheduleInput, type MealTimeSample } from './EatingMethod'
import { MealClock } from './MealClock'
import { FoodNutrition, type DailyNutritionTarget } from './MealLog'
import type { DietSchoolDayReport } from './DietSchoolFit'

/**
 * 含情境、餐后体感与营养估算的餐食记录视图，供陪伴教练与个人规律分析使用。
 */
export interface MealCompanionRecord {
  dateKey: string
  mealType: string
  eatenAt: number
  foods: import('./DietQuality').DietFood[]
  context: string
  satiety: string
  feelings: Set<string>
  nutrition: FoodNutrition | null
}

export function MealCompanionRecord(
  dateKey: string,
  mealType: string,
  eatenAt: number,
  foods: import('./DietQuality').DietFood[],
  context = '',
  satiety = '',
  feelings: Set<string> = new Set(),
  nutrition: FoodNutrition | null = null,
): MealCompanionRecord {
  return { dateKey, mealType, eatenAt, foods, context, satiety, feelings, nutrition }
}

/** 下一餐行动建议。 */
export interface NextMealSuggestion {
  /** 建议归属的餐次，如「午餐」「晚餐」「明日早餐」。 */
  mealLabel: string
  /** 一句话核心方向。 */
  headline: string
  /** 可直接照抄的搭配例子。 */
  example: string
  /** 为什么这样推荐（对应今天缺口或热量/蛋白余量）。 */
  reason: string
}

export function NextMealSuggestion(
  mealLabel: string,
  headline: string,
  example: string,
  reason: string,
): NextMealSuggestion {
  return { mealLabel, headline, example, reason }
}

/** 个人饮食规律发现（纯本地规则，仅在有真实重复证据时输出，绝不编造）。 */
export interface PersonalPattern {
  id: string
  title: string
  detail: string
  tip: string
  tone: PatternTone
}

export function PersonalPattern(
  id: string,
  title: string,
  detail: string,
  tip: string,
  tone: PatternTone,
): PersonalPattern {
  return { id, title, detail, tip, tone }
}

export enum PatternTone {
  GOOD = 'GOOD',
  INFO = 'INFO',
  WARN = 'WARN',
}

function mergedTags(food: import('./DietQuality').DietFood): Set<FoodTag> {
  return new Set<FoodTag>([...FoodTagger.tags(food.name, food.category), ...food.tagHints])
}

/** 仅当存在唯一最高频餐次时返回该餐次名；平票时返回 null 避免随意点名。 */
function uniqueMostCommonMealType(records: MealCompanionRecord[]): string | null {
  const counts = new Map<string, number>()
  for (const r of records) counts.set(r.mealType, (counts.get(r.mealType) ?? 0) + 1)
  if (counts.size === 0) return null
  let maxVal = -Infinity
  for (const v of counts.values()) if (v > maxVal) maxVal = v
  const winners = [...counts.entries()].filter(([, v]) => v === maxVal).map(([k]) => k)
  return winners.length === 1 ? winners[0] : null
}

/**
 * 饮食陪伴引擎（纯本地确定性规则）：
 * 1. 基于当天结构缺口 + 热量/蛋白余量 + 当前时段，生成下一餐可直接照抄的补齐方案；
 * 2. 基于近 7–14 天餐食与餐后体感/用餐场景，发现用户个人的真实规律；
 * 3. 计算连续记录天数（Streak），强化正向陪伴。
 */
export const MealCompanion = {
  /** 解析包装净含量文本（如「50g」「250mL」「净含量 120克」「30g×6」「6×30g」），返回默认单份克数。 */
  parseNetContentGrams(netContent: string | null | undefined): number | null {
    if (netContent === null || netContent === undefined || netContent.trim() === '') return null
    const text = netContent.trim()
    // 1) 后置乘数单小包：如「30g×6」「25克*10袋」
    const suffixMulti = /(\d+(?:\.\d+)?)\s*(?:g|G|克|ml|mL|ML|毫升)\s*[×xX*]\s*(\d+)/.exec(text)
    if (suffixMulti !== null) {
      const unit = Number.parseFloat(suffixMulti[1])
      if (Number.isFinite(unit) && unit >= 1.0 && unit <= 1500.0) return unit
    }
    // 2) 前置乘数单小包：如「6×30g」「10袋*25克」
    const prefixMulti =
      /(\d+)\s*(?:袋|包|瓶|罐|支|条|盒|个)?\s*[×xX*]\s*(\d+(?:\.\d+)?)\s*(?:g|G|克|ml|mL|ML|毫升)/.exec(text)
    if (prefixMulti !== null) {
      const unit = Number.parseFloat(prefixMulti[2])
      if (Number.isFinite(unit) && unit >= 1.0 && unit <= 1500.0) return unit
    }
    // 3) 单一规格：如「50g」「3g」「250mL」「5kg」
    const single = /(\d+(?:\.\d+)?)\s*(kg|KG|千克|公斤|L|升|g|G|克|ml|mL|ML|毫升)/.exec(text)
    if (single !== null) {
      const raw = Number.parseFloat(single[1])
      if (!Number.isFinite(raw) || raw <= 0.0) return null
      const unit = single[2].toLowerCase()
      const grams = ['kg', '千克', '公斤', 'l', '升'].includes(unit) ? raw * 1000.0 : raw
      // 小包装放宽至 1g（咖啡粉/海苔等）。大包装保留真实克数，确认页再让用户改成实际吃了多少。
      return grams >= 1.0 && grams <= 5000.0 ? grams : null
    }
    return null
  },

  /** 计算截至今天的连续记录天数（今天未记但昨天记了也算延续中的 streak）。 */
  computeStreak(recordedDateKeys: Set<string>, recentDateKeysDesc: string[]): number {
    if (recordedDateKeys.size === 0 || recentDateKeysDesc.length === 0) return 0
    let startIdx = 0
    if (!recordedDateKeys.has(recentDateKeysDesc[0])) {
      if (recentDateKeysDesc.length < 2 || !recordedDateKeys.has(recentDateKeysDesc[1])) return 0
      startIdx = 1
    }
    let count = 0
    for (let i = startIdx; i < recentDateKeysDesc.length; i++) {
      if (recordedDateKeys.has(recentDateKeysDesc[i])) count++
      else break
    }
    return count
  },

  /**
   * 根据今日已吃情况、目标余量、进食方法/时间窗、饮食流派与当前时刻，生成下一餐直接可用的建议。
   * 今日尚无记录时返回 null（先引导记录第一餐）。
   *
   * @param loggedMealTypes 今日已记录的餐次（如 setOf("早餐", "午餐", "晚餐")），用于避免刚吃完晚餐仍推荐晚餐。
   */
  suggestNextMeal(
    report: DietDayReport,
    consumed: FoodNutrition | null,
    target: DailyNutritionTarget | null,
    nowMillis: number,
    schoolFit: DietSchoolDayReport | null = null,
    loggedMealTypes: Set<string> = new Set(),
    eatingSchedule?: EatingScheduleInput | null,
    mealsToday: readonly MealTimeSample[] = [],
  ): NextMealSuggestion | null {
    if (report.foodKinds <= 0) return null
    const plan: EatingMealPlan | null = eatingSchedule
      ? EatingMethod.plan(eatingSchedule, mealsToday, nowMillis)
      : null
    const activePlan = plan && plan.active ? plan : null
    const phase = MealClock.phaseOf(nowMillis, activePlan)
    const hasDinner = loggedMealTypes.has(MealClock.DINNER)
    const hasLunch = loggedMealTypes.has(MealClock.LUNCH)
    const tomorrowLabel = activePlan ? activePlan.tomorrowFirstMealLabel : '明日早餐'

    const warnIds = new Set(
      report.dimensions.filter((it) => it.status === DietStatus.WARN).map((it) => it.id),
    )
    const infoIds = new Set(
      report.dimensions.filter((it) => it.status === DietStatus.INFO).map((it) => it.id),
    )
    const schoolId = schoolFit?.schoolId ?? eatingSchedule?.dietSchoolId ?? null
    const isLowCarbOrKeto = schoolId === 'keto' || schoolId === 'low_carb'
    const isVegetarian =
      schoolId === 'vegetarian_flexitarian' ||
      report.special.some((d) => d.id === 'g_vegetarian')

    const needsVeg = warnIds.has(DietQuality.ID_VEG_FRUIT) || infoIds.has(DietQuality.ID_VEG_FRUIT)
    const proteinShort =
      target !== null && consumed !== null && consumed.protein < target.proteinGrams * 0.55
    const needsProtein = warnIds.has(DietQuality.ID_PROTEIN) || proteinShort
    const needsWholeGrain =
      !isLowCarbOrKeto &&
      (warnIds.has(DietQuality.ID_WHOLE_GRAIN) || infoIds.has(DietQuality.ID_WHOLE_GRAIN))
    const needsDairyBean = warnIds.has(DietQuality.ID_DAIRY_SOY_NUTS)
    const heavyOilSalt = warnIds.has(DietQuality.ID_OIL_SALT)
    const hasNotableGap = needsVeg || needsProtein || needsWholeGrain || needsDairyBean

    let nextLabel: string
    let isPreCloseSnack = false
    if (activePlan) {
      if (activePlan.eatingClosedToday || activePlan.windowPhase === 'closing_soon') {
        nextLabel = tomorrowLabel
      } else if (activePlan.isTimeRestricted) {
        const remainingExpected = activePlan.expectedMainMeals.filter((m) => !loggedMealTypes.has(m))
        const upcomingUnlogged = phase.upcomingMainMeals.filter((m) => !loggedMealTypes.has(m))
        if (upcomingUnlogged.length > 0) {
          nextLabel = upcomingUnlogged[0]!
        } else if (remainingExpected.length > 0 && activePlan.remainingWindowMinutes !== null && activePlan.remainingWindowMinutes >= 45) {
          nextLabel = remainingExpected[remainingExpected.length - 1]!
        } else if (hasNotableGap && activePlan.remainingWindowMinutes !== null && activePlan.remainingWindowMinutes >= 45) {
          nextLabel = '关窗前轻量补餐'
          isPreCloseSnack = true
        } else {
          nextLabel = tomorrowLabel
        }
      } else if (activePlan.method.id === 'no_late_snack') {
        if (activePlan.skippedMainMeals.includes(MealClock.DINNER)) {
          nextLabel = hasLunch ? tomorrowLabel : MealClock.LUNCH
        } else if (phase.key === 'breakfast' || phase.key === 'morning') {
          nextLabel = hasDinner ? tomorrowLabel : hasLunch ? MealClock.DINNER : MealClock.LUNCH
        } else if (phase.key === 'lunch' || phase.key === 'afternoon' || phase.key === 'dinner') {
          nextLabel = hasDinner ? tomorrowLabel : MealClock.DINNER
        } else {
          nextLabel = tomorrowLabel
        }
      } else {
        // eat_order：按常规三餐节奏
        if (phase.key === 'breakfast' || phase.key === 'morning') {
          nextLabel = hasDinner ? tomorrowLabel : hasLunch ? MealClock.DINNER : MealClock.LUNCH
        } else if (phase.key === 'lunch' || phase.key === 'afternoon') {
          nextLabel = hasDinner ? tomorrowLabel : MealClock.DINNER
        } else if (phase.key === 'dinner') {
          nextLabel = !hasDinner && phase.upcomingMainMeals.includes(MealClock.DINNER) ? MealClock.DINNER : tomorrowLabel
        } else {
          nextLabel = tomorrowLabel
        }
      }
    } else if (phase.key === 'breakfast' || phase.key === 'morning') {
      nextLabel = hasDinner ? '明日早餐' : hasLunch ? '晚餐' : '午餐'
    } else if (phase.key === 'lunch' || phase.key === 'afternoon') {
      nextLabel = hasDinner ? '明日早餐' : '晚餐'
    } else if (phase.key === 'dinner') {
      nextLabel =
        !hasDinner && phase.upcomingMainMeals.includes(MealClock.DINNER) ? '晚餐' : '明日早餐'
    } else {
      nextLabel = '明日早餐'
    }

    const isTomorrow = nextLabel.startsWith('明日') || nextLabel === '下次开窗首餐'
    const kcalRemaining =
      target !== null && consumed !== null && consumed.kcal > 0
        ? Math.round(target.kcal - consumed.kcal)
        : null
    const tightBudget =
      kcalRemaining !== null && kcalRemaining < 450 && !isTomorrow

    const parts: string[] = []
    const reasons: string[] = []
    if (needsVeg) {
      parts.push(isPreCloseSnack ? '一小份圣女果/黄瓜或焯绿叶菜' : '1 份深色绿叶菜（西兰花/菠菜/油麦菜）')
      reasons.push('今日蔬果偏少')
    }
    if (needsProtein) {
      if (isVegetarian) {
        parts.push(isPreCloseSnack ? '1 杯无糖豆浆/希腊酸奶或 1 个水煮蛋' : '豆腐/豆干/毛豆或鸡蛋、酸奶')
      } else if (isPreCloseSnack) {
        parts.push('1 个水煮蛋/一小盒无糖酸奶或几片酱牛肉')
      } else {
        parts.push(
          heavyOilSalt || tightBudget
            ? '清蒸鱼/水煮虾/鸡胸或嫩豆腐'
            : '鱼虾/蛋/瘦肉或豆腐',
        )
      }
      if (proteinShort) {
        const gap = Math.max(10, Math.round(target!.proteinGrams - consumed!.protein))
        reasons.push(`蛋白还差约 ${gap}g`)
      } else {
        reasons.push('优质蛋白来源待补齐')
      }
    }
    if (needsWholeGrain && parts.length < 3) {
      parts.push(tightBudget ? '小半碗杂粮饭或半根玉米' : '杂粮饭/燕麦或蒸红薯')
      reasons.push('全谷杂粮还没吃到')
    }
    if (needsDairyBean && parts.length < 2) {
      parts.push('一杯无糖酸奶/纯奶或豆浆')
      reasons.push('奶豆坚果暂缺')
    }

    // 进食节律上下文附注
    let rhythmNote = ''
    if (activePlan) {
      if (isTomorrow && activePlan.eatingClosedToday) {
        rhythmNote =
          activePlan.method.id === 'no_late_snack'
            ? `已过 ${formatMinutes(activePlan.cutoffMinutes ?? 20 * 60)} 睡前禁食时间，今晚补水即可，缺口留到${nextLabel}`
            : `今日${activePlan.method.shortLabel}窗口已收口，进入空腹期多喝温水或无糖茶，缺口留到${nextLabel}`
      } else if (isTomorrow && activePlan.windowPhase === 'closing_soon') {
        rhythmNote = `距今日关窗不足 30 分钟，不必硬加餐，留到${nextLabel}再补`
      } else if (isPreCloseSnack && activePlan.windowEndMinutes !== null) {
        const leftText = activePlan.remainingWindowMinutes !== null ? `（距关窗约 ${formatDuration(activePlan.remainingWindowMinutes)}）` : ''
        rhythmNote = `请在 ${formatMinutes(activePlan.windowEndMinutes)} 关窗前轻量补充${leftText}`
      } else if (!isTomorrow && activePlan.isTimeRestricted && activePlan.windowEndMinutes !== null) {
        rhythmNote = `记得在 ${formatMinutes(activePlan.windowEndMinutes)} 前结束本餐`
      } else if (!isTomorrow && activePlan.method.id === 'no_late_snack' && nextLabel === MealClock.DINNER) {
        rhythmNote = `建议在 ${formatMinutes(activePlan.cutoffMinutes ?? 20 * 60)} 前吃完晚餐`
      } else if (activePlan.method.id === 'eat_order') {
        rhythmNote = '按「先菜 → 再蛋肉豆 → 最后主食」顺序吃更稳血糖'
      }
    }

    const withRhythm = (base: string): string => {
      if (rhythmNote === '') return base
      return base === '' ? rhythmNote : `${rhythmNote}；${base}`
    }

    // 若流派有明确缺口且常规维度基本齐了，优先采纳流派提示
    const schoolWarn = schoolFit?.gaps.find((it) => it.status === DietStatus.WARN)
    if (parts.length === 0 && schoolWarn !== undefined && schoolWarn !== null) {
      return NextMealSuggestion(
        nextLabel,
        `${nextLabel}贴合「${schoolFit!.schoolTitle}」补齐一项`,
        schoolWarn.advice,
        withRhythm(schoolWarn.detail),
      )
    }

    if (parts.length === 0) {
      let budgetNote: string
      if (tightBudget) {
        budgetNote = `今日热量余量约 ${kcalRemaining} kcal，${nextLabel}清淡七分饱即可。`
      } else if (kcalRemaining !== null && !isTomorrow) {
        budgetNote = `今日热量余量约 ${kcalRemaining} kcal，继续按「半盘菜 + 掌心蛋白 + 拳头主食」搭配。`
      } else {
        budgetNote = `今天结构已经很均衡，${nextLabel}保持清淡多样就好。`
      }
      const balancedExample = isTomorrow
        ? isLowCarbOrKeto
          ? isVegetarian
            ? '煎蛋/豆腐 + 焯绿叶菜 + 一杯无糖豆浆或坚果'
            : '2 个鸡蛋 + 绿叶菜/牛油果 + 一杯无糖纯奶或豆浆'
          : isVegetarian
            ? '全麦面包/燕麦 + 1 个鸡蛋或豆腐 + 一杯无糖豆浆'
            : '全麦面包/燕麦 + 1 个鸡蛋 + 一杯纯奶或无糖豆浆'
        : isLowCarbOrKeto
          ? isVegetarian
            ? '清炒时蔬 + 豆腐/鸡蛋 + 一小把原味坚果'
            : '清炒时蔬 + 掌心大小鱼/瘦肉 + 少许坚果或牛油果'
          : isVegetarian
            ? '清炒时蔬 + 豆腐/豆干或鸡蛋 + 半碗杂粮饭'
            : '清炒时蔬 + 掌心大小鱼/瘦肉 + 半碗杂粮饭'
      return NextMealSuggestion(
        nextLabel,
        `${nextLabel}保持均衡节奏`,
        balancedExample,
        withRhythm(budgetNote),
      )
    }

    let headline: string
    if (heavyOilSalt) headline = `${nextLabel}改清淡蒸煮，把蔬果补回来`
    else if (tightBudget) headline = `${nextLabel}高蛋白高纤维、控油控主食`
    else if (needsVeg && needsProtein) headline = `${nextLabel}优先补绿叶菜和优质蛋白`
    else if (needsVeg) headline = `${nextLabel}重点补一份深色蔬菜`
    else if (needsProtein) headline = `${nextLabel}把优质蛋白拉起来`
    else headline = `${nextLabel}补齐「${reasons[0]}」`

    let budgetSuffix = ''
    if (kcalRemaining !== null && !isTomorrow) {
      budgetSuffix =
        kcalRemaining > 0
          ? `；今日余量约 ${kcalRemaining} kcal`
          : '；今日热量已接近上限，建议清淡少油'
    }

    return NextMealSuggestion(
      nextLabel,
      headline,
      parts.join(' + '),
      withRhythm([...new Set(reasons)].join('、') + budgetSuffix),
    )
  },

  /**
   * 分析近 7–14 天的餐食与体感/场景，找出真正重复出现的个人规律（至少 2 次才触发）。
   *
   * @param todayDateKey 当前日期键（用户本地日期）；与 nowMillis 一起用于在今天未过完时，
   *   避免把尚未吃完的当天拉进多日均值，导致虚假「热量/蛋白偏低」提醒。
   */
  analyzePatterns(
    records: MealCompanionRecord[],
    target: DailyNutritionTarget | null = null,
    todayDateKey: string | null = null,
    nowMillis = 0,
    eatingSchedule?: EatingScheduleInput | null,
    todayMeals: readonly MealTimeSample[] = [],
  ): PersonalPattern[] {
    if (records.length < 2) return []
    const result: PersonalPattern[] = []

    // 1. 餐后「犯困」与精制主食/偏饱关联
    const sleepyMeals = records.filter((it) => it.feelings.has('犯困'))
    if (sleepyMeals.length >= 2) {
      const refinedSleepy = sleepyMeals.filter((m) =>
        m.foods.some((f) => {
          const tags = mergedTags(f)
          return tags.has(FoodTag.REFINED_GRAIN) && !tags.has(FoodTag.WHOLE_GRAIN)
        }),
      ).length
      const peakMeal = uniqueMostCommonMealType(sleepyMeals)
      const detail =
        refinedSleepy >= 2
          ? `近期记录了 ${sleepyMeals.length} 次餐后犯困，其中 ${refinedSleepy} 次搭配了较多精制米面。`
          : peakMeal !== null
            ? `近期有 ${sleepyMeals.length} 次餐后出现犯困，多集中在${peakMeal}后。`
            : `近期有 ${sleepyMeals.length} 次餐后出现犯困，分布在多个餐次。`
      result.push(
        PersonalPattern(
          'sleepy_pattern',
          '餐后犯困线索',
          detail,
          '试试把一半主食换成杂粮/玉米，或调整进餐顺序：先吃蔬菜和蛋白质，最后吃主食。',
          PatternTone.WARN,
        ),
      )
    }

    // 2. 餐后「胀气 / 胃不适」线索（食材按餐去重，防止同一餐重复录入误判为多次）
    const gutMeals = records.filter((it) => it.feelings.has('胀气') || it.feelings.has('胃不适'))
    if (gutMeals.length >= 2) {
      const counts = new Map<string, number>()
      for (const m of gutMeals) {
        const names = new Set(
          m.foods.map((f) => f.name.trim()).filter((n) => n !== ''),
        )
        for (const n of names) counts.set(n, (counts.get(n) ?? 0) + 1)
      }
      const commonFoods = [...counts.entries()]
        .filter(([, count]) => count >= 2)
        .sort((a, b) => b[1] - a[1] || (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
        .slice(0, 2)
        .map(([name]) => name)
      const detail =
        commonFoods.length > 0
          ? `有 ${gutMeals.length} 次出现胀气或胃部不适，期间重复出现：${commonFoods.join('、')}。`
          : `近期有 ${gutMeals.length} 次记录胀气或胃不适，建议放慢进食速度、留意产气或重油食材。`
      result.push(
        PersonalPattern(
          'gut_pattern',
          '肠胃体感提示',
          detail,
          '下次吃相似搭配时可以减量观察，或向顾问咨询适合自己的温和替代食材。',
          PatternTone.WARN,
        ),
      )
    }

    // 3. 外卖占比与油盐倾向
    const takeaway = records.filter((it) => it.context === '外卖')
    const contextTagged = records.filter((it) => it.context.trim() !== '').length
    if (takeaway.length >= 3 && contextTagged >= 3) {
      const oilyCount = takeaway.filter(
        (m) =>
          m.foods.some((f) => {
            const tags = mergedTags(f)
            return (
              tags.has(FoodTag.FRIED) ||
              tags.has(FoodTag.PICKLED_SALTED) ||
              tags.has(FoodTag.PROCESSED_MEAT)
            )
          }) ||
          (m.nutrition !== null && m.nutrition.sodium > 1000.0),
      ).length
      const detail =
        oilyCount >= 2
          ? `近期点了 ${takeaway.length} 次外卖，其中 ${oilyCount} 次偏油或偏咸。`
          : `近期有 ${takeaway.length} 餐来自外卖（占已标注餐次的 ${Math.trunc((takeaway.length * 100) / contextTagged)}%）。`
      result.push(
        PersonalPattern(
          'takeaway_pattern',
          '外卖频率观察',
          detail,
          '点外卖时优先选清蒸/白灼/汤面少喝汤，随手多点一份青菜能稳住整天结构。',
          oilyCount >= 2 ? PatternTone.WARN : PatternTone.INFO,
        ),
      )
    }

    // 4. 饱腹感偏撑（最高餐次平票时不硬点名单一餐次）
    const overfull = records.filter((it) => it.satiety === '撑了' || it.satiety === '偏饱')
    if (overfull.length >= 2) {
      const peakType = uniqueMostCommonMealType(overfull)
      const title = peakType !== null ? `${peakType}容易吃撑` : '近期容易吃撑'
      const detail =
        peakType !== null
          ? `近期有 ${overfull.length} 次记录「偏饱/撑了」，集中在${peakType}。`
          : `近期有 ${overfull.length} 次记录「偏饱/撑了」，分布在多个餐次。`
      const tipPrefix = peakType !== null ? `${peakType}前` : '餐前'
      result.push(
        PersonalPattern(
          'satiety_pattern',
          title,
          detail,
          `${tipPrefix}先喝小半杯温水、放慢前 10 分钟节奏，到七八分饱停筷会更轻松。`,
          PatternTone.INFO,
        ),
      )
    }

    // 5. 正向规律：精力好 / 很满足
    const goodMeals = records.filter((it) => it.feelings.has('精力好') || it.feelings.has('很满足'))
    if (goodMeals.length >= 2) {
      const hasProteinAndVeg = goodMeals.filter((m) => {
        const tags = new Set<FoodTag>()
        for (const f of m.foods) for (const t of mergedTags(f)) tags.add(t)
        return (
          (tags.has(FoodTag.VEG) || tags.has(FoodTag.DARK_VEG)) &&
          (tags.has(FoodTag.EGG) ||
            tags.has(FoodTag.FISH) ||
            tags.has(FoodTag.POULTRY) ||
            tags.has(FoodTag.RED_MEAT) ||
            tags.has(FoodTag.SOY))
        )
      }).length
      const detail =
        hasProteinAndVeg >= 2
          ? `有 ${goodMeals.length} 次餐后感觉精力好/很满足，大多同时包含蔬菜和优质蛋白。`
          : `近期有 ${goodMeals.length} 餐吃后体感很舒服，已经慢慢找到适合自己的搭配。`
      result.push(
        PersonalPattern(
          'positive_feeling',
          '吃完状态好的搭配',
          detail,
          '可以把这类体感好的搭配记作「常吃」，忙碌时直接复用。',
          PatternTone.GOOD,
        ),
      )
    }

    // 6. 多日热量与蛋白质趋势（排除尚未过完的今天，至少 3 个完整日才触发）
    const todayPlan =
      eatingSchedule && nowMillis > 0
        ? EatingMethod.plan(eatingSchedule, todayMeals, nowMillis)
        : null
    const excludeToday =
      todayDateKey !== null &&
      nowMillis > 0 &&
      MealClock.phaseOf(nowMillis, todayPlan && todayPlan.active ? todayPlan : null).upcomingMainMeals.length > 0
    const byDateMap = new Map<string, FoodNutrition>()
    const seenDates = new Set<string>()
    for (const r of records) {
      if (excludeToday && r.dateKey === todayDateKey) continue
      seenDates.add(r.dateKey)
    }
    for (const dateKey of seenDates) {
      const withNut = records
        .filter((it) => it.dateKey === dateKey)
        .map((it) => it.nutrition)
        .filter((it): it is FoodNutrition => it !== null)
        .filter((it) => it.kcal > 0.0)
      if (withNut.length > 0) {
        byDateMap.set(
          dateKey,
          withNut.reduce((a, b) => a.plus(b), FoodNutrition.ZERO),
        )
      }
    }
    const byDate = [...byDateMap.values()]
    if (byDate.length >= 3) {
      const avgKcal = Math.round(
        byDate.reduce((sum, it) => sum + it.kcal, 0) / byDate.length,
      )
      const avgProtein = Math.round(
        byDate.reduce((sum, it) => sum + it.protein, 0) / byDate.length,
      )
      if (target !== null) {
        const targetP = Math.round(target.proteinGrams)
        const targetK = Math.round(target.kcal)
        const pGap = targetP - avgProtein
        const tone =
          pGap >= 15
            ? PatternTone.WARN
            : avgKcal > targetK + 300
              ? PatternTone.WARN
              : PatternTone.GOOD
        const detail = `近 ${byDate.length} 个完整日日均约 ${avgKcal} kcal（参考 ${targetK} kcal），蛋白质日均 ${avgProtein}g（参考 ${targetP}g）。`
        const tip =
          pGap >= 15
            ? `蛋白质平均偏低约 ${pGap}g，每天多加 1 个鸡蛋 + 1 杯奶/豆浆就能轻松补上。`
            : avgKcal > targetK + 300
              ? '日均热量略高于目标，先从减少含糖饮料、油炸和晚间加餐入手最轻松。'
              : '热量与蛋白质整体贴合你的目标节奏，保持这个稳定度即可。'
        result.push(
          PersonalPattern(
            'macro_trend',
            `近 ${byDate.length} 天能量与蛋白节奏`,
            detail,
            tip,
            tone,
          ),
        )
      }
    }

    return result.slice(0, 4)
  },
}

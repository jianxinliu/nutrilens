/**
 * [INPUT]: 依赖 ./MealItemsCodec、../ai/MealVision 的 MealCategories、../data/Entities 的 MealEntity、../app/Navigation 的 MealFoodEntry、../engine/MealLog 的 FoodNutrition、../engine/DietQuality 的 DietFood/DietMeal/DietQuality/FoodTag/SpecialGroup、../engine/GlycemicRules 的 GlycemicRules/MealBurden、../engine/MealCompanion 的 MealCompanionRecord
 * [OUTPUT]: 导出 toDietMeal、resolvedNutrition、glycemicBurden、toCompanionRecord、MealDayStatsResult 接口与 MealDayStats
 * [POS]: 单条餐食记录到引擎模型的转换与当天饮食聚合统计（对应 Android vm/MealDayStats.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import type { MealFoodEntry } from '../app/Navigation'
import type { MealEntity } from '../data/Entities'
import { MealCategories } from '../ai/MealVision'
import { DietFood, DietMeal, DietQuality, FoodTag, SpecialGroup } from '../engine/DietQuality'
import type { DietDayReport } from '../engine/DietQuality'
import type { EatingScheduleInput } from '../engine/EatingMethod'
import { GlycemicRules } from '../engine/GlycemicRules'
import type { MealBurden } from '../engine/GlycemicRules'
import { FoodNutrition } from '../engine/MealLog'
import { MealCompanionRecord } from '../engine/MealCompanion'
import { MealItemsCodec } from './MealItemsCodec'

/**
 * 把一条餐食记录转成引擎的 DietMeal：只保留有名字的食物，并把做法标签映射成 FoodTag。
 * 三处（当天统计、周统计、咨询注入）都用这一份，避免各写一遍导致口径漂移。
 */
export function toDietMeal(meal: MealEntity): DietMeal {
  const foods = MealItemsCodec.decode(meal.itemsJson)
    .foods.filter((it) => it.name.trim() !== '')
    .map((it) => {
      const hints = new Set<FoodTag>()
      for (const t of it.tags) {
        const tag = FoodTag.fromKey(t)
        if (tag !== null) hints.add(tag)
      }
      return DietFood(it.name, it.category, hints, it.cooking)
    })
  return DietMeal(meal.mealType, meal.eatenAt, foods)
}

function finiteNonNeg(raw: number | null | undefined): number {
  const v = raw ?? 0.0
  return Number.isFinite(v) ? Math.max(v, 0.0) : 0.0
}

/** 从单条餐食记录提取营养总计。零热量但含钠的饮品也算已估算，不能被热量过滤掉。 */
export function resolvedNutrition(meal: MealEntity): FoodNutrition | null {
  const k = meal.kcalMid
  if (k !== null && Number.isFinite(k) && k >= 0.0) {
    return new FoodNutrition(
      k,
      finiteNonNeg(meal.proteinG),
      finiteNonNeg(meal.fatG),
      finiteNonNeg(meal.carbG),
      finiteNonNeg(meal.fiberG),
      finiteNonNeg(meal.sodiumMg),
    )
  }
  const itemNuts: FoodNutrition[] = []
  for (const food of MealItemsCodec.decode(meal.itemsJson).foods) {
    if (food.nutrition !== null) itemNuts.push(food.nutrition)
  }
  if (itemNuts.length === 0) return null
  return itemNuts.reduce((a, b) => a.plus(b), FoodNutrition.ZERO)
}

/**
 * 单餐升糖负担：用这一餐的食物对 GI 表，再乘上估算碳水。
 * 只给低/中/高三档，碳水估不出来时返回 null 档，不猜。
 */
export function glycemicBurden(meal: MealEntity): MealBurden {
  return GlycemicRules.mealBurden(toDietMeal(meal).foods, resolvedNutrition(meal)?.carbs ?? null)
}

/** 转为陪伴引擎记录（带场景、饱腹感、餐后体感与营养）。 */
export function toCompanionRecord(meal: MealEntity, dateKey: string): MealCompanionRecord {
  const decoded = MealItemsCodec.decode(meal.itemsJson)
  const foods = decoded.foods
    .filter((it) => it.name.trim() !== '')
    .map((it) => {
      const hints = new Set<FoodTag>()
      for (const t of it.tags) {
        const tag = FoodTag.fromKey(t)
        if (tag !== null) hints.add(tag)
      }
      return DietFood(it.name, it.category, hints, it.cooking)
    })
  return MealCompanionRecord(
    dateKey,
    meal.mealType,
    meal.eatenAt,
    foods,
    decoded.journal.context,
    decoded.journal.satiety,
    new Set(decoded.journal.feelings),
    resolvedNutrition(meal),
  )
}

/**
 * 当天饮食聚合：记录了几餐、出现了哪些食物、覆盖了哪些分类、营养汇总与膳食结构评估。
 * 纯函数，不依赖 Context，便于单测。
 */
export interface MealDayStatsResult {
  mealCount: number
  foods: MealFoodEntry[]
  /** 出现过的分类（去重，按展示顺序）。 */
  categories: string[]
  /** 规则引擎给出的膳食结构评估（10 个维度 + 命中特定人群时的关注点）。 */
  report: DietDayReport
  /** 当日已估算出的营养总计（旧记录均无营养时为 null）。 */
  nutrition: FoodNutrition | null
  /** 当日热量区间下限/上限。 */
  kcalMin: number | null
  kcalMax: number | null
  /** 当日参与营养估算的餐次数量（用于向用户透明标明覆盖度）。 */
  estimatedMealCount: number
  hasVegetable: boolean
  hasProtein: boolean
}

export const MealDayStats = {
  /**
   * now 非空表示这是「今天、还没过完」：规律进餐只按已过用餐时间的正餐判断。
   * 历史日期或完整一天传 null。
   */
  compute(
    meals: readonly MealEntity[],
    waterMl = 0,
    groups: ReadonlySet<SpecialGroup> = new Set<SpecialGroup>(),
    now: number | null = null,
    eatingSchedule?: EatingScheduleInput | null,
  ): MealDayStatsResult {
    const decoded = meals.map((meal) => ({
      meal,
      decodedMeal: MealItemsCodec.decode(meal.itemsJson),
    }))
    const all: MealFoodEntry[] = decoded.flatMap((it) => it.decodedMeal.foods)
    const dietMeals = [...meals].sort((a, b) => a.eatenAt - b.eatenAt).map(toDietMeal)
    const mealNuts: FoodNutrition[] = []
    for (const meal of meals) {
      const n = resolvedNutrition(meal)
      if (n !== null) mealNuts.push(n)
    }
    const totalNut =
      mealNuts.length > 0 ? mealNuts.reduce((a, b) => a.plus(b), FoodNutrition.ZERO) : null
    // 区间按「餐」对齐：有营养的餐才计入，避免新旧记录混在一起时合计落到区间外。
    const mealRanges: [number, number][] = []
    for (const { decodedMeal } of decoded) {
      const foods = decodedMeal.foods
      let kcalSum = 0.0
      for (const f of foods) {
        if (f.nutrition !== null) kcalSum += f.nutrition.kcal
      }
      if (!Number.isFinite(kcalSum)) continue
      const mealKcal = kcalSum
      let minSum = 0.0
      let maxSum = 0.0
      for (const f of foods) {
        if (f.kcalMin !== null && Number.isFinite(f.kcalMin) && f.kcalMin >= 0.0) minSum += f.kcalMin
        if (f.kcalMax !== null && Number.isFinite(f.kcalMax) && f.kcalMax >= 0.0) maxSum += f.kcalMax
      }
      const min = minSum > 0.0 ? minSum : mealKcal * 0.85
      const max = maxSum > 0.0 ? maxSum : mealKcal * 1.15
      mealRanges.push([Math.min(min, mealKcal), Math.max(max, mealKcal)])
    }
    const sumFirst = mealRanges.reduce((sum, it) => sum + it[0], 0.0)
    const sumSecond = mealRanges.reduce((sum, it) => sum + it[1], 0.0)
    const categories = MealCategories.orderedPresent(new Set(all.map((it) => it.category)))
    return {
      mealCount: meals.length,
      foods: all,
      categories,
      report: DietQuality.analyzeDay(dietMeals, waterMl, new Set(groups), now, false, eatingSchedule),
      nutrition: totalNut,
      kcalMin: mealRanges.length > 0 ? sumFirst : (totalNut !== null ? totalNut.kcal * 0.85 : null),
      kcalMax: mealRanges.length > 0 ? sumSecond : (totalNut !== null ? totalNut.kcal * 1.15 : null),
      estimatedMealCount: mealNuts.length,
      hasVegetable: categories.includes(MealCategories.VEGETABLE),
      hasProtein: categories.includes(MealCategories.PROTEIN),
    }
  },
}

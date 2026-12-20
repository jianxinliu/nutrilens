/**
 * [INPUT]: 依赖 ./WaterIntake、../ai/MealVision 的 MealFoodItem、../app/Navigation 的 MealFoodEntry/mealFoodEntry、../engine/MealNutritionEstimator 的 MealNutritionEstimator/NutritionEstimate/NutritionSource
 * [OUTPUT]: 导出 RecognitionSplit 接口与 MealHydration（splitRecognition、deferredWaterMl）
 * [POS]: 识别结果里的饮水分流与四层营养校准（对应 Android vm/MealHydration.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { mealFoodEntry } from '../app/Navigation'
import type { MealFoodEntry } from '../app/Navigation'
import type { MealFoodItem } from '../ai/MealVision'
import type { NutritionEstimate } from '../engine/MealNutritionEstimator'
import { MealNutritionEstimator, NutritionSource } from '../engine/MealNutritionEstimator'
import { WaterIntake } from './WaterIntake'

/**
 * 识别结果里的饮水分流 + 四层营养校准：
 * - 纯水：识别后立刻写 immediateWaterMl，并从餐食项剔除；
 * - 蜂蜜水等清水类与其他食物：留在 foodEntries，并通过 MealNutritionEstimator 生成校准后的克数与营养区间。
 */
export interface RecognitionSplit {
  immediateWaterMl: number[]
  usedCupFallback: boolean
  foodEntries: MealFoodEntry[]
}

export const MealHydration = {
  splitRecognition(items: readonly MealFoodItem[], cupMl: number): RecognitionSplit {
    const immediate: number[] = []
    let usedCupFallback = false
    const foods: MealFoodEntry[] = []
    for (const item of items) {
      const volume =
        item.volumeMl !== null && item.volumeMl >= 50 && item.volumeMl <= 5000 ? item.volumeMl : null
      if (WaterIntake.isWaterName(item.name)) {
        if (volume === null) usedCupFallback = true
        immediate.push(volume ?? cupMl)
      } else {
        const label = item.aiNutrition !== null && item.nutritionBasis === 'label' ? item.aiNutrition : null
        const estimate: NutritionEstimate =
          label !== null
            ? {
                grams: item.grams ?? 0.0,
                nutrition: label,
                kcalMin: label.kcal,
                kcalMax: label.kcal,
                source: NutritionSource.PACKAGED_EXACT,
                note: '按照片中的营养成分表',
              }
            : MealNutritionEstimator.estimateItem(
                item.name,
                item.category,
                item.grams,
                new Set(item.tags),
                item.cooking,
                item.aiNutrition,
              )
        foods.push(
          mealFoodEntry({
            name: item.name,
            category: item.category,
            tags: new Set(item.tags),
            volumeMl: volume,
            grams: estimate.grams,
            cooking: item.cooking,
            nutrition: estimate.nutrition,
            kcalMin: estimate.kcalMin,
            kcalMax: estimate.kcalMax,
            nutritionSource: estimate.source,
            nutritionNote: estimate.note,
          }),
        )
      }
    }
    return {
      immediateWaterMl: immediate,
      usedCupFallback,
      foodEntries: foods,
    }
  },

  /** 保存时：仍留在餐食里的清水类饮品应写入的毫升数。 */
  deferredWaterMl(foods: readonly MealFoodEntry[], cupMl: number): number[] {
    return foods
      .filter((it) => WaterIntake.countsAsHydration(it.name, Array.from(it.tags)))
      .map((it) => (it.volumeMl !== null && it.volumeMl >= 50 && it.volumeMl <= 5000 ? it.volumeMl : cupMl))
  },
}

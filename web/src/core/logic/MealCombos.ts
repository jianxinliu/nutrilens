/**
 * [INPUT]: 依赖 ../data/Entities 的 MealEntity、../app/Navigation 的 MealFoodEntry、./MealItemsCodec 的 MealItemsCodec
 * [OUTPUT]: 导出 MealCombo 接口、mealCombo 工厂与 MealCombos.find（食物组合列表与 label 文案）
 * [POS]: 从历史餐食记录找出重复出现的「同一餐次 + 同一组食物」组合，供一键重记（对应 Android vm/MealCombos.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import type { MealFoodEntry } from '../app/Navigation'
import type { MealEntity } from '../data/Entities'
import { MealItemsCodec } from './MealItemsCodec'

/** 一组经常一起吃的食物（对应 Kotlin MealCombos.Combo）。 */
export interface MealCombo {
  mealType: string
  foods: MealFoodEntry[]
  count: number
  /** 「米饭 + 鸡蛋」式一行文案。 */
  readonly label: string
}

export function mealCombo(mealType: string, foods: MealFoodEntry[], count: number): MealCombo {
  return {
    mealType,
    foods,
    count,
    get label(): string {
      return foods.map((it) => it.name).join(' + ')
    },
  }
}

/**
 * 从历史记录里找「常在一起吃」的组合，供一键重记。
 * 按餐次 + 食物名称集合分组，出现两次以上才算常吃；纯本地计算，不调用模型。
 */
export const MealCombos = {
  /** meals 先按 eatenAt 降序，组合取每组最近一餐（时间最晚）的食物顺序。 */
  find(meals: readonly MealEntity[], limit = 3): MealCombo[] {
    const groups = new Map<string, Array<{ meal: MealEntity; foods: MealFoodEntry[] }>>()
    const sorted = [...meals].sort((a, b) => b.eatenAt - a.eatenAt)
    for (const meal of sorted) {
      let decoded: MealFoodEntry[]
      try {
        decoded = MealItemsCodec.decode(meal.itemsJson).foods
      } catch {
        // 损坏记录跳过，不影响其他组合的统计口径。
        continue
      }
      if (decoded.length === 0) continue
      const names = Array.from(new Set(decoded.map((it) => it.name))).sort()
      const signature = meal.mealType + '#' + names.join('|')
      const rows = groups.get(signature)
      if (rows) rows.push({ meal, foods: decoded })
      else groups.set(signature, [{ meal, foods: decoded }])
    }
    return Array.from(groups.values())
      .filter((rows) => rows.length >= 2)
      .map((rows) => mealCombo(rows[0]!.meal.mealType, rows[0]!.foods, rows.length))
      .sort((a, b) => b.count - a.count || b.foods.length - a.foods.length)
      .slice(0, Math.max(0, limit))
  },
}

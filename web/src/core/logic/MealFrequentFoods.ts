/**
 * [INPUT]: 依赖 ./MealItemsCodec 的 MealItemsCodec
 * [OUTPUT]: 导出 FrequentFood 接口、frequentFood 工厂与 MealFrequentFoods.top（按频次取前 N 个常吃食物）
 * [POS]: 历史餐食 itemsJson 的常吃食物统计，供确认页快速添加（对应 Android vm/MealFrequentFoods.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { MealItemsCodec } from './MealItemsCodec'

/** 常吃食物条目（对应 Kotlin MealFrequentFoods.FrequentFood）。 */
export interface FrequentFood {
  name: string
  category: string
}

export function frequentFood(name: string, category: string): FrequentFood {
  return { name, category }
}

/**
 * 从历史餐食记录里统计「常吃」食物，供确认页快速添加。
 * 纯本地计算：解析每条记录的 itemsJson，按「名称 + 分类」计频次，取前 N 个。
 */
export const MealFrequentFoods = {
  /** 同频次保持首次出现顺序（Map 插入顺序 + 稳定排序）；损坏的 json 跳过。 */
  top(itemsJsons: readonly string[], limit = 8): FrequentFood[] {
    const counts = new Map<string, [FrequentFood, number]>()
    for (const json of itemsJsons) {
      let foods: ReturnType<typeof MealItemsCodec.decode>['foods']
      try {
        foods = MealItemsCodec.decode(json).foods
      } catch {
        // 单条损坏不影响其他记录的常吃统计。
        continue
      }
      for (const entry of foods) {
        const cur = counts.get(entry.name)
        if (cur === undefined) {
          counts.set(entry.name, [frequentFood(entry.name, entry.category), 1])
        } else {
          counts.set(entry.name, [cur[0], cur[1] + 1])
        }
      }
    }
    return Array.from(counts.values())
      .sort((a, b) => b[1] - a[1])
      .map((it) => it[0])
      .slice(0, Math.max(0, limit))
  },
}

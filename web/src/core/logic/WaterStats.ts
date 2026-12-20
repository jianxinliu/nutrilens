/**
 * [INPUT]: 依赖 ../data/Entities 的 WaterEntity
 * [OUTPUT]: 导出 WaterStats（DEFAULT_CUP_ML、DEFAULT_GOAL_ML、totalMl）
 * [POS]: 饮水的本地汇总，只按天累加毫升数，不涉及热量（对应 Android vm/WaterStats.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import type { WaterEntity } from '../data/Entities'

export const WaterStats = {
  DEFAULT_CUP_ML: 250,
  /** 成年人每天建议饮水量的通用参考值（毫升）。 */
  DEFAULT_GOAL_ML: 2000,

  totalMl(entries: readonly WaterEntity[]): number {
    let total = 0
    for (const entry of entries) total += entry.ml
    return total
  }
}

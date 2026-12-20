/* [INPUT]: 依赖 ./AiModels 的 AiPurpose 常量 */
/* [OUTPUT]: 导出 AiParams.temperature(purpose, configured)：按用途固定/夹取温度 */
/* [POS]: core/ai 的调用参数策略，对应 Android app/ai/AiParams.kt；被 AiClient 与各提示词调用方使用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { AiPurpose } from './AiModels'

/** 需要严格照格式/事实输出的用途，温度固定 0。 */
const STRICT: ReadonlySet<string> = new Set([
  AiPurpose.RECOGNIZE_NUTRITION,
  AiPurpose.RECOGNIZE_INGREDIENTS,
  AiPurpose.RECOGNIZE_MEAL,
  AiPurpose.RECOGNIZE_PRODUCT,
  AiPurpose.LOOKUP_FOOD,
  AiPurpose.LOOKUP_STANDARD,
  AiPurpose.LOOKUP_GI
])

/** 写作类但要求克制、不编造，温度压低。 */
const RESTRAINED: ReadonlySet<string> = new Set([
  AiPurpose.REVIEW_MEAL,
  AiPurpose.REVIEW_DAY,
  AiPurpose.DIET_SCHOOL_SAMPLE,
  AiPurpose.REVIEW_PRODUCT,
  AiPurpose.CONSULT_TITLE,
  AiPurpose.CONSULT_STARTERS
])

/** 解读标签、咨询，需要一点表达变化，但不该天马行空。 */
const SEMI_STRICT: ReadonlySet<string> = new Set([AiPurpose.CONSULT_NUTRITION, AiPurpose.CONSULT_INGREDIENTS])

function coerceIn(v: number, min: number, max: number): number {
  return Math.min(Math.max(v, min), max)
}

export const AiParams = {
  temperature(purpose: string, configured: number): number {
    if (STRICT.has(purpose)) return 0.0
    if (RESTRAINED.has(purpose)) return 0.2
    if (SEMI_STRICT.has(purpose)) return coerceIn(configured, 0.2, 0.4)
    if (purpose === AiPurpose.CONSULT_GENERAL) return coerceIn(configured, 0.5, 1.0)
    return configured
  }
}

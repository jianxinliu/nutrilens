/* [INPUT]: 无外部依赖
 * [OUTPUT]: 导出 AppModel 使用的提示文案与阈值常量（对齐 Android MainViewModel 顶部常量）
 * [POS]: src/core/app 的常量表，被各动作模块引用
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */

export const AI_REQUIRED_HINT = '识别需要 AI 看图，请先到「我的 → AI 设置」配置支持看图的模型。'
export const MEMORY_SAVE_FAILED = '这条记忆没存上，请稍后再说一次'
export const MAX_ASK_NUDGES = 3
export const MAX_IMPORTANT_NUDGES = 5
export const TIDY_MIN_INTERVAL_MS = 6 * 3600 * 1000
export const WEEK_REPORT_INTERVAL_MS = 7 * 24 * 3600 * 1000
export const CONFIRM_SECONDS = 5
export const TOOL_CONFIRM_TIMEOUT_MS = 60_000
export const SAMPLE_SEED_MARKER = 'nutrilens_sample_records_seeded'
export const DAY_MS = 24 * 3600 * 1000

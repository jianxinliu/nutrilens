/* [INPUT]: 依赖 ../data/AiSettings 的 makeAiSettings/aiSettingsFields 与 AiSettings 类型 */
/* [OUTPUT]: 导出 SessionCostGuard 类（softCapYuan、addCost、clear、spent、guard、didDegradeWeb、didDegradeThinking、DEFAULT_SOFT_CAP_YUAN） */
/* [POS]: core/ai 的单次咨询会话成本软上限，对应 Android app/ai/SessionCostGuard.kt；被 AppModel 每轮注入前调用 */
/* [PROTOCOL]: 更新此头部时同步检查 ../../../CLAUDE.md */

import { aiSettingsFields, makeAiSettings, type AiSettings } from '../data/AiSettings'

const DEFAULT_SOFT_CAP_YUAN = 0.8

/**
 * 单次咨询会话的成本软上限（只影响 agent 能力，不进产品 UI）。
 * 超过阈值后：优先关联网；仍超则把思考降到 low。
 */
export class SessionCostGuard {
  static readonly DEFAULT_SOFT_CAP_YUAN = DEFAULT_SOFT_CAP_YUAN

  /** 累计估算费用（元）软上限。 */
  readonly softCapYuan: number
  private spentYuan = 0
  private degradedWeb = false
  private degradedThinking = false

  constructor(softCapYuan: number = DEFAULT_SOFT_CAP_YUAN) {
    this.softCapYuan = softCapYuan
  }

  addCost(yuan: number | null | undefined): void {
    if (yuan === null || yuan === undefined || yuan <= 0) return
    this.spentYuan += yuan
  }

  clear(): void {
    this.spentYuan = 0
    this.degradedWeb = false
    this.degradedThinking = false
  }

  spent(): number {
    return this.spentYuan
  }

  /**
   * 按累计成本改写本轮请求设置：
   * - ≥ softCap：关闭 webSearch
   * - ≥ softCap * 1.5 且仍在思考：thinking → low
   */
  guard(settings: AiSettings): [AiSettings, string | null] {
    let cfg = settings
    const notes: string[] = []
    if (this.spentYuan >= this.softCapYuan && cfg.webSearch) {
      cfg = makeAiSettings({ ...aiSettingsFields(cfg), webSearch: false })
      this.degradedWeb = true
      notes.push(`本会话费用已近上限（约 ${this.spentYuan.toFixed(2)} 元），已暂时关闭联网检索`)
    }
    if (
      this.spentYuan >= this.softCapYuan * 1.5 &&
      cfg.thinking !== 'off' &&
      cfg.thinking !== 'low'
    ) {
      cfg = makeAiSettings({ ...aiSettingsFields(cfg), thinking: 'low' })
      this.degradedThinking = true
      notes.push('思考强度已降为 low 以控制成本')
    }
    const note =
      notes.length > 0
        ? `【本会话成本控制】${notes.join('；')}。若仍需联网或深度思考，请新开咨询会话。`
        : null
    return [cfg, note]
  }

  didDegradeWeb(): boolean {
    return this.degradedWeb
  }

  didDegradeThinking(): boolean {
    return this.degradedThinking
  }
}

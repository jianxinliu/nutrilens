/* [INPUT]: 仅 JavaScript 语言本身 */
/* [OUTPUT]: 导出 ToolPolicy（MAX_ROUNDS、Access、Run、access、decide、unavailableMessage）与 ToolAccess/ToolRun 类型 */
/* [POS]: core/ai 的对话工具能力阶段划分，对应 Android app/ai/ToolPolicy.kt；被 AiClient 工具循环使用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 一次对话里工具能力的阶段划分。
 *
 * 之前的实现只把 tool_choice 设成 none 但仍继续把 tools 定义放在请求里，
 * 模型若坚持返回工具调用，循环就没有硬边界。这里把「本轮还能不能调用工具」
 * 显式建模，超出上限的轮次请求里不再带 tools，模型仍强行调用就终止对话。
 */

/** 允许调用工具的轮次上限。 */
const MAX_ROUNDS = 4

/** 本轮工具提供方式（Kotlin enum class Access 的序列化键）。 */
export const ToolAccess = {
  /** 正常提供工具，模型可以调用。 */
  NORMAL: 'NORMAL',
  /** 达到轮次上限：仍提供工具定义，但要求本轮不再调用（`tool_choice=none`）。 */
  DISABLED: 'DISABLED',
  /** 不再提供工具定义；模型仍请求调用即视为异常。 */
  UNAVAILABLE: 'UNAVAILABLE'
} as const

export type ToolAccess = (typeof ToolAccess)[keyof typeof ToolAccess]

/** 单次工具调用应当如何处理。 */
export const ToolRun = {
  LOCAL: 'LOCAL',
  REMOTE: 'REMOTE',
  REFUSE: 'REFUSE'
} as const

export type ToolRun = (typeof ToolRun)[keyof typeof ToolRun]

export const ToolPolicy = {
  MAX_ROUNDS,
  Access: ToolAccess,
  Run: ToolRun,

  access(useTools: boolean, round: number): ToolAccess {
    if (!useTools) return ToolAccess.UNAVAILABLE
    if (round < MAX_ROUNDS) return ToolAccess.NORMAL
    if (round === MAX_ROUNDS) return ToolAccess.DISABLED
    return ToolAccess.UNAVAILABLE
  },

  /**
   * 决定本次调用怎么执行。返回 null 表示本轮不应执行任何工具（调用方应终止对话）。
   * allowed 必须是本次请求实际带上的工具名集合，避免模型调用了本轮没有提供的工具。
   */
  decide(
    access: ToolAccess,
    name: string,
    allowed: ReadonlySet<string>,
    localHandles: boolean
  ): ToolRun | null {
    if (access === ToolAccess.UNAVAILABLE) return null
    if (!allowed.has(name)) return ToolRun.REFUSE
    if (localHandles) return ToolRun.LOCAL
    return ToolRun.REMOTE
  },

  unavailableMessage(name: string): string {
    return `工具不可用：${name}（本轮对话未提供该工具）。请改用可用工具，或直接根据已有信息回答。`
  }
}

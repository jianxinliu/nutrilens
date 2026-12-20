/* [INPUT]: 类型引用 ./AiModels 的 AiMessage 与 ./AskQuestion 的 AskRequest（type-only） */
/* [OUTPUT]: 导出 AiChatState 接口与默认值工厂、hasAnswer(state) */
/* [POS]: core/ai 的 AI 顾问对话状态，对应 Android app/ai/AiChatState.kt；被 AppModel 与 UI 共用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AiMessage } from './AiModels'
import type { AskRequest } from './AskQuestion'

/**
 * AI 顾问对话状态。
 *
 * messages：已完成的对话（含工具调用与工具结果，按发给模型的顺序）。
 * streaming：正在生成的这次回答新增的消息（思考、检索、部分回答），完成后并入 messages。
 */
export interface AiChatState {
  messages: AiMessage[]
  streaming: AiMessage[]
  loading: boolean
  error: string | null
  /** 模型发起的结构化提问，用户回答后清空。 */
  pendingAsk: AskRequest | null
  /** 被跳过的关键信息（年龄/性别/过敏等），界面固定提示一行，避免只靠模型自觉。 */
  importantSkipped: string[]
}

export function AiChatState(init: Partial<AiChatState> = {}): AiChatState {
  return {
    messages: init.messages ?? [],
    streaming: init.streaming ?? [],
    loading: init.loading ?? false,
    error: init.error ?? null,
    pendingAsk: init.pendingAsk ?? null,
    importantSkipped: init.importantSkipped ?? []
  }
}

/** Kotlin `hasAnswer` 成员 getter：已有非空、未在调用工具的回答。 */
export function hasAnswer(state: AiChatState): boolean {
  return state.messages.some(
    (m) => m.role === 'assistant' && m.toolCalls.length === 0 && m.content.trim() !== ''
  )
}

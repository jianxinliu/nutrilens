/* [INPUT]: 依赖 ../engine/AiPricing 的 AiUsage；类型引用 ./AskQuestion 的 AskRequest（type-only） */
/* [OUTPUT]: 导出 AI 消息/工具调用/来源/调用记录/结果类型、默认值工厂与 AiPurpose（常量 + label） */
/* [POS]: core/ai 的公共数据模型，对应 Android app/ai/AiModels.kt；被客户端、提示词、AppModel 与 UI 共用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AiUsage } from '../engine/AiPricing'
import type { AskRequest } from './AskQuestion'

/** 模型发起的一次工具调用（OpenAI tool_calls 格式）。 */
export interface AiToolCall {
  id: string
  name: string
  arguments: string
}

export function aiToolCall(init: AiToolCall): AiToolCall {
  return init
}

/** 联网搜索返回的一条资料，用于界面展示和「参考来源」。 */
export interface AiSource {
  title: string
  url: string
  site: string
  date: string
  /** DeepSeek Search 的权威度分级 0–4，≥3 为高权威；-1 未知。 */
  authority: number
}

export function aiSource(init: Pick<AiSource, 'title' | 'url'> & Partial<AiSource>): AiSource {
  return { title: init.title, url: init.url, site: init.site ?? '', date: init.date ?? '', authority: init.authority ?? -1 }
}

/**
 * 对话中的一条消息，与 OpenAI Chat Completions 的消息一一对应。
 * user：imagePath 不为空时随消息附带标签照片（仅支持视觉的模型）。
 * assistant：reasoning 是思考过程；toolCalls 不为空表示这一轮在调用工具。
 * tool：toolCallId 对应调用；sources 给界面展示，content 给模型看。
 */
export interface AiMessage {
  role: string
  content: string
  reasoning: string
  toolCalls: AiToolCall[]
  toolCallId: string | null
  toolName: string | null
  toolQuery: string | null
  sources: AiSource[]
  imagePath: string | null
  /** 只用于发给模型、不在界面显示的消息（例如首轮的解读指令）。 */
  hidden: boolean
  /** 本轮回答耗时（毫秒），只用于界面。 */
  elapsedMs: number
  /** 本次回答累计用量（只在最终回答上设置）。 */
  usage: AiUsage | null
  /** 本次回答估算费用（元）；未知价格为 null。 */
  costYuan: number | null
  /** 模型顺带生成的追问卡片（只在最终回答上）。 */
  cards: string[]
}

export function aiMessage(init: Pick<AiMessage, 'role' | 'content'> & Partial<AiMessage>): AiMessage {
  return {
    role: init.role,
    content: init.content,
    reasoning: init.reasoning ?? '',
    toolCalls: init.toolCalls ?? [],
    toolCallId: init.toolCallId ?? null,
    toolName: init.toolName ?? null,
    toolQuery: init.toolQuery ?? null,
    sources: init.sources ?? [],
    imagePath: init.imagePath ?? null,
    hidden: init.hidden ?? false,
    elapsedMs: init.elapsedMs ?? 0,
    usage: init.usage ?? null,
    costYuan: init.costYuan ?? null,
    cards: init.cards ?? []
  }
}

/** 一轮对话的结果：正常结束时 ask 为空；模型请求提问时 ask 非空。 */
export interface ConverseResult {
  messages: AiMessage[]
  ask: AskRequest | null
  /** 流被 max_tokens 截断，或结束时没有收到 [DONE]：界面提示「回答被截断」。 */
  truncated: boolean
  /** 本轮累计估算费用（元）；ask 暂停 / 正常结束都带上。 */
  costYuan: number | null
}

export function converseResult(init: Pick<ConverseResult, 'messages'> & Partial<ConverseResult>): ConverseResult {
  return {
    messages: init.messages,
    ask: init.ask ?? null,
    truncated: init.truncated ?? false,
    costYuan: init.costYuan ?? null
  }
}

/** 一次 AI 操作结束时上报的用量记录，由 AiClient.usageListener 接收并入库。 */
export interface AiCallRecord {
  purpose: string
  provider: string
  model: string
  usage: AiUsage
  costYuan: number | null
  elapsedMs: number
  ok: boolean
  note: string
  createdAt: number
}

export function aiCallRecord(
  init: Pick<AiCallRecord, 'purpose' | 'provider' | 'model' | 'usage' | 'costYuan' | 'elapsedMs' | 'ok'> &
    Partial<AiCallRecord>
): AiCallRecord {
  return { ...init, note: init.note ?? '', createdAt: init.createdAt ?? Date.now() }
}

/** 用量记录的用途标识。 */
export const AiPurpose = {
  RECOGNIZE_NUTRITION: 'recognize_nutrition',
  RECOGNIZE_INGREDIENTS: 'recognize_ingredients',
  RECOGNIZE_MEAL: 'recognize_meal',
  RECOGNIZE_PRODUCT: 'recognize_product',
  LOOKUP_FOOD: 'lookup_food',
  LOOKUP_STANDARD: 'lookup_standard',
  LOOKUP_GI: 'lookup_gi',
  REVIEW_PRODUCT: 'review_product',
  /** 用一句话概括这段咨询，作为历史列表标题。 */
  CONSULT_TITLE: 'consult_title',
  /** 咨询页空态三个开场问题。 */
  CONSULT_STARTERS: 'consult_starters',
  REVIEW_MEAL: 'review_meal',
  REVIEW_DAY: 'review_day',
  /** 按常吃食物生成所选饮食流派的一日样例。 */
  DIET_SCHOOL_SAMPLE: 'diet_school_sample',
  CONSULT_NUTRITION: 'consult_nutrition',
  CONSULT_INGREDIENTS: 'consult_ingredients',
  CONSULT_GENERAL: 'consult_general',
  TEST: 'test',

  label(p: string): string {
    switch (p) {
      case AiPurpose.RECOGNIZE_NUTRITION:
        return '识别营养成分表'
      case AiPurpose.RECOGNIZE_INGREDIENTS:
        return '识别配料表'
      case AiPurpose.RECOGNIZE_MEAL:
        return '识别餐食'
      case AiPurpose.RECOGNIZE_PRODUCT:
        return '识别食品标签'
      case AiPurpose.LOOKUP_FOOD:
        return '查证食物营养'
      case AiPurpose.LOOKUP_STANDARD:
        return '查证食品标准'
      case AiPurpose.LOOKUP_GI:
        return '查证食物升糖指数'
      case AiPurpose.REVIEW_PRODUCT:
        return '食品综合解读'
      case AiPurpose.CONSULT_STARTERS:
        return '咨询开场问题'
      case AiPurpose.REVIEW_MEAL:
        return '单餐饮食点评'
      case AiPurpose.REVIEW_DAY:
        return '当日饮食总结'
      case AiPurpose.DIET_SCHOOL_SAMPLE:
        return '饮食流派一日样例'
      case AiPurpose.CONSULT_NUTRITION:
        return '营养解读 / 追问'
      case AiPurpose.CONSULT_INGREDIENTS:
        return '配料表解读 / 追问'
      case AiPurpose.CONSULT_GENERAL:
        return '健康咨询'
      case AiPurpose.TEST:
        return '测试连接'
      default:
        return p
    }
  }
} as const

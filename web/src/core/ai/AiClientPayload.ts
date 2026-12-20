/* [INPUT]: 依赖 ../data/AiSettings 的 AiSettings/AiSettingsInput/AI_THINKING，../engine/AiPricing 的 AiUsage，./AiModels 的 AiMessage/aiMessage/aiToolCall/AiToolCall/AiSource/aiSource，./StreamGuard 的 StreamGuard */
/* [OUTPUT]: 导出 AiImageInput、各长度/超时常量、REMOTE_TOOL_SPECS、basePayload/parseUsage/extractError/imagePart/toJson/cleanContent/describeCall 与 SseAccumulator 流式累积器 */
/* [POS]: core/ai 的 AiClient 请求体与 SSE 解析纯逻辑，对应 Android app/ai/AiClient.kt 中的内部辅助；不发起网络请求，便于单测 */
/* [PROTOCOL]: 更新此头部时同步检查 ../../../CLAUDE.md */

import type { AiSettings } from '../data/AiSettings'
import { AiUsage } from '../engine/AiPricing'
import { aiMessage, aiSource, aiToolCall, type AiMessage, type AiSource, type AiToolCall } from './AiModels'
import { StreamGuard } from './StreamGuard'

/** 图片输入：裸 base64（不含 data: 前缀），缩放与编码由 App 层负责。 */
export interface AiImageInput {
  base64: string
  mimeType: string
}

export const SEARCH_COUNT = 6
/** 每条检索结果只给模型看摘要前半部分，省 token；需要细节时模型会用 fetch_url。 */
export const SUMMARY_CHARS = 450
export const TOOL_RESULT_CHARS = 6_000
export const FETCH_RESULT_CHARS = 8_000
export const MAX_HTTP_BODY_CHARS = 4 * 1024 * 1024
/** 思考模式下 max_tokens 同时包含思考和回答，太小会截断。 */
export const MIN_TOKENS_THINKING = 8_000
export const CHAT_IMAGE_SIDE = 1600
export const STREAM_EMIT_INTERVAL_MS = 80
export const TOOL_FAILED = '工具调用失败'
export const INVALID_ARGS_RESULT = '参数无效：工具参数不是合法的 JSON 对象，请重新给出合法 JSON 后再调用。'

export function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

function has(o: Record<string, unknown>, key: string): boolean {
  return Object.prototype.hasOwnProperty.call(o, key)
}

/** 对齐 org.json optString：缺失或 null 用 fallback，其他值 toString。 */
export function optString(o: Record<string, unknown> | null | undefined, key: string, fallback = ''): string {
  if (!o || !has(o, key)) return fallback
  const v = o[key]
  if (v === null || v === undefined) return fallback
  return typeof v === 'string' ? v : String(v)
}

/** 对齐 Kotlin 的 optStringOrNull：仅在键存在且值非 null 时返回字符串。 */
export function optStringOrNull(o: Record<string, unknown> | null | undefined, key: string): string | null {
  if (!o || !has(o, key)) return null
  const v = o[key]
  if (v === null || v === undefined) return null
  return typeof v === 'string' ? v : String(v)
}

function optInteger(
  o: Record<string, unknown> | null | undefined,
  key: string,
  fallback: number
): number {
  if (!o || !has(o, key)) return fallback
  const v = o[key]
  if (typeof v === 'number' && Number.isFinite(v)) return Math.trunc(v)
  if (typeof v === 'string' && /^[+-]?\d+$/.test(v.trim())) {
    const n = Number(v.trim())
    return Number.isFinite(n) ? n : fallback
  }
  return fallback
}

function optLong(o: Record<string, unknown> | null | undefined, key: string, fallback: number): number {
  return optInteger(o, key, fallback)
}

export function optInt(o: Record<string, unknown> | null | undefined, key: string, fallback: number): number {
  return optInteger(o, key, fallback)
}

/** 解析 usage 对象（OpenAI / DeepSeek 兼容）。没有 usage 时按 1 次请求计。 */
export function parseUsage(input: unknown): AiUsage {
  if (!isRecord(input)) return AiUsage.of({ requests: 1 })
  const u = input
  const prompt = optLong(u, 'prompt_tokens', 0)
  const promptDetails = isRecord(u['prompt_tokens_details']) ? u['prompt_tokens_details'] : null
  const hit = optLong(
    u,
    'prompt_cache_hit_tokens',
    promptDetails ? optLong(promptDetails, 'cached_tokens', 0) : 0
  )
  const miss = has(u, 'prompt_cache_miss_tokens')
    ? optLong(u, 'prompt_cache_miss_tokens', 0)
    : Math.max(prompt - hit, 0)
  const completion = optLong(u, 'completion_tokens', 0)
  const completionDetails = isRecord(u['completion_tokens_details']) ? u['completion_tokens_details'] : null
  const reasoning = completionDetails ? optLong(completionDetails, 'reasoning_tokens', 0) : 0
  return AiUsage.of({
    requests: 1,
    promptTokens: prompt,
    cacheHitTokens: hit,
    cacheMissTokens: miss,
    completionTokens: completion,
    reasoningTokens: reasoning
  })
}

/** 服务端返回的错误文本：优先 error.message / message，否则取正文前 300 字。 */
export function extractError(body: string): string {
  if (body.trim() === '') return '（无错误详情）'
  let fromJson: string | null = null
  try {
    const parsed: unknown = JSON.parse(body)
    if (isRecord(parsed)) {
      const err = parsed['error']
      if (isRecord(err)) fromJson = optString(err, 'message')
      else fromJson = optString(parsed, 'message')
    }
  } catch {
    fromJson = null
  }
  return fromJson !== null && fromJson.trim() !== '' ? fromJson : body.slice(0, 300)
}

/** 构造 Chat Completions 请求体的公共部分（模型、思考开关与温度/上限）。 */
export function basePayload(settings: AiSettings, maxTokens: number): Record<string, unknown> {
  const o: Record<string, unknown> = { model: settings.model }
  const thinkingOn = settings.thinking !== 'off'
  if (settings.isDeepSeek) {
    o['thinking'] = { type: thinkingOn ? 'enabled' : 'disabled' }
    if (thinkingOn) o['reasoning_effort'] = settings.thinking
    else o['temperature'] = settings.temperature
    o['max_tokens'] = thinkingOn ? Math.max(maxTokens, MIN_TOKENS_THINKING) : maxTokens
  } else {
    o['temperature'] = settings.temperature
    o['max_tokens'] = maxTokens
  }
  return o
}

export function imagePart(dataUrl: string): Record<string, unknown> {
  return { type: 'image_url', image_url: { url: dataUrl, detail: 'high' } }
}

/**
 * 把一条对话消息转成 OpenAI 兼容的消息对象。
 * 图片由调用方先解析为 data URL；这里只处理「支持看图的模型才带图」。
 */
export function toJson(
  settings: AiSettings,
  m: AiMessage,
  imageDataUrl: string | null = null
): Record<string, unknown> {
  const o: Record<string, unknown> = { role: m.role }
  if (m.role === 'user') {
    const img = settings.supportsVision ? imageDataUrl : null
    if (img !== null) {
      o['content'] = [imagePart(img), { type: 'text', text: m.content }]
    } else {
      o['content'] = m.content
    }
  } else if (m.role === 'assistant') {
    o['content'] = m.content
    // 带 tools 的多轮对话里，DeepSeek 要求原样传回之前每一轮的思考内容
    if (settings.isDeepSeek && m.reasoning.length > 0) o['reasoning_content'] = m.reasoning
    if (m.toolCalls.length > 0) {
      o['tool_calls'] = m.toolCalls.map((c) => ({
        id: c.id,
        type: 'function',
        function: { name: c.name, arguments: c.arguments }
      }))
    }
  } else if (m.role === 'tool') {
    o['tool_call_id'] = m.toolCallId
    o['content'] = m.content
  } else {
    o['content'] = m.content
  }
  return o
}

const TOOL_ARGS_LINE =
  /^\s*\{\s*"(category|content|query|name|id|limit|kind|url)"\s*:.*\}\s*$/gm

/**
 * 有些模型会把自己的工具入参在正文里再复述一遍，这类整行 JSON 对用户没有意义，展示前去掉。
 */
export function cleanContent(text: string): string {
  return text.replace(TOOL_ARGS_LINE, '').replace(/\n{3,}/g, '\n\n').trim()
}

function substringAfter(s: string, delim: string): string {
  const i = s.indexOf(delim)
  return i < 0 ? s : s.slice(i + delim.length)
}

function substringBefore(s: string, delim: string): string {
  const i = s.indexOf(delim)
  return i < 0 ? s : s.slice(0, i)
}

function mealToolQuery(args: Record<string, unknown> | null, verb: string): string {
  if (args === null) return verb
  const from = optString(args, 'from').trim()
  const to = optString(args, 'to').trim()
  if (from.length > 0 || to.length > 0) return `${verb} ${from}～${to}`.trim()
  const date = optString(args, 'date').trim()
  if (date.length > 0) return `${verb} ${date}`
  if (has(args, 'days')) return `${verb} 近${optInt(args, 'days', 0)}天`
  return `${verb} 今天`
}

/** 工具调用在界面上的单行说明（丢弃工具细节时仍可读）。 */
export function describeCall(call: AiToolCall): string {
  let args: Record<string, unknown> | null = null
  try {
    const parsed: unknown = JSON.parse(call.arguments)
    args = isRecord(parsed) ? parsed : null
  } catch {
    args = null
  }
  switch (call.name) {
    case 'web_search':
      return optString(args, 'query')
    case 'fetch_url':
      return optString(args, 'url')
    case 'list_scans':
      return '查看扫描记录'
    case 'get_scan':
      return '读取记录 #' + optString(args, 'id')
    case 'list_meals':
      return mealToolQuery(args, '查看餐食')
    case 'get_day_diet':
      return mealToolQuery(args, '查看膳食结构')
    case 'lookup_additive':
      return '查添加剂库：' + optString(args, 'name')
    case 'lookup_advisor_knowledge':
      return '查顾问知识库：' + optString(args, 'query')
    case 'lookup_standard':
      return '查食品标准：' + optString(args, 'query')
    case 'nutrient_reference':
      return '查营养素参考值：' + optString(args, 'name')
    case 'ask_user_question':
      return '向你确认情况'
    case 'save_memory':
      return '记住：' + optString(args, 'content')
    case 'list_memories':
      return '查看我的记忆'
    default:
      return call.name
  }
}

/** DeepSeek Search / Fetch 的远程工具定义（仅在 canUseWebSearch 时放进请求）。 */
export const REMOTE_TOOL_SPECS: readonly unknown[] = [
  {
    type: 'function',
    function: {
      name: 'web_search',
      description:
        '联网搜索，用于核实或引用权威资料：食品安全国家标准原文、国家卫健委/国家食品安全风险评估中心公告、WHO、JECFA、EFSA、中国营养学会指南、《柳叶刀》（thelancet.com）等同行评议研究。返回标题、链接、发布日期、权威度(0-4，≥3 为高权威)和摘要。支持 site:、after: 等搜索语法。',
      parameters: {
        type: 'object',
        properties: {
          query: { type: 'string', description: '搜索词，128 字以内，中文或英文' }
        },
        required: ['query']
      }
    }
  },
  {
    type: 'function',
    function: {
      name: 'fetch_url',
      description: '读取一个网页的正文（Markdown）。只在搜索摘要不足以确认关键数值或条款时使用。',
      parameters: {
        type: 'object',
        properties: {
          url: { type: 'string', description: 'http(s) 链接' }
        },
        required: ['url']
      }
    }
  }
]

/** 从 `url.substringAfter("//").substringBefore("/")` 取主机用于来源站名兜底。 */
export function hostOfUrl(url: string): string {
  return substringBefore(substringAfter(url, '//'), '/')
}

/**
 * 一次流式回答的累积器：
 * - feedLine 逐条消费 SSE `data:` 行，保留 content / reasoning_content / tool_calls 分片；
 * - feedJson 处理个别忽略 stream=true、直接返回整段 JSON 的兼容服务。
 */
export class SseAccumulator {
  usage: AiUsage = AiUsage.of({ requests: 1 })
  truncated = false
  private reasoning = ''
  private content = ''
  private readonly calls = new Map<number, { id: string; name: string; args: string }>()
  private finishReason = ''
  private sawDone = false

  snapshot(): AiMessage {
    const toolCalls: AiToolCall[] = [...this.calls.entries()]
      .sort((a, b) => a[0] - b[0])
      .map(([, c]) => aiToolCall({ id: c.id, name: c.name, arguments: c.args }))
    return aiMessage({
      role: 'assistant',
      content: this.content,
      reasoning: this.reasoning,
      toolCalls
    })
  }

  /**
   * 消费一行 SSE。
   * 返回 `done`（收到 [DONE]）、`delta`（处理了一个带 delta 的分片）或 `skip`（无关行/空行/无效 JSON/仅 usage）。
   * 服务端在流中返回 error 对象时抛出 Error。
   */
  feedLine(line: string): 'done' | 'delta' | 'skip' {
    if (!line.startsWith('data:')) return 'skip'
    const data = line.slice(5).trim()
    if (data === '[DONE]') {
      this.sawDone = true
      return 'done'
    }
    if (data === '') return 'skip'
    let parsed: unknown
    try {
      parsed = JSON.parse(data)
    } catch {
      // Kotlin 用 runCatching 忽略单个坏分片，流继续
      return 'skip'
    }
    if (!isRecord(parsed)) return 'skip'
    const err = isRecord(parsed['error']) ? parsed['error'] : null
    if (err !== null) throw new Error(optString(err, 'message', 'AI 返回错误'))
    // include_usage：最后一个分片带 usage，choices 为空
    if (isRecord(parsed['usage'])) this.usage = parseUsage(parsed['usage'])
    const choices = parsed['choices']
    const choice = Array.isArray(choices) && isRecord(choices[0]) ? choices[0] : null
    if (choice === null) return 'skip'
    const finish = optStringOrNull(choice, 'finish_reason')
    if (finish !== null) this.finishReason = finish
    const delta = isRecord(choice['delta']) ? choice['delta'] : null
    if (delta === null) return 'skip'
    const rc = optStringOrNull(delta, 'reasoning_content')
    if (rc !== null) this.reasoning += rc
    const c = optStringOrNull(delta, 'content')
    if (c !== null) this.content += c
    const toolCalls = delta['tool_calls']
    if (Array.isArray(toolCalls)) {
      for (let i = 0; i < toolCalls.length; i++) {
        const tc = toolCalls[i]
        if (!isRecord(tc)) continue
        const idx = optInt(tc, 'index', i)
        let entry = this.calls.get(idx)
        if (!entry) {
          entry = { id: '', name: '', args: '' }
          this.calls.set(idx, entry)
        }
        const id = optStringOrNull(tc, 'id')
        if (id !== null) entry.id = id
        const fn = isRecord(tc['function']) ? tc['function'] : null
        if (fn !== null) {
          const name = optStringOrNull(fn, 'name')
          if (name !== null) entry.name += name
          const args = optStringOrNull(fn, 'arguments')
          if (args !== null) entry.args += args
        }
      }
    }
    return 'delta'
  }

  /** 流结束后判定是否被截断（finish_reason=length 或没有 sawDone）。 */
  finishStream(): void {
    this.truncated = StreamGuard.isTruncated(this.finishReason, this.sawDone)
  }

  /** 整段 JSON 响应（服务端忽略 stream=true）：解析 choices/message 与 usage。 */
  feedJson(body: string): AiMessage {
    let parsed: unknown
    try {
      parsed = JSON.parse(body)
    } catch (e) {
      throw new Error(`AI 返回不是合法的 JSON：${e instanceof Error ? e.message : String(e)}`)
    }
    if (!isRecord(parsed)) throw new Error('AI 返回中没有 choices')
    this.usage = parseUsage(parsed['usage'])
    const choices = parsed['choices']
    const choice = Array.isArray(choices) && isRecord(choices[0]) ? choices[0] : null
    const message = choice !== null && isRecord(choice['message']) ? choice['message'] : null
    if (message === null) {
      const err = isRecord(parsed['error']) ? parsed['error'] : null
      throw new Error((err !== null ? optStringOrNull(err, 'message') : null) ?? 'AI 返回中没有 choices')
    }
    if (choice !== null && optStringOrNull(choice, 'finish_reason') === 'length') {
      this.truncated = true
    }
    this.content = optStringOrNull(message, 'content') ?? ''
    this.reasoning = optStringOrNull(message, 'reasoning_content') ?? ''
    const toolCalls = message['tool_calls']
    if (Array.isArray(toolCalls)) {
      this.calls.clear()
      for (let i = 0; i < toolCalls.length; i++) {
        const tc = toolCalls[i]
        if (!isRecord(tc)) continue
        const fn = isRecord(tc['function']) ? tc['function'] : null
        this.calls.set(i, {
          id: optString(tc, 'id'),
          name: fn ? optString(fn, 'name') : '',
          args: fn ? optString(fn, 'arguments') : ''
        })
      }
    }
    return this.snapshot()
  }
}

// 避免未使用告警：AiSource 类型在工具结果构造中使用
export type { AiSource }

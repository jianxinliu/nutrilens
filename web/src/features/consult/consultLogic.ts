/**
 * [INPUT]: 咨询消息流（AiMessage）、会话列表（ConsultSessionEntity）与当前时间。
 * [OUTPUT]: 聊天条目、追问卡片、会话分组、跟随滚动判定与费用/耗时格式化等纯函数。
 * [POS]: web/src/features/consult/consultLogic.ts — 咨询页展示逻辑，全部可在 node 下单测。
 * [PROTOCOL]: 变更时更新本头部，并同步 consultLogic.test.ts 与 consult/CLAUDE.md。
 */
import type { AiMessage, AiSource } from '../../core/ai/AiModels'
import type { ConsultSessionEntity } from '../../core/data/Entities'
import type { AiUsage } from '../../core/engine/AiPricing'

/** 用户消息条目。 */
export interface ConsultUserItem {
  kind: 'user'
  text: string
  imagePath: string | null
}

/** 助手答案卡条目：把一轮里的思考、工具步骤、正文、来源合成一张卡。 */
export interface ConsultAnswerItem {
  kind: 'answer'
  reasoning: string
  steps: AiMessage[]
  content: string
  sources: AiSource[]
  elapsedMs: number
  live: boolean
  usage: AiUsage | null
  costYuan: number | null
}

export type ConsultChatItem = ConsultUserItem | ConsultAnswerItem

/** 可见消息条数——空态、开场问题的显示依据。 */
export function visibleMessageCount(messages: readonly AiMessage[]): number {
  let count = 0
  for (const m of messages) if (!m.hidden) count += 1
  return count
}

function dedupeSources(sources: readonly AiSource[]): AiSource[] {
  const seen = new Set<string>()
  const out: AiSource[] = []
  for (const s of sources) {
    if (seen.has(s.url)) continue
    seen.add(s.url)
    out.push(s)
  }
  return out
}

/**
 * 把扁平的 ai 消息流合并成聊天条目（对齐 Android AiAdvisorScreen.buildItems）：
 * 思考、工具步骤、来源累积到同一张答案卡；工具调用后的 assistant 消息负责收尾。
 * live=true 表示本轮仍在流式生成；有流式片段时把末尾答案卡标记为 live（耗时归零重算）。
 */
export function buildChatItems(
  messages: readonly AiMessage[],
  live: boolean,
  hasStream: boolean,
): ConsultChatItem[] {
  const out: ConsultChatItem[] = []
  let reasoning = ''
  let steps: AiMessage[] = []
  let sources: AiSource[] = []
  let pending = false

  const flush = (content: string, elapsedMs: number, isLive: boolean, final: AiMessage | null) => {
    out.push({
      kind: 'answer',
      reasoning: reasoning.trim(),
      steps,
      content,
      sources: dedupeSources(sources),
      elapsedMs,
      live: isLive,
      usage: final ? final.usage : null,
      costYuan: final ? final.costYuan : null,
    })
    reasoning = ''
    steps = []
    sources = []
    pending = false
  }

  for (const m of messages) {
    if (m.role === 'user') {
      if (pending) flush('', 0, false, null)
      if (!m.hidden) out.push({ kind: 'user', text: m.content, imagePath: m.imagePath ?? null })
      continue
    }
    if (m.role === 'assistant') {
      if (m.reasoning.trim() !== '') {
        reasoning += (reasoning ? '\n\n' : '') + m.reasoning.trim()
      }
      pending = true
      if (m.toolCalls.length === 0) flush(m.content, m.elapsedMs, false, m)
      continue
    }
    // tool 消息：保留为步骤，并汇总它带回的来源
    steps = [...steps, m]
    if (m.sources.length > 0) sources = [...sources, ...m.sources]
    pending = true
  }
  if (pending) flush('', 0, false, null)
  if (live) {
    const last = out[out.length - 1]
    if (hasStream && last && last.kind === 'answer') {
      out[out.length - 1] = { ...last, live: true, elapsedMs: 0 }
    } else {
      out.push({
        kind: 'answer',
        reasoning: '',
        steps: [],
        content: '',
        sources: [],
        elapsedMs: 0,
        live: true,
        usage: null,
        costYuan: null,
      })
    }
  }
  return out
}

/** 最近一轮已完成回答（无工具调用）的追问卡片。 */
export function lastFollowUpCards(messages: readonly AiMessage[]): string[] {
  for (let i = messages.length - 1; i >= 0; i -= 1) {
    const m = messages[i]
    if (m.role === 'assistant' && m.toolCalls.length === 0) return m.cards
  }
  return []
}

/** 流式期间的阶段文案（优先级：正文 > 工具结果未回 > 思考 > 连接）。 */
export function liveStatusText(content: string, reasoning: string, lastStep: AiMessage | null): string {
  if (content.trim() !== '') return '正在回答…'
  if (lastStep && lastStep.content.trim() === '') return '正在检索…'
  if (reasoning.trim() !== '') return '正在思考…'
  return '正在连接…'
}

/** 工具步骤折叠标题：查记录等 N 项（工具步骤不含搜索时） / 联网检索 N 次。 */
export function stepsSummary(steps: readonly AiMessage[], live: boolean): string {
  const searches = steps.filter((s) => s.toolName === 'web_search' || s.toolName === 'fetch_url').length
  const others = steps.length - searches
  let text = ''
  if (others > 0) text = `查记录等 ${others} 项`
  if (searches > 0) text += (text ? ' · ' : '') + `联网检索 ${searches} 次`
  if (!text) text = `工具 ${steps.length} 次`
  return live ? '正在查阅资料…' : text
}

/** 单条工具步骤的标题。 */
export function stepLabel(step: AiMessage): string {
  const query = (step.toolQuery ?? '').trim()
  if (step.toolName === 'fetch_url') return `读取网页：${query}`
  if (step.toolName === 'web_search') return `联网检索：${query}`
  return query
}

/**
 * 滚动跟随判定：若最后一个可见项不在视口内，无法判断距离，返回 null；
 * 否则返回最后一项底边超出视口底边的像素数（<=0 表示已在视口内）。
 */
export function overflowBelowViewport(
  totalItems: number,
  lastVisibleIndex: number | null,
  lastVisibleBottomPx: number,
  viewportBottomPx: number,
): number | null {
  if (totalItems <= 0) return 0
  if (lastVisibleIndex === null || lastVisibleIndex < totalItems - 1) return null
  return Math.max(0, lastVisibleBottomPx - viewportBottomPx)
}

export const NEAR_BOTTOM_PX = 72

export function isNearBottom(overflow: number | null, threshold = NEAR_BOTTOM_PX): boolean {
  return overflow !== null && overflow <= threshold
}

/** 用户轮次增加或会话切换时，需要无条件回到底部。 */
export function isNewTurnOrConversation(
  userTurns: number,
  lastUserTurns: number,
  conversationId: number | null,
  lastConversationId: number | null,
): boolean {
  return userTurns !== lastUserTurns || (lastConversationId !== null && conversationId !== lastConversationId)
}

export function shouldScroll(jumpToBottom: boolean, following: boolean): boolean {
  return jumpToBottom || following
}

export function followingAfterScroll(wasUserScroll: boolean, previous: boolean, nearBottom: boolean): boolean {
  return wasUserScroll ? nearBottom : previous
}

/* ---------- 金额 / token / 秒 ---------- */

export function formatYuan(v: number): string {
  if (v === 0) return '¥0'
  if (v < 0.01) return `¥${v.toFixed(4)}`
  if (v < 1) return `¥${v.toFixed(3)}`
  return `¥${v.toFixed(2)}`
}

export function formatTokens(n: number): string {
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(2)}M`
  if (n >= 10_000) return `${(n / 1000).toFixed(1)}k`
  if (n >= 1_000) return `${(n / 1000).toFixed(2)}k`
  return String(n)
}

export function usageTotalTokens(usage: AiUsage | null): number {
  return usage ? usage.promptTokens + usage.completionTokens : 0
}

export function formatElapsedSeconds(elapsedMs: number): string {
  return (elapsedMs / 1000).toFixed(1)
}

/* ---------- 会话列表分组 ---------- */

export type ConsultSessionGroupLabel = '今天' | '昨天' | '近 7 天' | '更早'

export interface ConsultSessionGroup {
  label: ConsultSessionGroupLabel
  sessions: ConsultSessionEntity[]
}

export const CONSULT_GROUP_LABELS: readonly ConsultSessionGroupLabel[] = ['今天', '昨天', '近 7 天', '更早']

/** 本地零点起算、往前 offsetDays 天的毫秒时间戳（offsetDays 为负）。 */
export function consultDayStart(now: number, offsetDays: number): number {
  const d = new Date(now)
  d.setHours(0, 0, 0, 0)
  d.setDate(d.getDate() + offsetDays)
  return d.getTime()
}

/** 置顶优先，其次按更新时间倒序（契约已排序，这里防御性再排一次）。 */
export function sortConsultSessions(sessions: readonly ConsultSessionEntity[]): ConsultSessionEntity[] {
  return [...sessions].sort((a, b) => Number(b.pinned) - Number(a.pinned) || b.updatedAt - a.updatedAt)
}

export function groupConsultSessions(
  sessions: readonly ConsultSessionEntity[],
  now: number = Date.now(),
): ConsultSessionGroup[] {
  const todayStart = consultDayStart(now, 0)
  const yesterdayStart = consultDayStart(now, -1)
  const weekStart = consultDayStart(now, -6)
  const buckets = new Map<ConsultSessionGroupLabel, ConsultSessionEntity[]>()
  for (const s of sortConsultSessions(sessions)) {
    const label: ConsultSessionGroupLabel =
      s.updatedAt >= todayStart ? '今天' : s.updatedAt >= yesterdayStart ? '昨天' : s.updatedAt >= weekStart ? '近 7 天' : '更早'
    const list = buckets.get(label)
    if (list) list.push(s)
    else buckets.set(label, [s])
  }
  return CONSULT_GROUP_LABELS.filter((l) => buckets.has(l)).map((label) => ({ label, sessions: buckets.get(label) ?? [] }))
}

/** 会话显示标题：空标题时兜底为「新对话」。 */
export function consultSessionTitle(title: string): string {
  return title.trim() || '新对话'
}

/* [INPUT]: 依赖 ./AiModels 的 AiMessage/aiMessage 与 ./AgentPrompt 的 splitCards */
/* [OUTPUT]: 导出 ChatContext（MAX_TURNS、KEEP_RECENT_TURNS、SUMMARY_MAX_CHARS、PRIORITY_KEYWORDS、compact、summaryText、clean、clip） */
/* [POS]: core/ai 的咨询对话上下文压缩，对应 Android app/ai/ChatContext.kt；被 AiClient 在请求历史前调用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { aiMessage } from './AiModels'
import type { AiMessage } from './AiModels'
import { AgentPrompt } from './AgentPrompt'

/**
 * 咨询对话的上下文控制：省 token、保持前缀稳定以命中缓存。
 *
 * DeepSeek 的上下文缓存按请求前缀匹配（约 128 token 一块），前缀任何一个字变了，后面全部未命中。所以：
 * 1. 请求顺序固定为：静态系统提示词（所有对话共用）→ 本次标签上下文 + 日期 → 对话历史；
 *    日期、标签数据这类会变的内容不放进第一条系统消息。
 * 2. 已结束的轮次按固定规则压缩（见 compact），压缩结果只取决于历史本身，
 *    连续追问时前面的前缀保持不变。
 * 3. 思考强度在一次对话内不变（改 reasoning_effort 会导致缓存全部失效，已实测）。
 */

/** 超过这么多轮后，把较早的轮次压成摘要，保留第一轮（带照片的解读）和最近 KEEP_RECENT_TURNS 轮。 */
const MAX_TURNS = 8
const KEEP_RECENT_TURNS = 5

/** 较早轮次摘要的总字数上限（中文按字符计）。 */
const SUMMARY_MAX_CHARS = 900

/** 单条摘要里问题、回答各自的截断长度。 */
const QUESTION_CHARS = 40
const ANSWER_CHARS = 70

/**
 * 摘要提权关键词：仅强事实词（过敏/疾病/孕哺等）。
 * 不含「不吃/减脂/儿童/大豆」等高频口语，避免预算紧张时摘要退化成只留最早几轮。
 */
const PRIORITY_KEYWORDS = [
  '过敏', '不耐受', '忌口', '不能吃', '乳糖', '麸质', '花生',
  '怀孕', '孕期', '哺乳', '备孕', '糖尿病', '高血压',
  '肾病', '痛风', '素食', '蛋奶', '海鲜'
]

interface SummaryRow {
  index: number
  line: string
  priority: boolean
}

function compact(history: AiMessage[]): AiMessage[] {
  const slim: AiMessage[] = []
  for (const m of history) {
    if (m.role === 'tool') continue
    if (m.role === 'assistant' && m.toolCalls.length > 0) continue
    if (m.role === 'assistant' && m.content.trim() === '') continue
    if (m.role === 'assistant') slim.push(aiMessage({ role: 'assistant', content: m.content }))
    else if (m.role === 'user') slim.push(aiMessage({ role: 'user', content: m.content, imagePath: m.imagePath }))
  }

  // 按用户消息切分成轮
  const turns: AiMessage[][] = []
  for (const m of slim) {
    if (m.role === 'user' || turns.length === 0) turns.push([m])
    else turns[turns.length - 1].push(m)
  }
  if (turns.length <= MAX_TURNS) return turns.flat()
  // 每次多省略 3 轮：省略点不会每轮都移动，之后几轮追问的前缀仍能命中缓存
  const excess = turns.length - 1 - KEEP_RECENT_TURNS
  const dropped = Math.min(turns.length - 2, Math.floor((excess + 2) / 3) * 3)
  const droppedTurns = turns.slice(1, 1 + dropped)
  const out: AiMessage[] = []
  out.push(...turns[0])
  out.push(aiMessage({ role: 'user', content: summaryText(droppedTurns, dropped) }))
  out.push(aiMessage({ role: 'assistant', content: '好的，我已了解前面这些内容。' }))
  for (const turn of turns.slice(1 + dropped)) out.push(...turn)
  return out
}

/**
 * 把较早的若干轮压成一段摘要：每轮一行「问：… → 答：…」。
 * 超预算时优先保留含 PRIORITY_KEYWORDS 的问答（仍确定性：关键词集合固定）；
 * 优先行与普通行都从新到旧填充，避免只留下最早几轮。同输入同输出，前缀缓存稳定。
 */
function summaryText(droppedTurns: AiMessage[][], dropped: number): string {
  const rows: SummaryRow[] = []
  droppedTurns.forEach((turn, idx) => {
    const qRaw = clean(turn.find((m) => m.role === 'user')?.content ?? '')
    const aRaw = clean(turn.slice().reverse().find((m) => m.role === 'assistant')?.content ?? '')
    if (qRaw.trim() === '' && aRaw.trim() === '') return
    const q = qRaw.trim() === '' ? null : clip(qRaw, QUESTION_CHARS)
    const a = aRaw.trim() === '' ? null : clip(aRaw, ANSWER_CHARS)
    let line = ''
    if (q !== null && q.trim() !== '') line += `问：${q}`
    if (a !== null && a.trim() !== '') {
      if (q !== null && q.trim() !== '') line += ' → '
      line += `答：${a}`
    }
    const hay = qRaw + ' ' + aRaw
    const priority = PRIORITY_KEYWORDS.some((k) => hay.includes(k))
    rows.push({ index: idx, line, priority })
  })
  // 优先行、普通行都从新到旧填，再按原时间序输出
  const selected = new Set<number>()
  let used = 0
  const tryAdd = (row: SummaryRow): boolean => {
    if (selected.has(row.index)) return false
    if (used + row.line.length > SUMMARY_MAX_CHARS) return false
    selected.add(row.index)
    used += row.line.length
    return true
  }
  rows
    .filter((r) => r.priority)
    .slice()
    .reverse()
    .forEach(tryAdd)
  rows
    .slice()
    .reverse()
    .forEach(tryAdd)
  const kept = rows
    .filter((r) => selected.has(r.index))
    .sort((a, b) => a.index - b.index)
    .map((r) => r.line)
  const omittedEarlier = rows.length - kept.length
  const head = `（较早的 ${dropped} 轮对话已压缩为摘要，供你保持上下文）`
  const tail = omittedEarlier > 0 ? `\n…另有 ${omittedEarlier} 轮更早的问答已省略。` : ''
  return head + '\n' + kept.join('\n') + tail
}

/** 去掉 Markdown 标记、卡片行、换行，压成一行便于摘要。 */
function clean(text: string): string {
  const body = AgentPrompt.splitCards(text)[0]
  return body
    .replace(/^\s*#{1,6}\s*/gm, '')
    .replace(/[*_`>]/g, '')
    .replace(/^\s*[-•]\s*/gm, '')
    .replace(/\s+/g, ' ')
    .replace(/（[^）]{0,20}）$/, '')
    .trim()
}

/** 按句号/分号截断到不超过 max 个字，尽量不截半个句子。 */
function clip(text: string, max: number): string {
  if (text.length <= max) return text
  const head = text.slice(0, max)
  const cut = Math.max(head.lastIndexOf('。'), head.lastIndexOf('；'), head.lastIndexOf('！'), head.lastIndexOf('？'))
  return cut >= Math.floor(max / 3) ? head.slice(0, cut + 1) : head.trimEnd() + '…'
}

export const ChatContext = {
  MAX_TURNS,
  KEEP_RECENT_TURNS,
  SUMMARY_MAX_CHARS,
  PRIORITY_KEYWORDS,
  compact,
  summaryText,
  clean,
  clip
}

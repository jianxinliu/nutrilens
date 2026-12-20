/* [INPUT]: 依赖 ./AiModels 的 AiMessage 类型 */
/* [OUTPUT]: 导出 ConsultTitles（TIMEOUT_MS、MAX_TOKENS、SYSTEM_PROMPT、userText、parse） */
/* [POS]: core/ai 的咨询历史短标题提示词与解析，对应 Android app/ai/ConsultTitles.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AiMessage } from './AiModels'

/**
 * 给一段咨询生成短标题，用于历史列表。
 * 标题由模型概括，比首句提问更能说明这段对话在聊什么。
 */
const TIMEOUT_MS = 15_000
const MAX_TOKENS = 40

const SYSTEM_PROMPT = `你负责给一段健康饮食咨询起标题，方便用户以后翻找。
只输出标题本身：8–14 个汉字，概括用户真正关心的事，不要引号、书名号、句号或「咨询」「对话」这类词，不要换行，不要解释。
示例：孩子能喝这款饮料吗 → 儿童含糖饮料选择`

function userText(messages: AiMessage[]): string {
  const out: string[] = []
  out.push('对话内容：')
  messages
    .filter((m) => !m.hidden && m.content.trim() !== '' && m.toolCalls.length === 0)
    .slice(0, 6)
    .forEach((m) => {
      const text = m.content.split('\n').join(' ').slice(0, 120)
      out.push(m.role === 'user' ? `用户：${text}` : `助手：${text}`)
    })
  out.push('请给出标题。')
  return out.join('\n')
}

const TITLE_TRIM_CHARS = '"\'“”‘’《》。.：:'

function trimChars(s: string, chars: string): string {
  let start = 0
  let end = s.length
  while (start < end && chars.includes(s[start])) start++
  while (end > start && chars.includes(s[end - 1])) end--
  return s.slice(start, end)
}

/** 去掉引号、多余空白与超长内容；无法得到有效标题时返回 null。 */
function parse(text: string | null | undefined): string | null {
  const firstLine = (text ?? '').split(/\r\n|\n|\r/).find((line) => line.trim() !== '') ?? ''
  const cleaned = trimChars(firstLine.trim(), TITLE_TRIM_CHARS).replace(/\s+/g, '')
  return cleaned.length >= 2 && cleaned.length <= 24 ? cleaned : null
}

export const ConsultTitles = {
  TIMEOUT_MS,
  MAX_TOKENS,
  SYSTEM_PROMPT,
  userText,
  parse
}

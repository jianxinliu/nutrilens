/* [INPUT]: 类型引用 ../data/Entities 的 ConsultSessionEntity 与 ./AiModels 的 AiMessage */
/* [OUTPUT]: 导出 ConsultDigest（list/detail/firstQuestion）：咨询记录轻量摘要与问答对压缩 */
/* [POS]: core/ai 的咨询历史摘要，对应 Android app/ai/ConsultDigest.kt；供提示词注入与 list_consults/get_consult 工具使用 */
/* [PROTOCOL]: 更新此头部时同步检查 ../../../CLAUDE.md */

import type { ConsultSessionEntity } from '../data/Entities'
import type { AiMessage } from './AiModels'

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

/** 对齐 Kotlin SimpleDateFormat("MM-dd HH:mm", Locale.CHINA) 的本地时区展示。 */
function formatTime(millis: number): string {
  const d = new Date(millis)
  return `${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

function oneLine(s: string, n: number): string {
  const t = s.replace(/\s+/g, ' ').trim()
  return t.length <= n ? t : t.slice(0, n) + '…'
}

function appendLine(parts: string[], line: string, max: number): void {
  const length = parts.reduce((sum, p) => sum + p.length, 0) + Math.max(0, parts.length - 1)
  if (length >= max) return
  parts.push(line)
}

/**
 * 咨询记录摘要：给模型一个「知道自己以前聊过什么」的轻量入口。
 *
 * - list 只输出每段会话的一行摘要（编号/时间/标题），首次注入上下文时用，省 token。
 * - detail 把某段会话压成问答对，供模型用 get_consult 工具按需拉取。
 *
 * 全部本地计算，不额外调用模型。
 */
export const ConsultDigest = {
  list(sessions: ConsultSessionEntity[], limit = 8): string {
    if (sessions.length === 0) return ''
    const shown = sessions.slice(0, Math.max(0, limit))
    const head = shown
      .map((s) => `#${s.id} ${formatTime(s.updatedAt)} ${s.title.trim().length === 0 ? '历史对话' : s.title}`)
      .join('\n')
    const more = sessions.length > limit ? `\n（还有 ${sessions.length - limit} 段更早的会话）` : ''
    return head + more
  },

  detail(messages: AiMessage[], maxChars = 1200): string {
    const parts: string[] = []
    for (const m of messages) {
      const current = parts.reduce((sum, p) => sum + p.length, 0) + Math.max(0, parts.length - 1)
      if (current >= maxChars) break
      const text = m.content.trim()
      if (text.length === 0) continue
      if (m.role === 'user') appendLine(parts, '问：' + oneLine(text, 80), maxChars)
      else if (m.role === 'assistant') appendLine(parts, '答：' + oneLine(text, 160), maxChars)
    }
    return parts.join('\n').trim()
  },

  firstQuestion(messages: AiMessage[], max = 40): string {
    for (const m of messages) {
      if (m.role === 'user' && m.content.trim().length > 0) return oneLine(m.content, max)
    }
    return ''
  }
}

/* [INPUT]: 依赖 ./AskQuestion 的 AskQuestions.quoteJsonString、./MiniJson 的 MiniJson.parse、./AiModels 的 aiMessage/aiSource 与类型 */
/* [OUTPUT]: 导出 ConsultChatCodec（encode/decode）：咨询会话消息持久化编解码 */
/* [POS]: core/ai 的咨询会话存储格式，对应 Android app/ai/ConsultChatCodec.kt；被 AppModel 持久化 ConsultSessionEntity.messagesJson 时调用 */
/* [PROTOCOL]: 更新此头部时同步检查 ../../../CLAUDE.md */

import { AskQuestions } from './AskQuestion'
import { MiniJson } from './MiniJson'
import { aiMessage, aiSource, type AiMessage, type AiSource } from './AiModels'

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

/**
 * 咨询会话消息的持久化编解码。
 *
 * 只保留「重新展示」和「继续对话」需要的字段：正文、思考、来源、配图、追问卡片、角色。
 * 工具调用细节、用量、耗时属于当次运行的诊断信息，不落盘（继续对话时模型也只看到压缩后的
 * 文本历史，因此不影响上下文）。
 */
export const ConsultChatCodec = {
  encode(messages: AiMessage[]): string {
    const parts: string[] = []
    for (const m of messages) {
      if (m.hidden) continue
      const sources =
        '[' +
        m.sources
          .map((s) => `{"title":${AskQuestions.quoteJsonString(s.title)},"url":${AskQuestions.quoteJsonString(s.url)}}`)
          .join(',') +
        ']'
      const cards = '[' + m.cards.map((it) => AskQuestions.quoteJsonString(it)).join(',') + ']'
      const image =
        m.imagePath !== null ? `"imagePath":${AskQuestions.quoteJsonString(m.imagePath)},` : ''
      parts.push(
        '{' +
          `"role":${AskQuestions.quoteJsonString(m.role)},` +
          `"content":${AskQuestions.quoteJsonString(m.content)},` +
          `"reasoning":${AskQuestions.quoteJsonString(m.reasoning)},` +
          image +
          `"cards":${cards},` +
          `"sources":${sources}` +
          '}'
      )
    }
    return '[' + parts.join(',') + ']'
  },

  decode(json: string): AiMessage[] {
    let root: unknown
    try {
      root = MiniJson.parse(json)
    } catch {
      return []
    }
    if (!Array.isArray(root)) return []
    const out: AiMessage[] = []
    for (const raw of root) {
      if (!isRecord(raw)) continue
      const role = raw['role']
      if (typeof role !== 'string') continue
      const sources: AiSource[] = []
      const rawSources = raw['sources']
      if (Array.isArray(rawSources)) {
        for (const s of rawSources) {
          if (!isRecord(s)) continue
          const url = s['url']
          if (typeof url !== 'string' || !/^https?:\/\//i.test(url.trim())) continue
          const title = s['title']
          sources.push(aiSource({ title: typeof title === 'string' ? title : url, url: url.trim() }))
        }
      }
      const rawCards = raw['cards']
      const cards = Array.isArray(rawCards) ? rawCards.filter((it): it is string => typeof it === 'string') : []
      const content = raw['content']
      const reasoning = raw['reasoning']
      const imagePath = raw['imagePath']
      out.push(
        aiMessage({
          role,
          content: typeof content === 'string' ? content : '',
          reasoning: typeof reasoning === 'string' ? reasoning : '',
          sources,
          imagePath: typeof imagePath === 'string' ? imagePath : null,
          cards
        })
      )
    }
    return out
  }
}

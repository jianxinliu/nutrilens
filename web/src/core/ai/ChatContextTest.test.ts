import { describe, expect, test } from 'vitest'
import { ChatContext } from './ChatContext'
import { aiMessage, aiToolCall, type AiMessage } from './AiModels'

/** 对话上下文压缩：丢掉思考/工具消息，较早轮次压成摘要，最近轮次保持原样。 */
function turn(q: string, a: string): AiMessage[] {
  return [
    aiMessage({ role: 'user', content: q }),
    aiMessage({ role: 'assistant', content: a, reasoning: '长思考过程'.repeat(50) })
  ]
}

function history(turns: number): AiMessage[] {
  const out: AiMessage[] = []
  out.push(aiMessage({ role: 'user', content: '请解读这款食品的营养成分表', imagePath: '/tmp/a.jpg' }))
  out.push(aiMessage({ role: 'assistant', content: '结论：整体尚可，注意钠。' }))
  for (let i = 2; i <= turns; i++) out.push(...turn(`问题${i}`, `回答${i}：结论${i}。补充说明${i}。`))
  return out
}

describe('ChatContext', () => {
  test('shortHistory_keptVerbatimWithoutReasoning', () => {
    const out = ChatContext.compact(history(3))
    expect(out.length).toBe(6)
    expect(out.every((m) => m.reasoning.length === 0)).toBe(true)
    expect(out[0].imagePath).toBe('/tmp/a.jpg')
    expect(out[4].content).toBe('问题3')
    expect(out[5].content).toBe('回答3：结论3。补充说明3。')
  })

  test('longHistory_summarizesDroppedTurnsInsteadOfDroppingThem', () => {
    const out = ChatContext.compact(history(16))
    const summary = out.filter((m) => m.role === 'user' && m.content.startsWith('（较早的'))
    expect(summary.length).toBe(1)
    const text = summary[0].content
    expect(text.includes('问：问题')).toBe(true)
    expect(text.includes('答：回答')).toBe(true)
    expect(text.length <= ChatContext.SUMMARY_MAX_CHARS + 60).toBe(true)
    // 第一轮（带照片）与最近几轮仍在
    expect(out[0].imagePath).toBe('/tmp/a.jpg')
    expect(out.some((m) => m.content === '问题16')).toBe(true)
    expect(out.some((m) => m.content === '问题14')).toBe(true)
  })

  test('toolMessagesAndEmptyAssistant_removed', () => {
    const h = [
      aiMessage({ role: 'user', content: '问1' }),
      aiMessage({
        role: 'assistant',
        content: '',
        toolCalls: [aiToolCall({ id: '1', name: 'web_search', arguments: '{}' })]
      }),
      aiMessage({ role: 'tool', content: '检索结果', toolCallId: '1' }),
      aiMessage({ role: 'assistant', content: '答1。' })
    ]
    const out = ChatContext.compact(h)
    expect(out.map((m) => m.role)).toEqual(['user', 'assistant'])
    expect(out[out.length - 1].content).toBe('答1。')
  })

  test('summaryIsDeterministic_forCacheStability', () => {
    const h = history(16)
    expect(ChatContext.compact(h)).toEqual(ChatContext.compact(h))
  })

  test('clean_stripsMarkdownAndCards', () => {
    const raw = [
      '## 【结论】',
      '**注意钠**：每100g含钠 497mg。',
      '- 每天不超过半块',
      '<cards>["孩子能吃吗？"]</cards>'
    ].join('\n')
    const c = ChatContext.clean(raw)
    expect(c.includes('**')).toBe(false)
    expect(c.includes('<cards>')).toBe(false)
    expect(c.includes('#')).toBe(false)
    expect(c.includes('注意钠')).toBe(true)
  })

  test('clip_cutsAtSentenceBoundary', () => {
    const s = '第一句话。第二句话很长很长很长。第三句。'
    expect(ChatContext.clip(s, 8).endsWith('。')).toBe(true)
    expect(ChatContext.clip('短句', 10)).toBe('短句')
  })

  test('summary_keepsPriorityKeywordTurnsUnderBudget', () => {
    // 构造超预算：大量普通轮 + 靠前的过敏事实；预算紧张时过敏行仍应留下
    const turns: AiMessage[][] = []
    turns.push([
      aiMessage({ role: 'user', content: '我对花生过敏，不能吃含花生的食品' }),
      aiMessage({ role: 'assistant', content: '已记下：花生过敏，避免含花生制品。' })
    ])
    for (let i = 0; i < 40; i++) {
      turns.push([
        aiMessage({ role: 'user', content: `普通问题${i} 今天吃什么比较好` }),
        aiMessage({ role: 'assistant', content: `普通回答${i}：均衡饮食即可，注意蔬菜。` })
      ])
    }
    const text = ChatContext.summaryText(turns, turns.length)
    expect(text.includes('过敏') || text.includes('花生')).toBe(true)
    expect(text.startsWith('（较早的')).toBe(true)
    // 同输入同输出，利于前缀缓存
    expect(text).toBe(ChatContext.summaryText(turns, turns.length))
  })

  test('summary_prefersRecentWhenWeakKeywordFloods', () => {
    // 「不吃」不再是优先词；预算紧张时应更偏向保留较新轮次，而不是最早几轮
    const turns: AiMessage[][] = []
    turns.push([
      aiMessage({ role: 'user', content: '我不吃香菜，能推荐别的吗' }),
      aiMessage({ role: 'assistant', content: '可以，换西兰花或菠菜。' })
    ])
    for (let i = 0; i < 35; i++) {
      turns.push([
        aiMessage({ role: 'user', content: `普通问题${i} 这周怎么吃` }),
        aiMessage({ role: 'assistant', content: `普通回答${i}：均衡搭配即可。` })
      ])
    }
    turns.push([
      aiMessage({ role: 'user', content: '最近想多吃深色蔬菜，有没有搭配建议' }),
      aiMessage({ role: 'assistant', content: '菠菜配鸡蛋、紫甘蓝配豆腐都不错。' })
    ])
    const text = ChatContext.summaryText(turns, turns.length)
    expect(text.includes('深色蔬菜') || text.includes('菠菜')).toBe(true)
    expect(text.startsWith('（较早的')).toBe(true)
  })
})

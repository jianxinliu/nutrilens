import { describe, expect, test } from 'vitest'
import { SessionStatus } from './SessionStatus'
import { aiMessage } from './AiModels'

describe('SessionStatus', () => {
  test('note_emptyUntilRecorded', () => {
    const s = new SessionStatus()
    expect(s.note()).toBe('')
  })

  test('record_andIngest_buildDeterministicNote', () => {
    const s = new SessionStatus()
    s.record('web_search', '钠 每日上限 site:who.int')
    s.record('get_scan', '读取记录 #12')
    s.record('list_meals', '查看餐食 近7天')
    s.ingest([
      aiMessage({ role: 'tool', content: '…', toolName: 'lookup_additive', toolQuery: '查添加剂库：阿斯巴甜' }),
      aiMessage({ role: 'assistant', content: '结论' })
    ])
    const n1 = s.note()
    const n2 = s.note()
    expect(n1).toBe(n2)
    expect(n1).toContain('【本会话已获取】')
    expect(n1).toContain('已检索')
    expect(n1).toContain('已读扫描')
    expect(n1).toContain('已读饮食')
    expect(n1).toContain('已查添加剂')
    expect(n1).toContain('不要重复')
  })

  test('record_advisorKnowledge', () => {
    const s = new SessionStatus()
    s.record('lookup_advisor_knowledge', '查顾问知识库：生酮')
    const n = s.note()
    expect(n).toContain('已查顾问知识')
    expect(n).toContain('生酮')
  })

  test('clear_resets', () => {
    const s = new SessionStatus()
    s.record('web_search', '糖 限量')
    expect(s.note().length).toBeGreaterThan(0)
    s.clear()
    expect(s.note()).toBe('')
  })
})

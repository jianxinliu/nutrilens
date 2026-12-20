import { describe, expect, it } from 'vitest'
import { aiMessage, aiSource } from '../../core/ai/AiModels'
import type { ConsultSessionEntity } from '../../core/data/Entities'
import type { AiUsage } from '../../core/engine/AiPricing'
import {
  NEAR_BOTTOM_PX,
  buildChatItems,
  consultDayStart,
  consultSessionTitle,
  followingAfterScroll,
  formatElapsedSeconds,
  formatTokens,
  formatYuan,
  groupConsultSessions,
  isNearBottom,
  isNewTurnOrConversation,
  lastFollowUpCards,
  liveStatusText,
  overflowBelowViewport,
  shouldScroll,
  sortConsultSessions,
  stepLabel,
  stepsSummary,
  usageTotalTokens,
  visibleMessageCount,
} from './consultLogic'

function usage(init: Partial<AiUsage> = {}): AiUsage {
  return {
    requests: 1,
    promptTokens: 1200,
    cacheHitTokens: 0,
    cacheMissTokens: 1200,
    completionTokens: 300,
    reasoningTokens: 0,
    searchCalls: 0,
    fetchCalls: 0,
    ...init,
  }
}

function session(id: number, updatedAt: number, pinned = false): ConsultSessionEntity {
  return { id, title: `会话 ${id}`, messagesJson: '[]', createdAt: updatedAt, updatedAt, pinned }
}

describe('visibleMessageCount', () => {
  it('只统计界面可见的消息', () => {
    const list = [
      aiMessage({ role: 'user', content: '首问', hidden: true }),
      aiMessage({ role: 'user', content: '今天怎么吃' }),
      aiMessage({ role: 'assistant', content: '先吃够蔬菜。' }),
    ]
    expect(visibleMessageCount(list)).toBe(2)
    expect(visibleMessageCount([])).toBe(0)
  })
})

describe('buildChatItems', () => {
  it('把同轮思考、工具步骤、正文与来源合成一张答案卡', () => {
    const repeated = aiSource({ title: '同一篇', url: 'https://example.com/a' })
    const sourceA = aiSource({ title: '资料 A', url: 'https://example.com/a', site: 'example.com' })
    const sourceB = aiSource({ title: '资料 B', url: 'https://example.com/b' })
    const u = usage()
    const items = buildChatItems(
      [
        aiMessage({ role: 'user', content: '晚饭怎么吃', imagePath: '/cache/consult/a.jpg' }),
        aiMessage({
          role: 'assistant',
          content: '',
          reasoning: ' 先看今天的记录 ',
          toolCalls: [{ id: 'reason_1', name: 'list_meals', arguments: '{}' }],
        }),
        aiMessage({
          role: 'assistant',
          content: '',
          toolCalls: [{ id: 'call_1', name: 'list_meals', arguments: '{}' }],
        }),
        aiMessage({
          role: 'tool',
          content: '今天两餐',
          toolCallId: 'call_1',
          toolName: 'list_meals',
          toolQuery: '今天',
          sources: [repeated, sourceA],
        }),
        aiMessage({
          role: 'assistant',
          content: '',
          reasoning: '再查一下来源',
          toolCalls: [{ id: 'reason_2', name: 'web_search', arguments: '{}' }],
        }),
        aiMessage({
          role: 'assistant',
          content: '',
          toolCalls: [{ id: 'call_2', name: 'web_search', arguments: '{}' }],
        }),
        aiMessage({
          role: 'tool',
          content: '检索完成',
          toolName: 'web_search',
          toolQuery: ' 晚饭 蛋白 ',
          sources: [repeated, sourceB],
        }),
        aiMessage({
          role: 'assistant',
          content: '晚餐补一份优质蛋白。',
          elapsedMs: 4200,
          usage: u,
          costYuan: 0.012,
          cards: ['蛋白吃多少？', '哪些算优质蛋白？'],
        }),
      ],
      false,
      false,
    )

    expect(items).toHaveLength(2)
    expect(items[0]).toEqual({ kind: 'user', text: '晚饭怎么吃', imagePath: '/cache/consult/a.jpg' })
    const answer = items[1]
    if (answer.kind !== 'answer') throw new Error('expected answer item')
    expect(answer.content).toBe('晚餐补一份优质蛋白。')
    expect(answer.reasoning).toBe('先看今天的记录\n\n再查一下来源')
    expect(answer.steps.map((s) => s.toolName)).toEqual(['list_meals', 'web_search'])
    expect(answer.sources.map((s) => s.url)).toEqual(['https://example.com/a', 'https://example.com/b'])
    expect(answer.elapsedMs).toBe(4200)
    expect(answer.live).toBe(false)
    expect(answer.usage).toEqual(u)
    expect(answer.costYuan).toBe(0.012)
  })

  it('忽略 hidden 用户消息，只显示可读的问题', () => {
    const items = buildChatItems(
      [
        aiMessage({ role: 'user', content: '系统指令', hidden: true }),
        aiMessage({ role: 'user', content: '这段能不能吃？', imagePath: null }),
        aiMessage({ role: 'assistant', content: '要看配料表。' }),
      ],
      false,
      false,
    )
    expect(items.map((i) => i.kind)).toEqual(['user', 'answer'])
    expect(items[0]).toEqual({ kind: 'user', text: '这段能不能吃？', imagePath: null })
  })

  it('工具后没有收尾正文时，下一轮用户消息前补一张空答案卡', () => {
    const items = buildChatItems(
      [
        aiMessage({ role: 'user', content: '第一问' }),
        aiMessage({ role: 'assistant', content: '', reasoning: '想一想' }),
        aiMessage({ role: 'user', content: '第二问' }),
      ],
      false,
      false,
    )
    expect(items.map((i) => i.kind)).toEqual(['user', 'answer', 'user'])
    const answer = items[1]
    if (answer.kind !== 'answer') throw new Error('expected answer item')
    expect(answer.content).toBe('')
    expect(answer.reasoning).toBe('想一想')
    expect(answer.live).toBe(false)
  })

  it('有流式片段且末尾已是答案卡时，把它标为 live 并把耗时归零', () => {
    const items = buildChatItems(
      [
        aiMessage({ role: 'user', content: '问题' }),
        aiMessage({ role: 'assistant', content: '部分回答', elapsedMs: 1200 }),
      ],
      true,
      true,
    )
    const answer = items[1]
    if (answer.kind !== 'answer') throw new Error('expected answer item')
    expect(answer.live).toBe(true)
    expect(answer.content).toBe('部分回答')
    expect(answer.elapsedMs).toBe(0)
  })

  it('刚开始生成（还没有答案卡）时补一张 live 占位卡', () => {
    const items = buildChatItems([aiMessage({ role: 'user', content: '问题' })], true, false)
    expect(items).toHaveLength(2)
    const answer = items[1]
    if (answer.kind !== 'answer') throw new Error('expected answer item')
    expect(answer).toMatchObject({ kind: 'answer', content: '', live: true, elapsedMs: 0, usage: null })
  })

  it('已在流式中但没有流式片段时补 live 占位卡，不把完成卡标为进行中', () => {
    const items = buildChatItems(
      [
        aiMessage({ role: 'user', content: '问题' }),
        aiMessage({ role: 'assistant', content: '早先的回答', elapsedMs: 500 }),
      ],
      true,
      false,
    )
    expect(items).toHaveLength(3)
    const done = items[1]
    if (done.kind !== 'answer') throw new Error('expected answer item')
    expect(done.live).toBe(false)
    expect(done.elapsedMs).toBe(500)
    const live = items[2]
    if (live.kind !== 'answer') throw new Error('expected live answer item')
    expect(live.live).toBe(true)
    expect(live.content).toBe('')
    expect(live.elapsedMs).toBe(0)
  })
})

describe('lastFollowUpCards', () => {
  it('取最近一条不带工具调用的回答卡片', () => {
    const messages = [
      aiMessage({ role: 'assistant', content: '旧答案', cards: ['旧追问'] }),
      aiMessage({
        role: 'assistant',
        content: '',
        toolCalls: [{ id: 'c1', name: 'web_search', arguments: '{}' }],
        cards: ['工具消息不该被取'],
      }),
      aiMessage({ role: 'assistant', content: '新答案', cards: ['新追问 1', '新追问 2'] }),
      aiMessage({
        role: 'assistant',
        content: '',
        toolCalls: [{ id: 'c2', name: 'list_meals', arguments: '{}' }],
        cards: ['还在调用工具，不算'],
      }),
    ]
    expect(lastFollowUpCards(messages)).toEqual(['新追问 1', '新追问 2'])
    expect(lastFollowUpCards(messages.slice(0, 2))).toEqual(['旧追问'])
    expect(lastFollowUpCards([aiMessage({ role: 'user', content: '你好' })])).toEqual([])
  })
})

describe('liveStatusText', () => {
  it('正文 > 工具结果未回 > 思考 > 连接', () => {
    const blankTool = aiMessage({ role: 'tool', content: '', toolName: 'web_search' })
    expect(liveStatusText('有正文', '有思考', blankTool)).toBe('正在回答…')
    expect(liveStatusText('  ', '有思考', blankTool)).toBe('正在检索…')
    expect(liveStatusText('', '有思考', aiMessage({ role: 'tool', content: '有结果' }))).toBe('正在思考…')
    expect(liveStatusText('', '  ', null)).toBe('正在连接…')
  })
})

describe('stepsSummary / stepLabel', () => {
  it('按工具类型汇总折叠标题', () => {
    const steps = [
      aiMessage({ role: 'tool', content: '', toolName: 'list_meals' }),
      aiMessage({ role: 'tool', content: '', toolName: 'web_search' }),
      aiMessage({ role: 'tool', content: '', toolName: 'fetch_url' }),
    ]
    expect(stepsSummary(steps, false)).toBe('查记录等 1 项 · 联网检索 2 次')
    expect(stepsSummary(steps.slice(1), false)).toBe('联网检索 2 次')
    expect(stepsSummary(steps.slice(0, 1), false)).toBe('查记录等 1 项')
    expect(stepsSummary([], false)).toBe('工具 0 次')
    expect(stepsSummary(steps, true)).toBe('正在查阅资料…')
  })

  it('单条步骤标题带搜索语义，查询串去空白', () => {
    expect(stepLabel(aiMessage({ role: 'tool', content: '', toolName: 'fetch_url', toolQuery: ' https://a.cn ' }))).toBe(
      '读取网页：https://a.cn',
    )
    expect(stepLabel(aiMessage({ role: 'tool', content: '', toolName: 'web_search', toolQuery: ' 膳食指南 ' }))).toBe(
      '联网检索：膳食指南',
    )
    expect(stepLabel(aiMessage({ role: 'tool', content: '', toolName: 'get_day_diet', toolQuery: ' 今天 ' }))).toBe('今天')
    expect(stepLabel(aiMessage({ role: 'tool', content: '', toolName: 'get_day_diet', toolQuery: null }))).toBe('')
  })
})

describe('滚动跟随判定', () => {
  it('overflowBelowViewport：无项返回 0，末项不可见时无法判断', () => {
    expect(overflowBelowViewport(0, null, 0, 500)).toBe(0)
    expect(overflowBelowViewport(3, null, 200, 500)).toBeNull()
    expect(overflowBelowViewport(3, 1, 200, 500)).toBeNull()
    expect(overflowBelowViewport(3, 2, 420, 500)).toBe(0)
    expect(overflowBelowViewport(3, 2, 640, 500)).toBe(140)
  })

  it('isNearBottom 只认非 null 且不超过阈值', () => {
    expect(isNearBottom(null)).toBe(false)
    expect(isNearBottom(NEAR_BOTTOM_PX)).toBe(true)
    expect(isNearBottom(NEAR_BOTTOM_PX + 1)).toBe(false)
    expect(isNearBottom(120, 150)).toBe(true)
  })

  it('用户轮次增加或切换会话时强制回到底部；首次进入不算切换', () => {
    expect(isNewTurnOrConversation(1, 0, null, null)).toBe(true)
    expect(isNewTurnOrConversation(1, 1, null, null)).toBe(false)
    expect(isNewTurnOrConversation(1, 1, 8, 7)).toBe(true)
    expect(isNewTurnOrConversation(1, 1, 7, null)).toBe(false)
    expect(isNewTurnOrConversation(1, 1, null, 7)).toBe(true)
  })

  it('新轮次或正在跟随时滚动；用户上滚后暂停，回到底部附近才恢复', () => {
    expect(shouldScroll(true, false)).toBe(true)
    expect(shouldScroll(false, true)).toBe(true)
    expect(shouldScroll(false, false)).toBe(false)
    expect(followingAfterScroll(true, true, false)).toBe(false)
    expect(followingAfterScroll(true, false, true)).toBe(true)
    expect(followingAfterScroll(false, true, false)).toBe(true)
    expect(followingAfterScroll(false, false, true)).toBe(false)
  })
})

describe('金额 / token / 耗时格式', () => {
  it('formatYuan 按量级保留有效数字', () => {
    expect(formatYuan(0)).toBe('¥0')
    expect(formatYuan(0.001)).toBe('¥0.0010')
    expect(formatYuan(0.00999)).toBe('¥0.0100')
    expect(formatYuan(0.5)).toBe('¥0.500')
    expect(formatYuan(1)).toBe('¥1.00')
    expect(formatYuan(12.345)).toBe('¥12.35')
  })

  it('formatTokens 千位以上缩写', () => {
    expect(formatTokens(0)).toBe('0')
    expect(formatTokens(999)).toBe('999')
    expect(formatTokens(1000)).toBe('1.00k')
    expect(formatTokens(1200)).toBe('1.20k')
    expect(formatTokens(12_000)).toBe('12.0k')
    expect(formatTokens(999_999)).toBe('1000.0k')
    expect(formatTokens(1_000_000)).toBe('1.00M')
    expect(formatTokens(2_345_678)).toBe('2.35M')
  })

  it('用量合计只算 prompt + completion，耗时保留一位小数', () => {
    expect(usageTotalTokens(null)).toBe(0)
    expect(usageTotalTokens(usage({ promptTokens: 1400, completionTokens: 260 }))).toBe(1660)
    expect(formatElapsedSeconds(0)).toBe('0.0')
    expect(formatElapsedSeconds(1234)).toBe('1.2')
    expect(formatElapsedSeconds(60_000)).toBe('60.0')
  })
})

describe('会话排序与分组', () => {
  const now = new Date(2026, 4, 15, 12, 0, 0).getTime()
  const at = (day: number, hour = 9) => new Date(2026, 4, day, hour, 0, 0).getTime()

  it('置顶优先，其次按更新时间倒序（不改原数组）', () => {
    const list = [session(1, at(15)), session(2, at(10), true), session(3, at(15, 11))]
    const sorted = sortConsultSessions(list)
    expect(sorted.map((s) => s.id)).toEqual([2, 3, 1])
    expect(list.map((s) => s.id)).toEqual([1, 2, 3])
  })

  it('按今天/昨天/近 7 天/更早分组，保留置顶与更新时间的顺序', () => {
    const list = [
      session(1, at(15, 8)),
      session(2, at(15, 10)),
      session(3, at(14, 22)),
      session(4, at(12, 9)),
      session(5, at(9, 9)),
      session(6, at(8, 9)),
      session(7, at(1, 9), true),
    ]
    const groups = groupConsultSessions(list, now)
    expect(groups.map((g) => g.label)).toEqual(['今天', '昨天', '近 7 天', '更早'])
    expect(groups[0]!.sessions.map((s) => s.id)).toEqual([2, 1])
    expect(groups[1]!.sessions.map((s) => s.id)).toEqual([3])
    expect(groups[2]!.sessions.map((s) => s.id)).toEqual([4, 5])
    expect(groups[3]!.sessions.map((s) => s.id)).toEqual([7, 6])
  })

  it('空分组不返回；空列表返回空数组', () => {
    const groups = groupConsultSessions([session(1, at(15))], now)
    expect(groups.map((g) => g.label)).toEqual(['今天'])
    expect(groupConsultSessions([], now)).toEqual([])
  })

  it('分组边界按本地零点计算', () => {
    expect(consultDayStart(now, 0)).toBe(new Date(2026, 4, 15, 0, 0, 0).getTime())
    expect(consultDayStart(now, -1)).toBe(new Date(2026, 4, 14, 0, 0, 0).getTime())
    expect(consultDayStart(now, -6)).toBe(new Date(2026, 4, 9, 0, 0, 0).getTime())
    const groups = groupConsultSessions([session(1, new Date(2026, 4, 8, 23, 59, 59).getTime())], now)
    expect(groups.map((g) => g.label)).toEqual(['更早'])
  })

  it('空白标题兜底为「新对话」', () => {
    expect(consultSessionTitle('')).toBe('新对话')
    expect(consultSessionTitle('   ')).toBe('新对话')
    expect(consultSessionTitle(' 减脂期怎么吃 ')).toBe('减脂期怎么吃')
  })
})

import { describe, expect, test } from 'vitest'
import type { ConsultSessionEntity } from '../data/Entities'
import { aiMessage } from './AiModels'
import { ConsultDigest } from './ConsultDigest'

function msg(role: string, content: string) {
  return aiMessage({ role, content })
}

describe('ConsultDigest', () => {
  test('listIsEmptyWhenNoSessions', () => {
    expect(ConsultDigest.list([])).toBe('')
  })

  test('listShowsIdAndTitleAndNotesOverflow', () => {
    const sessions: ConsultSessionEntity[] = [1, 2, 3].map((it) => ({
      id: it,
      title: `会话${it}`,
      messagesJson: '[]',
      createdAt: 0,
      updatedAt: 0,
      pinned: false
    }))
    const text = ConsultDigest.list(sessions, 2)
    expect(text).toContain('#1')
    expect(text).toContain('会话1')
    expect(text).toContain('还有 1 段更早')
  })

  test('detailCondensesQuestionAndAnswerAndSkipsBlank', () => {
    const messages = [
      msg('user', '我想减脂，晚餐怎么吃比较好？'),
      msg('assistant', '   '),
      msg('assistant', '晚餐可以少油少主食，多加蔬菜和优质蛋白。'),
      msg('tool', 'ignore me')
    ]
    const detail = ConsultDigest.detail(messages)
    expect(detail).toContain('问：我想减脂')
    expect(detail).toContain('答：晚餐可以少油少主食')
    expect(detail).not.toContain('ignore me')
  })

  test('firstQuestionFindsFirstUserLine', () => {
    const messages = [msg('assistant', 'hi'), msg('user', '第一个问题'), msg('user', '第二个')]
    expect(ConsultDigest.firstQuestion(messages)).toBe('第一个问题')
  })
})

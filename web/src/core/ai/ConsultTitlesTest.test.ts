import { describe, expect, test } from 'vitest'
import { ConsultTitles } from './ConsultTitles'
import { aiMessage, type AiMessage } from './AiModels'

function msg(role: string, text: string): AiMessage {
  return aiMessage({ role, content: text })
}

describe('ConsultTitles', () => {
  test('stripsQuotesAndTrailingPunctuation', () => {
    expect(ConsultTitles.parse('《儿童含糖饮料选择》。')).toBe('儿童含糖饮料选择')
    expect(ConsultTitles.parse('"控糖早餐怎么吃"\n')).toBe('控糖早餐怎么吃')
  })

  test('takesOnlyFirstNonBlankLine', () => {
    expect(ConsultTitles.parse('\n\n减脂期加餐\n这里不该出现')).toBe('减脂期加餐')
  })

  test('rejectsEmptyOrTooShort', () => {
    expect(ConsultTitles.parse(null)).toBeNull()
    expect(ConsultTitles.parse('  \n')).toBeNull()
    expect(ConsultTitles.parse('好')).toBeNull()
  })

  test('userTextSkipsHiddenAndToolMessages', () => {
    const text = ConsultTitles.userText([
      msg('user', '孩子能喝这款饮料吗'),
      aiMessage({ role: 'assistant', content: '内部工具结果', toolCalls: [], hidden: true }),
      msg('assistant', '看配料表里的糖和咖啡因。')
    ])
    expect(text.includes('用户：孩子能喝这款饮料吗')).toBe(true)
    expect(text.includes('助手：看配料表里的糖和咖啡因。')).toBe(true)
    expect(text.includes('内部工具结果')).toBe(false)
  })
})

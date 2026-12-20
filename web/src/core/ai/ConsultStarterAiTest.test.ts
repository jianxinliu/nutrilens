import { describe, expect, test } from 'vitest'
import { ConsultStarterAi } from './ConsultStarterAi'

describe('ConsultStarterAi', () => {
  test('parsesThreeQuestions', () => {
    const json = `{"questions":["「每日坚果」适合经常吃吗？","今天热量偏低，晚餐怎么安排？","减脂期加餐怎么选？"]}`
    const list = ConsultStarterAi.parse(json)
    expect(list.length).toBe(3)
    expect(list[0].includes('每日坚果')).toBe(true)
  })

  test('dropsTooShortOrTooLongAndDedupes', () => {
    const longQ = '这是一条明显超过四十个汉字的问题文案用来测试长度过滤是否生效需要再凑一些字啊啊啊啊啊啊'
    const json = `{"questions":["短","这是一条刚好长度的正常问题吗？","这是一条刚好长度的正常问题吗？","${longQ}"]}`
    const list = ConsultStarterAi.parse(json)
    expect(list.length).toBe(1)
    expect(list[0]).toBe('这是一条刚好长度的正常问题吗？')
  })

  test('extractsFromProseAndHandlesBadInput', () => {
    const text = `生成如下：{"questions":["点外卖怎么选更健康？","晚餐吃什么不容易长胖？","高血压挑食品要注意什么？"]}`
    expect(ConsultStarterAi.parse(text).length).toBe(3)
    expect(ConsultStarterAi.parse(null).length).toBe(0)
    expect(ConsultStarterAi.parse('').length).toBe(0)
  })

  test('userTextIncludesContextWithoutInventing', () => {
    const t = ConsultStarterAi.userText(['每日坚果'], 1, ['目标：减脂'], '全天热量', '晚餐')
    expect(t).toContain('每日坚果')
    expect(t).toContain('1 餐')
    expect(t).toContain('减脂')
    expect(t).toContain('晚餐')
  })
})

import { describe, expect, test } from 'vitest'
import { AskQuestion, AskQuestions } from './AskQuestion'

describe('AskQuestions', () => {
  test('parse_singleMultiScale', () => {
    const args = `{"questions":[
      {"id":"goal","title":"你的目标是？","type":"single","options":["减脂","增肌","控血糖"]},
      {"id":"avoid","title":"有哪些忌口？","type":"multi","options":["乳制品","海鲜","坚果"]},
      {"id":"bowls","title":"一顿吃几碗？","type":"scale","min":1,"max":5,"unit":"碗"}
    ]}`
    const qs = AskQuestions.parse(args)
    expect(qs).toHaveLength(3)
    expect(qs[0].type).toBe('single')
    expect(qs[0].options).toEqual(['减脂', '增肌', '控血糖'])
    expect(qs[1].type).toBe('multi')
    expect(qs[2].min).toBe(1)
    expect(qs[2].max).toBe(5)
    expect(qs[2].unit).toBe('碗')
  })

  test('parse_ignoresInvalidEntries', () => {
    const args = `{"questions":[{"title":"","type":"single","options":["a"]},{"id":"x","title":"ok","type":"single","options":[]},{"id":"y","title":"类型不对","type":"weird","options":["a","b"]}]}`
    const qs = AskQuestions.parse(args)
    expect(qs).toHaveLength(1)
    expect(qs[0].id).toBe('y')
    expect(qs[0].type).toBe('single')
  })

  test('parse_badJsonReturnsEmpty', () => {
    expect(AskQuestions.parse('not json')).toHaveLength(0)
    expect(AskQuestions.parse('{}')).toHaveLength(0)
  })

  test('answerJson_includesAnswerAndUnit', () => {
    const qs = [
      AskQuestion({ id: 'goal', title: '目标是？', type: 'single', options: ['减脂', '增肌'] }),
      AskQuestion({ id: 'bowls', title: '吃几碗？', type: 'scale', min: 1, max: 5, unit: '碗' })
    ]
    const json = AskQuestions.answerJson(qs, new Map([['goal', '减脂'], ['bowls', '2']]))
    expect(json).toContain('目标是？')
    expect(json).toContain('减脂')
    expect(json).toContain('2 碗')
  })

  test('answerJson_emptyTellsModelToProceed', () => {
    const json = AskQuestions.answerJson([], new Map())
    expect(json).toContain('跳过')
  })

  test('summary_listsQuestionAnswerPairs', () => {
    const qs = [
      AskQuestion({ id: 'goal', title: '减脂节奏', type: 'single', options: ['温和减脂', '较快'] }),
      AskQuestion({ id: 'act', title: '活动量', type: 'single', options: ['久坐', '运动'] })
    ]
    const text = AskQuestions.summary(qs, new Map([['goal', '温和减脂']]))
    expect(text.startsWith('问答：\n')).toBe(true)
    expect(text.split('\n')).toHaveLength(3)
    expect(text).toContain('减脂节奏 = 温和减脂')
    expect(text).toContain('活动量 = 未答')
    expect(AskQuestions.summary(qs, new Map())).toContain('未答')
    expect(text.indexOf('\n', text.indexOf('减脂节奏'))).toBeGreaterThan(0)
  })

  test('answerText_isPlainQaForModel', () => {
    const qs = [AskQuestion({ id: 'q', title: '一天吃几碗', type: 'scale', min: 1, max: 5, unit: '碗' })]
    expect(AskQuestions.answerText(qs, new Map([['q', '2']]))).toBe('问：一天吃几碗\n答：2 碗')
    expect(AskQuestions.answerText(qs, new Map())).toContain('没有回答')
    expect(AskQuestions.freeAnswerText(qs, '  一碗半  ').endsWith('一碗半')).toBe(true)
  })

  test('parse_readsImportantFlag', () => {
    const qs = AskQuestions.parse(
      `{"questions":[{"id":"age","title":"你的年龄","type":"single","options":["18-29","30-44"],"important":true},
         {"id":"goal","title":"你的目标","type":"single","options":["减脂","增肌"]}]}`
    )
    expect(qs).toHaveLength(2)
    expect(qs[0].important).toBe(true)
    expect(qs[1].important).toBe(false)
    expect(AskQuestions.SPEC).toContain('important')
  })

  test('parse_supportsTextQuestion', () => {
    const qs = AskQuestions.parse(
      `{"questions":[{"id":"taste","title":"口味偏好","type":"text","hint":"例如清淡、爱辣"}]}`
    )
    expect(qs).toHaveLength(1)
    expect(qs[0].type).toBe('text')
    expect(qs[0].options).toHaveLength(0)
    expect(AskQuestions.SPEC).toContain('"text"')
    expect(AskQuestions.answerText(qs, new Map([['taste', '清淡少油']]))).toBe('问：口味偏好\n答：清淡少油')
  })

  test('spec_describesTool', () => {
    const spec = AskQuestions.SPEC
    expect(spec).toContain('ask_user_question')
    expect(spec).toContain('single')
    expect(spec).toContain('multi')
    expect(spec).toContain('scale')
  })
})

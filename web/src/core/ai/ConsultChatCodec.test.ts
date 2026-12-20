import { describe, expect, test } from 'vitest'
import { aiMessage, aiSource } from './AiModels'
import { ConsultChatCodec } from './ConsultChatCodec'

describe('ConsultChatCodec', () => {
  test('roundTripsDisplayFields', () => {
    const messages = [
      aiMessage({ role: 'user', content: '中午吃了红烧肉', imagePath: '/x/y.jpg' }),
      aiMessage({
        role: 'assistant',
        content: '红烧肉偏油。',
        reasoning: '先看脂肪',
        sources: [aiSource({ title: '中国居民膳食指南', url: 'https://example.org/a' })],
        cards: ['怎么减油？', '推荐蔬菜']
      })
    ]
    const decoded = ConsultChatCodec.decode(ConsultChatCodec.encode(messages))
    expect(decoded).toHaveLength(2)
    expect(decoded[0].role).toBe('user')
    expect(decoded[0].imagePath).toBe('/x/y.jpg')
    expect(decoded[1].content).toBe('红烧肉偏油。')
    expect(decoded[1].reasoning).toBe('先看脂肪')
    expect(decoded[1].sources).toHaveLength(1)
    expect(decoded[1].sources[0].url).toBe('https://example.org/a')
    expect(decoded[1].cards).toEqual(['怎么减油？', '推荐蔬菜'])
  })

  test('hiddenMessagesAreNotPersisted', () => {
    const encoded = ConsultChatCodec.encode([
      aiMessage({ role: 'user', content: '问题' }),
      aiMessage({ role: 'user', content: '隐藏指令', hidden: true })
    ])
    expect(ConsultChatCodec.decode(encoded)).toHaveLength(1)
  })

  test('escapesQuotesAndNewlines', () => {
    const text = '他说："少油"\n第二行'
    const decoded = ConsultChatCodec.decode(ConsultChatCodec.encode([aiMessage({ role: 'assistant', content: text })]))
    expect(decoded[0].content).toBe(text)
  })

  test('malformedJsonReturnsEmpty', () => {
    expect(ConsultChatCodec.decode('not json')).toEqual([])
    expect(ConsultChatCodec.decode('[]')).toEqual([])
    expect(ConsultChatCodec.decode('{}')).toEqual([])
  })
})

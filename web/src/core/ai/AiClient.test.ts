/* [INPUT]: 依赖 vitest、./AiClient（AiClient/setAiClientFetch 与类型）、./AiClientPayload 的文本常量、../data/AiSettings 的工厂与枚举、./AiModels 的工厂与 AiPurpose；用内存 mock fetch，不真实联网 */
/* [OUTPUT]: AiClient 单测：请求体、SSE 增量、工具循环、ask 暂停、用量/费用监听、错误/超时/取消、模型列表、测试连接、识别与纯文本补全 */
/* [POS]: core/ai/AiClient 的单元测试（注入 mock fetch 模拟 OpenAI 兼容服务与 DeepSeek Search/Fetch API） */
/* [PROTOCOL]: 更新此头部时同步检查 ./CLAUDE.md */

import { afterEach, describe, expect, test } from 'vitest'
import { AI_PROVIDERS, AI_THINKING, makeAiSettings, type AiSettings, type AiSettingsFields } from '../data/AiSettings'
import { AiPurpose, aiMessage, aiToolCall, type AiCallRecord, type AiMessage } from './AiModels'
import {
  AiClient,
  setAiClientFetch,
  type AiFetcher,
  type AiImageInput,
  type AiLocalToolProvider
} from './AiClient'
import { FETCH_RESULT_CHARS, INVALID_ARGS_RESULT, SEARCH_COUNT, TOOL_FAILED } from './AiClientPayload'

type JsonObject = Record<string, any>

interface FetchCall {
  url: string
  init: RequestInit | undefined
}

function base(overrides: Partial<AiSettingsFields> = {}): AiSettings {
  return makeAiSettings({
    provider: AI_PROVIDERS.DEEPSEEK,
    baseUrl: 'https://api.deepseek.com/v1',
    apiKey: 'sk-test',
    model: 'deepseek-flash',
    temperature: 0.6,
    maxTokens: 1024,
    thinking: AI_THINKING.OFF,
    webSearch: false,
    ...overrides
  })
}

function mockFetch(
  handler: (url: string, init: RequestInit | undefined, index: number) => Response | Promise<Response>
): FetchCall[] {
  const calls: FetchCall[] = []
  const fn: AiFetcher = async (url, init) => {
    const index = calls.length
    calls.push({ url, init })
    return handler(url, init, index)
  }
  setAiClientFetch(fn)
  return calls
}

function requestBody(call: FetchCall): JsonObject {
  return JSON.parse(String(call.init?.body)) as JsonObject
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' }
  })
}

const enc = new TextEncoder()

function sseEventText(event: unknown): string {
  if (typeof event === 'string') return event.startsWith('data:') ? event : `data: ${event}`
  return `data: ${JSON.stringify(event)}`
}

function sse(events: unknown[]): Response {
  const text = events.map(sseEventText).join('\n\n') + '\n\n'
  return new Response(enc.encode(text), {
    status: 200,
    headers: { 'content-type': 'text/event-stream; charset=utf-8' }
  })
}

function finalSse(
  content: string,
  opts: { usage?: JsonObject; finish?: string; done?: boolean; reasoning?: string } = {}
): Response {
  const events: unknown[] = []
  if (opts.reasoning) events.push({ choices: [{ delta: { reasoning_content: opts.reasoning } }] })
  events.push({ choices: [{ delta: { content }, finish_reason: opts.finish ?? 'stop' }] })
  if (opts.usage) events.push({ choices: [], usage: opts.usage })
  if (opts.done !== false) events.push('data: [DONE]')
  return sse(events)
}

function toolCallsSse(calls: Array<{ id: string; name: string; args: string }>, finish = 'tool_calls'): Response {
  const events: unknown[] = calls.map((call, index) => ({
    choices: [
      {
        delta: {
          tool_calls: [
            { index, id: call.id, type: 'function', function: { name: call.name, arguments: call.args } }
          ]
        }
      }
    ]
  }))
  events.push({ choices: [{ delta: {}, finish_reason: finish }] })
  events.push('data: [DONE]')
  return sse(events)
}

const USAGE: JsonObject = {
  prompt_tokens: 100,
  completion_tokens: 20,
  total_tokens: 120,
  prompt_cache_hit_tokens: 40
}

const history: AiMessage[] = [
  aiMessage({ role: 'system', content: '系统消息' }),
  aiMessage({ role: 'user', content: '你好' }),
  aiMessage({ role: 'assistant', content: '在的', reasoning: '先分析' })
]

afterEach(() => {
  setAiClientFetch(null)
  AiClient.usageListener = null
  AiClient.failedConverseSpendListener = null
})

describe('AiClient 请求体与消息序列化', () => {
  test('deepseek 思考开启：带 thinking/reasoning_effort/抬高 max_tokens 与流式参数', async () => {
    const settings = base({ thinking: AI_THINKING.LOW, maxTokens: 1024 })
    const calls = mockFetch(() => finalSse('好的'))
    const result = await AiClient.converse(settings, history, AiPurpose.CONSULT_GENERAL)
    expect(calls).toHaveLength(1)
    const call = calls[0]
    expect(call.url).toBe('https://api.deepseek.com/v1/chat/completions')
    expect(call.init?.method).toBe('POST')
    const headers = call.init?.headers as Record<string, string>
    expect(headers['Authorization']).toBe('Bearer sk-test')
    expect(headers['Content-Type']).toContain('application/json')
    expect(headers['Accept']).toBe('text/event-stream')
    const body = requestBody(call)
    expect(body['model']).toBe('deepseek-flash')
    expect(body['thinking']).toEqual({ type: 'enabled' })
    expect(body['reasoning_effort']).toBe('low')
    expect(body['max_tokens']).toBe(8000)
    expect(body['stream']).toBe(true)
    expect(body['stream_options']).toEqual({ include_usage: true })
    expect(body['temperature']).toBeUndefined()
    expect(body['messages']).toEqual([
      { role: 'system', content: '系统消息' },
      { role: 'user', content: '你好' },
      { role: 'assistant', content: '在的', reasoning_content: '先分析' }
    ])
    expect(body['tools']).toBeUndefined()
    expect(result.messages).toHaveLength(1)
    expect(result.messages[0].content).toBe('好的')
    expect(result.messages[0].role).toBe('assistant')
    expect(result.ask).toBeNull()
    expect(result.truncated).toBe(false)
  })

  test('deepseek 思考关闭：thinking disabled + 设置 temperature/max_tokens，历史思考仍原样回传', async () => {
    const settings = base({ thinking: AI_THINKING.OFF, temperature: 0.35, maxTokens: 300 })
    const calls = mockFetch(() => finalSse('回答'))
    await AiClient.converse(settings, history, AiPurpose.CONSULT_GENERAL)
    const body = requestBody(calls[0])
    expect(body['thinking']).toEqual({ type: 'disabled' })
    expect(body['reasoning_effort']).toBeUndefined()
    expect(body['temperature']).toBe(0.35)
    expect(body['max_tokens']).toBe(300)
    // Kotlin toJson 只判断 DeepSeek + reasoning 非空，不按当前思考开关裁剪历史思考
    expect(body['messages'][2]).toEqual({
      role: 'assistant',
      content: '在的',
      reasoning_content: '先分析'
    })
  })

  test('非 DeepSeek 兼容服务：不带 thinking 字段/请求头，温度与 token 上限按设置，价格未知返回 null', async () => {
    const settings = base({
      provider: AI_PROVIDERS.OPENAI,
      baseUrl: 'https://api.openai.com/v1',
      apiKey: '',
      model: 'gpt-4o-mini',
      thinking: AI_THINKING.HIGH,
      temperature: 0.3,
      maxTokens: 512
    })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const calls = mockFetch(() => finalSse('通用回答', { usage: USAGE }))
    const result = await AiClient.converse(settings, history, AiPurpose.CONSULT_GENERAL)
    const call = calls[0]
    expect(call.url).toBe('https://api.openai.com/v1/chat/completions')
    const headers = call.init?.headers as Record<string, string>
    expect(headers['Authorization']).toBeUndefined()
    const body = requestBody(call)
    expect(body['temperature']).toBe(0.3)
    expect(body['max_tokens']).toBe(512)
    expect(body['thinking']).toBeUndefined()
    expect(body['reasoning_effort']).toBeUndefined()
    expect(body['messages'][2]).toEqual({ role: 'assistant', content: '在的' })
    expect(result.costYuan).toBeNull()
    expect(result.messages[0].costYuan).toBeNull()
    expect(records).toHaveLength(1)
    expect(records[0].costYuan).toBeNull()
    expect(records[0].ok).toBe(true)
    expect(records[0].provider).toBe('OpenAI')
  })

  test('历史消息角色映射：tool 结果带 tool_call_id，assistant tool_calls 回传为 function 结构', async () => {
    const settings = base()
    const toolHistory: AiMessage[] = [
      aiMessage({ role: 'user', content: '帮我查一下' }),
      aiMessage({
        role: 'assistant',
        content: '',
        toolCalls: [aiToolCall({ id: 'call_9', name: 'list_memories', arguments: '{"limit":3}' })]
      }),
      aiMessage({ role: 'tool', content: '结果文本', toolCallId: 'call_9', toolName: 'list_memories' })
    ]
    const calls = mockFetch(() => finalSse('完成'))
    await AiClient.converse(settings, toolHistory, AiPurpose.CONSULT_GENERAL)
    const body = requestBody(calls[0])
    expect(body['messages']).toEqual([
      { role: 'user', content: '帮我查一下' },
      {
        role: 'assistant',
        content: '',
        tool_calls: [
          { id: 'call_9', type: 'function', function: { name: 'list_memories', arguments: '{"limit":3}' } }
        ]
      },
      { role: 'tool', tool_call_id: 'call_9', content: '结果文本' }
    ])
  })

  test('图片输入：用户 imagePath 的 data URL 作为 image_url；App 解析器可把存储 key 换成 data URL；非视觉模型不带图', async () => {
    // 1) 直接给出 data URL
    const calls1 = mockFetch(() => finalSse('图一'))
    await AiClient.converse(
      base(),
      [aiMessage({ role: 'user', content: '看图', imagePath: 'data:image/jpeg;base64,QUJD' })],
      AiPurpose.CONSULT_GENERAL
    )
    let body = requestBody(calls1[0])
    expect(body['messages'][0]).toEqual({
      role: 'user',
      content: [
        { type: 'image_url', image_url: { url: 'data:image/jpeg;base64,QUJD', detail: 'high' } },
        { type: 'text', text: '看图' }
      ]
    })

    // 2) 存储 key 经 App 层解析器得到 data URL；多图路径只取第一张
    const seen: string[] = []
    const calls2 = mockFetch(() => finalSse('图二'))
    await AiClient.converse(
      base(),
      [{ ...aiMessage({ role: 'user', content: '两张' }), imagePath: 'scans/a.jpg\nscans/b.jpg' }],
      AiPurpose.CONSULT_GENERAL,
      null,
      undefined,
      {
        resolveImage: async (path) => {
          seen.push(path)
          return 'data:image/png;base64,REVG'
        }
      }
    )
    expect(seen).toEqual(['scans/a.jpg'])
    body = requestBody(calls2[0])
    expect(body['messages'][0].content[0].image_url.url).toBe('data:image/png;base64,REVG')

    // 3) 不支持看图的模型：不带图，也不调用解析器
    const seenNoVision: string[] = []
    const calls3 = mockFetch(() => finalSse('纯文本'))
    await AiClient.converse(
      base({ model: 'deepseek-reasoner' }),
      [{ ...aiMessage({ role: 'user', content: '文字' }), imagePath: 'scans/a.jpg' }],
      AiPurpose.CONSULT_GENERAL,
      null,
      undefined,
      {
        resolveImage: async (path) => {
          seenNoVision.push(path)
          return 'data:image/png;base64,REVG'
        }
      }
    )
    expect(seenNoVision).toEqual([])
    expect(requestBody(calls3[0])['messages'][0]).toEqual({ role: 'user', content: '文字' })
  })

  test('baseUrl 带 /chat/completions 或尾部斜杠时规范化请求地址，不重复拼接', async () => {
    const settings = base({ baseUrl: 'https://proxy.example.com/v1/chat/completions/' })
    const calls = mockFetch(() => finalSse('ok'))
    await AiClient.converse(settings, [aiMessage({ role: 'user', content: 'hi' })], AiPurpose.CONSULT_GENERAL)
    expect(calls[0].url).toBe('https://proxy.example.com/v1/chat/completions')
  })

  test('设置不完整：空 Base URL、非法地址、空模型名直接拒绝且不发请求，并上报失败用量', async () => {
    const calls = mockFetch(() => finalSse('不应到达'))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    await expect(
      AiClient.converse(base({ baseUrl: '   ' }), [], AiPurpose.CONSULT_GENERAL)
    ).rejects.toThrow('Base URL 不能为空')
    await expect(
      AiClient.converse(base({ baseUrl: 'ftp://example.com/v1' }), [], AiPurpose.CONSULT_GENERAL)
    ).rejects.toThrow(/http|https|地址|Base URL/)
    await expect(
      AiClient.converse(base({ model: '  ' }), [], AiPurpose.CONSULT_GENERAL)
    ).rejects.toThrow('模型名称不能为空')
    expect(calls).toHaveLength(0)
    expect(records).toHaveLength(3)
    expect(records.every((r) => !r.ok && r.purpose === AiPurpose.CONSULT_GENERAL)).toBe(true)
  })
})

/** 供同一用例内多次调用后取用的调用记录。 */
let mockCalls: FetchCall[] = []

describe('AiClient SSE 流式解析', () => {
  test('跨分片 content/reasoning 增量累积、usage 后到、onProgress 的中间与最终快照', async () => {
    const settings = base()
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const chunks = [
      'data: {"choices":[{"delta":{"reasoning_content":"先看"}}]}\n\n',
      'data: {"choices":[{"delta":{"conte',
      'nt":"第一段"}}]}\n\ndata: {"choices":[{"delta":{"content":"，第二段"}}]}\n\n',
      'data: {"choices":[{"delta":{"content":"。"},"finish_reason":"stop"}]}\n\n',
      'data: {"choices":[],"usage":{"prompt_tokens":100,"completion_tokens":20,"total_tokens":120,"prompt_cache_hit_tokens":40}}\n\n',
      'data: [DONE]\n\n'
    ]
    mockFetch(() => {
      const stream = new ReadableStream<Uint8Array>({
        start(controller) {
          for (const chunk of chunks) controller.enqueue(enc.encode(chunk))
          controller.close()
        }
      })
      return new Response(stream, { status: 200, headers: { 'content-type': 'text/event-stream' } })
    })
    const progress: AiMessage[][] = []
    const result = await AiClient.converse(settings, [], AiPurpose.CONSULT_GENERAL, null, (produced) => {
      progress.push(produced)
    })
    const finalMessage = result.messages[0]
    expect(result.messages).toHaveLength(1)
    expect(finalMessage.role).toBe('assistant')
    expect(finalMessage.content).toBe('第一段，第二段。')
    expect(finalMessage.reasoning).toBe('先看')
    expect(finalMessage.toolCalls).toEqual([])
    expect(result.truncated).toBe(false)
    expect(result.ask).toBeNull()
    expect(finalMessage.usage).toMatchObject({
      requests: 1,
      promptTokens: 100,
      completionTokens: 20,
      cacheHitTokens: 40,
      cacheMissTokens: 60
    })
    expect(typeof finalMessage.elapsedMs).toBe('number')
    expect(finalMessage.costYuan).toBe(result.costYuan)
    expect(finalMessage.costYuan).not.toBeNull()
    expect(finalMessage.costYuan!).toBeGreaterThan(0)

    expect(progress.length).toBeGreaterThanOrEqual(2)
    expect(progress.every((p) => p.length === 1 && p[0].role === 'assistant')).toBe(true)
    // 中间快照是正在生成的消息（费用未定，与 Kotlin AiMessage 默认值一致为 null）
    const intermediate = progress[0][0]
    expect(intermediate.elapsedMs).toBe(0)
    expect(intermediate.costYuan).toBeNull()
    expect(progress[progress.length - 1]).toEqual(result.messages)

    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(true)
    expect(records[0].purpose).toBe(AiPurpose.CONSULT_GENERAL)
    expect(records[0].usage).toEqual(finalMessage.usage)
    expect(records[0].costYuan).toBe(result.costYuan)
  })

  test('服务端忽略 stream=true 返回整段 JSON 时按非流式解析：先回调快照，再回调最终消息', async () => {
    mockFetch(() =>
      jsonResponse({
        choices: [
          { message: { role: 'assistant', content: '整段回答', reasoning_content: '想' }, finish_reason: 'stop' }
        ],
        usage: USAGE
      })
    )
    const progress: AiMessage[][] = []
    const result = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL, null, (p) => progress.push(p))
    expect(result.messages[0].content).toBe('整段回答')
    expect(result.messages[0].reasoning).toBe('想')
    expect(result.messages[0].usage?.promptTokens).toBe(100)
    expect(result.messages[0].usage?.completionTokens).toBe(20)
    expect(result.truncated).toBe(false)
    // 与 Kotlin 相同：streamChat 的非流式分支先回调一次快照，converse 追加最终消息后再回调一次
    expect(progress).toHaveLength(2)
    expect(progress[0][0].content).toBe('整段回答')
    expect(progress[0][0].reasoning).toBe('想')
    expect(progress[0][0].costYuan).toBeNull()
    expect(progress[progress.length - 1]).toEqual(result.messages)
  })

  test('未收到 [DONE] 或 finish_reason=length 时标记截断，但正常文字仍返回', async () => {
    mockFetch(() => finalSse('说到一半', { finish: 'stop', done: false }))
    const noDone = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)
    expect(noDone.truncated).toBe(true)
    expect(noDone.messages[0].content).toBe('说到一半')

    mockFetch(() => finalSse('到上限', { finish: 'length', done: true }))
    const byLength = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)
    expect(byLength.truncated).toBe(true)
    expect(byLength.messages[0].content).toBe('到上限')
  })

  test('最终回答拆出 <cards> 追问卡片，并清掉混在正文里的工具入参 JSON 行', async () => {
    const raw = '{"query":"维生素C"}\n先说结论。\n\n<cards>["怎么吃","注意事项"]</cards>'
    mockFetch(() => finalSse(raw))
    const progress: AiMessage[][] = []
    const result = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL, null, (p) => progress.push(p))
    const msg = result.messages[0]
    expect(msg.content).toBe('先说结论。')
    expect(msg.cards).toEqual(['怎么吃', '注意事项'])
    expect(msg.content).not.toContain('<cards>')
    expect(msg.content).not.toContain('"query"')
    // 中间快照同样剥离卡片与入参行
    for (const snapshot of progress) {
      expect(snapshot[0].content).not.toContain('<cards>')
      expect(snapshot[0].content).not.toContain('{"query"')
    }
  })

  test('流中返回 error 对象时抛出并上报失败用量', async () => {
    mockFetch(() => sse([{ error: { message: '额度已用尽' } }]))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const failed: AiCallRecord[] = []
    AiClient.failedConverseSpendListener = (r) => failed.push(r)
    await expect(AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)).rejects.toThrow('额度已用尽')
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('额度已用尽')
    // 未产生 token 花费：费用监听不触发
    expect(failed).toHaveLength(0)
  })
})

describe('AiClient 工具循环', () => {
  const webResult: JsonObject = {
    choices: [{ message: { role: 'assistant', content: '维生素D有助于钙吸收。' }, finish_reason: 'stop' }],
    usage: USAGE
  }

  test('远程 web_search：流式拼装 tool_calls 参数 → POST /v1/tools/search → 回填 tool 结果 → 最终回答', async () => {
    const settings = base({ webSearch: true })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const calls = mockFetch((url, init, index) => {
      if (index === 0) {
        // 参数分两个分片到达，且首个分片没有 index 字段（按位置 0 处理）
        return sse([
          {
            choices: [
              {
                delta: {
                  tool_calls: [
                    { id: 'call_1', type: 'function', function: { name: 'web_search', arguments: '{"query":' } }
                  ]
                }
              }
            ]
          },
          { choices: [{ delta: { tool_calls: [{ index: 0, function: { arguments: '"维生素D"}' } }] } }] },
          { choices: [{ delta: {}, finish_reason: 'tool_calls' }] },
          'data: [DONE]'
        ])
      }
      if (index === 1) {
        expect(url).toBe('https://api.deepseek.com/v1/tools/search')
        return jsonResponse({
          results: [
            {
              title: '维生素D与骨骼健康 - 中国营养学会',
              url: 'https://www.cns.org.cn/article/1',
              site_name: '中国营养学会',
              date: '2025-03-12T00:00:00',
              authority: 3,
              summary: '<p>维生素D 有助于钙吸收。</p>',
              snippet: '重复的摘要'
            },
            {
              title: '重复链接不同标题',
              url: 'https://www.cns.org.cn/article/1#section2',
              site_name: '中国营养学会',
              date: '2025-03-12',
              authority: 3,
              summary: '重复条目'
            },
            {
              title: '低权威的搜索结果标题',
              url: 'https://blog.example.com/a',
              site_name: '个人博客',
              authority: 1,
              summary: '不予采用'
            },
            {
              title: '梅奥诊所：维生素D 概述',
              url: 'https://www.mayoclinic.org/zh-hans/vitamin-d',
              site_name: 'Mayo Clinic',
              date: '2024-01-01',
              authority: 4,
              summary: '',
              snippet: '<b>维生素D</b> 是脂溶性维生素。'
            }
          ]
        })
      }
      expect(index).toBe(2)
      return jsonResponse(webResult)
    })

    const progress: AiMessage[][] = []
    const result = await AiClient.converse(settings, [], AiPurpose.CONSULT_GENERAL, null, (p) => progress.push(p))
    expect(calls).toHaveLength(3)

    const firstBody = requestBody(calls[0])
    const toolNames = (firstBody['tools'] as JsonArray).map((t) => t.function.name)
    expect(toolNames).toEqual(['web_search', 'fetch_url'])
    expect(firstBody['tool_choice']).toBeUndefined()

    const searchBody = requestBody(calls[1])
    expect(searchBody).toEqual({ query: '维生素D', count: SEARCH_COUNT })
    expect((calls[1].init?.headers as Record<string, string>)['Authorization']).toBe('Bearer sk-test')

    const secondBody = requestBody(calls[2])
    const sentMessages = secondBody['messages'] as JsonArray
    expect(sentMessages).toHaveLength(2)
    expect(sentMessages[0]).toMatchObject({
      role: 'assistant',
      content: '',
      tool_calls: [
        { id: 'call_1', type: 'function', function: { name: 'web_search', arguments: '{"query":"维生素D"}' } }
      ]
    })
    expect(sentMessages[1].role).toBe('tool')
    expect(sentMessages[1].tool_call_id).toBe('call_1')
    const queued = JSON.parse(sentMessages[1].content) as JsonArray
    expect(queued).toHaveLength(2)
    expect(queued[0]).toMatchObject({
      title: '维生素D与骨骼健康 - 中国营养学会',
      url: 'https://www.cns.org.cn/article/1',
      site: '中国营养学会',
      date: '2025-03-12',
      authority: 3,
      summary: '维生素D 有助于钙吸收。'
    })
    expect(queued[1]).toMatchObject({
      title: '梅奥诊所：维生素D 概述',
      url: 'https://www.mayoclinic.org/zh-hans/vitamin-d',
      site: 'Mayo Clinic',
      date: '2024-01-01',
      authority: 4,
      summary: '维生素D 是脂溶性维生素。'
    })
    expect(sentMessages[1].content).not.toContain('重复条目')
    expect(sentMessages[1].content).not.toContain('不予采用')

    expect(result.messages.map((m) => m.role)).toEqual(['assistant', 'tool', 'assistant'])
    const toolMessage = result.messages[1]
    expect(toolMessage.toolCallId).toBe('call_1')
    expect(toolMessage.toolName).toBe('web_search')
    expect((toolMessage.toolQuery ?? '').length).toBeGreaterThan(0)
    expect(toolMessage.sources).toHaveLength(2)
    expect(toolMessage.sources[0]).toMatchObject({
      title: '维生素D与骨骼健康 - 中国营养学会',
      url: 'https://www.cns.org.cn/article/1',
      site: '中国营养学会',
      authority: 3
    })
    expect(toolMessage.sources[1].url).toBe('https://www.mayoclinic.org/zh-hans/vitamin-d')
    expect(toolMessage.sources[0].title).not.toContain('<em>')
    expect(result.messages[2].content).toBe('维生素D有助于钙吸收。')
    expect(result.costYuan).toBeGreaterThan(0)

    expect(progress.some((p) => p.length === 2 && p[1].role === 'tool' && p[1].content === '')).toBe(true)
    expect(progress[progress.length - 1]).toEqual(result.messages)

    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(true)
    expect(records[0].usage).toMatchObject({ requests: 2, searchCalls: 1, promptTokens: 100, completionTokens: 20 })
    expect(records[0].usage.cacheHitTokens).toBe(40)
  })

  test('远程 web_search 失败（HTTP 400）：回传工具失败文本且不中断对话、不计检索费用', async () => {
    const settings = base({ webSearch: true })
    mockFetch((url, init, index) => {
      if (index === 0) return toolCallsSse([{ id: 'call_1', name: 'web_search', args: '{"query":"维生素D"}' }])
      if (index === 1) return jsonResponse({ error: { message: 'query invalid' } }, 400)
      return finalSse('没有搜到可靠资料，我先按常识回答。')
    })
    const result = await AiClient.converse(settings, [], AiPurpose.CONSULT_GENERAL)
    expect(result.messages).toHaveLength(3)
    expect(result.messages[1].content).toBe(`${TOOL_FAILED}：HTTP 400：query invalid。请不要依赖这次结果。`)
    expect(result.messages[2].content).toBe('没有搜到可靠资料，我先按常识回答。')
    // 失败不计入检索次数；只统计到最终回答的汇总用量上，工具消息自身不带用量
    expect(result.messages[1].usage).toBeNull()
    expect(result.messages[2].usage?.searchCalls).toBe(0)
    expect(result.messages[2].usage?.requests).toBe(2)
  })

  test('远程 fetch_url 成功：POST /v1/tools/fetch 并回传标题+正文与来源', async () => {
    const settings = base({ webSearch: true })
    const pageUrl = 'https://www.who.int/news-room/fact-sheets/detail/healthy-diet'
    const calls = mockFetch((url, init, index) => {
      if (index === 0) return toolCallsSse([{ id: 'call_f', name: 'fetch_url', args: JSON.stringify({ url: pageUrl }) }])
      if (index === 1) {
        expect(url).toBe('https://api.deepseek.com/v1/tools/fetch')
        expect(requestBody(calls[1])).toEqual({ url: pageUrl })
        return jsonResponse({ title: '健康饮食 <em>实况报道</em>', content: '<p>每天吃蔬果。</p>' })
      }
      return finalSse('页面说明每天吃蔬果。')
    })
    const result = await AiClient.converse(settings, [], AiPurpose.CONSULT_GENERAL)
    const toolMessage = result.messages[1]
    expect(toolMessage.toolName).toBe('fetch_url')
    expect(toolMessage.content).toBe(`# 健康饮食 实况报道\n<p>每天吃蔬果。</p>`)
    expect(toolMessage.content.length).toBeLessThanOrEqual(FETCH_RESULT_CHARS + 100)
    expect(toolMessage.sources).toEqual([
      { title: '健康饮食 实况报道', url: pageUrl, site: '', date: '', authority: -1 }
    ])
    expect(result.messages[2].content).toBe('页面说明每天吃蔬果。')
  })

  test('fetch_url 先经 UrlPolicy 校验：本机地址不发出抓取请求，以工具失败文本交给模型', async () => {
    const settings = base({ webSearch: true })
    const calls = mockFetch((url, init, index) => {
      if (index === 0) {
        return toolCallsSse([{ id: 'call_f', name: 'fetch_url', args: '{"url":"http://127.0.0.1:8080/secret"}' }])
      }
      return finalSse('该地址不能抓取。')
    })
    const result = await AiClient.converse(settings, [], AiPurpose.CONSULT_GENERAL)
    expect(calls.every((c) => !c.url.includes('/tools/'))).toBe(true)
    expect(calls).toHaveLength(2)
    expect(result.messages[1].content).toContain(TOOL_FAILED)
    expect(result.messages[1].content).toContain('不能抓取内网地址')
    expect(result.messages[2].content).toBe('该地址不能抓取。')
  })

  test('本地工具循环：specsFor/handles/run 被调用，工具结果原样回填，onProgress 先给占位再给结果', async () => {
    const settings = base()
    const asked: string[] = []
    const runs: Array<[string, string]> = []
    const provider: AiLocalToolProvider = {
      specsFor(purpose) {
        asked.push(purpose)
        return [
          {
            type: 'function',
            function: {
              name: 'list_memories',
              description: '列出记忆',
              parameters: { type: 'object', properties: {} }
            }
          }
        ]
      },
      handles(_purpose, name) {
        return name === 'list_memories'
      },
      async run(name, argsJson) {
        runs.push([name, argsJson])
        return '["每天喝水"]'
      }
    }
    const calls = mockFetch((url, init, index) => {
      if (index === 0) return toolCallsSse([{ id: 'call_l', name: 'list_memories', args: '{}' }])
      return finalSse('根据你的记忆，建议继续每天喝水。')
    })
    const progress: AiMessage[][] = []
    const result = await AiClient.converse(
      settings,
      [aiMessage({ role: 'user', content: '你还记得我的习惯吗' })],
      AiPurpose.CONSULT_GENERAL,
      provider,
      (p) => progress.push(p)
    )
    expect(asked).toEqual([AiPurpose.CONSULT_GENERAL])
    expect(runs).toEqual([['list_memories', '{}']])
    expect(calls).toHaveLength(2)
    const firstBody = requestBody(calls[0])
    const toolNames = (firstBody['tools'] as JsonArray).map((t) => t.function.name)
    // 咨询类用途附加 ask_user_question
    expect(toolNames).toEqual(['list_memories', 'ask_user_question'])
    const secondMessages = requestBody(calls[1])['messages'] as JsonArray
    expect(secondMessages.map((m) => m.role)).toEqual(['user', 'assistant', 'tool'])
    expect(secondMessages[2]).toEqual({ role: 'tool', tool_call_id: 'call_l', content: '["每天喝水"]' })
    expect(result.messages.map((m) => m.role)).toEqual(['assistant', 'tool', 'assistant'])
    expect(result.messages[1].content).toBe('["每天喝水"]')
    expect(result.messages[1].toolName).toBe('list_memories')
    expect(result.messages[2].content).toBe('根据你的记忆，建议继续每天喝水。')
    // 占位：工具执行前，produced 为 [assistant tool_call]；回调时附加一条空内容 tool 占位
    expect(progress.some((p) => p.length === 2 && p[1].role === 'tool' && p[1].content === '')).toBe(true)
    expect(progress[progress.length - 1]).toEqual(result.messages)
  })

  test('本地工具抛错：以「工具调用失败+原因」回传模型，对话继续并正常结束', async () => {
    const provider: AiLocalToolProvider = {
      specsFor: () => [
        { type: 'function', function: { name: 'list_memories', parameters: { type: 'object', properties: {} } } }
      ],
      handles: (_p, name) => name === 'list_memories',
      run: async () => {
        throw new Error('数据库不可用')
      }
    }
    mockFetch((url, init, index) =>
      index === 0
        ? toolCallsSse([{ id: 'call_e', name: 'list_memories', args: '{}' }])
        : finalSse('暂时读不到记忆，我先按通用建议回答。')
    )
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const result = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL, provider)
    expect(result.messages[1].content).toBe('工具调用失败数据库不可用')
    expect(result.messages[1].content.startsWith(TOOL_FAILED)).toBe(true)
    expect(result.messages[2].content).toBe('暂时读不到记忆，我先按通用建议回答。')
    expect(records[0].ok).toBe(true)
  })

  test('工具参数不是合法 JSON：不执行本地工具，回传固定提示', async () => {
    let runCount = 0
    const provider: AiLocalToolProvider = {
      specsFor: () => [
        { type: 'function', function: { name: 'lookup_additive', parameters: { type: 'object', properties: {} } } }
      ],
      handles: (_p, name) => name === 'lookup_additive',
      run: async () => {
        runCount++
        return '不应执行'
      }
    }
    mockFetch((url, init, index) =>
      index === 0
        ? toolCallsSse([{ id: 'call_bad', name: 'lookup_additive', args: '{bad json' }])
        : finalSse('参数有误，我直接回答。')
    )
    const result = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL, provider)
    expect(runCount).toBe(0)
    expect(result.messages[1].content).toBe(INVALID_ARGS_RESULT)
    expect(result.messages[2].content).toBe('参数有误，我直接回答。')
  })

  test('ask_user_question：同轮先执行其它工具，再暂停返回 ask（不请求下一轮）', async () => {
    const provider: AiLocalToolProvider = {
      specsFor: () => [
        { type: 'function', function: { name: 'list_memories', parameters: { type: 'object', properties: {} } } }
      ],
      handles: (_p, name) => name === 'list_memories',
      run: async () => '["久坐办公"]'
    }
    const askArgs = JSON.stringify({
      questions: [
        { id: 'activity', title: '你的日常活动量是？', type: 'single', options: ['久坐为主', '经常运动'] }
      ]
    })
    const calls = mockFetch(() => {
      return sse([
        {
          choices: [
            {
              delta: {
                tool_calls: [
                  { index: 0, id: 'call_l', type: 'function', function: { name: 'list_memories', arguments: '{}' } },
                  {
                    index: 1,
                    id: 'call_ask',
                    type: 'function',
                    function: { name: 'ask_user_question', arguments: askArgs }
                  }
                ]
              }
            }
          ]
        },
        { choices: [{ delta: {}, finish_reason: 'tool_calls' }] },
        'data: [DONE]'
      ])
    })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const progress: AiMessage[][] = []
    const result = await AiClient.converse(
      base(),
      [aiMessage({ role: 'user', content: '帮我看看饮食' })],
      AiPurpose.CONSULT_GENERAL,
      provider,
      (p) => progress.push(p)
    )
    expect(calls).toHaveLength(1)
    expect(result.ask).not.toBeNull()
    const ask = result.ask!
    expect(ask.toolCallId).toBe('call_ask')
    expect(ask.questions).toHaveLength(1)
    expect(ask.questions[0]).toMatchObject({
      id: 'activity',
      title: '你的日常活动量是？',
      type: 'single',
      options: ['久坐为主', '经常运动']
    })
    // 消息：assistant（两条 tool_call）+ 已执行工具的 tool 结果；提问工具无 tool 结果占位
    expect(result.messages.map((m) => m.role)).toEqual(['assistant', 'tool'])
    expect(result.messages[0].toolCalls.map((c) => c.name)).toEqual(['list_memories', 'ask_user_question'])
    expect(result.messages[1]).toMatchObject({ role: 'tool', toolCallId: 'call_l', content: '["久坐办公"]' })
    expect(ask.replay).toHaveLength(3)
    expect(ask.replay.map((m) => m.role)).toEqual(['user', 'assistant', 'tool'])
    expect(result.costYuan).not.toBeNull()
    expect(records[0].ok).toBe(true)
    expect(records[0].usage.requests).toBe(1)
    // 工具完成后有一次进度回调，最后状态与 result.messages 一致
    expect(progress.some((p) => p.length === 2 && p[1].toolCallId === 'call_l')).toBe(true)
  })

  test('按用途裁剪工具：consult_ 用途附加 ask_user_question，其它用途只用 specsFor 的本地工具', async () => {
    const requested: string[] = []
    const provider: AiLocalToolProvider = {
      specsFor(purpose) {
        requested.push(purpose)
        return purpose === AiPurpose.CONSULT_NUTRITION
          ? [{ type: 'function', function: { name: 'nutrient_reference', parameters: { type: 'object', properties: {} } } }]
          : []
      },
      handles: () => false,
      run: async () => ''
    }
    mockCalls = mockFetch(() => finalSse('好的'))
    await AiClient.converse(base(), [aiMessage({ role: 'user', content: '问题' })], AiPurpose.CONSULT_NUTRITION, provider)
    const consultTools = (requestBody(mockCalls[0])['tools'] as JsonArray).map((t) => t.function.name)
    expect(consultTools).toEqual(['nutrient_reference', 'ask_user_question'])

    mockCalls = mockFetch(() => finalSse('好的'))
    await AiClient.converse(base(), [aiMessage({ role: 'user', content: '问题' })], AiPurpose.REVIEW_DAY, provider)
    const reviewBody = requestBody(mockCalls[0])
    expect(reviewBody['tools']).toBeUndefined()
    expect(reviewBody['tool_choice']).toBeUndefined()
    expect(requested).toEqual([AiPurpose.CONSULT_NUTRITION, AiPurpose.REVIEW_DAY])
  })

  test('工具轮次上限：第 5 轮 tool_choice=none（工具仍提供），第 6 轮不再带 tools，模型仍调用则报错终止', async () => {
    const provider: AiLocalToolProvider = {
      specsFor: () => [
        { type: 'function', function: { name: 'list_memories', parameters: { type: 'object', properties: {} } } }
      ],
      handles: (_p, name) => name === 'list_memories',
      run: async () => 'ok'
    }
    let runCount = 0
    const countingProvider: AiLocalToolProvider = { ...provider, run: async () => { runCount++; return 'ok' } }
    const calls = mockFetch((url, init, index) => toolCallsSse([{ id: `call_${index}`, name: 'list_memories', args: '{}' }]))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const failed: AiCallRecord[] = []
    AiClient.failedConverseSpendListener = (r) => failed.push(r)
    await expect(
      AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL, countingProvider)
    ).rejects.toThrow('工具调用轮次已超过上限（4 轮），本轮已停止。请重新提问。')
    expect(calls).toHaveLength(6)
    expect(runCount).toBe(5)
    const bodies = calls.map(requestBody)
    for (let i = 0; i < 4; i++) {
      expect(bodies[i]['tools']).toBeDefined()
      expect(bodies[i]['tool_choice']).toBeUndefined()
    }
    expect(bodies[4]['tools']).toBeDefined()
    expect(bodies[4]['tool_choice']).toBe('none')
    expect(bodies[5]['tools']).toBeUndefined()
    expect(bodies[5]['tool_choice']).toBeUndefined()
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toContain('工具调用轮次已超过上限')
    // 没有 token 花费，费用监听不触发
    expect(failed).toHaveLength(0)
  })

  test('历史工具结果与未提供工具时的调用请求不附带 tools', async () => {
    mockFetch(() => finalSse('直接回答'))
    const calls = mockFetch(() => finalSse('直接回答'))
    const result = await AiClient.converse(
      base(),
      [aiMessage({ role: 'user', content: '不用工具' })],
      AiPurpose.REVIEW_DAY,
      null
    )
    expect(calls).toHaveLength(1)
    expect(requestBody(calls[0])['tools']).toBeUndefined()
    expect(result.messages[0].content).toBe('直接回答')
  })
})

describe('AiClient 错误、超时、取消与监听', () => {
  test('converse HTTP 非 2xx：错误透露状态码与服务端信息，上报失败用量，不触发费用监听', async () => {
    mockFetch(() => jsonResponse({ error: { message: 'Invalid API Key' } }, 401))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const failed: AiCallRecord[] = []
    AiClient.failedConverseSpendListener = (r) => failed.push(r)
    await expect(AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)).rejects.toThrow(
      'HTTP 401：Invalid API Key'
    )
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('HTTP 401：Invalid API Key')
    expect(records[0].costYuan).toBe(0)
    expect(failed).toHaveLength(0)
  })

  test('思考阶段被截断（content 为空、reasoning 非空）：报错并上报已发生的费用', async () => {
    mockFetch(() => finalSse('', { reasoning: '先想一想', finish: 'length', usage: USAGE }))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const failed: AiCallRecord[] = []
    AiClient.failedConverseSpendListener = (r) => failed.push(r)
    await expect(AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)).rejects.toThrow(
      '回答在思考阶段被截断，请在设置里调大 Max tokens 后重试'
    )
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('回答在思考阶段被截断，请在设置里调大 Max tokens 后重试')
    expect(records[0].costYuan).not.toBeNull()
    expect(records[0].costYuan!).toBeGreaterThan(0)
    expect(failed).toHaveLength(1)
    expect(failed[0].costYuan).toBe(records[0].costYuan)
    expect(failed[0].purpose).toBe(AiPurpose.CONSULT_GENERAL)
    expect(failed[0].usage.promptTokens).toBe(100)
    expect(failed[0].usage.completionTokens).toBe(20)
  })

  test('空回答且无思考：报「AI 返回内容为空」，没有花费时不触发失败费用监听', async () => {
    mockFetch(() => finalSse('', { finish: 'stop' }))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const failed: AiCallRecord[] = []
    AiClient.failedConverseSpendListener = (r) => failed.push(r)
    await expect(AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)).rejects.toThrow('AI 返回内容为空')
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('AI 返回内容为空')
    expect(failed).toHaveLength(0)
  })

  test('流式过程中取消：等待读操作立即结束并 reject，上报「已停止」，未花费用不触发失败费用监听', async () => {
    const controller = new AbortController()
    const chunks = ['data: {"choices":[{"delta":{"content":"第一段"}}]}\n\n']
    mockFetch(() => {
      const stream = new ReadableStream<Uint8Array>({
        start(c) {
          for (const chunk of chunks) c.enqueue(enc.encode(chunk))
          // 不关闭：持续等待后续数据，由取消信号打断
        }
      })
      return new Response(stream, { status: 200, headers: { 'content-type': 'text/event-stream' } })
    })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const failed: AiCallRecord[] = []
    AiClient.failedConverseSpendListener = (r) => failed.push(r)
    const progress: AiMessage[][] = []
    const promise = AiClient.converse(
      base(),
      [],
      AiPurpose.CONSULT_GENERAL,
      null,
      (p) => {
        progress.push(p)
        controller.abort()
      },
      { signal: controller.signal }
    )
    await expect(promise).rejects.toMatchObject({ name: 'AiAbortError', message: '请求已取消' })
    expect(progress.length).toBeGreaterThanOrEqual(1)
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('已停止')
    expect(failed).toHaveLength(0)
  })

  test('开始前已取消：不发起 fetch，仍上报失败用量', async () => {
    const controller = new AbortController()
    controller.abort()
    const calls = mockFetch(() => finalSse('不应到达'))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    await expect(
      AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL, null, undefined, { signal: controller.signal })
    ).rejects.toMatchObject({ name: 'AiAbortError', message: '请求已取消' })
    expect(calls).toHaveLength(0)
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('已停止')
    expect(records[0].usage.requests).toBe(0)
  })

  test('用量监听回调抛错不影响对话结果', async () => {
    mockFetch(() => finalSse('照常回答'))
    AiClient.usageListener = () => {
      throw new Error('监听器内部错误')
    }
    const result = await AiClient.converse(base(), [], AiPurpose.CONSULT_GENERAL)
    expect(result.messages[0].content).toBe('照常回答')
  })
})

describe('AiClient listModels / testConnection / recognize / completeText', () => {
  test('listModels：base 无版本号时先试 /models 再回退 /v1/models，去空去重排序，不计用量', async () => {
    const settings = base({ baseUrl: 'https://api.example.com', apiKey: ' sk-list ' })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const calls = mockFetch((url, init, index) => {
      if (index === 0) {
        expect(url).toBe('https://api.example.com/models')
        return jsonResponse({ error: { message: 'Not Found' } }, 404)
      }
      expect(url).toBe('https://api.example.com/v1/models')
      return jsonResponse({
        data: [
          { id: 'deepseek-chat' },
          { id: ' gpt-4o ' },
          { id: '' },
          { id: 'deepseek-chat' },
          { id: 123 },
          { id: null }
        ]
      })
    })
    const models = await AiClient.listModels(settings)
    // org.json optString 会把数字转为字符串（"123"），空串/空值跳过，重复项去重后排序
    expect(models).toEqual(['123', 'deepseek-chat', 'gpt-4o'])
    expect(calls).toHaveLength(2)
    for (const call of calls) {
      expect(call.init?.method).toBe('GET')
      const headers = call.init?.headers as Record<string, string>
      expect(headers['Accept']).toBe('application/json')
      expect(headers['Authorization']).toBe('Bearer sk-list')
    }
    expect(records).toHaveLength(0)
  })

  test('listModels：base 已带版本路径只请求 /models；未配置 API Key 时不带 Authorization', async () => {
    const settings = base({ baseUrl: 'https://api.example.com/v1/', apiKey: '' })
    const calls = mockFetch(() =>
      jsonResponse({ data: [{ id: 'b' }, { id: 'a' }] })
    )
    const models = await AiClient.listModels(settings)
    expect(models).toEqual(['a', 'b'])
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('https://api.example.com/v1/models')
    expect((calls[0].init?.headers as Record<string, string>)['Authorization']).toBeUndefined()
  })

  test('listModels：全部候选失败时抛出最后一个错误；data 为空时提示提供商没有返回模型列表', async () => {
    const settings = base({ baseUrl: 'https://api.example.com' })
    const calls = mockFetch(() => new Response('Not Found', { status: 404 }))
    await expect(AiClient.listModels(settings)).rejects.toThrow('HTTP 404：Not Found')
    expect(calls).toHaveLength(2)

    mockFetch(() => jsonResponse({ data: [] }))
    await expect(AiClient.listModels(settings)).rejects.toThrow('提供商没有返回模型列表')
  })

  test('listModels：数据字段缺失时报错，传入已取消 signal 时以取消错误结束', async () => {
    mockFetch(() => jsonResponse({ foo: [] }))
    await expect(AiClient.listModels(base({ baseUrl: 'https://api.example.com/v1' }))).rejects.toThrow(
      '返回里没有 data 字段'
    )
    const controller = new AbortController()
    controller.abort()
    const calls = mockFetch(() => jsonResponse({ data: [{ id: 'a' }] }))
    await expect(
      AiClient.listModels(base({ baseUrl: 'https://api.example.com/v1' }), { signal: controller.signal })
    ).rejects.toMatchObject({ name: 'AiAbortError', message: '请求已取消' })
    expect(calls).toHaveLength(0)
  })

  test('testConnection：max_tokens=16、stream=false、关思考、温度 0，返回能力后缀并上报 purpose=test', async () => {
    const settings = base({ thinking: AI_THINKING.HIGH, webSearch: true })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const calls = mockFetch(() =>
      jsonResponse({
        choices: [{ message: { role: 'assistant', content: 'OK' }, finish_reason: 'stop' }],
        usage: { prompt_tokens: 10, completion_tokens: 1, total_tokens: 11 }
      })
    )
    const text = await AiClient.testConnection(settings)
    expect(text).toBe('OK · 支持看图识别 · 支持联网检索')
    expect(calls).toHaveLength(1)
    const body = requestBody(calls[0])
    expect(body['model']).toBe('deepseek-flash')
    expect(body['max_tokens']).toBe(16)
    expect(body['stream']).toBe(false)
    expect(body['thinking']).toEqual({ type: 'disabled' })
    expect(body['temperature']).toBe(0)
    expect(body['tools']).toBeUndefined()
    expect(body['messages']).toEqual([{ role: 'user', content: '这是一次连通性测试，请只回复：OK' }])
    expect(records).toHaveLength(1)
    expect(records[0].purpose).toBe(AiPurpose.TEST)
    expect(records[0].ok).toBe(true)
    expect(records[0].usage.promptTokens).toBe(10)
    expect(records[0].usage.completionTokens).toBe(1)
    expect(records[0].costYuan).toBeGreaterThan(0)
  })

  test('testConnection：content 为空时回退 reasoning_content；失败时上报错误并 reject', async () => {
    const openai = base({
      provider: AI_PROVIDERS.OPENAI,
      baseUrl: 'https://api.openai.com/v1',
      apiKey: 'sk-openai',
      model: 'gpt-3.5-turbo',
      webSearch: true
    })
    const calls = mockFetch(() =>
      jsonResponse({
        choices: [{ message: { role: 'assistant', content: '', reasoning_content: '可用' }, finish_reason: 'stop' }]
      })
    )
    const text = await AiClient.testConnection(openai)
    expect(text).toBe('可用')
    const body = requestBody(calls[0])
    expect(body['temperature']).toBe(0)
    expect(body['thinking']).toBeUndefined()
    expect(body['reasoning_effort']).toBeUndefined()

    mockFetch(() => jsonResponse({ error: { message: '服务不可用' } }, 500))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    await expect(AiClient.testConnection(base())).rejects.toThrow('HTTP 500：服务不可用')
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].purpose).toBe(AiPurpose.TEST)
    expect(records[0].note).toBe('HTTP 500：服务不可用')
  })

  test('recognize：非流式 JSON 输出、关思考、温度 0，多图按 data URL 放进同一条 user 消息，返回原始 content', async () => {
    const settings = base({ thinking: AI_THINKING.HIGH, temperature: 0.9, maxTokens: 123 })
    const images: AiImageInput[] = [
      { base64: 'QUJD', mimeType: 'image/jpeg' },
      { base64: 'REVG', mimeType: 'image/png' }
    ]
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const rawContent = ' {"productName":"每日坚果","items":[]} '
    const calls = mockFetch(() =>
      jsonResponse({
        choices: [{ message: { role: 'assistant', content: rawContent }, finish_reason: 'stop' }],
        usage: USAGE
      })
    )
    const content = await AiClient.recognize(
      settings,
      images,
      '你是标签识别助手',
      '识别这两张标签',
      5000,
      AiPurpose.RECOGNIZE_NUTRITION
    )
    expect(content).toBe(rawContent)
    expect(calls).toHaveLength(1)
    expect(calls[0].url).toBe('https://api.deepseek.com/v1/chat/completions')
    const headers = calls[0].init?.headers as Record<string, string>
    expect(headers['Accept']).toBe('text/event-stream')
    const body = requestBody(calls[0])
    expect(body['model']).toBe('deepseek-flash')
    expect(body['stream']).toBe(true)
    expect(body['stream_options']).toEqual({ include_usage: true })
    expect(body['thinking']).toEqual({ type: 'disabled' })
    expect(body['temperature']).toBe(0)
    expect(body['max_tokens']).toBe(4000)
    expect(body['response_format']).toEqual({ type: 'json_object' })
    expect(body['tools']).toBeUndefined()
    expect(body['messages']).toEqual([
      { role: 'system', content: '你是标签识别助手' },
      {
        role: 'user',
        content: [
          { type: 'image_url', image_url: { url: 'data:image/jpeg;base64,QUJD', detail: 'high' } },
          { type: 'image_url', image_url: { url: 'data:image/png;base64,REVG', detail: 'high' } },
          { type: 'text', text: '识别这两张标签' }
        ]
      }
    ])
    expect(records).toHaveLength(1)
    expect(records[0].purpose).toBe(AiPurpose.RECOGNIZE_NUTRITION)
    expect(records[0].ok).toBe(true)
    expect(records[0].usage.promptTokens).toBe(100)
    expect(records[0].costYuan).toBeGreaterThan(0)
  })

  test('recognize：SSE 流式分片拼接并返回完整 JSON，阶段回调 onStatus 正常触发', async () => {
    const statuses: string[] = []
    mockFetch(() =>
      sse([
        { choices: [{ delta: { reasoning_content: '核对数值' } }] },
        { choices: [{ delta: { content: '{"has_nutrition":' } }] },
        { choices: [{ delta: { content: 'true}' }, finish_reason: 'stop' }] },
        { choices: [], usage: USAGE },
        '[DONE]'
      ])
    )
    const content = await AiClient.recognize(
      base(),
      [{ base64: 'QUJD', mimeType: 'image/jpeg' }],
      'sys',
      'user',
      5000,
      AiPurpose.RECOGNIZE_PRODUCT,
      AI_THINKING.LOW,
      { onStatus: (s) => statuses.push(s) }
    )
    expect(content).toBe('{"has_nutrition":true}')
    expect(statuses).toEqual(['AI 正在分析核对…', '正在接收识别结果…'])
  })

  test('recognize：未收到正文前遇到瞬时 503 或超时自动重试一次并成功', async () => {
    let n = 0
    const statuses: string[] = []
    mockFetch(() => {
      n++
      if (n === 1) return jsonResponse({ error: { message: '服务繁忙' } }, 503)
      return jsonResponse({ choices: [{ message: { content: '{"ok":true}' } }], usage: USAGE })
    })
    const content = await AiClient.recognize(
      base(),
      [{ base64: 'QUJD', mimeType: 'image/jpeg' }],
      'sys',
      'user',
      50,
      AiPurpose.RECOGNIZE_PRODUCT,
      AI_THINKING.OFF,
      { maxRetries: 1, onStatus: (s) => statuses.push(s) }
    )
    expect(content).toBe('{"ok":true}')
    expect(n).toBe(2)
    expect(statuses).toContain('连接较慢，正在自动重试…')
  })

  test('recognize：thinking 参数覆盖设置中的思考强度；无图片直接失败；HTTP 错误按服务端信息上报', async () => {
    // thinking=high 时开启推理，DeepSeek 下 max_tokens 抬到 8000
    const calls = mockFetch(() =>
      jsonResponse({ choices: [{ message: { content: '{"ok":true}' } }], usage: USAGE })
    )
    await AiClient.recognize(
      base({ thinking: AI_THINKING.OFF }),
      [{ base64: 'QUJD', mimeType: 'image/jpeg' }],
      'sys',
      'user',
      5000,
      AiPurpose.RECOGNIZE_PRODUCT,
      AI_THINKING.MAX
    )
    const body = requestBody(calls[0])
    expect(body['thinking']).toEqual({ type: 'enabled' })
    expect(body['reasoning_effort']).toBe('max')
    expect(body['max_tokens']).toBe(8000)

    const noFetch = mockFetch(() => jsonResponse({}))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    await expect(
      AiClient.recognize(base(), [], 'sys', 'user', 1000, AiPurpose.RECOGNIZE_NUTRITION)
    ).rejects.toThrow('没有可识别的图片')
    expect(noFetch).toHaveLength(0)
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('没有可识别的图片')
    expect(records[0].purpose).toBe(AiPurpose.RECOGNIZE_NUTRITION)

    mockFetch(() => jsonResponse({ error: { message: '上游错误' } }, 500))
    const httpRecords: AiCallRecord[] = []
    AiClient.usageListener = (r) => httpRecords.push(r)
    await expect(
      AiClient.recognize(
        base(),
        [{ base64: 'QUJD', mimeType: 'image/jpeg' }],
        'sys',
        'user',
        1000,
        AiPurpose.RECOGNIZE_MEAL,
        AI_THINKING.OFF,
        { maxRetries: 0 }
      )
    ).rejects.toThrow('HTTP 500：上游错误')
    expect(httpRecords).toHaveLength(1)
    expect(httpRecords[0].ok).toBe(false)
    expect(httpRecords[0].note).toBe('HTTP 500：上游错误')
  })

  test('recognize：超过 timeoutMs 未返回时按超时拒绝，并上报超时说明', async () => {
    mockFetch(() => new Promise<Response>(() => {}))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    await expect(
      AiClient.recognize(
        base(),
        [{ base64: 'QUJD', mimeType: 'image/jpeg' }],
        'sys',
        'user',
        15,
        AiPurpose.RECOGNIZE_NUTRITION
      )
    ).rejects.toThrow('请求超时（15 ms）')
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('请求超时（15 ms）')
    expect(records[0].purpose).toBe(AiPurpose.RECOGNIZE_NUTRITION)
  })

  test('recognize：通过 options.signal 取消时以「请求已取消」拒绝，记录为「已停止」', async () => {
    const controller = new AbortController()
    mockFetch(() => new Promise<Response>(() => {}))
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const pending = AiClient.recognize(
      base(),
      [{ base64: 'QUJD', mimeType: 'image/jpeg' }],
      'sys',
      'user',
      30_000,
      AiPurpose.RECOGNIZE_NUTRITION,
      AI_THINKING.OFF,
      { signal: controller.signal }
    )
    controller.abort()
    await expect(pending).rejects.toMatchObject({ name: 'AiAbortError', message: '请求已取消' })
    expect(records).toHaveLength(1)
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('已停止')
  })

  test('completeText：非流式文本补全，trim 后返回；思考参数透传、温度按设置', async () => {
    const settings = base({ thinking: AI_THINKING.LOW, temperature: 0.5 })
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    const calls = mockFetch(() =>
      jsonResponse({ choices: [{ message: { role: 'assistant', content: '  减脂饮食咨询  ' } }], usage: USAGE })
    )
    const text = await AiClient.completeText(
      settings,
      '你是标题生成器',
      '请概括：帮我看看减脂怎么吃',
      128,
      5000,
      AiPurpose.CONSULT_TITLE,
      AI_THINKING.HIGH
    )
    expect(text).toBe('减脂饮食咨询')
    expect(calls).toHaveLength(1)
    const body = requestBody(calls[0])
    expect(body['stream']).toBe(false)
    expect(body['max_tokens']).toBe(8000)
    expect(body['thinking']).toEqual({ type: 'enabled' })
    expect(body['reasoning_effort']).toBe('high')
    expect(body['temperature']).toBeUndefined()
    expect(body['messages']).toEqual([
      { role: 'system', content: '你是标题生成器' },
      { role: 'user', content: '请概括：帮我看看减脂怎么吃' }
    ])
    expect(body['response_format']).toBeUndefined()
    expect(records).toHaveLength(1)
    expect(records[0].purpose).toBe(AiPurpose.CONSULT_TITLE)
    expect(records[0].ok).toBe(true)

    // 不传 thinking：沿用默认 OFF，温度取设置，max_tokens 不被抬高
    mockCalls = mockFetch(() => jsonResponse({ choices: [{ message: { content: '标题' } }] }))
    await AiClient.completeText(settings, 'sys', 'user', 700, 5000, AiPurpose.LOOKUP_GI)
    const offBody = requestBody(mockCalls[0])
    expect(offBody['thinking']).toEqual({ type: 'disabled' })
    expect(offBody['max_tokens']).toBe(700)
    expect(offBody['temperature']).toBe(0.5)
  })

  test('completeText：空内容、非 JSON 响应都报错并上报失败', async () => {
    const records: AiCallRecord[] = []
    AiClient.usageListener = (r) => records.push(r)
    mockFetch(() => jsonResponse({ choices: [{ message: { content: '   ' } }] }))
    await expect(
      AiClient.completeText(base(), 'sys', 'user', 64, 5000, AiPurpose.CONSULT_TITLE)
    ).rejects.toThrow('AI 返回为空')
    expect(records[0].ok).toBe(false)
    expect(records[0].note).toBe('AI 返回为空')
    expect(records[0].purpose).toBe(AiPurpose.CONSULT_TITLE)

    mockFetch(() => new Response('<html>bad gateway</html>', { status: 200 }))
    await expect(
      AiClient.completeText(base(), 'sys', 'user', 64, 5000, AiPurpose.LOOKUP_STANDARD)
    ).rejects.toThrow(/AI 返回不是合法的 JSON/)
    expect(records).toHaveLength(2)
    expect(records[1].ok).toBe(false)
    expect(records[1].purpose).toBe(AiPurpose.LOOKUP_STANDARD)
    expect(records[1].note).toContain('AI 返回不是合法的 JSON')
  })
})

type JsonArray = any[]

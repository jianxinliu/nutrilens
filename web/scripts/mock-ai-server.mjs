/* [INPUT]: 依赖 Node 22+ 内置 http 模块与本机回环地址 */
/* [OUTPUT]: 启动本地 OpenAI 兼容模拟服务（/v1/chat/completions 流式与非流式、/v1/models），供浏览器端真实 fetch/SSE 冒烟使用 */
/* [POS]: web/scripts 下的测试用判例服务，不参与生产构建；只监听 127.0.0.1，不含任何真实密钥或外网请求 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

// 用法：node scripts/mock-ai-server.mjs（默认 http://127.0.0.1:4599/v1）
// 然后：NL_BASE_URL=http://127.0.0.1:4180/ NL_MOCK_AI_URL=http://127.0.0.1:4599/v1 pnpm smoke
// 可选：NL_MOCK_AI_PORT 覆盖端口；GET /health 健康检查。
import crypto from 'node:crypto'
import http from 'node:http'

const HOST = '127.0.0.1'
const PORT = Number(process.env.NL_MOCK_AI_PORT ?? 4599)
const MODEL = 'mock-nutrilens'
const REPLY_MARKER = 'LOCAL_MOCK_REPLY_OK'
const REPLY_TEXT =
  `${REPLY_MARKER} 这是一段来自本地模拟服务的流式回答：晚饭可以先用一半蔬菜打底，再配一掌心蛋白质和一拳主食。` +
  '\n<cards>["怎么看配料表？","这个添加剂安全吗？","我该注意什么？"]</cards>'
const STARTERS_TEXT = '{"questions":["今天怎么吃更均衡？","晚餐怎么搭配？","喝多少水合适？"]}'

const CORS_HEADERS = (origin) => ({
  'Access-Control-Allow-Origin': origin || '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Authorization, Content-Type',
  'Access-Control-Max-Age': '600',
})

const USAGE = {
  prompt_tokens: 16,
  completion_tokens: 24,
  total_tokens: 40,
  prompt_cache_hit_tokens: 0,
  prompt_cache_miss_tokens: 16,
}

function systemTextOf(body) {
  if (!body || !Array.isArray(body.messages)) return ''
  return body.messages
    .filter((m) => m && typeof m === 'object' && m.role === 'system' && typeof m.content === 'string')
    .map((m) => m.content)
    .join('\n')
}

function replyFor(body) {
  // 咨询空态开场问题请求：返回严格 JSON，让本地模板回落路径之外的分支也被浏览器端覆盖
  if (systemTextOf(body).includes('开场问题按钮文案')) return STARTERS_TEXT
  return REPLY_TEXT
}

function sendJson(res, status, payload, origin) {
  const text = JSON.stringify(payload)
  res.writeHead(status, {
    ...CORS_HEADERS(origin),
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(text),
    'Cache-Control': 'no-store',
  })
  res.end(text)
}

function completionBody(model, content) {
  return {
    id: `chatcmpl-mock-${crypto.randomUUID()}`,
    object: 'chat.completion',
    created: Math.floor(Date.now() / 1000),
    model,
    choices: [{ index: 0, message: { role: 'assistant', content }, finish_reason: 'stop' }],
    usage: USAGE,
  }
}

function streamReply(req, res, model, content, origin) {
  res.writeHead(200, {
    ...CORS_HEADERS(origin),
    'Content-Type': 'text/event-stream; charset=utf-8',
    'Cache-Control': 'no-cache, no-transform',
    Connection: 'keep-alive',
    'X-Accel-Buffering': 'no',
  })
  const id = `chatcmpl-mock-${crypto.randomUUID()}`
  const created = Math.floor(Date.now() / 1000)
  const chars = Array.from(content)
  const pieces = []
  for (let i = 0; i < chars.length; i += 6) pieces.push(chars.slice(i, i + 6).join(''))

  let index = 0
  let cancelled = false
  // 注意：Node 16+ 的 req 'close' 在请求体读完后就会触发，不能用它判断客户端断开；用响应关闭判断。
  res.on('close', () => {
    if (!res.writableEnded) cancelled = true
  })
  const writeChunk = (payload) => {
    if (cancelled || res.writableEnded) return
    res.write(`data: ${JSON.stringify(payload)}\n\n`)
  }
  const pump = () => {
    if (cancelled || res.writableEnded) return
    if (index < pieces.length) {
      writeChunk({
        id,
        object: 'chat.completion.chunk',
        created,
        model,
        choices: [{ index: 0, delta: { content: pieces[index] }, finish_reason: null }],
      })
      index += 1
      setTimeout(pump, 15)
      return
    }
    writeChunk({
      id,
      object: 'chat.completion.chunk',
      created,
      model,
      choices: [{ index: 0, delta: {}, finish_reason: 'stop' }],
    })
    writeChunk({ id, object: 'chat.completion.chunk', created, model, choices: [], usage: USAGE })
    res.write('data: [DONE]\n\n')
    res.end()
  }
  pump()
}

const server = http.createServer((req, res) => {
  const origin = req.headers.origin ?? ''
  const url = new URL(req.url ?? '/', `http://${HOST}:${PORT}`)

  if (req.method === 'OPTIONS') {
    res.writeHead(204, CORS_HEADERS(origin))
    res.end()
    return
  }
  if (req.method === 'GET' && url.pathname === '/health') {
    sendJson(res, 200, { ok: true, model: MODEL }, origin)
    return
  }
  if (req.method === 'GET' && url.pathname.endsWith('/models')) {
    sendJson(
      res,
      200,
      {
        object: 'list',
        data: [{ id: MODEL, object: 'model', owned_by: 'local-mock' }],
      },
      origin,
    )
    return
  }
  if (req.method !== 'POST' || !url.pathname.endsWith('/chat/completions')) {
    sendJson(res, 404, { error: { message: `mock 未实现：${req.method} ${url.pathname}` } }, origin)
    return
  }

  const chunks = []
  req.on('data', (part) => chunks.push(part))
  req.on('end', () => {
    let body
    try {
      body = JSON.parse(Buffer.concat(chunks).toString('utf8'))
    } catch {
      sendJson(res, 400, { error: { message: 'mock 收到无效 JSON' } }, origin)
      return
    }
    const model = typeof body.model === 'string' && body.model.trim() !== '' ? body.model : MODEL
    const reply = replyFor(body)
    const stream = body.stream === true
    console.log(`[mock-ai] chat stream=${String(stream)} messages=${Array.isArray(body.messages) ? body.messages.length : 0}`)
    if (stream) streamReply(req, res, model, reply, origin)
    else sendJson(res, 200, completionBody(model, reply), origin)
  })
})

server.on('error', (error) => {
  console.error(`[mock-ai] 启动失败：${error.message}`)
  process.exit(1)
})

server.listen(PORT, HOST, () => {
  console.log(`[mock-ai] 本地模拟 AI 服务已启动：http://${HOST}:${PORT}/v1 （仅回环地址，不联网）`)
  console.log(`[mock-ai] 回答以 ${REPLY_MARKER} 开头；开场问题请求返回严格 JSON。`)
})

const stop = () => server.close(() => process.exit(0))
process.on('SIGINT', stop)
process.on('SIGTERM', stop)

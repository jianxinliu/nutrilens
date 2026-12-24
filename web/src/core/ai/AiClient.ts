/* [INPUT]: 依赖 ../data/AiSettings 的 AiSettings/AI_THINKING/makeAiSettings/aiSettingsFields，../data/ImagePaths，../engine/AiPricing 的 AiPricing/AiUsage，./AiClientPayload 的请求体与 SSE 纯逻辑，./AiModels 的消息/来源/记录工厂，./AskQuestion，./AgentPrompt，./BaseUrlPolicy，./ToolPolicy，./ToolText，./UrlPolicy */
/* [OUTPUT]: 导出 AiClient（usageListener/failedConverseSpendListener/RECOGNIZE_IMAGE_SIDE/converse/listModels/testConnection/recognize/completeText）、AiLocalToolProvider、AiClientOptions、AiImageInput、AiFetcher、setAiClientFetch */
/* [POS]: core/ai 的 OpenAI 兼容 AI 客户端：SSE 流式对话、工具循环、看图识别、模型列表、测试连接、用量上报、错误/超时/取消（对应 Android app/ai/AiClient.kt） */
/* [PROTOCOL]: 更新此头部时同步检查 ../../../CLAUDE.md */

import {
  AI_THINKING,
  aiSettingsFields,
  makeAiSettings,
  type AiSettings,
  type AiSettingsFields
} from '../data/AiSettings'
import { ImagePaths } from '../data/ImagePaths'
import { AiPricing, AiUsage } from '../engine/AiPricing'
import {
  MAX_HTTP_BODY_CHARS,
  REMOTE_TOOL_SPECS,
  SEARCH_COUNT,
  SseAccumulator,
  STREAM_EMIT_INTERVAL_MS,
  SUMMARY_CHARS,
  TOOL_FAILED,
  TOOL_RESULT_CHARS,
  FETCH_RESULT_CHARS,
  INVALID_ARGS_RESULT,
  basePayload,
  cleanContent,
  describeCall,
  extractError,
  hostOfUrl,
  imagePart,
  isRecord,
  optInt,
  optString,
  optStringOrNull,
  parseUsage,
  toJson,
  type AiImageInput
} from './AiClientPayload'
import { AgentPrompt } from './AgentPrompt'
import { AskQuestions, AskRequest } from './AskQuestion'
import {
  AiPurpose,
  aiCallRecord,
  aiMessage,
  aiSource,
  converseResult,
  type AiCallRecord,
  type AiMessage,
  type AiSource,
  type AiToolCall,
  type ConverseResult
} from './AiModels'
import { BaseUrlPolicy } from './BaseUrlPolicy'
import { RecognizePolicy } from './RecognizePolicy'
import { ToolPolicy } from './ToolPolicy'
import { ToolText } from './ToolText'
import { UrlPolicy } from './UrlPolicy'

export type { AiImageInput }

/** 本地工具提供者（由上层 app 的 AgentTools 实现）；工具定义按用途裁剪。 */
export interface AiLocalToolProvider {
  /** OpenAI tools 数组项（只包含该用途可用的本地工具）。 */
  specsFor(purpose: string): unknown[]
  /** 该用途下此工具是否由本地实现。 */
  handles(purpose: string, name: string): boolean
  /** 执行本地工具；返回给模型看的工具结果文本。 */
  run(name: string, argsJson: string): Promise<string>
}

/** 每次调用的公共选项：外部取消信号、可选进度提示回调与重试次数、以及历史图片解析器。 */
export interface AiClientOptions {
  signal?: AbortSignal
  /**
   * 把历史用户消息的 imagePath（images store 的 key，或旧绝对路径）解析成图片 data URL。
   * Web 端图片以 Blob 存在 IndexedDB，编码由 App 层负责；未提供时只有本身是 data URL 的 imagePath 会带图。
   */
  resolveImage?: (imagePath: string) => Promise<string | null>
  /** 识别等耗时请求的阶段进度文案回调（如「正在接收识别结果…」「连接较慢，正在自动重试…」）。 */
  onStatus?: (status: string) => void
  /** 识别请求在尚未收到正文前遇到瞬时故障时的最大重试次数；未指定时按超时阈值决定。 */
  maxRetries?: number
}

/** 可替换的 fetch 实现（测试注入；默认使用 globalThis.fetch）。 */
export type AiFetcher = (url: string, init?: RequestInit) => Promise<Response>

const STREAM_TIMEOUT_MS = 120_000
const TOOL_POST_TIMEOUT_MS = 30_000
const MODELS_TIMEOUT_MS = 15_000
const TOOL_ATTEMPTS = 3
const RETRY_BASE_DELAY_MS = 600
const RECOGNIZE_IMAGE_SIDE = 1600
const IMAGE_DATA_URL = /^data:image\/[a-z0-9.+-]+;base64,/i
const ASK_SPEC: unknown = JSON.parse(AskQuestions.SPEC) as unknown

let injectedFetch: AiFetcher | null = null

/** 注入 fetch 实现；传 null 恢复使用 globalThis.fetch。测试用，不真实联网。 */
export function setAiClientFetch(fetcher: AiFetcher | null): void {
  injectedFetch = fetcher
}

function defaultFetch(url: string, init?: RequestInit): Promise<Response> {
  const f: AiFetcher = injectedFetch ?? ((u, i) => globalThis.fetch(u, i))
  return f(url, init)
}

/** 调用方取消（请求已取消）；超时用 AiTimeoutError 区分。 */
class AiAbortError extends Error {
  constructor() {
    super('请求已取消')
    this.name = 'AiAbortError'
  }
}

class AiTimeoutError extends Error {
  constructor(timeoutMs: number) {
    super(RecognizePolicy.formatTimeoutMessage(timeoutMs))
    this.name = 'AiTimeoutError'
  }
}

class RetryableError extends Error {
  constructor(message: string) {
    super(message)
    this.name = 'RetryableError'
  }
}

function errorNote(e: unknown): string {
  if (e instanceof AiAbortError) return '已停止'
  return e instanceof Error ? e.message || e.name : String(e)
}

function withSettings(settings: AiSettings, patch: Partial<AiSettingsFields>): AiSettings {
  return makeAiSettings({ ...aiSettingsFields(settings), ...patch })
}

function endpoint(settings: AiSettings, path: string, root = false): string {
  const raw = settings.baseUrl.trim()
  let base = raw.startsWith('http://') || raw.startsWith('https://') ? raw : `https://${raw}`
  base = base.replace(/\/+$/, '')
  if (base.endsWith('/chat/completions')) base = base.slice(0, -'/chat/completions'.length)
  if (root) {
    const u = new URL(base)
    return `${u.protocol}//${u.host}${path}`
  }
  return base + path
}

function validateChatSettings(settings: AiSettings): void {
  if (settings.baseUrl.trim() === '') throw new Error('Base URL 不能为空')
  const invalid = BaseUrlPolicy.validate(settings.baseUrl)
  if (invalid !== null) throw new Error(invalid)
  if (settings.model.trim() === '') throw new Error('模型名称不能为空')
}

function validateBaseUrl(settings: AiSettings): void {
  if (settings.baseUrl.trim() === '') throw new Error('Base URL 不能为空')
  const invalid = BaseUrlPolicy.validate(settings.baseUrl)
  if (invalid !== null) throw new Error(invalid)
}

function requestHeaders(settings: AiSettings, accept: string): Record<string, string> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json; charset=utf-8',
    Accept: accept
  }
  if (settings.apiKey.trim() !== '') headers['Authorization'] = `Bearer ${settings.apiKey.trim()}`
  return headers
}

/**
 * 一次 HTTP 操作的超时/取消作用域：内部 AbortController + 读超时定时器 + 可选总时长上限。
 * touch() 仅刷新读超时（持续收到数据时不被读超时打断），总时长上限兜底防无限挂起；外部取消优先于超时。
 */
class RequestScope {
  private readonly controller = new AbortController()
  readonly signal: AbortSignal
  private readonly timeoutMs: number
  private readonly totalTimeoutMs: number | null
  private readonly callerSignal?: AbortSignal
  private timedOutMs: number | null = null
  private cancelled = false
  private timer: ReturnType<typeof setTimeout> | null = null
  private totalTimer: ReturnType<typeof setTimeout> | null = null

  private readonly onCallerAbort = (): void => {
    if (this.signal.aborted) return
    this.cancelled = true
    this.controller.abort()
  }

  constructor(timeoutMs: number, callerSignal?: AbortSignal, totalTimeoutMs?: number) {
    this.timeoutMs = timeoutMs
    this.totalTimeoutMs = totalTimeoutMs ?? null
    this.callerSignal = callerSignal
    this.signal = this.controller.signal
    if (callerSignal) {
      if (callerSignal.aborted) {
        this.cancelled = true
        this.controller.abort()
      } else {
        callerSignal.addEventListener('abort', this.onCallerAbort, { once: true })
      }
    }
    if (!this.signal.aborted) {
      this.arm()
      if (this.totalTimeoutMs !== null && this.totalTimeoutMs > 0) {
        const limit = this.totalTimeoutMs
        this.totalTimer = setTimeout(() => {
          if (this.signal.aborted) return
          this.timedOutMs = limit
          this.controller.abort()
        }, limit)
      }
    }
  }

  private arm(): void {
    if (this.timer !== null) clearTimeout(this.timer)
    this.timer = setTimeout(() => {
      if (this.signal.aborted) return
      this.timedOutMs = this.timeoutMs
      this.controller.abort()
    }, this.timeoutMs)
  }

  get aborted(): boolean {
    return this.signal.aborted
  }

  touch(): void {
    if (!this.signal.aborted) this.arm()
  }

  error(): Error {
    if (this.cancelled || this.callerSignal?.aborted) return new AiAbortError()
    if (this.timedOutMs !== null) return new AiTimeoutError(this.timedOutMs)
    return new Error('请求失败')
  }

  /** 把底层异常按超时/取消状态翻译后抛出；非取消/超时保持原异常。 */
  rethrow(error: unknown): never {
    if (this.cancelled || this.callerSignal?.aborted) throw new AiAbortError()
    if (this.timedOutMs !== null) throw new AiTimeoutError(this.timedOutMs)
    throw error instanceof Error ? error : new Error(String(error))
  }

  dispose(): void {
    if (this.timer !== null) {
      clearTimeout(this.timer)
      this.timer = null
    }
    if (this.totalTimer !== null) {
      clearTimeout(this.totalTimer)
      this.totalTimer = null
    }
    this.callerSignal?.removeEventListener('abort', this.onCallerAbort)
  }
}

/** 等待 promise，但 scope 中止时立刻以取消/超时错误结束（防止底层实现不响应 signal 时卡住）。 */
function awaitAbort<T>(promise: Promise<T>, scope: RequestScope): Promise<T> {
  if (scope.aborted) {
    promise.catch(() => undefined)
    return Promise.reject(scope.error())
  }
  return new Promise<T>((resolve, reject) => {
    const onAbort = (): void => {
      scope.signal.removeEventListener('abort', onAbort)
      reject(scope.error())
    }
    scope.signal.addEventListener('abort', onAbort, { once: true })
    promise.then(
      (v) => {
        scope.signal.removeEventListener('abort', onAbort)
        resolve(v)
      },
      (e: unknown) => {
        scope.signal.removeEventListener('abort', onAbort)
        if (scope.aborted) reject(scope.error())
        else reject(e)
      }
    )
  })
}

async function sendFetch(scope: RequestScope, url: string, init: RequestInit): Promise<Response> {
  try {
    return await awaitAbort(defaultFetch(url, { ...init, signal: scope.signal }), scope)
  } catch (e) {
    return scope.rethrow(e)
  }
}

async function readBody(res: Response, scope: RequestScope, limit = MAX_HTTP_BODY_CHARS): Promise<string> {
  try {
    return await readTextBounded(res, scope, limit)
  } catch (e) {
    return scope.rethrow(e)
  }
}

async function readTextBounded(res: Response, scope: RequestScope, limit: number): Promise<string> {
  const body = res.body
  if (!body) {
    const text = await awaitAbort(res.text(), scope)
    scope.touch()
    if (text.length > limit) throw new Error(`AI 响应过大（超过 ${limit / 1024} KB）`)
    return text
  }
  const reader = body.getReader()
  const decoder = new TextDecoder()
  let out = ''
  try {
    for (;;) {
      let step: ReadableStreamReadResult<Uint8Array>
      try {
        step = await awaitAbort(reader.read(), scope)
      } catch (e) {
        scope.rethrow(e)
        throw e instanceof Error ? e : new Error(String(e))
      }
      scope.touch()
      if (step.done) break
      if (step.value) out += decoder.decode(step.value, { stream: true })
      if (out.length > limit) throw new Error(`AI 响应过大（超过 ${limit / 1024} KB）`)
    }
    out += decoder.decode()
    return out
  } finally {
    try {
      await reader.cancel()
    } catch {
      /* 读取出错或已取消时取消流可能拒绝；交给上层按超时/网络错误处理 */
    }
    try {
      reader.releaseLock()
    } catch {
      /* 流已释放或读锁已失效，无需处理 */
    }
  }
}

interface PostOptions {
  readTimeoutMs: number
  signal?: AbortSignal
  root?: boolean
}

/** 非流式 POST（JSON）。非 2xx 抛出 `HTTP code：详情`；408/429/5xx 用 RetryableError 区分。 */
async function post(
  settings: AiSettings,
  path: string,
  payload: Record<string, unknown>,
  opts: PostOptions
): Promise<string> {
  validateChatSettings(settings)
  const scope = new RequestScope(opts.readTimeoutMs, opts.signal)
  try {
    const res = await sendFetch(scope, endpoint(settings, path, opts.root === true), {
      method: 'POST',
      headers: requestHeaders(settings, 'application/json'),
      body: JSON.stringify(payload)
    })
    scope.touch()
    const body = await readBody(res, scope)
    const code = res.status
    if (code === 408 || code === 429 || code >= 500) {
      throw new RetryableError(`HTTP ${code}：${extractError(body)}`)
    }
    if (code < 200 || code > 299) throw new Error(`HTTP ${code}：${extractError(body)}`)
    if (body.trim() === '') throw new Error('AI 返回为空')
    return body
  } finally {
    scope.dispose()
  }
}

function abortableDelay(ms: number, signal?: AbortSignal): Promise<void> {
  if (signal?.aborted) return Promise.reject(new AiAbortError())
  return new Promise<void>((resolve, reject) => {
    let timer: ReturnType<typeof setTimeout> | null = null
    const onAbort = (): void => {
      if (timer !== null) clearTimeout(timer)
      reject(new AiAbortError())
    }
    timer = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort)
      resolve()
    }, ms)
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

/** 远程工具 HTTP 调用：重试 3 次，间隔 600ms × 尝试次数（与 Kotlin 一致）。 */
async function postWithRetry(
  settings: AiSettings,
  path: string,
  payload: Record<string, unknown>,
  signal?: AbortSignal
): Promise<string> {
  let last: unknown = null
  for (let attempt = 0; attempt < TOOL_ATTEMPTS; attempt++) {
    try {
      return await post(settings, path, payload, { readTimeoutMs: TOOL_POST_TIMEOUT_MS, root: true, signal })
    } catch (e) {
      if (!(e instanceof RetryableError)) throw e
      last = e
      if (attempt < TOOL_ATTEMPTS - 1) await abortableDelay(RETRY_BASE_DELAY_MS * (attempt + 1), signal)
    }
  }
  throw last instanceof Error ? last : new Error('请求失败')
}

function parseJsonObject(body: string): Record<string, unknown> {
  let parsed: unknown
  try {
    parsed = JSON.parse(body)
  } catch (e) {
    throw new Error(`AI 返回不是合法的 JSON：${e instanceof Error ? e.message : String(e)}`)
  }
  if (!isRecord(parsed)) throw new Error('AI 返回不是 JSON 对象')
  return parsed
}

function firstMessage(obj: Record<string, unknown>): Record<string, unknown> | null {
  const choices = obj['choices']
  if (!Array.isArray(choices)) return null
  const first = choices[0]
  if (!isRecord(first)) return null
  const message = first['message']
  return isRecord(message) ? message : null
}

/** 解析并校验用户历史里的 imagePath：本身是 data URL 直接用；否则交给可选的 App 层解析器。 */
async function resolveImageDataUrl(
  imagePath: string,
  resolver?: (imagePath: string) => Promise<string | null>
): Promise<string | null> {
  if (IMAGE_DATA_URL.test(imagePath)) return imagePath
  if (!resolver) return null
  try {
    const data = await resolver(imagePath)
    return data !== null && IMAGE_DATA_URL.test(data) ? data : null
  } catch {
    // 图片读不出来时按纯文本消息发送，与原实现解码失败返回 null 一致
    return null
  }
}

function substringAfter(s: string, delim: string): string {
  const i = s.indexOf(delim)
  return i < 0 ? s : s.slice(i + delim.length)
}

function substringBefore(s: string, delim: string): string {
  const i = s.indexOf(delim)
  return i < 0 ? s : s.slice(0, i)
}

function distinctBy<T>(items: T[], key: (item: T) => string): T[] {
  const seen = new Set<string>()
  const out: T[] = []
  for (const item of items) {
    const k = key(item)
    if (seen.has(k)) continue
    seen.add(k)
    out.push(item)
  }
  return out
}

/** 最终回答的来源列表：按 url（去 # 片段）与标题/链接去重，最多 5 条。 */
function dedupeSources(sources: AiSource[]): AiSource[] {
  const byUrl = distinctBy(sources, (s) => substringBefore(s.url, '#'))
  const byTitleOrUrl = distinctBy(byUrl, (s) =>
    s.title.length >= 12 ? s.title.toLowerCase().slice(0, 80) : s.url
  )
  return byTitleOrUrl.slice(0, 5)
}

interface UsageBox {
  usage: AiUsage
  truncated: boolean
}

interface ToolRuntime {
  settings: AiSettings
  localTools: AiLocalToolProvider | null
  purpose: string
}

/**
 * 执行一次远程工具调用（web_search / fetch_url）。
 * 失败（HTTP 错误、超时、参数问题、URL 校验不过）转成工具失败文本交给模型，不中断对话；
 * 调用方取消则抛出取消错误让整轮对话结束。
 */
async function runRemoteTool(
  runtime: ToolRuntime,
  call: AiToolCall,
  pending: AiMessage,
  signal?: AbortSignal
): Promise<AiMessage> {
  let args: Record<string, unknown> | null = null
  try {
    const parsed: unknown = JSON.parse(call.arguments)
    args = isRecord(parsed) ? parsed : null
  } catch {
    args = null
  }
  try {
    if (call.name === 'web_search') {
      const query = optString(args, 'query').trim().slice(0, 128)
      if (query === '') throw new Error('query 为空')
      const body = await postWithRetry(
        runtime.settings,
        '/v1/tools/search',
        { query, count: SEARCH_COUNT },
        signal
      )
      const obj = parseJsonObject(body)
      const results = Array.isArray(obj['results']) ? obj['results'] : []
      const parsedSources: AiSource[] = []
      const summaries = new Map<string, string>()
      for (const item of results) {
        if (!isRecord(item)) throw new Error('搜索结果条目格式无效')
        const title = ToolText.cleanText(optString(item, 'title')).slice(0, 120)
        const url = optString(item, 'url').trim()
        if (!ToolText.isUsableUrl(url) || title.trim() === '') continue
        parsedSources.push(
          aiSource({
            title,
            url,
            site: ToolText.cleanSite(optStringOrNull(item, 'site_name') ?? ''),
            date: (optStringOrNull(item, 'date') ?? '').slice(0, 10),
            authority: optInt(item, 'authority', -1)
          })
        )
        const summaryRaw = optString(item, 'summary')
        const snippet = optString(item, 'snippet')
        const chosen = summaryRaw.trim() === '' ? snippet : summaryRaw
        summaries.set(url, ToolText.clipWithNotice(ToolText.cleanText(chosen), SUMMARY_CHARS))
      }
      const trusted = parsedSources
        .filter((s) => s.authority >= 2)
        .map((s) => {
          const site = s.site.trim() !== '' ? s.site : hostOfUrl(s.url)
          return aiSource({ ...s, title: ToolText.displayTitle(s.title, site) })
        })
        .filter((s) => s.title.trim() !== '')
      const uniqueUrls = distinctBy(trusted, (s) => substringBefore(s.url, '#'))
      const uniqueSites = distinctBy(uniqueUrls, (s) =>
        s.site.trim() !== '' ? s.site : hostOfUrl(s.url)
      ).slice(0, 4)
      const forModel = uniqueSites.map((s) => ({
        title: s.title,
        url: s.url,
        site: s.site,
        date: s.date,
        authority: s.authority,
        summary: summaries.get(s.url) ?? ''
      }))
      const content =
        forModel.length === 0
          ? '没有可用的搜索结果。'
          : ToolText.clipWithNotice(JSON.stringify(forModel), TOOL_RESULT_CHARS)
      return aiMessage({ ...pending, content, sources: uniqueSites })
    }
    if (call.name === 'fetch_url') {
      const url = optString(args, 'url').trim()
      const invalid = UrlPolicy.validate(url)
      if (invalid !== null) throw new Error(invalid)
      const body = await postWithRetry(runtime.settings, '/v1/tools/fetch', { url }, signal)
      const obj = parseJsonObject(body)
      const title = ToolText.cleanText(optString(obj, 'title')).slice(0, 120)
      const content = ToolText.clipWithNotice(
        `# ${title}\n` + optString(obj, 'content'),
        FETCH_RESULT_CHARS
      )
      return aiMessage({
        ...pending,
        content,
        sources: [aiSource({ title: title.trim() !== '' ? title : url, url })]
      })
    }
    return aiMessage({ ...pending, content: `未知工具：${call.name}` })
  } catch (e) {
    if (e instanceof AiAbortError || signal?.aborted) {
      throw e instanceof AiAbortError ? e : new AiAbortError()
    }
    return aiMessage({
      ...pending,
      content: TOOL_FAILED + `：${errorNote(e)}。请不要依赖这次结果。`
    })
  }
}

function isJsonObject(text: string): boolean {
  try {
    return isRecord(JSON.parse(text))
  } catch {
    return false
  }
}

/**
 * 发起一次流式 Chat Completions 请求并累积到完整 assistant 消息。
 * SSE 增量按 STREAM_EMIT_INTERVAL_MS 节流回调 onPartial（最后结束必回调一次快照）；
 * 服务端忽略 stream=true 返回整段 JSON 时按非流式解析。
 */
async function streamChat(
  settings: AiSettings,
  messages: AiMessage[],
  tools: unknown[] | null,
  toolChoiceNone: boolean,
  box: UsageBox,
  onPartial: (message: AiMessage) => void,
  options: AiClientOptions
): Promise<AiMessage> {
  validateChatSettings(settings)
  const scope = new RequestScope(STREAM_TIMEOUT_MS, options.signal)
  try {
    const payload = basePayload(settings, settings.maxTokens)
    payload['stream'] = true
    payload['stream_options'] = { include_usage: true }
    const imageCache = new Map<string, string | null>()
    const jsonMessages: Record<string, unknown>[] = []
    for (const m of messages) {
      let imageDataUrl: string | null = null
      if (m.role === 'user') {
        const path = ImagePaths.primary(m.imagePath)
        if (path !== null && settings.supportsVision) {
          if (!imageCache.has(path)) {
            imageCache.set(path, await resolveImageDataUrl(path, options.resolveImage))
          }
          imageDataUrl = imageCache.get(path) ?? null
        }
      }
      jsonMessages.push(toJson(settings, m, imageDataUrl))
    }
    payload['messages'] = jsonMessages
    if (tools !== null) {
      payload['tools'] = tools
      if (toolChoiceNone) payload['tool_choice'] = 'none'
    }
    const res = await sendFetch(scope, endpoint(settings, '/chat/completions', false), {
      method: 'POST',
      headers: requestHeaders(settings, 'text/event-stream'),
      body: JSON.stringify(payload)
    })
    scope.touch()
    if (res.status < 200 || res.status > 299) {
      const errBody = await readBody(res, scope)
      throw new Error(`HTTP ${res.status}：${extractError(errBody)}`)
    }
    const ct = res.headers.get('content-type')
    const isSse = ct === null || ct.includes('event-stream')
    const acc = new SseAccumulator()
    if (!isSse) {
      const text = await readBody(res, scope)
      const message = acc.feedJson(text)
      box.usage = acc.usage
      box.truncated = acc.truncated
      onPartial(message)
      return message
    }
    let lastEmit = 0
    const emitDelta = (): void => {
      const now = Date.now()
      if (now - lastEmit > STREAM_EMIT_INTERVAL_MS) {
        lastEmit = now
        onPartial(acc.snapshot())
      }
    }
    const processLine = (line: string): boolean => {
      const result = acc.feedLine(line)
      // 所有分片都会重新同步 usage（仅 usage 的分片虽然不产生 delta 也要计入）
      box.usage = acc.usage
      if (result === 'done') return true
      if (result === 'delta') emitDelta()
      return false
    }
    const reader = res.body?.getReader()
    if (!reader) {
      const text = await awaitAbort(res.text(), scope).catch((e: unknown) => scope.rethrow(e))
      scope.touch()
      for (const rawLine of text.split('\n')) {
        const line = rawLine.endsWith('\r') ? rawLine.slice(0, -1) : rawLine
        if (processLine(line)) break
      }
    } else {
      const MAX_STREAM_CHARS = 16 * 1024 * 1024
      const MAX_STREAM_LINE_CHARS = 256 * 1024
      const decoder = new TextDecoder()
      let buffer = ''
      let totalChars = 0
      let stopped = false
      const drainBuffer = (flushAll: boolean): void => {
        let nl: number
        while ((nl = buffer.indexOf('\n')) >= 0) {
          const rawLine = buffer.slice(0, nl)
          buffer = buffer.slice(nl + 1)
          const line = rawLine.endsWith('\r') ? rawLine.slice(0, -1) : rawLine
          if (processLine(line)) {
            stopped = true
            return
          }
        }
        if (flushAll && !stopped && buffer.length > 0) {
          const line = buffer.endsWith('\r') ? buffer.slice(0, -1) : buffer
          buffer = ''
          processLine(line)
        }
      }
      try {
        while (!stopped) {
          let step: ReadableStreamReadResult<Uint8Array>
          try {
            step = await awaitAbort(reader.read(), scope)
          } catch (e) {
            scope.rethrow(e)
            throw e instanceof Error ? e : new Error(String(e))
          }
          scope.touch()
          if (step.done) break
          if (step.value) {
            const chunk = decoder.decode(step.value, { stream: true })
            totalChars += chunk.length
            if (totalChars > MAX_STREAM_CHARS) {
              throw new Error('流式响应体超过安全上限')
            }
            buffer += chunk
          }
          drainBuffer(false)
          if (!stopped && buffer.length > MAX_STREAM_LINE_CHARS) {
            throw new Error('流式单行数据超过安全上限')
          }
        }
        if (!stopped) {
          const tail = decoder.decode()
          if (tail.length > 0) buffer += tail
          drainBuffer(true)
        }
      } finally {
        try {
          await reader.cancel()
        } catch {
          /* 流已结束或已出错，取消失败不改变原错误 */
        }
        try {
          reader.releaseLock()
        } catch {
          /* 读锁已随流关闭释放 */
        }
      }
    }
    acc.finishStream()
    box.usage = acc.usage
    box.truncated = acc.truncated
    const finalMessage = acc.snapshot()
    onPartial(finalMessage)
    return finalMessage
  } finally {
    scope.dispose()
  }
}

async function fetchModels(url: string, apiKey: string, signal?: AbortSignal): Promise<string[]> {
  const scope = new RequestScope(MODELS_TIMEOUT_MS, signal)
  try {
    const headers: Record<string, string> = { Accept: 'application/json' }
    if (apiKey.trim() !== '') headers['Authorization'] = `Bearer ${apiKey.trim()}`
    const res = await sendFetch(scope, url, { method: 'GET', headers })
    scope.touch()
    const body = await readBody(res, scope)
    const code = res.status
    if (code < 200 || code > 299) throw new Error(`HTTP ${code}：${extractError(body)}`)
    const obj = parseJsonObject(body)
    const data = obj['data']
    if (!Array.isArray(data)) throw new Error('返回里没有 data 字段')
    const ids: string[] = []
    for (const entry of data) {
      if (!isRecord(entry)) continue
      const raw = optStringOrNull(entry, 'id')
      const id = raw === null ? '' : raw.trim()
      if (id !== '') ids.push(id)
    }
    return [...new Set(ids)].sort()
  } finally {
    scope.dispose()
  }
}

/**
 * 拉取 `<baseUrl>/models`（OpenAI 兼容）；baseUrl 不含版本号时再尝试 `/v1/models`。
 * 不计用量、不上报 usageListener；失败抛 Error（最后一个错误或「提供商没有返回模型列表」）。
 */
async function listModels(settings: AiSettings, options: AiClientOptions = {}): Promise<string[]> {
  validateBaseUrl(settings)
  if (options.signal?.aborted) throw new AiAbortError()
  const base = endpoint(settings, '', false).replace(/\/+$/, '')
  const candidates = [`${base}/models`]
  if (!/\/v\d+$/.test(base)) candidates.push(`${base}/v1/models`)
  let lastError: unknown = null
  for (const url of candidates) {
    try {
      const models = await fetchModels(url, settings.apiKey, options.signal)
      if (models.length > 0) return models
    } catch (e) {
      if (options.signal?.aborted) throw new AiAbortError()
      lastError = e
    }
  }
  throw lastError instanceof Error ? lastError : new Error('提供商没有返回模型列表')
}

/**
 * 发一条极短的流式关闭请求验证地址/Key/模型可用，返回可读的能力说明文本。
 * max_tokens=16、关思考、温度 0，尽量少花 token；仍按 settings 的看图/联网开关追加说明。
 */
async function testConnection(settings: AiSettings, options: AiClientOptions = {}): Promise<string> {
  const started = Date.now()
  let usage: AiUsage = AiUsage.of({ requests: 1 })
  let ok = false
  let note = ''
  try {
    const payload = basePayload(withSettings(settings, { thinking: AI_THINKING.OFF, temperature: 0.0 }), 16)
    payload['stream'] = false
    payload['messages'] = [{ role: 'user', content: '这是一次连通性测试，请只回复：OK' }]
    const body = await post(settings, '/chat/completions', payload, {
      readTimeoutMs: TOOL_POST_TIMEOUT_MS,
      signal: options.signal
    })
    const obj = parseJsonObject(body)
    usage = parseUsage(obj['usage'])
    const message = firstMessage(obj)
    let out = (optStringOrNull(message, 'content') ?? '').trim()
    if (out === '') out = (optStringOrNull(message, 'reasoning_content') ?? '').trim()
    let text = out !== '' ? out : '（空回复）'
    if (settings.supportsVision) text += ' · 支持看图识别'
    if (settings.canUseWebSearch) text += ' · 支持联网检索'
    ok = true
    return text
  } catch (e) {
    note = errorNote(e)
    throw e
  } finally {
    report(settings, AiPurpose.TEST, usage, started, ok, note)
  }
}

/** 单次流式看图识别请求；兼容忽略 stream=true 直接返回整段 JSON 的服务端。 */
async function streamRecognize(
  settings: AiSettings,
  payload: Record<string, unknown>,
  readTimeoutMs: number,
  totalTimeoutMs: number,
  box: UsageBox,
  options: {
    signal?: AbortSignal
    onFirstReasoning?: () => void
    onFirstContent?: () => void
  }
): Promise<string> {
  validateChatSettings(settings)
  const scope = new RequestScope(readTimeoutMs, options.signal, totalTimeoutMs)
  try {
    const res = await sendFetch(scope, endpoint(settings, '/chat/completions', false), {
      method: 'POST',
      headers: requestHeaders(settings, 'text/event-stream'),
      body: JSON.stringify(payload)
    })
    scope.touch()
    const code = res.status
    if (code < 200 || code > 299) {
      const errBody = await readBody(res, scope)
      if (code === 408 || code === 429 || code >= 500) {
        throw new RetryableError(`HTTP ${code}：${extractError(errBody)}`)
      }
      throw new Error(`HTTP ${code}：${extractError(errBody)}`)
    }
    const ct = res.headers.get('content-type')
    const isSse = ct === null || ct.includes('event-stream')
    if (!isSse) {
      const body = await readBody(res, scope)
      if (body.trim() === '') throw new Error('AI 识别返回为空')
      const obj = parseJsonObject(body)
      box.usage = parseUsage(obj['usage'])
      const message = firstMessage(obj)
      const content = optStringOrNull(message, 'content') ?? ''
      if (content.trim() === '') {
        const reasoning = (optStringOrNull(message, 'reasoning_content') ?? '').trim()
        throw new Error(reasoning !== '' ? '识别输出在思考阶段被截断，请重试' : 'AI 识别返回为空')
      }
      options.onFirstContent?.()
      return content
    }
    const acc = new SseAccumulator()
    let notifiedReasoning = false
    let notifiedContent = false
    const processLine = (line: string): boolean => {
      const result = acc.feedLine(line)
      box.usage = acc.usage
      if (result === 'done') return true
      if (result === 'delta' && !notifiedContent) {
        const snap = acc.snapshot()
        if (!notifiedReasoning && snap.reasoning.length > 0) {
          notifiedReasoning = true
          options.onFirstReasoning?.()
        }
        if (snap.content.length > 0) {
          notifiedContent = true
          options.onFirstContent?.()
        }
      }
      return false
    }
    const reader = res.body?.getReader()
    if (!reader) {
      const text = await awaitAbort(res.text(), scope).catch((e: unknown) => scope.rethrow(e))
      scope.touch()
      for (const rawLine of text.split('\n')) {
        const line = rawLine.endsWith('\r') ? rawLine.slice(0, -1) : rawLine
        if (processLine(line)) break
      }
    } else {
      const MAX_STREAM_CHARS = 8 * 1024 * 1024
      const MAX_STREAM_LINE_CHARS = 256 * 1024
      const decoder = new TextDecoder()
      let buffer = ''
      let totalChars = 0
      let stopped = false
      const drainBuffer = (flushAll: boolean): void => {
        let nl: number
        while ((nl = buffer.indexOf('\n')) >= 0) {
          const rawLine = buffer.slice(0, nl)
          buffer = buffer.slice(nl + 1)
          const line = rawLine.endsWith('\r') ? rawLine.slice(0, -1) : rawLine
          if (processLine(line)) {
            stopped = true
            return
          }
        }
        if (flushAll && !stopped && buffer.length > 0) {
          const line = buffer.endsWith('\r') ? buffer.slice(0, -1) : buffer
          buffer = ''
          processLine(line)
        }
      }
      try {
        while (!stopped) {
          let step: ReadableStreamReadResult<Uint8Array>
          try {
            step = await awaitAbort(reader.read(), scope)
          } catch (e) {
            scope.rethrow(e)
            throw e instanceof Error ? e : new Error(String(e))
          }
          scope.touch()
          if (step.done) break
          if (step.value) {
            const chunk = decoder.decode(step.value, { stream: true })
            totalChars += chunk.length
            if (totalChars > MAX_STREAM_CHARS) {
              throw new Error('流式响应体超过安全上限')
            }
            buffer += chunk
          }
          drainBuffer(false)
          if (!stopped && buffer.length > MAX_STREAM_LINE_CHARS) {
            throw new Error('流式单行数据超过安全上限')
          }
        }
        if (!stopped) {
          const tail = decoder.decode()
          if (tail.length > 0) buffer += tail
          drainBuffer(true)
        }
      } finally {
        try {
          await reader.cancel()
        } catch {
          /* 流已结束或已出错 */
        }
        try {
          reader.releaseLock()
        } catch {
          /* 读锁已释放 */
        }
      }
    }
    acc.finishStream()
    box.usage = acc.usage
    const finalMessage = acc.snapshot()
    if (finalMessage.content.trim() === '') {
      throw new Error(
        finalMessage.reasoning.trim().length > 0 ? '识别输出在思考阶段被截断，请重试' : 'AI 识别返回为空'
      )
    }
    if (acc.truncated && !finalMessage.content.trim().endsWith('}')) {
      throw new Error('识别结果过长被截断，请减少单次图片张数后重试')
    }
    return finalMessage.content
  } finally {
    scope.dispose()
  }
}

/**
 * 看图识别（SSE 流式 JSON + 非流式兼容，关思考/指定思考）。
 * 持续收到分片时自动续期读超时，避免配料较长或多图输出被误判超时；
 * 尚未收到正文前遇到瞬时超时、408/429/5xx 或网络断流时自动重试一次。
 */
async function recognize(
  settings: AiSettings,
  images: AiImageInput[],
  systemPrompt: string,
  userText: string,
  timeoutMs: number,
  purpose: string,
  thinking: string = AI_THINKING.OFF,
  options: AiClientOptions = {}
): Promise<string> {
  const started = Date.now()
  let totalUsage: AiUsage = AiUsage.EMPTY
  let attempts = 0
  let ok = false
  let note = ''
  try {
    if (images.length === 0) throw new Error('没有可识别的图片')
    const spec = RecognizePolicy.timeoutSpec(timeoutMs, images.length)
    const maxRetries = options.maxRetries ?? (timeoutMs >= 1000 ? RecognizePolicy.MAX_RETRIES : 0)
    const retryDelayMs = timeoutMs >= 1000 ? RecognizePolicy.RETRY_DELAY_MS : Math.min(20, timeoutMs)
    const payload = basePayload(withSettings(settings, { thinking, temperature: 0.0 }), 4000)
    payload['stream'] = true
    payload['stream_options'] = { include_usage: true }
    payload['response_format'] = { type: 'json_object' }
    payload['messages'] = [
      { role: 'system', content: systemPrompt },
      {
        role: 'user',
        content: [
          ...images.map((img) => imagePart(`data:${img.mimeType};base64,${img.base64}`)),
          { type: 'text', text: userText }
        ]
      }
    ]
    let attempt = 0
    for (;;) {
      if (options.signal?.aborted) throw new AiAbortError()
      attempts++
      let receivedAnyContent = false
      const box: UsageBox = { usage: AiUsage.of({ requests: 1 }), truncated: false }
      try {
        const content = await streamRecognize(settings, payload, spec.readMs, spec.totalMs, box, {
          signal: options.signal,
          onFirstReasoning: () => options.onStatus?.('AI 正在分析核对…'),
          onFirstContent: () => {
            receivedAnyContent = true
            options.onStatus?.('正在接收识别结果…')
          }
        })
        totalUsage = AiUsage.plus(totalUsage, box.usage)
        ok = true
        return content
      } catch (e) {
        totalUsage = AiUsage.plus(totalUsage, box.usage)
        if (e instanceof AiAbortError || options.signal?.aborted) {
          throw e instanceof AiAbortError ? e : new AiAbortError()
        }
        if (
          RecognizePolicy.shouldRetry({
            error: e,
            receivedAnyContent,
            attempt,
            maxRetries,
            isTimeout: e instanceof AiTimeoutError,
            isRetryableHttp: e instanceof RetryableError
          })
        ) {
          attempt++
          options.onStatus?.('连接较慢，正在自动重试…')
          await abortableDelay(retryDelayMs, options.signal)
          continue
        }
        throw RecognizePolicy.friendlyNetworkError(e)
      }
    }
  } catch (e) {
    note = errorNote(e)
    throw e
  } finally {
    const reportedUsage = totalUsage.requests > 0 ? totalUsage : AiUsage.of({ requests: Math.max(attempts, 1) })
    report(settings, purpose, reportedUsage, started, ok, note)
  }
}

/**
 * 单次纯文本补全（非流式）：用于标题、开场问题、标准/GI 补查等结构化小任务。
 * 返回 trim 后的 content；空内容抛「AI 返回为空」。
 */
async function completeText(
  settings: AiSettings,
  systemPrompt: string,
  userText: string,
  maxTokens: number,
  timeoutMs: number,
  purpose: string,
  thinking: string = AI_THINKING.OFF,
  options: AiClientOptions = {}
): Promise<string> {
  const started = Date.now()
  let usage: AiUsage = AiUsage.of({ requests: 1 })
  let ok = false
  let note = ''
  try {
    const payload = basePayload(withSettings(settings, { thinking }), maxTokens)
    payload['stream'] = false
    payload['messages'] = [
      { role: 'system', content: systemPrompt },
      { role: 'user', content: userText }
    ]
    const body = await post(settings, '/chat/completions', payload, {
      readTimeoutMs: timeoutMs,
      signal: options.signal
    })
    const obj = parseJsonObject(body)
    usage = parseUsage(obj['usage'])
    const message = firstMessage(obj)
    const content = (optStringOrNull(message, 'content') ?? '').trim()
    if (content === '') throw new Error('AI 返回为空')
    ok = true
    return content
  } catch (e) {
    const finalErr = e instanceof AiAbortError ? e : RecognizePolicy.friendlyNetworkError(e)
    note = errorNote(finalErr)
    throw finalErr
  } finally {
    report(settings, purpose, usage, started, ok, note)
  }
}

/**
 * 发起一次咨询对话并跑完工具循环：
 * - 每轮把 history + 本轮已产生的消息发给模型；工具定义按 purpose 裁剪；
 * - 模型只调本地工具时本地执行并继续下一轮；远程 web_search/fetch_url 走 DeepSeek Search/Fetch API；
 * - 模型调用 ask_user_question（且能在本轮工具里解析出问题时），先执行其余工具再暂停，返回 ask 等待作答；
 * - 到达轮次上限后仍请求工具则抛错结束；空回答、思考阶段截断、取消、超时都会 reject 并上报失败。
 * onProgress 收到「本轮已产生的全部消息」快照（含正在生成的回答与 pending 工具占位），每次都是新数组。
 */
async function converse(
  settings: AiSettings,
  history: AiMessage[],
  purpose: string,
  localTools: AiLocalToolProvider | null = null,
  onProgress?: (produced: AiMessage[]) => void,
  options: AiClientOptions = {}
): Promise<ConverseResult> {
  const started = Date.now()
  let total: AiUsage = AiUsage.EMPTY
  let ok = false
  let note = ''
  let answer: ConverseResult | null = null
  let failure: unknown = null
  const signal = options.signal
  try {
    const specs: unknown[] = []
    if (settings.canUseWebSearch) specs.push(...REMOTE_TOOL_SPECS)
    if (localTools !== null) {
      const localSpecs = localTools.specsFor(purpose)
      if (Array.isArray(localSpecs)) specs.push(...localSpecs)
      if (purpose.startsWith('consult_')) specs.push(ASK_SPEC)
    }
    const toolSpecs: unknown[] | null = specs.length > 0 ? specs : null
    const useTools = toolSpecs !== null
    const runtime: ToolRuntime = { settings, localTools, purpose }
    const produced: AiMessage[] = []
    let round = 0
    let result: ConverseResult | null = null
    const throwIfAborted = (): void => {
      if (signal?.aborted) throw new AiAbortError()
    }
    while (result === null) {
      throwIfAborted()
      const access = ToolPolicy.access(useTools, round)
      const offeredTools = access === ToolPolicy.Access.UNAVAILABLE ? null : toolSpecs
      const allowedNames = new Set<string>()
      if (offeredTools !== null) {
        for (const spec of offeredTools) {
          if (!isRecord(spec)) continue
          const fn = spec['function']
          if (!isRecord(fn)) continue
          const name = fn['name']
          if (typeof name === 'string' && name.length > 0) allowedNames.add(name)
        }
      }
      const box: UsageBox = { usage: AiUsage.of({ requests: 1 }), truncated: false }
      let msg: AiMessage
      try {
        msg = await streamChat(
          settings,
          [...history, ...produced],
          offeredTools,
          access === ToolPolicy.Access.DISABLED,
          box,
          (partial) => {
            const [body] = AgentPrompt.splitCards(partial.content)
            onProgress?.([...produced, aiMessage({ ...partial, content: cleanContent(body) })])
          },
          options
        )
      } finally {
        // 即使流中途抛错，已经拿到的 usage 也要计入本次花费
        total = AiUsage.plus(total, box.usage)
      }
      if (msg.toolCalls.length === 0) {
        const cost = AiPricing.costYuan(settings.model, settings.isDeepSeek, total, started)
        const [body, cards] = AgentPrompt.splitCards(msg.content)
        const finalMessage = aiMessage({
          ...msg,
          content: cleanContent(body),
          cards,
          sources: dedupeSources(msg.sources),
          elapsedMs: Date.now() - started,
          usage: total,
          costYuan: cost
        })
        if (finalMessage.content.trim() === '') {
          throw new Error(
            finalMessage.reasoning.trim().length > 0
              ? '回答在思考阶段被截断，请在设置里调大 Max tokens 后重试'
              : 'AI 返回内容为空'
          )
        }
        produced.push(finalMessage)
        onProgress?.([...produced])
        result = converseResult({
          messages: [...produced],
          ask: null,
          truncated: box.truncated,
          costYuan: cost
        })
      } else {
        if (access === ToolPolicy.Access.UNAVAILABLE) {
          throw new Error(
            `工具调用轮次已超过上限（${ToolPolicy.MAX_ROUNDS} 轮），本轮已停止。请重新提问。`
          )
        }
        produced.push(msg)
        const askCall =
          msg.toolCalls.find((c) => c.name === AskQuestions.TOOL_NAME && allowedNames.has(c.name)) ??
          null
        const askQuestions = askCall !== null ? AskQuestions.parse(askCall.arguments) : []
        for (const call of msg.toolCalls) {
          // 提问暂停前先执行同一轮里的其它工具；它自己的占位结果由用户作答后补上
          if (askCall !== null && call.id === askCall.id && askQuestions.length > 0) continue
          const pending = aiMessage({
            role: 'tool',
            content: '',
            toolCallId: call.id,
            toolName: call.name,
            toolQuery: describeCall(call)
          })
          onProgress?.([...produced, pending])
          const decision = ToolPolicy.decide(
            access,
            call.name,
            allowedNames,
            localTools !== null && localTools.handles(purpose, call.name)
          )
          const argsInvalid = call.arguments.trim().length > 0 && !isJsonObject(call.arguments)
          let toolResult: AiMessage
          if (argsInvalid) {
            toolResult = aiMessage({ ...pending, content: INVALID_ARGS_RESULT })
          } else if (decision === ToolPolicy.Run.LOCAL && localTools !== null) {
            let content: string
            try {
              content = String(await localTools.run(call.name, call.arguments))
            } catch (e) {
              if (signal?.aborted) throw new AiAbortError()
              content = TOOL_FAILED + errorNote(e)
            }
            toolResult = aiMessage({ ...pending, content })
          } else if (decision === ToolPolicy.Run.REMOTE) {
            toolResult = await runRemoteTool(runtime, call, pending, signal)
          } else {
            toolResult = aiMessage({ ...pending, content: ToolPolicy.unavailableMessage(call.name) })
          }
          if (!argsInvalid && (decision === ToolPolicy.Run.LOCAL || decision === ToolPolicy.Run.REMOTE)) {
            if (!toolResult.content.startsWith(TOOL_FAILED)) {
              if (call.name === 'web_search') {
                total = AiUsage.plus(total, AiUsage.of({ searchCalls: 1 }))
              } else if (call.name === 'fetch_url') {
                total = AiUsage.plus(total, AiUsage.of({ fetchCalls: 1 }))
              }
            }
          }
          produced.push(toolResult)
          onProgress?.([...produced])
        }
        throwIfAborted()
        if (askCall !== null && askQuestions.length > 0) {
          const askCost = AiPricing.costYuan(settings.model, settings.isDeepSeek, total, started)
          result = converseResult({
            messages: [...produced],
            ask: AskRequest({
              toolCallId: askCall.id,
              questions: askQuestions,
              replay: [...history, ...produced]
            }),
            truncated: box.truncated,
            costYuan: askCost
          })
        } else {
          round++
        }
      }
    }
    ok = true
    answer = result
  } catch (e) {
    failure = e
    note = errorNote(e)
  } finally {
    const record = report(settings, purpose, total, started, ok, note)
    if (!ok && record.costYuan !== null && record.costYuan > 0.0) {
      try {
        AiClient.failedConverseSpendListener?.(record)
      } catch {
        // 费用监听失败不影响对话结果与错误抛出
      }
    }
  }
  if (failure !== null) throw failure
  return answer as ConverseResult
}

/** 上报一次调用的用量；回调异常不影响主流程（对应 Kotlin runCatching）。 */
function report(
  settings: AiSettings,
  purpose: string,
  usage: AiUsage,
  startedAt: number,
  ok: boolean,
  note: string
): AiCallRecord {
  const cost = AiPricing.costYuan(settings.model, settings.isDeepSeek, usage, startedAt)
  const record = aiCallRecord({
    purpose,
    provider: settings.providerLabel,
    model: settings.model,
    usage,
    costYuan: cost,
    elapsedMs: Date.now() - startedAt,
    ok,
    note: note.slice(0, 200),
    createdAt: startedAt
  })
  try {
    AiClient.usageListener?.(record)
  } catch {
    // 用量监听由上层存储/界面提供，其失败不改变调用结果
  }
  return record
}

export const AiClient = {
  usageListener: null as ((record: AiCallRecord) => void) | null,
  failedConverseSpendListener: null as ((record: AiCallRecord) => void) | null,
  RECOGNIZE_IMAGE_SIDE,
  converse,
  listModels,
  testConnection,
  recognize,
  completeText
}

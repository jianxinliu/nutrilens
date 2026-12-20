/* [INPUT]: 依赖 ../data 的 AiSettings/AiSettingsFields/StoredReview/AppDatabase/SettingsStore/MemoryRepository 等，../ai/AiClient、../ai/OpenFoodFacts 的函数类型，../ai/AiModels 的 AiMessage/ConverseResult/AiCallRecord，../ai/AskQuestion 的 AskRequest，../logic 的输出类型
 * [OUTPUT]: 导出 AppModel 附加状态类型（ModelListState/ToolConfirm/DietSchoolSampleState/SkippedAsk/PendingAskState/AiDeps/AppModelDeps）与默认 AI 依赖
 * [POS]: src/core/app 类型层，被 AppModel 与动作模块共用；不依赖 ui 层
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import { AiClient } from '../ai/AiClient'
import type { AiImageInput, AiLocalToolProvider } from '../ai/AiClient'
import type { AiCallRecord, AiMessage, ConverseResult } from '../ai/AiModels'
import type { AskRequest } from '../ai/AskQuestion'
import { OpenFoodFacts } from '../ai/OpenFoodFacts'
import type { AiSettings, AiSettingsFields } from '../data/AiSettings'
import type { AppDatabase } from '../data/AppDatabase'
import type { MemoryRepository } from '../data/MemoryRepository'
import type { SettingsStore } from '../data/SettingsStore'
import type { StoredReview } from '../data/MealReviewStore'

export type { StoredReview }
export type { MemoryAlert } from './Navigation'

/** 模型下拉列表状态（对应 Android `ModelListState`）。 */
export interface ModelListState {
  key: string
  models: string[]
  loading: boolean
  error: string | null
}

/** 工具写入/确认弹窗（对应 Android `ToolConfirm`）。 */
export interface ToolConfirm {
  title: string
  detail: string
}

/** 一日食谱样例状态（对应 Android `DietSchoolSampleState`）。 */
export interface DietSchoolSampleState {
  loading: boolean
  text: string
  error: string | null
  schoolId: string
}

/** 被跳过的结构化提问提醒计数（对应 Android `SkippedAsk`）。 */
export interface SkippedAsk {
  title: string
  nudges: number
  important: boolean
}

/** 请求确认的待决 Promise 记录。 */
export interface PendingToolConfirm {
  deferred: Promise<boolean>
  resolve: (ok: boolean) => void
  timer: ReturnType<typeof setTimeout> | null
}

/** 待用户确认或撤销的记忆（对应 Android `PendingMemory`，已在 Navigation.ts 定义）。 */

/** AI 依赖注入集合；默认指向真实 AiClient 与 OpenFoodFacts，测试可覆盖。 */
export interface AiDeps {
  converse: (
    settings: AiSettings,
    history: AiMessage[],
    purpose: string,
    localTools?: AiLocalToolProvider | null,
    onProgress?: (produced: AiMessage[]) => void,
    options?: { signal?: AbortSignal; resolveImage?: (imagePath: string) => Promise<string | null> },
  ) => Promise<ConverseResult>
  recognize: (
    settings: AiSettings,
    images: AiImageInput[],
    systemPrompt: string,
    userText: string,
    timeoutMs: number,
    purpose: string,
    thinking?: string,
    options?: { signal?: AbortSignal; resolveImage?: (imagePath: string) => Promise<string | null> },
  ) => Promise<string>
  completeText: (
    settings: AiSettings,
    systemPrompt: string,
    userText: string,
    maxTokens: number,
    timeoutMs: number,
    purpose: string,
    thinking?: string,
    options?: { signal?: AbortSignal; resolveImage?: (imagePath: string) => Promise<string | null> },
  ) => Promise<string>
  listModels: (settings: AiSettings, options?: { signal?: AbortSignal }) => Promise<string[]>
  testConnection: (settings: AiSettings, options?: { signal?: AbortSignal }) => Promise<string>
  lookupBarcode: typeof OpenFoodFacts.lookup
  /** 读取示例标签图；默认从站点 `samples/<asset>` 获取，失败返回 null。 */
  loadSampleImage: (asset: string) => Promise<Blob | null>
  /** 取子串前缀长度的工具（测试/界面无影响）。 */
  now: () => number
}

/** 用量监听上报给 AppModel 后的落库字段。 */
export type UsageInsert = {
  createdAt: number
  purpose: string
  provider: string
  model: string
  requests: number
  promptTokens: number
  cacheHitTokens: number
  cacheMissTokens: number
  completionTokens: number
  reasoningTokens: number
  searchCalls: number
  fetchCalls: number
  costYuan: number | null
  elapsedMs: number
  ok: boolean
  note: string
}

/** 把 AiClient 上报的调用记录转成用量表插入字段。 */
export function usageFromCallRecord(record: AiCallRecord): UsageInsert {
  return {
    createdAt: record.createdAt,
    purpose: record.purpose,
    provider: record.provider,
    model: record.model,
    requests: record.usage.requests,
    promptTokens: record.usage.promptTokens,
    cacheHitTokens: record.usage.cacheHitTokens,
    cacheMissTokens: record.usage.cacheMissTokens,
    completionTokens: record.usage.completionTokens,
    reasoningTokens: record.usage.reasoningTokens,
    searchCalls: record.usage.searchCalls,
    fetchCalls: record.usage.fetchCalls,
    costYuan: record.costYuan,
    elapsedMs: record.elapsedMs,
    ok: record.ok,
    note: record.note,
  }
}

async function defaultLoadSampleImage(asset: string): Promise<Blob | null> {
  try {
    if (typeof fetch !== 'function') return null
    const res = await fetch(`samples/${asset}`)
    if (!res.ok) return null
    return await res.blob()
  } catch {
    return null
  }
}

/** 默认 AI 依赖（真实网络/数据路径）。 */
export function defaultAiDeps(overrides: Partial<AiDeps> = {}): AiDeps {
  const base: AiDeps = {
    converse: (settings, history, purpose, localTools = null, onProgress, options) =>
      AiClient.converse(settings, history, purpose, localTools, onProgress, options),
    recognize: (settings, images, systemPrompt, userText, timeoutMs, purpose, thinking, options) =>
      AiClient.recognize(settings, images, systemPrompt, userText, timeoutMs, purpose, thinking, options),
    completeText: (settings, systemPrompt, userText, maxTokens, timeoutMs, purpose, thinking, options) =>
      AiClient.completeText(settings, systemPrompt, userText, maxTokens, timeoutMs, purpose, thinking, options),
    listModels: (settings, options) => AiClient.listModels(settings, options),
    testConnection: (settings, options) => AiClient.testConnection(settings, options),
    lookupBarcode: (code) => OpenFoodFacts.lookup(code),
    loadSampleImage: defaultLoadSampleImage,
    now: () => Date.now(),
  }
  return { ...base, ...overrides }
}

/** `new AppModel(deps)` 的构造参数。 */
export interface AppModelDeps {
  database: AppDatabase
  settings: SettingsStore
  memoryRepository: MemoryRepository
  aiDeps?: Partial<AiDeps>
}

/** `AppModel.open(options?)` 的选项（测试/嵌入可覆盖）。 */
export interface OpenAppModelOptions {
  databaseName?: string
  database?: AppDatabase
  settings?: SettingsStore
  aiDeps?: Partial<AiDeps>
  seedExamples?: boolean
  now?: () => number
}

/** 内部使用的 AI 调用记录回调签名。 */
export type UsageListener = (record: AiCallRecord) => void

/** 把待决提问与当前主题关联。 */
export type PendingAsk = AskRequest

/** 内部状态：AI 配置字段的只读视图。 */
export type SettingsFields = AiSettingsFields

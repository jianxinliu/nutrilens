/**
 * AI 解读 Provider 配置（Android `AiSettings.kt` + `AiProviders.kt` 的对照移植）。
 *
 * 纯配置与派生能力判断，不含网络代码；默认全部在端侧离线完成。用户配置 Provider 后：
 * - 「AI 识别」开启且模型支持看图时，拍照后把标签照片发给 Provider 识别；
 * - 「AI 解读 / 咨询」会发送营养数据、标签文字，以及（模型支持看图时）标签照片。
 */

export const AI_PROVIDERS = {
  OFF: 'off',
  OPENAI: 'openai',
  DEEPSEEK: 'deepseek',
  QWEN: 'qwen',
  MOONSHOT: 'moonshot',
  CUSTOM: 'custom'
} as const

export const AI_THINKING = {
  OFF: 'off',
  LOW: 'low',
  HIGH: 'high',
  MAX: 'max'
} as const

export const AI_STYLE = {
  BALANCED: 'balanced',
  FRIENDLY: 'friendly',
  PROFESSIONAL: 'professional',
  CONCISE: 'concise'
} as const

export const AI_LANG = {
  AUTO: 'auto',
  ZH: 'zh',
  EN: 'en'
} as const

export interface AiProviderPreset {
  id: string
  label: string
  baseUrl: string
  model: string
  hint: string
}

const PRESETS: readonly AiProviderPreset[] = [
  {
    id: AI_PROVIDERS.OPENAI,
    label: 'OpenAI',
    baseUrl: 'https://api.openai.com/v1',
    model: 'gpt-4o-mini',
    hint: 'OpenAI 官方接口（需可访问 openai.com）'
  },
  {
    id: AI_PROVIDERS.DEEPSEEK,
    label: 'DeepSeek',
    baseUrl: 'https://api.deepseek.com/v1',
    model: 'deepseek-flash',
    hint: 'DeepSeek V4.1 Flash：能看图识别标签、思考模式、联网检索权威资料（推荐）'
  },
  {
    id: AI_PROVIDERS.QWEN,
    label: '通义千问',
    baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
    model: 'qwen-plus',
    hint: '阿里云百炼 DashScope OpenAI 兼容模式'
  },
  {
    id: AI_PROVIDERS.MOONSHOT,
    label: 'Kimi',
    baseUrl: 'https://api.moonshot.cn/v1',
    model: 'moonshot-v1-8k',
    hint: '月之暗面 Kimi OpenAI 兼容接口'
  },
  {
    id: AI_PROVIDERS.CUSTOM,
    label: '自定义 / 本地',
    baseUrl: '',
    model: '',
    hint: '任意 OpenAI 兼容服务，例如 http://192.168.1.10:11434/v1（可留空 Key）'
  }
]

const PROVIDER_LABELS: Record<string, string> = {
  [AI_PROVIDERS.OFF]: '关闭',
  [AI_PROVIDERS.OPENAI]: 'OpenAI',
  [AI_PROVIDERS.DEEPSEEK]: 'DeepSeek',
  [AI_PROVIDERS.QWEN]: '通义千问',
  [AI_PROVIDERS.MOONSHOT]: 'Kimi',
  [AI_PROVIDERS.CUSTOM]: '自定义 / 本地'
}

export const AiProviders = {
  ...AI_PROVIDERS,
  presets: PRESETS,
  label(id: string): string {
    return PROVIDER_LABELS[id] ?? id
  },
  preset(id: string): AiProviderPreset | undefined {
    return PRESETS.find((p) => p.id === id)
  }
}

const VISION_NAME_HINTS = [
  'gpt-4o',
  'gpt-4.1',
  'gpt-5',
  'vl',
  'vision',
  'omni',
  'kimi-k2',
  'moonshot-v1-8k-vision',
  'gemini',
  'claude'
]

/** 可持久化/参与合并的字段（不含派生 getter）。 */
export interface AiSettingsFields {
  provider: string
  baseUrl: string
  apiKey: string
  model: string
  temperature: number
  maxTokens: number
  thinking: string
  showThinking: boolean
  answerStyle: string
  webSearch: boolean
  aiRecognition: boolean
  customPrompt: string
  language: string
}

export interface AiSettings extends AiSettingsFields {
  /** 是否已具备发起请求的基本条件（本地服务允许不填 API Key）。 */
  readonly isConfigured: boolean
  /** 官方 DeepSeek 接口：支持思考模式参数和 Search / Fetch API。 */
  readonly isDeepSeek: boolean
  /** 模型能否接收图片。DeepSeek 只有 deepseek-flash 支持看图；其他 Provider 按常见视觉模型名判断。 */
  readonly supportsVision: boolean
  readonly canUseWebSearch: boolean
  readonly canRecognize: boolean
  /** AI 页标题下的能力说明，例如「看图 · 深度思考 · 联网检索」。 */
  readonly capabilityLabel: string
  readonly providerLabel: string
}

export type AiSettingsInput = Partial<AiSettingsFields>

/** Kotlin data class 默认值的 TS 对照。调用处必须显式构造，不共享可变默认对象。 */
export function defaultAiSettings(): AiSettingsFields {
  return {
    provider: AI_PROVIDERS.OFF,
    baseUrl: '',
    apiKey: '',
    model: '',
    temperature: 0.2,
    maxTokens: 8000,
    thinking: AI_THINKING.LOW,
    showThinking: false,
    answerStyle: AI_STYLE.BALANCED,
    webSearch: true,
    aiRecognition: true,
    customPrompt: '',
    language: AI_LANG.AUTO
  }
}

export function isAiConfigured(s: AiSettingsFields): boolean {
  return s.provider !== AI_PROVIDERS.OFF && s.baseUrl.trim().length > 0 && s.model.trim().length > 0
}

export function isDeepSeek(s: Pick<AiSettingsFields, 'provider' | 'baseUrl'>): boolean {
  return s.provider === AI_PROVIDERS.DEEPSEEK || s.baseUrl.includes('api.deepseek.com')
}

export function supportsVision(s: Pick<AiSettingsFields, 'provider' | 'baseUrl' | 'model'>): boolean {
  const m = s.model.toLowerCase()
  if (isDeepSeek(s)) return m.includes('flash') || m === 'deepseek-chat'
  return VISION_NAME_HINTS.some((it) => m.includes(it))
}

export function canUseWebSearch(s: AiSettingsFields): boolean {
  return isAiConfigured(s) && isDeepSeek(s) && s.webSearch && s.apiKey.trim().length > 0
}

export function canRecognize(s: AiSettingsFields): boolean {
  return isAiConfigured(s) && s.aiRecognition && supportsVision(s)
}

export function capabilityLabel(s: AiSettingsFields): string {
  const out: string[] = []
  if (supportsVision(s)) out.push('看图')
  if (isDeepSeek(s) && s.thinking !== AI_THINKING.OFF) {
    out.push(s.thinking === AI_THINKING.MAX ? '深度思考(最强)' : '深度思考')
  }
  if (canUseWebSearch(s)) out.push('联网检索')
  return out.join(' · ')
}

/**
 * 补齐默认值并挂上只读能力属性（getter，随底层字段实时变化）。
 * 返回对象可当普通 AiSettings 使用；`fieldsOf()` 取回可安全持久化的纯字段。
 */
export function makeAiSettings(input: AiSettingsInput = {}): AiSettings {
  const base: AiSettingsFields = { ...defaultAiSettings(), ...input }
  const out = base as AiSettings
  Object.defineProperties(out, {
    isConfigured: { get: () => isAiConfigured(base), enumerable: false },
    isDeepSeek: { get: () => isDeepSeek(base), enumerable: false },
    supportsVision: { get: () => supportsVision(base), enumerable: false },
    canUseWebSearch: { get: () => canUseWebSearch(base), enumerable: false },
    canRecognize: { get: () => canRecognize(base), enumerable: false },
    capabilityLabel: { get: () => capabilityLabel(base), enumerable: false },
    providerLabel: { get: () => AiProviders.label(base.provider), enumerable: false }
  })
  return out
}

/** 只取持久化字段（用于设置导出、备份）。 */
export function aiSettingsFields(s: AiSettingsFields): AiSettingsFields {
  return {
    provider: s.provider,
    baseUrl: s.baseUrl,
    apiKey: s.apiKey,
    model: s.model,
    temperature: s.temperature,
    maxTokens: s.maxTokens,
    thinking: s.thinking,
    showThinking: s.showThinking,
    answerStyle: s.answerStyle,
    webSearch: s.webSearch,
    aiRecognition: s.aiRecognition,
    customPrompt: s.customPrompt,
    language: s.language
  }
}

/**
 * 一次 AI 操作的用量（可能包含多次 HTTP 请求）。
 * 字段对应 OpenAI / DeepSeek 返回的 usage：
 * prompt_tokens、prompt_cache_hit_tokens、prompt_cache_miss_tokens、completion_tokens、
 * completion_tokens_details.reasoning_tokens。
 */
export interface AiUsage {
  requests: number
  promptTokens: number
  cacheHitTokens: number
  cacheMissTokens: number
  completionTokens: number
  reasoningTokens: number
  searchCalls: number
  fetchCalls: number
}

const EMPTY: AiUsage = Object.freeze({
  requests: 0,
  promptTokens: 0,
  cacheHitTokens: 0,
  cacheMissTokens: 0,
  completionTokens: 0,
  reasoningTokens: 0,
  searchCalls: 0,
  fetchCalls: 0
})

/** Kotlin `AiUsage` 的构造器（全部字段默认 0）与伴生/成员方法。 */
export const AiUsage = {
  EMPTY,
  of(overrides: Partial<AiUsage> = {}): AiUsage {
    return { ...EMPTY, ...overrides }
  },
  totalTokens(usage: AiUsage): number {
    return usage.promptTokens + usage.completionTokens
  },
  plus(a: AiUsage, b: AiUsage): AiUsage {
    return {
      requests: a.requests + b.requests,
      promptTokens: a.promptTokens + b.promptTokens,
      cacheHitTokens: a.cacheHitTokens + b.cacheHitTokens,
      cacheMissTokens: a.cacheMissTokens + b.cacheMissTokens,
      completionTokens: a.completionTokens + b.completionTokens,
      reasoningTokens: a.reasoningTokens + b.reasoningTokens,
      searchCalls: a.searchCalls + b.searchCalls,
      fetchCalls: a.fetchCalls + b.fetchCalls
    }
  }
}

/** 高峰时段价格：缓存命中输入、缓存未命中输入、输出（元 / 百万 tokens）。 */
export interface AiPricingRate {
  cacheHit: number
  cacheMiss: number
  output: number
}

const PRICE_SOURCE = 'DeepSeek 官方价格（api-docs.deepseek.com，2026-11）'
const FLASH: AiPricingRate = { cacheHit: 0.04, cacheMiss: 2.0, output: 8.0 }
const PRO: AiPricingRate = { cacheHit: 0.3, cacheMiss: 9.0, output: 27.0 }
const TOOL_CALL_YUAN = 0.005

/** 与 Java `TimeZone.getTimeZone("Asia/Shanghai")` 相同：按北京时间取星期与时刻。 */
const BEIJING_CLOCK = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Asia/Shanghai',
  weekday: 'short',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23'
})

function isPeak(atMillis: number): boolean {
  let weekday = ''
  let hour = 0
  let minute = 0
  for (const part of BEIJING_CLOCK.formatToParts(new Date(atMillis))) {
    if (part.type === 'weekday') weekday = part.value
    else if (part.type === 'hour') hour = Number(part.value)
    else if (part.type === 'minute') minute = Number(part.value)
  }
  if (weekday === 'Sat' || weekday === 'Sun') return false
  const minutes = hour * 60 + minute
  return (minutes >= 9 * 60 && minutes < 12 * 60) || (minutes >= 14 * 60 && minutes < 18 * 60)
}

function rateFor(model: string, isDeepSeek: boolean): AiPricingRate | null {
  if (!isDeepSeek) return null
  const m = model.toLowerCase().trim()
  if (m.includes('pro')) return PRO
  if (m.includes('flash') || m === 'deepseek-chat' || m === 'deepseek-reasoner') return FLASH
  return null
}

/** 估算费用（元）；未知价格返回 null。 */
function costYuan(model: string, isDeepSeek: boolean, usage: AiUsage, atMillis: number): number | null {
  const rate = rateFor(model, isDeepSeek)
  if (rate === null) return null
  const factor = isPeak(atMillis) ? 1.0 : 0.5
  // 服务未返回命中/未命中拆分时，全部按未命中计
  const hit = usage.cacheHitTokens
  const miss = usage.cacheHitTokens + usage.cacheMissTokens === 0 ? usage.promptTokens : usage.cacheMissTokens
  const tokens =
    ((hit * rate.cacheHit + miss * rate.cacheMiss + usage.completionTokens * rate.output) / 1_000_000.0) * factor
  const tools = (usage.searchCalls + usage.fetchCalls) * TOOL_CALL_YUAN
  return tokens + tools
}

/**
 * 按 DeepSeek 官方价格估算费用（元）。
 * 来源：https://api-docs.deepseek.com/zh-cn/quick_start/pricing （2026-11 查阅）。
 * - 价格单位：元 / 百万 tokens；空闲时段为高峰时段的一半。
 * - 高峰：北京时间周一至周五 9:00–12:00、14:00–18:00（法定节假日无法判断，按工作日处理）。
 * - Search / Fetch：各 5 元 / 1000 次成功请求。
 * 其他服务商没有内置价格，返回 null（界面只显示 token）。
 */
export const AiPricing = {
  PRICE_SOURCE,
  TOOL_CALL_YUAN,
  rateFor,
  isPeak,
  costYuan
}

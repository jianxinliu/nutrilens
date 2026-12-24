/* [INPUT]: 无外部依赖（纯函数）；常量数值与 AiImagePayload 的默认长边/质量约定保持一致 */
/* [OUTPUT]: 导出 RecognizePolicy（imageEncodingForCount、timeoutSpec、shouldRetry、friendlyNetworkError、MAX_RETRIES、RETRY_DELAY_MS 等） */
/* [POS]: core/ai 的看图识别超时、多图压缩、重试判定与友好错误文案策略；供 AiClient 与 AppModelScanning/AppModelMeal 共用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

export interface RecognizeImageEncoding {
  readonly maxSide: number
  readonly quality: number
}

export interface RecognizeTimeoutSpec {
  /** 等待首包或相邻分片的最大时间（读超时，流式有输出时自动续期）。 */
  readonly readMs: number
  /** 整次识别尝试的总时长上限，避免流极慢时无限挂起。 */
  readonly totalMs: number
}

const DEFAULT_IMAGE_SIDE = 1600
const DEFAULT_IMAGE_QUALITY = 0.88
const MAX_READ_TIMEOUT_MS = 45_000
const MAX_TOTAL_TIMEOUT_MS = 90_000
const MAX_RETRIES = 1
const RETRY_DELAY_MS = 800

/** 单图/双图保留高清晰度；3 张及以上适度缩小与压缩，降低多图或精细切块的上行体积。 */
function imageEncodingForCount(imageCount: number): RecognizeImageEncoding {
  if (imageCount <= 2) return { maxSide: DEFAULT_IMAGE_SIDE, quality: DEFAULT_IMAGE_QUALITY }
  if (imageCount <= 4) return { maxSide: 1440, quality: 0.82 }
  return { maxSide: 1280, quality: 0.78 }
}

/**
 * 按基础超时与图片张数计算单片读超时与整次总超时。
 * 当调用方显式传入 < 1000ms 的极短超时（如单测）时保持原值，不强行拉长。
 */
function timeoutSpec(baseReadMs: number, imageCount: number): RecognizeTimeoutSpec {
  const safeBase = Math.max(1, Math.round(baseReadMs))
  if (safeBase < 1000) {
    return { readMs: safeBase, totalMs: safeBase }
  }
  const count = Math.max(1, Math.round(imageCount))
  const readMs = Math.min(MAX_READ_TIMEOUT_MS, Math.max(15_000, safeBase) + (count - 1) * 5_000)
  const totalMs = Math.min(
    MAX_TOTAL_TIMEOUT_MS,
    Math.max(readMs + 20_000, readMs + (count - 1) * 8_000 + 20_000)
  )
  return { readMs, totalMs }
}

/**
 * 判断是否属于浏览器 fetch 抛出的瞬时网络中断错误（如 Failed to fetch / Load failed / NetworkError）。
 */
function isTransientNetworkError(error: unknown): boolean {
  if (!(error instanceof Error)) return false
  if (error.name === 'TypeError') return true
  const msg = error.message.toLowerCase()
  return (
    msg.includes('failed to fetch') ||
    msg.includes('load failed') ||
    msg.includes('networkerror') ||
    msg.includes('network request failed') ||
    msg.includes('the internet connection appears to be offline')
  )
}

/**
 * 仅在尚未收到任何有效正文、且仍有重试额度时，对超时、408/429/5xx 或瞬时断流自动重试一次。
 */
function shouldRetry(params: {
  error: unknown
  receivedAnyContent: boolean
  attempt: number
  maxRetries: number
  isTimeout: boolean
  isRetryableHttp: boolean
}): boolean {
  if (params.receivedAnyContent || params.attempt >= params.maxRetries) return false
  if (params.isTimeout || params.isRetryableHttp) return true
  return isTransientNetworkError(params.error)
}

function formatTimeoutMessage(timeoutMs: number): string {
  if (timeoutMs < 1000) return `请求超时（${timeoutMs} ms）`
  const seconds = Math.round(timeoutMs / 1000)
  return `请求超时（已等待 ${seconds} 秒），可能是网络较慢或 AI 服务繁忙，请稍后重试`
}

function friendlyNetworkError(error: unknown): Error {
  if (isTransientNetworkError(error)) {
    return new Error('网络连接中断，请检查网络后重试')
  }
  return error instanceof Error ? error : new Error(String(error))
}

export const RecognizePolicy = {
  MAX_READ_TIMEOUT_MS,
  MAX_TOTAL_TIMEOUT_MS,
  MAX_RETRIES,
  RETRY_DELAY_MS,
  imageEncodingForCount,
  timeoutSpec,
  isTransientNetworkError,
  shouldRetry,
  formatTimeoutMessage,
  friendlyNetworkError
}

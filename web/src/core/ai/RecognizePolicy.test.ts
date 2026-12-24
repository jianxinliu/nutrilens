/* [INPUT]: 依赖 Vitest 与 ./RecognizePolicy */
/* [OUTPUT]: 覆盖多图编码档位、超时放宽与上限、短超时直通、可重试判定与友好错误文案 */
/* [POS]: core/ai 的 RecognizePolicy 纯函数单测 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { describe, expect, test } from 'vitest'
import { RecognizePolicy } from './RecognizePolicy'

describe('RecognizePolicy', () => {
  test('imageEncodingForCount：1-2 张保持高清晰，3 张及以上阶梯压缩', () => {
    expect(RecognizePolicy.imageEncodingForCount(1)).toEqual({ maxSide: 1600, quality: 0.88 })
    expect(RecognizePolicy.imageEncodingForCount(2)).toEqual({ maxSide: 1600, quality: 0.88 })
    expect(RecognizePolicy.imageEncodingForCount(3)).toEqual({ maxSide: 1440, quality: 0.82 })
    expect(RecognizePolicy.imageEncodingForCount(4)).toEqual({ maxSide: 1440, quality: 0.82 })
    expect(RecognizePolicy.imageEncodingForCount(6)).toEqual({ maxSide: 1280, quality: 0.78 })
  })

  test('timeoutSpec：按多图张数放宽并夹取上限，极短测试超时原样保留', () => {
    expect(RecognizePolicy.timeoutSpec(15, 1)).toEqual({ readMs: 15, totalMs: 15 })
    expect(RecognizePolicy.timeoutSpec(30_000, 1)).toEqual({ readMs: 30_000, totalMs: 50_000 })
    const multi = RecognizePolicy.timeoutSpec(30_000, 4)
    expect(multi.readMs).toBe(45_000)
    expect(multi.totalMs).toBeGreaterThan(50_000)
    expect(multi.totalMs).toBeLessThanOrEqual(RecognizePolicy.MAX_TOTAL_TIMEOUT_MS)

    const capped = RecognizePolicy.timeoutSpec(60_000, 10)
    expect(capped.readMs).toBe(RecognizePolicy.MAX_READ_TIMEOUT_MS)
    expect(capped.totalMs).toBe(RecognizePolicy.MAX_TOTAL_TIMEOUT_MS)
  })

  test('shouldRetry：仅在未收到正文前对超时、可重试 HTTP 与瞬时网络中断重试一次', () => {
    expect(
      RecognizePolicy.shouldRetry({
        error: new Error('timeout'),
        receivedAnyContent: false,
        attempt: 0,
        maxRetries: 1,
        isTimeout: true,
        isRetryableHttp: false
      })
    ).toBe(true)

    expect(
      RecognizePolicy.shouldRetry({
        error: new Error('HTTP 503'),
        receivedAnyContent: false,
        attempt: 0,
        maxRetries: 1,
        isTimeout: false,
        isRetryableHttp: true
      })
    ).toBe(true)

    expect(
      RecognizePolicy.shouldRetry({
        error: new TypeError('Failed to fetch'),
        receivedAnyContent: false,
        attempt: 0,
        maxRetries: 1,
        isTimeout: false,
        isRetryableHttp: false
      })
    ).toBe(true)

    // 已收到正文、额度用完或业务 401 不重试
    expect(
      RecognizePolicy.shouldRetry({
        error: new Error('timeout'),
        receivedAnyContent: true,
        attempt: 0,
        maxRetries: 1,
        isTimeout: true,
        isRetryableHttp: false
      })
    ).toBe(false)

    expect(
      RecognizePolicy.shouldRetry({
        error: new Error('timeout'),
        receivedAnyContent: false,
        attempt: 1,
        maxRetries: 1,
        isTimeout: true,
        isRetryableHttp: false
      })
    ).toBe(false)

    expect(
      RecognizePolicy.shouldRetry({
        error: new Error('HTTP 401：无效 Key'),
        receivedAnyContent: false,
        attempt: 0,
        maxRetries: 1,
        isTimeout: false,
        isRetryableHttp: false
      })
    ).toBe(false)
  })

  test('friendlyNetworkError 与 formatTimeoutMessage 输出可读中文', () => {
    expect(RecognizePolicy.formatTimeoutMessage(30_000)).toContain('30 秒')
    expect(RecognizePolicy.formatTimeoutMessage(15)).toBe('请求超时（15 ms）')
    expect(RecognizePolicy.friendlyNetworkError(new TypeError('Load failed')).message).toContain('网络连接中断')
    expect(RecognizePolicy.friendlyNetworkError(new Error('HTTP 401：无效 Key')).message).toBe('HTTP 401：无效 Key')
  })
})

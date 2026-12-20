import { describe, expect, test } from 'vitest'
import { StreamGuard } from './StreamGuard'

/** 回归 M3：被 max_tokens 截断或缺少结束标记时必须向上报告截断，不能当成完整回答。 */
describe('StreamGuard', () => {
  test('finish reason length is truncated', () => {
    expect(StreamGuard.isTruncated('length', true)).toBe(true)
  })

  test('normal stop with done marker is complete', () => {
    expect(StreamGuard.isTruncated('stop', true)).toBe(false)
  })

  test('missing done marker is truncated', () => {
    expect(StreamGuard.isTruncated('stop', false)).toBe(true)
  })

  test('empty finish reason without done marker is truncated', () => {
    expect(StreamGuard.isTruncated('', false)).toBe(true)
  })
})

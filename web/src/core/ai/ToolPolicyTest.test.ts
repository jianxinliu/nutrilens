import { describe, expect, test } from 'vitest'
import { ToolPolicy } from './ToolPolicy'

describe('ToolPolicy', () => {
  test('rounds below limit are normal', () => {
    expect(ToolPolicy.access(true, 0)).toBe(ToolPolicy.Access.NORMAL)
    expect(ToolPolicy.access(true, 3)).toBe(ToolPolicy.Access.NORMAL)
  })

  test('round at limit disables tool choice but still offers definitions', () => {
    expect(ToolPolicy.access(true, 4)).toBe(ToolPolicy.Access.DISABLED)
  })

  test('rounds beyond limit are unavailable so loop must stop', () => {
    expect(ToolPolicy.access(true, 5)).toBe(ToolPolicy.Access.UNAVAILABLE)
    expect(ToolPolicy.access(true, 99)).toBe(ToolPolicy.Access.UNAVAILABLE)
  })

  test('no tools at all is unavailable', () => {
    expect(ToolPolicy.access(false, 0)).toBe(ToolPolicy.Access.UNAVAILABLE)
  })

  test('unavailable round never executes a tool', () => {
    expect(
      ToolPolicy.decide(ToolPolicy.Access.UNAVAILABLE, 'web_search', new Set(['web_search']), false)
    ).toBeNull()
  })

  test('tool not offered in this request is refused', () => {
    // 例如联网搜索开关关闭时模型仍请求 web_search
    expect(
      ToolPolicy.decide(ToolPolicy.Access.NORMAL, 'web_search', new Set(['list_scans']), false)
    ).toBe(ToolPolicy.Run.REFUSE)
  })

  test('local tools run locally and remote tools run through the network', () => {
    expect(
      ToolPolicy.decide(ToolPolicy.Access.NORMAL, 'list_scans', new Set(['list_scans']), true)
    ).toBe(ToolPolicy.Run.LOCAL)
    expect(
      ToolPolicy.decide(ToolPolicy.Access.NORMAL, 'fetch_url', new Set(['fetch_url']), false)
    ).toBe(ToolPolicy.Run.REMOTE)
  })

  test('refused tool has a readable message', () => {
    const message = ToolPolicy.unavailableMessage('web_search')
    expect(message).toContain('web_search')
    expect(message).toContain('不可用')
  })
})

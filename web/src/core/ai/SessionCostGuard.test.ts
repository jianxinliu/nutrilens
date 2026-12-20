import { describe, expect, test } from 'vitest'
import { AI_THINKING, makeAiSettings } from '../data/AiSettings'
import { SessionCostGuard } from './SessionCostGuard'

describe('SessionCostGuard', () => {
  test('belowCap_noChange', () => {
    const g = new SessionCostGuard(0.8)
    g.addCost(0.2)
    const base = makeAiSettings({ webSearch: true, thinking: AI_THINKING.HIGH })
    const [cfg, note] = g.guard(base)
    expect(cfg).toBe(base)
    expect(note).toBeNull()
    expect(g.didDegradeWeb()).toBe(false)
  })

  test('atSoftCap_disablesWebSearch', () => {
    const g = new SessionCostGuard(0.8)
    g.addCost(0.85)
    const [cfg, note] = g.guard(makeAiSettings({ webSearch: true, thinking: AI_THINKING.HIGH }))
    expect(cfg.webSearch).toBe(false)
    expect(cfg.thinking).toBe(AI_THINKING.HIGH)
    expect(note).not.toBeNull()
    expect(note!).toContain('关闭联网')
    expect(g.didDegradeWeb()).toBe(true)
  })

  test('atHighCap_alsoLowersThinking', () => {
    const g = new SessionCostGuard(0.8)
    g.addCost(1.3) // >= 0.80 * 1.5
    const [cfg, note] = g.guard(makeAiSettings({ webSearch: true, thinking: AI_THINKING.MAX }))
    expect(cfg.webSearch).toBe(false)
    expect(cfg.thinking).toBe(AI_THINKING.LOW)
    expect(note!).toContain('思考强度')
    expect(g.didDegradeThinking()).toBe(true)
  })

  test('clear_resetsSpentAndFlags', () => {
    const g = new SessionCostGuard(0.5)
    g.addCost(1.0)
    g.guard(makeAiSettings({ webSearch: true, thinking: AI_THINKING.HIGH }))
    g.clear()
    expect(g.spent()).toBeCloseTo(0.0, 9)
    const [cfg, note] = g.guard(makeAiSettings({ webSearch: true, thinking: AI_THINKING.HIGH }))
    expect(cfg.webSearch).toBe(true)
    expect(note).toBeNull()
  })
})

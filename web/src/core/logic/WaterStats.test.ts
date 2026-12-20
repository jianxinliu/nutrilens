/**
 * [INPUT]: 依赖 ./WaterStats 与 ../data/Entities
 * [OUTPUT]: 验证饮水按天累加与默认值（对应 Android WaterStatsTest）
 * [POS]: WaterStats 的 3 个用例
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import type { WaterEntity } from '../data/Entities'
import { WaterStats } from './WaterStats'

function water(at: number, ml: number): WaterEntity {
  return { id: at, at, ml }
}

describe('WaterStats', () => {
  test('emptyIsZero', () => {
    expect(WaterStats.totalMl([])).toBe(0)
  })

  test('sumsAllEntries', () => {
    expect(WaterStats.totalMl([water(1, 250), water(2, 500)])).toBe(750)
  })

  test('defaultsAreSane', () => {
    expect(WaterStats.DEFAULT_CUP_ML).toBe(250)
    expect(WaterStats.DEFAULT_GOAL_ML).toBe(2000)
  })
})

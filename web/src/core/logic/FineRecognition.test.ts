import { describe, expect, test } from 'vitest'
import { FineRecognition, FINE_RECOGNITION_OVERLAP, planFineCrops } from './FineRecognition'

describe('FineRecognition', () => {
  test('wideImageSplitsLeftRightWithOverlap', () => {
    const plan = planFineCrops(1000, 600)
    expect(plan).toHaveLength(2)
    expect(plan[0].right).toBeGreaterThan(0.5)
    expect(plan[1].left).toBeLessThan(0.5)
    expect(plan[0].left).toBe(0)
    expect(plan[1].right).toBe(1)
    // 重叠宽度应接近 OVERLAP
    expect(plan[0].right - plan[1].left).toBeCloseTo(FINE_RECOGNITION_OVERLAP, 4)
  })

  test('tallImageSplitsTopBottom', () => {
    const plan = planFineCrops(600, 1000)
    expect(plan).toHaveLength(2)
    expect(plan[0].bottom).toBeGreaterThan(0.5)
    expect(plan[1].top).toBeLessThan(0.5)
    expect(plan[0].top).toBe(0)
    expect(plan[1].bottom).toBe(1)
  })

  test('invalidSizeReturnsEmpty', () => {
    expect(planFineCrops(0, 100)).toHaveLength(0)
    expect(FineRecognition.plan(1000, 600)).toHaveLength(2)
  })
})

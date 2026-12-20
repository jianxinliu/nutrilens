import { describe, expect, test } from 'vitest'
import { BodyMetricKind, BodyMetrics, type BodyMetricReading } from './BodyMetrics'

function reading(kind: BodyMetricKind, v: number, second: number | null = null, at = 0): BodyMetricReading {
  return { id: 1, kind, value: v, second, at, note: '' }
}

describe('BodyMetrics', () => {
  test('blood pressure bands', () => {
    expect(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 118.0, 76.0)).toContain('参考范围')
    expect(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 135.0, 86.0)).toContain('略高')
    expect(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 150.0, 95.0)).toContain('偏高')
    expect(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 85.0, 55.0)).toContain('偏低')
    expect(BodyMetrics.interpret(BodyMetricKind.BLOOD_PRESSURE, 120.0, null)).toContain('舒张压')
  })

  test('glucose and uric bands', () => {
    expect(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 3.5)).toContain('偏低')
    expect(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 5.4)).toContain('参考范围')
    expect(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 6.8)).toContain('复查')
    expect(BodyMetrics.interpret(BodyMetricKind.GLUCOSE, 8.2)).toContain('就医')
    expect(BodyMetrics.interpret(BodyMetricKind.URIC, 380.0)).toContain('参考范围')
    expect(BodyMetrics.interpret(BodyMetricKind.URIC, 480.0)).toContain('高于常用参考')
  })

  test('waist bands', () => {
    expect(BodyMetrics.interpret(BodyMetricKind.WAIST, 78.0)).toContain('参考范围')
    expect(BodyMetrics.interpret(BodyMetricKind.WAIST, 87.0)).toContain('接近常用上限')
    expect(BodyMetrics.interpret(BodyMetricKind.WAIST, 95.0)).toContain('高于常用参考')
  })

  test('change compares last two readings', () => {
    const a = reading(BodyMetricKind.WEIGHT, 70.0)
    const b = reading(BodyMetricKind.WEIGHT, 69.5)
    expect(BodyMetrics.change(BodyMetricKind.WEIGHT, b, a)).toBe('较上次 -0.5 kg')
    expect(BodyMetrics.change(BodyMetricKind.WEIGHT, a, reading(BodyMetricKind.WEIGHT, 70.0))).toBe('与上次持平')
    expect(BodyMetrics.change(BodyMetricKind.WEIGHT, a, null)).toBeNull()
    expect(BodyMetrics.change(BodyMetricKind.WEIGHT, a, reading(BodyMetricKind.WAIST, 80.0))).toBeNull()
  })

  test('blood pressure change uses both numbers', () => {
    const a = reading(BodyMetricKind.BLOOD_PRESSURE, 130.0, 85.0)
    const b = reading(BodyMetricKind.BLOOD_PRESSURE, 126.0, 82.0)
    expect(BodyMetrics.change(BodyMetricKind.BLOOD_PRESSURE, b, a)).toBe('较上次 -4/-3 mmHg')
  })

  test('kind key round trip', () => {
    for (const kind of BodyMetricKind.entries) {
      expect(BodyMetricKind.fromKey(kind)).toBe(kind)
    }
    expect(BodyMetricKind.fromKey('unknown')).toBeNull()
  })
})

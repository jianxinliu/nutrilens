import { describe, expect, test } from 'vitest'
import { GlycemicLookup } from './GlycemicLookup'

describe('GlycemicLookup', () => {
  test('parses verified entry', () => {
    const json = `{"found":true,"name":"肠粉","category":"谷类主食","gi":78,"note":"米浆蒸制","source":"中国食物成分表（标准版）GI 附表"}`
    const r = GlycemicLookup.parse(json)!
    expect(r.name).toBe('肠粉')
    expect(r.category).toBe('谷类主食')
    expect(r.gi).toBeCloseTo(78.0, 3)
    expect(r.source).toBe('中国食物成分表（标准版）GI 附表')
  })

  test('rejects entry without source', () => {
    expect(GlycemicLookup.parse(`{"found":true,"name":"肠粉","category":"谷类主食","gi":78,"source":""}`)).toBeNull()
  })

  test('rejects not found and out of range', () => {
    expect(GlycemicLookup.parse(`{"found":false}`)).toBeNull()
    expect(GlycemicLookup.parse(`{"found":true,"name":"肠粉","gi":-3,"source":"表"}`)).toBeNull()
    expect(GlycemicLookup.parse(`{"found":true,"name":"肠粉","gi":140,"source":"表"}`)).toBeNull()
  })

  test('unknown category falls back to other', () => {
    const r = GlycemicLookup.parse(`{"found":true,"name":"肠粉","category":"小吃","gi":"78","source":"表"}`)!
    expect(r.category).toBe('其他')
    expect(r.gi).toBeCloseTo(78.0, 3)
  })
})

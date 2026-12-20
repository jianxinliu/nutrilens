import { describe, expect, test } from 'vitest'
import { Analyzer } from './Analyzer'
import { LabelParser } from './LabelParser'

/**
 * GB 28050 强制标示项（能量、蛋白质、脂肪、碳水化合物、钠）覆盖率对综合判定的影响。
 * 核心约束：缺 2 项及以上时不能给健康结论；只缺 1 项时结论需标明基于部分数据。
 */
describe('CoreCoverage', () => {
  const analyze = (text: string) => Analyzer.analyze(LabelParser.parse(text))

  test('missingCoreNutrients_keepsGbOrder', () => {
    const missing = Analyzer.missingCoreNutrients({ protein: 8.0 })
    expect(missing).toEqual(['能量', '脂肪', '碳水化合物', '钠'])
  })

  test('onlyOneRowRead_noHealthVerdict', () => {
    const a = analyze([
      '营养成分表',
      '项目 每100g NRV%',
      '蛋白质 8.0g 13%'
    ].join('\n'))
    expect(a.verdict.level).toBe('unknown')
    expect(a.verdict.title).toBe('信息不完整')
    expect(a.verdict.missingCore.length, a.verdict.missingCore.join(',')).toBe(4)
    expect(a.verdict.missingCore).toContain('能量')
    expect(a.verdict.summary).toContain('标签可能没读全')
    expect(a.verdict.summary).toContain('重拍或手动输入')
    expect(a.verdict.summary).not.toContain('比较均衡')
  })

  test('missingOneCoreItem_keepsVerdictButMarksPartial', () => {
    // 缺钠：其余 4 项齐全且数值温和，按原规则应为 good，但必须标明基于部分数据。
    const a = analyze([
      '营养成分表',
      '项目 每100g NRV%',
      '能量 800kJ 10%',
      '蛋白质 5.0g 8%',
      '脂肪 2.0g 3%',
      '碳水化合物 20.0g 7%'
    ].join('\n'))
    expect(a.verdict.missingCore).toEqual(['钠'])
    expect(a.verdict.partial).toBe(true)
    expect(a.verdict.level).toBe('good')
    expect(a.verdict.summary).toContain('基于部分数据')
    expect(a.verdict.summary).toContain('钠')
  })

  test('missingTwoCoreItems_noHealthVerdict', () => {
    // 缺蛋白质与钠：即使剩下的指标都正常，也不能判为「比较均衡」。
    const a = analyze([
      '营养成分表',
      '项目 每100g NRV%',
      '能量 900kJ 11%',
      '脂肪 3.0g 5%',
      '碳水化合物 25.0g 8%'
    ].join('\n'))
    expect(a.verdict.level).toBe('unknown')
    expect(a.verdict.title).toBe('信息不完整')
    expect(a.verdict.missingCore).toEqual(['蛋白质', '钠'])
    expect(a.verdict.summary).toContain('蛋白质')
    expect(a.verdict.summary).toContain('钠')
    expect(a.verdict.partial, '缺 2 项不给部分数据结论').toBe(false)
  })

  test('allFiveCoreItems_existingVerdictUnchanged', () => {
    const a = analyze([
      '营养成分表',
      '项目 每100g NRV%',
      '能量 400kJ 5%',
      '蛋白质 3.0g 5%',
      '脂肪 1.0g 2%',
      '碳水化合物 15.0g 5%',
      '钠 50mg 3%'
    ].join('\n'))
    expect(a.verdict.missingCore).toEqual([])
    expect(a.verdict.partial).toBe(false)
    expect(a.verdict.level).toBe('good')
    expect(a.verdict.title).toBe('比较均衡')
    expect(a.verdict.summary).not.toContain('基于部分数据')
  })

  test('nothingRead_reportsUnableToEvaluate', () => {
    const a = analyze('配料：小麦粉、食用盐')
    expect(a.verdict.level).toBe('unknown')
    expect(a.verdict.title).toBe('无法评估')
    expect(a.verdict.missingCore.length, a.verdict.missingCore.join(',')).toBe(5)
    expect(a.verdict.summary).toContain('未识别到有效营养数据')
  })
})

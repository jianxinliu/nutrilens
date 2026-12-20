import { describe, expect, test } from 'vitest'
import { Analyzer } from '../engine/Analyzer'
import { IngredientParser } from '../engine/IngredientParser'
import { LabelParser } from '../engine/LabelParser'
import { LabelSamples } from './LabelSamples'

/**
 * 预置示例的文本必须能走通真实解析链路：
 * 未配置模型时，App 会用这些文本在本地解析出示例结果。
 */
describe('LabelSamples', () => {
  test('nutritionSamplesParseOk', () => {
    LabelSamples.all
      .filter((s) => !s.ingredient)
      .forEach((sample) => {
        const analysis = Analyzer.analyze(LabelParser.parse(sample.text))
        expect(analysis.ok, `示例「${sample.title}」应能解析出营养成分`).toBe(true)
        expect(analysis.per100['energy'], `示例「${sample.title}」应解析出能量`).toBeDefined()
      })
  })

  test('ingredientSampleParsesOk', () => {
    LabelSamples.all
      .filter((s) => s.ingredient)
      .forEach((sample) => {
        const analysis = IngredientParser.parse(sample.text)
        expect(analysis.ok, `示例「${sample.title}」应能解析出配料`).toBe(true)
        expect(analysis.items.length, `示例「${sample.title}」应识别出至少 3 种配料`).toBeGreaterThanOrEqual(3)
      })
  })

  /** 结论随包固化，但必须与当前本地引擎一致，避免引擎更新后示例结论过期。 */
  test('bundledVerdictsAreCompleteAndMatchEngine', () => {
    LabelSamples.all.forEach((s) => {
      expect(s.verdictLevel.trim().length > 0 && s.verdictTitle.trim().length > 0 && s.verdictSummary.trim().length > 0).toBe(true)
      if (s.ingredient) {
        const a = IngredientParser.parse(s.text)
        expect(a.verdictLevel).toBe(s.verdictLevel)
        expect(`配料 ${a.items.length} 项 · 添加剂 ${a.additives.length} 种`).toBe(s.subtitle)
      } else {
        const a = Analyzer.analyze(LabelParser.parse(s.text))
        expect(a.verdict.level).toBe(s.verdictLevel)
        expect(a.verdict.title).toBe(s.verdictTitle)
        expect(Math.trunc(a.per100['energy'] ?? 0)).toBe(s.energyKJ)
      }
    })
  })

  test('everySampleHasBundledImageName', () => {
    LabelSamples.all.forEach((sample) => {
      expect(sample.asset.trim().length > 0).toBe(true)
      expect(sample.text.trim().length > 0).toBe(true)
    })
  })
})

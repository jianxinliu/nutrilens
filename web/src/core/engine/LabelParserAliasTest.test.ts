import { describe, expect, test } from 'vitest'
import { LabelParser } from './LabelParser'

describe('LabelParserAlias', () => {
  const header = [
    '营养成分表',
    '项目 每100g NRV%',
    '能量 1200kJ 14%',
    '蛋白质 6.5g 11%',
    '脂肪 4.0g 7%',
    '碳水化合物 12.0g 4%'
  ].join('\n')

  test('vitaminKLineIsNotTakenByPotassiumAlias', () => {
    // 「维生素K」里的 K 不能被钾的别名 k 命中，否则 25μg 会被换算成钾 0.025mg
    const p = LabelParser.parseNutritionLabel(
      header + '\n维生素K 25μg 31%\n钾 120mg 6%'
    )
    expect(p.nutrients['vitaminK'] ?? -1.0).toBeCloseTo(25.0, 3)
    expect(p.nutrients['potassium'] ?? -1.0).toBeCloseTo(120.0, 3)
  })

  test('shortAsciiAliasesStillMatchAtWordBoundary', () => {
    const p = LabelParser.parseNutritionLabel(header + '\nCa 800mg 100%\nFe 15mg 100%')
    expect(p.nutrients['calcium'] ?? -1.0).toBeCloseTo(800.0, 3)
    expect(p.nutrients['iron'] ?? -1.0).toBeCloseTo(15.0, 3)
  })

  test('potassiumOnItsOwnLineStillParses', () => {
    const p = LabelParser.parseNutritionLabel(header + '\nK 200mg 10%')
    expect(p.nutrients['potassium'] ?? -1.0).toBeCloseTo(200.0, 3)
  })
})

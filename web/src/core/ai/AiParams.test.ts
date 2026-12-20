import { describe, expect, test } from 'vitest'
import { AiParams } from './AiParams'
import { AiPurpose } from './AiModels'

describe('AiParams', () => {
  test('recognitionPurposesAreFullyDeterministic', () => {
    expect(AiParams.temperature(AiPurpose.RECOGNIZE_MEAL, 0.9)).toBe(0.0)
    expect(AiParams.temperature(AiPurpose.RECOGNIZE_PRODUCT, 0.9)).toBe(0.0)
    expect(AiParams.temperature(AiPurpose.LOOKUP_FOOD, 0.9)).toBe(0.0)
  })

  test('reviewStaysRestrained', () => {
    expect(AiParams.temperature(AiPurpose.REVIEW_MEAL, 0.9)).toBe(0.2)
    expect(AiParams.temperature(AiPurpose.REVIEW_DAY, 0.9)).toBe(0.2)
  })

  test('interpretationIsClampedToItsRange', () => {
    expect(AiParams.temperature(AiPurpose.CONSULT_NUTRITION, 0.0)).toBeCloseTo(0.2, 3)
    expect(AiParams.temperature(AiPurpose.CONSULT_INGREDIENTS, 1.5)).toBeCloseTo(0.4, 3)
  })

  test('generalConsultAllowsMoreVariation', () => {
    expect(AiParams.temperature(AiPurpose.CONSULT_GENERAL, 0.1)).toBeCloseTo(0.5, 3)
    expect(AiParams.temperature(AiPurpose.CONSULT_GENERAL, 0.9)).toBeCloseTo(0.9, 3)
  })

  test('unknownPurposeKeepsConfiguredValue', () => {
    expect(AiParams.temperature('something_else', 0.7)).toBe(0.7)
  })
})

import { describe, expect, test } from 'vitest'
import { ProductReview } from './ProductReview'
import { ProductInfo } from './ProductInfo'

describe('ProductReview', () => {
  test('userTextContainsProductFacts', () => {
    const text = ProductReview.userText(
      ProductInfo({
        name: '苏打饼干',
        manufacturer: '某厂',
        standardCode: 'GB/T 20980',
        netContent: '100g',
        shelfLife: '12个月',
        storage: '阴凉干燥'
      }),
      null,
      null,
      '',
      '小麦粉，植物油，食盐'
    )
    expect(text).toContain('苏打饼干')
    expect(text).toContain('某厂')
    expect(text).toContain('GB/T 20980')
    expect(text).toContain('小麦粉')
    expect(text).toContain('是否值得购买')
  })

  test('systemPromptForbidsDiagnosis', () => {
    expect(ProductReview.SYSTEM_PROMPT).toContain('不')
    expect(ProductReview.SYSTEM_PROMPT).toContain('值得买')
  })
})

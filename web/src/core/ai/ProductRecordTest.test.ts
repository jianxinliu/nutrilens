import { describe, expect, test } from 'vitest'
import { ProductRecord, decodeProductRecord, encodeProductRecord } from './ProductRecord'
import { ProductInfo } from './ProductInfo'

describe('ProductRecord', () => {
  test('roundTripsAllFieldsAndTexts', () => {
    const rec = ProductRecord({
      product: ProductInfo({
        name: '桃山皮月饼',
        manufacturer: '某某食品有限公司',
        standardCode: 'GB/T 20980',
        netContent: '60g',
        shelfLife: '90天',
        storage: '常温阴凉'
      }),
      nutritionText: '能量 1000kJ\n蛋白质 5g',
      ingredientsRaw: '白砂糖，小麦粉，植物油',
      review: '一般。糖偏高，偶尔吃即可。'
    })
    const back = decodeProductRecord(encodeProductRecord(rec))!
    expect(back.product).toEqual(rec.product)
    expect(back.nutritionText).toBe(rec.nutritionText)
    expect(back.ingredientsRaw).toBe(rec.ingredientsRaw)
    expect(back.review).toBe(rec.review)
  })

  test('legacyJsonWithoutReviewDecodesNull', () => {
    const legacy = `{"product":{"name":"纯牛奶","manufacturer":"","standardCode":"","netContent":"","shelfLife":"","storage":""},"nutritionText":"能量 100kJ","ingredientsRaw":"生牛乳"}`
    const back = decodeProductRecord(legacy)!
    expect(back.product.name).toBe('纯牛奶')
    expect(back.review).toBeNull()
    expect(encodeProductRecord(back).includes('"review"')).toBe(false)
  })

  test('blankReviewIsOmittedOnEncode', () => {
    const rec = ProductRecord({
      product: ProductInfo({ name: '纯牛奶', manufacturer: '', standardCode: '', netContent: '', shelfLife: '', storage: '' }),
      nutritionText: '能量 100kJ',
      ingredientsRaw: '生牛乳',
      review: '   '
    })
    expect(encodeProductRecord(rec).includes('"review"')).toBe(false)
    expect(decodeProductRecord(encodeProductRecord(rec))!.review).toBeNull()
  })

  test('reviewWithQuotesAndNewlinesRoundTrips', () => {
    const rec = ProductRecord({
      product: ProductInfo({ name: '薯片', manufacturer: '', standardCode: '', netContent: '', shelfLife: '', storage: '' }),
      nutritionText: '钠 600mg',
      ingredientsRaw: '马铃薯',
      review: '建议少买。\n含"植脂末"。'
    })
    const back = decodeProductRecord(encodeProductRecord(rec))!
    expect(back.review).toBe(rec.review)
    expect(encodeProductRecord(back).includes('review')).toBe(true)
  })

  test('malformedReturnsNull', () => {
    expect(decodeProductRecord('not json')).toBeNull()
  })
})

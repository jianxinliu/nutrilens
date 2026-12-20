import { describe, expect, test } from 'vitest'
import { allergyHitReason } from './AllergyAdvisor'

describe('AllergyAdvisor', () => {
  test('allergyMemoryFlagsMatchingFood', () => {
    const reason = allergyHitReason('花生米', '坚果零食', ['对花生过敏'])
    expect(reason).not.toBeNull()
    expect(reason).toContain('花生')
  })

  test('unrelatedFoodIsNotFlagged', () => {
    expect(allergyHitReason('米饭', '主食面点', ['对花生过敏'])).toBeNull()
  })

  test('multipleAvoidItemsSplitCorrectly', () => {
    expect(allergyHitReason('鸡蛋', '肉蛋水产', ['避开：牛奶、鸡蛋'])).not.toBeNull()
    expect(allergyHitReason('牛奶', '豆制品乳品', ['避开：牛奶、鸡蛋'])).not.toBeNull()
  })

  test('vegetarianMemoryFlagsMeatCategoryOnly', () => {
    expect(allergyHitReason('红烧肉', '肉蛋水产', ['素食'])).not.toBeNull()
    expect(allergyHitReason('青菜', '蔬菜', ['素食'])).toBeNull()
  })

  test('emptyMemoriesNeverFlag', () => {
    expect(allergyHitReason('花生', '坚果零食', [])).toBeNull()
  })

  test('blankFoodNameIsIgnored', () => {
    expect(allergyHitReason('  ', '蔬菜', ['对花生过敏'])).toBeNull()
  })
})

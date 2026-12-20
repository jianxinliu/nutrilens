import { describe, expect, test } from 'vitest'
import { LabelVision } from './LabelVision'

/** 产品名清洗规则：模型偶尔会把字段名、净含量、章节标题带进来。 */
describe('LabelVision', () => {
  test('clean_keepsNormalName', () => {
    expect(LabelVision.cleanProductName('桃山皮凤梨味月饼')).toBe('桃山皮凤梨味月饼')
  })

  test('clean_stripsFieldLabelAndNetWeight', () => {
    expect(LabelVision.cleanProductName('产品名称：歌帝梵黑巧克力 净含量：60克')).toBe('歌帝梵黑巧克力')
    expect(LabelVision.cleanProductName('品名: 酸种面包，规格 400g')).toBe('酸种面包')
  })

  test('clean_rejectsSectionHeadings', () => {
    expect(LabelVision.cleanProductName('营养成分表')).toBe('')
    expect(LabelVision.cleanProductName('配料表')).toBe('')
    expect(LabelVision.cleanProductName('  ')).toBe('')
    expect(LabelVision.cleanProductName('null')).toBe('')
    expect(LabelVision.cleanProductName(null)).toBe('')
  })

  test('clean_truncatesLongName', () => {
    const long = '超长产品名称'.repeat(10)
    expect(LabelVision.cleanProductName(long).length).toBe(30)
  })
})

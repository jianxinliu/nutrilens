import { describe, expect, test } from 'vitest'
import { Analyzer } from './Analyzer'
import { LabelParser } from './LabelParser'
import { hasSevereIssue } from './Models'

describe('LabelCheck', () => {
  const analyze = (text: string) => Analyzer.analyze(LabelParser.parse(text))

  const cocoa = [
    '营养成分表',
    '项目 每100克 NRV%',
    '能量 1484千焦 18%',
    '蛋白质 21.9克 36%',
    '脂肪 17.2克 29%',
    '碳水化合物 9.1克 3%',
    '膳食纤维 40.1克 160%',
    '钠 22毫克 1%',
    '钾 2635毫克 132%',
    '铁 29.8毫克 199%'
  ].join('\n')

  const beet = [
    '营养成分表',
    '项目 每100克 NRV%',
    '能量 1309千焦 16%',
    '蛋白质 12.0克 20%',
    '脂肪 0克 0%',
    '-饱和脂肪 0.4克 2%',
    '碳水化合物 56.9克 19%',
    '-糖 47.0克',
    '膳食纤维 17.2克 69%',
    '钠 959毫克 48%',
    '铁 8.2毫克 55%'
  ].join('\n')

  const godiva = [
    '营养成分表',
    '项目 每100克 NRV%',
    '能量 2411kJ 29%',
    '蛋白质 7.6g 13%',
    '脂肪 39.5g 66%',
    '饱和脂肪 21.0g 105%',
    '碳水化合物 47.9g 16%',
    '糖 40.2g',
    '钠 85mg 4%'
  ].join('\n')

  test('realLabels_noSevereIssues', () => {
    for (const [name, t] of [['cocoa', cocoa], ['beet', beet], ['godiva', godiva]] as const) {
      const r = analyze(t)
      expect(r.ok, name).toBe(true)
      expect(hasSevereIssue(r), `${name}: ${JSON.stringify(r.labelIssues)}`).toBe(false)
    }
  })

  test('lostDecimalPoint_isSevere', () => {
    // 脂肪 39.5 读成 395
    const r = analyze(godiva.replace('39.5g 66%', '395g 66%'))
    expect(hasSevereIssue(r), JSON.stringify(r.labelIssues)).toBe(true)
  })

  test('childGreaterThanParent_isSevere', () => {
    const r = analyze(beet.replace('-糖 47.0克', '-糖 470克'))
    expect(hasSevereIssue(r), JSON.stringify(r.labelIssues)).toBe(true)
  })

  test('wrongEnergy_isSevere', () => {
    // godiva 本地 OCR 实际出错：能量读成 8
    const r = analyze(godiva.replace('2411kJ 29%', '8kJ 29%'))
    expect(hasSevereIssue(r), JSON.stringify(r.labelIssues)).toBe(true)
  })

  test('nrvMismatch_reported', () => {
    const r = analyze(cocoa.replace('钠 22毫克 1%', '钠 2200毫克 1%'))
    expect(r.labelIssues.some((issue) => issue.message.includes('钠')), JSON.stringify(r.labelIssues)).toBe(true)
  })
})

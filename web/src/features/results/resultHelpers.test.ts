/* [INPUT]: 依赖 vitest 与同目录 resultHelpers 的纯函数 */
/* [OUTPUT]: 覆盖结果页判定映射、数值格式、每日上限、加工度徽章与综合判断结论槽位 */
/* [POS]: features/results 的 node 环境单测（无 DOM 依赖） */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import { describe, expect, it } from 'vitest'
import { StatusTone } from '../../ui/components/Components'
import {
  PRODUCT_DISCLAIMER,
  PRODUCT_REVIEW_FALLBACK,
  barWidth,
  bindingExtraText,
  conclusionSlot,
  displayReview,
  flagLabel,
  levelTone,
  pctText,
  processingBadge,
  riskLabel,
  riskTone,
  toneContainer,
  toneKey,
  trimNum,
  verdictMark,
} from './resultHelpers'

describe('tone helpers', () => {
  it('maps StatusTone to CSS keys and containers', () => {
    expect(toneKey(StatusTone.SUCCESS)).toBe('success')
    expect(toneKey(StatusTone.WARNING)).toBe('warning')
    expect(toneKey(StatusTone.DANGER)).toBe('danger')
    expect(toneKey(StatusTone.INFO)).toBe('info')
    expect(toneKey(StatusTone.NEUTRAL)).toBe('neutral')
    expect(toneContainer(StatusTone.NEUTRAL)).toBe('var(--surface-high)')
    expect(toneContainer(StatusTone.WARNING)).toBe('var(--warning-soft)')
  })
})

describe('verdict and flag mappings', () => {
  it('maps verdict levels to marks and tones', () => {
    expect(verdictMark('good')).toBe('优')
    expect(verdictMark('warn')).toBe('中')
    expect(verdictMark('bad')).toBe('差')
    expect(verdictMark('unknown')).toBe('—')
    expect(levelTone('good')).toBe(StatusTone.SUCCESS)
    expect(levelTone('warn')).toBe(StatusTone.WARNING)
    expect(levelTone('bad')).toBe(StatusTone.DANGER)
    expect(levelTone('info')).toBe(StatusTone.NEUTRAL)
  })

  it('maps ingredient flag levels', () => {
    expect(flagLabel('bad')).toBe('高')
    expect(flagLabel('warn')).toBe('注意')
    expect(flagLabel('good')).toBe('好')
    expect(flagLabel('info')).toBe('提示')
  })

  it('maps additive risk levels', () => {
    expect(riskTone('LOW')).toBe(StatusTone.SUCCESS)
    expect(riskTone('NOTE')).toBe(StatusTone.WARNING)
    expect(riskTone('CAUTION')).toBe(StatusTone.DANGER)
    expect(riskTone('other')).toBe(StatusTone.NEUTRAL)
    expect(riskLabel('LOW')).toBe('常规使用')
    expect(riskLabel('NOTE')).toBe('需要了解')
    expect(riskLabel('CAUTION')).toBe('特别留意')
    expect(riskLabel('other')).toBe('提示')
  })
})

describe('number and text formatting', () => {
  it('trims integer values and keeps one decimal otherwise', () => {
    expect(trimNum(100)).toBe('100')
    expect(trimNum(1.26)).toBe('1.3')
    expect(trimNum(0)).toBe('0')
  })

  it('clamps percentages and bars', () => {
    expect(pctText(120)).toBe('100.0%')
    expect(pctText(-4)).toBe('0.0%')
    expect(pctText(23.46)).toBe('23.5%')
    expect(barWidth(150)).toBe('100%')
    expect(barWidth(-1)).toBe('0%')
    expect(barWidth(Number.NaN)).toBe('0%')
  })

  it('strips Markdown bold and trims review text', () => {
    expect(displayReview('  **总体不错**，注意糖  ')).toBe('总体不错，注意糖')
    expect(displayReview(null)).toBe('')
    expect(displayReview('')).toBe('')
  })
})

describe('daily limit extra text', () => {
  it('adds servings text only when both values exist', () => {
    expect(bindingExtraText({ maxServings: 2.5, servingSize: 40.8 })).toBe(
      '（约 2.5 份，每份 40g）',
    )
    expect(bindingExtraText({ maxServings: null, servingSize: 40 })).toBe('')
    expect(bindingExtraText({ maxServings: 2, servingSize: null })).toBe('')
  })
})

describe('processing badge', () => {
  const group = (key: string, label: string) => ({ key, label })
  it('handles insufficient, ultra-processed, processed and minimal', () => {
    expect(processingBadge({ insufficient: true, group: group('3', '加工食品') })).toEqual({
      text: '无法判断',
      tone: StatusTone.NEUTRAL,
    })
    expect(processingBadge({ insufficient: false, group: group('4', '超加工食品') })).toEqual({
      text: '超加工食品',
      tone: StatusTone.WARNING,
    })
    expect(processingBadge({ insufficient: false, group: group('3', '加工食品') })).toEqual({
      text: '加工食品',
      tone: StatusTone.NEUTRAL,
    })
    expect(processingBadge({ insufficient: false, group: group('1', '未加工') })).toEqual({
      text: '未加工',
      tone: StatusTone.SUCCESS,
    })
  })
})

describe('conclusion slot', () => {
  const nutrition = { text: '需注意 ⚠️', level: 'warn' }
  const ingredients = { text: '配料较多', level: 'info' }

  it('reports loading and keeps local chips colored by level', () => {
    const slot = conclusionSlot({
      review: null,
      reviewLoading: true,
      nutrition,
      ingredients,
    })
    expect(slot.aiLeads).toBe(false)
    expect(slot.chips).toEqual([
      { text: '需注意', tone: StatusTone.WARNING },
      { text: '配料较多', tone: StatusTone.NEUTRAL },
    ])
  })

  it('keeps local chips when review is blank', () => {
    const slot = conclusionSlot({
      review: '   ',
      reviewLoading: false,
      nutrition,
      ingredients,
    })
    expect(slot.aiLeads).toBe(false)
    expect(slot.chips[0]).toEqual({ text: '需注意', tone: StatusTone.WARNING })
  })

  it('lets AI review lead with scoped neutral chips', () => {
    const slot = conclusionSlot({
      review: '**建议适量**',
      reviewLoading: false,
      nutrition,
      ingredients,
    })
    expect(slot.aiLeads).toBe(true)
    expect(slot.chips).toEqual([
      { text: '营养表：需注意', tone: StatusTone.NEUTRAL },
      { text: '配料：配料较多', tone: StatusTone.NEUTRAL },
    ])
  })

  it('works with only one local verdict', () => {
    const slot = conclusionSlot({
      review: null,
      reviewLoading: false,
      nutrition: null,
      ingredients,
    })
    expect(slot.aiLeads).toBe(false)
    expect(slot.chips).toEqual([{ text: '配料较多', tone: StatusTone.NEUTRAL }])
  })
})

describe('fixed product copy', () => {
  it('keeps the Android trust wording', () => {
    expect(PRODUCT_DISCLAIMER).toContain('仅供参考')
    expect(PRODUCT_REVIEW_FALLBACK).toBe('根据营养、配料、标准与厂家信息给出简短判断')
  })
})

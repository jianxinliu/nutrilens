/* [INPUT]: 依赖 ui/components 的 StatusTone 与 core/engine/Models 的 DailyLimit、core/data/ScanSessions 的 displayVerdictTitle */
/* [OUTPUT]: 导出判定颜色/文案映射、数值格式、综合判断结论槽位等纯函数 */
/* [POS]: features/results 的纯展示逻辑，供三个结果页复用并由 resultHelpers.test.ts 覆盖 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import { StatusTone } from '../../ui/components/Components'
import type { DailyLimit } from '../../core/engine/Models'
import { ScanSessions } from '../../core/data/ScanSessions'

export type ToneKey = 'success' | 'warning' | 'danger' | 'info' | 'neutral'

/** StatusTone → CSS 后缀。 */
export function toneKey(tone: StatusTone): ToneKey {
  return tone.toLowerCase() as ToneKey
}

/** 与 Android toneContainer 对齐：中性用表面色，其他用对应 soft 色。 */
export function toneContainer(tone: StatusTone): string {
  return tone === StatusTone.NEUTRAL ? 'var(--surface-high)' : `var(--${toneKey(tone)}-soft)`
}

/** 营养结论圆形徽章单字：good→优，warn→中，bad→差，其余 —。 */
export function verdictMark(level: string): string {
  switch (level) {
    case 'good':
      return '优'
    case 'warn':
      return '中'
    case 'bad':
      return '差'
    default:
      return '—'
  }
}

/** 营养结论等级 → 状态色；未知等级中性。 */
export function levelTone(level: string): StatusTone {
  switch (level) {
    case 'good':
      return StatusTone.SUCCESS
    case 'warn':
      return StatusTone.WARNING
    case 'bad':
      return StatusTone.DANGER
    default:
      return StatusTone.NEUTRAL
  }
}

/** 配料提示等级徽章文案：bad→高，warn→注意，good→好，其余→提示。 */
export function flagLabel(level: string): string {
  switch (level) {
    case 'bad':
      return '高'
    case 'warn':
      return '注意'
    case 'good':
      return '好'
    default:
      return '提示'
  }
}

/** 添加剂风险等级 → 状态色。 */
export function riskTone(risk: string): StatusTone {
  switch (risk) {
    case 'LOW':
      return StatusTone.SUCCESS
    case 'NOTE':
      return StatusTone.WARNING
    case 'CAUTION':
      return StatusTone.DANGER
    default:
      return StatusTone.NEUTRAL
  }
}

/** 添加剂风险等级 → 中文提示。 */
export function riskLabel(risk: string): string {
  switch (risk) {
    case 'LOW':
      return '常规使用'
    case 'NOTE':
      return '需要了解'
    case 'CAUTION':
      return '特别留意'
    default:
      return '提示'
  }
}

/** 整数值去小数，否则保留 1 位小数（对应 Android trimZero / fmtNum）。 */
export function trimNum(value: number): string {
  return Number.isInteger(value) ? String(value) : value.toFixed(1)
}

/** 供能比百分比显示，夹在 0–100 之间保留 1 位小数（对应 Android pctText）。 */
export function pctText(percent: number): string {
  const clamped = Math.max(0, Math.min(100, percent))
  return `${clamped.toFixed(1)}%`
}

/** 进度条宽度百分比，夹在 0–100 之间。 */
export function barWidth(percent: number): string {
  if (!Number.isFinite(percent)) return '0%'
  return `${Math.max(0, Math.min(100, percent))}%`
}

/** AI 解读正文去掉 Markdown 加粗标记并 trim（对应 Android replace("**", "")）。 */
export function displayReview(text: string | null | undefined): string {
  if (text == null) return ''
  return text.replace(/\*\*/g, '').trim()
}

/** 每日上限附带份数说明：份数/每份克数齐全才有。 */
export function bindingExtraText(limit: Pick<DailyLimit, 'maxServings' | 'servingSize'>): string {
  if (limit.maxServings == null || limit.servingSize == null) return ''
  return `（约 ${limit.maxServings.toFixed(1)} 份，每份 ${Math.trunc(limit.servingSize)}g）`
}

/** 加工度 Finding 的徽章文案与状态色。 */
export function processingBadge(finding: {
  insufficient: boolean
  group: { key: string; label: string }
}): { text: string; tone: StatusTone } {
  if (finding.insufficient) return { text: '无法判断', tone: StatusTone.NEUTRAL }
  if (finding.group.key === '4') return { text: finding.group.label, tone: StatusTone.WARNING }
  if (finding.group.key === '3') return { text: finding.group.label, tone: StatusTone.NEUTRAL }
  return { text: finding.group.label, tone: StatusTone.SUCCESS }
}

/** 综合判断芯片：营养结论与配料结论。 */
export interface VerdictChip {
  text: string
  level: string
}

export interface ConclusionChip {
  text: string
  tone: StatusTone
}

/**
 * 综合判断槽位（对应 Android conclusionSlot）：
 * AI 解读可用时由它领衔，营养/配料结论加作用域前缀并用中性色；
 * AI 未生成时先展示本地结论，颜色反映各自结论等级。
 */
export function conclusionSlot(input: {
  review: string | null | undefined
  reviewLoading: boolean
  nutrition: VerdictChip | null
  ingredients: VerdictChip | null
}): { aiLeads: boolean; chips: ConclusionChip[] } {
  const reviewText = displayReview(input.review)
  const aiLeads = !input.reviewLoading && reviewText.length > 0
  const entries: Array<{ scope: string; chip: VerdictChip }> = []
  if (input.nutrition) entries.push({ scope: '营养表', chip: input.nutrition })
  if (input.ingredients) entries.push({ scope: '配料', chip: input.ingredients })
  const chips = entries.map(({ scope, chip }) => {
    const title = ScanSessions.displayVerdictTitle(chip.text)
    return {
      text: aiLeads ? `${scope}：${title}` : title,
      tone: aiLeads ? StatusTone.NEUTRAL : levelTone(chip.level),
    }
  })
  return { aiLeads, chips }
}

/** 关键信息卡标题里的 AI 加载提示文案。 */
export const REVIEW_LOADING_TEXT = '正在综合分析营养、配料与执行标准…'

/** 产品结论卡未生成时的占位说明与声明（与 Android ProductResultScreen 一致）。 */
export const PRODUCT_REVIEW_FALLBACK = '根据营养、配料、标准与厂家信息给出简短判断'
export const PRODUCT_DISCLAIMER =
  '识别与解读仅供参考，不构成医疗或营养建议；数值以包装标示为准。'
export const SCIENCE_NOTE = [
  '食品添加剂的安全性要结合「是否允许使用、使用范围、实际摄入量、个人情况」一起看，不能抛开剂量谈毒性。',
  '本页只做配料表信息提示，不代表产品有害或不安全；合规使用仍需注意总体饮食和摄入量。',
].join('\n')

/* [INPUT]: 依赖 ../engine/Models 的 AnalysisResult、../engine/IngredientParser 的 IngredientAnalysis、../engine/FoodStandards 的 FoodStandardLibrary 与 fullCode */
/* [OUTPUT]: 导出 ProductReview（TIMEOUT_MS、MAX_TOKENS、SYSTEM_PROMPT、userText） */
/* [POS]: core/ai 的「这款值不值得买」综合解读提示词与用户文本，对应 Android app/ai/ProductReview.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AnalysisResult } from '../engine/Models'
import type { IngredientAnalysis } from '../engine/IngredientParser'
import { FoodStandardLibrary, fullCode } from '../engine/FoodStandards'
import type { ProductInfo } from './ProductInfo'

/**
 * 「这款值不值得买」的综合解读：把营养、配料、标准号与厂家信息交给模型，
 * 只做信息归纳与提示，不做疾病诊断、不给药物或剂量。
 */
const TIMEOUT_MS = 30_000
const MAX_TOKENS = 700

const SYSTEM_PROMPT = `你是食品信息助手，根据给出的营养、配料、产品标准与厂家信息，帮用户判断这款食品值不值得买。

## 要求
- 先给结论：值得买 / 一般 / 建议少买，再给 2–4 句理由，总长不超过 150 字。
- 必须综合营养、配料、添加剂、执行标准与厂家信息；某项缺失就跳过，不要编造。
- 指出最值得注意的 1–2 点（如钠/糖/饱和脂肪偏高、添加剂较多、含致敏物、标准号无法确认等）。
- 保持中立克制：不说「有毒/致癌/不能吃」，不下疾病诊断，不给药物或剂量。
- 有【标准要点】时，用一句话说明这类产品执行该标准意味着什么、同类怎么挑；不评价品牌，不给标准打分。
- 包装标明执行标准时顺带核对：先用【标准要点】看它属于哪类产品，再对照营养与配料；若指标或配料与所标标准明显不符（如标「纯牛奶/灭菌乳」却蛋白质很低、标婴幼儿食品却高糖高盐），用一句话提示「与所标标准可能不符，建议以包装原文为准核实」，不要说成违法或造假，也不要替监管部门下结论。
- 标准号在本地库没有、又无法核实时，直说「这个标准号我没有可靠信息」，不要猜测它的要求。
- 不用 Markdown 表格；数字用日常说法解释即可。`

function userText(
  product: ProductInfo,
  nutrition: AnalysisResult | null,
  ingredients: IngredientAnalysis | null,
  nutritionText: string,
  ingredientsRaw: string
): string {
  const out: string[] = []
  out.push('【产品信息】')
  out.push('名称：' + (product.name.trim() !== '' ? product.name : '未识别'))
  if (product.manufacturer.trim() !== '') out.push('生产厂家：' + product.manufacturer)
  if (product.standardCode.trim() !== '') out.push('执行标准：' + product.standardCode)
  if (product.standardCode.trim() !== '') {
    for (const d of FoodStandardLibrary.matchLabel(product.standardCode).slice(0, 2)) {
      out.push(`【标准要点】${fullCode(d)} ${d.title}（${d.kind}）：` + d.keyPoints.slice(0, 3).join('；'))
      if (d.howToPick.trim() !== '') out.push('同类怎么挑：' + d.howToPick)
    }
    const note = FoodStandardLibrary.enterpriseNote(product.standardCode)
    if (note !== null && note !== undefined) out.push(`【标准说明】${note}`)
  }
  if (product.netContent.trim() !== '') out.push('净含量：' + product.netContent)
  if (product.shelfLife.trim() !== '') out.push('保质期：' + product.shelfLife)
  if (product.storage.trim() !== '') out.push('贮存条件：' + product.storage)
  if (nutrition !== null) {
    out.push('【营养分析】' + nutrition.verdict.title + '：' + nutrition.verdict.summary)
    const top = nutrition.warnings
      .slice(0, 4)
      .map((w) => w.name + '-' + w.msg)
      .join('；')
    if (top.trim() !== '') out.push('营养提示：' + top)
  } else if (nutritionText.trim() !== '') {
    out.push('【营养成分原文】' + nutritionText.slice(0, 400))
  }
  if (ingredients !== null) {
    out.push('【配料分析】' + ingredients.verdictTitle + '：' + ingredients.verdictSummary)
    if (ingredients.additives.length > 0) {
      out.push('识别到添加剂：' + ingredients.additives.map((it) => it.name).join('、'))
    }
    const allergens = Object.keys(ingredients.insights.allergens)
    if (allergens.length > 0) out.push('致敏提示：' + allergens.join('、'))
    const flags = ingredients.insights.flags
      .slice(0, 3)
      .map((it) => it.title + '-' + it.detail)
      .join('；')
    if (flags.trim() !== '') out.push('配料提示：' + flags)
  } else if (ingredientsRaw.trim() !== '') {
    out.push('【配料原文】' + ingredientsRaw.slice(0, 400))
  }
  return out.join('\n') + '\n请据此给出是否值得购买的简短判断。'
}

export const ProductReview = {
  TIMEOUT_MS,
  MAX_TOKENS,
  SYSTEM_PROMPT,
  userText
}

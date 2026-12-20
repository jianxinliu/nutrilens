import { IngredientParser } from './IngredientParser'
import { NumericText } from './NumericText'
import { NUTRIENTS } from './NutritionData'

/**
 * 把视觉大模型读出的结构化标签（营养表逐行、配料原文）转换成标准文本，
 * 再交给 LabelParser / IngredientParser。这样 AI 识别和本地 OCR 共用同一套解析、单位换算和校验。
 */

function nutritionText(basis: string, rows: AiLabelText.Row[]): string {
  const lines: string[] = ['营养成分表', `项目 ${normalizeBasis(basis)} NRV%`]
  for (const r of rows) {
    const value = cleanNumber(r.value)
    if (value === null) continue
    const name = NUTRIENTS[r.key]?.name ?? cleanName(r.name)
    if (name.trim().length === 0) continue
    const unit = normalizeUnit(r.unit)
    const nrvNum = cleanNumber(r.nrv)
    const nrv = nrvNum !== null ? ` ${nrvNum}%` : ''
    lines.push(`${name} ${value}${unit}${nrv}`)
  }
  return lines.join('\n').trimEnd()
}

/** 配料原文 → 「配料：……」，原文已带标题时不重复加。 */
function ingredientText(raw: string): string {
  const t = raw.trim()
  if (t.length === 0) return ''
  return IngredientParser.hasHeader(t) ? t : `配料：${t}`
}

/** 「每100克」「每 100 毫升」「每份(30克)」「Per 100g」→ 解析器认识的写法。 */
function normalizeBasis(basis: string): string {
  const b = basis.replace(/\s+/g, '')
  const serving = /每份[（(]?(\d+(?:\.\d+)?)(g|克|ml|mL|毫升)/.exec(b)
  if (serving) {
    const u = ['ml', '毫升'].includes(serving[2].toLowerCase()) ? 'mL' : 'g'
    return `每份(${serving[1]}${u})`
  }
  if (b.includes('每份') || b.toLowerCase().includes('serving')) return '每份'
  if (/100(ml|毫升)/i.test(b)) return '每100mL'
  return '每100g'
}

function normalizeUnit(u: string): string {
  switch (u.trim().toLowerCase()) {
    case 'kj':
    case '千焦':
      return 'kJ'
    case 'kcal':
    case '千卡':
    case '大卡':
      return 'kcal'
    case 'g':
    case '克':
      return 'g'
    case 'mg':
    case '毫克':
      return 'mg'
    case 'μg':
    case 'µg':
    case 'ug':
    case 'mcg':
    case '微克':
      return 'μg'
    default:
      return u.trim()
  }
}

function cleanNumber(s: string): string | null {
  const m = /([<>≤≥]?)\s*(\d[\d.,]*)/.exec(s.trim())
  if (!m) return null
  const number = NumericText.normalize(m[2])
  if (number === null) return null
  return m[1] + number
}

/** 去掉英文翻译和行首符号：「- 能量 / Energy」→「能量」。 */
function cleanName(s: string): string {
  return s
    .replace(/[/(（].*$/g, '')
    .replace(/[A-Za-z].*$/g, '')
    .replace(/^[ \-—·•\t]+|[ \-—·•\t]+$/g, '')
}

export namespace AiLabelText {
  export interface Row {
    key: string
    name: string
    value: string
    unit: string
    nrv: string
  }
}

export const AiLabelText = { nutritionText, ingredientText, normalizeBasis }

/* [INPUT]: 依赖 ../engine/FoodStandards 的 FoodStandardLibrary（normalize/isValidCode）与 ./MiniJson */
/* [OUTPUT]: 导出 StandardLookup（TIMEOUT_MS、MAX_TOKENS、CATEGORIES、SYSTEM_PROMPT、userText、parse）、LookedUpStandard 接口与工厂 */
/* [POS]: core/ai 的食品标准 AI 补查提示词与 JSON 解析，对应 Android app/ai/StandardLookup.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { FoodStandardLibrary } from '../engine/FoodStandards'
import { MiniJson } from './MiniJson'

/**
 * 百科页本地搜不到时，让模型联网核对食品标准并返回结构化结果，再写入 custom_standard。
 * 只认公开权威目录与标准原文摘要；限值不确定时写进 pending，不编造。
 */
const TIMEOUT_MS = 60_000
const MAX_TOKENS = 1600

const CATEGORIES = [
  '标签与声称', '污染物与限量', '添加剂', '乳制品', '饮料', '粮油', '调味品',
  '肉蛋水产', '果蔬', '坚果零食', '婴幼儿食品', '特殊膳食', '其他'
]

const SYSTEM_PROMPT = `
你是中国食品标准资料助手。用户给出标准号或品类/产品名，请核对对应的食品标准并输出结构化 JSON。

要求：
- 只输出严格 JSON，不要解释、不要 Markdown 代码块。
- 结构：{"standards":[{"code":"GB/T 19266","year":"2008","title":"五常大米","category":"粮油","kind":"推荐性国家标准","scope":"适用于…","key_points":["具体限值或条件"],"grades":"","how_to_pick":"","related":["GB/T 1354"],"sources":["来源说明"],"pending":"不确定的部分"}]}
- code 必须是有效标准号（GB、GB/T、GBZ、NY/T、SB/T、DBS、Q/ 等）；不确定就不要硬造号。
- category 从这些里选一个：标签与声称、污染物与限量、添加剂、乳制品、饮料、粮油、调味品、肉蛋水产、果蔬、坚果零食、婴幼儿食品、特殊膳食、其他。
- key_points 写具体限值或条件（如「碎米率 ≤…%」），不要只写「应符合标准要求」。
- 限值没核实就放进 pending，并在 key_points 里标明「公开资料提及…（待核对）」；不要编造数值。
- 优先查官方或权威公开目录（国家标准全文公开系统、食品伙伴网目录、卫健委/市监总局公告）。
- 用户给品类名（如「五常大米」）时，找出最对应的那一条（如 GB/T 19266），最多返回 2 条；找不到返回 {"standards":[]}。
`

function userText(query: string): string {
  return `查询：${query}\n请核对对应食品标准，输出上面要求的 JSON。`
}

export interface LookedUpStandard {
  code: string
  year: string
  title: string
  category: string
  kind: string
  scope: string
  keyPoints: string[]
  grades: string
  howToPick: string
  related: string[]
  sources: string[]
  pending: string
}

type JsonObject = Record<string, unknown>

function asObject(v: unknown): JsonObject | null {
  return typeof v === 'object' && v !== null && !Array.isArray(v) ? (v as JsonObject) : null
}

function strList(v: unknown): string[] {
  if (Array.isArray(v)) {
    const out: string[] = []
    for (const it of v) {
      if (typeof it === 'string') {
        const t = it.trim()
        if (t !== '') out.push(t)
      }
    }
    return out
  }
  if (typeof v === 'string') {
    return v
      .split(/[；;\n]/)
      .map((it) => it.trim())
      .filter((it) => it !== '')
  }
  return []
}

function extractJsonObject(text: string): string {
  const start = text.indexOf('{')
  const end = text.lastIndexOf('}')
  return start >= 0 && end > start ? text.slice(start, end + 1) : text
}

function parse(text: string): LookedUpStandard[] {
  let parsed: unknown
  try {
    parsed = MiniJson.parse(extractJsonObject(text))
  } catch {
    return []
  }
  const root = asObject(parsed)
  if (root === null) return []
  const items = root['standards']
  if (!Array.isArray(items)) return []
  const out: LookedUpStandard[] = []
  for (const raw of items) {
    const m = asObject(raw)
    if (m === null) continue
    const rawCode = typeof m['code'] === 'string' ? m['code'].trim() : ''
    if (rawCode.trim() === '') continue
    // 先归一化再校验，容忍 GBT / GB / T 等写法
    const code = FoodStandardLibrary.normalize(rawCode)
    if (!FoodStandardLibrary.isValidCode(code)) continue
    const title = typeof m['title'] === 'string' ? m['title'].trim() : ''
    const scope = typeof m['scope'] === 'string' ? m['scope'].trim() : ''
    const category = typeof m['category'] === 'string' ? m['category'].trim() : ''
    if (title.trim() === '' || scope.trim() === '' || category.trim() === '') continue
    const rawKind = typeof m['kind'] === 'string' ? m['kind'].trim() : null
    out.push({
      code,
      year: typeof m['year'] === 'string' ? m['year'].trim() : '',
      title,
      category,
      kind: rawKind === null || rawKind === '' ? '国家标准' : rawKind,
      scope,
      keyPoints: strList(m['key_points']),
      grades: typeof m['grades'] === 'string' ? m['grades'].trim() : '',
      howToPick: typeof m['how_to_pick'] === 'string' ? m['how_to_pick'].trim() : '',
      related: strList(m['related']),
      sources: strList(m['sources']),
      pending: typeof m['pending'] === 'string' ? m['pending'].trim() : ''
    })
  }
  return out
}

export const StandardLookup = {
  TIMEOUT_MS,
  MAX_TOKENS,
  CATEGORIES,
  SYSTEM_PROMPT,
  userText,
  parse
}

/* [INPUT]: 依赖 ../engine/GlycemicIndex 的 categories/CATEGORY_OTHER 与 ./MiniJson */
/* [OUTPUT]: 导出 GlycemicLookup（TIMEOUT_MS、MAX_TOKENS、SYSTEM_PROMPT、userText、parse）、LookedUpGi 接口与工厂 */
/* [POS]: core/ai 的食物升糖指数 AI 补查提示词与 JSON 解析，对应 Android app/ai/GlycemicLookup.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { GlycemicIndex } from '../engine/GlycemicIndex'
import { MiniJson } from './MiniJson'

/**
 * 升糖指数页本地表查不到时，让模型联网核对 GI 并返回结构化结果，再写入 custom_gi。
 *
 * 只认公开权威来源（《中国食物成分表》GI 附表、中国营养学会/卫健委、国际 GI 表）；
 * 没有可靠来源就返回找不到，不用推测值填表。
 */
const TIMEOUT_MS = 60_000
const MAX_TOKENS = 900

const SYSTEM_PROMPT = `
你是食物升糖指数资料助手。用户给出一种食物名，请核对它的血糖生成指数（GI）并输出结构化 JSON。

要求：
- 只输出严格 JSON，不要解释、不要 Markdown 代码块。
- 结构：{"found":true,"name":"食物名","category":"品类","gi":72,"note":"做法/品种差异","source":"出处"}
- category 从这些里选一个：谷类主食、薯类、豆类、蔬菜、水果、坚果、乳类与甜品、饮料、混合餐、糖与蜂蜜、其他。
- gi 用 0–110 之间的数值。GI 分级：低 0<GI≤55、中 55<GI≤70、高 GI>70。
- source 写具体出处（如「中国食物成分表（标准版）GI 附表」「中国营养学会 T/CNSS 018—2023」）；没有出处就不要返回 found:true。
- 同种食物因做法/品种差异很大时，取最常见的做法，并在 note 里写清（如「煮」或「烤」）。
- 只能引用你能核对到的公开资料；查不到或数值不确定时返回 {"found":false}，不要猜测。
- 不评价某食物「健康/不健康」，只给 GI 参考值。
`

function userText(query: string): string {
  return `查询：${query.trim()}\n请核对它的 GI，输出上面要求的 JSON。`
}

export interface LookedUpGi {
  name: string
  category: string
  gi: number
  note: string
  source: string
}

type JsonObject = Record<string, unknown>

function asObject(v: unknown): JsonObject | null {
  return typeof v === 'object' && v !== null && !Array.isArray(v) ? (v as JsonObject) : null
}

function extractJsonObject(text: string): string {
  const start = text.indexOf('{')
  const end = text.lastIndexOf('}')
  return start >= 0 && end > start ? text.slice(start, end + 1) : text
}

/** 解析模型输出；品类不在内置列表时落到「其他」，缺名称/数值/来源直接丢弃。 */
function parse(text: string): LookedUpGi | null {
  let parsed: unknown
  try {
    parsed = MiniJson.parse(extractJsonObject(text))
  } catch {
    return null
  }
  const root = asObject(parsed)
  if (root === null) return null
  const found = typeof root['found'] === 'boolean' ? root['found'] : root['gi'] !== null && root['gi'] !== undefined
  if (!found) return null
  const name = typeof root['name'] === 'string' ? root['name'].trim() : ''
  if (name.trim() === '') return null
  const raw = root['gi']
  let gi: number
  if (typeof raw === 'number') gi = raw
  else if (typeof raw === 'string') {
    const t = raw.trim()
    if (t === '') return null
    const n = Number(t)
    if (Number.isNaN(n)) return null
    gi = n
  } else return null
  if (gi <= 0.0 || gi > 110.0) return null
  const source = typeof root['source'] === 'string' ? root['source'].trim() : ''
  if (source.trim() === '') return null
  const rawCategory = typeof root['category'] === 'string' ? root['category'].trim() : ''
  const category = GlycemicIndex.categories.includes(rawCategory) ? rawCategory : GlycemicIndex.CATEGORY_OTHER
  return {
    name,
    category,
    gi,
    note: typeof root['note'] === 'string' ? root['note'].trim() : '',
    source
  }
}

export const GlycemicLookup = {
  TIMEOUT_MS,
  MAX_TOKENS,
  SYSTEM_PROMPT,
  userText,
  parse
}

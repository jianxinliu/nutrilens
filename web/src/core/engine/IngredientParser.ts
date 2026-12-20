import { AdditiveLibrary, AdditiveRisk } from './Additives'
import type { Additive } from './Additives'
import { IngredientJudge } from './IngredientInsights'
import type { IngredientInsights } from './IngredientInsights'

/** 配料表中的一个条目（可能是单一配料，也可能是“食品添加剂（…）”这种组合）。 */
export interface IngredientItem {
  text: string
  additives: Additive[]
}

/** 配料表识别与添加剂匹配结果。 */
export interface IngredientAnalysis {
  ok: boolean
  rawText: string
  block: string
  items: IngredientItem[]
  additives: Additive[]
  notes: string[]
  verdictLevel: string
  verdictTitle: string
  verdictSummary: string
  /** 配料本身的判断：糖/油/盐排位、反式脂肪风险、甜味剂、致敏物质等。 */
  insights: IngredientInsights
}

/**
 * 配料表解析：
 * - 从 OCR 文本中找到“配料/配料表/原料/成分”段落；
 * - 按顶层顿号/逗号/分号拆分（保留括号内的组合，如“食品添加剂（苯甲酸钠、山梨酸钾）”）；
 * - 用 AdditiveLibrary 做长名优先匹配；
 * - 输出科学、克制的提示：只说明“识别到什么、常见于什么食品、需要留意什么”，
 *   不根据配料表推断“有毒/致癌/不能吃”。
 */

const HEADER = /^(配料表|配料|原料表|原料|成分|配料及成分)\s*[:：]?\s*/
const STOP =
  /^(营养成分表|营养成分|净含量|规格|保质期|生产日期|贮存条件|储存条件|贮存方法|食用方法|产品标准|执行标准|生产商|制造商|地址|电话|服务热线|过敏原|温馨提示|注意事项)$/

/** 带冒号的「配料：」可以出现在行中间（多栏包装 OCR 后会和其它栏拼在同一行）。 */
const HEADER_COLON =
  /(配\s*料\s*表|配\s*料|原\s*料\s*表|原\s*料|配料及成分|(?<!营养)成\s*分)\s*[:：]\s*/
/** OCR 漏掉冒号时（如「配料姜黄…」），只认行首。 */
const HEADER_LINE_START = /^(配\s*料\s*表|配\s*料|原\s*料\s*表|原\s*料)\s*/
/** 配料段之后常见的其它栏目，出现在行内任意位置都截断。 */
const STOP_ANY =
  /(营养成分表|营养成分|净含量|规格[:：]|保质期|生产日期|贮存|储存|食用方法|产品标准|执行标准|生产商|制造商|生产许可|地址[:：]|电话[:：]|服务热线|产品名称|产品类型|产地[:：]|温馨提示|注意事项|致敏物质|过敏原|原产国|原产地)/
/** 营养成分表数据行（多栏 OCR 会把它们拼到配料后面）。 */
const NUTRITION_ROW = /^(项目|能量|蛋白质|脂肪|碳水化合物|钠|NRV)/

const SPLIT_TAIL = /^料\s*表?\s*[:：]\s*/
const MAX_HEADERLESS_LINES = 6

function linesOf(s: string): string[] {
  return s.split(/\r\n|\n|\r/)
}

function parse(rawText: string): IngredientAnalysis {
  const block = extractBlock(rawText)
  const tokens = splitTopLevel(block)
    .map((it) => cleanToken(it))
    .filter((it) => it.trim().length > 0 && !isStopToken(it))

  const items: IngredientItem[] = []
  const additives = new Set<Additive>()
  for (const t of tokens) {
    // 单独一行“食品添加剂”不是具体配料，但保留为条目也无害；这里跳过纯标题。
    if (t === '食品添加剂' || t === '添加剂') continue
    const matched = AdditiveLibrary.findAllIn(t)
    items.push({ text: t, additives: matched })
    for (const m of matched) additives.add(m)
  }

  const notes: string[] = []
  for (const ad of additives) {
    if (ad.risk !== AdditiveRisk.LOW) {
      const who = ad.sensitiveGroups.length > 0 ? `（${ad.sensitiveGroups.join('、')}）` : ''
      notes.push(`${ad.name}${who}：${ad.safetyNote}`)
    }
  }

  const additiveList = [...additives]
  const caution = additiveList.filter((it) => it.risk === AdditiveRisk.CAUTION)
  const note = additiveList.filter((it) => it.risk === AdditiveRisk.NOTE)
  let level: string
  let title: string
  let summary: string
  if (caution.length > 0) {
    level = 'caution'
    title = '有需要特别留意的添加剂'
    summary =
      `共识别到 ${additiveList.length} 种食品添加剂，其中 ${caution.map((it) => it.name).join('、')} 需要结合个人情况留意。` +
      '这不等于产品有害：合规使用要同时看使用范围、实际添加量和个人敏感情况。'
  } else if (note.length > 0) {
    level = 'note'
    title = '有需要了解的添加剂'
    summary =
      `共识别到 ${additiveList.length} 种食品添加剂，其中 ${note.map((it) => it.name).join('、')} 有一些需要了解的信息。` +
      '是否适合你，取决于实际摄入量和个人情况；按 GB 2760 合规使用的产品通常风险较低。'
  } else if (additiveList.length > 0) {
    level = 'low'
    title = '识别到常见食品添加剂'
    summary =
      `共识别到 ${additiveList.length} 种常见食品添加剂。它们都在 GB 2760 的使用范围内管理；` +
      '但“合规”不等于“无限量安全”，日常仍应注意整体饮食结构和摄入量。'
  } else {
    level = 'unknown'
    title = '未识别到本库收录的食品添加剂'
    summary =
      '可能是产品确实未添加，也可能是 OCR 未识别完整，或该添加剂尚未收录。请以包装上的配料表原文为准。'
  }

  return {
    ok: items.length > 0,
    rawText,
    block,
    items,
    additives: additiveList,
    notes,
    verdictLevel: level,
    verdictTitle: title,
    verdictSummary: summary,
    insights: IngredientJudge.judge(items, additiveList)
  }
}

/** 用于 OCR 候选排序：配料条目越多、命中添加剂越多，越可能是正确转写。 */
function quickScore(text: string): number {
  if (text.trim().length === 0) return 0
  const block = extractBlock(text)
  const tokens = splitTopLevel(block)
    .map((it) => cleanToken(it))
    .filter((it) => it.trim().length > 0 && !isStopToken(it))
  if (tokens.length === 0) return 0
  // 找到「配料」标题是最强的信号：有标题的候选总是优先于没有标题的
  const header = hasHeader(text)
  let score = Math.min(tokens.filter((it) => it.length >= 2).length, header ? 12 : 3)
  score += AdditiveLibrary.findAllIn(block).length * 2
  if (header) score += 20
  return score
}

/** 是否找到了「配料」类标题（OCR 候选排序用）。 */
function hasHeader(text: string): boolean {
  const lines = linesOf(text).map((it) => it.trim())
  return (
    lines.some((it) => HEADER_COLON.test(it) || HEADER_LINE_START.test(it)) || splitHeaderLine(lines) >= 0
  )
}

const LONE_HEAD = /^[配原]$/

/** 返回「料：…」所在行号（其上一行或下一行是单独的「配」/「原」），没有则 -1。 */
function splitHeaderLine(lines: string[]): number {
  return lines.findIndex(
    (line, i) =>
      SPLIT_TAIL.test(line) && (LONE_HEAD.test(lines[i - 1] ?? '') || LONE_HEAD.test(lines[i + 1] ?? ''))
  )
}

function cutAtStop(s: string): [string, boolean] {
  const m = STOP_ANY.exec(s)
  if (!m) return [s, false]
  return [s.slice(0, m.index), true]
}

function extractBlock(raw: string): string {
  if (raw.trim().length === 0) return ''
  const normalized = raw.replaceAll('\u00A0', ' ').replaceAll('\r', '')
  const lines = normalized.split('\n').map((it) => it.trim())
  // 优先找带冒号的「配料：」，避免把「营养成分表」「配料只有甜菜根」之类误当成配料段起点
  let start = lines.findIndex((it) => HEADER_COLON.test(it))
  let first: string
  if (start >= 0) {
    const line = lines[start]
    const m = HEADER_COLON.exec(line)!
    first = line.slice(m.index + m[0].length)
  } else {
    start = lines.findIndex((it) => HEADER_LINE_START.test(it))
    if (start < 0) {
      // 拆字：「配」被 OCR 单独识别成一行，和「料：可可豆」相邻（顺序可能颠倒）。
      // 这种情况下相邻行的阅读顺序不可靠，只取这一行。
      const split = splitHeaderLine(lines)
      if (split >= 0) {
        const l = lines[split]
        const m = SPLIT_TAIL.exec(l)!
        return cutAtStop(l.slice(m.index + m[0].length))[0].trim()
      } else {
        // 没有「配料」标题：只有短文本（手动粘贴的配料表）才整段当配料，
        // 整张包装的 OCR 文本不能这么做，否则产品名、地址都会变成「配料」
        const nonBlank = lines.filter((it) => it.trim().length > 0).length
        return nonBlank <= MAX_HEADERLESS_LINES && !STOP_ANY.test(normalized) ? normalized.trim() : ''
      }
    } else {
      first = lines[start].replace(HEADER_LINE_START, '')
    }
  }
  const parts: string[] = []
  const [head, stopped] = cutAtStop(first)
  if (head.trim().length > 0) parts.push(head.trim())
  if (!stopped && !endsSentence(head)) {
    for (let i = start + 1; i < lines.length; i++) {
      const line = lines[i]
      if (line.trim().length === 0) continue
      if (NUTRITION_ROW.test(line) || VALUE_ONLY.test(line)) break
      const [part, hit] = cutAtStop(line)
      if (part.trim().length > 0) parts.push(part.trim())
      // 配料表以「。」结尾，后面是「水果馅：…」「产品中…添加量…」这类说明，不再并入
      if (hit || endsSentence(part)) break
    }
  }
  return joinWrapped(parts)
}

/** 只有数值/单位/百分比的行（按列重组时营养表单元格会混进来，如「18%」「1484干焦」）。 */
const VALUE_ONLY =
  /^[<>≤≥]?\s*\d+(?:[.,]\d+)?\s*(千焦|干焦|kJ|kcal|千卡|克|g|毫克|mg|微克|μg|%)?\s*(\d+(?:\.\d+)?\s*%)?$/i

function endsSentence(s: string): boolean {
  return s.trimEnd().endsWith('。')
}

/**
 * 包装上配料表是按栏宽换行的，换行常落在词中间（「特级初 / 榨橄榄油」「碳 / 酸氢钠」）。
 * 只要配料段用了分隔符，换行就不是分隔，把各行直接接上；
 * 一个分隔符都没有的（手工输入、每行一个配料）仍按行拆。
 */
function joinWrapped(parts: string[]): string {
  if (parts.length === 0) return ''
  const hasSep = parts.some((p) => [...p].some((ch) => '、,，;；'.includes(ch)))
  return (hasSep ? parts.join('') : parts.join('\n')).trim()
}

/** 只按顶层分隔符拆分，保留括号内的“食品添加剂（A、B）”结构。 */
function splitTopLevel(text: string): string[] {
  // OCR 常丢右括号（「菠萝丁(蜜饯、水、…」），不配对的左括号不计深度，否则后面整段会变成一个条目
  const unmatched = new Set<number>()
  {
    const stack: number[] = []
    for (let i = 0; i < text.length; i++) {
      const c = text[i]
      if (c === '（' || c === '(') stack.push(i)
      else if (c === '）' || c === ')') {
        if (stack.length > 0) stack.pop()
      }
    }
    for (const i of stack) unmatched.add(i)
  }
  const out: string[] = []
  let depth = 0
  let start = 0
  for (let i = 0; i < text.length; i++) {
    const c = text[i]
    if (c === '（' || c === '(') {
      if (!unmatched.has(i)) depth++
    } else if (c === '）' || c === ')') {
      if (depth > 0) depth--
    } else if (c === '、' || c === ',' || c === '，' || c === ';' || c === '；' || c === '\n') {
      if (depth === 0) {
        out.push(text.slice(start, i))
        start = i + 1
      }
    }
  }
  if (start < text.length) out.push(text.slice(start))
  return out
}

function cleanToken(s: string): string {
  let t = s.trim()
  t = t.replace(/^[\s·•\-—*\d.．、]+/, '')
  t = t.replace(/[\s。；;]+$/, '')
  return t.trim()
}

function isStopToken(t: string): boolean {
  return STOP.test(t) || t.startsWith('营养成分表')
}

export const IngredientParser = { parse, quickScore, hasHeader }

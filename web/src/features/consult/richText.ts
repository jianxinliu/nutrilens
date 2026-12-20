/**
 * [INPUT]: 模型回答里的自定义富文本标签（<chart>/<table>/<sources>/<badge>）与 Markdown 文本。
 * [OUTPUT]: 清洗后的 Markdown、富块 Token、表格/来源/图表 Spec 解析（对齐 Android RichBlocks.kt、ChartBlock.kt）。
 * [POS]: web/src/features/consult/richText.ts — 纯函数，无 DOM 依赖，可在 node 下单测。
 * [PROTOCOL]: 变更时更新本头部并同步 richText.test.ts。
 */
import { MiniJson } from '../../core/ai/MiniJson'

export interface TableSpec {
  title: string | null
  columns: string[]
  rows: string[][]
}

export interface SourceItem {
  title: string
  url: string
}

export interface ChartPoint {
  label: string
  value: number
  target: number | null
  colorKey: string
}

export type ChartKind = 'bars' | 'progress' | 'donut' | 'line' | 'stacked'

export interface ChartSpec {
  kind: ChartKind
  title: string | null
  unit: string
  points: ChartPoint[]
}

export const MAX_TABLE_COLUMNS = 4
export const MAX_TABLE_ROWS = 8
export const MAX_SOURCES = 4

/* ---------- 文本清洗 ---------- */

export function decodeEntities(raw: string): string {
  return raw
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;/gi, "'")
}

/**
 * 渲染层的兜底清洗：保留换行结构，去掉 HTML 标签与实体；
 * 表格单元用「·」分隔、块级结尾换行，避免标签消失后文字粘在一起。
 */
export function stripHtml(src: string): string {
  let t = src
  t = t.replace(/<\s*\/?\s*(?:td|th)\s*\/?\s*>/gi, ' · ')
  t = t.replace(/<\s*(?:br|\/tr|\/p|\/div|\/li)\s*\/?\s*>/gi, '\n')
  t = t.replace(/<[^>]{1,200}>/g, '')
  t = decodeEntities(t)
  t = t.replace(/\n{3,}/g, '\n\n')
  return t.trim()
}

/** 搜索结果的标题/站点偶尔带 HTML 高亮标签，来源列表展示前再洗一次。 */
export function plainSourceText(raw: string): string {
  if (raw.trim() === '') return ''
  let t = raw.replace(/<[^>]+>/g, '')
  t = decodeEntities(t)
  return t.replace(/\s+/g, ' ').trim()
}

/* ---------- 富块 Token ---------- */

export type RichToken =
  | { type: 'text'; text: string }
  | { type: 'chart'; json: string }
  | { type: 'table'; json: string }
  | { type: 'sources'; json: string }
  | { type: 'badge'; tone: string; text: string }

const RICH_TAG_PATTERN =
  '<chart>\\s*([\\s\\S]*?)<\\/chart>|<table>\\s*([\\s\\S]*?)<\\/table>|<sources>\\s*([\\s\\S]*?)<\\/sources>|<badge(?:\\s+tone="(\\w+)")?\\s*>([\\s\\S]*?)<\\/badge>'

/**
 * 流式渲染时，末尾尚未闭合的富块标签会直接暴露成尾部文字；
 * 找到第一个「只有开标签、没有闭标签」的富块起点，丢弃它之后的半截内容。
 */
export function truncateUnclosedRich(text: string): string {
  const re = /<(\/?)\s*(chart|table|sources|badge)(?:\s[^>]*)?>/g
  let depth = 0
  let start = -1
  let m: RegExpExecArray | null
  while ((m = re.exec(text)) !== null) {
    if (m[1] === '/') {
      depth = Math.max(0, depth - 1)
      if (depth === 0) start = -1
    } else {
      if (depth === 0) start = m.index
      depth += 1
    }
  }
  return depth > 0 && start >= 0 ? text.slice(0, start) : text
}

export function tokenizeRich(text: string): RichToken[] {
  const visible = truncateUnclosedRich(text)
  const out: RichToken[] = []
  const re = new RegExp(RICH_TAG_PATTERN, 'g')
  let lastIndex = 0
  let m: RegExpExecArray | null
  while ((m = re.exec(visible)) !== null) {
    if (m.index > lastIndex) out.push({ type: 'text', text: visible.slice(lastIndex, m.index) })
    if (m[1] !== undefined) {
      out.push({ type: 'chart', json: m[1].trim() })
    } else if (m[2] !== undefined) {
      out.push({ type: 'table', json: m[2].trim() })
    } else if (m[3] !== undefined) {
      out.push({ type: 'sources', json: m[3].trim() })
    } else if (m[5] !== undefined) {
      out.push({ type: 'badge', tone: (m[4] ?? '').trim(), text: m[5].trim() })
    }
    lastIndex = m.index + m[0].length
  }
  if (lastIndex < visible.length) out.push({ type: 'text', text: visible.slice(lastIndex) })
  return out
}

export type BadgeTone = 'neutral' | 'success' | 'warning' | 'danger' | 'info'

export function badgeTone(raw: string): BadgeTone {
  switch (raw.trim().toLowerCase()) {
    case 'success':
    case 'good':
      return 'success'
    case 'warn':
    case 'warning':
      return 'warning'
    case 'danger':
    case 'error':
    case 'bad':
      return 'danger'
    case 'info':
      return 'info'
    default:
      return 'neutral'
  }
}

/* ---------- 表格 ---------- */

function tableCellText(value: unknown): string {
  if (value === null || value === undefined) return ''
  if (typeof value === 'string') return value.trim()
  if (typeof value === 'number') return Number.isInteger(value) ? String(value) : String(value)
  return String(value)
}

export function parseTableSpec(json: string): TableSpec | null {
  let root: unknown
  try {
    root = MiniJson.parse(json)
  } catch {
    return null
  }
  if (root === null || typeof root !== 'object' || Array.isArray(root)) return null
  const obj = root as Record<string, unknown>
  const rawColumns = Array.isArray(obj.columns) ? obj.columns : null
  const columns = (rawColumns ?? []).map(tableCellText).filter((c) => c.trim() !== '').slice(0, MAX_TABLE_COLUMNS)
  if (columns.length === 0) return null
  if (!Array.isArray(obj.rows)) return null
  const rows = (obj.rows as unknown[])
    .filter((r): r is unknown[] => Array.isArray(r))
    .slice(0, MAX_TABLE_ROWS)
    .map((row) => columns.map((_, i) => tableCellText(row[i])))
  if (rows.length === 0) return null
  const rawTitle = typeof obj.title === 'string' ? obj.title.trim() : ''
  return { title: rawTitle || null, columns, rows }
}

/* ---------- 来源 ---------- */

function isHttpUrl(url: string): boolean {
  return url.startsWith('http://') || url.startsWith('https://')
}

/** 取主机名：去掉协议与路径，再去掉开头的 www.。 */
export function hostOf(url: string): string {
  const afterScheme = url.includes('://') ? url.slice(url.indexOf('://') + 3) : url
  const host = afterScheme.split('/')[0] ?? ''
  return host.replace(/^www\./, '')
}

export function parseSources(json: string): SourceItem[] {
  let root: unknown
  try {
    root = MiniJson.parse(json)
  } catch {
    return []
  }
  if (!Array.isArray(root)) return []
  const out: SourceItem[] = []
  for (const item of root) {
    if (out.length >= MAX_SOURCES) break
    if (item !== null && typeof item === 'object' && !Array.isArray(item)) {
      const obj = item as Record<string, unknown>
      const url = typeof obj.url === 'string' ? obj.url.trim() : ''
      if (!isHttpUrl(url)) continue
      const title = typeof obj.title === 'string' ? obj.title.trim() : ''
      out.push({ title: title || hostOf(url), url })
    } else if (typeof item === 'string') {
      const text = item.trim()
      const pipe = text.indexOf('|')
      const url = (pipe >= 0 ? text.slice(pipe + 1) : text).trim()
      if (!isHttpUrl(url)) continue
      const rawTitle = pipe >= 0 ? text.slice(0, pipe).trim() : ''
      out.push({ title: rawTitle || hostOf(url), url })
    }
  }
  return out
}

/* ---------- 图表 ---------- */

function normalizeChartKind(raw: string): ChartKind | null {
  switch (raw.trim().toLowerCase()) {
    case 'bars':
    case 'bar':
    case 'column':
    case 'columns':
    case '柱状':
    case '柱状图':
      return 'bars'
    case 'progress':
    case '进度':
    case '进度条':
      return 'progress'
    case 'donut':
    case 'pie':
    case 'ring':
    case '占比':
    case '环形':
    case '饼图':
      return 'donut'
    case 'line':
    case 'trend':
    case '折线':
    case '趋势':
    case '趋势图':
      return 'line'
    case 'stacked':
    case 'stack':
    case 'stackedbar':
    case '堆叠':
    case '堆叠条':
    case '构成':
      return 'stacked'
    default:
      return null
  }
}

function toFiniteNumber(v: unknown): number | null {
  if (typeof v === 'number') return Number.isFinite(v) ? v : null
  if (typeof v === 'string' && v.trim() !== '') {
    const n = Number(v.trim())
    return Number.isFinite(n) ? n : null
  }
  return null
}

export function parseChartSpec(json: string): ChartSpec | null {
  let root: unknown
  try {
    root = MiniJson.parse(json)
  } catch {
    return null
  }
  if (root === null || typeof root !== 'object' || Array.isArray(root)) return null
  const obj = root as Record<string, unknown>
  const kind = typeof obj.kind === 'string' ? normalizeChartKind(obj.kind) : null
  if (kind === null) return null
  if (!Array.isArray(obj.data)) return null
  const points: ChartPoint[] = []
  for (const raw of obj.data as unknown[]) {
    if (raw === null || typeof raw !== 'object' || Array.isArray(raw)) continue
    const item = raw as Record<string, unknown>
    const label = typeof item.label === 'string' ? item.label.trim() : ''
    if (label === '') continue
    const value = toFiniteNumber(item.value)
    if (value === null) continue
    const target = toFiniteNumber(item.target)
    const colorKey = typeof item.color === 'string' ? item.color.trim().toLowerCase() : ''
    points.push({ label, value, target, colorKey })
  }
  if (points.length === 0) return null
  const rawTitle = typeof obj.title === 'string' ? obj.title.trim() : ''
  const unit = typeof obj.unit === 'string' ? obj.unit.trim() : ''
  return { kind, title: rawTitle || null, unit, points }
}

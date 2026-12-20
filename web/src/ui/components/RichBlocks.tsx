/* [INPUT]: 依赖 core/ai/MiniJson、./Components 的 AppCard/StatusBadge 与 ./components.css 的富文本表格/来源样式 */
/* [OUTPUT]: 导出 TableSpecParser/SourcesParser 及 TableSpec/SourceItem 类型，TableBlock、SourcesBlock、InlineBadge */
/* [POS]: ui/components 的 AI 回答富文本块，对应 Android ui/components/RichBlocks.kt；解析并渲染 JSON 表格、来源与内联徽章 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { useState } from 'react'
import { MiniJson } from '../../core/ai/MiniJson'
import { AppCard, StatusBadge, StatusTone } from './Components'
import './components.css'

const MAX_COLUMNS = 4
const MAX_ROWS = 8
const MAX_SOURCES = 4

export interface TableSpec {
  title: string | null
  columns: string[]
  rows: string[][]
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function tableText(value: unknown): string {
  if (value == null) return ''
  if (typeof value === 'string') return value.trim()
  if (typeof value === 'number') return String(value)
  return String(value)
}

function parseTable(json: string): TableSpec | null {
  let root: unknown
  try {
    root = MiniJson.parse(json)
  } catch {
    return null
  }
  if (!isRecord(root) || !Array.isArray(root.columns)) return null
  const columns = root.columns
    .map((cell) => tableText(cell))
    .filter((cell) => cell.trim() !== '')
    .slice(0, MAX_COLUMNS)
  if (columns.length === 0 || !Array.isArray(root.rows)) return null

  const rows: string[][] = []
  for (const rawRow of root.rows) {
    if (!Array.isArray(rawRow)) continue
    rows.push(columns.map((_, index) => tableText(rawRow[index])))
    if (rows.length >= MAX_ROWS) break
  }
  if (rows.length === 0) return null
  const title = typeof root.title === 'string' ? root.title.trim() : ''
  return { title: title === '' ? null : title, columns, rows }
}

/** 对应 Android TableSpecParser：列最多 4、行最多 8；缺失单元格补空串。 */
export const TableSpecParser = {
  parse: parseTable,
}

export interface SourceItem {
  title: string
  url: string
}

function isHttp(url: string): boolean {
  return url.startsWith('http://') || url.startsWith('https://')
}

function hostOf(url: string): string {
  const separator = url.indexOf('://')
  const afterScheme = separator >= 0 ? url.slice(separator + 3) : url
  const slash = afterScheme.indexOf('/')
  const host = slash >= 0 ? afterScheme.slice(0, slash) : afterScheme
  return host.startsWith('www.') ? host.slice(4) : host
}

function parseSources(json: string): SourceItem[] {
  let root: unknown
  try {
    root = MiniJson.parse(json)
  } catch {
    return []
  }
  if (!Array.isArray(root)) return []
  const items: SourceItem[] = []
  for (const raw of root) {
    if (items.length >= MAX_SOURCES) break
    let url = ''
    let title = ''
    if (isRecord(raw)) {
      url = typeof raw.url === 'string' ? raw.url.trim() : ''
      title = typeof raw.title === 'string' ? raw.title.trim() : ''
    } else if (typeof raw === 'string') {
      const pipe = raw.indexOf('|')
      const rawUrl = pipe >= 0 ? raw.slice(pipe + 1) : raw
      url = rawUrl.trim()
      const rawTitle = pipe >= 0 ? raw.slice(0, pipe).trim() : ''
      title = rawTitle !== '' && pipe >= 0 ? rawTitle : ''
    } else {
      continue
    }
    if (!isHttp(url)) continue
    items.push({ title: title !== '' ? title : hostOf(url), url })
  }
  return items
}

/** 对应 Android SourcesParser：仅接受 http(s) 链接，title 缺失时用域名，最多 4 条。 */
export const SourcesParser = {
  parse: parseSources,
}

export interface TableBlockProps {
  spec: TableSpec
  className?: string
}

/** 小对比表：表头、等宽列与行间分隔线，支持窄屏换行。 */
export function TableBlock({ spec, className }: TableBlockProps) {
  return (
    <AppCard className={['nl-table', className].filter(Boolean).join(' ')}>
      {spec.title != null && <p className="nl-table__title">{spec.title}</p>}
      <div className="nl-table__scroll">
        <table className="nl-table__grid">
          <thead>
            <tr>
              {spec.columns.map((column, index) => (
                <th scope="col" key={`${column}-${index}`}>
                  {column}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {spec.rows.map((row, rowIndex) => (
              <tr key={rowIndex}>
                {row.map((cell, cellIndex) => (
                  <td key={cellIndex}>{cell}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </AppCard>
  )
}

export interface SourcesBlockProps {
  items: SourceItem[]
  className?: string
}

/** 可折叠来源列表：默认收起，仅渲染 http(s) 链接。 */
export function SourcesBlock({ items, className }: SourcesBlockProps) {
  const [expanded, setExpanded] = useState(false)
  const safeItems = items.filter((item) => isHttp(item.url))
  if (safeItems.length === 0) return null
  return (
    <div className={['nl-sources', className].filter(Boolean).join(' ')}>
      <button
        type="button"
        className="nl-sources__toggle nl-pressable"
        aria-expanded={expanded}
        onClick={() => setExpanded((value) => !value)}
      >
        {expanded ? '收起参考来源' : `参考来源（${safeItems.length}）`}
      </button>
      {expanded && (
        <div className="nl-sources__list">
          {safeItems.map((item, index) => (
            <a
              key={`${item.url}-${index}`}
              className="nl-sources__link"
              href={item.url}
              target="_blank"
              rel="noopener noreferrer"
            >
              · {item.title}
            </a>
          ))}
        </div>
      )}
    </div>
  )
}

export interface InlineBadgeProps {
  text: string
  tone: string
  className?: string
}

function inlineTone(tone: string): StatusTone {
  switch (tone.toLowerCase()) {
    case 'success':
    case 'good':
      return StatusTone.SUCCESS
    case 'warn':
    case 'warning':
      return StatusTone.WARNING
    case 'danger':
    case 'error':
    case 'bad':
      return StatusTone.DANGER
    case 'info':
      return StatusTone.INFO
    default:
      return StatusTone.NEUTRAL
  }
}

/** 内联结论徽章：把模型 tone 字符串映射到统一语义色。 */
export function InlineBadge({ text, tone, className }: InlineBadgeProps) {
  return <StatusBadge text={text} tone={inlineTone(tone)} className={className} />
}

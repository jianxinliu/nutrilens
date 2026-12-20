/**
 * [INPUT]: 模型回答里的自定义富文本标签（<chart>/<table>/<sources>/<badge>）与 Markdown 文本。
 * [OUTPUT]: 清洗后的 Markdown、把回答切成文本与富块 Token；富块 JSON 本身交给共享 UI 解析器。
 * [POS]: web/src/features/consult/richText.ts — 纯函数，无 DOM 依赖，可在 node 下单测。
 * [PROTOCOL]: 变更时更新本头部并同步 richText.test.ts。
 */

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

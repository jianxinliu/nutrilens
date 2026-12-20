/**
 * [INPUT]: 模型回答文本（含 <chart>/<table>/<sources>/<badge> 自定义富块与轻量 Markdown）。
 * [OUTPUT]: RichAnswer / MarkdownText：分词后复用共享 ChartBlock、TableBlock、SourcesBlock、InlineBadge。
 * [POS]: web/src/features/consult/ConsultRichText.tsx — 咨询页专属的 Markdown 渲染与富块汇总。
 * [PROTOCOL]: 分块与清洗逻辑在 richText.ts；改行为先补 richText.test.ts。
 */
import { useMemo } from 'react'
import type { ReactNode } from 'react'
import {
  ChartBlock,
  InlineBadge,
  SourcesBlock,
  SourcesParser,
  TableBlock,
  TableSpecParser,
} from '../../ui/components'
import { stripHtml, tokenizeRich } from './richText'
import type { RichToken } from './richText'

/* ---------- Markdown 行级渲染 ---------- */

type MdBlock =
  | { kind: 'heading'; text: string }
  | { kind: 'paragraph'; text: string }
  | { kind: 'bullet'; text: string; indent: number }
  | { kind: 'numbered'; marker: string; text: string }
  | { kind: 'quote'; text: string }
  | { kind: 'spacer' }

/** 把清洗后的文本按行拆成标题/列表/引用/段落，规则对齐 Android MarkdownText。 */
export function toMarkdownBlocks(clean: string): MdBlock[] {
  const blocks: MdBlock[] = []
  for (const rawLine of clean.split('\n')) {
    const line = rawLine.replace(/\s+$/, '')
    const trimmed = line.trim()
    if (trimmed === '') {
      blocks.push({ kind: 'spacer' })
      continue
    }
    if (/^#{1,6}\s*/.test(trimmed)) {
      blocks.push({ kind: 'heading', text: trimmed.replace(/^#{1,6}\s*/, '') })
      continue
    }
    if (trimmed.startsWith('【')) {
      const end = trimmed.indexOf('】')
      if (end > 0 && end <= 14) {
        blocks.push({ kind: 'heading', text: trimmed.slice(0, end + 1) })
        const rest = trimmed.slice(end + 1).trim()
        if (rest !== '') blocks.push({ kind: 'paragraph', text: rest })
        continue
      }
    }
    const leadingSpaces = /^ */.exec(line)?.[0].length ?? 0
    const bullet = /^[-*•]\s+/.exec(trimmed)
    if (bullet) {
      blocks.push({ kind: 'bullet', text: trimmed.slice(bullet[0].length), indent: leadingSpaces })
      continue
    }
    const numbered = /^(\d+)[.、)]\s*/.exec(trimmed)
    if (numbered) {
      blocks.push({ kind: 'numbered', marker: numbered[1]!, text: trimmed.slice(numbered[0].length) })
      continue
    }
    if (trimmed.startsWith('>')) {
      blocks.push({ kind: 'quote', text: trimmed.replace(/^>\s?/, '') })
      continue
    }
    if (/^[-*_]{3,}$/.test(trimmed)) {
      blocks.push({ kind: 'spacer' })
      continue
    }
    blocks.push({ kind: 'paragraph', text: trimmed })
  }
  return blocks
}

const INLINE_RE =
  /\*\*(.+?)\*\*|\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)|(https?:\/\/[\w\-./?=&%#:~+@!,;]+[\w/=#])|`([^`]+)`/g

function renderInline(text: string, keyPrefix: string): ReactNode[] {
  const out: ReactNode[] = []
  const re = new RegExp(INLINE_RE.source, 'g')
  let lastIndex = 0
  let m: RegExpExecArray | null
  while ((m = re.exec(text)) !== null) {
    if (m.index > lastIndex) out.push(text.slice(lastIndex, m.index))
    const key = `${keyPrefix}-${m.index}`
    if (m[1] !== undefined) {
      out.push(<strong key={key}>{m[1]}</strong>)
    } else if (m[2] !== undefined && m[3] !== undefined) {
      out.push(
        <a key={key} href={m[3]} target="_blank" rel="noopener noreferrer">
          {m[2]}
        </a>,
      )
    } else if (m[4] !== undefined) {
      out.push(
        <a key={key} href={m[4]} target="_blank" rel="noopener noreferrer">
          {m[4]}
        </a>,
      )
    } else if (m[5] !== undefined) {
      out.push(
        <code key={key} className="consult-inline-code">
          {m[5]}
        </code>,
      )
    }
    lastIndex = m.index + m[0].length
  }
  if (lastIndex < text.length) out.push(text.slice(lastIndex))
  return out
}

/** 轻量 Markdown 渲染：标题、列表、引用、「【小标题】正文」、粗体、链接、行内代码。 */
export function MarkdownText({ text }: { text: string }) {
  // 自定义富块已在上层分词，文本段各自清洗模型偶尔夹带的 HTML 标签（对齐 Android MarkdownText）。
  const blocks = useMemo(() => toMarkdownBlocks(stripHtml(text)), [text])
  return (
    <div className="consult-markdown">
      {blocks.map((b, i) => {
        switch (b.kind) {
          case 'heading':
            return (
              <p key={i} className="consult-md-heading">
                {renderInline(b.text, `h${i}`)}
              </p>
            )
          case 'bullet':
            return (
              <p key={i} className="consult-md-line" style={{ paddingLeft: `${4 + b.indent * 4}px` }}>
                <span className="consult-md-bullet">• </span>
                {renderInline(b.text, `b${i}`)}
              </p>
            )
          case 'numbered':
            return (
              <p key={i} className="consult-md-line">
                <span className="consult-md-number">{b.marker}. </span>
                {renderInline(b.text, `n${i}`)}
              </p>
            )
          case 'quote':
            return (
              <p key={i} className="consult-md-quote">
                {renderInline(b.text, `q${i}`)}
              </p>
            )
          case 'spacer':
            return <span key={i} className="consult-md-spacer" aria-hidden="true" />
          default:
            return (
              <p key={i} className="consult-md-line">
                {renderInline(b.text, `p${i}`)}
              </p>
            )
        }
      })}
    </div>
  )
}

/* ---------- 汇总富文本 ---------- */

/**
 * 回答正文：普通文本走轻量 Markdown；<chart>/<table>/<sources>/<badge> 交给共享 UI 富块渲染，
 * 解析失败的块直接丢弃，避免把坏 JSON 当正文显示。
 */
export function RichAnswer({ text }: { text: string }) {
  const tokens = useMemo<RichToken[]>(() => tokenizeRich(text), [text])
  return (
    <div className="consult-rich">
      {tokens.map((token, i) => {
        switch (token.type) {
          case 'text':
            if (token.text.trim() === '') return null
            return <MarkdownText key={i} text={token.text} />
          case 'chart':
            return <ChartBlock key={i} json={token.json} className="consult-rich-block" />
          case 'table': {
            const spec = TableSpecParser.parse(token.json)
            return spec ? <TableBlock key={i} spec={spec} className="consult-rich-block" /> : null
          }
          case 'sources': {
            const items = SourcesParser.parse(token.json)
            return items.length > 0 ? (
              <SourcesBlock key={i} items={items} className="consult-rich-block" />
            ) : null
          }
          case 'badge':
            return <InlineBadge key={i} text={token.text} tone={token.tone} className="consult-inline-badge" />
          default:
            return null
        }
      })}
    </div>
  )
}

/**
 * [INPUT]: 回答文本（可能含 <chart>/<table>/<sources>/<badge> 自定义富块与轻量 Markdown）。
 * [OUTPUT]: RichAnswer / MarkdownText / 图表 / 表格 / 来源 / 徽章组件；对齐 Android RichBlocks.kt 与 ChartBlock.kt。
 * [POS]: web/src/features/consult/ConsultRichText.tsx — 局部实现；main 合入 RichBlocks/ChartBlock 后替换。
 * [PROTOCOL]: 解析逻辑在 richText.ts，改行为先补 richText.test.ts。
 */
import { useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { AppCard, StatusBadge, StatusTone } from '../../ui/components/Components'
import {
  badgeTone,
  parseChartSpec,
  parseSources,
  parseTableSpec,
  tokenizeRich,
} from './richText'
import type { BadgeTone, ChartPoint, ChartSpec, RichToken, SourceItem, TableSpec } from './richText'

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
    const leadingSpaces = line.length - line.trimStart().length
    const bullet = /^[-*•]\s+/.exec(trimmed)
    if (bullet) {
      blocks.push({ kind: 'bullet', text: trimmed.slice(bullet[0].length), indent: Math.floor(leadingSpaces / 2) })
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
  const blocks = useMemo(() => toMarkdownBlocks(text), [text])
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

/* ---------- 表格 ---------- */

export function ConsultTableBlock({ spec }: { spec: TableSpec }) {
  return (
    <div className="consult-table-card nl-card">
      {spec.title && <div className="consult-block-title">{spec.title}</div>}
      <div className="consult-table-scroll">
        <table className="consult-table">
          <thead>
            <tr>
              {spec.columns.map((c, i) => (
                <th key={i} scope="col">
                  {c}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {spec.rows.map((row, ri) => (
              <tr key={ri}>
                {row.map((cell, ci) => (
                  <td key={ci}>{cell}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}

/* ---------- 来源 ---------- */

export function SourcesBlock({
  items,
  toggleText,
  openText,
}: {
  items: SourceItem[]
  toggleText?: string
  openText?: string
}) {
  const [open, setOpen] = useState(false)
  if (items.length === 0) return null
  const label = toggleText ?? `参考来源（${items.length}）`
  return (
    <div className="consult-sources">
      <button
        type="button"
        className="consult-sources__toggle"
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        {open ? openText ?? '收起参考来源' : label}
        <span aria-hidden="true">{open ? '▴' : '▾'}</span>
      </button>
      {open && (
        <ul className="consult-sources__list">
          {items.map((s, i) => (
            <li key={`${s.url}-${i}`}>
              <a href={s.url} target="_blank" rel="noopener noreferrer">
                <span className="consult-sources__url">{s.url.replace(/^https?:\/\//, '')}</span>
                {s.title && s.title !== s.url && <span className="consult-sources__title">{s.title}</span>}
              </a>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/* ---------- 徽章 ---------- */

const BADGE_TONE_MAP: Record<BadgeTone, StatusTone> = {
  neutral: StatusTone.NEUTRAL,
  success: StatusTone.SUCCESS,
  warning: StatusTone.WARNING,
  danger: StatusTone.DANGER,
  info: StatusTone.INFO,
}

export function InlineBadge({ text, tone }: { text: string; tone: string }) {
  if (text.trim() === '') return null
  return <StatusBadge text={text.trim()} tone={BADGE_TONE_MAP[badgeTone(tone)]} className="consult-inline-badge" />
}

/* ---------- 图表 ---------- */

const CHART_COLORS = ['var(--brand)', 'var(--accent)', 'var(--info)', 'var(--danger)']

function chartColor(colorKey: string, index: number): string {
  switch (colorKey) {
    case 'primary':
      return 'var(--brand)'
    case 'secondary':
      return 'var(--info)'
    case 'tertiary':
      return 'var(--accent)'
    case 'error':
      return 'var(--danger)'
    default:
      return CHART_COLORS[index % CHART_COLORS.length]!
  }
}

function fmtChartValue(v: number): string {
  if (Number.isInteger(v)) return String(v)
  return v.toFixed(1)
}

function chartValueText(p: ChartPoint, unit: string): string {
  return `${fmtChartValue(p.value)}${unit ? ` ${unit}` : ''}`
}

function BarsChart({ spec }: { spec: ChartSpec }) {
  const max = Math.max(1, ...spec.points.map((p) => Math.max(0, p.value)))
  return (
    <div className="consult-chart__bars" role="img" aria-label={spec.title ?? '柱状图'}>
      {spec.points.map((p, i) => (
        <div className="consult-chart__bar-col" key={`${p.label}-${i}`}>
          <div className="consult-chart__bar-value">{fmtChartValue(p.value)}</div>
          <div className="consult-chart__bar-track">
            <div
              className="consult-chart__bar"
              style={{
                height: `${Math.max(3, Math.round((Math.max(0, p.value) / max) * 72))}px`,
                background: chartColor(p.colorKey, i),
              }}
            />
          </div>
          <div className="consult-chart__bar-label">{p.label}</div>
        </div>
      ))}
    </div>
  )
}

function ProgressChart({ spec }: { spec: ChartSpec }) {
  return (
    <div className="consult-chart__progress-list">
      {spec.points.map((p, i) => {
        const ratio = p.target && p.target > 0 ? p.value / p.target : p.value / 100
        const pct = Math.max(0, Math.min(1, Number.isFinite(ratio) ? ratio : 0))
        const valueText =
          p.target && p.target > 0
            ? `${fmtChartValue(p.value)}/${fmtChartValue(p.target)}${spec.unit ? ` ${spec.unit}` : ''}`
            : `${fmtChartValue(p.value)}${spec.unit ? ` ${spec.unit}` : ''}`
        return (
          <div className="consult-chart__progress" key={`${p.label}-${i}`}>
            <div className="consult-chart__progress-head">
              <span>{p.label}</span>
              <span className="consult-chart__progress-value">{valueText}</span>
            </div>
            <div className="consult-chart__progress-track">
              <div
                className="consult-chart__progress-fill"
                style={{ width: `${Math.round(pct * 100)}%`, background: chartColor(p.colorKey, i) }}
              />
            </div>
          </div>
        )
      })}
    </div>
  )
}

function DonutChart({ spec }: { spec: ChartSpec }) {
  const total = spec.points.reduce((sum, p) => sum + Math.max(0, p.value), 0)
  let offset = 0
  const segments = spec.points.map((p, i) => {
    const pct = total > 0 ? (Math.max(0, p.value) / total) * 100 : 0
    const seg = { pct, offset, color: chartColor(p.colorKey, i), key: `${p.label}-${i}` }
    offset += pct
    return seg
  })
  return (
    <div className="consult-chart__donut-wrap">
      <svg className="consult-chart__donut" viewBox="0 0 96 96" role="img" aria-label={spec.title ?? '占比图'}>
        <circle cx="48" cy="48" r="36" fill="none" stroke="var(--surface-container-high, var(--surface-variant))" strokeWidth="12" />
        {segments.map((s) => (
          <circle
            key={s.key}
            cx="48"
            cy="48"
            r="36"
            fill="none"
            stroke={s.color}
            strokeWidth="12"
            pathLength={100}
            strokeDasharray={`${s.pct} ${100 - s.pct}`}
            strokeDashoffset={-s.offset}
            transform="rotate(-90 48 48)"
          />
        ))}
        <text x="48" y="52" textAnchor="middle" className="consult-chart__donut-total">
          {fmtChartValue(total)}
        </text>
      </svg>
      <ul className="consult-chart__legend">
        {segments.map((s, i) => (
          <li key={s.key}>
            <span className="consult-chart__swatch" style={{ background: s.color }} aria-hidden="true" />
            <span className="consult-chart__legend-label">{spec.points[i]!.label}</span>
            <span className="consult-chart__legend-value">
              {fmtChartValue(spec.points[i]!.value)}
              {spec.unit ? ` ${spec.unit}` : ''} · {Math.round(s.pct)}%
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}

function LineChart({ spec }: { spec: ChartSpec }) {
  const values = spec.points.map((p) => p.value)
  const min = Math.min(...values)
  const max = Math.max(...values)
  const span = max - min
  const width = 100
  const height = 40
  const padX = 6
  const padY = 6
  const coords = spec.points.map((p, i) => {
    const x = spec.points.length === 1 ? 50 : padX + (i * (width - padX * 2)) / (spec.points.length - 1)
    const norm = span === 0 ? 0.5 : (p.value - min) / span
    const y = padY + (1 - norm) * (height - padY * 2)
    return `${x.toFixed(2)},${y.toFixed(2)}`
  })
  const summary = spec.points.map((p) => chartValueText(p, spec.unit)).join(' → ')
  return (
    <div className="consult-chart__line-wrap">
      <svg
        className="consult-chart__line"
        viewBox={`0 0 ${width} ${height}`}
        preserveAspectRatio="none"
        role="img"
        aria-label={`${spec.title ?? '趋势图'}：${summary}`}
      >
        <polyline
          fill="none"
          stroke="var(--brand)"
          strokeWidth="2"
          strokeLinejoin="round"
          strokeLinecap="round"
          vectorEffect="non-scaling-stroke"
          points={coords.join(' ')}
        />
        {coords.map((c, i) => {
          const [x, y] = c.split(',').map(Number)
          return <circle key={i} cx={x} cy={y} r="1.6" fill="var(--brand)" vectorEffect="non-scaling-stroke" />
        })}
      </svg>
      <div className="consult-chart__line-labels">
        {spec.points.map((p, i) => (
          <span key={`${p.label}-${i}`}>
            {p.label}
            <small>{fmtChartValue(p.value)}</small>
          </span>
        ))}
      </div>
    </div>
  )
}

function StackedChart({ spec }: { spec: ChartSpec }) {
  const total = spec.points.reduce((sum, p) => sum + Math.max(0, p.value), 0)
  return (
    <div className="consult-chart__stacked-wrap">
      <div className="consult-chart__stacked" role="img" aria-label={spec.title ?? '构成图'}>
        {spec.points.map((p, i) => {
          const pct = total > 0 ? (Math.max(0, p.value) / total) * 100 : 0
          if (pct <= 0) return null
          return (
            <span
              key={`${p.label}-${i}`}
              className="consult-chart__stacked-seg"
              style={{ width: `${pct}%`, background: chartColor(p.colorKey, i) }}
              title={`${p.label} ${fmtChartValue(p.value)}${spec.unit ? ` ${spec.unit}` : ''}`}
            />
          )
        })}
      </div>
      <ul className="consult-chart__legend">
        {spec.points.map((p, i) => (
          <li key={`${p.label}-${i}`}>
            <span className="consult-chart__swatch" style={{ background: chartColor(p.colorKey, i) }} aria-hidden="true" />
            <span className="consult-chart__legend-label">{p.label}</span>
            <span className="consult-chart__legend-value">
              {fmtChartValue(p.value)}
              {spec.unit ? ` ${spec.unit}` : ''} · {total > 0 ? Math.round((Math.max(0, p.value) / total) * 100) : 0}%
            </span>
          </li>
        ))}
      </ul>
    </div>
  )
}

/** 图表块：解析失败时整段不渲染（对齐 Android），避免把坏 JSON 当正文显示。 */
export function ConsultChartBlock({ json }: { json: string }) {
  const spec = useMemo(() => parseChartSpec(json), [json])
  if (!spec) return null
  return (
    <AppCard contentPadding="12px" className="consult-chart-card">
      {spec.title && <div className="consult-block-title">{spec.title}</div>}
      {spec.kind === 'bars' && <BarsChart spec={spec} />}
      {spec.kind === 'progress' && <ProgressChart spec={spec} />}
      {spec.kind === 'donut' && <DonutChart spec={spec} />}
      {spec.kind === 'line' && <LineChart spec={spec} />}
      {spec.kind === 'stacked' && <StackedChart spec={spec} />}
      {spec.unit && spec.kind !== 'donut' && spec.kind !== 'stacked' && (
        <div className="consult-chart__unit">单位：{spec.unit}</div>
      )}
    </AppCard>
  )
}

/* ---------- 汇总富文本 ---------- */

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
            return <ConsultChartBlock key={i} json={token.json} />
          case 'table': {
            const spec = parseTableSpec(token.json)
            return spec ? <ConsultTableBlock key={i} spec={spec} /> : null
          }
          case 'sources': {
            const items = parseSources(token.json)
            return items.length > 0 ? <SourcesBlock key={i} items={items} /> : null
          }
          case 'badge':
            return <InlineBadge key={i} text={token.text} tone={token.tone} />
          default:
            return null
        }
      })}
    </div>
  )
}

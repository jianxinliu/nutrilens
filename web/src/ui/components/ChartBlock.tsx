/* [INPUT]: 依赖 core/ai/MiniJson 的极简 JSON 解析、./Components 的 AppCard 与 ./components.css 的图表样式 */
/* [OUTPUT]: 导出 ChartBlock、ChartSpecParser 及 ChartSpec/ChartPoint/ChartKind 类型；解析失败显示固定提示 */
/* [POS]: ui/components 的 AI 回答内联图表块，对应 Android ui/components/ChartBlock.kt；支持 bars/progress/donut/line/stacked */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { MiniJson } from '../../core/ai/MiniJson'
import { AppCard } from './Components'
import './components.css'

export type ChartKind = 'bars' | 'progress' | 'donut' | 'line' | 'stacked'

export interface ChartPoint {
  label: string
  value: number
  target: number | null
  colorKey: string
}

export interface ChartSpec {
  kind: ChartKind
  title: string | null
  unit: string
  points: ChartPoint[]
}

type ChartTone = 'primary' | 'secondary' | 'tertiary' | 'error'

const TONE_BY_KEY: Partial<Record<string, ChartTone>> = {
  primary: 'primary',
  secondary: 'secondary',
  tertiary: 'tertiary',
  error: 'error',
}

const DEFAULT_TONE_BY_INDEX: ChartTone[] = ['primary', 'tertiary', 'secondary', 'error']

const TONE_COLOR: Record<ChartTone, string> = {
  primary: 'var(--brand)',
  secondary: 'var(--info)',
  tertiary: 'var(--accent)',
  error: 'var(--danger)',
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

/** Kotlin String.toDoubleOrNull 接受的十进制格式（不接收空串、十六进制或 Infinity）。 */
const NUMERIC_PATTERN = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/

function toFiniteNumber(value: unknown): number | null {
  if (typeof value === 'number') return Number.isFinite(value) ? value : null
  if (typeof value !== 'string') return null
  const trimmed = value.trim()
  if (trimmed === '' || !NUMERIC_PATTERN.test(trimmed)) return null
  const parsed = Number(trimmed)
  return Number.isFinite(parsed) ? parsed : null
}

function normalizeKind(raw: string): ChartKind | null {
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

function parseSpec(json: string): ChartSpec | null {
  let root: unknown
  try {
    root = MiniJson.parse(json)
  } catch {
    return null
  }
  if (!isRecord(root) || typeof root.kind !== 'string' || !Array.isArray(root.data)) return null
  const kind = normalizeKind(root.kind)
  if (kind == null) return null

  const points: ChartPoint[] = []
  for (const raw of root.data) {
    if (!isRecord(raw) || typeof raw.label !== 'string') continue
    const label = raw.label.trim()
    if (label === '') continue
    const value = toFiniteNumber(raw.value)
    if (value == null) continue
    const target = toFiniteNumber(raw.target)
    const colorKey = typeof raw.color === 'string' ? raw.color.trim().toLowerCase() : ''
    points.push({ label, value, target, colorKey })
  }
  if (points.length === 0) return null

  const title = typeof root.title === 'string' ? root.title.trim() : ''
  const unit = typeof root.unit === 'string' ? root.unit.trim() : ''
  return { kind, title: title === '' ? null : title, unit, points }
}

/** 对应 Android ChartSpecParser：容错解析模型给出的图表 JSON，坏点跳过，无有效点返回 null。 */
export const ChartSpecParser = {
  parse: parseSpec,
}

function toneFor(key: string, index: number): ChartTone {
  const explicit = TONE_BY_KEY[key]
  if (explicit != null) return explicit
  return DEFAULT_TONE_BY_INDEX[((index % 4) + 4) % 4]
}

function fmt(value: number): string {
  if (value >= 100 || Number.isInteger(value)) return String(Math.trunc(value))
  return value.toFixed(1)
}

function toneClass(tone: ChartTone): string {
  return `nl-chart-tone--${tone}`
}

function chartSummary(spec: ChartSpec): string {
  return `${spec.title == null ? '' : `${spec.title}：`}${spec.points
    .map((point) => `${point.label} ${fmt(point.value)}${spec.unit}`)
    .join('，')}`
}

function ChartUnit({ unit }: { unit: string }) {
  if (unit === '') return null
  return <p className="nl-chart__unit">单位：{unit}</p>
}

function BarsChart({ spec }: { spec: ChartSpec }) {
  const max = Math.max(...spec.points.map((point) => point.value), 0.0001)
  return (
    <>
      <div className="nl-chart__bars" role="img" aria-label={chartSummary(spec)}>
        {spec.points.map((point, index) => {
          // Android BarsChart 固定传入 index 0：未指定 color 时所有柱同用主色。
          const tone = toneFor(point.colorKey, 0)
          const ratio = Math.min(1, Math.max(3 / 72, point.value / max))
          return (
            <div className="nl-chart__bar-col" key={`${point.label}-${index}`}>
              <span className="nl-chart__value">{fmt(point.value)}</span>
              <span className="nl-chart__bar-track" aria-hidden="true">
                <span
                  className={`nl-chart__bar ${toneClass(tone)}`}
                  style={{ height: `${ratio * 100}%` }}
                />
              </span>
              <span className="nl-chart__axis-label">{point.label}</span>
            </div>
          )
        })}
      </div>
      <ChartUnit unit={spec.unit} />
    </>
  )
}

function ProgressChart({ spec }: { spec: ChartSpec }) {
  return (
    <div className="nl-chart__progress-list">
      {spec.points.map((point, index) => {
        const target = point.target != null && point.target > 0 ? point.target : null
        const ratio = target != null ? point.value / target : point.value / 100
        const clamped = Math.min(1, Math.max(0, ratio))
        const tone = toneFor(point.colorKey, index)
        const valueText =
          target != null
            ? `${fmt(point.value)}/${fmt(target)}${spec.unit}`
            : `${fmt(point.value)}${spec.unit}`
        return (
          <div className="nl-chart__progress-item" key={`${point.label}-${index}`}>
            <div className="nl-chart__progress-head">
              <span className="nl-chart__progress-label">{point.label}</span>
              <span className="nl-chart__progress-value">{valueText}</span>
            </div>
            <div
              className="nl-chart__progress-track"
              role="progressbar"
              aria-label={point.label}
              aria-valuemin={0}
              aria-valuemax={100}
              aria-valuenow={Math.round(clamped * 100)}
            >
              <span
                className={`nl-chart__progress-fill ${toneClass(tone)}`}
                style={{ width: `${clamped * 100}%` }}
              />
            </div>
          </div>
        )
      })}
    </div>
  )
}

function ChartLegend({ spec }: { spec: ChartSpec }) {
  const total = spec.points.reduce((sum, point) => sum + point.value, 0)
  return (
    <div className="nl-chart__legend">
      {spec.points.map((point, index) => {
        const tone = toneFor(point.colorKey, index)
        return (
          <div className="nl-chart__legend-item" key={`${point.label}-${index}`}>
            <span className={`nl-chart__legend-dot ${toneClass(tone)}`} aria-hidden="true" />
            <span className="nl-chart__legend-label">{point.label}</span>
            <span className="nl-chart__legend-value">
              {fmt(point.value)}
              {spec.unit} · {Math.trunc((point.value / total) * 100)}%
            </span>
          </div>
        )
      })}
    </div>
  )
}

function DonutChart({ spec }: { spec: ChartSpec }) {
  const total = spec.points.reduce((sum, point) => sum + point.value, 0)
  if (total <= 0) return null
  let rawStart = 0
  return (
    <div className="nl-chart__donut-wrap">
      <svg className="nl-chart__donut" viewBox="0 0 100 100" aria-hidden="true">
        {spec.points.map((point, index) => {
          const tone = toneFor(point.colorKey, index)
          const sweep = (point.value / total) * 360
          const visible = Math.max(sweep - 2, 1) / 3.6
          const start = rawStart / 3.6
          rawStart += sweep
          return (
            <circle
              key={`${point.label}-${index}`}
              className="nl-chart__donut-seg"
              cx="50"
              cy="50"
              r="40"
              pathLength="100"
              stroke={TONE_COLOR[tone]}
              strokeDasharray={`${visible} ${100 - visible}`}
              strokeDashoffset={-start}
            />
          )
        })}
      </svg>
      <div className="nl-chart__legend nl-chart__legend--donut">
        {spec.points.map((point, index) => {
          const tone = toneFor(point.colorKey, index)
          return (
            <div className="nl-chart__legend-item" key={`${point.label}-${index}`}>
              <span className={`nl-chart__legend-dot ${toneClass(tone)}`} aria-hidden="true" />
              <span className="nl-chart__legend-label">{point.label}</span>
              <span className="nl-chart__legend-value">
                {fmt(point.value)}
                {spec.unit} · {Math.trunc((point.value / total) * 100)}%
              </span>
            </div>
          )
        })}
      </div>
    </div>
  )
}

function LineChart({ spec }: { spec: ChartSpec }) {
  const values = spec.points.map((point) => point.value)
  const min = Math.min(...values)
  const max = Math.max(...values)
  const span = max - min > 0 ? max - min : 1
  const padding = 10
  const stepX = values.length > 1 ? (100 - 2 * padding) / (values.length - 1) : 0
  const coords = values.map((value, index) => ({
    x: padding + stepX * index,
    y: padding + (100 - 2 * padding) * (1 - (value - min) / span),
  }))
  const path = coords.map((coord, index) => `${index === 0 ? 'M' : 'L'} ${coord.x.toFixed(2)} ${coord.y.toFixed(2)}`).join(' ')
  return (
    <>
      <div className="nl-chart__line" role="img" aria-label={chartSummary(spec)}>
        <div className="nl-chart__line-canvas" aria-hidden="true">
          <svg className="nl-chart__line-svg" viewBox="0 0 100 100" preserveAspectRatio="none">
            <line x1="0" y1="90" x2="100" y2="90" className="nl-chart__line-grid" />
            <path d={path} className="nl-chart__line-path" />
          </svg>
          {coords.map((coord, index) => (
            <span
              className="nl-chart__line-dot"
              key={`${spec.points[index].label}-${index}`}
              style={{ left: `${coord.x}%`, top: `${coord.y}%` }}
            />
          ))}
        </div>
        <div className="nl-chart__line-labels">
          {spec.points.map((point, index) => (
            <span className="nl-chart__axis-label" key={`${point.label}-${index}`}>
              {point.label}
            </span>
          ))}
        </div>
      </div>
      <ChartUnit unit={spec.unit} />
    </>
  )
}

function StackedChart({ spec }: { spec: ChartSpec }) {
  const total = spec.points.reduce((sum, point) => sum + point.value, 0)
  if (total <= 0) return null
  return (
    <div className="nl-chart__stacked-wrap">
      <div className="nl-chart__stacked-bar" role="img" aria-label={chartSummary(spec)}>
        {spec.points.map((point, index) => {
          const tone = toneFor(point.colorKey, index)
          return (
            <span
              key={`${point.label}-${index}`}
              className={`nl-chart__stacked-seg ${toneClass(tone)}`}
              style={{ flexGrow: Math.max(point.value / total, 0.001) }}
            />
          )
        })}
      </div>
      <ChartLegend spec={spec} />
    </div>
  )
}

export interface ChartBlockProps {
  json: string
  className?: string
}

/**
 * 模型回答里的内联图表：无效 JSON 只渲染「（图表暂时无法显示）」而不破坏回答。
 * 所有图形由 SVG/CSS 绘制，无绘图库；颜色引用全局语义令牌。
 */
export function ChartBlock({ json, className }: ChartBlockProps) {
  const spec = ChartSpecParser.parse(json)
  if (spec == null) {
    return (
      <p className={['nl-chart__fallback', className].filter(Boolean).join(' ')}>
        （图表暂时无法显示）
      </p>
    )
  }

  return (
    <AppCard className={['nl-chart', className].filter(Boolean).join(' ')} contentPadding="var(--space-md)">
      {spec.title != null && <p className="nl-chart__title">{spec.title}</p>}
      {spec.kind === 'bars' && <BarsChart spec={spec} />}
      {spec.kind === 'progress' && <ProgressChart spec={spec} />}
      {spec.kind === 'donut' && <DonutChart spec={spec} />}
      {spec.kind === 'line' && <LineChart spec={spec} />}
      {spec.kind === 'stacked' && <StackedChart spec={spec} />}
    </AppCard>
  )
}

/* [INPUT]: 依赖 React 类型、./BrandIcons 的 AppIcon 与 ./components.css 的特效/底栏样式 */
/* [OUTPUT]: 导出 StyleCanvasBackground、ScrollProgressBar、StaggeredEntrance、ClayBadge、LiquidWaveFill、AuroraThinkingOrb、DockTab、LiquidGlassDock */
/* [POS]: ui/components 的三套风格背景、动效、极光球与液态玻璃底栏，对应 Android ui/components/VisualEffects.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { CSSProperties, ReactNode } from 'react'
import './components.css'

type StyleVars = Record<string, string | number | undefined>

function cx(...parts: Array<string | false | null | undefined>): string {
  return parts.filter(Boolean).join(' ')
}

function vars(values: StyleVars): CSSProperties {
  return values as CSSProperties
}

export interface StyleCanvasBackgroundProps {
  className?: string
}

/**
 * 全应用根背景氛围层：温润便当为双团弥散光晕 + 纸质颗粒，
 * 极光为三团流动光幕 + 颗粒，手账新粗野为印刷网点。
 */
export function StyleCanvasBackground({ className }: StyleCanvasBackgroundProps) {
  return <div className={cx('nl-style-bg', className)} aria-hidden="true" />
}

export interface ScrollStateLike {
  readonly value: number
  readonly maxValue: number
}

export interface ScrollProgressBarProps {
  /** Compose ScrollState 的结构等价物；Web 也可直接传入 progress。 */
  scrollState?: ScrollStateLike
  progress?: number
  className?: string
}

/** 顶部阅读进度细线，Android 在进度 ≤0.5% 时隐藏。 */
export function ScrollProgressBar({ scrollState, progress, className }: ScrollProgressBarProps) {
  const raw = progress ?? (scrollState && scrollState.maxValue > 0 ? scrollState.value / scrollState.maxValue : 0)
  const clamped = Number.isFinite(raw) ? Math.min(1, Math.max(0, raw)) : 0
  if (clamped <= 0.005) return null
  return (
    <div className={cx('nl-scroll-progress', className)} aria-hidden="true">
      <span className="nl-scroll-progress__fill" style={{ width: `${clamped * 100}%` }} />
    </div>
  )
}

export interface StaggeredEntranceProps {
  index: number
  children?: ReactNode
  className?: string
}

/** 错峰入场：每项延迟 index×42ms（上限 240ms），弹性过头由 CSS 缓动近似。 */
export function StaggeredEntrance({ index, children, className }: StaggeredEntranceProps) {
  const delay = Math.min(Math.max(0, index) * 42, 240)
  return (
    <div
      className={cx('nl-stagger', className)}
      style={vars({ '--nl-stagger-delay': `${delay}ms` })}
    >
      {children}
    </div>
  )
}

export interface ClayBadgeProps {
  size?: number
  cornerRadius?: number
  containerColor?: string
  children?: ReactNode
  className?: string
}

/** Claymorphism 徽章：柔白高光与内凹边由 CSS 渐变绘制，Neo 下切为墨线描边。 */
export function ClayBadge({
  size = 44,
  cornerRadius = 15,
  containerColor,
  children,
  className,
}: ClayBadgeProps) {
  return (
    <span
      className={cx('nl-clay-badge', className)}
      style={vars({
        '--nl-clay-size': `${size}px`,
        '--nl-clay-radius': `${cornerRadius}px`,
        '--nl-clay-bg': containerColor,
      })}
    >
      {children}
    </span>
  )
}

function wavePath(baseY: number, amplitude: number, angularFrequency: number, phase: number): string {
  const width = 240
  const height = 100
  const step = 10
  let path = `M0 ${height} L0 ${baseY.toFixed(2)}`
  for (let x = step; x <= width; x += step) {
    const y = baseY + Math.sin((x / width) * Math.PI * angularFrequency + phase) * amplitude
    path += ` L${x} ${y.toFixed(2)}`
  }
  return `${path} L${width} ${height} Z`
}

export interface LiquidWaveFillProps {
  fraction: number
  color: string
  className?: string
}

/**
 * 双层动态正弦液面。Android 用逐帧正弦相位推进，这里由静态采样路径 + CSS 左右回摆
 * 近似，液位变化即时生效；振幅与两条曲线的相位差沿用 Android 参数。
 */
export function LiquidWaveFill({ fraction, color, className }: LiquidWaveFillProps) {
  const level = Number.isFinite(fraction) ? Math.min(0.96, Math.max(0.08, fraction)) : 0.08
  const baseY = 100 * (1 - level)
  const amplitude = 4.5
  const back = wavePath(baseY, amplitude * 0.85, 2.2, 1.4)
  const front = wavePath(baseY, amplitude, 2.0, 0)
  return (
    <span
      className={cx('nl-wave', className)}
      style={vars({ '--nl-wave-color': color })}
      aria-hidden="true"
    >
      <svg className="nl-wave__svg" viewBox="0 0 240 100" preserveAspectRatio="none">
        <path className="nl-wave__path nl-wave__path--back" d={back} />
        <path className="nl-wave__path nl-wave__path--front" d={front} />
      </svg>
    </span>
  )
}

export interface AuroraThinkingOrbProps {
  size?: number
  className?: string
}

/** 三团羽化极光在深绿玻璃球内环绕的 AI 思考态图标。 */
export function AuroraThinkingOrb({ size = 22, className }: AuroraThinkingOrbProps) {
  return (
    <span
      className={cx('nl-orb', className)}
      style={vars({ '--nl-orb-size': `${size}px` })}
      aria-hidden="true"
    >
      <span className="nl-orb__glow" />
      <span className="nl-orb__sphere">
        <span className="nl-orb__blob nl-orb__blob--green" />
        <span className="nl-orb__blob nl-orb__blob--blue" />
        <span className="nl-orb__blob nl-orb__blob--orange" />
        <span className="nl-orb__spec" />
      </span>
    </span>
  )
}

export interface DockTab {
  id: string
  label: string
  icon: ReactNode
  unselectedIcon?: ReactNode
  customIcon?: (selected: boolean, tint: string) => ReactNode
}

export interface LiquidGlassDockProps {
  tabs: DockTab[]
  selectedIndex: number
  onSelect: (index: number) => void
  className?: string
  ariaLabel?: string
}

/**
 * 半透悬浮液态玻璃底栏。选中胶囊用 transform 在槽位间滑动，
 * 图标缩放与文字颜色随选中态切换；无运行时的三重风格由 CSS 令牌承载。
 */
export function LiquidGlassDock({
  tabs,
  selectedIndex,
  onSelect,
  className,
  ariaLabel = '主导航',
}: LiquidGlassDockProps) {
  const count = Math.max(tabs.length, 1)
  const safeIndex = Math.min(Math.max(selectedIndex, 0), count - 1)
  return (
    <nav className={cx('nl-dock', className)} aria-label={ariaLabel}>
      <div className="nl-dock__surface">
        <div
          className="nl-dock__track"
          style={vars({ '--nl-dock-count': count, '--nl-dock-index': safeIndex })}
        >
          <span className="nl-dock__pill" aria-hidden="true" />
          <div className="nl-dock__items">
            {tabs.map((tab, index) => {
              const selected = index === safeIndex
              const icon = tab.customIcon
                ? tab.customIcon(selected, 'currentColor')
                : selected
                  ? tab.icon
                  : tab.unselectedIcon ?? tab.icon
              return (
                <button
                  key={tab.id}
                  type="button"
                  className={cx('nl-dock__item', 'nl-pressable', selected && 'is-selected')}
                  aria-current={selected ? 'page' : undefined}
                  onClick={() => onSelect(index)}
                >
                  <span className="nl-dock__icon" aria-hidden="true">
                    {icon}
                  </span>
                  <span className="nl-dock__label">{tab.label}</span>
                </button>
              )
            })}
          </div>
        </div>
      </div>
    </nav>
  )
}

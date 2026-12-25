/* [INPUT]: 依赖 React 类型、./BrandIcons 的 AppIcon 与 ./components.css */
/* [OUTPUT]: 导出 AppCard、EditorialNoteCard、SectionHeader、IconTile、SettingRow、SegmentedControl、按钮、StatusBadge、AppTopBar、EmptyState、AppDivider、EditorialSearchBar 与 severityTone */
/* [POS]: ui/components 的通用视觉组件入口，对应 Android ui/components/Components.kt；供页面组合卡片、按钮、表单与状态 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { CSSProperties, KeyboardEvent, ReactNode } from 'react'
import { AppIcon } from './BrandIcons'
import './components.css'

type StyleVars = Record<string, string | number | undefined>

function cx(...parts: Array<string | false | null | undefined>): string {
  return parts.filter(Boolean).join(' ')
}

function vars(values: StyleVars): CSSProperties {
  return values as CSSProperties
}

function activateFromKeyboard(event: KeyboardEvent<HTMLElement>, onClick: () => void): void {
  if (event.key === 'Enter' || event.key === ' ') {
    event.preventDefault()
    onClick()
  }
}

export interface AppCardProps {
  children?: ReactNode
  onClick?: () => void
  contentPadding?: string
  containerColor?: string
  border?: boolean
  elevated?: boolean
  accentGradientBorder?: boolean
  className?: string
  ariaLabel?: string
}

/**
 * 通用卡片：由全局 CSS 变量自动套用三套视觉风格，可点击时带按压缩放与键盘激活。
 */
export function AppCard({
  children,
  onClick,
  contentPadding,
  containerColor,
  border = false,
  elevated = true,
  accentGradientBorder = false,
  className,
  ariaLabel,
}: AppCardProps) {
  const style = vars({
    '--nl-card-pad': contentPadding,
    '--nl-card-fill': containerColor,
  })
  return (
    <div
      className={cx(
        'nl-card',
        elevated && 'nl-card--elevated',
        border && 'nl-card--border',
        accentGradientBorder && 'nl-card--accent',
        onClick && 'nl-pressable nl-card--interactive',
        className,
      )}
      style={style}
      role={onClick ? 'button' : undefined}
      tabIndex={onClick ? 0 : undefined}
      aria-label={onClick ? ariaLabel : undefined}
      onClick={onClick}
      onKeyDown={onClick ? (event) => activateFromKeyboard(event, onClick) : undefined}
    >
      <div className="nl-card__content">{children}</div>
    </div>
  )
}

export interface EditorialNoteCardProps {
  children?: ReactNode
  containerColor?: string
  contentPadding?: string
  onClick?: () => void
  className?: string
}

/** 杂志风扁平批注卡：温和贴士、AI 评价摘要与非强打扰提示。 */
export function EditorialNoteCard({
  children,
  containerColor = 'var(--editorial-surface)',
  contentPadding = 'var(--space-md)',
  onClick,
  className,
}: EditorialNoteCardProps) {
  return (
    <AppCard
      className={cx('nl-note-card', className)}
      onClick={onClick}
      contentPadding={contentPadding}
      containerColor={containerColor}
      border={false}
      elevated={false}
    >
      {children}
    </AppCard>
  )
}

export interface SectionHeaderProps {
  title: string
  subtitle?: string | null
  trailing?: ReactNode
  className?: string
}

/** 分组标题：主标题 + 可选副标题 + 右侧操作。 */
export function SectionHeader({ title, subtitle, trailing, className }: SectionHeaderProps) {
  return (
    <div className={cx('nl-section-header', className)}>
      <div className="nl-section-header__text">
        <h2 className="nl-section-header__title">{title}</h2>
        {subtitle != null && <p className="nl-section-header__subtitle">{subtitle}</p>}
      </div>
      {trailing != null && <div className="nl-section-header__trailing">{trailing}</div>}
    </div>
  )
}

export interface IconTileProps {
  icon: ReactNode
  tint?: string
  container?: string
  size?: number
  className?: string
}

/** 随视觉风格自适应的图标磁贴。 */
export function IconTile({ icon, tint, container, size = 40, className }: IconTileProps) {
  const style = vars({
    '--nl-icon-size': `${size}px`,
    '--nl-icon-tint': tint,
    '--nl-icon-bg': container,
  })
  return (
    <span className={cx('nl-icon-tile', className)} style={style}>
      <span className="nl-icon-tile__glyph">{icon}</span>
    </span>
  )
}

export interface SettingRowProps {
  title: string
  subtitle?: string | null
  icon?: ReactNode
  iconTint?: string
  iconContainer?: string
  onClick?: () => void
  showChevron?: boolean
  trailing?: ReactNode
  className?: string
}

/** 设置行：图标 + 主/副标题 + 尾部（开关/箭头/自定义）。 */
export function SettingRow({
  title,
  subtitle,
  icon,
  iconTint,
  iconContainer,
  onClick,
  showChevron = onClick != null,
  trailing,
  className,
}: SettingRowProps) {
  return (
    <div
      className={cx('nl-setting-row', onClick && 'nl-pressable nl-setting-row--interactive', className)}
      role={onClick ? 'button' : undefined}
      tabIndex={onClick ? 0 : undefined}
      onClick={onClick}
      onKeyDown={onClick ? (event) => activateFromKeyboard(event, onClick) : undefined}
    >
      {icon != null && (
        <IconTile
          className="nl-setting-row__icon"
          icon={icon}
          tint={iconTint ?? 'var(--brand)'}
          container={iconContainer ?? 'var(--brand-soft)'}
          size={40}
        />
      )}
      <span className="nl-setting-row__text">
        <span className="nl-setting-row__title">{title}</span>
        {subtitle != null && <span className="nl-setting-row__subtitle">{subtitle}</span>}
      </span>
      {trailing != null && <span className="nl-setting-row__trailing">{trailing}</span>}
      {showChevron && trailing == null && (
        <span className="nl-setting-row__chevron" aria-hidden="true">
          <AppIcon name="chevron-right" size={20} />
        </span>
      )}
    </div>
  )
}

export interface SegmentedControlProps {
  options: string[]
  selectedIndex: number
  onSelect: (index: number) => void
  className?: string
  ariaLabel?: string
}

/** 分段控制器：磨砂胶囊 / 手账粗框，选中态带轻投影。 */
export function SegmentedControl({
  options,
  selectedIndex,
  onSelect,
  className,
  ariaLabel,
}: SegmentedControlProps) {
  return (
    <div className={cx('nl-segmented', className)} role="tablist" aria-label={ariaLabel}>
      {options.map((label, index) => {
        const selected = index === selectedIndex
        return (
          <button
            key={`${index}-${label}`}
            type="button"
            role="tab"
            aria-selected={selected}
            className={cx('nl-segmented__item', selected && 'is-selected', 'nl-pressable')}
            onClick={() => onSelect(index)}
          >
            {label}
          </button>
        )
      })}
    </div>
  )
}

export interface ButtonProps {
  text: string
  onClick: () => void
  enabled?: boolean
  icon?: ReactNode
  className?: string
  ariaLabel?: string
}

function ButtonContent({ icon, text }: Pick<ButtonProps, 'icon' | 'text'>) {
  return (
    <>
      {icon != null && <span className="nl-button__icon">{icon}</span>}
      <span>{text}</span>
    </>
  )
}

/** 主按钮：三套风格自适应，彩色弥散影 / 手账粗框硬影。 */
export function PrimaryButton({
  text,
  onClick,
  enabled = true,
  icon,
  className,
  ariaLabel,
}: ButtonProps) {
  return (
    <button
      type="button"
      className={cx('nl-button nl-button--primary', !enabled && 'is-disabled', enabled && 'nl-pressable', className)}
      disabled={!enabled}
      aria-label={ariaLabel}
      onClick={enabled ? onClick : undefined}
    >
      <ButtonContent icon={icon} text={text} />
    </button>
  )
}

/** 次按钮：低强调，三套风格分别使用暖纸 / 玻璃 / 粗框。 */
export function SecondaryButton({
  text,
  onClick,
  enabled = true,
  icon,
  className,
  ariaLabel,
}: ButtonProps) {
  return (
    <button
      type="button"
      className={cx('nl-button nl-button--secondary', !enabled && 'is-disabled', enabled && 'nl-pressable', className)}
      disabled={!enabled}
      aria-label={ariaLabel}
      onClick={enabled ? onClick : undefined}
    >
      <ButtonContent icon={icon} text={text} />
    </button>
  )
}

export const StatusTone = {
  SUCCESS: 'SUCCESS',
  WARNING: 'WARNING',
  DANGER: 'DANGER',
  INFO: 'INFO',
  NEUTRAL: 'NEUTRAL',
} as const

export type StatusTone = (typeof StatusTone)[keyof typeof StatusTone]

/** severity（good/warn/bad）→ 语义色 tone。 */
export function severityTone(level: string): StatusTone {
  switch (level) {
    case 'good':
      return StatusTone.SUCCESS
    case 'warn':
      return StatusTone.WARNING
    case 'bad':
      return StatusTone.DANGER
    default:
      return StatusTone.NEUTRAL
  }
}

export interface StatusBadgeProps {
  text: string
  tone: StatusTone
  className?: string
}

/** 状态徽标：小圆点 + 文字，手账新粗野下带细墨描边。 */
export function StatusBadge({ text, tone, className }: StatusBadgeProps) {
  return (
    <span className={cx('nl-status-badge', `nl-status-badge--${tone.toLowerCase()}`, className)}>
      <span className="nl-status-badge__dot" aria-hidden="true" />
      <span className="nl-status-badge__text">{text}</span>
    </span>
  )
}

export interface AppTopBarProps {
  title: string
  subtitle?: string | null
  onBack?: () => void
  actions?: ReactNode
  className?: string
}

/** 页面顶栏：可选返回、标题、副标题、右侧操作。 */
export function AppTopBar({ title, subtitle, onBack, actions, className }: AppTopBarProps) {
  return (
    <header className={cx('nl-topbar', className)}>
      {onBack ? (
        <button
          type="button"
          className="nl-topbar__back nl-pressable"
          aria-label="返回"
          onClick={onBack}
        >
          <AppIcon name="arrow-left" size={20} />
        </button>
      ) : (
        <span className="nl-topbar__back nl-topbar__back--placeholder" aria-hidden="true" />
      )}
      <div className="nl-topbar__text">
        <h1 className="nl-topbar__title">{title}</h1>
        {subtitle != null && <p className="nl-topbar__subtitle">{subtitle}</p>}
      </div>
      {actions != null && <div className="nl-topbar__actions">{actions}</div>}
    </header>
  )
}

export interface EmptyStateProps {
  icon?: ReactNode
  illustration?: ReactNode
  title: string
  subtitle?: string | null
  action?: ReactNode
  className?: string
}

/** 空状态：柔和圆底图标或编辑风插画 + 标题 + 说明 + 可选操作。 */
export function EmptyState({ icon, illustration, title, subtitle, action, className }: EmptyStateProps) {
  return (
    <div className={cx('nl-empty-state', className)}>
      {illustration != null ? (
        <div className="nl-empty-state__illustration" aria-hidden="true">
          {illustration}
        </div>
      ) : (
        <span className="nl-empty-state__icon" aria-hidden="true">
          {icon}
        </span>
      )}
      <p className="nl-empty-state__title">{title}</p>
      {subtitle != null && <p className="nl-empty-state__subtitle">{subtitle}</p>}
      {action != null && <div className="nl-empty-state__action">{action}</div>}
    </div>
  )
}

export interface AppDividerProps {
  className?: string
}

/** 细分隔线。 */
export function AppDivider({ className }: AppDividerProps) {
  return <hr className={cx('nl-divider', className)} />
}

export interface EditorialSearchBarProps {
  value: string
  onValueChange: (value: string) => void
  placeholder: string
  className?: string
  ariaLabel?: string
}

/** 搜索框：三套风格自适应，支持清除与键盘搜索。 */
export function EditorialSearchBar({
  value,
  onValueChange,
  placeholder,
  className,
  ariaLabel,
}: EditorialSearchBarProps) {
  return (
    <div className={cx('nl-search', className)}>
      <span className="nl-search__icon" aria-hidden="true">
        <AppIcon name="search" size={20} />
      </span>
      <input
        className="nl-search__input"
        type="search"
        value={value}
        placeholder={placeholder}
        aria-label={ariaLabel ?? placeholder}
        enterKeyHint="search"
        onChange={(event) => onValueChange(event.target.value)}
      />
      {value !== '' && (
        <button
          type="button"
          className="nl-search__clear nl-pressable"
          aria-label="清除"
          onClick={() => onValueChange('')}
        >
          <AppIcon name="close" size={18} />
        </button>
      )}
    </div>
  )
}

/** 呼吸骨架屏光条：用于 AI 点评等异步生成态，减轻等待焦躁感。 */
export function SkeletonLines({ lines = 3 }: { lines?: number }) {
  const widths = ['92%', '100%', '68%', '84%']
  return (
    <div className="nl-skeleton-lines" aria-hidden="true">
      {Array.from({ length: lines }, (_, i) => (
        <span
          key={i}
          className="nl-skeleton-line"
          style={{ width: widths[i % widths.length] }}
        />
      ))}
    </div>
  )
}

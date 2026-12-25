/**
 * [INPUT]: 依赖 React 的 ReactNode 类型、Components 的 EditorialNoteCard、BrandIcons 的 AppIcon 与 ./reference.css
 * [OUTPUT]: 导出 FilterChips（单选/可取消筛选芯片行）、LookupStatus（补查进度/结果提示）、Chevron（展开箭头）与 PageSection
 * [POS]: features/reference 的局部展示小件，只服务参考/工具页，不替代 ui/components 的通用组件
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useId, useLayoutEffect, useRef, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { acquireScrollLock } from '../../ui/app/scrollLock'
import { EditorialNoteCard } from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import './reference.css'

export interface FilterOption {
  key: string
  label: string
}

export interface FilterChipsProps {
  options: FilterOption[]
  selectedKey: string
  onSelect: (key: string) => void
  ariaLabel: string
  /** 为 true 时单行横向滚动，超出屏宽的选项通过滑动浏览，避免占满多行。 */
  scrollable?: boolean
}

/**
 * 筛选芯片行：默认折行排列；传入 scrollable 时改为单行横滑（适合顶部多选项筛选）。
 * 每项最小 44px 高，选中态用 aria-pressed 暴露给读屏。
 */
export function FilterChips({
  options,
  selectedKey,
  onSelect,
  ariaLabel,
  scrollable = false,
}: FilterChipsProps) {
  const groupRef = useRef<HTMLDivElement>(null)
  const itemRefs = useRef<Map<string, HTMLButtonElement>>(new Map())

  useEffect(() => {
    if (!scrollable) return
    const container = groupRef.current
    const active = itemRefs.current.get(selectedKey)
    if (!container || !active || container.scrollWidth <= container.clientWidth) return
    const pad = 16
    const itemLeft = active.offsetLeft
    const itemRight = itemLeft + active.offsetWidth
    const viewLeft = container.scrollLeft
    const viewRight = viewLeft + container.clientWidth
    if (itemLeft < viewLeft + pad) {
      container.scrollTo({ left: Math.max(0, itemLeft - pad), behavior: 'auto' })
    } else if (itemRight > viewRight - pad) {
      container.scrollTo({ left: itemRight - container.clientWidth + pad, behavior: 'auto' })
    }
  }, [scrollable, selectedKey])

  return (
    <div
      ref={groupRef}
      className={scrollable ? 'ref-chips ref-chips--scroll' : 'ref-chips'}
      role="group"
      aria-label={ariaLabel}
    >
      {options.map((option) => {
        const selected = option.key === selectedKey
        return (
          <button
            key={option.key}
            ref={(el) => {
              if (el) itemRefs.current.set(option.key, el)
              else itemRefs.current.delete(option.key)
            }}
            type="button"
            className={selected ? 'ref-chip is-selected nl-pressable' : 'ref-chip nl-pressable'}
            aria-pressed={selected}
            onClick={() => onSelect(option.key)}
          >
            {option.label}
          </button>
        )
      })}
    </div>
  )
}

export interface LookupStatusProps {
  loading: boolean
  text: string | null
  containerColor?: string
}

/** 补查标准/GI 时的进度与结果提示；加载中额外显示一个小转圈。 */
export function LookupStatus({ loading, text, containerColor = 'var(--surface-variant)' }: LookupStatusProps) {
  return (
    <EditorialNoteCard containerColor={containerColor} contentPadding="var(--space-md)">
      <div className="ref-status__row" role="status" aria-live="polite">
        {loading && <span className="ref-spinner" aria-hidden="true" />}
        <span className="ref-status__text">{text ?? '正在联网查询…'}</span>
      </div>
    </EditorialNoteCard>
  )
}

export function Chevron({ open }: { open: boolean }) {
  return (
    <AppIcon
      name="chevron-down"
      size={18}
      className={open ? 'ref-chevron ref-chevron--open' : 'ref-chevron'}
    />
  )
}

export function PageSection({ children, className }: { children: ReactNode; className?: string }) {
  return <section className={className ? `ref-section ${className}` : 'ref-section'}>{children}</section>
}

export function RefTopbarHelpButton({ onClick, label = '阅读说明' }: { onClick: () => void; label?: string }) {
  return (
    <button
      type="button"
      className="ref-topbar-pill nl-pressable"
      aria-label={label}
      onClick={onClick}
    >
      <AppIcon name="info" size={16} />
      <span>说明</span>
    </button>
  )
}

export function RefInfoSheet({
  open,
  title,
  onClose,
  children,
}: {
  open: boolean
  title: string
  onClose: () => void
  children: ReactNode
}) {
  const titleId = useId()
  useLayoutEffect(() => {
    if (!open) return
    return acquireScrollLock()
  }, [open])

  useEffect(() => {
    if (!open) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [open, onClose])

  if (!open) return null
  return createPortal(
    <div className="ref-sheet-root">
      <div className="ref-sheet-scrim" aria-hidden="true" onClick={onClose} />
      <div className="ref-sheet-panel" role="dialog" aria-modal="true" aria-labelledby={titleId}>
        <div className="ref-sheet-head">
          <h2 id={titleId} className="ref-sheet-title">{title}</h2>
          <button type="button" className="ref-sheet-close nl-pressable" aria-label="关闭" onClick={onClose}>
            <AppIcon name="close" size={18} />
          </button>
        </div>
        <div className="ref-sheet-body">{children}</div>
      </div>
    </div>,
    document.body,
  )
}

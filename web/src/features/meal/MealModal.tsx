/**
 * [INPUT]: 依赖 React hook 与 AppIcon
 * [OUTPUT]: 导出 MealModal（本地饮食弹层）与 MealSheetRow
 * [POS]: 饮食模块本地弹层基础件：焦点圈定、Escape/遮罩关闭、背景滚动锁定
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useId, useRef, type ReactNode } from 'react'
import { AppIcon } from '../../ui/components/BrandIcons'

export type MealModalVariant = 'dialog' | 'sheet'

export interface MealModalProps {
  title: string
  onClose: () => void
  variant?: MealModalVariant
  dismissible?: boolean
  className?: string
  children: ReactNode
}

/** 轻量弹层：遮罩点击与 Escape 关闭，打开时把焦点移入并把 Tab 留在弹层内。 */
export function MealModal({
  title,
  onClose,
  variant = 'dialog',
  dismissible = true,
  className = '',
  children,
}: MealModalProps) {
  const titleId = useId()
  const panelRef = useRef<HTMLDivElement>(null)
  const closeRef = useRef(onClose)
  const dismissRef = useRef(dismissible)
  closeRef.current = onClose
  dismissRef.current = dismissible

  useEffect(() => {
    const previous = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const panel = panelRef.current
    const focusable = panel?.querySelector<HTMLElement>(
      'input:not([disabled]), textarea:not([disabled]), button:not([disabled]), [tabindex]:not([tabindex="-1"])',
    )
    ;(focusable ?? panel)?.focus({ preventScroll: true })
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.body.style.overflow = overflow
      if (previous?.isConnected) previous.focus({ preventScroll: true })
    }
  }, [])

  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        if (dismissRef.current) {
          event.stopPropagation()
          closeRef.current()
        }
        return
      }
      if (event.key !== 'Tab') return
      const panel = panelRef.current
      if (!panel) return
      const nodes = [...panel.querySelectorAll<HTMLElement>(
        'input:not([disabled]), textarea:not([disabled]), button:not([disabled]), [tabindex]:not([tabindex="-1"])',
      )].filter((node) => node.offsetParent !== null)
      if (nodes.length === 0) {
        event.preventDefault()
        panel.focus({ preventScroll: true })
        return
      }
      const first = nodes[0]
      const last = nodes[nodes.length - 1]
      const active = document.activeElement
      if (event.shiftKey && (active === first || !panel.contains(active))) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && (active === last || !panel.contains(active))) {
        event.preventDefault()
        first.focus()
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => document.removeEventListener('keydown', handleKeyDown)
  }, [])

  return (
    <div className="meal-modal-root">
      <div
        className="meal-modal-scrim"
        aria-hidden="true"
        onClick={() => {
          if (dismissRef.current) closeRef.current()
        }}
      />
      <div
        ref={panelRef}
        className={`meal-modal-panel meal-modal-panel--${variant} ${className}`}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
      >
        <div className="meal-modal__header">
          <h2 id={titleId} className="meal-modal__title">
            {title}
          </h2>
          <button
            type="button"
            className="meal-modal__close nl-pressable"
            aria-label="关闭"
            disabled={!dismissible}
            onClick={() => {
              if (dismissRef.current) closeRef.current()
            }}
          >
            <AppIcon name="close" size={20} />
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}

export interface MealSheetRowProps {
  icon: ReactNode
  title: string
  subtitle?: string
  tint: string
  container: string
  trailing?: ReactNode
  onClick: () => void
}

export function MealSheetRow({ icon, title, subtitle, tint, container, trailing, onClick }: MealSheetRowProps) {
  return (
    <div
      className="meal-sheet-row nl-pressable"
      role="button"
      tabIndex={0}
      onClick={onClick}
      onKeyDown={(event) => {
        if (event.key === 'Enter' || event.key === ' ') {
          event.preventDefault()
          onClick()
        }
      }}
    >
      <span className="meal-sheet-row__icon" style={{ color: tint, background: container }} aria-hidden="true">
        {icon}
      </span>
      <span className="meal-sheet-row__text">
        <span className="meal-sheet-row__title">{title}</span>
        {subtitle != null && <span className="meal-sheet-row__subtitle">{subtitle}</span>}
      </span>
      {trailing}
    </div>
  )
}

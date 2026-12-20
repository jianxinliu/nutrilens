/* [INPUT]: 依赖 React 的 useEffect/useId/useRef 与 ./components.css 的弹层样式 */
/* [OUTPUT]: 导出 DestructiveConfirmDialog；破坏性操作二次确认弹窗 */
/* [POS]: ui/components 的统一确认框，对应 Android ui/components/ConfirmDialog.kt；挂载即显示、Esc/遮罩取消 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { useEffect, useId, useRef } from 'react'
import './components.css'

export interface DestructiveConfirmDialogProps {
  title: string
  text: string
  confirmText: string
  onConfirm: () => void
  onDismiss: () => void
}

function focusableIn(element: HTMLElement): HTMLElement[] {
  return Array.from(
    element.querySelectorAll<HTMLElement>(
      'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])',
    ),
  )
}

/**
 * 破坏性操作确认框。确认按钮使用 error 色；点击确认先关闭再执行，
 * 避免异步操作期间弹窗残留。焦点进入弹窗并在卸载后回到原控件。
 */
export function DestructiveConfirmDialog({
  title,
  text,
  confirmText,
  onConfirm,
  onDismiss,
}: DestructiveConfirmDialogProps) {
  const titleId = useId()
  const textId = useId()
  const dialogRef = useRef<HTMLDivElement>(null)
  const dismissRef = useRef(onDismiss)
  dismissRef.current = onDismiss

  useEffect(() => {
    const previous =
      typeof document !== 'undefined' && document.activeElement instanceof HTMLElement
        ? document.activeElement
        : null
    dialogRef.current?.focus()

    function onKeyDown(event: KeyboardEvent): void {
      if (event.key === 'Escape') {
        event.preventDefault()
        dismissRef.current()
        return
      }
      if (event.key !== 'Tab' || !dialogRef.current) return
      const focusable = focusableIn(dialogRef.current)
      if (focusable.length === 0) {
        event.preventDefault()
        return
      }
      const first = focusable[0]
      const last = focusable[focusable.length - 1]
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault()
        first.focus()
      }
    }

    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      previous?.focus()
    }
  }, [])

  return (
    <div
      className="nl-dialog-layer"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onDismiss()
      }}
    >
      <div
        ref={dialogRef}
        className="nl-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        aria-describedby={textId}
        tabIndex={-1}
      >
        <h2 id={titleId} className="nl-dialog__title">
          {title}
        </h2>
        <p id={textId} className="nl-dialog__text">
          {text}
        </p>
        <div className="nl-dialog__actions">
          <button
            type="button"
            className="nl-dialog__button nl-dialog__button--cancel nl-pressable"
            onClick={onDismiss}
          >
            取消
          </button>
          <button
            type="button"
            className="nl-dialog__button nl-dialog__button--destructive nl-pressable"
            onClick={() => {
              onDismiss()
              onConfirm()
            }}
          >
            {confirmText}
          </button>
        </div>
      </div>
    </div>
  )
}

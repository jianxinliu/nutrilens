import { useEffect, useId, useRef, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { Screen } from '../../core/app/Navigation'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppTopBar } from '../../ui/components/Components'
import type { BackupFile, SettingsApp } from './app-types'
import './settings.css'

/** 二级页外壳：安全区顶栏 + 可滚动内容，底部为外壳 tab 栏留白。 */
export function SettingsPage({
  title,
  subtitle,
  onBack,
  actions,
  children
}: {
  title: string
  subtitle?: string | null
  onBack: () => void
  actions?: ReactNode
  children: ReactNode
}) {
  return (
    <div className="st-screen">
      <header className="st-topbar">
        <AppTopBar title={title} subtitle={subtitle} onBack={onBack} actions={actions} />
      </header>
      <main className="st-content">{children}</main>
    </div>
  )
}

/** 返回上一页；返回栈为空时回到「我的」根页。 */
export function goBack(app: SettingsApp, fallback: Screen = Screen.SETTINGS): void {
  if (!app.back()) app.navigate(fallback)
}

/** 44px 触控区域的开关，阻止事件冒泡以免触发外层可点击行。 */
export function SettingsSwitch({
  checked,
  onChange,
  label,
  disabled = false
}: {
  checked: boolean
  onChange: (next: boolean) => void
  label: string
  disabled?: boolean
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      className="st-switch"
      disabled={disabled}
      onClick={(event) => {
        event.stopPropagation()
        onChange(!checked)
      }}
      onKeyDown={(event) => event.stopPropagation()}
    >
      <span className="st-switch__track" aria-hidden="true">
        <span className="st-switch__thumb" />
      </span>
    </button>
  )
}

/**
 * 本分组共用的轻量模态框：portal 到 body、点击遮罩或按 Esc 关闭。
 * 以后若外壳提供统一的 ConfirmDialog / AppMessageHost，可替换为共享实现。
 */
export function SettingsDialog({
  title,
  children,
  footer,
  onDismiss
}: {
  title: string
  children?: ReactNode
  footer?: ReactNode
  onDismiss?: () => void
}) {
  const titleId = useId()
  const dialogRef = useRef<HTMLDivElement>(null)
  // 父组件每次渲染都会传入新闭包；用 ref 保存，避免重渲染时重跑聚焦与锁滚动。
  const dismissRef = useRef(onDismiss)
  dismissRef.current = onDismiss

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    const previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    // 编辑弹窗的 textarea 在提交阶段已用 autoFocus 聚焦，这里不抢走焦点。
    if (!dialog.contains(document.activeElement)) dialog.focus()

    const focusableSelector =
      'button:not(:disabled), [href], input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])'
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        if (!dismissRef.current) return
        event.stopPropagation()
        dismissRef.current()
        return
      }
      if (event.key !== 'Tab') return
      const focusable = Array.from(dialog.querySelectorAll<HTMLElement>(focusableSelector))
      const first = focusable[0]
      const last = focusable[focusable.length - 1]
      if (!first || !last) {
        event.preventDefault()
        dialog.focus()
        return
      }
      const active = document.activeElement
      if (event.shiftKey && (active === first || active === dialog)) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && active === last) {
        event.preventDefault()
        first.focus()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.body.style.overflow = previousOverflow
      if (previousFocus?.isConnected) previousFocus.focus()
    }
  }, [])

  return createPortal(
    <div
      className="st-overlay"
      onPointerDown={(event) => {
        if (event.target === event.currentTarget) onDismiss?.()
      }}
    >
      <div
        ref={dialogRef}
        className="st-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
      >
        <div className="st-dialog__header">
          <h2 id={titleId} className="st-dialog__title">
            {title}
          </h2>
          {onDismiss && (
            <button type="button" className="st-dialog__close" aria-label="关闭" onClick={onDismiss}>
              <AppIcon name="close" size={18} />
            </button>
          )}
        </div>
        {children != null && <div className="st-dialog__body">{children}</div>}
        {footer != null && <div className="st-dialog__footer">{footer}</div>}
      </div>
    </div>,
    document.body
  )
}

export type DialogActionVariant = 'default' | 'primary' | 'danger' | 'quiet'

export function DialogActionButton({
  text,
  onClick,
  variant = 'default',
  disabled = false
}: {
  text: string
  onClick: () => void
  variant?: DialogActionVariant
  disabled?: boolean
}) {
  const variantClass = variant === 'default' ? '' : ` st-dialog__button--${variant}`
  return (
    <button type="button" className={`st-dialog__button${variantClass}`} onClick={onClick} disabled={disabled}>
      {text}
    </button>
  )
}

/** 开启记忆前的说明确认框；文案对齐 Android，存储位置按浏览器环境表述。 */
export function MemoryConsentDialog({
  open,
  onClose,
  onEnable
}: {
  open: boolean
  onClose: () => void
  onEnable: () => void
}) {
  if (!open) return null
  return (
    <SettingsDialog
      title="开启记忆"
      onDismiss={onClose}
      footer={
        <>
          <DialogActionButton variant="primary" text="开启" onClick={onEnable} />
          <DialogActionButton variant="quiet" text="暂不" onClick={onClose} />
        </>
      }
    >
      <p>开启后，我会记住你的健康状况、饮食目标和忌口，回答与扫描提醒更贴合你。</p>
      <p>记忆只保存在当前浏览器里，可随时修改或删除。</p>
    </SettingsDialog>
  )
}

/** 用隐藏的 `<a download>` 触发浏览器下载导出的备份 zip。 */
export function downloadBackupFile(file: BackupFile): void {
  const url = URL.createObjectURL(file.blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = file.fileName
  anchor.rel = 'noopener'
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  // 延迟回收，给移动端浏览器留出开始下载的时间
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
}

/* [INPUT]: 依赖 React 的 useEffect/useRef、core 的 AppMessage 模型、./BrandIcons 的 AppIcon 与 ./components.css */
/* [OUTPUT]: 导出 AppMessageHost；渲染全局轻提示，durationMs > 0 时自动消失、<= 0 时保持到手动关闭，支持单个操作按钮 */
/* [POS]: ui/components 的全局提示宿主，对应 Android ui/components/AppMessageHost.kt；AppModel 写入消息，此层独立显示 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { useEffect, useRef } from 'react'
import type { AppMessage, AppMessageTone } from '../../core/logic/AppMessage'
import { AppIcon, type IconName } from './BrandIcons'
import './components.css'

const TONE_ICON: Record<AppMessageTone, IconName> = {
  INFO: 'info',
  SUCCESS: 'check-circle',
  WARNING: 'warning',
  ERROR: 'error',
}

export interface AppMessageHostProps {
  message: AppMessage | null
  onDismiss: () => void
}

/**
 * 全局轻提示：独立于页面布局的底部浮层，不推动内容。
 * 每条消息按 id 重启自动消失定时器，durationMs <= 0 表示不自动消失；
 * 点操作时先关闭再调用操作回调。
 */
export function AppMessageHost({ message, onDismiss }: AppMessageHostProps) {
  const dismissRef = useRef(onDismiss)
  dismissRef.current = onDismiss
  const messageId = message?.id
  const durationMs = message?.durationMs

  useEffect(() => {
    if (messageId === undefined || durationMs === undefined) return
    // 0 或非有限时长表示常驻，等待用户操作或下次消息替换。
    if (!Number.isFinite(durationMs) || durationMs <= 0) return
    const timer = window.setTimeout(() => dismissRef.current(), durationMs)
    return () => window.clearTimeout(timer)
  }, [messageId, durationMs])

  if (message == null) return null
  const tone = message.tone.toLowerCase()
  const actionLabel = message.actionLabel?.trim() ?? ''
  const hasAction = actionLabel !== '' && message.onAction != null

  return (
    <div className="nl-message-layer" aria-live={message.tone === 'ERROR' ? 'assertive' : 'polite'} aria-atomic="true">
      <div key={message.id} className={`nl-message nl-message--${tone}`}>
        <span className="nl-message__icon" aria-hidden="true">
          <AppIcon name={TONE_ICON[message.tone]} size={20} />
        </span>
        <span className="nl-message__text">{message.text}</span>
        {hasAction && message.onAction && (
          <button
            type="button"
            className="nl-message__action nl-pressable"
            onClick={() => {
              onDismiss()
              message.onAction?.()
            }}
          >
            {actionLabel}
          </button>
        )}
      </div>
    </div>
  )
}

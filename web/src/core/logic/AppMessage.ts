/* [INPUT]: 无外部依赖 */
/* [OUTPUT]: 导出 AppMessageTone、AppMessage 接口与 appMessage 默认值工厂 */
/* [POS]: core/logic 的全局轻提示模型，对应 Android app/vm/AppMessage.kt；AppModel 写入、UI 提示层渲染 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/** 全局轻提示的严重程度，对应不同的呈现样式。 */
export const AppMessageTone = {
  INFO: 'INFO',
  SUCCESS: 'SUCCESS',
  WARNING: 'WARNING',
  ERROR: 'ERROR',
} as const

export type AppMessageTone = (typeof AppMessageTone)[keyof typeof AppMessageTone]

/**
 * 一条全局轻提示。放在模型里，由全局提示宿主统一渲染，
 * 不占用任何页面布局，因此出现/消失都不会推动内容。
 */
export interface AppMessage {
  id: number
  text: string
  tone: AppMessageTone
  /** 自动消失毫秒数；<= 0 表示保持显示直到用户关闭、点操作或被下一条消息替换。 */
  durationMs: number
  actionLabel: string | null
  onAction: (() => void) | null
}

export function appMessage(
  id: number,
  text: string,
  init: Partial<Pick<AppMessage, 'tone' | 'durationMs' | 'actionLabel' | 'onAction'>> = {},
): AppMessage {
  return {
    id,
    text,
    tone: init.tone ?? AppMessageTone.INFO,
    durationMs: init.durationMs ?? 3500,
    actionLabel: init.actionLabel ?? null,
    onAction: init.onAction ?? null,
  }
}

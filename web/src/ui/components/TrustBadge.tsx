/* [INPUT]: 依赖 core 的 TrustOrigin 标注函数、./Components 的 StatusBadge 与 ./components.css */
/* [OUTPUT]: 导出 TrustBadge 与 TrustNote；来源未知时返回 null，已知时输出统一带“仅供参考”的标注 */
/* [POS]: ui/components 的结论来源标注层，对应 Android ui/components/TrustBadge.kt；结果页、餐卡、历史详情复用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import {
  trustOriginBadgeText,
  trustOriginLabel,
  type TrustOrigin,
} from '../../core/logic/TrustOrigin'
import { StatusBadge, StatusTone } from './Components'
import './components.css'

export interface TrustBadgeProps {
  origin: TrustOrigin | null
  className?: string
}

/** 结论来源徽标：来源未知时不声明任何来源。 */
export function TrustBadge({ origin, className }: TrustBadgeProps) {
  if (origin == null) return null
  return <StatusBadge text={trustOriginBadgeText(origin)} tone={StatusTone.INFO} className={className} />
}

export interface TrustNoteProps {
  origin: TrustOrigin | null
  note?: string | null
  className?: string
}

/** 卡片内联的纯文字来源说明，可补充一条具体依据。 */
export function TrustNote({ origin, note, className }: TrustNoteProps) {
  if (origin == null) return null
  const extra = note?.trim() ?? ''
  return (
    <p className={['nl-trust-note', className].filter(Boolean).join(' ')}>
      {extra === '' ? trustOriginBadgeText(origin) : `${trustOriginLabel(origin)} · ${extra} · 仅供参考`}
    </p>
  )
}

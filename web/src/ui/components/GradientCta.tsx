/* [INPUT]: 依赖 React 的 ReactNode、CtaStyle 调用参数与 ./components.css 的 CTA 样式 */
/* [OUTPUT]: 导出 CtaStyle 常量/类型与 GradientCta；提供 BOTANICAL/WARM 两套渐变主动作 */
/* [POS]: ui/components 的主行动卡，对应 Android ui/components/GradientCta.kt；用于包装识别与饮食记录入口 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { ReactNode } from 'react'
import './components.css'

export const CtaStyle = {
  BOTANICAL: 'BOTANICAL',
  WARM: 'WARM',
} as const

export type CtaStyle = (typeof CtaStyle)[keyof typeof CtaStyle]

export interface GradientCtaProps {
  title: string
  subtitle: string
  icon: ReactNode
  onClick: () => void
  compact?: boolean
  style?: CtaStyle
  className?: string
}

/**
 * 杂志风主行动卡：BOTANICAL 用于包装识别，WARM 用于饮食记录。
 * 常规态横排文案+右侧圆形图标，compact 态纵向排布；Neo 下切换粗墨描边与硬偏移影。
 */
export function GradientCta({
  title,
  subtitle,
  icon,
  onClick,
  compact = false,
  style = CtaStyle.BOTANICAL,
  className,
}: GradientCtaProps) {
  const tone = style === CtaStyle.WARM ? 'warm' : 'botanical'
  return (
    <button
      type="button"
      className={[
        'nl-cta',
        `nl-cta--${tone}`,
        compact ? 'nl-cta--compact' : '',
        'nl-pressable',
        className ?? '',
      ].filter(Boolean).join(' ')}
      onClick={onClick}
    >
      <span className="nl-cta__icon" aria-hidden="true">
        {icon}
      </span>
      <span className="nl-cta__text">
        <span className="nl-cta__title">{title}</span>
        <span className="nl-cta__subtitle">{subtitle}</span>
      </span>
    </button>
  )
}

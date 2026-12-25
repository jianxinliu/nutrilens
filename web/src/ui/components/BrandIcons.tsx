/* [INPUT]: 依赖 React 的 ReactNode、CSSProperties 与 ./components.css 的图标样式 */
/* [OUTPUT]: 导出 BrandLeafLensIcon、AppIcon 与 IconName；提供内联 SVG 品牌叶镜和通用线性图标 */
/* [POS]: ui/components 的品牌与应用图标层，对应 Android ui/components/BrandIcons.kt 及 Material 图标引用；供组件与页面复用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { CSSProperties, ReactNode } from 'react'
import './components.css'

const ICON_PATHS = {
  'arrow-left': <path d="M19 12H5m6 6-6-6 6-6" />,
  'chevron-left': <path d="m15 18-6-6 6-6" />,
  'chevron-right': <path d="m9 18 6-6-6-6" />,
  'chevron-down': <path d="m6 9 6 6 6-6" />,
  close: <path d="m6 6 12 12M18 6 6 18" />,
  search: (
    <>
      <circle cx="11" cy="11" r="7" />
      <path d="m20 20-4-4" />
    </>
  ),
  check: <path d="m5 12 4.5 4.5L19 7" />,
  info: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 11v5M12 7.5h.01" />
    </>
  ),
  'check-circle': (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="m8 12 2.5 2.5L16 9" />
    </>
  ),
  warning: (
    <>
      <path d="M12 3 2.8 19a1.3 1.3 0 0 0 1.1 2h16.2a1.3 1.3 0 0 0 1.1-2L12 3Z" />
      <path d="M12 9v5M12 17.5h.01" />
    </>
  ),
  error: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v6M12 17h.01" />
    </>
  ),
  plus: <path d="M12 5v14M5 12h14" />,
  minus: <path d="M5 12h14" />,
  edit: (
    <>
      <path d="M4 20h4L19 9l-4-4L4 16v4Z" />
      <path d="m13.5 6.5 4 4" />
    </>
  ),
  trash: (
    <>
      <path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5" />
    </>
  ),
  camera: (
    <>
      <path d="M4 8h3l1.5-2h7L17 8h3v11H4V8Z" />
      <circle cx="12" cy="13.5" r="3.2" />
    </>
  ),
  image: (
    <>
      <rect x="3" y="4" width="18" height="16" rx="2" />
      <circle cx="8.5" cy="9.5" r="1.5" />
      <path d="m21 15-5-5L5 20" />
    </>
  ),
  leaf: (
    <>
      <path d="M20 4c-8 0-14 4-14 11 0 2 1 4 3 5 5-1 11-5 11-16Z" />
      <path d="M5 20c2-5 5-8 10-11" />
    </>
  ),
  sprout: (
    <>
      <path d="M12 20v-9" />
      <path d="M12 11c0-4-3-7-7-7 0 4 3 7 7 7Z" />
      <path d="M12 13c0-3.5 2.8-6 6.5-6 0 3.5-2.8 6-6.5 6Z" />
      <path d="M7 20h10" />
    </>
  ),
  utensils: (
    <>
      <path d="M7 3v7M4 3v4a3 3 0 0 0 6 0V3M7 10v11" />
      <path d="M15 3v18M15 3c3 1 4 3 4 6s-1 4-4 4" />
    </>
  ),
  book: (
    <>
      <path d="M5 4h14v16H5zM8 4v16M5 8h3" />
      <path d="M11.5 8.5h4.5M11.5 12h4.5" />
    </>
  ),
  history: (
    <>
      <path d="M4 12a8 8 0 1 0 2.3-5.6L4 9M4 4v5h5" />
      <path d="M12 8v4l3 2" />
    </>
  ),
  chat: <path d="M4 5h16v11H9l-5 4V5Z" />,
  person: (
    <>
      <circle cx="12" cy="8" r="4" />
      <path d="M4 21c0-4 3.5-7 8-7s8 3 8 7" />
    </>
  ),
  home: <path d="m3 11 9-8 9 8M5 10v10h14V10M9.5 20v-6h5v6" />,
  clock: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l3 2" />
    </>
  ),
  water: <path d="M12 2.5C9 7 5 10.5 5 15a7 7 0 0 0 14 0c0-4.5-4-8-7-12.5Z" />,
  heart: <path d="M20.8 5.6a5 5 0 0 0-7.1 0L12 7.3l-1.7-1.7a5 5 0 1 0-7.1 7.1L12 21l8.8-8.3a5 5 0 0 0 0-7.1Z" />,
  scan: <path d="M4 8V5a1 1 0 0 1 1-1h3M16 4h3a1 1 0 0 1 1 1v3M20 16v3a1 1 0 0 1-1 1h-3M8 20H5a1 1 0 0 1-1-1v-3M4 12h16" />,
  shield: (
    <>
      <path d="M12 3 5 6v6c0 4.5 3 7.5 7 9 4-1.5 7-4.5 7-9V6l-7-3Z" />
      <path d="m9.5 12 1.8 1.8 3.4-3.6" />
    </>
  ),
  sparkles: (
    <>
      <path d="m12 3 1.6 4.4L18 9l-4.4 1.6L12 15l-1.6-4.4L6 9l4.4-1.6L12 3Z" />
      <path d="M18.5 14.5 19.3 17 21.5 17.8 19.3 18.6 18.5 21 17.7 18.6 15.5 17.8 17.7 17 18.5 14.5Z" />
    </>
  ),
  flask: (
    <>
      <path d="M9 3h6M10 3v5.5L5.2 17.5A2 2 0 0 0 7 20.5h10a2 2 0 0 0 1.8-3L14 8.5V3" />
      <path d="M7.5 15h9" />
    </>
  ),
} satisfies Record<string, ReactNode>

export type IconName = keyof typeof ICON_PATHS

export interface AppIconProps {
  name: IconName
  size?: number | string
  className?: string
  /** 提供标题时作为有名称的图像暴露给辅助技术；默认视为装饰性图标。 */
  title?: string
  strokeWidth?: number
}

/**
 * 无图标库依赖的通用线性图标。路径按 24×24 画布居中绘制，颜色跟随 currentColor。
 */
export function AppIcon({ name, size = 24, className, title, strokeWidth = 1.8 }: AppIconProps) {
  return (
    <svg
      className={['nl-icon', className].filter(Boolean).join(' ')}
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="round"
      strokeLinejoin="round"
      role={title ? 'img' : undefined}
      aria-label={title}
      aria-hidden={title ? undefined : 'true'}
      focusable="false"
    >
      {ICON_PATHS[name]}
    </svg>
  )
}

export interface BrandLeafLensIconProps {
  selected: boolean
  tint?: string
  size?: number
  className?: string
}

/**
 * 食鉴品牌双态图标（叶片 + 光学镜片 + 暖陶土亮果），路径与 Android 画布逐点对齐。
 */
export function BrandLeafLensIcon({
  selected,
  tint = 'currentColor',
  size = 22,
  className,
}: BrandLeafLensIconProps) {
  const style = {
    width: size,
    height: size,
    '--nl-brand-tint': tint,
  } as CSSProperties
  const stroke = selected ? 2 : 1.7
  const dotFill = selected ? 'var(--accent-500)' : 'var(--nl-brand-tint)'
  return (
    <svg
      className={[
        'nl-brand-leaf',
        selected ? 'nl-brand-leaf--selected' : '',
        className,
      ].filter(Boolean).join(' ')}
      style={style}
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
      focusable="false"
    >
      <path
        className="nl-brand-leaf__leaf"
        d="M5.2 18.8C3.6 13 6.2 6.2 13.2 4.4c2.4-.6 4.8-.5 6.4 0 .5 1.6.6 4 0 6.4-1.8 7-8.6 9.6-14.4 8Z"
        stroke="var(--nl-brand-tint)"
        strokeWidth={stroke}
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <path
        d="M4 20 7.2 16.8"
        stroke="var(--nl-brand-tint)"
        strokeWidth={stroke}
        strokeLinecap="round"
      />
      <circle
        className="nl-brand-leaf__lens"
        cx="12.6"
        cy="11.6"
        r="3.4"
        stroke="var(--nl-brand-tint)"
        strokeWidth={selected ? 1.75 : 1.55}
      />
      <circle cx="16.2" cy="8" r={selected ? 1.55 : 1.15} fill={dotFill} />
    </svg>
  )
}

/**
 * [INPUT]: 依赖 React 的 ReactNode 类型、Components 的 EditorialNoteCard、BrandIcons 的 AppIcon 与 ./reference.css
 * [OUTPUT]: 导出 FilterChips（单选/可取消筛选芯片行）、LookupStatus（补查进度/结果提示）、Chevron（展开箭头）与 PageSection
 * [POS]: features/reference 的局部展示小件，只服务参考/工具页，不替代 ui/components 的通用组件
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import type { ReactNode } from 'react'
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
}

/**
 * 换行排列的筛选芯片：每项最小 44px 高，窄屏下整行折行而不横向滚动。
 * 选中态用 aria-pressed 暴露给读屏。
 */
export function FilterChips({ options, selectedKey, onSelect, ariaLabel }: FilterChipsProps) {
  return (
    <div className="ref-chips" role="group" aria-label={ariaLabel}>
      {options.map((option) => {
        const selected = option.key === selectedKey
        return (
          <button
            key={option.key}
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

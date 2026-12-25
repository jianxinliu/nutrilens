/**
 * [INPUT]: 依赖 React hook、通用按钮/搜索/图标组件、quickSearch 与 HomeApp 局部契约
 * [OUTPUT]: 导出 Modal、ConfirmDialog、SheetRow、QuickSearchSheet、WaterCupDialog
 * [POS]: 首页与记录页的弹层基础件和全局速查面板；Modal 遮罩只在按下发生在遮罩上时触发关闭，不直接读写数据层
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useId, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { acquireScrollLock } from '../../ui/app/scrollLock'
import { AppIcon } from '../../ui/components/BrandIcons'
import { EditorialSearchBar, IconTile, PrimaryButton, SecondaryButton } from '../../ui/components/Components'
import { quickSearch } from './homeModel'
import type { HomeApp } from './types'

export type ModalVariant = 'dialog' | 'sheet'

export interface ModalProps {
  title: string
  onClose: () => void
  variant?: ModalVariant
  dismissible?: boolean
  className?: string
  children: ReactNode
}

/** 轻量弹层：遮罩点击与 Escape 关闭，打开时把焦点移入并把 Tab 留在弹层内。 */
export function Modal({ title, onClose, variant = 'dialog', dismissible = true, className = '', children }: ModalProps) {
  const titleId = useId()
  const panelRef = useRef<HTMLDivElement>(null)
  const closeRef = useRef(onClose)
  const dismissRef = useRef(dismissible)
  const scrimPressedRef = useRef(false)
  closeRef.current = onClose
  dismissRef.current = dismissible

  useLayoutEffect(() => acquireScrollLock(), [])

  useEffect(() => {
    const previous = document.activeElement instanceof HTMLElement ? document.activeElement : null
    const panel = panelRef.current
    const focusable = panel?.querySelector<HTMLElement>(
      'input:not([disabled]), textarea:not([disabled]), button:not([disabled]), [tabindex]:not([tabindex="-1"])',
    )
    ;(focusable ?? panel)?.focus({ preventScroll: true })
    return () => {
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
    <div className="home-modal-root">
      <div
        className="home-modal-scrim"
        aria-hidden="true"
        onPointerDown={() => {
          scrimPressedRef.current = true
        }}
        onPointerCancel={() => {
          scrimPressedRef.current = false
        }}
        onClick={(event) => {
          // 长按记录打开菜单后抬手，浏览器会把合成 click 派发到新出现的遮罩上；
          // 只有按下确实发生在遮罩上（或键盘/辅助技术触发的 detail=0 click）才关闭。
          const pressedOnScrim = scrimPressedRef.current
          scrimPressedRef.current = false
          if (dismissRef.current && (pressedOnScrim || event.detail === 0)) closeRef.current()
        }}
      />
      <div
        ref={panelRef}
        className={`home-modal-panel home-modal-panel--${variant} ${className}`}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
      >
        <div className="home-modal__header">
          <h2 id={titleId} className="home-modal__title">
            {title}
          </h2>
          <button
            type="button"
            className="home-modal__close nl-pressable"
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

export interface ConfirmDialogProps {
  title: string
  message: string
  confirmLabel: string
  cancelLabel?: string
  destructive?: boolean
  onConfirm: () => void
  onCancel: () => void
}

export function ConfirmDialog({
  title,
  message,
  confirmLabel,
  cancelLabel = '取消',
  destructive = true,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  return (
    <Modal title={title} onClose={onCancel} variant="dialog">
      <p className="home-modal__message">{message}</p>
      <div className="home-modal__actions">
        <SecondaryButton text={cancelLabel} onClick={onCancel} />
        <PrimaryButton
          text={confirmLabel}
          onClick={onConfirm}
          className={destructive ? 'home-button--danger' : undefined}
        />
      </div>
    </Modal>
  )
}

export interface SheetRowProps {
  icon: ReactNode
  thumbUrl?: string
  title: string
  subtitle?: string
  tint?: string
  container?: string
  trailing?: ReactNode
  onClick: () => void
}

/** 弹层内的图标行；主点击区与右侧附加按钮分开，避免按钮嵌套。 */
export function SheetRow({ icon, thumbUrl, title, subtitle, tint, container, trailing, onClick }: SheetRowProps) {
  return (
    <div className="home-sheet-row-wrap">
      <button type="button" className="home-sheet-row nl-pressable" onClick={onClick}>
        {thumbUrl ? (
          <img
            src={thumbUrl}
            alt=""
            width={38}
            height={38}
            loading="lazy"
            decoding="async"
            className="home-sheet-row__thumb"
          />
        ) : (
          <IconTile icon={icon} size={38} tint={tint} container={container} />
        )}
        <span className="home-sheet-row__text">
          <span className="home-sheet-row__title">{title}</span>
          {subtitle && <span className="home-sheet-row__subtitle">{subtitle}</span>}
        </span>
        {!trailing && (
          <span className="home-sheet-row__chevron" aria-hidden="true">
            <AppIcon name="chevron-right" size={18} />
          </span>
        )}
      </button>
      {trailing}
    </div>
  )
}

/** 全局速查：空白时列快捷操作，有输入时防抖 160ms 查询四类本地百科。 */
export function QuickSearchSheet({ app, onClose }: { app: HomeApp; onClose: () => void }) {
  const [query, setQuery] = useState('')
  const [debounced, setDebounced] = useState('')

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(query), 160)
    return () => window.clearTimeout(timer)
  }, [query])

  const q = debounced.trim()
  const { hits } = quickSearch(debounced)
  const runThenClose = (action: () => void) => {
    onClose()
    action()
  }

  return (
    <Modal title="全局速查" variant="sheet" onClose={onClose} className="home-quick-sheet">
      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder="搜添加剂、GB 标准、当季蔬菜、GI、食养食安…"
        ariaLabel="全局速查"
      />
      {q === '' ? (
        <section className="home-sheet-section" aria-label="快捷操作">
          <p className="home-sheet-label">快捷操作</p>
          <div className="home-sheet-list">
            <SheetRow
              icon={<AppIcon name="camera" size={18} />}
              title="拍照识别食品包装"
              tint="var(--brand)"
              container="var(--brand-soft)"
              onClick={() => runThenClose(() => app.openScan())}
            />
            <SheetRow
              icon={<AppIcon name="water" size={18} />}
              title={`快捷喝一杯水 (+${app.waterCupMl} ml)`}
              tint="var(--info)"
              container="var(--info-soft)"
              onClick={() => runThenClose(() => app.addWaterCup())}
            />
            <SheetRow
              icon={<AppIcon name="chat" size={18} />}
              title="进入 AI 营养顾问"
              tint="var(--accent)"
              container="var(--accent-soft)"
              onClick={() => runThenClose(() => app.openConsult())}
            />
          </div>
        </section>
      ) : hits.length > 0 ? (
        <section className="home-sheet-section" aria-label="速查结果">
          <p className="home-sheet-label">本地百科 · {hits.length} 条</p>
          <div className="home-sheet-list">
            {hits.map((hit) => (
              <SheetRow
                key={hit.key}
                thumbUrl={hit.imageUrl}
                icon={
                  <AppIcon
                    name={
                      hit.kind === 'additive'
                        ? 'book'
                        : hit.kind === 'standard'
                          ? 'check-circle'
                          : hit.kind === 'vegetable'
                            ? 'sprout'
                            : hit.kind === 'herb_safety'
                              ? 'shield'
                              : 'leaf'
                    }
                    size={18}
                  />
                }
                title={hit.title}
                subtitle={hit.subtitle}
                tint={
                  hit.kind === 'additive'
                    ? 'var(--accent)'
                    : hit.kind === 'standard'
                      ? 'var(--info)'
                      : hit.kind === 'vegetable'
                        ? 'var(--success)'
                        : hit.kind === 'herb_safety'
                          ? 'var(--warm-accent, var(--accent))'
                          : 'var(--brand)'
                }
                container={
                  hit.kind === 'additive'
                    ? 'var(--accent-soft)'
                    : hit.kind === 'standard'
                      ? 'var(--info-soft)'
                      : hit.kind === 'vegetable'
                        ? 'var(--success-soft)'
                        : hit.kind === 'herb_safety'
                          ? 'var(--accent-soft)'
                          : 'var(--brand-soft)'
                }
                onClick={() =>
                  runThenClose(() => {
                    if (hit.kind === 'additive') app.openAdditiveLibrary(hit.query)
                    else if (hit.kind === 'standard') app.openFoodStandards(hit.query)
                    else if (hit.kind === 'vegetable') app.openSeasonalVegetables(hit.query)
                    else if (hit.kind === 'herb_safety') app.openFoodHerbSafety?.(hit.query)
                    else app.openGlycemicIndex(hit.query)
                  })
                }
              />
            ))}
          </div>
        </section>
      ) : (
        <section className="home-sheet-section home-sheet-empty" aria-label="未匹配提示">
          <p className="home-sheet-empty__text">本地百科未匹配「{q}」。</p>
          <SheetRow
            icon={<AppIcon name="chat" size={18} />}
            title={`去问 AI 顾问「${q}」`}
            tint="var(--brand)"
            container="var(--brand-soft)"
            onClick={() => runThenClose(() => app.openConsult())}
          />
        </section>
      )}
    </Modal>
  )
}

const CUP_OPTIONS = [100, 150, 200, 250, 300, 350, 500, 750] as const

export interface WaterCupDialogProps {
  currentMl: number
  onSelect: (ml: number) => void
  onClose: () => void
}

export function WaterCupDialog({ currentMl, onSelect, onClose }: WaterCupDialogProps) {
  const current = Math.round(currentMl)
  return (
    <Modal title="一杯水多少毫升" variant="dialog" onClose={onClose}>
      <p className="home-modal__message">选常用杯量，后续「喝一杯」默认按此记录。</p>
      <div className="home-cup-grid" role="group" aria-label="常用杯量">
        {CUP_OPTIONS.map((ml) => {
          const active = current === ml
          return (
            <button
              key={ml}
              type="button"
              className={`home-cup-option nl-pressable ${active ? 'is-active' : ''}`}
              aria-pressed={active}
              onClick={() => onSelect(ml)}
            >
              <span className="home-cup-option__ml">{ml} ml</span>
              {active && <span className="home-cup-option__mark">当前</span>}
            </button>
          )
        })}
      </div>
      <div className="home-modal__actions">
        <SecondaryButton text="关闭" onClick={onClose} />
      </div>
    </Modal>
  )
}

const QUICK_GOALS = ['减脂控制体重', '控糖稳血糖', '增肌长力量', '清淡少油盐', '吃得均衡健康'] as const
const QUICK_HEALTH = ['控糖 / 控碳水', '血压偏高', '尿酸偏高', '备孕 / 孕期', '无特殊限制'] as const

export interface UserProfileDialogProps {
  initialNickname: string
  onSave: (nickname: string, goal?: string, health?: string) => void
  onClose: () => void
}

/** 首页「认识一下你」弹层：设置称呼（兼作多用户云备份空间名），顺手可选目标与关注点。 */
export function UserProfileDialog({ initialNickname, onSave, onClose }: UserProfileDialogProps) {
  const [nickname, setNickname] = useState(initialNickname)
  const [goal, setGoal] = useState('')
  const [health, setHealth] = useState('')

  return (
    <Modal title={initialNickname ? '修改称呼与偏好' : '认识一下你'} variant="dialog" onClose={onClose}>
      <p className="home-modal__message">
        起一个称呼，首页与 AI 顾问都会这样叫你；私有云备份也会按称呼自动隔开，多人共用互不串数据。
      </p>
      <label className="home-profile-field">
        <span className="home-profile-field__label">怎么称呼你？</span>
        <input
          type="text"
          className="home-profile-field__input"
          maxLength={24}
          value={nickname}
          placeholder="如 小明、妈妈、Kevin"
          onChange={(e) => setNickname(e.target.value)}
        />
      </label>
      <div className="home-profile-group">
        <span className="home-profile-field__label">最近的饮食目标（可选）</span>
        <div className="home-profile-chips">
          {QUICK_GOALS.map((item) => {
            const active = goal === item
            return (
              <button
                key={item}
                type="button"
                className={`home-profile-chip nl-pressable ${active ? 'is-active' : ''}`}
                aria-pressed={active}
                onClick={() => setGoal(active ? '' : item)}
              >
                {item}
              </button>
            )
          })}
        </div>
      </div>
      <div className="home-profile-group">
        <span className="home-profile-field__label">需要特别留意（可选）</span>
        <div className="home-profile-chips">
          {QUICK_HEALTH.map((item) => {
            const active = health === item
            return (
              <button
                key={item}
                type="button"
                className={`home-profile-chip nl-pressable ${active ? 'is-active' : ''}`}
                aria-pressed={active}
                onClick={() => setHealth(active ? '' : item)}
              >
                {item}
              </button>
            )
          })}
        </div>
      </div>
      <div className="home-modal__actions">
        <SecondaryButton text="稍后再说" onClick={onClose} />
        <PrimaryButton
          text="保存"
          onClick={() => {
            onSave(nickname.trim(), goal || undefined, health || undefined)
            onClose()
          }}
        />
      </div>
    </Modal>
  )
}


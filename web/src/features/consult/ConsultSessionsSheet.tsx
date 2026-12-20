/**
 * [INPUT]: consultSessions/currentConsultId 与新建/打开/删除/重命名/置顶回调；open 控制抽屉显隐。
 * [OUTPUT]: 会话历史抽屉：今天/昨天/近 7 天/更早 分组、置顶/重命名/删除、新建。
 * [POS]: web/src/features/consult/ConsultSessionsSheet.tsx — 对齐 Android ConsultHistorySheet。
 * [PROTOCOL]: 分组逻辑在 consultLogic.groupConsultSessions；动作全部由页面转交 AppModel。
 */
import { useEffect, useState } from 'react'
import type { ConsultSessionEntity } from '../../core/data/Entities'
import { AppIcon } from '../../ui/components/BrandIcons'
import { consultSessionTitle, groupConsultSessions } from './consultLogic'

export interface ConsultSessionsSheetProps {
  open: boolean
  sessions: ConsultSessionEntity[]
  currentId: number | null
  onClose: () => void
  onNew: () => void
  onOpen: (id: number) => void
  onDelete: (id: number) => void
  onRename: (id: number, title: string) => void
  onTogglePin: (id: number) => void
}

export function ConsultSessionsSheet({
  open,
  sessions,
  currentId,
  onClose,
  onNew,
  onOpen,
  onDelete,
  onRename,
  onTogglePin,
}: ConsultSessionsSheetProps) {
  const [menuFor, setMenuFor] = useState<number | null>(null)
  const [renameTarget, setRenameTarget] = useState<ConsultSessionEntity | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<ConsultSessionEntity | null>(null)
  const [renameText, setRenameText] = useState('')

  useEffect(() => {
    if (!open) {
      setMenuFor(null)
      setRenameTarget(null)
      setDeleteTarget(null)
    }
  }, [open])

  useEffect(() => {
    if (!open) return
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      if (renameTarget || deleteTarget) {
        setRenameTarget(null)
        setDeleteTarget(null)
      } else {
        setMenuFor(null)
        onClose()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [open, renameTarget, deleteTarget, onClose])

  // 抽屉打开期间锁住底层页面滚动
  useEffect(() => {
    if (!open) return
    const prev = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.body.style.overflow = prev
    }
  }, [open])

  if (!open) return null
  const groups = groupConsultSessions(sessions)

  return (
    <div className="consult-sheet-layer">
      <div className="consult-sheet__scrim" aria-hidden="true" onClick={onClose} />
      <aside className="consult-sheet" role="dialog" aria-modal="true" aria-label="咨询记录">
        <div className="consult-sheet__head">
          <div className="consult-sheet__titles">
            <div className="consult-sheet__eyebrow">食鉴 · 对话档案</div>
            <h2 className="consult-sheet__title">咨询记录</h2>
          </div>
          <div className="consult-sheet__head-actions">
            <button
              type="button"
              className="consult-sheet__new"
              onClick={() => {
                setMenuFor(null)
                onNew()
              }}
            >
              <AppIcon name="plus" size={15} />
              <span>新对话</span>
            </button>
            <button type="button" className="consult-sheet__close" aria-label="关闭咨询记录" onClick={onClose}>
              <AppIcon name="close" size={18} />
            </button>
          </div>
        </div>

        <div className="consult-sheet__scroll">
          {sessions.length === 0 ? (
            <p className="consult-sheet__empty">还没有历史对话</p>
          ) : (
            groups.map((group) => (
              <section key={group.label} aria-label={group.label}>
                <h3 className="consult-sheet__group">{group.label}</h3>
                {group.sessions.map((s) => {
                  const selected = s.id === currentId
                  const title = consultSessionTitle(s.title)
                  const menuOpen = menuFor === s.id
                  return (
                    <div key={s.id} className={`consult-session${selected ? ' is-selected' : ''}`}>
                      <div className="consult-session__row">
                        <button
                          type="button"
                          className="consult-session__main"
                          aria-current={selected ? 'true' : undefined}
                          onClick={() => onOpen(s.id)}
                        >
                          {s.pinned && (
                            <span className="consult-session__pin" role="img" aria-label="已置顶">
                              <AppIcon name="leaf" size={14} />
                            </span>
                          )}
                          <span className="consult-session__title">{title}</span>
                        </button>
                        <button
                          type="button"
                          className="consult-session__more"
                          aria-label={`更多操作：${title}`}
                          aria-expanded={menuOpen}
                          onClick={() => setMenuFor(menuOpen ? null : s.id)}
                        >
                          <span aria-hidden="true">⋮</span>
                        </button>
                      </div>
                      {menuOpen && (
                        <div className="consult-session__menu" role="menu" aria-label={`${title} 的操作`}>
                          <button
                            type="button"
                            role="menuitem"
                            className="consult-session__menu-item"
                            onClick={() => {
                              setMenuFor(null)
                              onTogglePin(s.id)
                            }}
                          >
                            {s.pinned ? '取消置顶' : '置顶'}
                          </button>
                          <button
                            type="button"
                            role="menuitem"
                            className="consult-session__menu-item"
                            onClick={() => {
                              setMenuFor(null)
                              setRenameText(s.title)
                              setRenameTarget(s)
                            }}
                          >
                            重命名
                          </button>
                          <button
                            type="button"
                            role="menuitem"
                            className="consult-session__menu-item consult-session__menu-item--danger"
                            onClick={() => {
                              setMenuFor(null)
                              setDeleteTarget(s)
                            }}
                          >
                            删除
                          </button>
                        </div>
                      )}
                    </div>
                  )
                })}
              </section>
            ))
          )}
        </div>
      </aside>

      {renameTarget && (
        <div className="consult-dialog-layer" role="presentation">
          <div className="consult-dialog__scrim" aria-hidden="true" onClick={() => setRenameTarget(null)} />
          <div className="consult-dialog" role="dialog" aria-modal="true" aria-label="重命名">
            <h3 className="consult-dialog__title">重命名</h3>
            <label className="consult-dialog__label" htmlFor="consult-rename-input">
              标题
            </label>
            <input
              id="consult-rename-input"
              className="consult-dialog__input"
              type="text"
              autoFocus
              maxLength={30}
              value={renameText}
              onChange={(event) => setRenameText(event.currentTarget.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter') {
                  event.preventDefault()
                  onRename(renameTarget.id, renameText.trim())
                  setRenameTarget(null)
                }
              }}
            />
            <div className="consult-dialog__actions">
              <button type="button" className="consult-text-button" onClick={() => setRenameTarget(null)}>
                取消
              </button>
              <button
                type="button"
                className="consult-text-button consult-text-button--primary"
                onClick={() => {
                  onRename(renameTarget.id, renameText.trim())
                  setRenameTarget(null)
                }}
              >
                保存
              </button>
            </div>
          </div>
        </div>
      )}

      {deleteTarget && (
        <div className="consult-dialog-layer" role="presentation">
          <div className="consult-dialog__scrim" aria-hidden="true" onClick={() => setDeleteTarget(null)} />
          <div className="consult-dialog" role="alertdialog" aria-modal="true" aria-label="删除这段对话？">
            <h3 className="consult-dialog__title">删除这段对话？</h3>
            <p className="consult-dialog__body">
              「{consultSessionTitle(deleteTarget.title)}」的全部消息会被删除，无法恢复。
            </p>
            <div className="consult-dialog__actions">
              <button type="button" className="consult-text-button" onClick={() => setDeleteTarget(null)}>
                取消
              </button>
              <button
                type="button"
                className="consult-text-button consult-text-button--danger"
                onClick={() => {
                  onDelete(deleteTarget.id)
                  setDeleteTarget(null)
                }}
              >
                删除
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

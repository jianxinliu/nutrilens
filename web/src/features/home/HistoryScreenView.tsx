/**
 * [INPUT]: 依赖 AppContext、ScanSessions、Components、HomeSheets、Photos 与 homeModel
 * [OUTPUT]: 导出零参数页面组件 HistoryScreenView
 * [POS]: 记录页：按名称搜索、结论筛选、按天折叠、AI 点评、左滑记一餐/删除、长按/更多菜单与清空确认
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'
import { AppIcon } from '../../ui/components/BrandIcons'
import { EmptyHistoryIllustration } from '../../ui/components/EditorialIllustrations'
import {
  AppCard,
  EmptyState,
  EditorialSearchBar,
  PrimaryButton,
  StatusBadge,
  severityTone,
} from '../../ui/components/Components'
import { ScanSessions } from '../../core/data/ScanSessions'
import type { HistoryEntity } from '../../core/data/Entities'
import type { HistoryTag } from '../../core/data/SettingsStore'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { PhotoThumb } from './Photos'
import { ConfirmDialog, Modal } from './HomeSheets'
import { ProductCompareSheet } from './ProductCompareSheet'
import {
  HISTORY_FILTERS,
  filterHistory,
  formatHistoryTime,
  historyCounts,
  initialCollapsedDayKeys,
  type HistoryFilterKey,
} from './homeModel'
import type { HistoryApp } from './types'
import './home.css'

type ConfirmState = { kind: 'delete'; item: HistoryEntity } | { kind: 'clear' } | null

function useNow(): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 60_000)
    return () => window.clearInterval(timer)
  }, [])
  return now
}

function filterCount(counts: ReturnType<typeof historyCounts>, key: HistoryFilterKey): number {
  if (key === 'GOOD') return counts.good
  if (key === 'ATTENTION') return counts.attention
  return counts.all
}

export function HistoryScreenView() {
  const app = useApp<HistoryApp>()
  useAppState(app)
  const now = useNow()
  const history = app.historyForDisplay
  const [query, setQuery] = useState('')
  const [filter, setFilter] = useState<HistoryFilterKey | 'FAV' | 'AVOID'>('ALL')
  const [collapsed, setCollapsed] = useState<Set<number>>(() => new Set())
  const [selected, setSelected] = useState<HistoryEntity | null>(null)
  const [confirmState, setConfirmState] = useState<ConfirmState>(null)
  const [openSwipeId, setOpenSwipeId] = useState<number | null>(null)
  const [compareMode, setCompareMode] = useState(false)
  const [compareIds, setCompareIds] = useState<number[]>([])
  const [topbarMenuOpen, setTopbarMenuOpen] = useState(false)

  const historyTags = app.historyTags
  const tagOf = (item: HistoryEntity): HistoryTag | null => app.getHistoryTag?.(item) ?? null
  const favCount = history.reduce((n, it) => n + (tagOf(it) === 'fav' ? 1 : 0), 0)
  const avoidCount = history.reduce((n, it) => n + (tagOf(it) === 'avoid' ? 1 : 0), 0)
  const counts = useMemo(() => historyCounts(history), [history])
  const filtered = useMemo(() => {
    void historyTags
    if (filter === 'FAV' || filter === 'AVOID') {
      const target: HistoryTag = filter === 'FAV' ? 'fav' : 'avoid'
      const byQuery = filterHistory(history, query, 'ALL')
      return byQuery.filter((it) => (app.getHistoryTag?.(it) ?? null) === target)
    }
    return filterHistory(history, query, filter)
  }, [history, query, filter, app, historyTags])
  const days = useMemo(() => ScanSessions.groupByDay(filtered), [filtered])
  const searching = query.trim() !== '' || filter !== 'ALL'
  const collapsedInitialized = useRef(false)
  const comparePair = useMemo(() => {
    if (compareIds.length !== 2) return null
    const a = history.find((it) => it.id === compareIds[0])
    const b = history.find((it) => it.id === compareIds[1])
    return a && b ? ([a, b] as const) : null
  }, [compareIds, history])

  const toggleComparePick = (item: HistoryEntity) => {
    setCompareIds((prev) => {
      if (prev.includes(item.id)) return prev.filter((id) => id !== item.id)
      if (prev.length >= 2) return [prev[1]!, item.id]
      return [...prev, item.id]
    })
  }

  useEffect(() => {
    // 首次拿到记录时默认收起较早的日期；之后搜索、筛选与新增记录都保留用户的展开选择。
    if (collapsedInitialized.current || days.length === 0) return
    collapsedInitialized.current = true
    setCollapsed(initialCollapsedDayKeys(days))
  }, [days])

  const toggleDay = (key: number) => {
    if (searching) return
    setCollapsed((prev) => {
      const next = new Set(prev)
      if (next.has(key)) next.delete(key)
      else next.add(key)
      return next
    })
  }

  return (
    <div className="history-page">
      <header className="history-topbar">
        <div className="history-topbar__text">
          <h1 className="history-title">
            记录
            {history.length > 0 && <span className="history-title__count">{history.length}</span>}
          </h1>
        </div>
        {history.length > 0 && (
          <div className="history-topbar__actions">
            {compareMode ? (
              <button
                type="button"
                className="history-pk-pill is-active nl-pressable"
                aria-pressed="true"
                onClick={() => {
                  setCompareMode(false)
                  setCompareIds([])
                }}
              >
                <span>退出对比</span>
              </button>
            ) : (
              <>
                <button type="button" className="history-scan-pill nl-pressable" onClick={() => app.openScan()}>
                  <AppIcon name="camera" size={15} />
                  <span>拍一张</span>
                </button>
                <button
                  type="button"
                  className="history-icon-button nl-pressable"
                  aria-label="更多管理操作"
                  aria-haspopup="dialog"
                  aria-expanded={topbarMenuOpen}
                  onClick={() => setTopbarMenuOpen(true)}
                >
                  <span className="history-more-dots" aria-hidden="true">
                    <span />
                    <span />
                    <span />
                  </span>
                </button>
              </>
            )}
          </div>
        )}
      </header>

      {history.length === 0 ? (
        <AppCard contentPadding="16px" elevated={false} border className="history-empty">
          <EmptyState
            illustration={<EmptyHistoryIllustration />}
            title="还没有记录"
            subtitle="扫描标签后会保存在这里"
          />
          <PrimaryButton
            text="去拍照识别"
            icon={<AppIcon name="camera" size={18} />}
            onClick={() => app.openScan()}
          />
        </AppCard>
      ) : (
        <>
          <div className="history-controls">
            <EditorialSearchBar
              value={query}
              onValueChange={setQuery}
              placeholder="按名称搜索已扫描食品…"
              ariaLabel="搜索历史记录"
              className="history-search"
            />
            <div className="history-filters" role="tablist" aria-label="按结论筛选">
              {HISTORY_FILTERS.map((option) => {
                const active = filter === option.key
                return (
                  <button
                    key={option.key}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    className={`history-filter nl-pressable${active ? ' history-filter--active' : ''}`}
                    onClick={() => setFilter(option.key)}
                  >
                    {option.label} {filterCount(counts, option.key)}
                  </button>
                )
              })}
              <button
                type="button"
                role="tab"
                aria-selected={filter === 'FAV'}
                className={`history-filter nl-pressable${filter === 'FAV' ? ' history-filter--active' : ''}`}
                onClick={() => setFilter('FAV')}
              >
                常购 {favCount}
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={filter === 'AVOID'}
                className={`history-filter nl-pressable${filter === 'AVOID' ? ' history-filter--active' : ''}`}
                onClick={() => setFilter('AVOID')}
              >
                避雷 {avoidCount}
              </button>
            </div>
            {compareMode && (
              <p className="history-compare-banner" role="status">
                {compareIds.length === 0
                  ? '点选任意 2 条记录进行同屏 PK 对比'
                  : `已选 ${compareIds.length} / 2 条，再选 1 条即刻开始对比`}
              </p>
            )}
          </div>

          {filtered.length === 0 ? (
            <AppCard contentPadding="16px" elevated={false} border className="history-empty">
              <p className="history-no-result">没有符合条件的记录</p>
              <button
                type="button"
                className="home-link-button nl-pressable history-reset"
                onClick={() => {
                  setQuery('')
                  setFilter('ALL')
                }}
              >
                清空筛选条件
              </button>
            </AppCard>
          ) : (
            <div className="history-days">
              {days.map((day) => {
                const open = searching || dayListIsOpen(collapsed, day.key)
                return (
                  <section key={day.key} className="history-day">
                    <div className="history-day__head">
                      <button
                        type="button"
                        className="history-day__toggle nl-pressable"
                        aria-expanded={open}
                        aria-label={`${ScanSessions.dayTitle(day, now)}，${open ? '收起' : '展开'}`}
                        onClick={() => toggleDay(day.key)}
                      >
                        <AppIcon name={open ? 'chevron-down' : 'chevron-right'} size={18} />
                        <span className="history-day__heading">
                          <span className="history-day__title">{ScanSessions.dayTitle(day, now)}</span>
                          <span className="history-day__summary">{ScanSessions.daySummary(day.items)}</span>
                        </span>
                      </button>
                      {!searching && day.items.length >= 2 && app.askAboutSession && (
                        <button
                          type="button"
                          className="history-ask-pill nl-pressable"
                          onClick={() => app.askAboutSession(day.items)}
                        >
                          <AppIcon name="chat" size={14} />
                          <span>AI 点评</span>
                        </button>
                      )}
                    </div>
                    {open && (
                      <ul className="history-list">
                        {day.items.map((item) => (
                          <HistoryRow
                            key={item.id}
                            item={item}
                            now={now}
                            tag={tagOf(item)}
                            compareMode={compareMode}
                            compareSelected={compareIds.includes(item.id)}
                            swipeOpen={!compareMode && openSwipeId === item.id}
                            onSwipeOpenChange={(isOpen) =>
                              setOpenSwipeId((current) => (isOpen ? item.id : current === item.id ? null : current))
                            }
                            onOpen={() => {
                              if (compareMode) {
                                toggleComparePick(item)
                                return
                              }
                              setOpenSwipeId(null)
                              app.openHistory(item)
                            }}
                            onMore={() => {
                              if (compareMode) {
                                toggleComparePick(item)
                                return
                              }
                              setOpenSwipeId(null)
                              setSelected(item)
                            }}
                            onLogMeal={() => {
                              setOpenSwipeId(null)
                              app.logHistoryAsMeal(item)
                            }}
                            onDelete={() => {
                              setOpenSwipeId(null)
                              setConfirmState({ kind: 'delete', item })
                            }}
                          />
                        ))}
                      </ul>
                    )}
                  </section>
                )
              })}
            </div>
          )}
        </>
      )}

      {selected && (
        <HistoryActionSheet
          item={selected}
          tag={tagOf(selected)}
          onClose={() => setSelected(null)}
          onOpen={() => {
            const target = selected
            setSelected(null)
            app.openHistory(target)
          }}
          onLogMeal={() => {
            const target = selected
            setSelected(null)
            app.logHistoryAsMeal(target)
          }}
          onSetTag={
            app.setHistoryTag
              ? (nextTag) => {
                  const target = selected
                  setSelected(null)
                  app.setHistoryTag?.(target, nextTag)
                }
              : undefined
          }
          onAsk={app.askAboutSession
            ? () => {
                const target = selected
                setSelected(null)
                app.askAboutSession([target])
              }
            : undefined}
          onDelete={() => {
            const target = selected
            setSelected(null)
            setConfirmState({ kind: 'delete', item: target })
          }}
        />
      )}
      {comparePair && (
        <ProductCompareSheet
          itemA={comparePair[0]}
          itemB={comparePair[1]}
          onAskAi={
            app.askAi
              ? (prompt) => {
                  setCompareMode(false)
                  setCompareIds([])
                  app.openConsult()
                  void app.askAi?.(prompt)
                }
              : undefined
          }
          onClose={() => {
            setCompareIds([])
            setCompareMode(false)
          }}
        />
      )}

      {topbarMenuOpen && (
        <Modal title="管理记录" onClose={() => setTopbarMenuOpen(false)} variant="sheet">
          <div className="history-actions">
            {history.length >= 2 && (
              <button
                type="button"
                className="history-action nl-pressable"
                onClick={() => {
                  setTopbarMenuOpen(false)
                  setCompareMode(true)
                  setCompareIds([])
                  setOpenSwipeId(null)
                }}
              >
                <AppIcon name="sparkles" size={20} />
                <span>PK 对比两款食品</span>
              </button>
            )}
            <button
              type="button"
              className="history-action history-action--danger nl-pressable"
              onClick={() => {
                setTopbarMenuOpen(false)
                setConfirmState({ kind: 'clear' })
              }}
            >
              <AppIcon name="trash" size={20} />
              <span>清空全部记录</span>
            </button>
          </div>
        </Modal>
      )}

      {confirmState && (
        <ConfirmDialog
          title={confirmState.kind === 'clear' ? '清空记录' : '删除这条记录？'}
          message={
            confirmState.kind === 'clear'
              ? '确定要删除全部历史记录吗？此操作不可恢复。'
              : `「${ScanSessions.displayName(confirmState.item)}」的识别结果会一并删除，无法恢复。`
          }
          confirmLabel={confirmState.kind === 'clear' ? '清空' : '删除'}
          cancelLabel="取消"
          destructive
          onCancel={() => setConfirmState(null)}
          onConfirm={() => {
            if (confirmState.kind === 'clear') {
              setCompareIds([])
              setCompareMode(false)
              app.clearHistory()
            } else {
              const removedId = confirmState.item.id
              setCompareIds((prev) => prev.filter((id) => id !== removedId))
              app.deleteHistory(confirmState.item)
            }
            setConfirmState(null)
          }}
        />
      )}
    </div>
  )
}

function dayListIsOpen(collapsed: ReadonlySet<number>, key: number): boolean {
  return !collapsed.has(key)
}

const LONG_PRESS_MS = 520
const HISTORY_SWIPE_REVEAL = 128
const HISTORY_SWIPE_OPEN_THRESHOLD = 40
const HISTORY_SWIPE_CLOSE_THRESHOLD = 30

function clampHistoryOffset(value: number): number {
  return Math.max(-HISTORY_SWIPE_REVEAL, Math.min(0, value))
}

interface HistorySwipeDrag {
  pointerId: number
  startX: number
  startY: number
  startOffset: number
  horizontal: boolean | null
}

interface HistoryRowProps {
  item: HistoryEntity
  now: number
  tag: HistoryTag | null
  compareMode: boolean
  compareSelected: boolean
  swipeOpen: boolean
  onSwipeOpenChange: (open: boolean) => void
  onOpen: () => void
  onMore: () => void
  onLogMeal: () => void
  onDelete: () => void
}

function HistoryRow({
  item,
  now,
  tag,
  compareMode,
  compareSelected,
  swipeOpen,
  onSwipeOpenChange,
  onOpen,
  onMore,
  onLogMeal,
  onDelete,
}: HistoryRowProps) {
  const timerRef = useRef<number | null>(null)
  const suppressTimerRef = useRef<number | null>(null)
  const suppressClickRef = useRef(false)
  const dragRef = useRef<HistorySwipeDrag | null>(null)
  const offsetRef = useRef(0)
  const [offset, setOffset] = useState(0)
  const [dragging, setDragging] = useState(false)
  const name = ScanSessions.displayName(item)
  const summary = ScanSessions.cardSummary(item)
  const verdict = ScanSessions.displayVerdictTitle(item.verdictTitle)
  const open = offset < 0

  const setSwipeOffset = (value: number) => {
    offsetRef.current = value
    setOffset(value)
  }

  // 当父级切走当前展开行时，自动收起本行（多行互斥）。
  useEffect(() => {
    if (!swipeOpen && !dragging && offsetRef.current !== 0) {
      setSwipeOffset(0)
    }
  }, [swipeOpen, dragging])

  const clearSuppressClick = () => {
    suppressClickRef.current = false
    if (suppressTimerRef.current !== null) {
      window.clearTimeout(suppressTimerRef.current)
      suppressTimerRef.current = null
    }
  }

  const suppressNextClick = (ms: number) => {
    suppressClickRef.current = true
    if (suppressTimerRef.current !== null) window.clearTimeout(suppressTimerRef.current)
    suppressTimerRef.current = window.setTimeout(() => {
      suppressTimerRef.current = null
      suppressClickRef.current = false
    }, ms)
  }

  const clearTimer = () => {
    if (timerRef.current !== null) {
      window.clearTimeout(timerRef.current)
      timerRef.current = null
    }
  }
  useEffect(
    () => () => {
      if (timerRef.current !== null) window.clearTimeout(timerRef.current)
      if (suppressTimerRef.current !== null) window.clearTimeout(suppressTimerRef.current)
    },
    [],
  )

  const startPress = (event: PointerEvent<HTMLDivElement>) => {
    if (event.pointerType === 'mouse' && event.button !== 0) return
    clearTimer()
    // 新一次按下开始时立刻清掉上次拖动留下的 click 抑制，避免滑开后马上点行收起被误吞。
    clearSuppressClick()
    dragRef.current = {
      pointerId: event.pointerId,
      startX: event.clientX,
      startY: event.clientY,
      startOffset: offsetRef.current,
      horizontal: null,
    }
    timerRef.current = window.setTimeout(() => {
      timerRef.current = null
      suppressNextClick(600)
      // 长按抬手后浏览器不一定派发 click；稍后自动解除抑制，避免吞掉下一次正常点击。
      onMore()
    }, LONG_PRESS_MS)
  }

  const movePress = (event: PointerEvent<HTMLDivElement>) => {
    const drag = dragRef.current
    if (!drag || drag.pointerId !== event.pointerId) return
    const dx = event.clientX - drag.startX
    const dy = event.clientY - drag.startY
    if (drag.horizontal === null) {
      if (Math.abs(dx) < 6 && Math.abs(dy) < 6) return
      clearTimer()
      drag.horizontal = Math.abs(dx) > Math.abs(dy)
      if (drag.horizontal) {
        setDragging(true)
        onSwipeOpenChange(true)
        try {
          event.currentTarget.setPointerCapture(event.pointerId)
        } catch {
          // 某些浏览器在合成事件里不提供活动指针，拖动仍由后续 move 事件继续。
        }
      }
    }
    if (!drag.horizontal) return
    setSwipeOffset(clampHistoryOffset(drag.startOffset + dx))
  }

  const endPress = (event: PointerEvent<HTMLDivElement>) => {
    clearTimer()
    const drag = dragRef.current
    dragRef.current = null
    if (!drag || drag.pointerId !== event.pointerId || !drag.horizontal) return
    const dx = event.clientX - drag.startX
    setDragging(false)
    if (Math.abs(dx) > 6) suppressNextClick(350)
    const finalOffset = clampHistoryOffset(drag.startOffset + dx)
    // 按拖动方向决定吸附：左滑超 40px 展开，已展开时右滑超 30px 即收起。
    let shouldOpen: boolean
    if (dx < 0) {
      shouldOpen = Math.abs(finalOffset) >= HISTORY_SWIPE_OPEN_THRESHOLD
    } else if (dx > 0) {
      shouldOpen = drag.startOffset < 0 && dx < HISTORY_SWIPE_CLOSE_THRESHOLD
    } else {
      shouldOpen = finalOffset < -HISTORY_SWIPE_REVEAL / 2
    }
    setSwipeOffset(shouldOpen ? -HISTORY_SWIPE_REVEAL : 0)
    onSwipeOpenChange(shouldOpen)
  }

  const cancelPress = (event: PointerEvent<HTMLDivElement>) => {
    clearTimer()
    const drag = dragRef.current
    dragRef.current = null
    if (!drag || drag.pointerId !== event.pointerId || !drag.horizontal) return
    setDragging(false)
    const shouldOpen = Math.abs(offsetRef.current) >= HISTORY_SWIPE_REVEAL / 2
    setSwipeOffset(shouldOpen ? -HISTORY_SWIPE_REVEAL : 0)
    onSwipeOpenChange(shouldOpen)
  }

  const handleClick = () => {
    if (suppressClickRef.current) {
      clearSuppressClick()
      return
    }
    if (offsetRef.current < 0) {
      setSwipeOffset(0)
      onSwipeOpenChange(false)
      return
    }
    onOpen()
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      if (offsetRef.current < 0) {
        setSwipeOffset(0)
        onSwipeOpenChange(false)
        return
      }
      onOpen()
    } else if (event.key === 'ContextMenu') {
      event.preventDefault()
      clearTimer()
      setSwipeOffset(0)
      onSwipeOpenChange(false)
      onMore()
    }
  }

  return (
    <li className="history-item">
      <div className={`history-swipe${open ? ' history-swipe--open' : ''}`}>
        <div className="history-swipe__actions" aria-hidden={!open}>
          <button
            type="button"
            className="history-swipe__action history-swipe__action--meal"
            tabIndex={open ? 0 : -1}
            aria-label={`记一餐：${name}`}
            onClick={() => {
              setSwipeOffset(0)
              onLogMeal()
            }}
          >
            <AppIcon name="utensils" size={18} />
            <span>记一餐</span>
          </button>
          <button
            type="button"
            className="history-swipe__action history-swipe__action--delete"
            tabIndex={open ? 0 : -1}
            aria-label={`删除：${name}`}
            onClick={() => {
              setSwipeOffset(0)
              onDelete()
            }}
          >
            <AppIcon name="trash" size={18} />
            <span>删除</span>
          </button>
        </div>
        <div
          className={`history-row${compareSelected ? ' history-row--compare-picked' : ''}`}
          role="button"
          tabIndex={0}
          aria-label={`${name}${verdict ? `，${verdict}` : ''}`}
          aria-haspopup={compareMode ? undefined : 'dialog'}
          style={{
            transform: `translateX(${compareMode ? 0 : offset}px)`,
            transition: dragging ? 'none' : undefined,
            willChange: dragging ? 'transform' : undefined,
          }}
          onClick={handleClick}
          onKeyDown={handleKeyDown}
          onPointerDown={compareMode ? undefined : startPress}
          onPointerMove={compareMode ? undefined : movePress}
          onPointerUp={compareMode ? undefined : endPress}
          onPointerCancel={compareMode ? undefined : cancelPress}
          onPointerLeave={() => {
            if (!dragRef.current?.horizontal) clearTimer()
          }}
          onContextMenu={(event) => {
            event.preventDefault()
            clearTimer()
            setSwipeOffset(0)
            onMore()
          }}
        >
          <PhotoThumb path={item.imagePath} className="history-row__thumb" />
          <div className="history-row__body">
            <div className="history-row__title-line">
              <span className="history-row__name">{name}</span>
              {tag === 'fav' && <span className="history-row__tag history-row__tag--fav">常购</span>}
              {tag === 'avoid' && <span className="history-row__tag history-row__tag--avoid">避雷</span>}
              {item.isSample && <span className="history-row__sample">示例</span>}
              <span className="history-row__time">{formatHistoryTime(item.createdAt, now)}</span>
            </div>
            {(verdict.trim() !== '' || summary.trim() !== '') && (
              <div className="history-row__meta-line">
                {verdict.trim() !== '' && <StatusBadge text={verdict} tone={severityTone(item.verdictLevel)} />}
                {summary.trim() !== '' && <span className="history-row__summary">{summary}</span>}
              </div>
            )}
          </div>
          {compareMode ? (
            <span
              className={`history-row__check${compareSelected ? ' is-checked' : ''}`}
              aria-hidden="true"
            >
              {compareSelected && <AppIcon name="check" size={14} />}
            </span>
          ) : (
            <button
              type="button"
              className="history-row__more nl-pressable"
              aria-label={`更多操作：${name}`}
              onClick={(event) => {
                event.stopPropagation()
                clearTimer()
                setSwipeOffset(0)
                onMore()
              }}
              onPointerDown={(event) => {
                event.stopPropagation()
                clearTimer()
              }}
            >
              <span className="history-more-dots" aria-hidden="true">
                <span />
                <span />
                <span />
              </span>
            </button>
          )}
        </div>
      </div>
    </li>
  )
}

interface HistoryActionSheetProps {
  item: HistoryEntity
  tag: HistoryTag | null
  onOpen: () => void
  onLogMeal: () => void
  onSetTag?: (tag: HistoryTag | null) => void
  onAsk?: () => void
  onDelete: () => void
  onClose: () => void
}

function HistoryActionSheet({ item, tag, onOpen, onLogMeal, onSetTag, onAsk, onDelete, onClose }: HistoryActionSheetProps) {
  const name = ScanSessions.displayName(item)
  return (
    <Modal title={name} onClose={onClose} variant="sheet">
      <div className="history-actions">
        <button type="button" className="history-action nl-pressable" onClick={onOpen}>
          <AppIcon name="book" size={20} />
          <span>查看详情</span>
        </button>
        <button type="button" className="history-action nl-pressable" onClick={onLogMeal}>
          <AppIcon name="utensils" size={20} />
          <span>记一餐</span>
        </button>
        {onSetTag && (
          <>
            <button
              type="button"
              className="history-action nl-pressable"
              onClick={() => onSetTag(tag === 'fav' ? null : 'fav')}
            >
              <AppIcon name="heart" size={20} />
              <span>{tag === 'fav' ? '取消常购红榜' : '加入常购红榜'}</span>
            </button>
            <button
              type="button"
              className="history-action nl-pressable"
              onClick={() => onSetTag(tag === 'avoid' ? null : 'avoid')}
            >
              <AppIcon name="warning" size={20} />
              <span>{tag === 'avoid' ? '取消避雷黑榜' : '加入避雷黑榜'}</span>
            </button>
          </>
        )}
        {onAsk && (
          <button type="button" className="history-action nl-pressable" onClick={onAsk}>
          <AppIcon name="chat" size={20} />
            <span>问 AI 顾问</span>
          </button>
        )}
        <button type="button" className="history-action history-action--danger nl-pressable" onClick={onDelete}>
          <AppIcon name="trash" size={20} />
          <span>删除记录</span>
        </button>
      </div>
    </Modal>
  )
}

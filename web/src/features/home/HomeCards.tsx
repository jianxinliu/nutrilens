/**
 * [INPUT]: 依赖通用卡片/徽标/图标、homeModel 的展示排序与 useImageUrl 缩略图
 * [OUTPUT]: 导出 HomeHeader、NoAiNotice、BentoActions、DietStructureCard、WikiTiles、ConsultTile、RecentSection
 * [POS]: 首页各区块的展示组件；只接收已计算的 props 与回调，不直接访问 AppModel
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent as ReactPointerEvent } from 'react'
import { AppIcon } from '../../ui/components/BrandIcons'
import {
  CaptureCardAccent,
  EmptyHistoryIllustration,
} from '../../ui/components/EditorialIllustrations'
import {
  AppCard,
  EditorialNoteCard,
  EmptyState,
  StatusBadge,
  StatusTone,
  severityTone,
} from '../../ui/components/Components'
import type { HistoryEntity } from '../../core/data/Entities'
import { ScanSessions } from '../../core/data/ScanSessions'
import { SeasonalVegetables } from '../../core/engine/SeasonalVegetables'
import { PhotoThumb } from './Photos'
import {
  WATER_GOAL_ML,
  formatHistoryTime,
  shortDimensionLabel,
  sortDimensionsForDisplay,
  waterFillFraction,
  type HomeDaySummary,
  type HomeGreeting,
} from './homeModel'

export function HomeHeader({
  greeting,
  userNickname,
  onEditNickname,
  onQuickSearch,
}: {
  greeting: HomeGreeting
  userNickname?: string
  onEditNickname?: () => void
  onQuickSearch: () => void
}) {
  const nick = (userNickname ?? '').trim()
  const glyph = nick ? Array.from(nick)[0] : ''
  return (
    <header className="home-header">
      <div className="home-header__greeting">
        <div className="home-header__eyebrow-row">
          <p className="home-header__eyebrow">{greeting.eyebrow}</p>
          {onEditNickname && (
            <button
              type="button"
              className={`home-user-pill nl-pressable ${nick ? 'is-named' : ''}`}
              aria-label={nick ? `当前用户 ${nick}，点击修改称呼` : '设置你的称呼'}
              onClick={onEditNickname}
            >
              {nick ? (
                <>
                  <span className="home-user-pill__avatar" aria-hidden="true">{glyph}</span>
                  <span className="home-user-pill__name">{nick}</span>
                </>
              ) : (
                <>
                  <span className="home-user-pill__dot" aria-hidden="true" />
                  <span>认识一下</span>
                </>
              )}
            </button>
          )}
        </div>
        <h1 className="home-header__title">{greeting.title}</h1>
      </div>
      <button
        type="button"
        className="home-quick-pill nl-pressable"
        aria-label="全局速查"
        onClick={onQuickSearch}
      >
        <AppIcon name="search" size={15} />
        <span>速查</span>
      </button>
    </header>
  )
}

export function NoAiNotice({ onConfigure }: { onConfigure: () => void }) {
  return (
    <div className="home-ai-notice">
      <EditorialNoteCard contentPadding="10px 12px" className="home-ai-notice__card">
        <div className="home-ai-notice__row">
          <span className="home-ai-notice__text">未配置 AI，看图识别与文字记餐暂不可用。</span>
          <button type="button" className="home-link-button home-link-button--strong nl-pressable" onClick={onConfigure}>
            去配置
          </button>
        </div>
      </EditorialNoteCard>
    </div>
  )
}

export interface BentoActionsProps {
  waterMl: number
  waterCupMl: number
  onPhoto: () => void
  onMealMenu: () => void
  onWater: () => void
}

export function BentoActions({ waterMl, waterCupMl, onPhoto, onMealMenu, onWater }: BentoActionsProps) {
  return (
    <section className="home-bento" aria-label="快捷记录">
      <button type="button" className="home-bento__capture nl-pressable" onClick={onPhoto}>
        <span className="home-bento__capture-glow" aria-hidden="true" />
        <CaptureCardAccent />
        <span className="home-bento__capture-top">
          <span className="home-bento__camera" aria-hidden="true">
            <AppIcon name="camera" size={20} />
          </span>
          <span className="home-bento__chip">支持多图</span>
        </span>
        <span className="home-bento__capture-bottom">
          <span className="home-bento__capture-title">拍照识别包装</span>
          <span className="home-bento__capture-sub">读懂营养与配料，值不值得买</span>
        </span>
      </button>
      <div className="home-bento__side">
        <button
          type="button"
          className="home-bento__meal nl-pressable"
          aria-label="记录一餐"
          aria-haspopup="dialog"
          onClick={onMealMenu}
        >
          <img
            src="/meals/home_cook.jpg"
            alt=""
            aria-hidden="true"
            width={64}
            height={64}
            decoding="async"
            className="home-bento__meal-photo"
          />
          <span className="home-bento__meal-top">
            <AppIcon name="utensils" size={18} />
            <span className="home-bento__plus" aria-hidden="true">
              <AppIcon name="plus" size={14} />
            </span>
          </span>
          <span className="home-bento__meal-text">
            <span className="home-bento__meal-title">记录一餐</span>
            <span className="home-bento__meal-sub">拍餐 · 文字</span>
          </span>
        </button>
        <button
          type="button"
          className="home-bento__water nl-pressable"
          aria-label={`喝一杯水，加 ${waterCupMl} 毫升`}
          onClick={onWater}
        >
          <span
            className="home-bento__water-fill"
            style={{ height: `${Math.round(waterFillFraction(waterMl) * 100)}%` }}
            aria-hidden="true"
          />
          <span className="home-bento__water-content">
            <span className="home-bento__water-top">
              <span className="home-bento__water-label">
                <AppIcon name="water" size={15} />
                饮水
              </span>
              <span className="home-bento__water-chip">+{waterCupMl}</span>
            </span>
            <span className="home-bento__water-bottom">
              <span className="home-bento__water-value">{waterMl}</span>
              <span className="home-bento__water-unit">/ {WATER_GOAL_ML}ml</span>
            </span>
          </span>
        </button>
      </div>
    </section>
  )
}

const RING_RADIUS = 18
const RING_CIRCUMFERENCE = 2 * Math.PI * RING_RADIUS

export interface DietStructureCardProps {
  summary: HomeDaySummary
  dailyTargetKcal: number | null
  onOpen: () => void
}

export function DietStructureCard({ summary, dailyTargetKcal, onOpen }: DietStructureCardProps) {
  const { report, mealCount, foodNames, waterMl, totalKcal, photoPaths, hint } = summary
  const empty = mealCount === 0
  const ratio = Math.min(1, Math.max(0, report.foodKinds / Math.max(1, report.foodKindTarget)))
  const targetKcal =
    dailyTargetKcal !== null && Number.isFinite(dailyTargetKcal) && dailyTargetKcal > 0
      ? Math.trunc(dailyTargetKcal)
      : null

  return (
    <AppCard onClick={onOpen} contentPadding="12px" className="home-diet-card" ariaLabel="今日膳食结构">
      <div className="home-diet-top">
        <div className="home-diet-ring" aria-hidden="true">
          <svg viewBox="0 0 46 46" width="46" height="46">
            <circle className="home-diet-ring__track" cx="23" cy="23" r={RING_RADIUS} />
            <circle
              className="home-diet-ring__value"
              cx="23"
              cy="23"
              r={RING_RADIUS}
              strokeDasharray={`${RING_CIRCUMFERENCE}`}
              strokeDashoffset={`${RING_CIRCUMFERENCE * (1 - ratio)}`}
              transform="rotate(-90 23 23)"
            />
          </svg>
          <span className="home-diet-ring__num">{report.foodKinds}</span>
        </div>
        <div className="home-diet-head">
          <div className="home-diet-head__row">
            <h2 className="home-diet-head__title">今日膳食结构</h2>
            {empty ? (
              <StatusBadge text="待记录" tone={StatusTone.NEUTRAL} />
            ) : (
              <StatusBadge text="详情 ›" tone={StatusTone.SUCCESS} />
            )}
          </div>
          <p className="home-diet-head__sub">
            {empty
              ? '今天还没记下第一餐'
              : `已记 ${mealCount} 餐 · 食物种类 ${report.foodKinds}/${report.foodKindTarget} 种`}
          </p>
        </div>
      </div>
      {empty ? (
        waterMl > 0 && <p className="home-diet-empty">已记饮水 {waterMl} ml</p>
      ) : (
        <>
          <div className="home-diet-body">
            <div className="home-diet-text">
              <p className="home-diet-foods">
                {foodNames.length > 0 ? foodNames.slice(0, 5).join('、') : '已记录一餐'}
              </p>
              <p className="home-diet-hint">{hint}</p>
            </div>
            {photoPaths.length > 0 && (
              <div className="home-diet-photos" aria-hidden="true">
                {photoPaths.slice(0, 3).map((path, index) => (
                  <PhotoThumb key={`${path}-${index}`} path={path} className="home-diet-photo" />
                ))}
              </div>
            )}
          </div>
          <div className="home-diet-pills">
            {totalKcal !== null && (
              <span className="home-diet-pill home-diet-pill--kcal">
                {targetKcal !== null
                  ? `约 ${Math.round(totalKcal)}/${targetKcal} kcal`
                  : `约 ${Math.round(totalKcal)} kcal`}
              </span>
            )}
            {sortDimensionsForDisplay(report.dimensions).map((dim) => (
              <span key={dim.id} className={`home-diet-pill home-diet-pill--${dim.status.toLowerCase()}`}>
                <span className="home-diet-pill__dot" aria-hidden="true" />
                {shortDimensionLabel(dim.id)}
              </span>
            ))}
          </div>
          {report.special.length > 0 && (
            <p className="home-diet-special">
              特别关注：{report.special.map((dim) => dim.title).join('、')}
            </p>
          )}
        </>
      )}
    </AppCard>
  )
}

export function PreMealActionBar({ onClick }: { onClick: () => void }) {
  return (
    <button type="button" className="home-premeal-bar nl-pressable" onClick={onClick}>
      <span className="home-premeal-bar__icon" aria-hidden="true">
        <AppIcon name="sparkles" size={16} />
      </span>
      <span className="home-premeal-bar__title">餐前帮我选</span>
      <span className="home-premeal-bar__hint">解馋 · 冰箱 · 点单</span>
      <span className="home-premeal-bar__chev" aria-hidden="true">
        <AppIcon name="chevron-right" size={16} />
      </span>
    </button>
  )
}

export interface WikiTilesProps {
  onAdditives: () => void
  onStandards: () => void
  onGlycemic: () => void
  onSeasonalVeg: () => void
  onHerbSafety?: () => void
  seasonalMonth?: number
  seasonalCount?: number
}

export function WikiTiles({
  onAdditives,
  onStandards,
  onGlycemic,
  onSeasonalVeg,
  onHerbSafety,
  seasonalMonth,
  seasonalCount,
}: WikiTilesProps) {
  const month = seasonalMonth ?? new Date().getMonth() + 1
  const vegSub = seasonalCount ? `${month}月 ${seasonalCount} 种应季` : `${month}月应季蔬果`
  const peakVegPhotos = SeasonalVegetables.inSeasonForMonth(month)
    .slice(0, 2)
    .map((v) => SeasonalVegetables.imageUrl(v))

  const featured = [
    {
      key: 'seasonal',
      title: '当季蔬菜',
      subtitle: vegSub,
      tone: 'success',
      action: onSeasonalVeg,
      visual: (
        <span className="home-wiki-photos" aria-hidden="true">
          {peakVegPhotos[1] && (
            <img
              src={peakVegPhotos[1]}
              alt=""
              width={40}
              height={40}
              loading="lazy"
              decoding="async"
              className="home-wiki-photo home-wiki-photo--back"
            />
          )}
          {peakVegPhotos[0] && (
            <img
              src={peakVegPhotos[0]}
              alt=""
              width={40}
              height={40}
              loading="lazy"
              decoding="async"
              className="home-wiki-photo home-wiki-photo--front"
            />
          )}
        </span>
      ),
    },
    {
      key: 'glycemic',
      title: '升糖 GI',
      subtitle: '低/高 GI 速查',
      tone: 'brand',
      action: onGlycemic,
      visual: (
        <span className="home-wiki-photos" aria-hidden="true">
          <img
            src="/foods/rice_brown.jpg"
            alt=""
            width={40}
            height={40}
            loading="lazy"
            decoding="async"
            className="home-wiki-photo home-wiki-photo--back"
          />
          <img
            src="/foods/apple.jpg"
            alt=""
            width={40}
            height={40}
            loading="lazy"
            decoding="async"
            className="home-wiki-photo home-wiki-photo--front"
          />
        </span>
      ),
    },
  ]

  const compact = [
    {
      key: 'additives',
      title: '添加剂',
      subtitle: '75 条速查',
      tone: 'accent',
      icon: 'flask' as const,
      action: onAdditives,
    },
    {
      key: 'standards',
      title: 'GB 标准',
      subtitle: '查国标',
      tone: 'info',
      icon: 'book' as const,
      action: onStandards,
    },
    ...(onHerbSafety
      ? [
          {
            key: 'herb_safety',
            title: '食养食安',
            subtitle: '药食 · 红线',
            tone: 'success',
            icon: 'shield' as const,
            action: onHerbSafety,
          },
        ]
      : []),
  ]

  return (
    <div className="home-wiki-stack" aria-label="饮食速查百科">
      <div className="home-wiki-featured">
        {featured.map((tile) => (
          <AppCard
            key={tile.key}
            onClick={tile.action}
            contentPadding="12px 12px 12px 14px"
            className={`home-wiki-tile home-wiki-tile--${tile.tone}`}
            ariaLabel={tile.title}
          >
            <div className="home-wiki-tile__body home-wiki-tile__body--featured">
              <div className="home-wiki-tile__copy">
                <span className="home-wiki-title">{tile.title}</span>
                <span className="home-wiki-sub">{tile.subtitle}</span>
              </div>
              {tile.visual}
            </div>
          </AppCard>
        ))}
      </div>
      <div className="home-wiki-compact">
        {compact.map((item) => (
          <button
            key={item.key}
            type="button"
            className={`home-wiki-mini home-wiki-mini--${item.tone} nl-pressable`}
            onClick={item.action}
          >
            <span className={`home-wiki-mini__icon home-wiki-mini__icon--${item.tone}`} aria-hidden="true">
              <AppIcon name={item.icon} size={17} />
            </span>
            <span className="home-wiki-mini__title">{item.title}</span>
            <span className="home-wiki-mini__sub">{item.subtitle}</span>
          </button>
        ))}
      </div>
    </div>
  )
}

export function ConsultTile({ onOpen }: { onOpen: () => void }) {
  return (
    <AppCard
      onClick={onOpen}
      accentGradientBorder
      contentPadding="12px"
      className="home-consult-card"
      ariaLabel="问营养顾问"
    >
      <div className="home-consult-row">
        <span className="home-consult-orb" aria-hidden="true" />
        <span className="home-consult-text">
          <span className="home-consult-title">问营养顾问</span>
          <span className="home-consult-sub">结合今日饮食与记忆，随时聊聊怎么吃</span>
        </span>
        <AppIcon name="chevron-right" size={20} />
      </div>
    </AppCard>
  )
}

const RECENT_REVEAL = 128

function clampOffset(value: number): number {
  return Math.max(-RECENT_REVEAL, Math.min(0, value))
}

interface SwipeDrag {
  pointerId: number
  startX: number
  startY: number
  startOffset: number
  lastX: number
  horizontal: boolean | null
}

export interface RecentSectionProps {
  items: HistoryEntity[]
  now: number
  onOpenAll: () => void
  onOpen: (item: HistoryEntity) => void
  onLogMeal: (item: HistoryEntity) => void
  onDelete: (item: HistoryEntity) => void
}

export function RecentSection({ items, now, onOpenAll, onOpen, onLogMeal, onDelete }: RecentSectionProps) {
  const [openSwipeId, setOpenSwipeId] = useState<number | null>(null)
  return (
    <section className="home-recent" aria-labelledby="home-recent-title">
      <div className="home-recent-head">
        <div className="home-recent-head__text">
          <h2 id="home-recent-title" className="home-recent-head__title">
            最近记录
          </h2>
        </div>
        {items.length > 0 && (
          <button type="button" className="home-link-button nl-pressable" onClick={onOpenAll}>
            查看全部
          </button>
        )}
      </div>
      {items.length === 0 ? (
        <AppCard contentPadding="8px" elevated={false} border>
          <EmptyState
            illustration={<EmptyHistoryIllustration />}
            title="还没有记录"
            subtitle="拍下食品包装，帮你读懂配料与营养"
          />
        </AppCard>
      ) : (
        <div className="home-recent-list">
          {items.map((item) => (
            <SwipeableRecentRow
              key={item.id}
              item={item}
              now={now}
              swipeOpen={openSwipeId === item.id}
              onSwipeOpenChange={(isOpen) =>
                setOpenSwipeId((cur) => (isOpen ? item.id : cur === item.id ? null : cur))
              }
              onOpen={(it) => {
                setOpenSwipeId(null)
                onOpen(it)
              }}
              onLogMeal={(it) => {
                setOpenSwipeId(null)
                onLogMeal(it)
              }}
              onDelete={(it) => {
                setOpenSwipeId(null)
                onDelete(it)
              }}
            />
          ))}
        </div>
      )}
    </section>
  )
}

interface SwipeableRecentRowProps {
  item: HistoryEntity
  now: number
  swipeOpen: boolean
  onSwipeOpenChange: (open: boolean) => void
  onOpen: (item: HistoryEntity) => void
  onLogMeal: (item: HistoryEntity) => void
  onDelete: (item: HistoryEntity) => void
}

function SwipeableRecentRow({
  item,
  now,
  swipeOpen,
  onSwipeOpenChange,
  onOpen,
  onLogMeal,
  onDelete,
}: SwipeableRecentRowProps) {
  const [offset, setOffset] = useState(0)
  const [dragging, setDragging] = useState(false)
  const offsetRef = useRef(0)
  const dragRef = useRef<SwipeDrag | null>(null)
  const suppressClickRef = useRef(false)
  const suppressTimerRef = useRef<number | null>(null)
  const name = ScanSessions.displayName(item)
  const verdictTitle = ScanSessions.displayVerdictTitle(item.verdictTitle)
  const open = offset < 0

  const setSwipeOffset = (value: number) => {
    offsetRef.current = value
    setOffset(value)
  }

  useEffect(() => {
    if (!swipeOpen && !dragging && offsetRef.current !== 0) {
      setSwipeOffset(0)
    }
  }, [swipeOpen, dragging])

  useEffect(
    () => () => {
      if (suppressTimerRef.current !== null) window.clearTimeout(suppressTimerRef.current)
    },
    [],
  )

  const clearSuppressClick = () => {
    suppressClickRef.current = false
    if (suppressTimerRef.current !== null) {
      window.clearTimeout(suppressTimerRef.current)
      suppressTimerRef.current = null
    }
  }

  const endDrag = (event: ReactPointerEvent<HTMLDivElement>) => {
    const drag = dragRef.current
    if (!drag || drag.pointerId !== event.pointerId) return
    dragRef.current = null
    if (!drag.horizontal) return
    setDragging(false)
    const dx = event.clientX - drag.startX
    const finalOffset = clampOffset(drag.startOffset + dx)
    let shouldOpen: boolean
    if (dx < 0) shouldOpen = Math.abs(finalOffset) >= 40
    else if (dx > 0) shouldOpen = drag.startOffset < 0 && dx < 30
    else shouldOpen = finalOffset < -RECENT_REVEAL / 2
    setSwipeOffset(shouldOpen ? -RECENT_REVEAL : 0)
    onSwipeOpenChange(shouldOpen)
    if (Math.abs(dx) > 6) {
      suppressClickRef.current = true
      if (suppressTimerRef.current !== null) window.clearTimeout(suppressTimerRef.current)
      suppressTimerRef.current = window.setTimeout(() => {
        suppressTimerRef.current = null
        suppressClickRef.current = false
      }, 350)
    }
  }

  const handleOpen = () => {
    if (suppressClickRef.current) {
      clearSuppressClick()
      return
    }
    if (offsetRef.current < 0) {
      setSwipeOffset(0)
      onSwipeOpenChange(false)
      return
    }
    onOpen(item)
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Enter' || event.key === ' ') {
      event.preventDefault()
      handleOpen()
    }
  }

  return (
    <div className="home-recent-swipe">
      <div className="home-recent-swipe__actions" aria-hidden={!open}>
        <button
          type="button"
          className="home-recent-action home-recent-action--meal"
          tabIndex={open ? 0 : -1}
          aria-label={`记一餐：${name}`}
          onClick={() => {
            setSwipeOffset(0)
            onSwipeOpenChange(false)
            onLogMeal(item)
          }}
        >
          <AppIcon name="utensils" size={18} />
          <span>记一餐</span>
        </button>
        <button
          type="button"
          className="home-recent-action home-recent-action--delete"
          tabIndex={open ? 0 : -1}
          aria-label={`删除：${name}`}
          onClick={() => {
            setSwipeOffset(0)
            onSwipeOpenChange(false)
            onDelete(item)
          }}
        >
          <AppIcon name="trash" size={18} />
          <span>删除</span>
        </button>
      </div>
      <div
        className="home-recent-row"
        role="button"
        tabIndex={0}
        aria-label={`查看记录：${name}`}
        style={{
          transform: `translateX(${offset}px)`,
          transition: dragging ? 'none' : 'transform 180ms ease',
          willChange: dragging ? 'transform' : undefined,
        }}
        onPointerDown={(event) => {
          if (event.pointerType === 'mouse' && event.button !== 0) return
          clearSuppressClick()
          dragRef.current = {
            pointerId: event.pointerId,
            startX: event.clientX,
            startY: event.clientY,
            startOffset: offsetRef.current,
            lastX: event.clientX,
            horizontal: null,
          }
        }}
        onPointerMove={(event) => {
          const drag = dragRef.current
          if (!drag || drag.pointerId !== event.pointerId) return
          drag.lastX = event.clientX
          const dx = event.clientX - drag.startX
          const dy = event.clientY - drag.startY
          if (drag.horizontal === null) {
            if (Math.abs(dx) < 6 && Math.abs(dy) < 6) return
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
          setSwipeOffset(clampOffset(drag.startOffset + dx))
        }}
        onPointerUp={endDrag}
        onPointerCancel={(event) => {
          dragRef.current = null
          setDragging(false)
          const shouldOpen = Math.abs(offsetRef.current) >= RECENT_REVEAL / 2
          setSwipeOffset(shouldOpen ? -RECENT_REVEAL : 0)
          onSwipeOpenChange(shouldOpen)
          void event
        }}
        onClick={handleOpen}
        onKeyDown={handleKeyDown}
      >
        <PhotoThumb path={item.imagePath} className="home-recent-thumb" />
        <div className="home-recent-body">
          <div className="home-recent-title-row">
            <span className="home-recent-title">{name}</span>
            <span className="home-recent-time">{formatHistoryTime(item.createdAt, now)}</span>
          </div>
          {verdictTitle.trim() !== '' && (
            <div className="home-recent-badge">
              <StatusBadge text={verdictTitle} tone={severityTone(item.verdictLevel)} />
            </div>
          )}
        </div>
        <span className="home-recent-chevron" aria-hidden="true">
          <AppIcon name="chevron-right" size={18} />
        </span>
      </div>
    </div>
  )
}

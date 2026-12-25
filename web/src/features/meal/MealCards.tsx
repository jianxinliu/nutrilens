/**
 * [INPUT]: 依赖 AppContext、共享卡片/按钮/图标、core 逻辑类型与 mealModel / DietPlate
 * [OUTPUT]: 导出 useMealImageUrl、MealPhoto、DaySummaryCard、DietStructureCard、NextMealCard、MealTimeline、DayReviewCard、WeekReportSummaryCard、PersonalPatternsCard、FrequentCombosCard
 * [POS]: 饮食页与周报页的展示卡片：定性摘要、膳食结构、下一餐建议、时间线、AI 点评、周报与个人规律、常吃组合
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useState } from 'react'
import type { MealFoodEntry } from '../../core/app/Navigation'
import type { MealEntity } from '../../core/data/Entities'
import type { StoredReview } from '../../core/data/MealReviewStore'
import { ImagePaths } from '../../core/data/ImagePaths'
import type { DietSchoolDayReport } from '../../core/engine/DietSchoolFit'
import type { DietWeekReport } from '../../core/engine/DietWeek'
import type { NextMealSuggestion, PersonalPattern } from '../../core/engine/MealCompanion'
import {
  MEAL_DECISION_SCENES,
  type FlavorMealIdea,
  type MealDecisionScene,
} from '../../core/engine/FlavorAndDecision'
import type { MealDayStatsResult } from '../../core/logic/MealDayStats'
import type { MealCombo } from '../../core/logic/MealCombos'
import { useApp } from '../../ui/app/AppContext'
import { AppCard, SecondaryButton, SkeletonLines } from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import {
  categoriesLine,
  dayWarnCount,
  foodKindCount,
  foodNamesLine,
  formatClock,
  hasWeekContent,
  mealFoods,
  mealFallbackImageUrl,
  mealGapText,
  mealJournal,
  mealKcalText,
  mealProteinText,
  mealSourceText,
  schoolFitSummaryText,
  specialWarns,
  structureSummaryText,
  glycemicTag,
} from './mealModel'
import type { MealApp, DayDietKind } from './MealApp'
import { DietDimensionLegend, DietGapRow, DietPlateChart } from './DietPlate'

export function useMealImageUrl(path: string | null | undefined): string | null {
  const app = useApp<MealApp>()
  const [url, setUrl] = useState<string | null>(null)

  useEffect(() => {
    let alive = true
    setUrl(null)
    if (!path) return () => { alive = false }
    let pending: Promise<string | null>
    try {
      pending = app.imageUrl(path)
    } catch {
      return () => { alive = false }
    }
    pending
      .then((resolved) => {
        if (alive) setUrl(resolved)
      })
      .catch(() => {
        // 图片缺失或读取失败时保留占位图，不影响餐食本身的展示与操作。
        if (alive) setUrl(null)
      })
    return () => {
      alive = false
    }
  }, [app, path])

  return url
}

export interface MealPhotoProps {
  path: string | null | undefined
  fallbackSrc?: string
  className?: string
  alt?: string
}

export function MealPhoto({ path, fallbackSrc, className = '', alt = '' }: MealPhotoProps) {
  const url = useMealImageUrl(path)
  if (!url) {
    if (fallbackSrc) {
      return (
        <span className={`meal-photo meal-photo--fallback ${className}`} aria-hidden={alt === '' ? true : undefined}>
          <img src={fallbackSrc} alt={alt} loading="lazy" decoding="async" />
        </span>
      )
    }
    return (
      <span className={`meal-photo meal-photo--placeholder ${className}`} aria-hidden="true">
        <AppIcon name="image" size={20} />
      </span>
    )
  }
  return (
    <span className={`meal-photo ${className}`}>
      <img src={url} alt={alt} loading="lazy" decoding="async" />
    </span>
  )
}

// —— 今日定性摘要 ——

export interface DaySummaryCardProps {
  summary: MealDayStatsResult
  streakDays: number
  dateLabel: string
}

export function DaySummaryCard({ summary, streakDays, dateLabel }: DaySummaryCardProps) {
  const { report, mealCount, foods, categories } = summary
  const specials = specialWarns(report).filter((it) => it.id !== '' || it.title !== '')
  const names = foodNamesLine(foods, 4)
  const kindCount = foodKindCount(foods)
  const target = report.foodKindTarget
  const filled = Math.min(kindCount, target)

  return (
    <AppCard className="meal-day-summary">
      <div className="meal-day-summary__top">
        <div>
          <p className="meal-eyebrow">今日饮食手账 · {dateLabel}</p>
          <h1 className="meal-day-summary__title">今天已记 {mealCount} 餐</h1>
        </div>
        {streakDays >= 2 && (
          <span className="meal-streak-chip">
            <AppIcon name="leaf" size={14} />
            连记 {streakDays} 天
          </span>
        )}
      </div>

      <div className="meal-day-summary__kinds">
        <span className="meal-day-summary__kinds-label">食物种类</span>
        <span className="meal-day-summary__kinds-value">
          {kindCount}
          <span className="meal-day-summary__kinds-target"> / {target} 种</span>
        </span>
      </div>
      <div
        className="meal-kind-dots"
        role="meter"
        aria-label={`食物种类 ${kindCount} / ${target} 种`}
        aria-valuemin={0}
        aria-valuemax={target}
        aria-valuenow={kindCount}
      >
        {Array.from({ length: target }, (_, index) => (
          <span
            key={index}
            className={`meal-kind-dots__dot${index < filled ? ' is-filled' : ''}`}
            aria-hidden="true"
          />
        ))}
      </div>

      {names !== '' && (
        <p className="meal-day-summary__foods">
          {names}
          {categories.length > 0 && (
            <span className="meal-day-summary__cats">{categoriesLine(categories)}</span>
          )}
        </p>
      )}
      {specials.length > 0 && (
        <p className="meal-day-summary__special">
          <AppIcon name="heart" size={15} />
          <span>特别关注：{specials.map((it) => it.title).join('、')}</span>
        </p>
      )}
    </AppCard>
  )
}

// —— 膳食结构 ——

export interface DietStructureCardProps {
  summary: MealDayStatsResult
  schoolFit: DietSchoolDayReport | null
  schoolTitle: string
  onOpenSchool: () => void
}

export function DietStructureCard({ summary, schoolFit, schoolTitle, onOpenSchool }: DietStructureCardProps) {
  const { report, foods, mealCount } = summary
  const specialGaps = specialWarns(report)
  const dimGaps = report.dimensions.filter((it) => it.status === 'WARN')
  const hasAnyDimension = report.dimensions.length > 0
  const schoolWarn = schoolFit?.warnCount ?? 0

  return (
    <AppCard className="meal-structure">
      <div className="meal-structure__head">
        <div>
          <p className="meal-eyebrow">膳食结构 · 今天</p>
          <h2 className="meal-structure__title">{structureSummaryText(report)}</h2>
        </div>
        <span className="meal-structure__count">
          食物种类 <strong>{report.foodKinds}</strong> / {report.foodKindTarget} 种
        </span>
      </div>

      {mealCount > 0 && <DietPlateChart foods={foods} />}

      {hasAnyDimension && (
        <>
          <p className="meal-structure__legend-label">十维速览</p>
          <DietDimensionLegend dimensions={report.dimensions} />
        </>
      )}

      {specialGaps.length > 0 && (
        <div className="meal-structure__section">
          <p className="meal-structure__section-title">
            <AppIcon name="heart" size={15} />
            特别关注
          </p>
          <ul className="meal-gap-list">
            {specialGaps.map((dimension) => (
              <DietGapRow key={dimension.id} dimension={dimension} eyebrow="特别关注" />
            ))}
          </ul>
        </div>
      )}

      {dimGaps.length > 0 && (
        <div className="meal-structure__section">
          <p className="meal-structure__section-title">今天可以这样补</p>
          <ul className="meal-gap-list">
            {dimGaps.map((dimension) => (
              <DietGapRow key={dimension.id} dimension={dimension} />
            ))}
          </ul>
        </div>
      )}

      {specialGaps.length === 0 && dimGaps.length === 0 && hasAnyDimension && (
        <p className="meal-structure__fine">
          <AppIcon name="check-circle" size={16} />
          十维都稳稳的，照常吃就好
        </p>
      )}

      <button type="button" className="meal-school-fit nl-pressable" onClick={onOpenSchool}>
        <span className="meal-school-fit__text">
          <span className="meal-school-fit__title">
            相对「{schoolFit?.schoolTitle ?? schoolTitle}」
            <AppIcon name="chevron-right" size={16} />
          </span>
          <span className="meal-school-fit__summary">
            {schoolFit != null
              ? schoolFitSummaryText(schoolFit.schoolTitle, schoolWarn)
              : '看看这个饮食流派今天缺什么'}
          </span>
        </span>
        <span className="meal-school-fit__action">换流派</span>
      </button>
    </AppCard>
  )
}

export interface TodayOverviewCardProps {
  summary: MealDayStatsResult
  streakDays: number
  dateLabel: string
  schoolFit: DietSchoolDayReport | null
  schoolTitle: string
  eatingEval: import('../../core/engine/EatingMethod').EatingDayEvaluation
  onOpenSchool: () => void
  onConfigureMethod: () => void
}

/** 合并后的今日饮食概览卡：餐次/种类/餐盘/核心缺口 + 折叠十维 + 底部流派/节律轻胶囊。 */
export function TodayOverviewCard({
  summary,
  streakDays,
  dateLabel,
  schoolFit,
  schoolTitle,
  eatingEval,
  onOpenSchool,
  onConfigureMethod,
}: TodayOverviewCardProps) {
  const [dimsOpen, setDimsOpen] = useState(false)
  const { report, foods, mealCount } = summary
  const specialGaps = specialWarns(report)
  const dimGaps = report.dimensions.filter((it) => it.status === 'WARN')
  const hasAnyDimension = report.dimensions.length > 0
  const schoolWarn = schoolFit?.warnCount ?? 0
  const rhythmActive = eatingEval.method.id !== 'none'
  const rhythmPct = Math.round(Math.max(0, Math.min(1, eatingEval.progress)) * 100)
  const primaryGaps = dimGaps.slice(0, 2)
  const extraGaps = dimGaps.slice(2)

  return (
    <AppCard className="meal-overview-card">
      <div className="meal-overview__top">
        <div className="meal-overview__heading">
          <div className="meal-overview__title-row">
            <h1 className="meal-overview__title">今日饮食</h1>
            <span className="meal-overview__date">{dateLabel}</span>
            {streakDays >= 2 && (
              <span className="meal-streak-chip">
                <AppIcon name="leaf" size={13} />
                {streakDays}天
              </span>
            )}
          </div>
          <p className="meal-overview__sub">
            已记 {mealCount} 餐 · 食物种类 <strong>{report.foodKinds}</strong>/{report.foodKindTarget} 种
          </p>
        </div>
      </div>

      {mealCount > 0 && <DietPlateChart foods={foods} />}

      <p className="meal-overview__verdict">{structureSummaryText(report)}</p>

      {specialGaps.length > 0 && (
        <ul className="meal-gap-list">
          {specialGaps.map((dimension) => (
            <DietGapRow key={dimension.id} dimension={dimension} eyebrow="特别关注" />
          ))}
        </ul>
      )}

      {primaryGaps.length > 0 && (
        <ul className="meal-gap-list">
          {primaryGaps.map((dimension) => (
            <DietGapRow key={dimension.id} dimension={dimension} />
          ))}
        </ul>
      )}

      {specialGaps.length === 0 && dimGaps.length === 0 && hasAnyDimension && (
        <p className="meal-structure__fine">
          <AppIcon name="check-circle" size={15} />
          十维结构稳稳的，照常吃就好
        </p>
      )}

      {hasAnyDimension && (
        <div className="meal-overview__dims-wrap">
          <button
            type="button"
            className="meal-overview__dims-toggle nl-pressable"
            aria-expanded={dimsOpen}
            onClick={() => setDimsOpen((v) => !v)}
          >
            <span>
              {dimsOpen
                ? '收起十维详情'
                : extraGaps.length > 0
                  ? `展开十维与其余 ${extraGaps.length} 项建议`
                  : '查看十维结构详情'}
            </span>
            <AppIcon name={dimsOpen ? 'chevron-down' : 'chevron-right'} size={15} />
          </button>
          {dimsOpen && (
            <div className="meal-overview__dims-body">
              <DietDimensionLegend dimensions={report.dimensions} />
              {extraGaps.length > 0 && (
                <ul className="meal-gap-list">
                  {extraGaps.map((dimension) => (
                    <DietGapRow key={dimension.id} dimension={dimension} />
                  ))}
                </ul>
              )}
            </div>
          )}
        </div>
      )}

      <div className="meal-overview__pills">
        <button type="button" className="meal-pref-pill nl-pressable" onClick={onOpenSchool}>
          <span className="meal-pref-pill__label">流派</span>
          <span className="meal-pref-pill__val">{schoolFit?.schoolTitle ?? schoolTitle}</span>
          {schoolWarn > 0 && <span className="meal-pref-pill__badge">{schoolWarn}缺</span>}
          <AppIcon name="chevron-right" size={14} />
        </button>
        <button type="button" className="meal-pref-pill nl-pressable" onClick={onConfigureMethod}>
          <span className="meal-pref-pill__label">节律</span>
          <span className="meal-pref-pill__val">
            {rhythmActive ? eatingEval.method.shortLabel : '未设置'}
          </span>
          <AppIcon name="chevron-right" size={14} />
        </button>
      </div>

      {rhythmActive && (
        <button
          type="button"
          className="meal-rhythm-bar nl-pressable"
          aria-label="调整进食窗口设置"
          onClick={onConfigureMethod}
        >
          <span className="meal-rhythm-bar__head">
            <span className="meal-rhythm-bar__title">{eatingEval.headline}</span>
            <span className="meal-rhythm-bar__detail">{eatingEval.detail}</span>
          </span>
          <span className="meal-window-card__track" aria-hidden="true">
            <span
              className={`meal-window-card__fill meal-window-card__fill--${eatingEval.status}`}
              style={{ width: `${rhythmPct}%` }}
            />
          </span>
        </button>
      )}
    </AppCard>
  )
}

// —— 下一餐建议 ——

export interface NextMealCardProps {
  suggestion: NextMealSuggestion
  sceneIdeas?: Record<MealDecisionScene, FlavorMealIdea> | null
  onPlanWithAi: () => void
  onOpenPreMeal?: () => void
  embedded?: boolean
}

export function NextMealCard({
  suggestion,
  sceneIdeas = null,
  onPlanWithAi,
  onOpenPreMeal,
  embedded = false,
}: NextMealCardProps) {
  const [scene, setScene] = useState<MealDecisionScene>('home_cook')
  const activeIdea = sceneIdeas ? sceneIdeas[scene] : null

  const body = (
    <div className={embedded ? 'meal-next-embedded' : undefined}>
      <p className="meal-next-card__headline">
        <span className="meal-next-card__tag">{suggestion.mealLabel}</span>
        {suggestion.headline}
      </p>
      {sceneIdeas ? (
        <>
          <div className="meal-scene-tabs" role="tablist" aria-label="用餐场景">
            {MEAL_DECISION_SCENES.map((tab) => {
              const shortLabel =
                tab.id === 'home_cook'
                  ? '家常'
                  : tab.id === 'takeout'
                    ? '外卖'
                    : tab.id === 'canteen'
                      ? '堂食'
                      : '解馋'
              return (
                <button
                  key={tab.id}
                  type="button"
                  role="tab"
                  aria-selected={scene === tab.id}
                  className={`meal-scene-tab${scene === tab.id ? ' is-active' : ''}`}
                  onClick={() => setScene(tab.id)}
                >
                  {shortLabel}
                </button>
              )
            })}
          </div>
          {activeIdea && (
            <div className="meal-scene-box">
              <p className="meal-next-card__example">{activeIdea.menu}</p>
              <p className="meal-scene-box__tip">{activeIdea.flavorTip}</p>
            </div>
          )}
        </>
      ) : (
        suggestion.example.trim() !== '' && (
          <p className="meal-next-card__example">{suggestion.example}</p>
        )
      )}
      {suggestion.reason.trim() !== '' && (
        <p className="meal-next-card__reason">{suggestion.reason}</p>
      )}
      <div className="meal-next-card__actions">
        <SecondaryButton
          text="让 AI 帮我配一餐"
          icon={<AppIcon name="chat" size={16} />}
          onClick={onPlanWithAi}
          className="meal-next-card__cta"
        />
        {!embedded && onOpenPreMeal && (
          <SecondaryButton
            text="餐前帮我选"
            icon={<AppIcon name="sparkles" size={15} />}
            onClick={onOpenPreMeal}
            className="meal-next-card__cta"
          />
        )}
      </div>
    </div>
  )

  if (embedded) return body
  return <AppCard className="meal-next-card">{body}</AppCard>
}

// —— 时间线 ——

export interface MealTimelineProps {
  items: Array<{ kind: 'meal'; at: number; meal: MealEntity; prevMealAt: number | null } | { kind: 'water'; at: number; water: { id: number; at: number; ml: number } }>
  onOpenMeal: (meal: MealEntity) => void
}

function JournalChips({ meal }: { meal: MealEntity }) {
  const journal = mealJournal(meal)
  const chips: string[] = []
  if (journal.context.trim() !== '') chips.push(journal.context.trim())
  if (journal.satiety.trim() !== '') chips.push(journal.satiety.trim())
  for (const feeling of journal.feelings) {
    if (feeling.trim() !== '') chips.push(feeling.trim())
  }
  if (chips.length === 0) return null
  return (
    <span className="meal-timeline__journal">
      <AppIcon name="edit" size={13} />
      {chips.slice(0, 3).map((chip) => (
        <span key={chip} className="meal-journal-chip">
          {chip}
        </span>
      ))}
      {chips.length > 3 && <span className="meal-timeline__journal-more">+{chips.length - 3}</span>}
    </span>
  )
}

export function MealTimeline({ items, onOpenMeal }: MealTimelineProps) {
  if (items.length === 0) return null
  return (
    <ol className="meal-timeline">
      {items.map((item) => {
        if (item.kind === 'water') {
          const { water } = item
          const ml = Math.max(0, Math.round(water.ml))
          return (
            <li key={`water-${water.id}`} className="meal-timeline__item meal-timeline__item--water">
              <div className="meal-timeline__rail" aria-hidden="true">
                <time className="meal-timeline__clock" dateTime={new Date(water.at).toISOString()}>
                  {formatClock(water.at)}
                </time>
                <span className="meal-timeline__node meal-timeline__node--water" />
              </div>
              <div className="meal-timeline__body">
                <div className="meal-timeline__water">
                  <span className="meal-timeline__water-icon" aria-hidden="true">
                    <AppIcon name="water" size={17} />
                  </span>
                  <span className="meal-timeline__water-text">饮水 {ml} ml</span>
                  <span className="meal-timeline__water-hint">不计卡路里</span>
                </div>
              </div>
            </li>
          )
        }

        const { meal, at, prevMealAt } = item
        const foods = mealFoods(meal)
        const categories = mealFoods(meal).length > 0 ? categoriesOf(meal) : []
        const names = foodNamesLine(foods, 4)
        const kcal = mealKcalText(meal)
        const protein = mealProteinText(meal)
        const numbers = [kcal, protein].filter((it) => it !== '').join(' · ')
        const source = mealSourceText(foods)
        const glycemic = glycemicTag(meal)
        const gap = mealGapText(prevMealAt, at)
        const primaryImage = ImagePaths.primary(meal.imagePath)

        return (
          <li key={`meal-${meal.id}`} className="meal-timeline__item">
            <div className="meal-timeline__rail" aria-hidden="true">
              <time className="meal-timeline__clock" dateTime={new Date(meal.eatenAt).toISOString()}>
                {formatClock(meal.eatenAt)}
              </time>
              <span className="meal-timeline__node" />
            </div>
            <div className="meal-timeline__body">
              {gap !== '' && <p className="meal-timeline__gap">{gap}</p>}
              <button
                type="button"
                className="meal-timeline__card nl-pressable"
                onClick={() => onOpenMeal(meal)}
                aria-label={`查看${meal.mealType}详情：${names}`}
              >
                <MealPhoto
                  path={primaryImage}
                  fallbackSrc={mealFallbackImageUrl(meal)}
                  className="meal-timeline__photo"
                />
                <span className="meal-timeline__content">
                  <span className="meal-timeline__meta">
                    {meal.mealType}
                    {categories !== '' && <span className="meal-timeline__cats"> · {categories}</span>}
                  </span>
                  <span className="meal-timeline__foods">{names}</span>
                  {numbers !== '' && (
                    <span className="meal-timeline__numbers">
                      {numbers}
                      {source !== '' && <span className="meal-timeline__source">{source}</span>}
                    </span>
                  )}
                  {(glycemic != null && glycemic !== '') && (
                    <span className="meal-timeline__glycemic">{glycemic}</span>
                  )}
                  <JournalChips meal={meal} />
                </span>
                <span className="meal-timeline__chev" aria-hidden="true">
                  <AppIcon name="chevron-right" size={18} />
                </span>
              </button>
            </div>
          </li>
        )
      })}
    </ol>
  )
}

function categoriesOf(meal: MealEntity): string {
  const seen: string[] = []
  for (const food of mealFoods(meal)) {
    if (food.category.trim() !== '' && !seen.includes(food.category)) seen.push(food.category)
  }
  return categoriesLine(seen)
}

// —— AI 今日点评 ——

export interface DayReviewCardProps {
  review: StoredReview | null
  loading: boolean
  error: string | null
  hasMeals: boolean
  onAsk: (kind: DayDietKind) => void
  onRetry?: () => void
  embedded?: boolean
}

export function DayReviewCard({ review, loading, error, hasMeals, onAsk, onRetry, embedded = false }: DayReviewCardProps) {
  const text = review?.text?.trim() ?? ''
  const errorText = (error ?? '').trim()
  const showReview = text !== ''

  const ask = (kind: DayDietKind, label: string) => (
    <button type="button" className="meal-review__action nl-pressable" onClick={() => onAsk(kind)}>
      {label}
      <AppIcon name="chevron-right" size={14} />
    </button>
  )

  const content = (
    <div className={embedded ? 'meal-review-embedded' : undefined}>
      {!embedded && (
        <div className="meal-review__head">
          <span className="meal-review__icon" aria-hidden="true">
            <AppIcon name="leaf" size={18} />
          </span>
          <h2 className="meal-review__title">AI 今日点评</h2>
          {hasMeals && !loading && <span className="meal-review__tag">AI 生成</span>}
        </div>
      )}

      {loading && (
        <div role="status">
          <p className="meal-review__loading">
            <span className="meal-review__spinner" aria-hidden="true" />
            正在结合今天的记录写点评…
          </p>
          <SkeletonLines lines={3} />
        </div>
      )}

      {!loading && errorText !== '' && (
        <div className="meal-review__error" role="alert">
          <p>{errorText}</p>
          {onRetry != null && (
            <button type="button" className="meal-text-button nl-pressable" onClick={onRetry}>
              重新生成点评
            </button>
          )}
        </div>
      )}

      {!loading && showReview && <p className="meal-review__text">{text}</p>}

      {!loading && !showReview && errorText === '' && (
        <p className="meal-review__empty">
          {hasMeals ? '点评生成中…' : '记录一餐后生成点评。'}
        </p>
      )}

      <div className="meal-review__actions" aria-label="基于今天问 AI">
        {ask('improve', '怎么补')}
        {ask('plan', '配一餐')}
        {ask('trend', '看趋势')}
      </div>
      <p className="meal-review__hint">由 AI 生成，仅供参考。</p>
    </div>
  )

  if (embedded) return content
  return <AppCard className="meal-review">{content}</AppCard>
}

// —— 近 7 天周报入口 ——

export interface WeekReportSummaryCardProps {
  report: DietWeekReport | null
  fresh: boolean
  onOpen: () => void
}

export function WeekReportSummaryCard({ report, fresh, onOpen }: WeekReportSummaryCardProps) {
  const hasContent = hasWeekContent(report)
  if (!hasContent || report == null) {
    return (
      <button type="button" className="meal-week-card meal-week-card--empty nl-pressable" onClick={onOpen}>
        <span className="meal-week-card__eyebrow">近 7 天周报</span>
        <span className="meal-week-card__title">再记几天，就能看到你的饮食规律</span>
        <span className="meal-week-card__more">
          打开周报
          <AppIcon name="chevron-right" size={16} />
        </span>
      </button>
    )
  }

  const completeDays = Math.max(0, report.recordedDays - (report.incompleteDays ?? 0))
  return (
    <button type="button" className="meal-week-card nl-pressable" onClick={onOpen}>
      <span className="meal-week-card__top">
        <span className="meal-week-card__eyebrow">近 7 天周报</span>
        {fresh && <span className="meal-week-card__fresh">新</span>}
      </span>
      <span className="meal-week-card__title">{report.summary}</span>
      <span className="meal-week-card__meta">
        记了 {report.recordedDays} 天
        {report.recordedDays > 0 && ` · 完成 ${completeDays} 天`}
        {report.totalFoodKinds > 0 && ` · 共 ${report.totalFoodKinds} 种食物`}
      </span>
      {report.highlights.length > 0 && (
        <span className="meal-week-card__line meal-week-card__line--good">
          <span className="meal-week-card__label">亮点</span>
          {report.highlights[0]}
        </span>
      )}
      {report.concerns.length > 0 && (
        <span className="meal-week-card__line meal-week-card__line--warn">
          <span className="meal-week-card__label">需注意</span>
          {report.concerns[0]}
        </span>
      )}
      <span className="meal-week-card__more">
        查看近 7 天
        <AppIcon name="chevron-right" size={16} />
      </span>
    </button>
  )
}

// —— 个人规律 ——

export interface PersonalPatternsCardProps {
  patterns: PersonalPattern[]
}

export function PersonalPatternsCard({ patterns }: PersonalPatternsCardProps) {
  if (patterns.length === 0) return null
  return (
    <AppCard className="meal-patterns">
      <div className="meal-patterns__head">
        <h2 className="meal-patterns__title">你的饮食规律</h2>
        <span className="meal-patterns__sub">来自近 7 天记录</span>
      </div>
      <ul className="meal-patterns__list">
        {patterns.map((pattern) => (
          <li
            key={pattern.id}
            className={`meal-pattern meal-pattern--${pattern.tone.toLowerCase()}`}
          >
            <p className="meal-pattern__title">{pattern.title}</p>
            <p className="meal-pattern__detail">{pattern.detail}</p>
            {pattern.tip.trim() !== '' && <p className="meal-pattern__tip">{pattern.tip}</p>}
          </li>
        ))}
      </ul>
    </AppCard>
  )
}

// —— 常吃组合（折叠） ——

export interface FrequentCombosCardProps {
  combos: MealCombo[]
  onApply: (combo: MealCombo) => void
}

export function FrequentCombosCard({ combos, onApply }: FrequentCombosCardProps) {
  const [expanded, setExpanded] = useState(false)
  if (combos.length === 0) return null
  return (
    <AppCard className="meal-combos">
      <button
        type="button"
        className="meal-combos__toggle nl-pressable"
        aria-expanded={expanded}
        onClick={() => setExpanded((value) => !value)}
      >
        <span className="meal-combos__title">常吃组合</span>
        <AppIcon name={expanded ? 'chevron-down' : 'chevron-right'} size={20} />
      </button>
      {expanded && (
        <ul className="meal-combos__list">
          {combos.map((combo) => (
            <li key={`${combo.mealType}-${combo.label}`}>
              <button
                type="button"
                className="meal-combos__row nl-pressable"
                onClick={() => onApply(combo)}
              >
                <span className="meal-combos__row-text">
                  <span className="meal-combos__row-title">{combo.label}</span>
                  <span className="meal-combos__row-sub">
                    {combo.mealType} · 吃过 {combo.count} 次
                  </span>
                </span>
                <span className="meal-combos__row-action">记一餐</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </AppCard>
  )
}

/** 供页面调用的纯展示小工具：某天的需注意维度数与维度点。 */
export function dayWarnLabel(day: Parameters<typeof dayWarnCount>[0]): string {
  const count = dayWarnCount(day)
  return count > 0 ? `${count} 项需注意` : '无缺项'
}

export type { MealFoodEntry }

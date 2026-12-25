/**
 * [INPUT]: 依赖 useApp<MealApp> 与 useAppState、共享组件、MealCards/MealDetailSheet、MealWeekStats/MealItemsCodec/ImagePaths
 * [OUTPUT]: 导出零参数页面 MealWeekScreenView（Screen.MEAL_WEEK 的 root：近 7 天周报）
 * [POS]: 饮食 tab 之下的二级页；按天折叠查看结构评估与餐食，可编辑、删除单餐，回看个人规律与周报建议
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useRef, useState } from 'react'
import './meal.css'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppCard, DestructiveConfirmDialog, EmptyState } from '../../ui/components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppTopBar } from '../../ui/components/Components'
import { DietStatus, type DietDayReport } from '../../core/engine/DietQuality'
import { EatingMethod } from '../../core/engine/EatingMethod'
import { MealItemsCodec } from '../../core/logic/MealItemsCodec'
import { MealWeekStats, type DayDetail, type DaySegmentRecorded } from '../../core/logic/MealWeekStats'
import { ImagePaths } from '../../core/data/ImagePaths'
import type { MealEntity } from '../../core/data/Entities'
import { dietStatusLabel, mealFallbackImageUrl, mealKcalText } from './mealModel'
import { DietDimensionRow, DietStatusDot } from './DietPlate'
import { MealDetailSheet } from './MealDetailSheet'
import { FoodFrequencyCard } from './FoodFrequencyCard'
import {
  MealPhoto,
  PersonalPatternsCard,
  dayWarnLabel,
  useMealImageUrl,
} from './MealCards'
import type { MealApp } from './MealApp'
import { journalShortSummary, type MealJournalMeta } from '../../core/app/Navigation'

/** 没有记录的日子不占卡片，连续几天压成一行浅色文字，免得比有内容的卡更显眼。 */
function EmptyDaysLine({ label }: { label: string }) {
  return <p className="meal-week-empty-days">{label} 未记录</p>
}

function StatusLegend() {
  return (
    <div className="meal-week-legend" aria-label="结构状态图例">
      {[DietStatus.GOOD, DietStatus.INFO, DietStatus.WARN].map((status) => (
        <span key={status} className="meal-week-legend__item">
          <DietStatusDot status={status} />
          {dietStatusLabel(status)}
        </span>
      ))}
    </div>
  )
}

/** 默认只列「需补」「留意」的维度，良好的折成一行，点开再看。 */
function DayDimensions({ report }: { report: DietDayReport }) {
  const [showGood, setShowGood] = useState(false)
  const good = report.dimensions.filter((d) => d.status === DietStatus.GOOD)
  const notable = report.dimensions.filter((d) => d.status !== DietStatus.GOOD)
  return (
    <div className="meal-week-day__dims">
      {notable.map((d) => (
        <DietDimensionRow key={d.id} dimension={d} showAdvice />
      ))}
      {good.length > 0 && (
        <>
          {showGood &&
            good.map((d) => <DietDimensionRow key={d.id} dimension={d} showAdvice={false} />)}
          <button
            type="button"
            className="meal-week-day__good-toggle"
            aria-expanded={showGood}
            onClick={() => setShowGood((v) => !v)}
          >
            {showGood
              ? '收起良好项'
              : `${MealWeekStats.foldedGoodLabel(notable.length, good.length)} ›`}
          </button>
        </>
      )}
    </div>
  )
}

function decodeNames(meal: MealEntity): string {
  try {
    return MealItemsCodec.decode(meal.itemsJson)
      .foods.map((f) => f.name)
      .join('、')
  } catch {
    return ''
  }
}

function WeekMealRow({
  meal,
  onOpen,
  onEdit,
  onDelete,
}: {
  meal: MealEntity
  onOpen: (meal: MealEntity) => void
  onEdit: (meal: MealEntity) => void
  onDelete: (meal: MealEntity) => void
}) {
  const photoPath = ImagePaths.primary(meal.imagePath)
  const decoded = useMemo(() => {
    try {
      return MealItemsCodec.decode(meal.itemsJson)
    } catch {
      return null
    }
  }, [meal.itemsJson])
  const names = decoded?.foods.map((f) => f.name).join('、') ?? ''
  const journal = decoded === null ? '' : journalShortSummary(decoded.journal)
  return (
    <div className="meal-week-meal">
      <button
        type="button"
        className="meal-week-meal__main"
        onClick={() => onOpen(meal)}
        aria-label={`查看${meal.mealType}`}
      >
        <MealPhoto
          path={photoPath}
          fallbackSrc={mealFallbackImageUrl(meal)}
          className="meal-week-meal__thumb"
          alt=""
        />
        <span className="meal-week-meal__info">
          <span className="meal-week-meal__title">
            <strong>{meal.mealType}</strong>
            <span className="meal-week-meal__kcal">{mealKcalText(meal)}</span>
          </span>
          {names !== '' && <span className="meal-week-meal__names">{names}</span>}
          {journal !== '' && <span className="meal-week-meal__journal">{journal}</span>}
        </span>
      </button>
      <button
        type="button"
        className="meal-icon-button"
        aria-label={`编辑${meal.mealType}`}
        onClick={() => onEdit(meal)}
      >
        <AppIcon name="edit" size={17} />
      </button>
      <button
        type="button"
        className="meal-icon-button meal-icon-button--danger"
        aria-label={`删除${meal.mealType}`}
        onClick={() => onDelete(meal)}
      >
        <AppIcon name="trash" size={17} />
      </button>
    </div>
  )
}

function DayCard({
  day,
  expanded,
  onToggle,
  onOpenMeal,
  onEditMeal,
  onDeleteMeal,
}: {
  day: DayDetail
  expanded: boolean
  onToggle: () => void
  onOpenMeal: (meal: MealEntity) => void
  onEditMeal: (meal: MealEntity) => void
  onDeleteMeal: (meal: MealEntity) => void
}) {
  const hasMeals = day.mealCount > 0
  const report = day.report
  const kcal = day.nutrition?.kcal ?? 0
  const protein = day.nutrition?.protein ?? 0
  const foodNames = [...new Set(day.foods.map((f) => f.name))].slice(0, 8).join('、')
  return (
    <AppCard className="meal-week-day" contentPadding="var(--space-4)">
      {hasMeals ? (
        <button
          type="button"
          className="meal-week-day__summary"
          aria-expanded={expanded}
          onClick={onToggle}
        >
          <span className="meal-week-day__date">
            <strong>{day.label}</strong>
            <span>{day.mealCount} 餐</span>
          </span>
          <span className="meal-week-day__body">
            <span className="meal-week-day__foods">{foodNames || '没有记录'}</span>
            <span className="meal-week-day__meta">
              {kcal > 0
                ? `约 ${Math.round(kcal)} kcal · 蛋白 ${Math.round(protein)}g`
                : day.categories.join(' · ')}
            </span>
            {report.recordIncomplete ? (
              <span className="meal-week-day__incomplete">这天记录不全</span>
            ) : (
              <span className="meal-week-day__warns">
                <span className="meal-week-day__dots" aria-hidden="true">
                  {report.dimensions.map((d) => (
                    <DietStatusDot key={d.id} status={d.status} />
                  ))}
                </span>
                {dayWarnLabel(day)}
              </span>
            )}
          </span>
          <AppIcon name={expanded ? 'chevron-down' : 'chevron-right'} size={18} />
        </button>
      ) : (
        <div className="meal-week-day__summary meal-week-day__summary--empty">
          <span className="meal-week-day__date">
            <strong>{day.label}</strong>
            <span>未记录</span>
          </span>
          <span className="meal-week-day__body">
            <span className="meal-week-day__foods">没有记录</span>
          </span>
        </div>
      )}

      {expanded && hasMeals && (
        <div className="meal-week-day__details">
          <div className="meal-week-day__divider" aria-hidden="true" />
          {report.recordIncomplete ? (
            <p className="meal-week-day__summary-text">{report.summary}</p>
          ) : (
            <DayDimensions report={report} />
          )}
          {!report.recordIncomplete && report.special.length > 0 && (
            <div className="meal-week-day__special">
              <span className="meal-week-day__special-title">特别关注</span>
              {report.special.map((d) => (
                <DietDimensionRow key={d.id} dimension={d} showAdvice />
              ))}
            </div>
          )}
          <div className="meal-week-day__divider" aria-hidden="true" />
          <div className="meal-week-day__meals">
            {day.meals.map((meal) => (
              <WeekMealRow
                key={meal.id}
                meal={meal}
                onOpen={onOpenMeal}
                onEdit={onEditMeal}
                onDelete={onDeleteMeal}
              />
            ))}
          </div>
        </div>
      )}
    </AppCard>
  )
}

export function MealWeekScreenView() {
  const app = useApp<MealApp>()
  useAppState(app)
  const days = app.mealWeekDays
  const weekReport = app.dietWeekReport ?? null
  const patterns = app.personalPatterns ?? []
  const streakDays = app.mealStreakDays ?? 0
  const dailyTarget = app.dailyNutritionTarget ?? null
  const avoidMemos = app.avoidMemos ?? []

  const recorded = useMemo(() => days.filter((d) => d.mealCount > 0), [days])
  const intake = useMemo(() => MealWeekStats.weekIntake(days), [days])
  const segments = useMemo(() => MealWeekStats.daySegments(days), [days])
  const mealCount = useMemo(() => recorded.reduce((sum, d) => sum + d.mealCount, 0), [recorded])

  const [expanded, setExpanded] = useState<string | null>(null)
  const autoExpanded = useRef(false)
  useEffect(() => {
    if (autoExpanded.current) return
    if (recorded.length > 0) {
      autoExpanded.current = true
      setExpanded(recorded[recorded.length - 1].dateKey)
    }
  }, [recorded])

  const [detailId, setDetailId] = useState<number | null>(null)
  const [pendingDelete, setPendingDelete] = useState<MealEntity | null>(null)
  const [insightTab, setInsightTab] = useState<'freq' | 'patterns'>('freq')
  const allMeals = useMemo(() => days.flatMap((d) => d.meals), [days])
  const detailMeal = detailId === null ? null : (allMeals.find((m) => m.id === detailId) ?? null)

  const openMeal = (meal: MealEntity): void => setDetailId(meal.id)

  const requestDelete = (meal: MealEntity): void => {
    setPendingDelete(meal)
  }

  const confirmDelete = (meal: MealEntity): void => {
    setPendingDelete(null)
    setDetailId((cur) => (cur === meal.id ? null : cur))
    void app.deleteMeal(meal)
  }

  const updateJournal = (meal: MealEntity, journal: MealJournalMeta): void => {
    void app.updateMealJournal(meal, journal)
  }

  const weekRhythm = useMemo(() => {
    if (!app.eatingMethodId || app.eatingMethodId === 'none') return null
    const allWeekMeals = recorded.flatMap((d) => d.meals)
    const ws = EatingMethod.weekSummary(allWeekMeals, app.eatingMethodId, app.eatingCutoffMinutes)
    return ws.trackedDays > 0 ? ws : null
  }, [recorded, app.eatingMethodId, app.eatingCutoffMinutes])

  const hasFreq = Boolean(app.foodFrequencyReport)
  const hasPatterns = patterns.length > 0
  const activeInsightTab = insightTab === 'freq' && !hasFreq ? 'patterns' : insightTab

  return (
    <div className="meal-page meal-page--sub meal-week">
      <AppTopBar title="近 7 天周报" onBack={() => app.back()} />

      <div className="meal-week__scroll">
        <AppCard className="meal-week-overview">
          <h2 className="meal-week-overview__title">近 7 天记录了 {recorded.length} 天</h2>
          <p className="meal-week-overview__sub">
            {recorded.length === 0
              ? '这 7 天还没有记录'
              : [
                  `共 ${mealCount} 餐`,
                  weekReport !== null && weekReport.totalFoodKinds > 0
                    ? `${weekReport.totalFoodKinds} 种食物`
                    : null,
                  streakDays >= 2 ? `连记 ${streakDays} 天` : null,
                ]
                  .filter((part): part is string => part !== null)
                  .join(' · ')}
          </p>

          {intake !== null &&
            (intake.avgKcal !== null && intake.avgProtein !== null ? (
              <>
                <div className="meal-week-metrics">
                  <div className="meal-week-metric">
                    <span className="meal-week-metric__label">日均热量</span>
                    <strong className="meal-week-metric__value">{Math.round(intake.avgKcal)} kcal</strong>
                    {dailyTarget !== null && (
                      <span className="meal-week-metric__sub">目标 {Math.round(dailyTarget.kcal)}</span>
                    )}
                  </div>
                  <div className="meal-week-metric">
                    <span className="meal-week-metric__label">日均蛋白</span>
                    <strong className="meal-week-metric__value">{Math.round(intake.avgProtein)} g</strong>
                    {dailyTarget !== null && (
                      <span className="meal-week-metric__sub">
                        目标 {Math.round(dailyTarget.proteinGrams)}g
                      </span>
                    )}
                  </div>
                </div>
                <p className="meal-week-overview__note">按 {intake.completeDays} 天完整记录估算</p>
              </>
            ) : (
              <p className="meal-week-overview__note">记录不全，暂不算日均</p>
            ))}

          {weekRhythm !== null && (
            <div className="meal-week-inline-strip">
              <AppIcon name="clock" size={15} />
              <span>{weekRhythm.method.title}</span>
              <strong className="meal-week-inline-strip__val">
                达标 {weekRhythm.metDays} / {weekRhythm.trackedDays} 天
              </strong>
            </div>
          )}

          {app.bodyMetricSummaries && app.bodyMetricSummaries.length > 0 && (
            <div className="meal-week-body-inline">
              <div className="meal-body-trend-card__head">
                <span className="meal-week-body-inline__label">身体反馈</span>
                {app.openBodyMetrics && (
                  <button
                    type="button"
                    className="meal-body-trend-card__link"
                    onClick={() => app.openBodyMetrics?.()}
                  >
                    记指标 ›
                  </button>
                )}
              </div>
              <div className="meal-body-trend-grid">
                {app.bodyMetricSummaries.map((m) => (
                  <div key={m.kind} className="meal-body-trend-item">
                    <span className="meal-body-trend-item__label">{m.label}</span>
                    <strong className="meal-body-trend-item__value">{m.latestText}</strong>
                    {m.changeText && <span className="meal-body-trend-item__change">{m.changeText}</span>}
                  </div>
                ))}
              </div>
            </div>
          )}

          {weekReport !== null && weekReport.hasContent && (
            <div className="meal-week-overview__report">
              <div className="meal-week-overview__divider" aria-hidden="true" />
              <WeekPoints label="亮点" items={weekReport.highlights} tone="good" />
              <WeekPoints label="需注意" items={weekReport.concerns} tone="warn" />
              <WeekPoints label="下周试试" items={weekReport.tips} tone="tip" />
              {weekReport.incompleteDays > 0 && (
                <p className="meal-week-overview__incomplete">
                  · {weekReport.incompleteDays} 天记录不全，未计入结构统计
                </p>
              )}
            </div>
          )}
        </AppCard>

        {app.weeklyExperiment && (() => {
          const exp = app.weeklyExperiment
          const doneDays = app.experimentDoneDays ?? []
          const todayIso = (() => {
            const d = new Date()
            return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
          })()
          const doneToday = doneDays.includes(todayIso)
          return (
            <AppCard className="meal-experiment-card">
              <div className="meal-experiment-card__head">
                <div>
                  <p className="meal-eyebrow">本周微实验 · 试 5 天</p>
                  <h2 className="meal-experiment-card__title">{exp.title}</h2>
                </div>
                <span className="meal-experiment-card__count">
                  {doneDays.length} / {exp.targetDays} 天
                </span>
              </div>
              <p className="meal-experiment-card__action">{exp.action}</p>
              <p className="meal-experiment-card__why">{exp.why}</p>
              <div className="meal-experiment-card__dots" aria-hidden="true">
                {Array.from({ length: exp.targetDays }, (_, i) => (
                  <span
                    key={i}
                    className={`meal-experiment-card__dot${i < doneDays.length ? ' is-done' : ''}`}
                  />
                ))}
              </div>
              {app.toggleWeeklyExperimentToday && (
                <button
                  type="button"
                  className={`meal-experiment-card__btn nl-pressable${doneToday ? ' is-done' : ''}`}
                  onClick={() => app.toggleWeeklyExperimentToday?.()}
                >
                  <AppIcon name={doneToday ? 'check-circle' : 'sparkles'} size={15} />
                  <span>{doneToday ? '今天已打卡（点击可撤销）' : '今天做到了 · 打卡 +1'}</span>
                </button>
              )}
            </AppCard>
          )
        })()}

        {(hasFreq || hasPatterns) && (
          <div className="meal-week-insights">
            {hasFreq && hasPatterns && (
              <div className="meal-hub-tabs" role="tablist" aria-label="本周习惯洞察">
                <button
                  type="button"
                  role="tab"
                  aria-selected={activeInsightTab === 'freq'}
                  className={`meal-hub-tab${activeInsightTab === 'freq' ? ' is-active' : ''}`}
                  onClick={() => setInsightTab('freq')}
                >
                  常吃守护
                </button>
                <button
                  type="button"
                  role="tab"
                  aria-selected={activeInsightTab === 'patterns'}
                  className={`meal-hub-tab${activeInsightTab === 'patterns' ? ' is-active' : ''}`}
                  onClick={() => setInsightTab('patterns')}
                >
                  饮食规律
                </button>
              </div>
            )}
            {activeInsightTab === 'freq' && app.foodFrequencyReport && (
              <FoodFrequencyCard report={app.foodFrequencyReport} />
            )}
            {activeInsightTab === 'patterns' && hasPatterns && (
              <PersonalPatternsCard patterns={patterns} />
            )}
          </div>
        )}

        {recorded.length === 0 ? (
          <AppCard className="meal-week-empty">
            <EmptyState
              icon={<AppIcon name="edit" size={26} />}
              title="还没有可看的记录"
              subtitle="记录几餐后，这里会按天汇总。"
            />
          </AppCard>
        ) : (
          <>
            <div className="meal-week__section">
              <h2 className="meal-week__section-title">每天明细</h2>
            </div>
            <StatusLegend />
            <div className="meal-week__days">
              {segments.map((segment) =>
                segment.kind === 'recorded' ? (
                  <DayCard
                    key={segment.day.dateKey}
                    day={(segment as DaySegmentRecorded).day}
                    expanded={expanded === segment.day.dateKey}
                    onToggle={() =>
                      setExpanded((cur) => (cur === segment.day.dateKey ? null : segment.day.dateKey))
                    }
                    onOpenMeal={openMeal}
                    onEditMeal={(meal) => app.editMeal(meal)}
                    onDeleteMeal={requestDelete}
                  />
                ) : (
                  <EmptyDaysLine key={segment.days[0]?.dateKey ?? segment.label} label={segment.label} />
                ),
              )}
            </div>
          </>
        )}
      </div>

      {detailMeal !== null && (
        <MealDetailSheet
          key={detailMeal.id}
          meal={detailMeal}
          avoidMemos={avoidMemos}
          onEdit={(meal) => {
            setDetailId(null)
            app.editMeal(meal)
          }}
          onDelete={(meal) => {
            setDetailId(null)
            setPendingDelete(meal)
          }}
          onUpdateJournal={updateJournal}
          onClose={() => setDetailId(null)}
        />
      )}

      {pendingDelete !== null && (
        <DestructiveConfirmDialog
          title="删除这一餐？"
          text={deleteConfirmText(pendingDelete)}
          confirmText="删除"
          onConfirm={() => confirmDelete(pendingDelete)}
          onDismiss={() => setPendingDelete(null)}
        />
      )}
    </div>
  )
}

function deleteConfirmText(meal: MealEntity): string {
  const names = decodeNames(meal)
  return `${meal.mealType}${names !== '' ? `：${names}` : ''}。照片与 AI 点评会一并删除，无法恢复。`
}

function WeekPoints({
  label,
  items,
  tone,
}: {
  label: string
  items: string[]
  tone: 'good' | 'warn' | 'tip'
}) {
  if (items.length === 0) return null
  return (
    <div className={`meal-week-points meal-week-points--${tone}`}>
      <span className="meal-week-points__label">{label}</span>
      <ul className="meal-week-points__list">
        {items.map((text) => (
          <li key={text}>{text}</li>
        ))}
      </ul>
    </div>
  )
}

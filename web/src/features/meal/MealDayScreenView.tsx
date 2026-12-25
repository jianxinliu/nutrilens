/**
 * [INPUT]: 依赖 useApp<MealApp>/useAppState、共享组件、MealCards/DietPlate/MealDetailSheet/MealTextDialog、MealDayStats/MealCompanion
 * [OUTPUT]: 导出零参数页面 MealDayScreenView（Screen.MEAL 的 root：今日饮食手账）
 * [POS]: 饮食 tab 首页：空态引导记第一餐；有记录后依次是定性摘要、膳食结构、下一餐建议、时间线、AI 点评、周报入口、个人规律、常吃组合与饮食模式
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useState } from 'react'
import './meal.css'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppCard, AppDivider, EmptyState, PrimaryButton, SecondaryButton, SectionHeader, SettingRow } from '../../ui/components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { EmptyMealIllustration } from '../../ui/components/EditorialIllustrations'
import { Screen, type MealJournalMeta } from '../../core/app/Navigation'
import type { MealEntity } from '../../core/data/Entities'
import { MealCompanion } from '../../core/engine/MealCompanion'
import { DietQuality, DietStatus, SpecialGroup } from '../../core/engine/DietQuality'
import { DietSchoolFit } from '../../core/engine/DietSchoolFit'
import { EatingMethod } from '../../core/engine/EatingMethod'
import { FlavorAndDecision } from '../../core/engine/FlavorAndDecision'
import { MealDayStats } from '../../core/logic/MealDayStats'
import { MealItemsCodec } from '../../core/logic/MealItemsCodec'
import { PreMealDecisionSheet } from '../home/PreMealDecisionSheet'
import { EatingMethodSheet, EatingWindowCard } from './EatingMethodCard'
import { FoodFrequencyCard } from './FoodFrequencyCard'
import { SeasonalVegCard } from './SeasonalVegCard'
import { formatMonthDay } from './mealModel'
import { buildTimeline } from './mealModel'
import {
  DayReviewCard,
  DaySummaryCard,
  DietStructureCard,
  FrequentCombosCard,
  MealTimeline,
  NextMealCard,
  PersonalPatternsCard,
  WeekReportSummaryCard,
} from './MealCards'
import { MealDetailSheet } from './MealDetailSheet'
import { MealTextDialog } from './MealTextDialog'
import type { MealApp } from './MealApp'

/** AppModel 的可选刷新动作；未提供时页面只展示当前状态。 */
function runOptional(action: (() => void | Promise<void>) | undefined): void {
  if (!action) return
  try {
    void Promise.resolve(action()).catch(() => undefined)
  } catch {
    // AppModel 会把可展示的失败写进 dayReviewError 等状态；这里只兜住同步抛出，避免打断页面。
  }
}

export function MealDayScreenView() {
  const app = useApp<MealApp>()
  useAppState(app)

  const meals = app.mealsToday ?? []
  const waters = app.waterToday ?? []
  const waterTotal = useMemo(
    () => waters.reduce((sum, water) => sum + (Number.isFinite(water.ml) && water.ml > 0 ? water.ml : 0), 0),
    [waters],
  )
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const refresh = () => setNow(Date.now())
    const timer = window.setInterval(refresh, 60_000)
    const onVis = () => {
      if (document.visibilityState === 'visible') refresh()
    }
    document.addEventListener('visibilitychange', onVis)
    return () => {
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', onVis)
    }
  }, [])
  const dateLabel = formatMonthDay(now)
  const eatingMethodId = app.eatingMethodId ?? 'none'
  const eatingStartMinutes =
    app.eatingWindowStartMinutes ??
    (app.eatingWindowStartHour !== undefined ? app.eatingWindowStartHour * 60 : 11 * 60)
  const eatingCutoffMinutes = app.eatingCutoffMinutes ?? 20 * 60
  const eatingSchedule = useMemo(
    () => ({
      methodId: eatingMethodId,
      startMinutes: eatingStartMinutes,
      cutoffMinutes: eatingCutoffMinutes,
      dietSchoolId: app.dietSchoolId,
    }),
    [eatingMethodId, eatingStartMinutes, eatingCutoffMinutes, app.dietSchoolId],
  )
  const summary = MealDayStats.compute(meals, waterTotal, app.dietGroups, now, eatingSchedule)
  const report = app.dietWeekReport ?? null
  const fresh = app.weekReportIsFresh === true
  const streakDays = app.mealStreakDays ?? 0

  const loggedMealTypes = useMemo(() => new Set(meals.map((meal) => meal.mealType)), [meals])
  const nextMeal =
    meals.length > 0
      ? MealCompanion.suggestNextMeal(
          summary.report,
          summary.nutrition,
          app.dailyNutritionTarget ?? null,
          now,
          app.dietSchoolFit ?? null,
          loggedMealTypes,
          eatingSchedule,
          meals,
        )
      : null

  const timeline = useMemo(() => buildTimeline(meals, waters), [meals, waters])

  const [detailId, setDetailId] = useState<number | null>(null)
  const [textOpen, setTextOpen] = useState(false)
  const [moreOpen, setMoreOpen] = useState(false)
  const [methodSheetOpen, setMethodSheetOpen] = useState(false)
  const [preMealOpen, setPreMealOpen] = useState(false)
  const detailMeal = detailId === null ? null : (meals.find((meal) => meal.id === detailId) ?? null)
  const waterCupMl = Math.round(app.waterCupMl ?? 250)
  const eatingEval = EatingMethod.evaluateDay(
    meals,
    app.lastMealBeforeTodayAt ?? null,
    eatingMethodId,
    eatingSchedule,
    now,
  )

  const hasAnyRecord = meals.length > 0 || waterTotal > 0
  const eatenFoods = useMemo(
    () =>
      meals.flatMap((m) =>
        MealItemsCodec.decode(m.itemsJson).foods
          .map((f) => ({ name: f.name.trim(), category: f.category }))
          .filter((f) => f.name !== ''),
      ),
    [meals],
  )
  const sceneIdeas = useMemo(
    () =>
      meals.length > 0
        ? FlavorAndDecision.ideasForNextMeal({
            report: summary.report,
            consumed: summary.nutrition,
            target: app.dailyNutritionTarget ?? null,
            schoolId: app.dietSchoolId,
            isVegetarian: app.dietGroups.has(SpecialGroup.VEGETARIAN),
            nowMillis: now,
            eatenNames: eatenFoods.map((f) => f.name),
          })
        : null,
    [meals.length, summary.report, summary.nutrition, app.dailyNutritionTarget, app.dietSchoolId, app.dietGroups, now, eatenFoods],
  )
  const freqReport = app.foodFrequencyReport ?? null
  const vegDim = summary.report.dimensions.find((d) => d.id === DietQuality.ID_VEG_FRUIT)
  const needDarkVeg = meals.length > 0 && vegDim !== undefined && vegDim.status !== DietStatus.GOOD
  const isLowCarb = app.dietSchoolId === 'keto' || app.dietSchoolId === 'low_carb'
  const openSeasonalVeg = (query?: string | null): void => {
    if (app.openSeasonalVegetables) app.openSeasonalVegetables(query)
    else app.navigate(Screen.SEASONAL_VEGETABLES)
  }
  const openGlycemic = (query: string): void => {
    if (app.openGlycemicIndex) app.openGlycemicIndex(query)
    else app.navigate(Screen.GLYCEMIC)
  }
  const currentSchoolTitle =
    app.dietSchoolFit?.schoolTitle ??
    app.dietSchools?.find((school) => school.id === app.dietSchoolId)?.title ??
    '选择参考模式'

  // 挂载（含从别的页面 navigate(MEAL)）时刷新当天点评与周报红点；AppModel 内部幂等。
  useEffect(() => {
    runOptional(app.refreshDayReviewIfVisible)
    runOptional(app.maybeRefreshWeekReportBadge)
  }, [app])

  // 从后台回到可见状态时，若仍停在饮食页，也补一次当天点评刷新。
  useEffect(() => {
    const onVisible = (): void => {
      if (document.visibilityState !== 'visible') return
      if (app.ui.screen !== Screen.MEAL) return
      runOptional(app.refreshDayReviewIfVisible)
    }
    document.addEventListener('visibilitychange', onVisible)
    return () => document.removeEventListener('visibilitychange', onVisible)
  }, [app])

  const openWeek = (): void => {
    if (fresh) app.markWeekReportSeen()
    app.navigate(Screen.MEAL_WEEK)
  }

  const openSchool = (): void => {
    if (app.openDietSchool) app.openDietSchool()
    else app.navigate(Screen.DIET_SCHOOL)
  }

  const openMeal = (meal: MealEntity): void => setDetailId(meal.id)

  const editMeal = (meal: MealEntity): void => {
    setDetailId(null)
    app.editMeal(meal)
  }

  const deleteMeal = (meal: MealEntity): void => {
    setDetailId(null)
    void app.deleteMeal(meal)
  }

  const updateJournal = (meal: MealEntity, journal: MealJournalMeta): void => {
    void app.updateMealJournal(meal, journal)
  }

  const retryReview = app.retryDayReview
    ? () => runOptional(app.retryDayReview)
    : undefined

  return (
    <div className="meal-page meal-page--day">
      {hasAnyRecord ? (
        <>
          {meals.length > 0 ? (
            <DaySummaryCard summary={summary} streakDays={streakDays} dateLabel={dateLabel} />
          ) : (
            <>
              <header className="meal-page__hero">
                <p className="meal-eyebrow">饮食 · {dateLabel}</p>
                <h1 className="meal-page__title">今日饮食手账</h1>
              </header>
              <AppCard className="meal-water-only">
                <p className="meal-eyebrow">今天只记了饮水</p>
                <p className="meal-water-only__value">已饮水 {waterTotal} ml</p>
              </AppCard>
            </>
          )}

          {meals.length > 0 && (
            <DietStructureCard
              summary={summary}
              schoolFit={app.dietSchoolFit ?? null}
              schoolTitle={currentSchoolTitle}
              onOpenSchool={openSchool}
            />
          )}

          <div className="meal-quick-bar" aria-label="快捷记录">
            <button type="button" className="meal-quick-btn meal-quick-btn--primary nl-pressable" onClick={() => app.openMealScan()}>
              <AppIcon name="camera" size={16} />
              <span>拍一餐</span>
            </button>
            <button type="button" className="meal-quick-btn nl-pressable" onClick={() => setTextOpen(true)}>
              <AppIcon name="edit" size={15} />
              <span>文字记</span>
            </button>
            <button type="button" className="meal-quick-btn nl-pressable" onClick={() => setPreMealOpen(true)}>
              <AppIcon name="sparkles" size={15} />
              <span>帮我选</span>
            </button>
            {app.addWaterCup && (
              <button type="button" className="meal-quick-btn nl-pressable" onClick={() => app.addWaterCup?.()}>
                <AppIcon name="water" size={15} />
                <span>+{waterCupMl}ml</span>
              </button>
            )}
          </div>

          <EatingWindowCard evaluation={eatingEval} onConfigure={() => setMethodSheetOpen(true)} />

          {nextMeal !== null && (
            <NextMealCard
              suggestion={nextMeal}
              sceneIdeas={sceneIdeas}
              onPlanWithAi={() => app.askAboutDayDiet('plan')}
              onOpenPreMeal={() => setPreMealOpen(true)}
            />
          )}

          {freqReport !== null && (
            <FoodFrequencyCard report={freqReport} compact />
          )}

          <SeasonalVegCard
            now={now}
            eatenFoods={eatenFoods}
            needDarkVeg={needDarkVeg}
            isLowCarb={isLowCarb}
            onOpenLibrary={openSeasonalVeg}
            onOpenGlycemic={openGlycemic}
          />

          <section className="meal-day__timeline" aria-label="今日时间线">
            <SectionHeader
              title="今日食光轴"
              subtitle={`${meals.length} 餐${waterTotal > 0 ? ` · 饮水 ${waterTotal} ml` : ''}`}
            />
            <MealTimeline items={timeline} onOpenMeal={openMeal} />
          </section>

          <DayReviewCard
            review={app.dayReview ?? null}
            loading={app.dayReviewLoading === true}
            error={app.dayReviewError ?? null}
            hasMeals={meals.length > 0}
            onAsk={(kind) => app.askAboutDayDiet(kind)}
            onRetry={retryReview}
          />

          <WeekReportSummaryCard report={report} fresh={fresh} onOpen={openWeek} />

          <section className="meal-more-section">
            <button
              type="button"
              className="meal-more-toggle nl-pressable"
              aria-expanded={moreOpen}
              onClick={() => setMoreOpen((v) => !v)}
            >
              <span>更多洞察与偏好（规律 · 常吃 · {currentSchoolTitle}）</span>
              <span style={{ display: 'inline-flex', transform: moreOpen ? 'rotate(180deg)' : undefined, transition: 'transform 160ms ease' }}>
                <AppIcon name="chevron-down" size={16} />
              </span>
            </button>
            {moreOpen && (
              <div className="meal-more-body">
                <PersonalPatternsCard patterns={app.personalPatterns ?? []} />
                <FrequentCombosCard combos={app.mealCombos ?? []} onApply={(combo) => app.applyMealCombo(combo)} />
                <AppCard className="meal-school-entry">
                  <SettingRow
                    title="饮食流派（吃什么）"
                    subtitle={`当前：${currentSchoolTitle} · 中西流派自由切换`}
                    icon={
                      <img
                        src={DietSchoolFit.imageUrl(app.dietSchoolId ?? 'balanced')}
                        alt=""
                        width={36}
                        height={36}
                        loading="lazy"
                        decoding="async"
                        className="meal-school-entry__thumb"
                      />
                    }
                    iconContainer="transparent"
                    onClick={openSchool}
                    showChevron
                  />
                </AppCard>
                <AppCard className="meal-school-entry">
                  <SettingRow
                    title="进食方法（什么时候吃）"
                    subtitle={
                      eatingMethodId === 'none'
                        ? '可选 16+8 / 14+10 / 戒夜宵 / 进餐顺序'
                        : `当前：${eatingEval.method.title}${eatingEval.targetWindowText ? ` · ${eatingEval.targetWindowText}` : ''}`
                    }
                    icon={<AppIcon name="clock" size={18} />}
                    onClick={() => setMethodSheetOpen(true)}
                    showChevron
                  />
                </AppCard>
              </div>
            )}
          </section>
        </>
      ) : (
        <>
          <header className="meal-page__hero">
            <p className="meal-eyebrow">饮食 · {dateLabel}</p>
            <h1 className="meal-page__title">今日饮食手账</h1>
          </header>
          <AppCard className="meal-empty">
            <EmptyState
              illustration={<EmptyMealIllustration />}
              title="今天还没有餐食记录"
              subtitle="拍下第一餐，或先让顾问帮你挑。"
              action={
                <div className="meal-empty__actions">
                  <div className="meal-empty__row">
                    <PrimaryButton
                      text="拍一餐"
                      icon={<AppIcon name="camera" size={17} />}
                      onClick={() => app.openMealScan()}
                    />
                    <SecondaryButton
                      text="文字记"
                      icon={<AppIcon name="edit" size={15} />}
                      onClick={() => setTextOpen(true)}
                    />
                  </div>
                  <button
                    type="button"
                    className="meal-empty__premeal nl-pressable"
                    onClick={() => setPreMealOpen(true)}
                  >
                    <AppIcon name="sparkles" size={15} />
                    <span>吃前不知道选啥？餐前帮我选</span>
                    <AppIcon name="chevron-right" size={15} />
                  </button>
                </div>
              }
            />
          </AppCard>
          <EatingWindowCard evaluation={eatingEval} onConfigure={() => setMethodSheetOpen(true)} />
          {freqReport !== null && (
            <FoodFrequencyCard report={freqReport} compact />
          )}
          <SeasonalVegCard
            now={now}
            eatenFoods={eatenFoods}
            needDarkVeg={false}
            isLowCarb={isLowCarb}
            onOpenLibrary={openSeasonalVeg}
            onOpenGlycemic={openGlycemic}
          />
          {report !== null && report.hasContent && (
            <WeekReportSummaryCard report={report} fresh={fresh} onOpen={openWeek} />
          )}
          <AppCard className="meal-school-entry" contentPadding="0">
            <SettingRow
              title="饮食流派"
              subtitle={`当前：${currentSchoolTitle}`}
              icon={
                <img
                  src={DietSchoolFit.imageUrl(app.dietSchoolId ?? 'balanced')}
                  alt=""
                  width={36}
                  height={36}
                  loading="lazy"
                  decoding="async"
                  className="meal-school-entry__thumb"
                />
              }
              iconContainer="transparent"
              onClick={openSchool}
              showChevron
            />
            {eatingMethodId === 'none' && (
              <>
                <AppDivider />
                <SettingRow
                  title="进食节律"
                  subtitle="16+8 / 14+10 / 戒夜宵"
                  icon={<AppIcon name="clock" size={18} />}
                  onClick={() => setMethodSheetOpen(true)}
                  showChevron
                />
              </>
            )}
            {(report === null || !report.hasContent) && (
              <>
                <AppDivider />
                <SettingRow
                  title="近 7 天周报"
                  subtitle="记满几餐自动生成"
                  icon={<AppIcon name="history" size={18} />}
                  onClick={openWeek}
                  showChevron
                />
              </>
            )}
          </AppCard>
        </>
      )}

      {detailMeal !== null && (
        <MealDetailSheet
          key={detailMeal.id}
          meal={detailMeal}
          avoidMemos={app.avoidMemos ?? []}
          onEdit={editMeal}
          onDelete={deleteMeal}
          onUpdateJournal={updateJournal}
          onClose={() => setDetailId(null)}
        />
      )}

      {textOpen && <MealTextDialog onClose={() => setTextOpen(false)} />}

      {preMealOpen && (
        <PreMealDecisionSheet
          now={now}
          gapSummary={meals.length > 0 ? summary.report.summary : ''}
          defaultFamilyNote={app.healthProfile?.familyNote ?? ''}
          onAskAdvisor={(question, img) => {
            if (img && app.attachConsultImage) app.attachConsultImage(img)
            if (app.startConsultWithQuestion) void app.startConsultWithQuestion(question)
            else {
              app.openConsult?.()
              void app.askAi?.(question)
            }
          }}
          onClose={() => setPreMealOpen(false)}
        />
      )}

      {methodSheetOpen && (
        <EatingMethodSheet
          currentId={eatingMethodId}
          currentStartMinutes={eatingStartMinutes}
          currentCutoffMinutes={eatingCutoffMinutes}
          hasRiskGroup={[
            SpecialGroup.PREGNANCY,
            SpecialGroup.LACTATION,
            SpecialGroup.CHILD,
            SpecialGroup.TEEN,
            SpecialGroup.ELDERLY,
          ].some((g) => app.dietGroups.has(g))}
          onSave={(id, startMinutes, cutoffMinutes) =>
            app.setEatingMethod?.(id, { startMinutes, cutoffMinutes })
          }
          onClose={() => setMethodSheetOpen(false)}
        />
      )}
    </div>
  )
}

/**
 * [INPUT]: 依赖 AppContext、Navigation.Screen、HomeCards、HomeSheets、MealRecordMenu 与 homeModel
 * [OUTPUT]: 导出零参数页面组件 HomeScreenView
 * [POS]: 移动优先首页；组合问候、Bento 快捷动作、今日膳食结构、百科入口、顾问入口与最近记录
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useState } from 'react'
import { Screen } from '../../core/app/Navigation'
import { EatingMethod } from '../../core/engine/EatingMethod'
import { SeasonalVegetables } from '../../core/engine/SeasonalVegetables'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  BentoActions,
  DietStructureCard,
  HomeHeader,
  NoAiNotice,
  PreMealActionBar,
  RecentSection,
  WikiTiles,
} from './HomeCards'
import { QuickSearchSheet, UserProfileDialog, WaterCupDialog } from './HomeSheets'
import { MealRecordMenu, ScanPickerSheet, TextRecordDialog } from './MealRecordMenu'
import { PreMealDecisionSheet } from './PreMealDecisionSheet'
import { buildHomeDaySummary, greetingFor } from './homeModel'
import type { HomeApp } from './types'
import './home.css'

function useNow(intervalMs = 60_000): number {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), intervalMs)
    return () => window.clearInterval(timer)
  }, [intervalMs])
  return now
}

type ActiveSheet =
  | 'none'
  | 'menu'
  | 'quick-search'
  | 'text'
  | 'scan-picker'
  | 'cup'
  | 'profile'
  | 'premeal'

export function HomeScreenView() {
  const app = useApp<HomeApp>()
  useAppState(app)
  const now = useNow()
  const [sheet, setSheet] = useState<ActiveSheet>('none')

  const mealsToday = app.mealsToday ?? []
  const eatingSchedule = {
    methodId: app.eatingMethodId ?? 'none',
    startMinutes: app.eatingWindowStartMinutes,
    cutoffMinutes: app.eatingCutoffMinutes,
    dietSchoolId: app.dietSchoolId,
  }
  const eatingPlan = EatingMethod.plan(eatingSchedule, mealsToday, now)
  const greeting = greetingFor(now, app.mealStreakDays ?? 0, eatingPlan, app.userNickname)
  const summary = buildHomeDaySummary(
    mealsToday,
    app.waterToday ?? [],
    app.dietGroups ?? new Set(),
    now,
    eatingSchedule,
  )
  const recent = (app.historyForDisplay ?? []).slice(0, 3)
  const waterCupMl = Math.round(app.waterCupMl)
  const needsAiSetup = app.scanNeedsAiSetup === true
  const closeSheet = () => setSheet('none')

  return (
    <div className="home-page">
      <HomeHeader
        greeting={greeting}
        userNickname={app.userNickname}
        onEditNickname={app.setUserNickname ? () => setSheet('profile') : undefined}
        onQuickSearch={() => setSheet('quick-search')}
      />
      {needsAiSetup && <NoAiNotice onConfigure={() => app.navigate(Screen.AI_SETTINGS)} />}
      <BentoActions
        waterMl={summary.waterMl}
        waterCupMl={waterCupMl}
        onPhoto={() => app.openScan()}
        onMealMenu={() => setSheet('menu')}
        onWater={() => app.addWaterCup()}
      />
      <PreMealActionBar onClick={() => setSheet('premeal')} />
      <div className="home-section-gap">
        <DietStructureCard
          summary={summary}
          dailyTargetKcal={app.dailyNutritionTarget?.kcal ?? null}
          onOpen={() => app.navigate(Screen.MEAL)}
        />
      </div>
      <WikiTiles
        onAdditives={() => app.openAdditiveLibrary()}
        onStandards={() => app.openFoodStandards()}
        onGlycemic={() => app.openGlycemicIndex()}
        onSeasonalVeg={() => app.openSeasonalVegetables()}
        onHerbSafety={() =>
          app.openFoodHerbSafety ? app.openFoodHerbSafety() : app.navigate(Screen.FOOD_HERB_SAFETY)
        }
        seasonalMonth={SeasonalVegetables.currentMonth(now)}
        seasonalCount={SeasonalVegetables.inSeasonForMonth(SeasonalVegetables.currentMonth(now)).length}
      />
      <div className="home-section-gap home-section-gap--wide">
        <RecentSection
          items={recent}
          now={now}
          onOpenAll={() => app.navigate(Screen.HISTORY)}
          onOpen={(item) => app.openHistory(item)}
          onLogMeal={(item) => app.logHistoryAsMeal(item)}
          onDelete={(item) => app.deleteHistory(item)}
        />
      </div>

      {sheet === 'menu' && (
        <MealRecordMenu
          waterCupMl={waterCupMl}
          onPhoto={() => app.openMealScan()}
          onText={() => setSheet('text')}
          onPickScans={() => setSheet('scan-picker')}
          onWater={() => app.addWaterCup()}
          onChangeCup={() => setSheet('cup')}
          onClose={closeSheet}
        />
      )}
      {sheet === 'text' && <TextRecordDialog app={app} onClose={closeSheet} />}
      {sheet === 'scan-picker' && (
        <ScanPickerSheet
          history={app.historyForDisplay ?? []}
          onPick={(item) => app.logHistoryAsMeal(item)}
          onClose={closeSheet}
        />
      )}
      {sheet === 'cup' && (
        <WaterCupDialog
          currentMl={waterCupMl}
          onSelect={(ml) => {
            app.setWaterCupMl(ml)
            closeSheet()
          }}
          onClose={closeSheet}
        />
      )}
      {sheet === 'profile' && (
        <UserProfileDialog
          initialNickname={app.userNickname ?? ''}
          onSave={(nickname, goal, health) => {
            app.setUserNickname?.(nickname)
            if (goal || health) {
              const answers: Record<string, string> = {}
              if (nickname) answers.nickname = nickname
              if (goal) answers.goal = goal
              if (health) answers.health = health
              void app.saveProfileIntro?.(answers)
            }
          }}
          onClose={closeSheet}
        />
      )}
      {sheet === 'premeal' && (
        <PreMealDecisionSheet
          now={now}
          gapSummary={summary.mealCount > 0 ? summary.report.summary : ''}
          defaultFamilyNote={app.healthProfile?.familyNote ?? ''}
          onAskAdvisor={(question, img) => {
            if (img && app.attachConsultImage) app.attachConsultImage(img)
            if (app.startConsultWithQuestion) void app.startConsultWithQuestion(question)
            else {
              app.openConsult()
              void app.askAi?.(question)
            }
          }}
          onClose={closeSheet}
        />
      )}
      {sheet === 'quick-search' && <QuickSearchSheet app={app} onClose={closeSheet} />}
    </div>
  )
}

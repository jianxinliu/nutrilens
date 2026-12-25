/**
 * [INPUT]: 依赖 AppContext 的 AppStore、数据实体类型、DietQuality 的 SpecialGroup 与 Navigation 的 Screen
 * [OUTPUT]: 导出 HomeApp/HistoryApp 局部契约接口，页面只通过它们读写 AppModel
 * [POS]: 首页与记录页对 AppModel 的最小结构要求；不导入 AppModel 实现，避免页面与状态层循环依赖
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import type { AppStore } from '../../ui/app/AppContext'
import type { HistoryEntity, MealEntity, WaterEntity } from '../../core/data/Entities'
import type { HistoryTag } from '../../core/data/SettingsStore'
import type { SpecialGroup } from '../../core/engine/DietQuality'
import type { Screen } from '../../core/app/Navigation'

/** 首页与记录页实际用到的 AppModel 成员；新增字段前先核对 docs/APP_MODEL_CONTRACT.md。 */
export interface HomeApp extends AppStore {
  history: HistoryEntity[]
  historyForDisplay: HistoryEntity[]
  historyTags?: Record<string, HistoryTag>
  mealsToday: MealEntity[]
  waterToday: WaterEntity[]
  waterCupMl: number
  dietGroups: ReadonlySet<SpecialGroup>
  dietSchoolId?: string
  eatingMethodId?: import('../../core/engine/EatingMethod').EatingMethodId
  eatingWindowStartMinutes?: number
  eatingCutoffMinutes?: number
  dailyNutritionTarget: { kcal: number } | null
  mealStreakDays?: number
  userNickname?: string
  healthProfile?: { familyNote?: string }
  mealRecognizing: boolean
  mealTextError: string | null
  scanNeedsAiSetup?: boolean
  imageUrl(path: string): Promise<string | null>
  navigate(screen: Screen): void
  back(): void
  openScan(): void
  openMealScan(): void
  openAdditiveLibrary(name?: string): void
  openFoodStandards(code?: string): void
  openGlycemicIndex(query?: string): void
  openSeasonalVegetables(query?: string): void
  openFoodHerbSafety?(query?: string): void
  openConsult(): void
  openHistory(item: HistoryEntity): void
  recognizeMealText(text: string): void
  addWaterCup(): void
  setWaterCupMl(ml: number): void
  setUserNickname?(name: string): void
  saveProfileIntro?(answers: Record<string, string>): void | Promise<void>
  deleteHistory(item: HistoryEntity): void
  clearHistory(): void
  logHistoryAsMeal(item: HistoryEntity): void
  askAboutSession(items: HistoryEntity[]): void
  getHistoryTag?(item: HistoryEntity): HistoryTag | null
  setHistoryTag?(item: HistoryEntity, tag: HistoryTag | null): void
  askAi?(question: string): void | Promise<void>
  startConsultWithQuestion?(question: string): void | Promise<void>
  attachConsultImage?(dataUrl: string): void
}

/** 记录页用到的成员是 HomeApp 的子集，别名保留给调用方与后续独立演进。 */
export type HistoryApp = Pick<
  HomeApp,
  | 'subscribe'
  | 'getStateVersion'
  | 'historyForDisplay'
  | 'historyTags'
  | 'imageUrl'
  | 'back'
  | 'openScan'
  | 'openConsult'
  | 'openHistory'
  | 'deleteHistory'
  | 'clearHistory'
  | 'logHistoryAsMeal'
  | 'askAboutSession'
  | 'getHistoryTag'
  | 'setHistoryTag'
  | 'askAi'
>

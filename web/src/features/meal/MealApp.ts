/* [INPUT]: 依赖 ui/app/AppContext 的 AppStore 与 core 的 Navigation/data/engine/logic 类型；不导入 AppModel 类 */
/* [OUTPUT]: 导出局部 AppModel 接口 MealApp（饮食四个页面共用的状态与动作）与 DietSchoolSampleState 形状 */
/* [POS]: features/meal 的类型契约层，把四个饮食页面用到的 AppModel 成员收敛为一个结构化接口 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md */
import type { AppStore } from '../../ui/app/AppContext'
import type {
  MealDraft,
  MealFoodEntry,
  MealJournalMeta,
  Screen,
} from '../../core/app/Navigation'
import type { MealEntity, MemoryEntity, WaterEntity } from '../../core/data/Entities'
import type { StoredReview } from '../../core/data/MealReviewStore'
import type { DietWeekReport } from '../../core/engine/DietWeek'
import type { DietSchoolDayReport } from '../../core/engine/DietSchoolFit'
import type { EatingMethodId } from '../../core/engine/EatingMethod'
import type { FoodFrequencyReport } from '../../core/engine/FoodFrequencyGuard'
import type {
  BodyMetricTrendSummary,
  UserHealthProfile,
  WeeklyMicroExperiment,
} from '../../core/engine/HealthProfile'
import type { AdvisorKnowledgeEntry } from '../../core/engine/AdvisorKnowledge'
import type { DailyNutritionTarget } from '../../core/engine/MealLog'
import type { PersonalPattern } from '../../core/engine/MealCompanion'
import type { SpecialGroup } from '../../core/engine/DietQuality'
import type { DayDetail } from '../../core/logic/MealWeekStats'
import type { MealCombo } from '../../core/logic/MealCombos'
import type { FrequentFood } from '../../core/logic/MealFrequentFoods'

/** 一日样例状态（对齐 Android `DietSchoolSampleState`）。 */
export interface DietSchoolSampleState {
  loading: boolean
  text: string | null
  error: string | null
  /** 这份样例对应哪个流派；切换流派时旧样例仍留在内存里，界面按 schoolId 过滤展示。 */
  schoolId: string | null
}

/** `askAboutDayDiet` 的三个入口：怎么补 / 配一餐 / 看趋势（对齐 Android MainViewModel）。 */
export type DayDietKind = 'improve' | 'plan' | 'trend'

/**
 * 饮食四个页面读取的 AppModel 子集。
 *
 * `refreshDayReviewIfVisible` / `retryDayReview` 不在 `docs/APP_MODEL_CONTRACT.md` 的成员表里，
 * 这里按可选方法声明：AppModel 若没有提供，页面退化为只读展示当前点评状态，不做无响应的按钮。
 */
export interface MealApp extends AppStore {
  // —— 状态 ——
  ui: { screen: Screen; processing: boolean; error: string | null }
  mealDraft: MealDraft | null
  mealsToday: MealEntity[]
  waterToday: WaterEntity[]
  waterCupMl?: number
  dayReview: StoredReview | null
  dayReviewLoading: boolean
  dayReviewError: string | null
  mealWeekDays: DayDetail[]
  dietWeekReport: DietWeekReport
  foodFrequencyReport?: FoodFrequencyReport
  bodyMetricSummaries?: BodyMetricTrendSummary[]
  healthProfile?: UserHealthProfile
  weeklyExperiment?: WeeklyMicroExperiment
  experimentDoneDays?: string[]
  memories?: MemoryEntity[]
  personalPatterns: PersonalPattern[]
  mealStreakDays: number
  weekReportIsFresh: boolean
  mealCombos: MealCombo[]
  frequentFoods: FrequentFood[]
  dietSchoolFit: DietSchoolDayReport | null
  dietSchools: AdvisorKnowledgeEntry[]
  dietSchoolId: string
  dietSchoolFocusId: string | null
  dietSchoolSample: DietSchoolSampleState | null
  eatingMethodId?: EatingMethodId
  eatingWindowStartHour?: number
  eatingWindowStartMinutes?: number
  eatingCutoffMinutes?: number
  lastMealBeforeTodayAt?: number | null
  dailyNutritionTarget: DailyNutritionTarget | null
  dietGroups: ReadonlySet<SpecialGroup>
  avoidMemos: readonly string[]
  mealRecognizing: boolean
  mealTextError: string | null

  // —— 图片与导航 ——
  imageUrl(path: string): Promise<string | null>
  navigate(screen: Screen): void
  back(): void
  openMealScan(): void
  openScan(): void
  openBodyMetrics?(): void
  openSeasonalVegetables?(query?: string | null): void
  openGlycemicIndex?(query?: string | null): void
  openFoodHerbSafety?(query?: string | null): void
  addWaterCup?(): void
  toggleWeeklyExperimentToday?(): void
  startConsultWithQuestion?(question: string): void | Promise<void>
  attachConsultImage?(dataUrl: string): void
  openConsult?(): void
  askAi?(question: string): void | Promise<void>
  setEatingMethod?(
    id: EatingMethodId,
    startOrOptions?: number | { startMinutes?: number; cutoffMinutes?: number },
    cutoffMinutes?: number,
  ): void

  // —— 餐食草稿动作 ——
  saveMeal(): void | Promise<void>
  editMeal(meal: MealEntity): void
  deleteMeal(meal: MealEntity): void | Promise<void>
  setMealType(type: string): void
  setMealFoodName(index: number, name: string): void
  setMealFoodCategory(index: number, category: string): void
  setMealFoodGrams(index: number, grams: number): void
  removeMealFood(index: number): void
  addMealFood(name: string, category: string): void
  setMealTimeMillis(ms: number): void
  setMealDateDaysAgo(days: number): void
  setMealJournalContext(value: string): void
  setMealJournalSatiety(value: string): void
  setMealJournalNote(note: string): void
  toggleMealJournalFeeling(value: string): void
  applyMealCombo(combo: MealCombo): void
  updateMealJournal(meal: MealEntity, journal: MealJournalMeta): void | Promise<void>
  recognizeMealText(text: string): void | Promise<void>

  // —— 点评 / 周报 / 流派 ——
  askAboutDayDiet(kind: DayDietKind): void
  deleteWater(water: WaterEntity): void | Promise<void>
  setDietSchoolId(id: string): void
  generateDietSchoolSample(schoolId?: string): void | Promise<void>
  clearDietSchoolSample(): void
  markWeekReportSeen(): void
  maybeRefreshWeekReportBadge?(): void | Promise<void>
  refreshDayReviewIfVisible?(): void | Promise<void>
  retryDayReview?(): void | Promise<void>
  maybeRefreshDayReview?(): void | Promise<void>
  openDietSchool?(id?: string): void
  focusDietSchool?(id: string): void
}

/** 草稿里的一条食物，供仅需要食物列表的组件使用。 */
export type MealDraftFood = MealFoodEntry

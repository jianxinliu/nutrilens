/* [INPUT]: 依赖 data 层 AppDatabase/SettingsStore/MemoryRepository/AiSettings/实体类型，engine 的膳食评估与目标推导、logic 聚合、ai 的 AiChatState/AiClient/AgentTools；动作模块通过接口合并挂到 AppModel.prototype
 * [OUTPUT]: 导出 AppModel 类（构造、static open、initialize/handleAppResume/dispose、subscribe/getStateVersion/imageUrl、状态字段与 refreshDerived/commit/showMessage）及接口合并声明
 * [POS]: src/core/app 的中枢状态容器，页面层的唯一数据/动作入口；不依赖 ui 层
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import { AiChatState } from '../ai/AiChatState'
import { AiClient } from '../ai/AiClient'
import type { AiCallRecord } from '../ai/AiModels'
import { AgentTools } from '../ai/AgentTools'
import type { ProductInfo } from '../ai/ProductInfo'
import type { ProductRecord } from '../ai/ProductRecord'
import { AppDatabase } from '../data/AppDatabase'
import type { AiSettings } from '../data/AiSettings'
import type { AiUsageEntity, BodyMetricEntity, ConsultSessionEntity, HistoryEntity, MealEntity, MemoryEntity, WaterEntity } from '../data/Entities'
import { ImagePaths } from '../data/ImagePaths'
import { MemoryRepository } from '../data/MemoryRepository'
import { SettingsStore, type HistoryTag } from '../data/SettingsStore'
import type { AnalysisResult } from '../engine/Models'
import type { AdvisorKnowledgeEntry } from '../engine/AdvisorKnowledge'
import { DietGroupRules } from '../engine/DietQuality'
import type { SpecialGroup } from '../engine/DietQuality'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import type { DietSchoolDayReport } from '../engine/DietSchoolFit'
import { EatingMethod, type EatingMethodId, type EatingScheduleInput } from '../engine/EatingMethod'
import type { DietWeekReport } from '../engine/DietWeek'
import { FoodFrequencyGuard, type FoodFrequencyReport } from '../engine/FoodFrequencyGuard'
import {
  HealthProfile,
  type BodyMetricTrendSummary,
  type UserHealthProfile,
  type WeeklyMicroExperiment,
} from '../engine/HealthProfile'
import type { IngredientAnalysis } from '../engine/IngredientParser'
import type { DailyNutritionTarget } from '../engine/MealLog'
import type { PersonalPattern } from '../engine/MealCompanion'
import { MemoryCategory } from '../engine/Memory'
import { appMessage } from '../logic/AppMessage'
import type { AppMessage, AppMessageTone } from '../logic/AppMessage'
import { ConsultStarters } from '../logic/ConsultStarters'
import { MealCombos } from '../logic/MealCombos'
import type { MealCombo } from '../logic/MealCombos'
import { toDietMeal } from '../logic/MealDayStats'
import { MealFrequentFoods } from '../logic/MealFrequentFoods'
import type { FrequentFood } from '../logic/MealFrequentFoods'
import { MealWeekStats } from '../logic/MealWeekStats'
import type { DayDetail } from '../logic/MealWeekStats'
import { DAY_MS, WEEK_REPORT_INTERVAL_MS } from './AppModelConstants'
import type { AiDeps, AppModelDeps, DietSchoolSampleState, MemoryAlert, ModelListState, OpenAppModelOptions, SkippedAsk, StoredReview, ToolConfirm, UsageListener } from './AppModelTypes'
import { defaultAiDeps, usageFromCallRecord } from './AppModelTypes'
import { AiTopic, initialUiState, ScreenBackStack } from './Navigation'
import type { MealDraft, UiState } from './Navigation'
import { navActions } from './AppModelNavigation'
import type { NavActions } from './AppModelNavigation'
import { settingsActions } from './AppModelSettings'
import type { SettingsActions } from './AppModelSettings'
import { mealActions } from './AppModelMeal'
import type { MealActions } from './AppModelMeal'
import { reviewActions } from './AppModelReview'
import type { ReviewActions } from './AppModelReview'
import { scanningActions } from './AppModelScanning'
import type { ScanningActions } from './AppModelScanning'
import { historyActions } from './AppModelHistory'
import type { HistoryActions } from './AppModelHistory'
import { aiActions } from './AppModelAI'
import type { AiActions } from './AppModelAI'
import { consultRuntimeActions } from './AppModelConsult'
import { memoryActions } from './AppModelMemory'
import type { MemoryActions } from './AppModelMemory'
import { backupActions } from './AppModelBackup'
import type { BackupActions } from './AppModelBackup'
import { healthActions } from './AppModelHealth'
import type { HealthActions } from './AppModelHealth'
import { SessionStatus } from '../ai/SessionStatus'
import { SessionCostGuard } from '../ai/SessionCostGuard'
import { ProductInfo as makeProductInfo } from '../ai/ProductInfo'

export function localDayKey(ms: number): string {
  const d = new Date(ms)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

export function localDayBounds(now: number): { start: number; end: number } {
  const d = new Date(now)
  const start = new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
  return { start, end: start + DAY_MS }
}

export function errorMessage(err: unknown): string {
  if (err instanceof Error && err.message.trim() !== '') return err.message
  return '未知错误'
}

export function isCancel(err: unknown): boolean {
  return err instanceof Error && (err.name === 'AbortError' || err.name === 'AiAbortError')
}

/** 某次 AI 调用的用途对应的会话主题；非咨询用途返回 null。 */
export function topicOfPurpose(purpose: string): AiTopic | null {
  if (purpose === 'consult_nutrition') return AiTopic.NUTRITION
  if (purpose === 'consult_ingredients') return AiTopic.INGREDIENTS
  if (purpose === 'consult_general') return AiTopic.GENERAL
  return null
}

/** 应用状态中枢；所有可变状态都在实例上，动作方法由各模块混入原型。 */
export class AppModel {
  readonly database: AppDatabase
  readonly settings: SettingsStore
  readonly memoryRepository: MemoryRepository
  readonly aiDeps: AiDeps
  readonly agentTools: AgentTools
  screenStack = new ScreenBackStack()
  /** open 时是否播入示例记录；测试可关。 */
  seedExamples = true

  private version = 0
  private listeners = new Set<() => void>()
  disposedFlag = false
  initializedFlag = false
  messageSeq = 0

  ui: UiState = initialUiState()
  appMessage: AppMessage | null = null

  aiSettings: AiSettings
  themeMode = 'system'
  fontSize = 'default'
  visualStyle = 'bento'
  syncLauncherIcon = true
  waterCupMl = 250
  dietSchoolId = 'mediterranean'
  dietSchools: AdvisorKnowledgeEntry[] = []
  memoryEnabled = false
  memoryConsentAsked = false
  showProfileIntro = false
  memoryTidySummary = ''
  lastBackupAt = 0
  cloudSyncToken = ''
  cloudSyncAuto = false
  cloudSyncIncludeKey = true
  cloudLastSyncAt = 0
  cloudSyncing = false
  cloudSyncProgress = ''
  cloudSyncError: string | null = null
  userNickname = ''
  healthProfile: UserHealthProfile = HealthProfile.empty()

  history: HistoryEntity[] = []
  historyForDisplay: HistoryEntity[] = []
  memories: MemoryEntity[] = []
  consultSessions: ConsultSessionEntity[] = []
  aiUsage: AiUsageEntity[] = []
  bodyMetrics: BodyMetricEntity[] = []
  bodyMetricSummaries: BodyMetricTrendSummary[] = []
  mealsToday: MealEntity[] = []
  waterToday: WaterEntity[] = []
  mealsLast14Days: MealEntity[] = []
  waterLast14Days: WaterEntity[] = []
  frequentFoods: FrequentFood[] = []
  mealCombos: MealCombo[] = []
  mealWeekDays: DayDetail[] = []
  mealCompanionDays: DayDetail[] = []
  dietWeekReport: DietWeekReport
  foodFrequencyReport: FoodFrequencyReport = FoodFrequencyGuard.analyze([])
  weeklyExperiment: WeeklyMicroExperiment
  experimentDoneDays: string[] = []
  personalPatterns: PersonalPattern[] = []
  mealStreakDays = 0
  weekReportIsFresh = false
  dietGroups: ReadonlySet<SpecialGroup> = new Set<SpecialGroup>()
  avoidMemos: string[] = []
  dailyNutritionTarget: DailyNutritionTarget | null = null
  eatingMethodId: EatingMethodId = 'none'
  eatingWindowStartHour = 11
  eatingWindowStartMinutes = 11 * 60
  eatingCutoffMinutes = 20 * 60
  lastMealBeforeTodayAt: number | null = null
  historyTags: Record<string, HistoryTag> = {}
  dietSchoolFit: DietSchoolDayReport
  dietSchoolFocusId: string | null = null
  dietSchoolSample: DietSchoolSampleState

  result: AnalysisResult | null = null
  resultImage: string | null = null
  resultTitle: string | null = null
  resultSource: string | null = null
  ingredientResult: IngredientAnalysis | null = null
  ingredientImage: string | null = null
  ingredientTitle: string | null = null
  ingredientSource: string | null = null
  ingredientRawText = ''
  ingredientProductName: string | null = null
  currentRawText = ''
  currentProductName: string | null = null
  productInfo: ProductInfo = makeProductInfo()
  productNutrition: AnalysisResult | null = null
  productIngredients: IngredientAnalysis | null = null
  productImage: string | null = null
  productReview: string | null = null
  productReviewLoading = false
  productReviewError: string | null = null
  productSourceLabel = ''
  currentProductRecord: ProductRecord | null = null
  currentProductHistoryId: number | null = null

  mealDraft: MealDraft | null = null
  mealRecognizing = false
  mealTextError: string | null = null
  dayReview: StoredReview | null = null
  dayReviewLoading = false
  dayReviewError: string | null = null

  aiTopic: AiTopic = AiTopic.NUTRITION
  currentConsultId: number | null = null
  consultImage: string | null = null
  modelList: ModelListState = { key: '', models: [], loading: false, error: null }
  consultStarters: string[] = [...ConsultStarters.DEFAULT]
  toolConfirm: ToolConfirm | null = null
  aiChats: Record<AiTopic, AiChatState>
  aiJobs = new Map<AiTopic, AbortController>()
  aiGenerations: Record<AiTopic, number> = { [AiTopic.NUTRITION]: 0, [AiTopic.INGREDIENTS]: 0, [AiTopic.GENERAL]: 0 }
  consultEpoch = 0
  persistChain: Promise<void> = Promise.resolve()
  productReviewJob: AbortController | null = null
  aiLastError = ''
  aiLastMs = 0
  barcodeLookupInFlight: string | null = null
  mealSaving = false
  resultOrigin: import('../logic/TrustOrigin').TrustOrigin | null = null
  ingredientOrigin: import('../logic/TrustOrigin').TrustOrigin | null = null
  consultSessionId: number | null = null
  productReviewToken = 0
  processingJob: AbortController | null = null
  skippedAsks = new Map<AiTopic, SkippedAsk[]>()
  pendingReplays = new Map<AiTopic, import('../ai/AiModels').AiMessage[]>()
  sessionStatus = new Map<AiTopic, SessionStatus>()
  sessionCost = new Map<AiTopic, SessionCostGuard>()
  toolConfirmPending: { resolve: (ok: boolean) => void; timer: ReturnType<typeof setTimeout> | null } | null = null

  additiveQuery: string | null = null
  standardCode: string | null = null
  glycemicQuery: string | null = null
  seasonalVegQuery: string | null = null
  herbSafetyQuery: string | null = null
  standardLookupLoading = false
  standardLookupHint: string | null = null
  standardExtrasVersion = 0
  glycemicLookupLoading = false
  glycemicLookupHint: string | null = null
  glycemicExtrasVersion = 0
  standardLookupJob: AbortController | null = null
  glycemicLookupJob: AbortController | null = null
  lastStandardLookupQuery = ''
  lastGlycemicLookupQuery = ''

  pendingMemories: import('./Navigation').PendingMemory[] = []
  memoryAlerts: MemoryAlert[] = []
  memoryAlertContext: import('./AppModelMemory').MemoryAlertContext = { analysis: null, ingredientText: null, foodName: null }
  memoryBacklog: import('./Navigation').PendingMemory[] = []
  memorySeq = 0
  memoryTimers = new Map<string, ReturnType<typeof setInterval>>()
  tidyRunning = false
  dayReviewJob: AbortController | null = null
  dayReviewRequestId = 0
  dayReviewRefreshPending = false
  startersJob: AbortController | null = null
  startersTimer: ReturnType<typeof setTimeout> | null = null
  startersFingerprint = ''
  startersVariant = 0
  dietSchoolSampleJob: AbortController | null = null
  modelJob: AbortController | null = null
  modelCache = new Map<string, string[]>()
  modelListLastKey = ''
  sampleSeedFallback = false
  prevUsageListener: ((record: AiCallRecord) => void) | null = null
  prevFailedSpendListener: ((record: AiCallRecord) => void) | null = null
  usageListener: UsageListener
  failedSpendListener: UsageListener

  constructor(deps: AppModelDeps) {
    this.database = deps.database
    this.settings = deps.settings
    this.memoryRepository = deps.memoryRepository
    this.aiDeps = defaultAiDeps(deps.aiDeps ?? {})
    this.aiSettings = this.readAiSettings()
    this.dietSchools = DietSchoolFit.schools()
    this.aiChats = {
      [AiTopic.NUTRITION]: AiChatState(),
      [AiTopic.INGREDIENTS]: AiChatState(),
      [AiTopic.GENERAL]: AiChatState(),
    }
    this.dietWeekReport = MealWeekStats.weekReport([])
    this.weeklyExperiment = HealthProfile.suggestWeeklyMicroExperiment({
      weekReport: this.dietWeekReport,
      frequencyReport: this.foodFrequencyReport,
      patterns: [],
      profile: this.healthProfile,
    })
    this.dietSchoolFit = this.computeDietSchoolFit('mediterranean')
    this.dietSchoolSample = { loading: false, text: '', error: null, schoolId: 'mediterranean' }
    for (const topic of [AiTopic.NUTRITION, AiTopic.INGREDIENTS, AiTopic.GENERAL]) {
      this.sessionStatus.set(topic, new SessionStatus())
      this.sessionCost.set(topic, new SessionCostGuard())
    }
    this.agentTools = new AgentTools({
      historyDao: this.database.history,
      memoryRepo: this.memoryRepository,
      onMemoryCandidate: (category, content) => this.offerMemory(category, content),
      consultDao: this.database.consultSession,
      customStandardDao: this.database.customStandard,
      mealDao: this.database.meal,
      waterDao: this.database.water,
      bodyMetricDao: this.database.bodyMetric,
      getFoodFrequencyReport: () => this.foodFrequencyReport,
      getEatingSchedule: () => this.eatingSchedule(),
      onConfirmWrite: (title, detail) => this.awaitToolConfirm(title, detail),
    })
    this.usageListener = (record) => this.onAiUsage(record)
    this.failedSpendListener = (record) => this.onFailedConverseSpend(record)
    this.applySettingsFromStore()
  }

  static async open(options: OpenAppModelOptions = {}): Promise<AppModel> {
    const db = options.database ?? (await AppDatabase.open({ databaseName: options.databaseName }))
    const settings = options.settings ?? new SettingsStore()
    const memoryRepository = new MemoryRepository(db.memory)
    const aiDeps = { ...(options.aiDeps ?? {}) }
    if (options.now) aiDeps.now = options.now
    const model = new AppModel({ database: db, settings, memoryRepository, aiDeps })
    if (options.seedExamples !== undefined) model.seedExamples = options.seedExamples
    await model.initialize()
    return model
  }

  /** 启动：挂用量监听、读设置、恢复本地标准/GI 补查条目、播示例、去重并刷新今日缓存。 */
  async initialize(): Promise<void> {
    if (this.initializedFlag) return
    this.prevUsageListener = AiClient.usageListener
    this.prevFailedSpendListener = AiClient.failedConverseSpendListener
    AiClient.usageListener = this.usageListener
    AiClient.failedConverseSpendListener = this.failedSpendListener
    this.database.setPersistErrorListener(() => {
      if (this.disposedFlag) return
      this.showMessage('本地保存失败，请检查设备存储空间并及时导出备份', 'ERROR', 6000)
    })
    this.database.setExternalSyncListener(() => {
      if (this.disposedFlag) return
      this.restoreCustomExtras()
      this.refreshDerived()
      this.emit()
    })
    this.applySettingsFromStore()
    this.restoreCustomExtras()
    if (this.seedExamples) await this.seedSampleRecordsIfNeeded()
    this.markLegacySamples()
    await this.maybePurgeDuplicateRecords()
    this.refreshDerived()
    this.initializedFlag = true
    this.emit()
  }

  /** 前台恢复：整理记忆、备份提醒、周报角标与当天点评。 */
  handleAppResume(): void {
    void this.maybeTidyMemories()
    this.maybePromptBackup()
    this.maybeRefreshWeekReportBadge()
    this.refreshDayReviewIfVisible()
  }

  async dispose(): Promise<void> {
    if (this.disposedFlag) return
    this.disposedFlag = true
    for (const ctrl of this.aiJobs.values()) ctrl.abort()
    this.aiJobs.clear()
    this.productReviewJob?.abort()
    this.productReviewJob = null
    this.dayReviewJob?.abort()
    this.dayReviewJob = null
    this.startersJob?.abort()
    this.startersJob = null
    this.dietSchoolSampleJob?.abort()
    this.dietSchoolSampleJob = null
    this.modelJob?.abort()
    this.modelJob = null
    this.standardLookupJob?.abort()
    this.standardLookupJob = null
    this.glycemicLookupJob?.abort()
    this.glycemicLookupJob = null
    this.processingJob?.abort()
    this.processingJob = null
    if (this.startersTimer !== null) clearTimeout(this.startersTimer)
    this.startersTimer = null
    for (const timer of this.memoryTimers.values()) clearInterval(timer)
    this.memoryTimers.clear()
    if (this.toolConfirmPending?.timer) clearTimeout(this.toolConfirmPending.timer)
    const pending = this.toolConfirmPending
    this.toolConfirmPending = null
    this.toolConfirm = null
    pending?.resolve(false)
    if (AiClient.usageListener === this.usageListener) AiClient.usageListener = this.prevUsageListener
    if (AiClient.failedConverseSpendListener === this.failedSpendListener) {
      AiClient.failedConverseSpendListener = this.prevFailedSpendListener
    }
    this.listeners.clear()
    this.database.setPersistErrorListener(null)
    this.database.setExternalSyncListener(null)
    try {
      await this.database.close()
    } catch (err) {
      console.warn(`关闭本地存储失败：${errorMessage(err)}`)
    }
  }

  subscribe(listener: () => void): () => void {
    this.listeners.add(listener)
    return () => {
      this.listeners.delete(listener)
    }
  }

  getStateVersion(): number {
    return this.version
  }

  /** 用户在全屏处理中遮罩点击「取消」：中止当前识别并立刻关闭遮罩。 */
  cancelProcessing(): void {
    this.processingJob?.abort()
    this.processingJob = null
    if (!this.ui.processing) return
    this.ui = { ...this.ui, processing: false, statusText: '' }
    this.emit()
  }

  /** 版本递增并同步通知监听者；各动作在一批写入完成后调用。 */
  emit(): void {
    this.version += 1
    for (const listener of [...this.listeners]) {
      try {
        listener()
      } catch {
        // 单个监听者异常不阻断其它订阅者。
      }
    }
  }

  now(): number {
    return this.aiDeps.now()
  }

  get scanNeedsAiSetup(): boolean {
    return !this.aiSettings.canRecognize
  }

  get ai(): AiChatState {
    return this.aiChats[this.aiTopic]
  }

  chatOf(topic: AiTopic): AiChatState {
    return this.aiChats[topic]
  }

  setChatState(topic: AiTopic, next: AiChatState): void {
    this.aiChats = { ...this.aiChats, [topic]: next }
  }

  showMessage(
    text: string,
    tone: AppMessageTone = 'INFO' as AppMessageTone,
    durationMs = 3500,
    actionLabel: string | null = null,
    onAction: (() => void) | null = null,
  ): void {
    this.messageSeq += 1
    this.appMessage = appMessage(this.messageSeq, text, { tone, durationMs, actionLabel, onAction })
    this.emit()
  }

  dismissMessage(): void {
    if (this.appMessage === null) return
    this.appMessage = null
    this.emit()
  }

  /** 写入守卫：失败时按 Android 的 message 文案提示，返回是否成功。 */
  async writeOrNotify(failureText: string, write: () => void | Promise<void>): Promise<boolean> {
    try {
      await write()
      return true
    } catch (err) {
      if (isCancel(err)) throw err
      this.showMessage(failureText, 'ERROR' as AppMessageTone)
      return false
    }
  }

  readAiSettings(): AiSettings {
    try {
      return this.settings.aiSettings()
    } catch {
      return this.aiSettings
    }
  }

  safeSetting<T>(read: () => T, fallback: T): T {
    try {
      return read()
    } catch {
      return fallback
    }
  }

  applySettingsFromStore(): void {
    this.aiSettings = this.readAiSettings()
    this.themeMode = this.safeSetting(() => this.settings.themeMode(), 'system')
    this.fontSize = this.safeSetting(() => this.settings.fontSize(), 'default')
    this.visualStyle = this.safeSetting(() => this.settings.visualStyle(), 'bento')
    this.syncLauncherIcon = this.safeSetting(() => this.settings.syncLauncherIcon(), true)
    this.waterCupMl = this.safeSetting(() => this.settings.waterCupMl(), 250)
    this.dietSchoolId = DietSchoolFit.resolveId(this.safeSetting(() => this.settings.dietSchoolId(), 'mediterranean'))
    this.eatingMethodId = EatingMethod.resolveId(this.safeSetting(() => this.settings.eatingMethodId(), 'none'))
    const spec = EatingMethod.spec(this.eatingMethodId)
    this.eatingWindowStartMinutes = EatingMethod.clampStartMinutes(
      this.safeSetting(() => this.settings.eatingWindowStartMinutes(), spec.defaultStartHour * 60),
      spec.defaultStartHour * 60,
    )
    this.eatingWindowStartHour = Math.floor(this.eatingWindowStartMinutes / 60)
    this.eatingCutoffMinutes = EatingMethod.clampCutoffMinutes(
      this.safeSetting(() => this.settings.eatingCutoffMinutes(), (spec.cutoffHour ?? 20) * 60),
      (spec.cutoffHour ?? 20) * 60,
    )
    this.historyTags = this.safeSetting(() => this.settings.historyTags(), {})
    this.memoryEnabled = this.safeSetting(() => this.settings.memoryEnabled(), false)
    this.memoryConsentAsked = this.safeSetting(() => this.settings.memoryConsentAsked(), false)
    this.memoryTidySummary = this.safeSetting(() => this.settings.memoryTidySummary(), '')
    this.lastBackupAt = this.safeSetting(() => this.settings.lastBackupAt(), 0)
    this.cloudSyncToken = this.safeSetting(() => this.settings.cloudSyncToken(), '')
    this.cloudSyncAuto = this.safeSetting(() => this.settings.cloudSyncAuto(), false)
    this.cloudSyncIncludeKey = this.safeSetting(() => this.settings.cloudSyncIncludeKey(), true)
    this.cloudLastSyncAt = this.safeSetting(() => this.settings.cloudLastSyncAt(), 0)
    this.userNickname = this.safeSetting(() => this.settings.userNickname(), '')
    this.healthProfile = HealthProfile.decode(this.safeSetting(() => this.settings.healthProfileJson(), ''))
    this.dietSchoolSample = { ...this.dietSchoolSample, schoolId: this.dietSchoolId }
  }

  /** 当前生效的进食节律配置（供引擎、工具、AI 提示词与页面统一读取）。 */
  eatingSchedule(): EatingScheduleInput {
    return {
      methodId: this.eatingMethodId,
      startMinutes: this.eatingWindowStartMinutes,
      cutoffMinutes: this.eatingCutoffMinutes,
      dietSchoolId: this.dietSchoolId,
    }
  }

  /** 重新读库并刷新所有派生缓存（不通知，调用方决定何时 emit）。 */
  refreshDerived(): void {
    const now = this.now()
    const { start, end } = localDayBounds(now)
    this.history = this.database.history.observeAll()
    const real = this.history.filter((it) => !it.isSample)
    this.historyForDisplay = real.length > 0 ? real : this.history
    this.mealsToday = this.database.meal.observeBetween(start, end)
    this.waterToday = this.database.water.observeBetween(start, end)
    const allMeals = this.database.meal.all()
    this.mealsLast14Days = allMeals.filter((it) => it.eatenAt >= start - 13 * DAY_MS)
    let latestBeforeToday: number | null = null
    for (const it of allMeals) {
      if (it.eatenAt < start && (latestBeforeToday === null || it.eatenAt > latestBeforeToday)) {
        latestBeforeToday = it.eatenAt
      }
    }
    this.lastMealBeforeTodayAt = latestBeforeToday
    this.waterLast14Days = this.database.water.all().filter((it) => it.at >= start - 13 * DAY_MS)
    this.memories = this.memoryRepository.memories()
    this.consultSessions = [...this.database.consultSession.all()].sort(
      (a, b) => Number(Boolean(b.pinned)) - Number(Boolean(a.pinned)) || b.updatedAt - a.updatedAt || b.id - a.id,
    )
    this.aiUsage = this.database.aiUsage.observeAll()
    this.bodyMetrics = this.database.bodyMetric.observeAll()
    this.bodyMetricSummaries = HealthProfile.summarizeBodyMetrics(this.bodyMetrics)
    const entries = this.memories.map((it) => ({
      id: it.id, category: it.category, content: it.content,
      firstSeenAt: it.firstSeenAt, lastSeenAt: it.lastSeenAt, mentions: it.mentions,
    }))
    this.dietGroups = DietGroupRules.detect(entries)
    this.avoidMemos = this.memories
      .filter((m) => m.category === MemoryCategory.ALLERGY || m.category === MemoryCategory.DIET)
      .map((m) => m.content)
    const profileFallbackText = this.memories
      .filter(
        (m) =>
          m.category === MemoryCategory.PROFILE ||
          m.category === MemoryCategory.GOAL ||
          m.category === MemoryCategory.DIET ||
          m.category === MemoryCategory.HEALTH,
      )
      .map((m) => m.content)
      .join('；')
    this.dailyNutritionTarget = HealthProfile.computeDailyTarget(
      this.healthProfile,
      this.bodyMetrics,
      profileFallbackText,
    )
    const schedule = this.eatingSchedule()
    this.mealWeekDays = MealWeekStats.byDay(this.mealsLast14Days, now, this.dietGroups, 7, this.waterLast14Days, schedule)
    this.mealCompanionDays = MealWeekStats.byDay(this.mealsLast14Days, now, this.dietGroups, 14, this.waterLast14Days, schedule)
    this.dietWeekReport = MealWeekStats.weekReport(this.mealWeekDays)
    this.personalPatterns = MealWeekStats.personalPatterns(
      this.mealCompanionDays, this.dailyNutritionTarget, localDayKey(now), now, schedule,
    )
    const freqSamples = this.mealCompanionDays.flatMap((day) =>
      day.meals.map((meal) => ({
        dateKey: day.dateKey,
        foods: toDietMeal(meal).foods,
      })),
    )
    this.foodFrequencyReport = FoodFrequencyGuard.analyze(freqSamples, {
      todayDateKey: localDayKey(now),
      nowMillis: now,
    })
    this.weeklyExperiment = HealthProfile.suggestWeeklyMicroExperiment({
      weekReport: this.dietWeekReport,
      frequencyReport: this.foodFrequencyReport,
      patterns: this.personalPatterns,
      profile: this.healthProfile,
      nowMillis: now,
    })
    const savedExp = HealthProfile.decodeExperimentProgress(
      this.safeSetting(() => this.settings.weeklyExperimentJson(), ''),
    )
    this.experimentDoneDays =
      savedExp && savedExp.experimentId === this.weeklyExperiment.id
        ? HealthProfile.recentExperimentDays(savedExp.doneDateKeys, localDayKey(now))
        : []
    this.mealStreakDays = MealWeekStats.streakDays(this.mealCompanionDays)
    this.mealCombos = MealCombos.find(allMeals)
    this.frequentFoods = MealFrequentFoods.top(allMeals.map((it) => it.itemsJson))
    this.dietSchoolId = DietSchoolFit.resolveId(this.safeSetting(() => this.settings.dietSchoolId(), this.dietSchoolId))
    this.dietSchools = DietSchoolFit.schools()
    this.dietSchoolFit = this.computeDietSchoolFit(this.dietSchoolId)
    const lastWeekShown = this.safeSetting(() => this.settings.lastWeekReportShownAt(), 0)
    this.weekReportIsFresh = this.dietWeekReport.hasContent
      && (lastWeekShown === 0 || now - lastWeekShown >= WEEK_REPORT_INTERVAL_MS)
    this.showProfileIntro = this.memoryEnabled
      && !this.safeSetting(() => this.settings.profileIntroDone(), false)
      && !this.memories.some((m) => m.category === MemoryCategory.PROFILE)
  }

  computeDietSchoolFit(schoolId: string): DietSchoolDayReport {
    let dietMeals: ReturnType<typeof toDietMeal>[] = []
    try {
      dietMeals = this.mealsToday.map((m) => toDietMeal(m))
    } catch {
      dietMeals = []
    }
    const waterMl = this.waterToday.reduce((sum, it) => sum + (Number.isFinite(it.ml) ? it.ml : 0), 0)
    return DietSchoolFit.analyzeDay(schoolId, dietMeals, waterMl)
  }

  /** 派生刷新后递增版本并通知。 */
  commit(): void {
    this.refreshDerived()
    this.emit()
  }

  async imageUrl(path: string | null | undefined): Promise<string | null> {
    if (!path) return null
    try {
      return await this.database.images.getDisplayUrl(path)
    } catch {
      return null
    }
  }

  imagePaths(stored: string | null | undefined): string[] {
    return ImagePaths.parse(stored)
  }

  onAiUsage(record: AiCallRecord): void {
    if (this.disposedFlag) return
    try {
      this.database.aiUsage.insert(usageFromCallRecord(record))
      this.aiUsage = this.database.aiUsage.observeAll()
      this.emit()
    } catch {
      // 用量写入失败不打断正常对话。
    }
  }

  onFailedConverseSpend(record: AiCallRecord): void {
    if (this.disposedFlag) return
    const topic = topicOfPurpose(record.purpose)
    if (topic === null) return
    this.sessionCost.get(topic)?.addCost(record.costYuan)
  }
}

export interface AppModel extends NavActions, SettingsActions, MealActions, ReviewActions, ScanningActions, HistoryActions, AiActions, MemoryActions, BackupActions, HealthActions {}

Object.assign(
  AppModel.prototype,
  navActions,
  settingsActions,
  mealActions,
  reviewActions,
  scanningActions,
  historyActions,
  aiActions,
  consultRuntimeActions,
  memoryActions,
  backupActions,
  healthActions,
)

export type { MealDraft }

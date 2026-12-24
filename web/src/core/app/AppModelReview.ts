/* [INPUT]: 依赖 ./AppModel 的 AppModel/localDayBounds/errorMessage/isCancel、./AppModelTypes 的 StoredReview、../ai/AiModels 的 AiPurpose、../ai/AiParams、../ai/MealReview、../ai/MealVision 的 MealCategories、../data/AiSettings 的 aiSettingsFields/makeAiSettings、../engine 的 MealDayStats/DietQuality/MealLog、../logic 的 MealItemsCodec/MealWeekStats
 * [OUTPUT]: 导出 reviewActions（refreshDayReview/retryDayReview/refreshDayReviewIfVisible/maybeRefreshWeekReportBadge）与 ReviewActions 接口、buildDayReviewInput、personalProfileText
 * [POS]: src/core/app 的日饮食 AI 点评与周报角标，混入 AppModel.prototype；对应 Android MainViewModel 的 dayReview 与周报相关方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { errorMessage, isCancel, localDayBounds } from './AppModel'
import type { StoredReview } from './AppModelTypes'
import { AiParams } from '../ai/AiParams'
import { AiPurpose } from '../ai/AiModels'
import { DayMealInput, DayReviewInput, MealReview } from '../ai/MealReview'
import { aiMessage } from '../ai/AiModels'
import { MealCategories } from '../ai/MealVision'
import { aiSettingsFields, makeAiSettings } from '../data/AiSettings'
import type { MealEntity, MemoryEntity } from '../data/Entities'
import { DietGroupRules } from '../engine/DietQuality'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import { MealDayStats, resolvedNutrition, toDietMeal } from '../logic/MealDayStats'
import { MealItemsCodec } from '../logic/MealItemsCodec'
import { MealWeekStats } from '../logic/MealWeekStats'

export interface ReviewActions {
  refreshDayReview(): Promise<void>
  retryDayReview(): Promise<void>
  refreshDayReviewIfVisible(): void
  maybeRefreshWeekReportBadge(): void
  buildDayReviewInput(meals: MealEntity[], waterMl: number): DayReviewInput
}

function localDayKeyCompact(ms: number): string {
  const d = new Date(ms)
  return `${d.getFullYear()}${String(d.getMonth() + 1).padStart(2, '0')}${String(d.getDate()).padStart(2, '0')}`
}

function monthDayLabel(ms: number): string {
  const d = new Date(ms)
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

function activeMemories(app: AppModel): MemoryEntity[] {
  return app.memories
}

export function personalProfileText(app: AppModel): string {
  const parts: string[] = []
  try {
    const labels = Array.from(app.dietGroups).map((g) => DietGroupRules.label(g))
    if (labels.length > 0) parts.push(`人群：${labels.join('、')}`)
  } catch {
    // 忽略人群识别异常。
  }
  for (const m of activeMemories(app)) {
    if (
      m.category === 'goal' ||
      m.category === 'diet' ||
      m.category === 'health'
    ) {
      if (m.content.trim() !== '') parts.push(m.content.trim())
    }
  }
  return parts.join('；')
}

function buildDayReviewInputImpl(app: AppModel, meals: MealEntity[], waterMl: number): DayReviewInput {
  const now = app.now()
  const schedule = app.eatingSchedule()
  const stats = MealDayStats.compute(meals, waterMl, app.dietGroups, now, schedule)
  const target = app.dailyNutritionTarget
  let nutritionSummary = ''
  const nut = stats.nutrition
  if (nut !== null && nut.kcal > 0) {
    const parts = [`已摄入约 ${Math.round(nut.kcal)} kcal`]
    if (target !== null) parts.push(`（参考 ${Math.round(target.kcal)} kcal）`)
    let text = parts.join('')
    text += `，蛋白 ${Math.round(nut.protein)}g`
    if (target !== null) text += `/${Math.round(target.proteinGrams)}g`
    text += `，碳水 ${Math.round(nut.carbs)}g，脂肪 ${Math.round(nut.fat)}g`
    nutritionSummary = text
  }
  const sorted = [...meals].sort((a, b) => a.eatenAt - b.eatenAt)
  const mealInputs = sorted.map((meal) => {
    const decoded = MealItemsCodec.decode(meal.itemsJson)
    const foods = decoded.foods.map((f) => f.name)
    const categories = MealCategories.orderedPresent(decoded.foods.map((f) => f.category))
    const ingredients = decoded.foods.map((f) => f.ingredients.trim()).filter((s) => s !== '')
    const resolved = resolvedNutrition(meal)
    const kcal = resolved !== null ? Math.round(resolved.kcal) : null
    return DayMealInput({
      mealType: meal.mealType,
      eatenAt: meal.eatenAt,
      foods,
      categories,
      ingredients,
      review: decoded.review,
      kcal,
      context: decoded.journal.context,
      satiety: decoded.journal.satiety,
      feelings: new Set(decoded.journal.feelings),
    })
  })
  const report = stats.report
  const warnTitles = report.dimensions.filter((d) => d.status === 'WARN').map((d) => d.title)
  const structureParts = [`食物种类 ${report.foodKinds} 种（建议 12 种以上）`]
  if (warnTitles.length > 0) structureParts.push(`需注意：${warnTitles.join('、')}`)
  const glycemic = report.dimensions.find((d) => d.id === 'glycemic')
  if (glycemic !== undefined && glycemic.status !== 'GOOD') {
    structureParts.push(`升糖倾向：${glycemic.detail}`)
  }
  if (report.special.length > 0) {
    structureParts.push(`特定人群关注：${report.special.map((d) => d.title).join('、')}`)
  }
  const schoolTitle = DietSchoolFit.schoolOrDefault(app.dietSchoolId).title
  return DayReviewInput({
    dateLabel: monthDayLabel(now),
    meals: mealInputs,
    waterMl,
    structureSummary: structureParts.join('；'),
    nutritionSummary,
    profile: personalProfileText(app),
    nowMillis: now,
    eatingSchedule: schedule,
    dietSchoolTitle: schoolTitle,
  })
}

export const reviewActions: ReviewActions = {
  buildDayReviewInput(this: AppModel, meals, waterMl) {
    return buildDayReviewInputImpl(this, meals, waterMl)
  },

  async refreshDayReview(this: AppModel) {
    if (this.dayReviewLoading) {
      this.dayReviewRefreshPending = true
      return
    }
    this.dayReviewJob?.abort()
    const job = new AbortController()
    this.dayReviewJob = job
    this.dayReviewRequestId += 1
    const requestId = this.dayReviewRequestId
    this.dayReviewRefreshPending = false
    this.dayReviewError = null
    const isCurrent = (): boolean => this.dayReviewRequestId === requestId
    try {
      const now = this.now()
      const { start, end } = localDayBounds(now)
      const meals = this.database.meal.observeBetween(start, end)
      const waterMl = this.database.water
        .observeBetween(start, end)
        .reduce((sum, it) => sum + (Number.isFinite(it.ml) ? it.ml : 0), 0)
      if (meals.length === 0 && waterMl <= 0) {
        if (isCurrent()) {
          this.dayReview = null
          this.dayReviewError = null
          this.emit()
        }
        return
      }
      const input = buildDayReviewInputImpl(this, meals, waterMl)
      const signature = MealReview.daySignature(input)
      const dateKey = localDayKeyCompact(now)
      if (this.dayReview !== null && this.dayReview.signature === signature) return
      const cached = this.database.reviewStore.loadDay(dateKey, signature)
      if (cached !== null) {
        if (isCurrent()) {
          this.dayReview = cached
          this.dayReviewError = null
          this.emit()
        }
        return
      }
      const cfg = this.readAiSettings()
      if (!cfg.isConfigured) throw new Error('请先在「我的 → AI 设置」配置模型')
      if (!isCurrent()) return
      this.dayReviewLoading = true
      this.emit()
      const text = await this.aiDeps.completeText(
        makeAiSettings({
          ...aiSettingsFields(cfg),
          temperature: AiParams.temperature(AiPurpose.REVIEW_DAY, cfg.temperature),
        }),
        MealReview.systemPrompt(),
        MealReview.dayUserText(input),
        MealReview.maxTokens,
        MealReview.TIMEOUT_MS,
        AiPurpose.REVIEW_DAY,
        'off',
        { signal: job.signal },
      )
      if (!isCurrent()) return
      const review: StoredReview = { text, signature, createdAt: this.now() }
      this.database.reviewStore.saveDay(dateKey, review)
      if (isCurrent()) {
        this.dayReview = review
        this.dayReviewError = null
        this.emit()
      }
    } catch (err) {
      if (isCancel(err)) return
      if (isCurrent()) {
        this.dayReviewError =
          err instanceof Error && err.message.trim() !== '' ? err.message : 'AI 当天总结失败，请稍后重试'
        this.emit()
      }
    } finally {
      if (isCurrent()) {
        this.dayReviewLoading = false
        this.emit()
        if (this.dayReviewRefreshPending) {
          this.dayReviewRefreshPending = false
          void this.refreshDayReview()
        }
      }
    }
  },

  async retryDayReview(this: AppModel) {
    this.dayReviewJob?.abort()
    this.dayReviewLoading = false
    await this.refreshDayReview()
  },

  refreshDayReviewIfVisible(this: AppModel) {
    if (this.ui.screen !== 'MEAL') return
    void this.refreshDayReview()
  },

  maybeRefreshWeekReportBadge(this: AppModel) {
    if (!this.dietWeekReport.hasContent) {
      if (this.weekReportIsFresh) {
        this.weekReportIsFresh = false
        this.emit()
      }
      return
    }
    const last = this.safeSetting(() => this.settings.lastWeekReportShownAt(), 0)
    const now = this.now()
    const fresh = last === 0 || now - last >= 7 * 24 * 3600 * 1000
    if (fresh !== this.weekReportIsFresh) {
      this.weekReportIsFresh = fresh
      this.emit()
    }
  },
}

/** 允许未使用导出保持树摇友好（仅在类型与测试辅助中使用）。 */
export type { MealReview as MealReviewPrompt }
void toDietMeal
void MealWeekStats
void aiMessage

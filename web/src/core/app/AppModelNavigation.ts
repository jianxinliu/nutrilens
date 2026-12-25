/* [INPUT]: 依赖 ./AppModel 的 AppModel、./Navigation 的 Screen/AiTopic/ScanMode/UiState 与 ../logic/DietSchoolNote 清理动作
 * [OUTPUT]: 导出 navActions 原型对象（goTo/applyScreen/navigate/back/setScanMode/openAdditiveLibrary/openBodyMetrics/openGlycemicIndex/openFoodStandards/openManual/openConsult/closeAi/openDietSchool/focusDietSchool/discardUnsavedMealDraft）与 NavActions 接口
 * [POS]: src/core/app 的导航与返回栈动作，混入 AppModel.prototype；对应 MainViewModel 导航方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import { AiTopic, ScanMode, Screen } from './Navigation'
import { AI_REQUIRED_HINT } from './AppModelConstants'
import type { AppModel } from './AppModel'
import { FoodStandardLibrary } from '../engine/FoodStandards'
import { DietSchoolFit } from '../engine/DietSchoolFit'

export interface NavActions {
  goTo(target: Screen, replace?: boolean, patch?: Partial<import('./Navigation').UiState>): void
  applyScreen(target: Screen): void
  navigate(screen: Screen): void
  back(): boolean
  discardUnsavedMealDraft(): void
  setScanMode(mode: ScanMode): void
  openAdditiveLibrary(name?: string | null): void
  openBodyMetrics(): void
  openGlycemicIndex(query?: string | null): void
  openSeasonalVegetables(query?: string | null): void
  openFoodHerbSafety(query?: string | null): void
  openFoodStandards(code?: string | null): void
  openManual(mode?: ScanMode): void
  openConsult(): void
  closeAi(): void
  openDietSchool(id?: string | null): void
  focusDietSchool(id: string | null): void
  openScan(): void
  retakeScan(): void
  openMealScan(): void
  dismissError(): void
  dismissDebug(): void
  dismissAiTest(): void
  openAiAdvisor(): void
  openIngredientAi(): void
  openAi(topic: AiTopic): Promise<void>
}

export const navActions: NavActions = {
  goTo(this: AppModel, target, replace = false, patch = {}) {
    const from = this.ui.screen
    this.screenStack.record(from, target, replace)
    this.ui = { ...this.ui, ...patch, screen: target }
    this.emit()
  },

  applyScreen(this: AppModel, target) {
    if (this.ui.screen === Screen.MEAL_CONFIRM && target !== Screen.MEAL_CONFIRM) this.discardUnsavedMealDraft()
    if (this.ui.screen === Screen.GLYCEMIC && target !== Screen.GLYCEMIC) {
      this.glycemicQuery = null
      this.glycemicLookupHint = null
    }
    if (this.ui.screen === Screen.SEASONAL_VEGETABLES && target !== Screen.SEASONAL_VEGETABLES) {
      this.seasonalVegQuery = null
    }
    if (this.ui.screen === Screen.FOOD_HERB_SAFETY && target !== Screen.FOOD_HERB_SAFETY) {
      this.herbSafetyQuery = null
    }
    this.ui = { ...this.ui, screen: target, error: null }
    if (target === Screen.MEAL) this.refreshDayReview()
    this.maybeRefreshWeekReportBadge()
    this.emit()
  },

  navigate(this: AppModel, screen) {
    if (screen === Screen.CONSULT) {
      this.aiTopic = AiTopic.GENERAL
      if (this.aiChats[AiTopic.GENERAL].messages.length === 0) this.refreshConsultStarters()
    } else if (screen === Screen.GLYCEMIC) {
      this.glycemicQuery = null
      this.glycemicLookupHint = null
    } else if (screen === Screen.SEASONAL_VEGETABLES) {
      this.seasonalVegQuery = null
    } else if (screen === Screen.FOOD_HERB_SAFETY) {
      this.herbSafetyQuery = null
    }
    this.goTo(screen, false, { error: null })
    if (screen === Screen.MEAL) this.refreshDayReview()
    this.maybeRefreshWeekReportBadge()
  },

  back(this: AppModel): boolean {
    const current = this.ui.screen
    if (current === Screen.HOME) return false
    const previous = this.screenStack.pop()
    if (previous !== null && previous !== current) {
      this.applyScreen(previous)
      return true
    }
    let target: Screen
    switch (current) {
      case Screen.MEAL:
        target = Screen.HOME
        break
      case Screen.MEAL_WEEK:
        target = Screen.MEAL
        break
      case Screen.DIET_SCHOOL:
        this.clearDietSchoolSample()
        this.dietSchoolFocusId = null
        target = Screen.MEAL
        break
      case Screen.MEAL_CONFIRM:
        target = this.mealDraft?.editingMealId != null ? Screen.MEAL : Screen.MEAL_SCAN
        break
      case Screen.MEAL_SCAN:
        target = Screen.MEAL
        break
      case Screen.AI:
        target =
          this.aiTopic === AiTopic.INGREDIENTS
            ? Screen.INGREDIENT_RESULT
            : this.aiTopic === AiTopic.NUTRITION
              ? Screen.RESULT
              : Screen.HOME
        break
      case Screen.SETTINGS:
        target = Screen.HOME
        break
      case Screen.AI_SETTINGS:
      case Screen.APPEARANCE:
      case Screen.MEMORY:
      case Screen.USAGE:
      case Screen.ABOUT:
        target = Screen.SETTINGS
        break
      default:
        target = Screen.HOME
    }
    this.applyScreen(target)
    return true
  },

  discardUnsavedMealDraft(this: AppModel) {
    const draft = this.mealDraft
    if (draft === null) return
    if (draft.editingMealId == null && draft.imagePath !== null) {
      this.database.images.delete(draft.imagePath).catch(() => undefined)
    }
    this.mealDraft = null
  },

  setScanMode(this: AppModel, mode) {
    this.ui = { ...this.ui, scanMode: mode, error: null }
    this.emit()
  },

  openAdditiveLibrary(this: AppModel, name = null) {
    const q = name?.trim() ?? ''
    this.additiveQuery = q === '' ? null : q
    this.goTo(Screen.ADDITIVES, false, { error: null })
  },

  openBodyMetrics(this: AppModel) {
    this.goTo(Screen.BODY_METRIC, false, { error: null })
  },

  openGlycemicIndex(this: AppModel, query = null) {
    const q = query?.trim() ?? ''
    this.glycemicQuery = q === '' ? null : q
    this.glycemicLookupHint = null
    this.goTo(Screen.GLYCEMIC, false, { error: null })
  },

  openSeasonalVegetables(this: AppModel, query = null) {
    const q = query?.trim() ?? ''
    this.seasonalVegQuery = q === '' ? null : q
    this.goTo(Screen.SEASONAL_VEGETABLES, false, { error: null })
  },

  openFoodHerbSafety(this: AppModel, query = null) {
    const q = query?.trim() ?? ''
    this.herbSafetyQuery = q === '' ? null : q
    this.goTo(Screen.FOOD_HERB_SAFETY, false, { error: null })
  },

  openFoodStandards(this: AppModel, code = null) {
    this.standardCode = code
    this.standardLookupHint = null
    this.goTo(Screen.FOOD_STANDARDS, false, { error: null })
    if (code != null && code.trim() !== '' && FoodStandardLibrary.byCode(code) === null) {
      void this.lookupMissingStandard(code)
    }
  },

  openManual(this: AppModel, mode) {
    this.goTo(Screen.MANUAL, false, { scanMode: mode ?? this.ui.scanMode, error: null })
  },

  openConsult(this: AppModel) {
    this.aiTopic = AiTopic.GENERAL
    this.goTo(Screen.CONSULT, false, { error: null })
    if (this.aiChats[AiTopic.GENERAL].messages.length === 0) this.refreshConsultStarters()
  },

  closeAi(this: AppModel) {
    this.back()
  },

  openDietSchool(this: AppModel, id = null) {
    const focus = DietSchoolFit.resolveId(id ?? this.dietSchoolId)
    this.dietSchoolFocusId = focus
    this.ui = { ...this.ui, screen: Screen.DIET_SCHOOL, error: null }
    this.emit()
  },

  focusDietSchool(this: AppModel, id) {
    this.dietSchoolFocusId = id === null ? null : DietSchoolFit.resolveId(id)
    this.emit()
  },

  openScan(this: AppModel) {
    if (this.scanNeedsAiSetup) this.showMessage(AI_REQUIRED_HINT, 'WARNING', 5000)
    this.goTo(Screen.SCAN, false, { scanMode: ScanMode.NUTRITION, error: null })
  },

  retakeScan(this: AppModel) {
    this.goTo(Screen.SCAN, true, { scanMode: ScanMode.NUTRITION, error: null })
  },

  openMealScan(this: AppModel) {
    if (this.scanNeedsAiSetup) {
      this.showMessage(AI_REQUIRED_HINT, 'WARNING', 5000)
      return
    }
    this.navigate(Screen.MEAL_SCAN)
  },

  dismissError(this: AppModel) {
    if (this.ui.error === null) return
    this.ui = { ...this.ui, error: null }
    this.emit()
  },

  dismissDebug(this: AppModel) {
    if (this.ui.debugText === null) return
    this.ui = { ...this.ui, debugText: null }
    this.emit()
  },

  dismissAiTest(this: AppModel) {
    if (this.ui.aiTestMessage === null) return
    this.ui = { ...this.ui, aiTestMessage: null }
    this.emit()
  },

  openAiAdvisor(this: AppModel) {
    return this.openAi(AiTopic.NUTRITION)
  },

  openIngredientAi(this: AppModel) {
    return this.openAi(AiTopic.INGREDIENTS)
  },

  async openAi(this: AppModel, topic) {
    this.aiTopic = topic
    this.goTo(Screen.AI, false, { error: null })
    const chat = this.chatOf(topic)
    if (chat.messages.length === 0 && !chat.loading) await this.generateAiInterpretation()
  },
}

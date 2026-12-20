/* [INPUT]: 依赖 ./AppModel 的 AppModel 与 errorMessage、./Navigation 的 MealDraft/MealFoodEntry 工厂、../data/ImagePaths、../data/Entities、../engine/MealNutritionEstimator/MealCompanion/MealLog、../logic/MealItemsCodec/MealHydration/WaterIntake/TrustOrigin、../ai/MealVision 的分类与标签
 * [OUTPUT]: 导出 mealActions 原型对象与 MealActions 接口（草稿编辑/餐后体感/保存/删除/常吃组合/包装直通入餐）
 * [POS]: src/core/app 的餐食记录动作，混入 AppModel.prototype；对应 Android MainViewModel 草稿与保存相关方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { errorMessage } from './AppModel'
import { Screen, mealJournalMeta } from './Navigation'
import type { MealDraft, MealFoodEntry, MealJournalMeta } from './Navigation'
import { aiMessage } from '../ai/AiModels'
import { MealCategories } from '../ai/MealVision'
import type { HistoryEntity, MealEntity, WaterEntity } from '../data/Entities'
import { ImagePaths } from '../data/ImagePaths'
import { Analyzer } from '../engine/Analyzer'
import { FoodNutrition } from '../engine/MealLog'
import { MealCompanion } from '../engine/MealCompanion'
import { MealNutritionEstimator, NutritionSource } from '../engine/MealNutritionEstimator'
import { MealHydration } from '../logic/MealHydration'
import { MealItemsCodec } from '../logic/MealItemsCodec'
import { TrustOrigin, trustOriginFromStoredSource, trustOriginToStoredSource } from '../logic/TrustOrigin'
import { WaterIntake } from '../logic/WaterIntake'

export interface MealActions {
  addWaterCup(): void
  undoLastWater(): Promise<void>
  deleteWater(water: WaterEntity): Promise<void>
  setMealTimeMillis(ms: number): void
  setMealTime(hour: number, minute: number): void
  setMealDateDaysAgo(days: number): void
  setMealFoodName(index: number, name: string): void
  setMealFoodCategory(index: number, category: string): void
  setMealFoodGrams(index: number, grams: number): void
  setMealJournalContext(value: string): void
  setMealJournalSatiety(value: string): void
  toggleMealJournalFeeling(value: string): void
  setMealJournalNote(note: string): void
  updateMealJournal(meal: MealEntity, journal: Partial<MealJournalMeta>): Promise<void>
  removeMealFood(index: number): void
  addMealFood(name: string, category: string): void
  logHistoryAsMeal(item: HistoryEntity): Promise<void>
  logScannedProductAsMeal(): Promise<void>
  setMealType(type: string): void
  saveMeal(): Promise<void>
  deleteMeal(meal: MealEntity): Promise<void>
  applyMealCombo(combo: { mealType: string; foods: Array<{ name: string; category: string; tags?: readonly string[] }> }): void
  editMeal(meal: MealEntity): void
  discardUnsavedMealDraft(): void
}

const MEAL_TYPES = ['早餐', '午餐', '晚餐', '加餐'] as const
const KIND_PRODUCT = 'product'

function patchDraft(app: AppModel, change: Partial<MealDraft>): void {
  if (app.mealDraft === null) return
  app.mealDraft = { ...app.mealDraft, ...change }
  app.emit()
}

function mealTypeForHour(hour: number): string {
  if (hour >= 5 && hour <= 10) return '早餐'
  if (hour >= 11 && hour <= 14) return '午餐'
  if (hour >= 17 && hour <= 21) return '晚餐'
  return '加餐'
}

function reestimateFood(entry: MealFoodEntry, grams: number | null = entry.grams): MealFoodEntry {
  if (WaterIntake.isWaterName(entry.name)) {
    return {
      ...entry,
      grams: null,
      nutrition: null,
      kcalMin: null,
      kcalMax: null,
      nutritionSource: null,
      nutritionNote: '',
    }
  }
  const est = MealNutritionEstimator.estimateItem(
    entry.name,
    entry.category,
    grams,
    entry.tags,
    entry.cooking,
    entry.nutrition,
  )
  return {
    ...entry,
    grams: est.grams,
    nutrition: est.nutrition,
    kcalMin: est.kcalMin,
    kcalMax: est.kcalMax,
    nutritionSource: est.source,
    nutritionNote: est.note,
  }
}

function coerceGrams(raw: number): number {
  if (raw < 1) return 1
  if (raw > 2000) return 2000
  return raw
}

function scaleFoodGrams(entry: MealFoodEntry, grams: number): MealFoodEntry {
  if (WaterIntake.isWaterName(entry.name)) return reestimateFood(entry, grams)
  const old = entry.grams
  if (old === null || !Number.isFinite(old) || old <= 0 || entry.nutrition === null) {
    return reestimateFood(entry, grams)
  }
  const scaled = MealNutritionEstimator.scaleNutrition(entry.nutrition, old, grams)
  const ratio = Math.min(20, Math.max(0.0005, grams / old))
  const km = entry.kcalMin === null ? null : Math.max(0, entry.kcalMin * ratio)
  const kM = entry.kcalMax === null ? null : Math.max(0, entry.kcalMax * ratio)
  return {
    ...entry,
    grams,
    nutrition: scaled,
    kcalMin: km !== null && Number.isFinite(km) ? km : entry.kcalMin,
    kcalMax: kM !== null && Number.isFinite(kM) ? kM : entry.kcalMax,
  }
}

function finiteNonNeg(value: number | undefined): number {
  return value !== undefined && Number.isFinite(value) && value >= 0 ? value : 0
}

export const mealActions: MealActions = {
  addWaterCup(this: AppModel) {
    const cup = this.waterCupMl
    try {
      this.database.water.insert({ at: this.now(), ml: cup })
      this.refreshDerived()
      this.emit()
      this.showMessage(`已记录饮水 +${cup} ml`, 'SUCCESS', 4500, '撤销', () => {
        void this.undoLastWater()
      })
    } catch {
      this.showMessage('这杯水没记上，请再试一次', 'ERROR')
    }
  },

  async undoLastWater(this: AppModel) {
    try {
      const last = this.database.water.latest()
      if (last !== null) {
        this.database.water.deleteById(last.id)
        this.refreshDerived()
        this.emit()
      }
    } catch {
      this.showMessage('撤销失败，请再试一次', 'ERROR')
    }
  },

  async deleteWater(this: AppModel, water) {
    const deleted = await this.writeOrNotify('这杯水没删掉，请再试一次', () => {
      this.database.water.deleteById(water.id)
      this.refreshDerived()
      this.emit()
    })
    if (deleted) void this.refreshDayReview()
  },

  setMealTimeMillis(this: AppModel, ms) {
    if (!Number.isFinite(ms)) return
    patchDraft(this, { mealTime: ms })
  },

  setMealTime(this: AppModel, hour, minute) {
    const draft = this.mealDraft
    if (draft === null) return
    const h = Math.min(23, Math.max(0, Math.trunc(hour)))
    const m = Math.min(59, Math.max(0, Math.trunc(minute)))
    const d = new Date(draft.mealTime)
    d.setHours(h, m, 0, 0)
    patchDraft(this, { mealTime: d.getTime() })
  },

  setMealDateDaysAgo(this: AppModel, days) {
    const draft = this.mealDraft
    if (draft === null) return
    const src = new Date(draft.mealTime)
    const clamped = Math.min(6, Math.max(0, Math.trunc(days)))
    const nowD = new Date(this.now())
    const target = new Date(
      nowD.getFullYear(),
      nowD.getMonth(),
      nowD.getDate() - clamped,
      src.getHours(),
      src.getMinutes(),
      0,
      0,
    )
    const min = Math.min(target.getTime(), this.now())
    patchDraft(this, { mealTime: min })
  },

  setMealFoodName(this: AppModel, index, name) {
    const draft = this.mealDraft
    if (draft === null || index < 0 || index >= draft.foods.length) return
    const foods = [...draft.foods]
    foods[index] = reestimateFood({ ...foods[index], name })
    patchDraft(this, { foods })
  },

  setMealFoodCategory(this: AppModel, index, category) {
    const draft = this.mealDraft
    if (draft === null || index < 0 || index >= draft.foods.length) return
    const foods = [...draft.foods]
    foods[index] = reestimateFood({ ...foods[index], category: MealCategories.normalize(category) })
    patchDraft(this, { foods })
  },

  setMealFoodGrams(this: AppModel, index, grams) {
    const draft = this.mealDraft
    if (draft === null || index < 0 || index >= draft.foods.length || !Number.isFinite(grams)) return
    const foods = [...draft.foods]
    foods[index] = scaleFoodGrams(foods[index], coerceGrams(grams))
    patchDraft(this, { foods })
  },

  setMealJournalContext(this: AppModel, value) {
    const draft = this.mealDraft
    if (draft === null) return
    const next = draft.journal.context === value ? '' : value
    patchDraft(this, { journal: { ...draft.journal, context: next } })
  },

  setMealJournalSatiety(this: AppModel, value) {
    const draft = this.mealDraft
    if (draft === null) return
    const next = draft.journal.satiety === value ? '' : value
    patchDraft(this, { journal: { ...draft.journal, satiety: next } })
  },

  toggleMealJournalFeeling(this: AppModel, value) {
    const draft = this.mealDraft
    if (draft === null) return
    const next = new Set(draft.journal.feelings)
    if (next.has(value)) next.delete(value)
    else next.add(value)
    patchDraft(this, { journal: { ...draft.journal, feelings: next } })
  },

  setMealJournalNote(this: AppModel, note) {
    const draft = this.mealDraft
    if (draft === null) return
    patchDraft(this, { journal: { ...draft.journal, note: note.slice(0, 120) } })
  },

  async updateMealJournal(this: AppModel, meal, journal) {
    try {
      const current = this.database.meal.findById(meal.id) ?? meal
      const decoded = MealItemsCodec.decode(current.itemsJson)
      const updated: MealEntity = {
        ...current,
        itemsJson: MealItemsCodec.encode(decoded.foods, decoded.review, mealJournalMeta({ ...decoded.journal, ...journal })),
        updatedAt: this.now(),
      }
      this.database.meal.update(updated)
      this.refreshDerived()
      this.emit()
      this.showMessage('已更新餐后体感', 'SUCCESS', 2200)
      void this.refreshDayReview()
    } catch (err) {
      this.showMessage(`更新失败：${errorMessage(err)}`, 'ERROR')
    }
  },

  removeMealFood(this: AppModel, index) {
    const draft = this.mealDraft
    if (draft === null || index < 0 || index >= draft.foods.length) return
    patchDraft(this, { foods: draft.foods.filter((_, i) => i !== index) })
  },

  addMealFood(this: AppModel, name, category) {
    const draft = this.mealDraft
    if (draft === null) return
    const trimmed = name.trim()
    if (trimmed === '') return
    if (WaterIntake.isWaterName(trimmed)) {
      try {
        this.database.water.insert({ at: this.now(), ml: this.waterCupMl })
        this.refreshDerived()
        this.emit()
        this.showMessage(`已记一杯水（${this.waterCupMl} ml）`, 'SUCCESS', 1800)
        void this.refreshDayReview()
      } catch (err) {
        this.showMessage(`记水失败：${errorMessage(err)}`, 'ERROR')
      }
      return
    }
    const normalizedCat = MealCategories.normalize(category)
    const est = MealNutritionEstimator.estimateItem(trimmed, normalizedCat)
    const entry: MealFoodEntry = {
      name: trimmed,
      category: normalizedCat,
      tags: new Set<string>(),
      volumeMl: null,
      grams: est.grams,
      cooking: null,
      nutrition: est.nutrition,
      kcalMin: est.kcalMin,
      kcalMax: est.kcalMax,
      nutritionSource: est.source,
      nutritionNote: est.note,
      ingredients: '',
    }
    patchDraft(this, { foods: [...draft.foods, entry] })
  },

  async logHistoryAsMeal(this: AppModel, item) {
    if (item.kind !== KIND_PRODUCT) {
      this.showMessage('这条不是完整食品识别，先打开后再记入', 'INFO')
      this.openHistory(item)
      return
    }
    this.openHistory(item)
    try {
      const record = this.currentProductRecord
      if (record === null) {
        this.showMessage('这条记录读不出来，没有记入', 'ERROR')
        return
      }
      await this.logScannedProductAsMeal()
    } catch (err) {
      this.showMessage(`这条记录读不出来，没有记入：${errorMessage(err)}`, 'ERROR')
    }
  },

  async logScannedProductAsMeal(this: AppModel) {
    const info = this.productInfo
    const analysis = this.productNutrition
    const name = info.name.trim() !== '' ? info.name.trim() : '包装食品'
    const category = MealCategories.normalize(name)
    const packagedPer100 =
      analysis !== null && analysis.ok && analysis.normalizable
        ? new FoodNutrition(
            finiteNonNeg(analysis.per100['energy'] / 4.184),
            finiteNonNeg(analysis.per100['protein']),
            finiteNonNeg(analysis.per100['fat']),
            finiteNonNeg(analysis.per100['carb']),
            finiteNonNeg(analysis.per100['fiber']),
            finiteNonNeg(analysis.per100['sodium']),
          )
        : null
    const serving = analysis?.servingSize
    const netGrams = MealCompanion.parseNetContentGrams(info.netContent)
    const defaultGrams =
      serving !== null && serving !== undefined && serving >= 1 && serving <= 2000
        ? serving
        : netGrams !== null && netGrams >= 1 && netGrams <= 2000
          ? netGrams
          : 100
    const est = MealNutritionEstimator.estimateItem(name, category, defaultGrams, new Set(), null, null, packagedPer100)
    const mealType = mealTypeForHour(new Date(this.now()).getHours())
    const entry: MealFoodEntry = {
      name,
      category,
      tags: new Set<string>(),
      volumeMl: null,
      grams: est.grams,
      cooking: null,
      nutrition: est.nutrition,
      kcalMin: est.kcalMin,
      kcalMax: est.kcalMax,
      nutritionSource: est.source,
      nutritionNote: est.note,
      ingredients: this.currentProductRecord?.ingredientsRaw.trim() ?? '',
    }
    let mealImage: string | null = null
    if (this.productImage !== null) {
      try {
        mealImage = await this.database.images.copyToMeal(this.productImage)
      } catch {
        mealImage = null
      }
      if (mealImage === null) {
        this.showMessage('照片没能单独保存，这次没有记入餐食', 'ERROR')
        return
      }
    }
    const draft: MealDraft = {
      imagePath: mealImage,
      foods: [entry],
      mealType,
      review: analysis?.verdict.summary ?? '',
      mealTime: this.now(),
      editingMealId: null,
      origin: TrustOrigin.AI_VISION,
      journal: mealJournalMeta({ context: mealType === '加餐' ? '加餐' : '' }),
    }
    this.mealDraft = draft
    this.goTo(Screen.MEAL_CONFIRM, false, { error: null })
  },

  setMealType(this: AppModel, type) {
    if (!MEAL_TYPES.includes(type as (typeof MEAL_TYPES)[number])) return
    patchDraft(this, { mealType: type })
  },

  async saveMeal(this: AppModel) {
    const draft = this.mealDraft
    if (draft === null) return
    const foods = draft.foods.filter((f) => f.name.trim() !== '')
    if (foods.length === 0) {
      this.ui = { ...this.ui, error: '请至少记录一样食物再保存' }
      this.emit()
      return
    }
    if (this.mealSaving) return
    this.mealSaving = true
    try {
      const editingId = draft.editingMealId
      let total: FoodNutrition | null = null
      for (const f of foods) {
        if (f.nutrition !== null) total = total === null ? f.nutrition : total.plus(f.nutrition)
      }
      const nowSaved = this.now()
      const existing = editingId !== null ? this.database.meal.findById(editingId) : null
      const entity: MealEntity = {
        id: editingId ?? 0,
        eatenAt: draft.mealTime,
        mealType: draft.mealType,
        imagePath: draft.imagePath,
        itemsJson: MealItemsCodec.encode(foods, draft.review, draft.journal),
        kcalMid: total !== null ? total.kcal : null,
        proteinG: total !== null ? total.protein : null,
        fatG: total !== null ? total.fat : null,
        carbG: total !== null ? total.carbs : null,
        fiberG: total !== null ? total.fiber : null,
        sodiumMg: total !== null ? total.sodium : null,
        source: trustOriginToStoredSource(draft.origin),
        createdAt: existing !== null ? existing.createdAt : nowSaved,
        updatedAt: nowSaved,
      }
      if (editingId !== null) {
        this.database.meal.update(entity)
      } else {
        this.database.meal.insert(entity)
        for (const ml of MealHydration.deferredWaterMl(foods, this.waterCupMl)) {
          this.database.water.insert({ at: draft.mealTime, ml })
        }
      }
      this.mealDraft = null
      this.refreshDerived()
      this.goTo(Screen.MEAL, false, { error: null })
      this.showMessage(editingId !== null ? '已更新餐食记录' : '已保存餐食记录', 'SUCCESS')
      void this.refreshDayReview()
    } catch (err) {
      this.ui = {
        ...this.ui,
        error: `${draft.editingMealId !== null ? '更新' : '保存'}餐食失败：${errorMessage(err)}`,
      }
      this.emit()
    } finally {
      this.mealSaving = false
    }
  },

  async deleteMeal(this: AppModel, meal) {
    try {
      this.database.meal.deleteById(meal.id)
      this.refreshDerived()
      this.emit()
      try {
        if (meal.imagePath !== null) await this.database.images.delete(meal.imagePath)
      } catch {
        // 图片删除失败不影响记录已删除的状态。
      }
      this.database.reviewStore.deleteMeal(meal.id)
      void this.refreshDayReview()
    } catch (err) {
      this.ui = { ...this.ui, error: `删除餐食失败：${errorMessage(err)}` }
      this.emit()
    }
  },

  applyMealCombo(this: AppModel, combo) {
    if (combo.foods.length === 0) return
    const enriched = combo.foods.map((food) => {
      const est = MealNutritionEstimator.estimateItem(food.name, food.category, null, new Set(food.tags ?? []))
      return {
        name: food.name,
        category: food.category,
        tags: new Set(food.tags ?? []),
        volumeMl: null,
        grams: est.grams,
        cooking: null,
        nutrition: est.nutrition,
        kcalMin: est.kcalMin,
        kcalMax: est.kcalMax,
        nutritionSource: est.source,
        nutritionNote: est.note,
        ingredients: '',
      } satisfies MealFoodEntry
    })
    const next: MealDraft = {
      imagePath: null,
      foods: enriched,
      mealType: combo.mealType,
      review: '',
      mealTime: this.now(),
      editingMealId: null,
      origin: TrustOrigin.COMBO,
      journal: mealJournalMeta(),
    }
    this.mealDraft = next
    this.goTo(Screen.MEAL_CONFIRM, false, { error: null })
  },

  editMeal(this: AppModel, meal) {
    const decoded = MealItemsCodec.decode(meal.itemsJson)
    const draft: MealDraft = {
      imagePath: meal.imagePath,
      foods: decoded.foods,
      mealType: meal.mealType,
      review: decoded.review,
      mealTime: meal.eatenAt,
      editingMealId: meal.id,
      origin: trustOriginFromStoredSource(meal.source),
      journal: decoded.journal,
    }
    this.mealDraft = draft
    this.goTo(Screen.MEAL_CONFIRM, false, { error: null })
  },

  discardUnsavedMealDraft(this: AppModel) {
    const draft = this.mealDraft
    if (draft === null) return
    if (draft.editingMealId === null && draft.imagePath !== null) {
      void this.database.images.delete(draft.imagePath).catch(() => undefined)
    }
    this.mealDraft = null
  },
}


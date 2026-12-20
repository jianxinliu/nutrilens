/**
 * [INPUT]: 依赖 ../ai/AskQuestion 的 AskQuestions、../ai/MealVision 的 MealCategories/MealFoodTags、../ai/MiniJson 的 MiniJson、../engine/MealLog 的 FoodNutrition、../engine/MealNutritionEstimator 的 NutritionSource、../app/Navigation 的 MealFoodEntry/MealJournalMeta/mealFoodEntry/mealJournalMeta/journalIsEmpty
 * [OUTPUT]: 导出 MealItemsDecoded 接口、MealItemsCodec（encode、decode）
 * [POS]: 餐食草稿条目与 itemsJson 之间的编解码（对应 Android vm/MealItemsCodec.kt），新建/编辑/回填时使用
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import type { MealFoodEntry, MealJournalMeta } from '../app/Navigation'
import { journalIsEmpty, mealFoodEntry, mealJournalMeta } from '../app/Navigation'
import { AskQuestions } from '../ai/AskQuestion'
import { MealCategories, MealFoodTags } from '../ai/MealVision'
import { MiniJson } from '../ai/MiniJson'
import { FoodNutrition } from '../engine/MealLog'
import { NutritionSource } from '../engine/MealNutritionEstimator'

export interface MealItemsDecoded {
  foods: MealFoodEntry[]
  review: string
  journal: MealJournalMeta
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function formatNum(v: number): string {
  if (!Number.isFinite(v)) return '0'
  const rounded = Math.round(v * 10.0) / 10.0
  return rounded === Math.trunc(rounded) ? String(Math.trunc(rounded)) : String(rounded)
}

const NUMERIC_TEXT_RE = /^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?[fFdD]?$/

/** Number 或数字字符串都接受；NaN / Infinity / 负数丢弃。 */
function finiteNonNegative(raw: unknown): number | null {
  let value: number
  if (typeof raw === 'number') {
    value = raw
  } else if (typeof raw === 'string') {
    const text = raw.trim()
    if (!NUMERIC_TEXT_RE.test(text)) return null
    const normalized = text.replace(/[fFdD]$/, '')
    value = Number(normalized)
  } else {
    return null
  }
  return Number.isFinite(value) && value >= 0.0 ? value : null
}

function parseSource(raw: unknown): NutritionSource | null {
  if (typeof raw !== 'string') return null
  const values = Object.values(NutritionSource) as string[]
  return values.includes(raw) ? (raw as NutritionSource) : null
}

/**
 * 餐食草稿条目与 itemsJson 之间的编解码。
 *
 * 向后兼容：旧数据只有 name/category/tags/review，decode 时新字段自动保持默认空/null，
 * 新保存的记录附带 grams、nutrition、nutritionSource、cooking、kcalMin/Max 与 journalMeta。
 */
export const MealItemsCodec = {
  encode(
    foods: readonly MealFoodEntry[],
    review: string,
    journal: MealJournalMeta = mealJournalMeta(),
  ): string {
    const quote = AskQuestions.quoteJsonString
    const items = foods
      .map((entry) => {
        let out = '{"name":' + quote(entry.name)
        out += ',"category":' + quote(entry.category)
        const tags = Array.from(entry.tags).map((t) => quote(t)).join(',')
        out += ',"tags":[' + tags + ']'
        if (entry.grams !== null && Number.isFinite(entry.grams) && entry.grams > 0.0) {
          out += ',"grams":' + formatNum(entry.grams)
        }
        if (entry.cooking !== null && entry.cooking.trim() !== '') {
          out += ',"cooking":' + quote(entry.cooking)
        }
        if (entry.volumeMl !== null && entry.volumeMl >= 50 && entry.volumeMl <= 5000) {
          out += ',"volume_ml":' + String(entry.volumeMl)
        }
        if (entry.nutrition !== null) {
          const n = entry.nutrition
          out += ',"kcal":' + formatNum(n.kcal)
          out += ',"protein":' + formatNum(n.protein)
          out += ',"fat":' + formatNum(n.fat)
          out += ',"carbs":' + formatNum(n.carbs)
          out += ',"fiber":' + formatNum(n.fiber)
          out += ',"sodium":' + formatNum(n.sodium)
        }
        if (entry.kcalMin !== null && Number.isFinite(entry.kcalMin) && entry.kcalMin >= 0.0) {
          out += ',"kcalMin":' + formatNum(entry.kcalMin)
        }
        if (entry.kcalMax !== null && Number.isFinite(entry.kcalMax) && entry.kcalMax >= 0.0) {
          out += ',"kcalMax":' + formatNum(entry.kcalMax)
        }
        if (entry.nutritionSource !== null) {
          out += ',"nSource":' + quote(entry.nutritionSource)
        }
        if (entry.nutritionNote.trim() !== '') {
          out += ',"nNote":' + quote(entry.nutritionNote)
        }
        if (entry.ingredients.trim() !== '') {
          out += ',"ingredients":' + quote(entry.ingredients)
        }
        out += '}'
        return out
      })
      .join(',')
    let out = '{"items":[' + items + '],"review":' + quote(review)
    if (!journalIsEmpty(journal)) {
      if (journal.context.trim() !== '') out += ',"context":' + quote(journal.context)
      if (journal.satiety.trim() !== '') out += ',"satiety":' + quote(journal.satiety)
      if (journal.feelings.size > 0) {
        const f = Array.from(journal.feelings).map((it) => quote(it)).join(',')
        out += ',"feelings":[' + f + ']'
      }
      if (journal.note.trim() !== '') out += ',"note":' + quote(journal.note)
    }
    return out + '}'
  },

  decode(json: string): MealItemsDecoded {
    let root: Record<string, unknown> | null = null
    try {
      const parsed = MiniJson.parse(json)
      if (isRecord(parsed)) root = parsed
    } catch {
      root = null
    }
    const rawItems = root !== null ? root['items'] : undefined
    const items: Record<string, unknown>[] = Array.isArray(rawItems)
      ? rawItems.filter((it): it is Record<string, unknown> => isRecord(it))
      : []
    const foods: MealFoodEntry[] = []
    for (const m of items) {
      const rawName = m['name']
      const name = typeof rawName === 'string' ? rawName.trim() : ''
      if (name.length === 0) continue
      const rawCategory = m['category']
      const category = MealCategories.normalize(typeof rawCategory === 'string' ? rawCategory : undefined)
      const rawTags = m['tags']
      const tags = new Set<string>()
      if (Array.isArray(rawTags)) {
        for (const t of rawTags) {
          const tag = MealFoodTags.normalize(typeof t === 'string' ? t : undefined)
          if (tag !== null) tags.add(tag)
        }
      }
      const gramsRaw = finiteNonNegative(m['grams'])
      const grams = gramsRaw !== null && gramsRaw > 0.0 ? gramsRaw : null
      const rawCooking = m['cooking']
      const cookingTrimmed = typeof rawCooking === 'string' ? rawCooking.trim() : ''
      const cooking = cookingTrimmed.length > 0 ? cookingTrimmed : null
      const volRaw = finiteNonNegative(m['volume_ml'])
      const volInt = volRaw === null ? null : Math.trunc(volRaw)
      const volumeMl = volInt !== null && volInt >= 50 && volInt <= 5000 ? volInt : null
      const kcal = finiteNonNegative(m['kcal'])
      const nutrition =
        kcal !== null
          ? new FoodNutrition(
              kcal,
              finiteNonNegative(m['protein']) ?? 0.0,
              finiteNonNegative(m['fat']) ?? 0.0,
              finiteNonNegative(m['carbs']) ?? 0.0,
              finiteNonNegative(m['fiber']) ?? 0.0,
              finiteNonNegative(m['sodium']) ?? 0.0,
            )
          : null
      const kcalMin = finiteNonNegative(m['kcalMin'])
      const kcalMax = finiteNonNegative(m['kcalMax'])
      const source = parseSource(m['nSource'])
      const rawNNote = m['nNote']
      const nNote = typeof rawNNote === 'string' ? rawNNote.trim() : ''
      const rawIngredients = m['ingredients']
      const ingredients = typeof rawIngredients === 'string' ? rawIngredients.trim() : ''
      foods.push(
        mealFoodEntry({
          name,
          category,
          tags,
          grams,
          cooking,
          volumeMl,
          nutrition,
          kcalMin,
          kcalMax,
          nutritionSource: source,
          nutritionNote: nNote,
          ingredients,
        }),
      )
    }
    const rawReview = root !== null ? root['review'] : undefined
    const review = typeof rawReview === 'string' ? rawReview.trim() : ''
    const rawContext = root !== null ? root['context'] : undefined
    const rawSatiety = root !== null ? root['satiety'] : undefined
    const rawFeelings = root !== null ? root['feelings'] : undefined
    const rawNote = root !== null ? root['note'] : undefined
    const feelings = new Set<string>()
    if (Array.isArray(rawFeelings)) {
      for (const f of rawFeelings) {
        if (typeof f === 'string') {
          const t = f.trim()
          if (t.length > 0) feelings.add(t)
        }
      }
    }
    const journal = mealJournalMeta({
      context: typeof rawContext === 'string' ? rawContext.trim() : '',
      satiety: typeof rawSatiety === 'string' ? rawSatiety.trim() : '',
      feelings,
      note: typeof rawNote === 'string' ? rawNote.trim() : '',
    })
    return { foods, review, journal }
  },
}

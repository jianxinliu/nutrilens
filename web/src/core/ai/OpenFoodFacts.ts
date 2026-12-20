/* [INPUT]: 依赖 ../engine/NutritionData 的 NUTRIENTS、../engine/AiLabelText 的 nutritionText/ingredientText、./MiniJson 与 ./ProductRecord */
/* [OUTPUT]: 导出 LookupResult 接口与工厂、OpenFoodFactsOutcome 判别联合、OpenFoodFacts（parseResponse、lookup） */
/* [POS]: core/ai 的 Open Food Facts 条码查询与 JSON 转换，对应 Android app/ai/OpenFoodFacts.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { AiLabelText } from '../engine/AiLabelText'
import { NUTRIENTS } from '../engine/NutritionData'
import { MiniJson } from './MiniJson'
import { ProductInfo } from './ProductInfo'
import { ProductRecord } from './ProductRecord'

/**
 * Open Food Facts 条码查询：把公开商品库的字段转成与拍照识别相同的 ProductRecord，
 * 再走本地 LabelParser / IngredientParser / 结果页。
 *
 * 营养数字一律按每 100g（或每 100mL）输出；钠在 OFF 里是克，这里换成毫克。
 */
export interface LookupResult {
  record: ProductRecord
  barcode: string
  sourceLabel: string
}

export function LookupResult(init: { record: ProductRecord; barcode: string; sourceLabel?: string }): LookupResult {
  return {
    record: init.record,
    barcode: init.barcode,
    sourceLabel: init.sourceLabel ?? '条码 · Open Food Facts'
  }
}

/** Kotlin sealed class Outcome 的判别联合（kind 取代子类名）。 */
export interface OpenFoodFactsFound {
  kind: 'found'
  result: LookupResult
}

export interface OpenFoodFactsNotFound {
  kind: 'notFound'
  barcode: string
}

export interface OpenFoodFactsFailed {
  kind: 'failed'
  barcode: string
  message: string
}

export type OpenFoodFactsOutcome = OpenFoodFactsFound | OpenFoodFactsNotFound | OpenFoodFactsFailed

type JsonObject = Record<string, unknown>

function asObject(v: unknown): JsonObject | null {
  return typeof v === 'object' && v !== null && !Array.isArray(v) ? (v as JsonObject) : null
}

function num(v: unknown): number | null {
  if (typeof v === 'number') return v
  if (typeof v === 'string') {
    const t = v.trim().replace(',', '.')
    if (t === '') return null
    const n = Number(t)
    return Number.isNaN(n) ? null : n
  }
  return null
}

function str(v: unknown): string {
  return typeof v === 'string' ? v.trim() : ''
}

function firstNonBlank(...values: unknown[]): string {
  for (const v of values) {
    const s = str(v)
    if (s.trim() !== '') return s
  }
  return ''
}

function formatNumber(v: number): string {
  if (v >= 100 || v === Math.trunc(v)) return v.toFixed(0)
  if (v >= 10) return v.toFixed(1).replace(/0+$/, '').replace(/\.$/, '')
  return v.toFixed(2).replace(/0+$/, '').replace(/\.$/, '')
}

/** 仅解析 JSON 正文，便于单测；不发网络请求。 */
function parseResponse(json: string, barcode = ''): OpenFoodFactsOutcome {
  let parsed: unknown
  try {
    parsed = MiniJson.parse(json)
  } catch {
    return { kind: 'failed', barcode, message: '商品数据无法解析' }
  }
  const root = asObject(parsed)
  if (root === null) return { kind: 'failed', barcode, message: '商品数据无法解析' }
  const codeRaw = root['code']
  const code = typeof codeRaw === 'string' && codeRaw.trim() !== '' ? codeRaw : barcode
  const s = root['status']
  let status = 0
  if (typeof s === 'number') status = Math.trunc(s)
  else if (typeof s === 'string' && /^[+-]?\d+$/.test(s)) status = Number(s)
  if (status !== 1) return { kind: 'notFound', barcode: code }
  const product = asObject(root['product'])
  if (product === null) return { kind: 'notFound', barcode: code }
  const name = firstNonBlank(
    product['product_name_zh'],
    product['product_name_cn'],
    product['product_name'],
    product['product_name_en'],
    product['generic_name_zh'],
    product['generic_name']
  )
  const brands = str(product['brands'])
  const quantity = str(product['quantity'])
  const storage = firstNonBlank(
    product['conservation_conditions_zh'],
    product['conservation_conditions'],
    product['conservation_conditions_en']
  )
  const ingredients = firstNonBlank(
    product['ingredients_text_zh'],
    product['ingredients_text_cn'],
    product['ingredients_text_en'],
    product['ingredients_text']
  )
  const nutriments = asObject(product['nutriments']) ?? {}
  const perRaw = str(product['nutrition_data_per'])
  const per = perRaw === '' ? '100g' : perRaw
  const basis = /serving/i.test(per) ? '每100g' : /100\s*ml/i.test(per) ? '每100mL' : '每100g'
  const rows = buildNutritionRows(nutriments)
  if (name.trim() === '' && rows.length === 0 && ingredients.trim() === '') {
    return { kind: 'notFound', barcode: code }
  }
  const nutritionText = rows.length === 0 ? '' : AiLabelText.nutritionText(basis, rows)
  const ingredientsRaw = ingredients.trim() === '' ? '' : AiLabelText.ingredientText(ingredients)
  const info = ProductInfo({
    name: name.trim() !== '' ? name : brands.trim() !== '' ? brands : `条码 ${code}`,
    manufacturer: brands,
    standardCode: '',
    netContent: quantity,
    shelfLife: '',
    storage
  })
  return {
    kind: 'found',
    result: LookupResult({ record: ProductRecord({ product: info, nutritionText, ingredientsRaw }), barcode: code })
  }
}

const OFF_FIELDS = [
  'product_name', 'product_name_en', 'product_name_zh', 'product_name_cn',
  'generic_name', 'generic_name_zh', 'brands', 'quantity',
  'ingredients_text', 'ingredients_text_en', 'ingredients_text_zh', 'ingredients_text_cn',
  'nutriments', 'nutrition_data_per',
  'conservation_conditions', 'conservation_conditions_en', 'conservation_conditions_zh',
  'code', 'status'
].join(',')

/**
 * 同步查询的网页版：异步 fetch，调用方 await。
 * code 只保留数字；失败文案与 Android 一致（HTTP 失败可单独识别）。
 */
async function lookup(barcode: string, timeoutMs = 12_000): Promise<OpenFoodFactsOutcome> {
  const code = Array.from(barcode).filter((ch) => /\d/.test(ch)).join('')
  if (code.length < 8 || code.length > 14) return { kind: 'failed', barcode, message: '条码格式不正确' }
  const url = `https://world.openfoodfacts.org/api/v2/product/${code}.json?fields=${OFF_FIELDS}`
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeoutMs)
  try {
    const res = await fetch(url, {
      method: 'GET',
      headers: { Accept: 'application/json', 'User-Agent': 'NutriLens/1.3 (Android; barcode lookup; local-only)' },
      signal: controller.signal
    })
    const http = res.status
    const body = await res.text()
    if (http === 404) return { kind: 'notFound', barcode: code }
    if (http < 200 || http > 299) return { kind: 'failed', barcode: code, message: `查询失败（HTTP ${http}）` }
    if (body.trim() === '') return { kind: 'failed', barcode: code, message: '商品库返回为空' }
    return parseResponse(body, code)
  } catch (e) {
    const message = e instanceof Error && e.message !== '' ? e.message : '网络异常'
    return { kind: 'failed', barcode: code, message }
  } finally {
    clearTimeout(timer)
  }
}

function buildNutritionRows(n: JsonObject): AiLabelText.Row[] {
  const out: AiLabelText.Row[] = []
  const add = (key: string, offKeys: string[], scale = 1.0, unitOverride: string | null = null): void => {
    const def = NUTRIENTS[key]
    if (def === undefined) return
    let raw: number | null = null
    for (const k of offKeys) {
      const v = num(n[k])
      if (v !== null) {
        raw = v
        break
      }
    }
    if (raw === null) return
    const value = raw * scale
    if (Number.isNaN(value) || !Number.isFinite(value)) return
    const unit = unitOverride ?? def.unit
    out.push({ key, name: def.name, value: formatNumber(value), unit, nrv: '' })
  }
  // 能量优先千焦；没有再退到千卡×4.184
  const kj = num(n['energy-kj_100g']) ?? num(n['energy-kj'])
  const kcal = num(n['energy-kcal_100g']) ?? num(n['energy-kcal'])
  if (kj !== null) out.push({ key: 'energy', name: '能量', value: formatNumber(kj), unit: 'kJ', nrv: '' })
  else if (kcal !== null) out.push({ key: 'energy', name: '能量', value: formatNumber(kcal * 4.184), unit: 'kJ', nrv: '' })
  add('protein', ['proteins_100g', 'proteins'])
  add('fat', ['fat_100g', 'fat'])
  add('saturatedFat', ['saturated-fat_100g', 'saturated-fat'])
  add('transFat', ['trans-fat_100g', 'trans-fat'])
  add('carb', ['carbohydrates_100g', 'carbohydrates'])
  add('sugar', ['sugars_100g', 'sugars'])
  add('fiber', ['fiber_100g', 'fiber'])
  // OFF 钠单位是 g/100g，标签常用 mg
  add('sodium', ['sodium_100g', 'sodium'], 1000.0, 'mg')
  if (!out.some((it) => it.key === 'sodium')) {
    // 只有盐时按盐×400 估钠（g→mg）
    const salt = num(n['salt_100g'])
    if (salt !== null) out.push({ key: 'sodium', name: '钠', value: formatNumber(salt * 400.0), unit: 'mg', nrv: '' })
  }
  add('cholesterol', ['cholesterol_100g', 'cholesterol'])
  add('calcium', ['calcium_100g', 'calcium'], 1000.0, 'mg')
  add('iron', ['iron_100g', 'iron'], 1000.0, 'mg')
  add('potassium', ['potassium_100g', 'potassium'], 1000.0, 'mg')
  add('vitaminA', ['vitamin-a_100g', 'vitamin-a'], 1000000.0, 'μgRE')
  add('vitaminC', ['vitamin-c_100g', 'vitamin-c'], 1000.0, 'mg')
  add('vitaminD', ['vitamin-d_100g', 'vitamin-d'], 1000000.0, 'μg')
  return out
}

export const OpenFoodFacts = {
  parseResponse,
  lookup
}

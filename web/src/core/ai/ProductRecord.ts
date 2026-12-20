/* [INPUT]: 依赖 ./ProductInfo 的 ProductInfo 工厂、./AskQuestion 的 quoteJsonString 与 ./MiniJson 的 parse */
/* [OUTPUT]: 导出 ProductRecord 接口与同名工厂、encodeProductRecord(rec)、decodeProductRecord(json) */
/* [POS]: core/ai 的食品标签识别记录（history.rawText）序列化格式，对应 Android app/ai/ProductRecord.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { AskQuestions } from './AskQuestion'
import { MiniJson } from './MiniJson'
import { ProductInfo } from './ProductInfo'

/**
 * 一次「食品标签」识别记录在 history.rawText 里的序列化格式。
 * 同时保存营养表原文与配料原文，打开历史时无需再调用模型即可重建分析。
 * review 为「值不值得买」解读，可选；旧记录无此字段时视为尚未生成。
 */
export interface ProductRecord {
  product: ProductInfo
  nutritionText: string
  ingredientsRaw: string
  review: string | null
}

export function ProductRecord(init: {
  product: ProductInfo
  nutritionText: string
  ingredientsRaw: string
  review?: string | null
}): ProductRecord {
  return {
    product: init.product,
    nutritionText: init.nutritionText,
    ingredientsRaw: init.ingredientsRaw,
    review: init.review ?? null
  }
}

function encodeProductRecord(rec: ProductRecord): string {
  const q = AskQuestions.quoteJsonString
  let out = '{"product":{'
  out += '"name":' + q(rec.product.name) + ','
  out += '"manufacturer":' + q(rec.product.manufacturer) + ','
  out += '"standardCode":' + q(rec.product.standardCode) + ','
  out += '"netContent":' + q(rec.product.netContent) + ','
  out += '"shelfLife":' + q(rec.product.shelfLife) + ','
  out += '"storage":' + q(rec.product.storage)
  out += '},"nutritionText":' + q(rec.nutritionText)
  out += ',"ingredientsRaw":' + q(rec.ingredientsRaw)
  const r = (rec.review ?? '').trim()
  if (r !== '') out += ',"review":' + q(r)
  out += '}'
  return out
}

function decodeProductRecord(json: string): ProductRecord | null {
  let parsed: unknown
  try {
    parsed = MiniJson.parse(json)
  } catch {
    return null
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) return null
  const root = parsed as Record<string, unknown>
  const pRaw = root['product']
  const p =
    typeof pRaw === 'object' && pRaw !== null && !Array.isArray(pRaw) ? (pRaw as Record<string, unknown>) : {}
  const str = (k: string): string => (typeof p[k] === 'string' ? (p[k] as string) : '')
  const reviewRaw = root['review']
  const review = typeof reviewRaw === 'string' && reviewRaw.trim() !== '' ? reviewRaw.trim() : null
  return ProductRecord({
    product: ProductInfo({
      name: str('name'),
      manufacturer: str('manufacturer'),
      standardCode: str('standardCode'),
      netContent: str('netContent'),
      shelfLife: str('shelfLife'),
      storage: str('storage')
    }),
    nutritionText: typeof root['nutritionText'] === 'string' ? (root['nutritionText'] as string) : '',
    ingredientsRaw: typeof root['ingredientsRaw'] === 'string' ? (root['ingredientsRaw'] as string) : '',
    review
  })
}

export { encodeProductRecord, decodeProductRecord }

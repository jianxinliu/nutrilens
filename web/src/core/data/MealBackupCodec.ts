import type { MealEntity } from './Entities'

/**
 * 餐食记录的备份序列化（Android `MealBackupCodec` 的纯函数部分）。
 *
 * itemsJson 本身是一段 JSON 文本，必须正确转义；字段顺序与 Android 手写输出一致，
 * 便于同一份备份在两端之间往返。
 */
export const MEAL_TYPES = ['早餐', '午餐', '晚餐', '加餐'] as const
const MEAL_TYPE_SET: ReadonlySet<string> = new Set(MEAL_TYPES)

export type MealCodecFields = Pick<
  MealEntity,
  | 'eatenAt'
  | 'mealType'
  | 'itemsJson'
  | 'kcalMid'
  | 'proteinG'
  | 'fatG'
  | 'carbG'
  | 'fiberG'
  | 'sodiumMg'
  | 'source'
  | 'createdAt'
  | 'updatedAt'
>

/** 与 Android `AskQuestions.quoteJsonString` 一致的转义（控制字符用 \uXXXX，不用短转义）。 */
export function quoteJsonString(value: string): string {
  let out = '"'
  for (const ch of value) {
    const code = ch.charCodeAt(0)
    switch (ch) {
      case '"':
        out += '\\"'
        break
      case '\\':
        out += '\\\\'
        break
      case '\n':
        out += '\\n'
        break
      case '\r':
        out += '\\r'
        break
      case '\t':
        out += '\\t'
        break
      default:
        if (code < 0x20) out += `\\u${code.toString(16).padStart(4, '0')}`
        else out += ch
    }
  }
  return out + '"'
}

function formatNumber(value: number): string {
  if (Number.isInteger(value)) return String(Math.trunc(value))
  return String(value)
}

function appendNumber(parts: string[], key: string, value: number | null | undefined): void {
  if (value === null || value === undefined || !Number.isFinite(value)) return
  parts.push(`,${quoteJsonString(key)}:${formatNumber(value)}`)
}

function encode(meal: MealCodecFields, imageNameOrNames?: string | string[] | null): string {
  const rawNames = typeof imageNameOrNames === 'string' ? [imageNameOrNames] : (imageNameOrNames ?? [])
  const names = rawNames.map((n) => n.trim()).filter((n) => n.length > 0)
  const parts: string[] = ['{']
  parts.push(`"eatenAt":${meal.eatenAt}`)
  parts.push(`,"mealType":${quoteJsonString(meal.mealType)}`)
  parts.push(`,"itemsJson":${quoteJsonString(meal.itemsJson)}`)
  appendNumber(parts, 'kcalMid', meal.kcalMid)
  appendNumber(parts, 'proteinG', meal.proteinG)
  appendNumber(parts, 'fatG', meal.fatG)
  appendNumber(parts, 'carbG', meal.carbG)
  appendNumber(parts, 'fiberG', meal.fiberG)
  appendNumber(parts, 'sodiumMg', meal.sodiumMg)
  parts.push(`,"source":${quoteJsonString(meal.source)}`)
  parts.push(`,"createdAt":${meal.createdAt}`)
  parts.push(`,"updatedAt":${Math.max(meal.createdAt, meal.updatedAt)}`)
  // 兼容旧导入：保留首图 image；多图另写 images 数组。
  if (names.length > 0) parts.push(`,"image":${quoteJsonString(names[0])}`)
  if (names.length > 1) {
    parts.push(`,"images":[${names.map((n) => quoteJsonString(n)).join(',')}]`)
  }
  parts.push('}')
  return parts.join('')
}

function longOf(map: Record<string, unknown>, key: string, fallback: number): number {
  const value = map[key]
  if (typeof value !== 'number' || !Number.isFinite(value)) return fallback
  return Math.trunc(value)
}

function doubleOf(map: Record<string, unknown>, key: string): number | null {
  const value = map[key]
  if (typeof value !== 'number' || !Number.isFinite(value)) return null
  return value
}

/**
 * 解码单条餐食备份记录。`imagePath` 已经由调用方恢复成本地路径标识（可含多图换行）。
 * 默认 now 用 Date.now（原 Android 默认 System.currentTimeMillis）。
 */
function decode(json: string, imagePath: string | null, now: number = Date.now()): MealEntity {
  let parsed: unknown
  try {
    parsed = JSON.parse(json)
  } catch {
    throw new Error('餐食记录格式无效：不是合法 JSON')
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
    throw new Error('餐食记录格式无效：不是 JSON 对象')
  }
  const map = parsed as Record<string, unknown>
  const rawType = map.mealType
  const mealType = typeof rawType === 'string' && MEAL_TYPE_SET.has(rawType) ? rawType : '加餐'
  const createdAt = longOf(map, 'createdAt', now)
  const updatedAt = Math.max(createdAt, longOf(map, 'updatedAt', createdAt))
  const rawItems = map.itemsJson
  const rawSource = map.source
  return {
    id: 0,
    eatenAt: longOf(map, 'eatenAt', createdAt),
    mealType,
    imagePath,
    itemsJson: typeof rawItems === 'string' ? rawItems : '{"items":[]}',
    kcalMid: doubleOf(map, 'kcalMid'),
    proteinG: doubleOf(map, 'proteinG'),
    fatG: doubleOf(map, 'fatG'),
    carbG: doubleOf(map, 'carbG'),
    fiberG: doubleOf(map, 'fiberG'),
    sodiumMg: doubleOf(map, 'sodiumMg'),
    source: typeof rawSource === 'string' ? rawSource : 'backup',
    createdAt,
    updatedAt
  }
}

export const MealBackupCodec = {
  MEAL_TYPES,
  encode,
  decode,
  quoteJsonString
}

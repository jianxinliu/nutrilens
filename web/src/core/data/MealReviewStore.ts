/**
 * 一条已生成的点评：文本、生成时的缓存键和生成时间。
 * Android 把点评写成 filesDir/meal_reviews 下的文本文件（`签名\n生成时间\n正文`）；
 * Web 端把同样的语义存进 `snapshots.reviews` 的 JSON 快照，随其它数据一起原子落盘。
 */
export interface StoredReview {
  text: string
  signature: string
  createdAt: number
}

export const MEAL_REVIEW_PREFIX = 'meal_'
export const DAY_REVIEW_PREFIX = 'day_'
export const DAY_REVIEW_FILE_PATTERN = /^day_[0-9A-Za-z_-]{1,32}$/

function isValidStoredReview(value: unknown): value is StoredReview {
  if (typeof value !== 'object' || value === null) return false
  const v = value as Partial<StoredReview>
  return (
    typeof v.text === 'string' &&
    v.text.trim().length > 0 &&
    typeof v.signature === 'string' &&
    typeof v.createdAt === 'number' &&
    Number.isFinite(v.createdAt)
  )
}

function copyReview(review: StoredReview): StoredReview {
  return { text: review.text, signature: review.signature, createdAt: review.createdAt }
}

/**
 * 餐食点评的本地缓存。
 *
 * 点评是「可由记录重新生成」的派生数据，缓存键不一致时视为过期，重新生成即可。
 * `meal_<id>` 与 `day_<dateKey>` 两种键与 Android 文件名一致（不含 `.txt`）。
 * 所有方法同步读写内存状态；持久化由 AppDatabase 的防抖快照负责。
 */
export class MealReviewStore {
  private readonly records: Record<string, StoredReview> = {}
  private persistenceHook: (() => void) | null = null

  constructor(initial?: Record<string, StoredReview>) {
    if (initial) this.replaceAll(initial)
  }

  /** 由 AppDatabase 绑定；此处不直接触碰 IndexedDB，便于单测独立使用。 */
  bindPersistence(hook: (() => void) | null): void {
    this.persistenceHook = hook
  }

  loadMeal(mealId: number, signature: string | null = null): StoredReview | null {
    return this.load(`${MEAL_REVIEW_PREFIX}${mealId}`, signature)
  }

  saveMeal(mealId: number, review: StoredReview): void {
    this.write(`${MEAL_REVIEW_PREFIX}${mealId}`, review)
  }

  deleteMeal(mealId: number): void {
    this.remove(`${MEAL_REVIEW_PREFIX}${mealId}`)
  }

  loadDay(dateKey: string, signature: string | null = null): StoredReview | null {
    return this.load(`${DAY_REVIEW_PREFIX}${dateKey}`, signature)
  }

  saveDay(dateKey: string, review: StoredReview): void {
    this.write(`${DAY_REVIEW_PREFIX}${dateKey}`, review)
  }

  deleteDay(dateKey: string): void {
    this.remove(`${DAY_REVIEW_PREFIX}${dateKey}`)
  }

  /** 全部按天点评（日期键 → 内容），供备份导出使用；不含单餐点评，与 Android 一致。 */
  allDays(): Record<string, StoredReview> {
    const out: Record<string, StoredReview> = {}
    for (const [key, review] of Object.entries(this.records)) {
      if (!key.startsWith(DAY_REVIEW_PREFIX)) continue
      out[key.slice(DAY_REVIEW_PREFIX.length)] = copyReview(review)
    }
    return out
  }

  /** 全部点评（包含单餐点评），仅用于快照读写。 */
  toRecord(): Record<string, StoredReview> {
    const out: Record<string, StoredReview> = {}
    for (const [key, review] of Object.entries(this.records)) out[key] = copyReview(review)
    return out
  }

  /** 用快照内容替换当前全部点评；缺换行/时间非法/正文空白的条目与 Android 读文件一致地跳过。 */
  replaceAll(records: Record<string, StoredReview>): void {
    for (const key of Object.keys(this.records)) delete this.records[key]
    for (const [key, review] of Object.entries(records ?? {})) {
      if (!isValidStoredReview(review)) continue
      this.records[key] = copyReview(review)
    }
  }

  clear(): void {
    const had = Object.keys(this.records).length > 0
    for (const key of Object.keys(this.records)) delete this.records[key]
    if (had) this.persistenceHook?.()
  }

  private load(key: string, signature: string | null): StoredReview | null {
    const stored = this.records[key]
    if (!stored) return null
    if (stored.text.trim().length === 0) return null
    if (!Number.isFinite(stored.createdAt)) return null
    if (signature !== null && stored.signature !== signature) return null
    return copyReview(stored)
  }

  private write(key: string, review: StoredReview): void {
    // 与 Android 一样只校验正文；签名/时间由调用方给出。
    if (review.text.trim().length === 0) throw new Error('AI 点评内容不能为空')
    this.records[key] = copyReview(review)
    this.persistenceHook?.()
  }

  private remove(key: string): void {
    if (key in this.records) {
      delete this.records[key]
      this.persistenceHook?.()
    } else {
      // Android 对不存在的文件 delete() 返回 false 且不报错；仍然通知一次，保持落盘逻辑简单。
      this.persistenceHook?.()
    }
  }
}

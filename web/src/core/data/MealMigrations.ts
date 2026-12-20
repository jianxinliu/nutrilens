/**
 * Android Room 迁移的 Web 等价物。
 *
 * Web 端没有 SQLite 表结构：IndexedDB 存的是整份 JSON 快照（`snapshots/main`），
 * 旧快照等价于「旧 Room 版本」的数据。真正需要数据变换的迁移只有一处：
 * Android 13→14 给 meal 加 `updatedAt`（默认 0，回填为 `createdAt`）。
 * 其余迁移只加表/加列：TS 实体把新字段当可选并在 DAO 读取/插入时补默认值，
 * 缺列的空值语义由 `normalizeSnapshot` 与各 DAO 的 normalize 函数保证。
 *
 * 打开数据库时同 `AppDatabase.open()` → `normalizeSnapshot` 执行本回填，
 * 结果在下次写操作后随快照落盘，等价于 Room 的 onUpgrade。
 */
export const MEAL_MIGRATION_BACKFILL_UPDATED_AT = true

/**
 * 13→14：把旧餐食记录的 `updatedAt` 回填成 `createdAt`（原地修改）。
 * 已有的 `updatedAt`（有限数字且非 0）保持不动；返回被改写的条数。
 */
export function backfillMealUpdatedAt(meals: Array<Record<string, unknown>>): number {
  let changed = 0
  for (const meal of meals) {
    const updated = meal.updatedAt
    if (typeof updated === 'number' && Number.isFinite(updated) && updated !== 0) continue
    const created = typeof meal.createdAt === 'number' && Number.isFinite(meal.createdAt) ? meal.createdAt : 0
    if (updated !== created) {
      meal.updatedAt = created
      changed++
    }
  }
  return changed
}

/**
 * 旧快照上一次性补齐其它「加列」迁移的缺省值（不改写已有值）：
 * - history.isSample（8→9）缺省 false（旧数字 0/1 归一为布尔）；history.source（12→13）缺省 ''。
 * - consult_session.pinned（10→11）缺省 false。
 * - meal 由 backfillMealUpdatedAt 处理。
 * 这里只做非破坏性的字段存在性补齐；真正写库时各 DAO 的 normalize 还会补默认值。
 */
export function backfillSnapshotTables(tables: Record<string, Array<Record<string, unknown>>>): number {
  let changed = backfillMealUpdatedAt(tables.meal ?? [])
  for (const h of tables.history ?? []) {
    if (h.isSample === undefined) {
      h.isSample = false
      changed++
    } else if (typeof h.isSample === 'number') {
      h.isSample = Math.trunc(h.isSample) !== 0
      changed++
    }
    if (h.source === undefined) {
      h.source = ''
      changed++
    }
  }
  for (const c of tables.consult_session ?? []) {
    if (c.pinned === undefined) {
      c.pinned = false
      changed++
    }
  }
  return changed
}

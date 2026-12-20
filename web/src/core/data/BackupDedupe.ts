import type {
  AiUsageEntity,
  ConsultSessionEntity,
  HistoryEntity,
  MealEntity,
  MemoryEntity,
  WaterEntity
} from './Entities'

/**
 * 备份导入与本地清理用的去重键。
 *
 * 覆盖安装后再「追加导入」会把同一条记录写两遍；按内容指纹跳过/删除重复，
 * 保留 id 更小（通常是先写入）的那条。不看 imagePath：恢复时图片会换新路径。
 */
const NUL = '\u0000'

function firstFoodName(itemsJson: string): string {
  const marker = '"name":'
  const at = itemsJson.indexOf(marker)
  if (at < 0) return ''
  const start = at + marker.length
  if (start >= itemsJson.length || itemsJson[start] !== '"') return ''
  const end = itemsJson.indexOf('"', start + 1)
  if (end <= start) return ''
  return itemsJson.slice(start + 1, end).trim()
}

function duplicateIds<T>(records: T[], keyOf: (record: T) => string, idOf: (record: T) => number): number[] {
  const groups = new Map<string, T[]>()
  for (const record of records) {
    const key = keyOf(record)
    const group = groups.get(key)
    if (group) group.push(record)
    else groups.set(key, [record])
  }
  const out: number[] = []
  for (const group of groups.values()) {
    if (group.length <= 1) continue
    const sorted = [...group].sort((a, b) => idOf(a) - idOf(b))
    for (const dup of sorted.slice(1)) out.push(idOf(dup))
  }
  return out
}

export const BackupDedupe = {
  historyKey(createdAt: number, kind: string, title: string, rawText: string): string {
    return `${createdAt}${NUL}${kind}${NUL}${title}${NUL}${rawText}`
  },

  historyKeyOf(entity: Pick<HistoryEntity, 'createdAt' | 'kind' | 'title' | 'rawText'>): string {
    return BackupDedupe.historyKey(entity.createdAt, entity.kind, entity.title, entity.rawText)
  },

  /** 示例记录的内容键：新设备首次启动会自己播入同样的示例（生成时间不同）。 */
  sampleHistoryKey(kind: string, title: string, rawText: string): string {
    return `sample${NUL}${kind}${NUL}${title}${NUL}${rawText}`
  },

  mealKey(eatenAt: number, mealType: string, itemsJson: string): string {
    return `${eatenAt}${NUL}${mealType}${NUL}${itemsJson}`
  },

  mealKeyOf(entity: Pick<MealEntity, 'eatenAt' | 'mealType' | 'itemsJson'>): string {
    return BackupDedupe.mealKey(entity.eatenAt, entity.mealType, entity.itemsJson)
  },

  /** 餐食稳定身份键：同一条记录改过内容后仍能对上；带首项食物名避免把同餐次的两次记录合并。 */
  mealIdentityKey(createdAt: number, eatenAt: number, mealType: string, firstFood: string): string {
    return `${createdAt}${NUL}${eatenAt}${NUL}${mealType}${NUL}${firstFood}`
  },

  mealIdentityKeyOf(entity: Pick<MealEntity, 'createdAt' | 'eatenAt' | 'mealType' | 'itemsJson'>): string {
    return BackupDedupe.mealIdentityKey(entity.createdAt, entity.eatenAt, entity.mealType, firstFoodName(entity.itemsJson))
  },

  /** 身份键只取第一项食物名；与 Android 一样用朴素的标记查找。 */
  firstFoodName,

  /** 与本地 findSimilar 一致：同分类同内容（trim 后）视为一条。 */
  memoryKey(category: string, content: string): string {
    return `${category}${NUL}${content.trim()}`
  },

  memoryKeyOf(entity: Pick<MemoryEntity, 'category' | 'content'>): string {
    return BackupDedupe.memoryKey(entity.category, entity.content)
  },

  consultKey(createdAt: number, title: string, messagesJson: string): string {
    return `${createdAt}${NUL}${title}${NUL}${messagesJson}`
  },

  consultKeyOf(entity: Pick<ConsultSessionEntity, 'createdAt' | 'title' | 'messagesJson'>): string {
    return BackupDedupe.consultKey(entity.createdAt, entity.title, entity.messagesJson)
  },

  /** 一次 AI 调用：同一时刻、同一用途、同一调用次数视为同一条。 */
  usageKey(createdAt: number, purpose: string, requests: number): string {
    return `${createdAt}${NUL}${purpose}${NUL}${requests}`
  },

  usageKeyOf(entity: Pick<AiUsageEntity, 'createdAt' | 'purpose' | 'requests'>): string {
    return BackupDedupe.usageKey(entity.createdAt, entity.purpose, entity.requests)
  },

  waterKey(at: number, ml: number): string {
    return `${at}${NUL}${ml}`
  },

  waterKeyOf(entity: Pick<WaterEntity, 'at' | 'ml'>): string {
    return BackupDedupe.waterKey(entity.at, entity.ml)
  },

  /** 示例记录按内容去重：同一份示例只留一条，不看生成时间。 */
  duplicateHistoryIds(records: HistoryEntity[]): number[] {
    return duplicateIds(
      records,
      (h) => (h.isSample ? BackupDedupe.sampleHistoryKey(h.kind, h.title, h.rawText) : BackupDedupe.historyKeyOf(h)),
      (h) => h.id
    )
  },

  duplicateMealIds(records: MealEntity[]): number[] {
    return duplicateIds(records, BackupDedupe.mealKeyOf, (m) => m.id)
  },

  duplicateMemoryIds(records: MemoryEntity[]): number[] {
    return duplicateIds(records, BackupDedupe.memoryKeyOf, (m) => m.id)
  },

  duplicateConsultIds(records: ConsultSessionEntity[]): number[] {
    return duplicateIds(records, BackupDedupe.consultKeyOf, (c) => c.id)
  },

  duplicateWaterIds(records: WaterEntity[]): number[] {
    return duplicateIds(records, BackupDedupe.waterKeyOf, (w) => w.id)
  }
}

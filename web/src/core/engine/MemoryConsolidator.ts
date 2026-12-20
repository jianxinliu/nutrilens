/**
 * 记忆整理（去重合并 / 冲突提示 / 过期归档）的纯函数实现。
 *
 * 设计为无副作用、无系统时间依赖：所有判断所需的时间一律由调用方通过参数传入，
 * 便于单测与「同一时刻多次整理结果一致」。只负责产出整理计划（MemoryConsolidatorPlan），
 * 真正的删除 / 归档 / 内容改写由 app 层按计划执行。
 */

import { MemoryCategory } from './Memory'

/** 一条持久化的记忆记录（整理器的输入视图）。 */
export interface MemoryRecord {
  id: number
  category: string
  content: string
  firstSeenAt: number
  lastSeenAt: number
  mentions: number
}

/** 合并一组：保留 keepId，删除 dropIds，内容取最完整的。 */
export interface MemoryConsolidatorMerge {
  keepId: number
  dropIds: number[]
  content: string
  mentions: number
  lastSeenAt: number
}

/** 整理计划。 */
export interface MemoryConsolidatorPlan {
  merges: MemoryConsolidatorMerge[] // 需要合并的组
  archiveIds: number[] // 需要归档（不删除）的记忆
  /** id -> 需要在内容后追加的提示（内容已截断到 80 字内） */
  conflictNotes: Map<number, string>
  readonly changed: boolean
  /** 整理后仍有效的条数 = 输入数 - 合并删除数 - 归档数 */
  survivedCount(total: number): number
}

export const STALE_DAYS = 90
export const MAX_CONTENT_CHARS = 80

const MILLIS_PER_DAY = 86_400_000
const MIN_VERSION_KEY_CHARS = 3

const MEDICATION_WORDS = ['药', '服用', '注射']

/** 数字用来区分对象而不是表示数量：B12、第2胎、3号楼、1型。 */
const IDENTIFYING_NUMBER = /[A-Za-z第][ \t\n\x0b\f\r]*\d|\d[ \t\n\x0b\f\r]*[型号期级册楼]/

/** 永不归档的分类：健康、过敏、身体阶段必须 100% 保留。 */
const NEVER_ARCHIVE = new Set<string>([
  MemoryCategory.PROFILE,
  MemoryCategory.HEALTH,
  MemoryCategory.ALLERGY,
  MemoryCategory.STAGE
])

/** 需要做「否定 vs 肯定」冲突检测的分类。 */
const CONFLICT_CATEGORIES = new Set<string>([
  MemoryCategory.DIET,
  MemoryCategory.GOAL,
  MemoryCategory.HEALTH
])

/** 否定词前缀集合。按长度降序排列，尽量先剥离更长的否定词。 */
const NEGATION_PREFIXES = ['不能', '不要', '不吃', '不喝', '避免', '不', '别', '勿', '无', '忌']

function plan(records: MemoryRecord[], now: number, staleDays: number = STALE_DAYS): MemoryConsolidatorPlan {
  if (records.length === 0) {
    return createPlan([], [], new Map())
  }

  const n = records.length
  const normalized = records.map((record) => normalize(record.content))

  // ---- 1) 同分类内按「归一化键相同 / 包含（被包含者 >= 3 字）」合并成组 ----
  const parent = Array.from({ length: n }, (_, i) => i)
  const find = (x: number): number => {
    let root = x
    while (parent[root] !== root) root = parent[root]
    let cur = x
    while (parent[cur] !== cur) {
      const next = parent[cur]
      parent[cur] = root
      cur = next
    }
    return root
  }
  const union = (a: number, b: number): void => {
    const ra = find(a)
    const rb = find(b)
    if (ra !== rb) parent[rb] = ra
  }

  // 按分类分桶，只在同分类内两两比较。
  const byCategory = new Map<string, number[]>()
  records.forEach((record, index) => {
    const bucket = byCategory.get(record.category)
    if (bucket === undefined) byCategory.set(record.category, [index])
    else bucket.push(index)
  })

  for (const indices of byCategory.values()) {
    for (let i = 0; i < indices.length; i++) {
      for (let j = i + 1; j < indices.length; j++) {
        const a = indices[i]
        const b = indices[j]
        const na = normalized[a]
        const nb = normalized[b]
        if (na.length === 0 || nb.length === 0) continue
        // 相反说法（吃牛肉 / 不吃牛肉）在字面上互为包含，若在此合并，
        // 后续冲突检测就再也看不到这对矛盾，因此合并阶段直接跳过。
        if (isOpposite(na, nb)) continue
        if (na === nb) {
          union(a, b)
        } else if (na.length >= nb.length && na.includes(nb) && nb.length >= 3) {
          union(a, b)
        } else if (nb.length >= na.length && nb.includes(na) && na.length >= 3) {
          union(a, b)
        }
      }
    }
  }

  const groups = new Map<number, number[]>()
  for (let idx = 0; idx < n; idx++) {
    const root = find(idx)
    const group = groups.get(root)
    if (group === undefined) groups.set(root, [idx])
    else group.push(idx)
  }

  // ---- 2) 为每个规模 >= 2 的组产出 Merge ----
  const merges: MemoryConsolidatorMerge[] = []
  const mergedIndices = new Set<number>() // 参与了合并（保留或删除）的下标
  for (const group of groups.values()) {
    if (group.length < 2) continue
    for (const idx of group) mergedIndices.add(idx)

    const keepIdx = pickKeepIndex(records, group)
    const longestIdx = pickLongestContentIndex(records, group)

    const keepId = records[keepIdx].id
    const dropIds = group
      .filter((idx) => idx !== keepIdx)
      .map((idx) => records[idx].id)
      .sort((a, b) => a - b)

    merges.push({
      keepId,
      dropIds,
      content: truncate(records[longestIdx].content, MAX_CONTENT_CHARS),
      mentions: group.reduce((sum, idx) => sum + records[idx].mentions, 0),
      lastSeenAt: group.reduce((max, idx) => Math.max(max, records[idx].lastSeenAt), -Infinity)
    })
  }
  merges.sort((a, b) => a.keepId - b.keepId)

  // 被合并删掉的下标：不再参与冲突提示，也不参与归档。
  const droppedIndices = new Set<number>()
  for (const group of groups.values()) {
    if (group.length < 2) continue
    const keepIdx = pickKeepIndex(records, group)
    for (const idx of group) {
      if (idx !== keepIdx) droppedIndices.add(idx)
    }
  }

  // ---- 2.5) 同一事实的数字更新：较旧的版本归档 ----
  const supersededIndices = findSuperseded(records, mergedIndices)

  // ---- 3) 冲突提示：同分类 DIET/GOAL/HEALTH，否定 vs 肯定同一短语 ----
  const conflictNotes = new Map<number, string>()
  const conflictPartners = new Map<number, number[]>()
  for (const indices of byCategory.values()) {
    // 仅取未被合并删掉、且分类需要检测的记录。
    const eligible = indices.filter(
      (idx) =>
        !droppedIndices.has(idx) &&
        !supersededIndices.has(idx) &&
        CONFLICT_CATEGORIES.has(records[idx].category) &&
        normalized[idx].length > 0
    )
    for (let i = 0; i < eligible.length; i++) {
      for (let j = i + 1; j < eligible.length; j++) {
        const a = eligible[i]
        const b = eligible[j]
        if (isOpposite(normalized[a], normalized[b])) {
          const aPartners = conflictPartners.get(a)
          if (aPartners === undefined) conflictPartners.set(a, [b])
          else aPartners.push(b)
          const bPartners = conflictPartners.get(b)
          if (bPartners === undefined) conflictPartners.set(b, [a])
          else bPartners.push(a)
        }
      }
    }
  }
  // 按 id 升序输出，保证稳定。
  const orderedIds = [...conflictPartners.keys()].sort((a, b) => records[a].id - records[b].id)
  for (const idx of orderedIds) {
    const own = records[idx]
    const others = [...conflictPartners.get(idx)!].sort((a, b) => records[a].id - records[b].id)
    let sb = own.content
    for (const otherIdx of others) {
      sb += `（与记忆「${records[otherIdx].content}」说法相反，请确认）`
    }
    conflictNotes.set(own.id, truncate(sb, MAX_CONTENT_CHARS))
  }

  // ---- 4) 归档：mentions <= 1 且过期，且非健康/过敏/阶段、未参与合并 ----
  const archiveIds: number[] = []
  for (const idx of supersededIndices) archiveIds.push(records[idx].id)
  const staleMillis = staleDays * MILLIS_PER_DAY
  records.forEach((record, index) => {
    if (mergedIndices.has(index) || supersededIndices.has(index)) return
    if (NEVER_ARCHIVE.has(record.category)) return
    if (record.mentions >= 2) return
    if (now - record.lastSeenAt > staleMillis) {
      archiveIds.push(record.id)
    }
  })
  archiveIds.sort((a, b) => a - b)

  return createPlan(merges, archiveIds, conflictNotes)
}

function createPlan(
  merges: MemoryConsolidatorMerge[],
  archiveIds: number[],
  conflictNotes: Map<number, string>
): MemoryConsolidatorPlan {
  return {
    merges,
    archiveIds,
    conflictNotes,
    get changed(): boolean {
      return merges.length > 0 || archiveIds.length > 0 || conflictNotes.size > 0
    },
    survivedCount(total: number): number {
      return total - merges.reduce((sum, merge) => sum + merge.dropIds.length, 0) - archiveIds.length
    }
  }
}

/**
 * 同分类内去掉数字后文字完全相同的记忆，视为同一事实的新旧版本，返回其中较旧者的下标。
 * 以下情况无法确定是不是同一事实，保持原样：永不归档的分类、参与了合并的记录、
 * 数字是名称或序号的一部分、用药记录（不同时间点可以同时成立）、记录时间相同。
 */
function findSuperseded(records: MemoryRecord[], excluded: Set<number>): Set<number> {
  const versions = new Map<string, Map<string, number[]>>()
  for (let index = 0; index < records.length; index++) {
    if (excluded.has(index)) continue
    const record = records[index]
    if (NEVER_ARCHIVE.has(record.category)) continue
    const key = versionKey(record.content)
    if (key === null) continue
    let byKey = versions.get(record.category)
    if (byKey === undefined) {
      byKey = new Map()
      versions.set(record.category, byKey)
    }
    const indices = byKey.get(key)
    if (indices === undefined) byKey.set(key, [index])
    else indices.push(index)
  }
  const superseded = new Set<number>()
  for (const byKey of versions.values()) {
    for (const indices of byKey.values()) {
      let newest = records[indices[0]].lastSeenAt
      for (const idx of indices) {
        if (records[idx].lastSeenAt > newest) newest = records[idx].lastSeenAt
      }
      for (const idx of indices) {
        if (records[idx].lastSeenAt < newest) superseded.add(idx)
      }
    }
  }
  return superseded
}

/**
 * 永不归档的分类里，去掉数字后文字相同、内容却不同的记忆：多半是同一件事的新旧说法。
 * 这几类不自动取舍，只找出来交给用户选。每组至少两条，组内与各组之间都按最近提及从新到旧；
 * 内容完全相同的重复项由 plan 的合并处理，这里只留最近的一条。
 */
function versionConflicts(records: MemoryRecord[]): MemoryRecord[][] {
  const index = new Map<string, Map<string, MemoryRecord[]>>()
  // Kotlin groupBy 的 LinkedHashMap 按 Pair(分类, 版本键) 首次出现的顺序列出各组。
  const groups: MemoryRecord[][] = []
  for (const record of records) {
    if (!NEVER_ARCHIVE.has(record.category)) continue
    const key = versionKey(record.content)
    if (key === null) continue
    let byKey = index.get(record.category)
    if (byKey === undefined) {
      byKey = new Map()
      index.set(record.category, byKey)
    }
    let group = byKey.get(key)
    if (group === undefined) {
      group = []
      byKey.set(key, group)
      groups.push(group)
    }
    group.push(record)
  }
  const result: MemoryRecord[][] = []
  for (const group of groups) {
    const sorted = [...group].sort(
      (a, b) => b.lastSeenAt - a.lastSeenAt || b.id - a.id
    )
    const seen = new Set<string>()
    const distinctRecords: MemoryRecord[] = []
    for (const record of sorted) {
      const key = normalize(record.content)
      if (!seen.has(key)) {
        seen.add(key)
        distinctRecords.push(record)
      }
    }
    if (distinctRecords.length >= 2) result.push(distinctRecords)
  }
  result.sort(
    (a, b) => b[0].lastSeenAt - a[0].lastSeenAt || b[0].id - a[0].id
  )
  return result
}

/** 去掉数字、标点和空白后的文本；不适合按版本比较时返回 null。 */
function versionKey(content: string): string | null {
  if (!hasDigit(content)) return null
  if (MEDICATION_WORDS.some((word) => content.includes(word))) return null
  if (IDENTIFYING_NUMBER.test(content)) return null
  const key = filterOutDigits(normalize(content))
  return key.length >= MIN_VERSION_KEY_CHARS ? key : null
}

/** 保留规则：mentions 最多 → 内容最长 → lastSeenAt 最新 → id 最小（保证稳定）。 */
function pickKeepIndex(records: MemoryRecord[], group: number[]): number {
  let keep = group[0]
  for (const idx of group) {
    if (idx === keep) continue
    const a = records[idx]
    const b = records[keep]
    let better: boolean
    if (a.mentions !== b.mentions) better = a.mentions > b.mentions
    else if (a.content.length !== b.content.length) better = a.content.length > b.content.length
    else if (a.lastSeenAt !== b.lastSeenAt) better = a.lastSeenAt > b.lastSeenAt
    else better = a.id < b.id
    if (better) keep = idx
  }
  return keep
}

/** 合并内容取组内最长的一条；长度相同取 id 最小者，保证稳定。 */
function pickLongestContentIndex(records: MemoryRecord[], group: number[]): number {
  let longest = group[0]
  for (const idx of group) {
    if (idx === longest) continue
    const a = records[idx]
    const b = records[longest]
    if (
      a.content.length > b.content.length ||
      (a.content.length === b.content.length && a.id < b.id)
    ) {
      longest = idx
    }
  }
  return longest
}

const LETTER_OR_DIGIT = /[\p{L}\p{Nd}]/u
const DIGIT = /\p{Nd}/u

/**
 * 归一化比较键：去掉空白与常见标点，英文转小写，只保留中文、字母与数字。
 * Char.isLetterOrDigit 对中文字符返回 true，因此中文会被保留。
 */
function normalize(text: string): string {
  let sb = ''
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (LETTER_OR_DIGIT.test(ch)) sb += lowerChar(ch)
  }
  return sb
}

/** 对应 Kotlin lowercaseChar 的简单映射；U+0130 在 JS toLowerCase 中会展开成两个码点。 */
function lowerChar(ch: string): string {
  const lower = ch.toLowerCase()
  if (lower.length === 1) return lower
  if (ch === '\u0130') return 'i'
  return lower.charAt(0)
}

function hasDigit(text: string): boolean {
  for (let i = 0; i < text.length; i++) {
    if (DIGIT.test(text[i])) return true
  }
  return false
}

function filterOutDigits(text: string): string {
  let sb = ''
  for (let i = 0; i < text.length; i++) {
    const ch = text[i]
    if (!DIGIT.test(ch)) sb += ch
  }
  return sb
}

/**
 * 判断两条归一化内容是否「否定 vs 肯定」同一短语：
 * 一条去掉否定前缀后与另一条完全相同，且一条有否定词、另一条没有。
 */
function isOpposite(a: string, b: string): boolean {
  const aNeg = hasNegationPrefix(a)
  const bNeg = hasNegationPrefix(b)
  if (aNeg === bNeg) return false
  return aNeg ? negationStrippedKeys(a).has(b) : negationStrippedKeys(b).has(a)
}

function hasNegationPrefix(text: string): boolean {
  return NEGATION_PREFIXES.some((prefix) => text.startsWith(prefix) && text.length > prefix.length)
}

/** 去掉任一否定前缀后剩下的归一化短语（可能多个，因为否定词存在前缀包含关系）。 */
function negationStrippedKeys(text: string): Set<string> {
  const keys = new Set<string>()
  for (const prefix of NEGATION_PREFIXES) {
    if (text.startsWith(prefix) && text.length > prefix.length) {
      keys.add(text.substring(prefix.length))
    }
  }
  return keys
}

function truncate(text: string, max: number): string {
  return text.length <= max ? text : text.substring(0, max)
}

export const MemoryConsolidator = {
  STALE_DAYS,
  MAX_CONTENT_CHARS,
  plan,
  versionConflicts
}

import { AdvisorKnowledgeData } from './AdvisorKnowledgeData'

/**
 * 咨询顾问本地知识库：饮食流派、健康生活方式、《中国居民膳食指南》等公开要点。
 *
 * 设计目标：模型回答这些话题时先查本地条目，再决定是否联网；条目带出处与证据强弱，
 * 避免只靠提示词自称「全能」。内容为面向消费者的摘要，不是标准全文，也不做疾病诊断。
 */
export enum AdvisorTopicKind {
  /** 饮食流派 / 模式。 */
  DIET_SCHOOL = 'DIET_SCHOOL',
  /** 睡眠、运动、压力、饮水、节律、习惯等。 */
  LIFESTYLE = 'LIFESTYLE',
  /** 公开膳食指南 / 权威建议摘录。 */
  GUIDELINE = 'GUIDELINE',
  /** 高频实操问答（早餐、外卖、代餐等）。 */
  FAQ = 'FAQ'
}

export interface AdvisorKnowledgeEntry {
  id: string
  kind: AdvisorTopicKind
  /** 展示名。 */
  title: string
  /** 检索别名与常见叫法。 */
  aliases: string[]
  /** 一句话结论。 */
  summary: string
  /** 原理 / 核心做法，2–5 条。 */
  principles: string[]
  /** 更适合谁。 */
  whoFits: string[]
  /** 风险、不适用或需谨慎之处。 */
  risks: string[]
  /** 可执行落地建议。 */
  howToPractice: string[]
  /** 证据强弱与口径说明（中性）。 */
  evidence: string
  /** 公开出处，便于模型写 sources / 用户核对。 */
  sources: string[]
  /** 相关条目 id。 */
  related: string[]
}

const KIND_LABELS: Record<AdvisorTopicKind, string> = {
  [AdvisorTopicKind.DIET_SCHOOL]: '饮食流派',
  [AdvisorTopicKind.LIFESTYLE]: '生活方式',
  [AdvisorTopicKind.GUIDELINE]: '指南要点',
  [AdvisorTopicKind.FAQ]: '常见问答'
}

const all: AdvisorKnowledgeEntry[] = AdvisorKnowledgeData.all

function kindLabel(kind: AdvisorTopicKind): string {
  return KIND_LABELS[kind]
}

function tokenize(q: string): string[] {
  const parts = q
    .toLowerCase()
    // Kotlin/Java 的 \s 只含 ASCII 空白（不含全角空格等 Unicode 空白），这里显式写出同一集合。
    .split(/[ \t\n\v\f\r,，、/|；;]+/)
    .map((it) => it.trim())
    .filter((it) => it.length >= 2)
  const distinct: string[] = []
  for (const t of [...parts, q.trim()]) {
    if (!distinct.includes(t)) distinct.push(t)
  }
  return distinct
}

function score(e: AdvisorKnowledgeEntry, raw: string, tokens: string[]): number {
  let s = 0
  const title = e.title
  const rawLower = raw.toLowerCase()
  const titleLower = title.toLowerCase()
  if (titleLower === rawLower) s += 120
  if (titleLower.includes(rawLower) || rawLower.includes(titleLower)) s += 90
  for (const a of e.aliases) {
    const aLower = a.toLowerCase()
    if (aLower === rawLower) s += 110
    else if (aLower.includes(rawLower) || rawLower.includes(aLower)) s += 80
  }
  for (const t of tokens) {
    const tLower = t.toLowerCase()
    if (titleLower.includes(tLower)) s += 40
    if (e.aliases.some((it) => it.toLowerCase().includes(tLower))) s += 35
    if (e.summary.toLowerCase().includes(tLower)) s += 12
    if (e.principles.some((it) => it.toLowerCase().includes(tLower))) s += 8
    if (e.howToPractice.some((it) => it.toLowerCase().includes(tLower))) s += 6
  }
  if (s === 0) return 0
  // 轻微微偏置，避免生活方式噪音压过流派/指南
  switch (e.kind) {
    case AdvisorTopicKind.GUIDELINE:
      s += 3
      break
    case AdvisorTopicKind.DIET_SCHOOL:
      s += 2
      break
    case AdvisorTopicKind.FAQ:
      s += 1
      break
    case AdvisorTopicKind.LIFESTYLE:
      break
  }
  return s
}

function compareStrings(a: string, b: string): number {
  return a < b ? -1 : a > b ? 1 : 0
}

function byId(id: string): AdvisorKnowledgeEntry | null {
  const target = id.trim().toLowerCase()
  return all.find((it) => it.id.toLowerCase() === target) ?? null
}

function byKind(kind: AdvisorTopicKind): AdvisorKnowledgeEntry[] {
  return all.filter((it) => it.kind === kind)
}

/**
 * 关键词检索：标题 / 别名 / 摘要 / 原理命中；同分时流派与指南略优先于生活方式细节。
 */
function search(query: string, limit = 3): AdvisorKnowledgeEntry[] {
  const q = query.trim()
  if (q.length === 0) {
    if (limit < 0) throw new RangeError(`Requested element count ${limit} is less than zero.`)
    return all.slice(0, limit)
  }
  const tokens = tokenize(q)
  return all
    .map((e) => ({ e, score: score(e, q, tokens) }))
    .filter((it) => it.score > 0)
    .sort((a, b) => b.score - a.score || compareStrings(a.e.id, b.e.id))
    .slice(0, Math.max(limit, 1))
    .map((it) => it.e)
}

/** 给系统提示注入的短目录，提醒模型有哪些本地条目可查。 */
function catalogDigest(maxChars = 1000): string {
  const titles = (kind: AdvisorTopicKind): string => byKind(kind).map((it) => it.title).join('、')
  let body = ''
  body += `饮食流派：${titles(AdvisorTopicKind.DIET_SCHOOL)}。`
  body += `生活方式：${titles(AdvisorTopicKind.LIFESTYLE)}。`
  body += `指南要点：${titles(AdvisorTopicKind.GUIDELINE)}。`
  body += `常见问答：${titles(AdvisorTopicKind.FAQ)}。`
  body += '涉及以上话题时，先用 lookup_advisor_knowledge 查本地条目再回答；本地没有或要最新数值再联网。'
  if (body.length <= maxChars) return body
  const count = maxChars - 1
  if (count < 0) throw new RangeError(`Requested element count ${count} is less than zero.`)
  return body.slice(0, count).trimEnd() + '…'
}

/** 工具返回给模型的可读文本。 */
function formatEntry(entry: AdvisorKnowledgeEntry): string {
  const lines: string[] = []
  lines.push(`${entry.title}（${kindLabel(entry.kind)}，id=${entry.id}）`)
  lines.push(`结论：${entry.summary}`)
  if (entry.principles.length > 0) lines.push(`原理/要点：${entry.principles.join('；')}`)
  if (entry.whoFits.length > 0) lines.push(`更适合：${entry.whoFits.join('；')}`)
  if (entry.risks.length > 0) lines.push(`风险/谨慎：${entry.risks.join('；')}`)
  if (entry.howToPractice.length > 0) lines.push(`怎么做：${entry.howToPractice.join('；')}`)
  if (entry.evidence.trim().length > 0) lines.push(`证据口径：${entry.evidence}`)
  if (entry.related.length > 0) lines.push(`相关条目：${entry.related.join('、')}`)
  if (entry.sources.length > 0) lines.push(`依据：${entry.sources.join('；')}`)
  return lines.join('\n').trim()
}

function formatHits(hits: AdvisorKnowledgeEntry[]): string {
  if (hits.length === 0) return ''
  return hits.map((it) => formatEntry(it)).join('\n\n')
}

export const AdvisorKnowledgeLibrary = {
  all,
  byId,
  byKind,
  search,
  catalogDigest,
  format: formatEntry,
  formatHits
}

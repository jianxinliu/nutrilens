import type { HistoryEntity } from './Entities'
import { isIngredientsHistory } from './Entities'

/**
 * 扫描记录的两种分组。记录页按自然日分组（groupByDay）：日常一次只扫一件，
 * 按次分组会全是单件组。咨询侧要引用「某一次扫描」，按时间簇分（group）：
 * 相邻两条间隔不超过 GAP_MS 就算同一次（例如一次逛超市连续扫了一堆），跨天一定拆开。
 *
 * 时间计算从 Java Calendar/SimpleDateFormat 换成 Intl.DateTimeFormat：
 * 时区参数是 IANA 名称（默认浏览器/系统本地时区），用显式时区保证跨时区测试稳定。
 */
export const GAP_MS = 45 * 60 * 1000

export interface ScanSession {
  readonly items: HistoryEntity[]
  readonly start: number
  readonly end: number
  /** 组内第一条记录（最新那条）的 id。 */
  readonly key: number
  readonly bad: number
  readonly warn: number
  readonly good: number
}

export interface ScanDay {
  /** 形如 20261204，当天新增记录时保持不变，用来记住展开状态。 */
  key: number
  items: HistoryEntity[]
}

function createSession(items: HistoryEntity[]): ScanSession {
  return {
    items,
    get start() {
      return Math.min(...items.map((i) => i.createdAt))
    },
    get end() {
      return Math.max(...items.map((i) => i.createdAt))
    },
    get key() {
      return items[0].id
    },
    get bad() {
      return items.filter((i) => i.verdictLevel === 'bad').length
    },
    get warn() {
      return items.filter((i) => i.verdictLevel === 'warn').length
    },
    get good() {
      return items.filter((i) => i.verdictLevel === 'good').length
    }
  }
}

const formatterCache = new Map<string, Intl.DateTimeFormat>()

function formatter(timeZone: string | undefined, withTime: boolean): Intl.DateTimeFormat {
  const key = `${timeZone ?? ''}|${withTime ? 't' : 'd'}`
  let f = formatterCache.get(key)
  if (!f) {
    f = new Intl.DateTimeFormat('en-US', {
      timeZone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      weekday: 'short',
      ...(withTime ? { hour: '2-digit', minute: '2-digit', hourCycle: 'h23' as const } : {})
    })
    formatterCache.set(key, f)
  }
  return f
}

function partsOf(t: number, timeZone: string | undefined, withTime = false): Record<string, string> {
  const out: Record<string, string> = {}
  for (const part of formatter(timeZone, withTime).formatToParts(new Date(t))) {
    if (part.type !== 'literal') out[part.type] = part.value
  }
  return out
}

function dayKey(t: number, timeZone?: string): number {
  const p = partsOf(t, timeZone)
  return Number(p.year) * 10000 + Number(p.month) * 100 + Number(p.day)
}

const WEEKDAYS: Record<string, string> = {
  Sun: '周日',
  Mon: '周一',
  Tue: '周二',
  Wed: '周三',
  Thu: '周四',
  Fri: '周五',
  Sat: '周六'
}

function weekdayOf(p: Record<string, string>): string {
  return WEEKDAYS[p.weekday] ?? p.weekday
}

function sameDay(a: number, b: number): boolean {
  return dayKey(a) === dayKey(b)
}

function yearOf(t: number): number {
  return Number(partsOf(t, undefined).year)
}

function timeOf(t: number): string {
  const p = partsOf(t, undefined, true)
  return `${p.hour.padStart(2, '0')}:${p.minute.padStart(2, '0')}`
}

function trimNumber(v: number): string {
  return Number.isInteger(v) ? String(v) : v.toFixed(1)
}

/** 末尾表情（含空格、变体选择符、零宽连接符、肤色修饰）；与 Android 的 Regex 等价。 */
const TRAILING_EMOJI = /[\s\p{So}\uFE0F\u200D\u{1F3FB}-\u{1F3FF}]+$/u

export const ScanSessions = {
  GAP_MS,

  /** @param items 任意顺序；返回按日期倒序的分组，组内按时间倒序。 */
  groupByDay(items: HistoryEntity[], timeZone?: string): ScanDay[] {
    const sorted = [...items].sort((a, b) => b.createdAt - a.createdAt)
    const groups = new Map<number, HistoryEntity[]>()
    for (const item of sorted) {
      const key = dayKey(item.createdAt, timeZone)
      const list = groups.get(key)
      if (list) list.push(item)
      else groups.set(key, [item])
    }
    return [...groups.entries()].map(([key, list]) => ({ key, items: list }))
  },

  /** 日分组标题：今天 / 昨天 / 11月2日 周一；跨年带年份。 */
  dayTitle(day: ScanDay, now: number = Date.now(), timeZone?: string): string {
    const nowKey = dayKey(now, timeZone)
    if (day.key === nowKey) return '今天'
    if (day.key === dayKey(now - 86_400_000, timeZone)) return '昨天'
    const p = partsOf(day.items[0].createdAt, timeZone)
    const date = `${Number(p.month)}月${Number(p.day)}日 ${weekdayOf(p)}`
    return Math.floor(day.key / 10000) === Math.floor(nowKey / 10000) ? date : `${p.year}年${date}`
  },

  /** 件数与各结论的数量，结论用词与卡片徽标一致；需要留意的排在前面。 */
  daySummary(items: HistoryEntity[]): string {
    const levelOrder = ['bad', 'warn', 'good']
    const sorted = [...items].sort((a, b) => {
      const ia = levelOrder.indexOf(a.verdictLevel)
      const ib = levelOrder.indexOf(b.verdictLevel)
      return (ia < 0 ? levelOrder.length : ia) - (ib < 0 ? levelOrder.length : ib)
    })
    const counts = new Map<string, number>()
    for (const item of sorted) {
      const title = ScanSessions.displayVerdictTitle(item.verdictTitle)
      if (title.trim().length === 0) continue
      counts.set(title, (counts.get(title) ?? 0) + 1)
    }
    const parts = [`${items.length} 件`]
    for (const [title, n] of counts) parts.push(`${title} ${n}`)
    return parts.join(' · ')
  },

  /**
   * 记录卡片的摘要行。营养记录只列读到了数值的项：没标示的项在库里存的是 0，
   * 照样显示会被读成「不含」。一项都没有时退回 subtitle，可能为空。
   */
  cardSummary(item: HistoryEntity): string {
    if (isIngredientsHistory(item)) return item.subtitle
    const parts: string[] = []
    if (item.energyKJ > 0) parts.push(`能量 ${item.energyKJ}kJ`)
    if (item.sodiumMg > 0) parts.push(`钠 ${item.sodiumMg}mg`)
    if (item.sugarG > 0) parts.push(`糖 ${trimNumber(item.sugarG)}g`)
    return parts.length > 0 ? parts.join(' · ') : item.subtitle
  },

  /** 记录页「AI 点评」的提问：按天点评。items 不能为空。 */
  dayReviewQuestion(items: HistoryEntity[], now: number = Date.now(), timeZone?: string): string {
    const day = ScanSessions.groupByDay(items, timeZone)[0]
    const ids = [...items]
      .sort((a, b) => a.createdAt - b.createdAt)
      .map((i) => `#${i.id}`)
      .join('、')
    const title = ScanSessions.dayTitle(day, now, timeZone)
    return `帮我点评一下${title}扫的 ${items.length} 件食品（记录 ${ids}）：哪些可以常吃、哪些要少吃，整体搭配怎么样？`
  },

  /** 旧记录保存的结论标题可能带末尾表情，显示时去掉。 */
  displayVerdictTitle(title: string): string {
    return title.replace(TRAILING_EMOJI, '')
  },

  displayName(item: HistoryEntity): string {
    if (item.title.trim().length > 0) return item.title
    return isIngredientsHistory(item) ? '配料表' : '食品'
  },

  /** 按卡片上显示的名称过滤，不区分大小写；关键字为空时原样返回。 */
  filterByName(items: HistoryEntity[], query: string): HistoryEntity[] {
    const q = query.trim()
    if (q.length === 0) return items
    const lower = q.toLowerCase()
    return items.filter((it) => ScanSessions.displayName(it).toLowerCase().includes(lower))
  },

  /** @param items 任意顺序；返回按时间倒序的分组，组内也是倒序。 */
  group(items: HistoryEntity[], gapMs: number = GAP_MS): ScanSession[] {
    const sorted = [...items].sort((a, b) => b.createdAt - a.createdAt)
    const out: ScanSession[] = []
    let cur: HistoryEntity[] = []
    for (const h of sorted) {
      const prev = cur[cur.length - 1]
      if (prev && (prev.createdAt - h.createdAt > gapMs || !sameDay(prev.createdAt, h.createdAt))) {
        out.push(createSession(cur))
        cur = []
      }
      cur.push(h)
    }
    if (cur.length > 0) out.push(createSession(cur))
    return out
  },

  /** 分组标题：今天 / 昨天 / 11月2日 周日 + 时间段（本地时区）。 */
  title(s: ScanSession, now: number = Date.now()): string {
    let day: string
    if (sameDay(s.start, now)) day = '今天'
    else if (sameDay(s.start, now - 86_400_000)) day = '昨天'
    else {
      const d = new Date(s.start)
      const p = partsOf(s.start, undefined)
      const date = d.toLocaleDateString('zh-CN', { month: 'numeric', day: 'numeric' })
      day =
        yearOf(s.start) === yearOf(now)
          ? `${date} ${weekdayOf(p)}`
          : `${yearOf(s.start)}年${date} ${weekdayOf(p)}`
    }
    const range = s.end - s.start < 60_000 ? timeOf(s.start) : `${timeOf(s.start)}–${timeOf(s.end)}`
    return `${day} ${range}`
  }
}

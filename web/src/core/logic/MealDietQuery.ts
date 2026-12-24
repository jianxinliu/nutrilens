/**
 * [INPUT]: 依赖 ../ai/MealVision 的 MealCategories、../data/Entities 的 MealEntity/WaterEntity、../engine/DietQuality 的 DietStatus/SpecialGroup、./MealDigest 的 MealDigest、./MealDayStats 的 MealDayStats、./MealWeekStats 的 MealWeekStats/dayDetail/DietWeekReport、./MealItemsCodec 的 MealItemsCodec、./WaterStats 的 WaterStats
 * [OUTPUT]: 导出 DietQueryWindow 接口、dietQueryWindow 工厂、ResolveResult 联合类型与 MealDietQuery（resolve、formatList、formatDiet、waterMlByDay、dayKey）
 * [POS]: 餐食查询工具的日期范围解析（from+to > date > days > 今天）、按日分组文本与膳食结构摘要格式化，纯本地（对应 Android vm/MealDietQuery.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { MealCategories } from '../ai/MealVision'
import type { MealEntity, WaterEntity } from '../data/Entities'
import { DietStatus } from '../engine/DietQuality'
import type { SpecialGroup } from '../engine/DietQuality'
import { MealItemsCodec } from './MealItemsCodec'
import { MealDigest } from './MealDigest'
import { MealDayStats } from './MealDayStats'
import { dayDetail, MealWeekStats } from './MealWeekStats'
import type { DayDetail } from './MealWeekStats'
import { WaterStats } from './WaterStats'

export interface DietQueryWindow {
  startInclusive: number
  endExclusive: number
  /** 给人看的区间说明，如「2026-11-06」或「2026-10-31～2026-11-06（近 7 天）」。 */
  label: string
  /** 区间内每个自然日的 YYYY-MM-DD，升序。 */
  dayKeys: string[]
  readonly isSingleDay: boolean
}

/** 对齐 Kotlin MealDietQuery.Window（含派生属性 isSingleDay）。 */
export function dietQueryWindow(
  startInclusive: number,
  endExclusive: number,
  label: string,
  dayKeys: string[],
): DietQueryWindow {
  return {
    startInclusive,
    endExclusive,
    label,
    dayKeys,
    get isSingleDay(): boolean {
      return dayKeys.length === 1
    },
  }
}

/** 对应 Kotlin MealDietQuery.ResolveResult（Ok / Err）。 */
export type ResolveResult =
  | { kind: 'ok'; window: DietQueryWindow }
  | { kind: 'err'; message: string }

function ok(window: DietQueryWindow): ResolveResult {
  return { kind: 'ok', window }
}

function err(message: string): ResolveResult {
  return { kind: 'err', message }
}

const DATE_RE = /^\d{4}-\d{2}-\d{2}$/

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function defaultZone(): string {
  return Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC'
}

const formatterCache = new Map<string, Intl.DateTimeFormat>()

function zoneFormatter(zone: string): Intl.DateTimeFormat {
  let fmt = formatterCache.get(zone)
  if (fmt === undefined) {
    fmt = new Intl.DateTimeFormat('en-US', {
      timeZone: zone,
      hourCycle: 'h23',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
    })
    formatterCache.set(zone, fmt)
  }
  return fmt
}

interface WallParts {
  year: number
  month: number
  day: number
  hour: number
  minute: number
  second: number
}

/** 某一时刻在指定时区的挂钟字段。 */
function wallParts(ts: number, zone: string): WallParts {
  const map: Record<string, string> = {}
  for (const part of zoneFormatter(zone).formatToParts(new Date(ts))) map[part.type] = part.value
  return {
    year: Number(map['year']),
    month: Number(map['month']),
    day: Number(map['day']),
    hour: Number(map['hour']) % 24,
    minute: Number(map['minute']),
    second: Number(map['second']),
  }
}

/** 把指定时区的挂钟时间换算回 epoch 毫秒（对齐 Calendar 的本地时间语义）。 */
function wallToInstant(parts: WallParts, zone: string): number {
  const wall = Date.UTC(parts.year, parts.month - 1, parts.day, parts.hour, parts.minute, parts.second, 0)
  let guess = wall
  for (let i = 0; i < 4; i += 1) {
    const seen = wallParts(guess, zone)
    const seenWall = Date.UTC(seen.year, seen.month - 1, seen.day, seen.hour, seen.minute, seen.second, 0)
    const next = wall - (seenWall - guess)
    if (next === guess) break
    guess = next
  }
  return guess
}

function startOfDay(ts: number, zone: string): number {
  const p = wallParts(ts, zone)
  return wallToInstant({ ...p, hour: 0, minute: 0, second: 0 }, zone)
}

function addDays(start: number, delta: number, zone: string): number {
  const p = wallParts(start, zone)
  const shifted = new Date(Date.UTC(p.year, p.month - 1, p.day + delta))
  return wallToInstant(
    {
      year: shifted.getUTCFullYear(),
      month: shifted.getUTCMonth() + 1,
      day: shifted.getUTCDate(),
      hour: p.hour,
      minute: p.minute,
      second: p.second,
    },
    zone,
  )
}

/** 解析 YYYY-MM-DD 为指定时区当天 00:00:00；非法格式或不存在的日期返回 null（对齐 setLenient(false)）。 */
function parseDayStart(s: string, zone: string): number | null {
  if (!DATE_RE.test(s)) return null
  const year = Number(s.slice(0, 4))
  const month = Number(s.slice(5, 7))
  const day = Number(s.slice(8, 10))
  const probe = new Date(Date.UTC(year, month - 1, day))
  if (
    probe.getUTCFullYear() !== year ||
    probe.getUTCMonth() !== month - 1 ||
    probe.getUTCDate() !== day
  ) {
    return null
  }
  return wallToInstant({ year, month, day, hour: 0, minute: 0, second: 0 }, zone)
}

function daysBetween(start: number, endDayStart: number, zone: string): number {
  let n = 0
  let cur = start
  while (cur < endDayStart) {
    const next = addDays(cur, 1, zone)
    if (next <= cur) break
    cur = next
    n += 1
  }
  return n
}

function dayKeysInclusive(start: number, endDayStart: number, zone: string): string[] {
  const out: string[] = []
  let cur = start
  while (cur <= endDayStart) {
    out.push(dayKeyOf(cur, zone))
    const next = addDays(cur, 1, zone)
    if (next <= cur) break
    cur = next
  }
  return out
}

/**
 * 餐食查询工具的日期范围解析与文本格式化。
 * 纯本地、无 Context，便于单测；不含热量。
 *
 * 参数优先级：`from`+`to` > `date` > `days` > 今天。
 * 日期字符串只认 `yyyy-MM-dd`；`days` 为含今天在内的最近 N 个自然日（1–31）。
 */
export const MealDietQuery = {
  resolve(
    date: string | null = null,
    from: string | null = null,
    to: string | null = null,
    days: number | null = null,
    now: number = Date.now(),
    zone: string = defaultZone(),
  ): ResolveResult {
    const fromT = (from ?? '').trim()
    const toT = (to ?? '').trim()
    const dateT = (date ?? '').trim()

    if (fromT !== '' || toT !== '') {
      if (fromT === '' || toT === '') {
        return err('from 与 to 需成对提供，格式 yyyy-MM-dd。')
      }
      const start = parseDayStart(fromT, zone)
      if (start === null) return err(`from 无法解析为日期：${fromT}（请用 yyyy-MM-dd）。`)
      const endDay = parseDayStart(toT, zone)
      if (endDay === null) return err(`to 无法解析为日期：${toT}（请用 yyyy-MM-dd）。`)
      if (endDay < start) return err('to 不能早于 from。')
      const span = daysBetween(start, endDay, zone) + 1
      if (span > 31) return err(`日期跨度最多 31 天，当前 ${span} 天。`)
      const endExclusive = addDays(endDay, 1, zone)
      const keys = dayKeysInclusive(start, endDay, zone)
      const label =
        keys.length === 1 ? keys[0]! : `${keys[0]}～${keys[keys.length - 1]}（${keys.length} 天）`
      return ok(dietQueryWindow(start, endExclusive, label, keys))
    }

    if (dateT !== '') {
      const start = parseDayStart(dateT, zone)
      if (start === null) return err(`date 无法解析为日期：${dateT}（请用 yyyy-MM-dd）。`)
      return ok(dietQueryWindow(start, addDays(start, 1, zone), dateT, [dateT]))
    }

    if (days !== null) {
      if (!Number.isInteger(days) || days < 1 || days > 31) {
        return err(`days 需在 1–31 之间，当前 ${days}。`)
      }
      const todayStart = startOfDay(now, zone)
      const start = addDays(todayStart, -(days - 1), zone)
      const endExclusive = addDays(todayStart, 1, zone)
      const keys = dayKeysInclusive(start, todayStart, zone)
      const label =
        days === 1
          ? dayKeyOf(todayStart, zone)
          : `${keys[0]}～${keys[keys.length - 1]}（近 ${days} 天）`
      return ok(dietQueryWindow(start, endExclusive, label, keys))
    }

    const todayStart = startOfDay(now, zone)
    const key = dayKeyOf(todayStart, defaultZone())
    return ok(dietQueryWindow(todayStart, addDays(todayStart, 1, zone), key, [key]))
  },

  /** 列出区间内餐食（按日分组），可选附带每日饮水毫升。时间用运行环境本地时区的 HH:mm。 */
  formatList(
    window: DietQueryWindow,
    meals: readonly MealEntity[],
    waterByDayMl: ReadonlyMap<string, number> = new Map<string, number>(),
  ): string {
    const byDay = new Map<string, MealEntity[]>()
    for (const it of meals) {
      const key = dayKeyOf(it.eatenAt, defaultZone())
      const list = byDay.get(key)
      if (list) list.push(it)
      else byDay.set(key, [it])
    }
    const bodyLines: string[] = []
    let wrote = false
    for (const key of window.dayKeys) {
      const dayMeals = (byDay.get(key) ?? []).slice().sort((a, b) => a.eatenAt - b.eatenAt)
      const water = waterByDayMl.get(key) ?? 0
      if (dayMeals.length === 0 && water <= 0) continue
      wrote = true
      bodyLines.push(`— ${key} —`)
      if (dayMeals.length === 0) {
        bodyLines.push('（无餐食）')
      } else {
        for (const m of dayMeals) {
          const foods = MealItemsCodec.decode(m.itemsJson).foods
          let names = foods
            .slice(0, 8)
            .map((it) => (it.category.trim() !== '' ? `${it.name}（${it.category}）` : it.name))
            .join('、')
          if (names.trim() === '') names = '（未写食物）'
          bodyLines.push(`#${m.id} ${formatTime(m.eatenAt)} ${m.mealType}｜${names}`)
        }
      }
      if (water > 0) bodyLines.push(`饮水约 ${water} ml`)
    }
    if (!wrote) bodyLines.push('这段时间没有餐食或饮水记录。')
    const body = bodyLines.join('\n').trim()
    const out: string[] = [`【餐食列表｜${window.label}】`]
    if (meals.length > 0) out.push(`共 ${meals.length} 餐。`)
    out.push(body)
    return out.join('\n').trim()
  },

  /**
   * 结构摘要：单日给多样性 + 需注意维度；多日给周报式亮点/需注意/建议，并附每天一行。
   */
  formatDiet(
    window: DietQueryWindow,
    meals: readonly MealEntity[],
    waterByDayMl: ReadonlyMap<string, number> = new Map<string, number>(),
    groups: ReadonlySet<SpecialGroup> = new Set<SpecialGroup>(),
    now: number = Date.now(),
    eatingSchedule?: import('../engine/EatingMethod').EatingScheduleInput | null,
  ): string {
    const todayKey = dayKeyOf(now, defaultZone())
    if (window.isSingleDay) {
      const key = window.dayKeys[0]!
      const dayMeals = [...meals].sort((a, b) => a.eatenAt - b.eatenAt)
      const water = waterByDayMl.get(key) ?? 0
      if (dayMeals.length === 0 && water <= 0) {
        return `【膳食结构｜${window.label}】当天没有餐食或饮水记录。`
      }
      // 今天可能还没过完：带上当前时刻，未到时间的餐次不算漏餐；历史日期按完整一天。
      const dayNow = key === todayKey ? now : null
      // 复用 digest，但把「今日」换成具体日期，避免模型误以为总是今天。
      const body = MealDigest.digest(dayMeals, water, groups, dayNow, eatingSchedule)
        .split('今日已记录')
        .join(`${key} 已记录`)
        .split('今日暂未记录餐食。')
        .join(`${key} 暂未记录餐食。`)
        .split('今日饮水')
        .join(`${key} 饮水`)
      const stats = MealDayStats.compute(dayMeals, water, groups, dayNow, eatingSchedule)
      const warnLines = stats.report.dimensions
        .filter((it) => it.status === DietStatus.WARN)
        .map((it) => `· ${it.title}：${it.detail}；建议：${it.advice}`)
        .join('\n')
      const lines = [`【膳食结构｜${window.label}】`, body]
      if (warnLines !== '') {
        lines.push('需注意明细：')
        lines.push(warnLines)
      }
      return lines.join('\n').trim()
    }

    const grouped = new Map<string, MealEntity[]>()
    for (const it of meals) {
      const key = dayKeyOf(it.eatenAt, defaultZone())
      const list = grouped.get(key)
      if (list) list.push(it)
      else grouped.set(key, [it])
    }
    const days: DayDetail[] = window.dayKeys.map((key) => {
      const list = (grouped.get(key) ?? []).slice().sort((a, b) => a.eatenAt - b.eatenAt)
      const foods = list.flatMap((it) => MealItemsCodec.decode(it.itemsJson).foods)
      const water = waterByDayMl.get(key) ?? 0
      const report = MealDayStats.compute(list, water, groups, key === todayKey ? now : null, eatingSchedule).report
      return dayDetail(key, key.substring(5), list.length, foods, list, report)
    })
    const week = MealWeekStats.weekReport(days)
    const recorded = days.filter(
      (it) => it.mealCount > 0 || (waterByDayMl.get(it.dateKey) ?? 0) > 0,
    ).length
    const lines = [`【膳食结构｜${window.label}】`]
    if (recorded === 0) {
      lines.push('这段时间没有餐食或饮水记录。')
      return lines.join('\n').trim()
    }
    lines.push(`有记录 ${recorded} / ${days.length} 天。${week.summary}`)
    if (week.highlights.length > 0) lines.push(`亮点：${week.highlights.join('；')}`)
    if (week.concerns.length > 0) lines.push(`需注意：${week.concerns.join('；')}`)
    if (week.tips.length > 0) lines.push(`建议：${week.tips.join('；')}`)
    lines.push('分日：')
    for (const d of days) {
      const water = waterByDayMl.get(d.dateKey) ?? 0
      if (d.mealCount === 0 && water <= 0) {
        lines.push(`${d.dateKey}：无记录`)
      } else {
        const cats = MealCategories.orderedPresent(new Set(d.foods.map((it) => it.category)))
        const warn = d.report.dimensions
          .filter((it) => it.status === DietStatus.WARN)
          .map((it) => it.title)
        let line = `${d.dateKey}：${d.mealCount} 餐`
        if (cats.length > 0) line += `，分类 ${cats.join('/')}`
        line += `，种类约 ${d.report.foodKinds}`
        if (warn.length > 0) line += `，注意 ${warn.join('、')}`
        if (water > 0) line += `，饮水 ${water}ml`
        lines.push(line)
      }
    }
    return lines.join('\n').trim()
  },

  waterMlByDay(
    entries: readonly WaterEntity[],
    zone: string = defaultZone(),
  ): Map<string, number> {
    const groups = new Map<string, WaterEntity[]>()
    for (const it of entries) {
      const key = dayKeyOf(it.at, zone)
      const list = groups.get(key)
      if (list) list.push(it)
      else groups.set(key, [it])
    }
    const out = new Map<string, number>()
    for (const [key, list] of groups) out.set(key, WaterStats.totalMl(list))
    return out
  },

  /** 指定时区下的 YYYY-MM-DD。 */
  dayKey(ts: number, zone: string = defaultZone()): string {
    return dayKeyOf(ts, zone)
  },
}

/** 指定时区下的 YYYY-MM-DD（Kotlin SimpleDateFormat 模式 yyyy-MM-dd）。 */
function dayKeyOf(ts: number, zone: string): string {
  const p = wallParts(ts, zone)
  return `${String(p.year).padStart(4, '0')}-${pad2(p.month)}-${pad2(p.day)}`
}

/** 运行环境本地时区的 HH:mm（对齐 SimpleDateFormat("HH:mm", Locale.CHINA) 的默认时区）。 */
function formatTime(ts: number): string {
  const d = new Date(ts)
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

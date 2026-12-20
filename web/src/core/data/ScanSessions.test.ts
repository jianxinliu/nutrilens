import { describe, expect, it } from 'vitest'
import type { HistoryEntity } from './Entities'
import { GAP_MS, ScanSessions } from './ScanSessions'

const TZ = 'Asia/Shanghai'

function ts(y: number, m: number, d: number, h: number, min = 0): number {
  return Date.UTC(y, m - 1, d, h - 8, min)
}

function h(id: number, createdAt: number, partial: Partial<HistoryEntity> = {}): HistoryEntity {
  return {
    id,
    createdAt,
    title: `食品${id}`,
    rawText: '',
    verdictLevel: 'good',
    verdictTitle: '比较均衡',
    verdictSummary: '',
    energyKJ: 0,
    sodiumMg: 0,
    sugarG: 0,
    imagePath: null,
    kind: 'nutrition',
    subtitle: '',
    isSample: false,
    source: 'photo',
    ...partial
  }
}

describe('ScanSessions.groupByDay 与日标题', () => {
  it('按自然日倒序分组，组内按 createdAt 倒序', () => {
    const items = [
      h(1, ts(2026, 12, 4, 9)),
      h(2, ts(2026, 12, 4, 15)),
      h(3, ts(2026, 12, 3, 10)),
      h(4, ts(2025, 12, 31, 23))
    ]
    // 传乱序输入也应正确排序
    const days = ScanSessions.groupByDay([items[1], items[3], items[0], items[2]], TZ)
    expect(days.map((d) => d.key)).toEqual([20261204, 20261203, 20251231])
    expect(days[0].items.map((i) => i.id)).toEqual([2, 1])
    expect(days[1].items.map((i) => i.id)).toEqual([3])
    expect(days[2].items.map((i) => i.id)).toEqual([4])
  })

  it('dayTitle：今天 / 昨天 / 同年月日周几 / 跨年带年份', () => {
    const now = ts(2026, 12, 4, 12)
    expect(ScanSessions.dayTitle({ key: 20261204, items: [h(1, now)] }, now, TZ)).toBe('今天')
    expect(ScanSessions.dayTitle({ key: 20261203, items: [h(1, ts(2026, 12, 3, 10))] }, now, TZ)).toBe('昨天')
    const sameYear = ScanSessions.dayTitle({ key: 20261102, items: [h(1, ts(2026, 11, 2, 10))] }, now, TZ)
    expect(sameYear).toBe('11月2日 周一')
    const prevYear = ScanSessions.dayTitle({ key: 20251102, items: [h(1, ts(2025, 11, 2, 10))] }, now, TZ)
    expect(prevYear).toBe('2025年11月2日 周日')
  })

  it('daySummary：件数 + 按 bad/warn/good 排的结论计数，忽略空标题', () => {
    const items = [
      h(1, 1, { verdictLevel: 'good', verdictTitle: 'good' }),
      h(2, 2, { verdictLevel: 'bad', verdictTitle: 'bad' }),
      h(3, 3, { verdictLevel: 'good', verdictTitle: 'good' }),
      h(4, 4, { verdictLevel: 'warn', verdictTitle: '   ' })
    ]
    expect(ScanSessions.daySummary(items)).toBe('4 件 · bad 1 · good 2')
    expect(ScanSessions.daySummary([])).toBe('0 件')
  })
})

describe('ScanSessions 展示辅助', () => {
  it('cardSummary：营养记录只列 > 0 的项，全 0 退回 subtitle；配料表直接用 subtitle', () => {
    expect(ScanSessions.cardSummary(h(1, 1, { energyKJ: 1600, sodiumMg: 0, sugarG: 12.5 }))).toBe('能量 1600kJ · 糖 12.5g')
    expect(ScanSessions.cardSummary(h(1, 1, { subtitle: '每 100g' }))).toBe('每 100g')
    expect(
      ScanSessions.cardSummary(h(1, 1, { kind: 'ingredients', verdictTitle: 'x', subtitle: '配料 6 项 · 添加剂 0 种', energyKJ: 999 }))
    ).toBe('配料 6 项 · 添加剂 0 种')
  })

  it('displayVerdictTitle 去掉末尾表情；displayName 在标题为空时按 kind 兜底', () => {
    expect(ScanSessions.displayVerdictTitle('比较均衡 ✅')).toBe('比较均衡')
    expect(ScanSessions.displayVerdictTitle('适量就好 ⚠️')).toBe('适量就好')
    expect(ScanSessions.displayVerdictTitle('比较均衡')).toBe('比较均衡')
    expect(ScanSessions.displayName(h(1, 1, { title: '燕麦片' }))).toBe('燕麦片')
    expect(ScanSessions.displayName(h(1, 1, { title: '  ', kind: 'ingredients' }))).toBe('配料表')
    expect(ScanSessions.displayName(h(1, 1, { title: '', kind: 'nutrition' }))).toBe('食品')
  })

  it('filterByName 不区分大小写、按展示名过滤，空查询原样返回', () => {
    const items = [
      h(1, 1, { title: 'Oat Milk' }),
      h(2, 2, { title: '全麦面包' }),
      h(3, 3, { title: '', kind: 'ingredients' })
    ]
    expect(ScanSessions.filterByName(items, '  ')).toBe(items)
    expect(ScanSessions.filterByName(items, 'oat').map((i) => i.id)).toEqual([1])
    expect(ScanSessions.filterByName(items, '面包').map((i) => i.id)).toEqual([2])
    expect(ScanSessions.filterByName(items, '配料表').map((i) => i.id)).toEqual([3])
    expect(ScanSessions.filterByName(items, '不存在')).toEqual([])
  })

  it('dayReviewQuestion 按 createdAt 升序列出记录 id，并带日期标题', () => {
    const now = ts(2026, 12, 4, 20)
    const items = [h(2, ts(2026, 12, 4, 15)), h(1, ts(2026, 12, 4, 9))]
    const q = ScanSessions.dayReviewQuestion(items, now, TZ)
    expect(q).toContain('今天')
    expect(q).toContain('2 件')
    expect(q).toContain('#1、#2')
    expect(q.indexOf('#1')).toBeLessThan(q.indexOf('#2'))
  })
})

describe('ScanSessions.group 会话分组', () => {
  it('45 分钟内相邻合并，超过 45 分钟拆组，跨天一定拆组', () => {
    const a = h(1, ts(2026, 12, 4, 10, 0))
    const b = h(2, ts(2026, 12, 4, 10, 45))
    const c = h(3, ts(2026, 12, 4, 11, 31))
    const d = h(4, ts(2026, 12, 4, 23, 50))
    const e = h(5, ts(2026, 12, 5, 0, 5))
    const groups = ScanSessions.group([e, a, b, c, d], GAP_MS)
    // 倒序后：e(12/5 00:05), d(12/4 23:50), c(11:31), b(10:45), a(10:00)
    expect(groups.map((g) => g.items.map((i) => i.id))).toEqual([[5], [4], [3], [2, 1]])
    expect(GAP_MS).toBe(45 * 60 * 1000)
  })

  it('会话 start/end/key 与 bad/warn/good 计数正确（key 为组内第一条即最新一条）', () => {
    const a = h(1, 1000, { verdictLevel: 'bad' })
    const b = h(2, 2000, { verdictLevel: 'warn' })
    const c = h(3, 3000, { verdictLevel: 'good' })
    const [session] = ScanSessions.group([a, b, c], GAP_MS)
    expect(session.items.map((i) => i.id)).toEqual([3, 2, 1])
    expect(session.key).toBe(3)
    expect(session.start).toBe(1000)
    expect(session.end).toBe(3000)
    expect(session.bad).toBe(1)
    expect(session.warn).toBe(1)
    expect(session.good).toBe(1)
  })

  it('空输入返回空数组', () => {
    expect(ScanSessions.group([])).toEqual([])
    expect(ScanSessions.groupByDay([], TZ)).toEqual([])
  })

  it('title：今天 / 昨天 / 同年 / 跨年，单点 HH:mm、跨分钟为区间', () => {
    const now = ts(2026, 12, 4, 12)
    const one = { ...ScanSessions.group([h(1, ts(2026, 12, 4, 9, 5))], GAP_MS)[0] }
    expect(ScanSessions.title(one, now)).toContain('今天 09:05')
    expect(ScanSessions.title(one, now)).not.toContain('–')

    const span = ScanSessions.group([h(1, ts(2026, 12, 4, 10, 0)), h(2, ts(2026, 12, 4, 10, 30))], GAP_MS)[0]
    expect(ScanSessions.title(span, now)).toBe('今天 10:00–10:30')

    const yesterday = ScanSessions.group([h(1, ts(2026, 12, 3, 9, 0))], GAP_MS)[0]
    expect(ScanSessions.title(yesterday, now)).toContain('昨天 09:00')

    const sameYear = ScanSessions.group([h(1, ts(2026, 11, 2, 9, 0))], GAP_MS)[0]
    expect(ScanSessions.title(sameYear, now)).toContain('11月2日 周一 09:00')
    expect(ScanSessions.title(sameYear, now)).not.toContain('2026年')

    const prevYear = ScanSessions.group([h(1, ts(2025, 11, 2, 9, 0))], GAP_MS)[0]
    expect(ScanSessions.title(prevYear, now)).toContain('2025年')
  })
})

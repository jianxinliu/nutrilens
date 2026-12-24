import { describe, expect, test } from 'vitest'
import { EatingMethod } from './EatingMethod'

function atTime(dayOffset: number, hour: number, minute = 0): number {
  const d = new Date(2026, 11, 21 + dayOffset, hour, minute, 0, 0)
  return d.getTime()
}

describe('EatingMethod', () => {
  test('16+8 未进食时按昨日末餐计算已空腹时长', () => {
    const yesterdayLast = atTime(-1, 19, 0)
    const now = atTime(0, 10, 30)
    const ev = EatingMethod.evaluateDay([], yesterdayLast, 'tre_16_8', 11, now)
    expect(ev.status).toBe('fasting')
    expect(ev.fastingMinutes).toBe(15 * 60 + 30)
    expect(ev.headline).toContain('15 小时 30 分')
    expect(ev.detail).toContain('30 分钟')
  })

  test('16+8 窗口内与达标、超窗分别给出正确状态', () => {
    const first = atTime(0, 11, 0)
    const inWin = EatingMethod.evaluateDay([{ eatenAt: first }], null, 'tre_16_8', 11, atTime(0, 15, 0))
    expect(inWin.status).toBe('in_window')
    expect(inWin.met).toBe(true)

    const done = EatingMethod.evaluateDay(
      [{ eatenAt: first }, { eatenAt: atTime(0, 18, 30) }],
      null,
      'tre_16_8',
      11,
      atTime(0, 21, 0),
    )
    expect(done.status).toBe('completed')
    expect(done.met).toBe(true)

    const over = EatingMethod.evaluateDay(
      [{ eatenAt: first }, { eatenAt: atTime(0, 20, 0) }],
      null,
      'tre_16_8',
      11,
      atTime(0, 21, 0),
    )
    expect(over.status).toBe('over_window')
    expect(over.met).toBe(false)
  })

  test('睡前 3 小时不进食与 7 天达标统计', () => {
    const ok = EatingMethod.evaluateDay([{ eatenAt: atTime(0, 19, 45) }], null, 'no_late_snack', 8, atTime(0, 22, 0))
    expect(ok.met).toBe(true)
    const late = EatingMethod.evaluateDay([{ eatenAt: atTime(0, 21, 30) }], null, 'no_late_snack', 8, atTime(0, 22, 0))
    expect(late.met).toBe(false)

    const week = EatingMethod.weekSummary(
      [
        { eatenAt: atTime(-2, 11, 0) },
        { eatenAt: atTime(-2, 18, 0) },
        { eatenAt: atTime(-1, 10, 0) },
        { eatenAt: atTime(-1, 20, 0) },
      ],
      'tre_16_8',
    )
    expect(week.trackedDays).toBe(2)
    expect(week.metDays).toBe(1)
  })

  test('支持任意分钟级自定义窗口（早吃型不吃晚餐 / 晚吃型不吃早餐 / 跨午夜）', () => {
    // 07:30–15:30 早吃型 16+8：包含早、午餐，明确跳过晚餐
    const early = EatingMethod.plan(
      { methodId: 'tre_16_8', startMinutes: 7 * 60 + 30 },
      [{ eatenAt: atTime(0, 7, 45) }, { eatenAt: atTime(0, 12, 30) }],
      atTime(0, 18, 0),
    )
    expect(early.targetWindowText).toBe('07:30–15:30')
    expect(early.expectedMainMeals).toEqual(['早餐', '午餐'])
    expect(early.skippedMainMeals).toEqual(['晚餐'])
    expect(early.eatingClosedToday).toBe(true)
    expect(early.tomorrowFirstMealLabel).toBe('明日早餐')

    // 11:30–19:30 晚吃型 16+8：跳过早餐，明日首餐称「明日首餐（午餐）」
    const late = EatingMethod.plan(
      { methodId: 'tre_16_8', startMinutes: 11 * 60 + 30 },
      [],
      atTime(0, 9, 0),
    )
    expect(late.targetWindowText).toBe('11:30–19:30')
    expect(late.expectedMainMeals).toEqual(['午餐', '晚餐'])
    expect(late.skippedMainMeals).toEqual(['早餐'])
    expect(late.fastingBeforeOpen).toBe(true)
    expect(late.tomorrowFirstMealLabel).toBe('明日首餐（午餐）')

    // 跨午夜窗口 18:00–次日 02:00
    const nightShift = EatingMethod.plan(
      { methodId: 'tre_16_8', startMinutes: 18 * 60 },
      [],
      atTime(0, 22, 0),
    )
    expect(nightShift.targetWindowText).toBe('18:00–次日 02:00')
    expect(nightShift.windowPhase).toBe('in_window')
  })

  test('睡前 3 小时不进食支持自定义最晚进食时间', () => {
    const schedule = { methodId: 'no_late_snack', cutoffMinutes: 19 * 60 + 30 }
    const ok = EatingMethod.evaluateDay([{ eatenAt: atTime(0, 19, 20) }], null, 'no_late_snack', schedule, atTime(0, 21, 0))
    expect(ok.met).toBe(true)
    expect(ok.targetWindowText).toBe('19:30 前结束晚餐')

    const late = EatingMethod.evaluateDay([{ eatenAt: atTime(0, 20, 0) }], null, 'no_late_snack', schedule, atTime(0, 21, 0))
    expect(late.met).toBe(false)
    expect(late.headline).toContain('19:30')

    const week = EatingMethod.weekSummary(
      [{ eatenAt: atTime(-1, 19, 15) }, { eatenAt: atTime(0, 20, 0) }],
      'no_late_snack',
      19 * 60 + 30,
    )
    expect(week.trackedDays).toBe(2)
    expect(week.metDays).toBe(1)
  })

  test('staticDigestNote 与 liveDigestNote 明确禁止推荐跳过餐次与关窗后进食', () => {
    const schedule = { methodId: 'tre_16_8', startMinutes: 8 * 60 }
    const staticNote = EatingMethod.staticDigestNote(schedule)
    expect(staticNote).toContain('08:00–16:00')
    expect(staticNote).toContain('不包含晚餐')
    expect(staticNote).toContain('不要建议安排晚餐')

    const meals = [{ eatenAt: atTime(0, 8, 10) }, { eatenAt: atTime(0, 12, 30) }]
    const now = atTime(0, 17, 30)
    const ev = EatingMethod.evaluateDay(meals, null, 'tre_16_8', schedule, now)
    const plan = EatingMethod.plan(schedule, meals, now)
    const liveNote = EatingMethod.liveDigestNote(ev, plan)
    expect(liveNote).toContain('今日进食已收口')
    expect(liveNote).toContain('不要推荐今天再吃晚餐或加餐')
    expect(liveNote).toContain('明日早餐')
  })
})

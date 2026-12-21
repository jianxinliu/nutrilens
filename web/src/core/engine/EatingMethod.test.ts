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
})

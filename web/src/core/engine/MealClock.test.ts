import { describe, expect, test } from 'vitest'
import { MealClock } from './MealClock'

describe('MealClock', () => {
  const at = (hour: number, minute = 0): number => {
    const date = new Date()
    date.setHours(hour, minute, 0, 0)
    return date.getTime()
  }

  test('before breakfast no main meal is due', () => {
    const phase = MealClock.phaseOf(at(8, 30))
    expect(phase.key).toBe('breakfast')
    expect(phase.dueMainMeals).toEqual([])
    expect(phase.upcomingMainMeals).toEqual(['早餐', '午餐', '晚餐'])
  })

  test('noon only breakfast is due', () => {
    const phase = MealClock.phaseOf(at(12, 30))
    expect(phase.key).toBe('lunch')
    expect(phase.dueMainMeals).toEqual(['早餐'])
    expect(phase.upcomingMainMeals).toEqual(['午餐', '晚餐'])
  })

  test('afternoon breakfast and lunch are due', () => {
    const phase = MealClock.phaseOf(at(15, 10))
    expect(phase.key).toBe('afternoon')
    expect(phase.dueMainMeals).toEqual(['早餐', '午餐'])
    expect(phase.upcomingMainMeals).toEqual(['晚餐'])
  })

  test('late night all main meals are due', () => {
    const phase = MealClock.phaseOf(at(22, 0))
    expect(phase.key).toBe('evening')
    expect(phase.dueMainMeals).toEqual(['早餐', '午餐', '晚餐'])
    expect(phase.upcomingMainMeals).toEqual([])
  })

  test('time label is zero padded', () => {
    expect(MealClock.timeLabel(at(8, 5))).toBe('08:05')
  })
})

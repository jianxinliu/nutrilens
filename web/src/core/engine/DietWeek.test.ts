import { describe, expect, test } from 'vitest'
import { DietFood, DietMeal, DietQuality } from './DietQuality'
import { DietWeek, DietWeekDay } from './DietWeek'

const BASE = 1_700_000_000_000
const HOUR = 3_600_000

function meal(type: string, foods: [string, string][] = [], at: number = BASE): DietMeal {
  return DietMeal(type, at, foods.map(([name, category]) => DietFood(name, category)))
}

/** 与周报一致：过去的日子按记录完整度判断。 */
function day(key: string, meals: DietMeal[], waterMl = 0): DietWeekDay {
  return DietWeekDay(key, DietQuality.analyzeDay(meals, waterMl, new Set(), null, true))
}

describe('DietWeekTest', () => {
  test('empty week returns empty report with guidance summary', () => {
    const r = DietWeek.analyze([])
    expect(r.hasContent).toBe(false)
    expect(r.recordedDays).toBe(0)
    expect(r.summary).toContain('还没有')
  })

  test('days without food kinds are ignored', () => {
    const emptyDay = DietWeekDay('2026-11-01', DietQuality.analyzeDay([]))
    const r = DietWeek.analyze([emptyDay])
    expect(r.hasContent).toBe(false)
  })

  test('warns when same dimension fails on three or more days', () => {
    // 每天炸+腌，油盐才 WARN；奶茶覆盖添加糖维度
    const days = Array.from({ length: 5 }, (_, idx) => {
      const i = idx + 1
      return day(`2026-11-0${i}`, [
        meal(
          '午餐',
          [
            ['炸鸡', '蛋白质'],
            ['榨菜', '蔬菜'],
            ['奶茶', '零食甜点'],
          ],
          BASE + i,
        ),
        meal('晚餐', [['米饭', '主食']], BASE + i + 6 * HOUR),
      ])
    })
    const r = DietWeek.analyze(days)
    expect(r.recordedDays).toBe(5)
    expect(r.concerns.some((it) => it.includes('油盐') || it.includes('添加糖'))).toBe(true)
    expect(r.tips.length > 0).toBe(true)
    const oil = r.dimensionStats.find((it) => it.id === DietQuality.ID_OIL_SALT)!
    expect(oil.warnDays >= 3).toBe(true)
  })

  test('highlights consistent good dimensions', () => {
    const days = Array.from({ length: 4 }, (_, idx) => {
      const i = idx + 1
      return day(
        `2026-11-0${i}`,
        [
          meal('早餐', [['燕麦', '主食']], BASE + i - 4 * HOUR),
          meal(
            '午餐',
            [
              ['糙米饭', '主食'],
              ['清炒菠菜', '蔬菜'],
              ['清蒸鱼', '蛋白质'],
              ['苹果', '水果'],
              ['无糖酸奶', '奶类'],
            ],
            BASE + i,
          ),
        ],
        1600,
      )
    })
    const r = DietWeek.analyze(days)
    expect(r.highlights.length > 0).toBe(true)
    expect(r.concerns.some((it) => it.includes('油盐'))).toBe(false)
  })

  test('unique food names override rough kind count and add weekly tip', () => {
    const days = [
      day('2026-11-01', [
        meal('午餐', [
          ['米饭', '主食'],
          ['青菜', '蔬菜'],
        ]),
      ]),
      day('2026-11-02', [
        meal('午餐', [
          ['米饭', '主食'],
          ['苹果', '水果'],
        ]),
      ]),
    ]
    const r = DietWeek.analyze(days, new Set(['米饭', '青菜', '苹果']))
    expect(r.totalFoodKinds).toBe(3)
    expect(
      r.concerns.some((it) => it.includes('25')) || r.tips.some((it) => it.includes('25')),
    ).toBe(true)
    expect(r.summary).toContain('3 种')
  })

  test('incomplete past days are not counted as warn days', () => {
    // 4 天都只记了一顿早餐，按「只记一顿」逐维判会把多样性、蔬果等全部判成需补。
    const incomplete = Array.from({ length: 4 }, (_, idx) => {
      const i = idx + 1
      return day(
        `2026-11-0${i}`,
        [meal('早餐', [['米饭', '主食']], BASE + i)],
      )
    })
    const r = DietWeek.analyze(incomplete)
    expect(r.recordedDays).toBe(4)
    expect(r.concerns.length).toBe(0)
    expect(r.summary).toContain('4 天记录不全')
  })

  test('incomplete days are excluded while complete days still count', () => {
    const complete = Array.from({ length: 3 }, (_, idx) => {
      const i = idx + 1
      return day(`2026-11-0${i}`, [
        meal(
          '午餐',
          [
            ['炸鸡', '蛋白质'],
            ['榨菜', '蔬菜'],
          ],
          BASE + i,
        ),
        meal('晚餐', [['米饭', '主食']], BASE + i + 6 * HOUR),
      ])
    })
    const incomplete = Array.from({ length: 2 }, (_, idx) => {
      const i = idx + 4
      return day(`2026-11-0${i}`, [
        meal(
          '早餐',
          [
            ['炸鸡', '蛋白质'],
            ['榨菜', '蔬菜'],
          ],
          BASE + i,
        ),
      ])
    })
    const r = DietWeek.analyze([...complete, ...incomplete])
    expect(r.recordedDays).toBe(5)
    expect(r.incompleteDays).toBe(2)
    const oil = r.dimensionStats.find((it) => it.id === DietQuality.ID_OIL_SALT)!
    expect(oil.recordedDays).toBe(3)
    expect(oil.warnDays).toBe(3)
    expect(r.summary).toContain('其中 2 天记录不全')
  })

  test('weekly kind tip does not repeat next week', () => {
    const days = [day('2026-11-01', [meal('午餐', [['米饭', '主食']])])]
    const r = DietWeek.analyze(days, new Set(['米饭']))
    expect(r.tips.length > 0).toBe(true)
    expect(r.tips.some((it) => it.includes('下周'))).toBe(false)
  })
})

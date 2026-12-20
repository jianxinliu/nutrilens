/**
 * [INPUT]: 依赖 ./MealItemsCodec、./DietSchoolNote、../app/Navigation 的 mealFoodEntry、../data/Entities 的 MealEntity
 * [OUTPUT]: 无导出；无记录说明无法对照、无警告报无缺口、有警告列缺口 3 个用例（对应 Android DietSchoolNoteTest.kt）
 * [POS]: 咨询里流派适配一句话提醒的 gapLine 单测
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import type { MealEntity } from '../data/Entities'
import { mealFoodEntry } from '../app/Navigation'
import { MealItemsCodec } from './MealItemsCodec'
import { DietSchoolNote } from './DietSchoolNote'

function meal(id: number, type: string, foods: ReturnType<typeof mealFoodEntry>[]): MealEntity {
  return {
    id,
    eatenAt: id,
    mealType: type,
    imagePath: null,
    itemsJson: MealItemsCodec.encode(foods, ''),
    kcalMid: null,
    proteinG: null,
    fatG: null,
    carbG: null,
    fiberG: null,
    sodiumMg: null,
    source: 'ai',
    createdAt: id,
    updatedAt: id,
  }
}

describe('DietSchoolNoteTest', () => {
  test('emptyDaySaysCannotCompareInsteadOfNoGaps', () => {
    const line = DietSchoolNote.gapLine([], DietSchoolNote.fit('mediterranean', [], 0))
    expect(line).toContain('还没有餐食记录')
    expect(line).toContain('无法对照')
  })

  test('recordedDayWithoutWarningsReportsNoStructuralGap', () => {
    const meals = [
      meal(1, '午餐', [
        mealFoodEntry({ name: '糙米饭', category: '主食' }),
        mealFoodEntry({ name: '清炒菠菜', category: '蔬菜' }),
        mealFoodEntry({ name: '清蒸鲈鱼', category: '蛋白质' }),
      ]),
    ]
    const line = DietSchoolNote.gapLine(meals, DietSchoolNote.fit('mediterranean', meals, 1500))
    expect(line).toBe('暂无明显结构缺口')
  })

  test('recordedDayWithWarningsListsThem', () => {
    const meals = [
      meal(1, '午餐', [
        mealFoodEntry({ name: '米饭', category: '主食' }),
        mealFoodEntry({ name: '香肠', category: '蛋白质' }),
      ]),
    ]
    const line = DietSchoolNote.gapLine(meals, DietSchoolNote.fit('mediterranean', meals, 1500))
    expect(line).toContain('蔬菜')
    expect(line).toContain('加工肉')
  })
})

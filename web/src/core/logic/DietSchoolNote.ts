/**
 * [INPUT]: 依赖 ../data/Entities 的 MealEntity、../engine/DietSchoolFit 的 DietSchoolDayReport/DietSchoolFit、../engine/DietQuality 的 DietStatus、./MealDayStats 的 toDietMeal
 * [OUTPUT]: 导出 DietSchoolNote.fit（当天餐食 → 流派适配报告）与 DietSchoolNote.gapLine（咨询一句话提醒正文）
 * [POS]: 把当天餐食 + 所选饮食模式转成咨询里的一句话提醒，注入咨询系统消息（对应 Android vm/DietSchoolNote.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import type { MealEntity } from '../data/Entities'
import { DietStatus } from '../engine/DietQuality'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import type { DietSchoolDayReport } from '../engine/DietSchoolFit'
import { toDietMeal } from './MealDayStats'

/**
 * 把「当天餐食 + 所选模式」转成咨询里的一句话提醒。
 *
 * 抽成纯函数的原因：注入咨询系统消息时用的是本轮刚查出来的餐食，而不是 UI 层
 * dietSchoolFit 这个 StateFlow——它按 WhileSubscribed 冷启动，首次读到的可能是占位报告。
 */
export const DietSchoolNote = {
  /** 当天餐食 → 引擎输入（按用餐时间排序，口径与饮食页一致）。 */
  fit(schoolId: string, meals: readonly MealEntity[], waterMl: number): DietSchoolDayReport {
    return DietSchoolFit.analyzeDay(
      schoolId,
      [...meals].sort((a, b) => a.eatenAt - b.eatenAt).map(toDietMeal),
      waterMl,
    )
  },

  /**
   * 提醒正文，三种情况分开写，避免把「今天没记录」说成「没有缺口」：
   * 无记录 → 说明无法对照；有记录但无 WARN → 无缺口；有 WARN → 列最多 3 条。
   */
  gapLine(meals: readonly MealEntity[], report: DietSchoolDayReport): string {
    if (meals.length === 0) return '今天还没有餐食记录，暂时无法对照'
    const warns = report.gaps.filter((it) => it.status === DietStatus.WARN).slice(0, 3)
    if (warns.length === 0) return '暂无明显结构缺口'
    return warns.map((it) => `${it.title}：${it.detail}`).join('；')
  },
}

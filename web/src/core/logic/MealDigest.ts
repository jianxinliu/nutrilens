/**
 * [INPUT]: 依赖 ../ai/MealVision 的 MealCategories、../data/Entities 的 MealEntity、../engine/DietQuality 的 DietQuality/DietStatus/SpecialGroup、../engine/MealClock 的 MealClock、./MealItemsCodec 的 MealItemsCodec、./MealDayStats 的 MealDayStats/resolvedNutrition
 * [OUTPUT]: 导出 MealDigest.digest 汇总函数
 * [POS]: 当天饮食摘要文本（估算宏量、餐后体感、饮水、膳食结构、特定人群关注）供咨询上下文注入，纯本地汇总（对应 Android vm/MealDigest.kt）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { MealCategories } from '../ai/MealVision'
import type { MealEntity } from '../data/Entities'
import { DietQuality, DietStatus } from '../engine/DietQuality'
import type { SpecialGroup } from '../engine/DietQuality'
import { EatingMethod, type EatingScheduleInput } from '../engine/EatingMethod'
import { MealClock } from '../engine/MealClock'
import { MealItemsCodec } from './MealItemsCodec'
import { MealDayStats, resolvedNutrition } from './MealDayStats'

function roundInt(v: number): number {
  return Math.round(v)
}

/**
 * 把当天已记录的餐食、估算宏量、餐后体感、饮水与膳食结构压缩成一段简短文字，供咨询对话的上下文使用。
 * 纯本地汇总，不发照片。
 */
export const MealDigest = {
  /**
   * now 非空表示这是「今天、还没过完」：开头带上当前时刻，规律维度也只按已过用餐时间的正餐判断。
   * 历史日期传 null。
   */
  digest(
    meals: readonly MealEntity[],
    waterMl = 0,
    groups: ReadonlySet<SpecialGroup> = new Set<SpecialGroup>(),
    now: number | null = null,
    eatingSchedule?: EatingScheduleInput | null,
  ): string {
    if (meals.length === 0 && waterMl <= 0) return ''
    let sb = ''
    const plan = eatingSchedule ? EatingMethod.plan(eatingSchedule, meals, now) : null
    if (now !== null) {
      // 只写时段、不写分钟：这段会进入咨询的稳定前缀，分钟级变化会让每轮都命中不了前缀缓存。
      const activePlan = plan && plan.active ? plan : null
      const phase = MealClock.phaseOf(now, activePlan)
      sb += `现在是${phase.label}时段`
      if (activePlan && activePlan.eatingClosedToday) {
        sb += '，今日进食窗口已收口（今天不再安排后续餐次）'
      } else if (phase.upcomingMainMeals.length > 0) {
        sb += '，今天还没过完（未到时间的餐次不算漏餐）'
      }
      sb += '。'
    }
    if (meals.length === 0) {
      sb += '今日暂未记录餐食。'
    } else {
      sb += `今日已记录 ${meals.length} 餐：`
      const perMeal = [...meals]
        .sort((a, b) => a.eatenAt - b.eatenAt)
        .map((meal) => {
          const decoded = MealItemsCodec.decode(meal.itemsJson)
          const names = decoded.foods.map((it) => it.name).slice(0, 6)
          const nut = resolvedNutrition(meal)
          const metaParts: string[] = []
          if (decoded.journal.context.trim() !== '') metaParts.push(decoded.journal.context)
          if (decoded.journal.satiety.trim() !== '') metaParts.push(decoded.journal.satiety)
          if (decoded.journal.feelings.size > 0) {
            metaParts.push('餐后' + Array.from(decoded.journal.feelings).join('/'))
          }
          let line = meal.mealType
          if (names.length > 0) line += ' ' + names.join('、')
          if (nut !== null && nut.kcal > 0) line += `（约${roundInt(nut.kcal)}kcal）`
          if (metaParts.length > 0) line += `[${metaParts.join('·')}]`
          return line
        })
        .join('；')
      sb += perMeal + '。'
      const cats = MealCategories.orderedPresent(
        new Set(meals.flatMap((it) => MealItemsCodec.decode(it.itemsJson).foods).map((it) => it.category)),
      )
      if (cats.length > 0) sb += `涉及分类：${cats.join('、')}。`

      const stats = MealDayStats.compute(meals, waterMl, groups, now, eatingSchedule)
      const n = stats.nutrition
      if (n !== null && n.kcal > 0) {
        sb += `估算总计：约 ${roundInt(n.kcal)} kcal`
        sb += `（蛋白 ${roundInt(n.protein)}g / 碳水 ${roundInt(n.carbs)}g / 脂肪 ${roundInt(n.fat)}g）。`
      }
      const report = stats.report
      sb += `食物种类约 ${report.foodKinds} 种（每日建议 12 种以上）。`
      const warn = report.dimensions.filter((it) => it.status === DietStatus.WARN).map((it) => it.title)
      if (warn.length > 0) sb += `需注意：${warn.join('、')}。`
      const glycemic = report.dimensions.find((it) => it.id === DietQuality.ID_GLYCEMIC)
      if (glycemic !== undefined && glycemic.status !== DietStatus.GOOD) {
        sb += `升糖倾向：${glycemic.detail}。`
      }
      if (report.special.length > 0) {
        sb += `特定人群关注：${report.special.map((it) => `${it.title}（${it.detail}）`).join('；')}。`
      }
    }
    if (waterMl > 0) sb += `今日饮水约 ${waterMl} ml。`
    return sb
  },
}

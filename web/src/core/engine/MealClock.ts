import type { EatingMealPlan } from './EatingMethod'

/**
 * 以「现在几点」为输入的一天餐次时钟。
 *
 * 只回答两件事：现在处于一天里的哪个时段；哪些正餐已经过了惯常用餐时间。
 * 当传入用户的进食节律计划（EatingMealPlan）时，会按窗口内实际包含的餐次与收口时间判断：
 * 主动跳过的餐次（如早吃型 16+8 不吃晚餐、晚吃型 16+8 不吃早餐）不进入 due/upcoming，
 * 关窗或过戒夜宵时间后也不再把任何餐次当成「接下来要吃」。
 */

export const BREAKFAST = '早餐'
export const LUNCH = '午餐'
export const DINNER = '晚餐'

/** 一天里的时段。key 稳定，可用于缓存签名；label 面向界面与提示词。 */
export interface MealPhase {
  key: string
  label: string
  /** 已经过了惯常用餐时间的正餐；只有这些缺失才算漏餐。 */
  dueMainMeals: string[]
  /** 还没过惯常用餐时间的正餐（可能正在进行或还没开始）；评价当天时不能算作漏餐。 */
  upcomingMainMeals: string[]
}

/** 早、午、晚餐「时间已经过去」的小时（含）。数值取常见用餐时段的结束时刻。 */
const BREAKFAST_DUE_HOUR = 10
const LUNCH_DUE_HOUR = 14
const DINNER_DUE_HOUR = 21

function effectiveDueMinutes(meal: string, plan: EatingMealPlan): number {
  const defaultMin =
    meal === BREAKFAST
      ? BREAKFAST_DUE_HOUR * 60
      : meal === LUNCH
        ? LUNCH_DUE_HOUR * 60
        : DINNER_DUE_HOUR * 60
  const capMin =
    plan.windowEndMinutes !== null
      ? plan.windowEndMinutes
      : plan.cutoffMinutes !== null
        ? plan.cutoffMinutes
        : defaultMin
  let due = Math.min(defaultMin, capMin)
  // 若用户窗口开始偏晚（例如 10:00 开窗），不要在 10:00 刚开窗就把早餐标为「已过点」。
  if (plan.windowStartMinutes !== null) {
    if (meal === BREAKFAST && plan.windowStartMinutes >= 9 * 60) {
      due = Math.min(capMin, Math.max(due, plan.windowStartMinutes + 90))
    } else if (meal === LUNCH && plan.windowStartMinutes >= 13 * 60) {
      due = Math.min(capMin, Math.max(due, plan.windowStartMinutes + 120))
    }
  }
  return due
}

function phaseOf(now: number, plan?: EatingMealPlan | null): MealPhase {
  const date = new Date(now)
  const hour = date.getHours()
  const nowMinutes = hour * 60 + date.getMinutes()
  // 时段切换点与「这一餐到点」对齐（10/14/21 点），避免出现过点后缓存里仍写着「还没到时间」。
  let key: string
  let label: string
  if (hour >= 5 && hour <= 9) {
    key = 'breakfast'
    label = BREAKFAST
  } else if (hour >= 10 && hour <= 11) {
    key = 'morning'
    label = '上午'
  } else if (hour >= 12 && hour <= 13) {
    key = 'lunch'
    label = LUNCH
  } else if (hour >= 14 && hour <= 17) {
    key = 'afternoon'
    label = '下午'
  } else if (hour >= 18 && hour <= 20) {
    key = 'dinner'
    label = DINNER
  } else if (hour >= 21 && hour <= 23) {
    key = 'evening'
    label = '晚上'
  } else {
    key = 'late_night'
    label = '深夜'
  }

  if (plan && plan.active) {
    const expected = [...plan.expectedMainMeals]
    if (plan.eatingClosedToday) {
      return {
        key,
        label,
        dueMainMeals: expected,
        upcomingMainMeals: [],
      }
    }
    const due: string[] = []
    const upcoming: string[] = []
    for (const meal of expected) {
      if (nowMinutes >= effectiveDueMinutes(meal, plan)) due.push(meal)
      else upcoming.push(meal)
    }
    return { key, label, dueMainMeals: due, upcomingMainMeals: upcoming }
  }

  const due: string[] = []
  if (hour >= BREAKFAST_DUE_HOUR) due.push(BREAKFAST)
  if (hour >= LUNCH_DUE_HOUR) due.push(LUNCH)
  if (hour >= DINNER_DUE_HOUR) due.push(DINNER)
  return {
    key,
    label,
    dueMainMeals: due,
    upcomingMainMeals: [BREAKFAST, LUNCH, DINNER].filter((meal) => !due.includes(meal))
  }
}

/** 「HH:mm」形式，供界面和提示词显示当前时刻。 */
function timeLabel(now: number): string {
  const date = new Date(now)
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  return `${hh}:${mm}`
}

export const MealClock = {
  BREAKFAST,
  LUNCH,
  DINNER,
  phaseOf,
  timeLabel
}

/**
 * 以「现在几点」为输入的一天餐次时钟。
 *
 * 只回答两件事：现在处于一天里的哪个时段；哪些正餐已经过了惯常用餐时间。
 * 用于在「今天还没过完」时，避免把还没到时间的餐次当成漏餐，也避免在错误时段
 * 提醒与定时服用相关的饮食安排。不含任何营养、热量或份量含义。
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

function phaseOf(now: number): MealPhase {
  const hour = new Date(now).getHours()
  const due: string[] = []
  if (hour >= BREAKFAST_DUE_HOUR) due.push(BREAKFAST)
  if (hour >= LUNCH_DUE_HOUR) due.push(LUNCH)
  if (hour >= DINNER_DUE_HOUR) due.push(DINNER)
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

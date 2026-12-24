/* [INPUT]: 依赖 ../engine/MealClock（phaseOf/timeLabel）、../engine/EatingMethod（plan/staticDigestNote/formatDuration/formatMinutes）与本地时区时间格式 */
/* [OUTPUT]: 导出 DayMealInput/DayReviewInput 接口与工厂、MealReview（SYSTEM_PROMPT、systemPrompt、dayUserText、daySignature、maxTokens 等） */
/* [POS]: core/ai 的当日饮食小结提示词、用户文本与缓存键，对应 Android app/ai/MealReview.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { EatingMethod, formatDuration, formatMinutes, type EatingScheduleInput } from '../engine/EatingMethod'
import { MealClock } from '../engine/MealClock'

/** 一天里的一餐（供当日小结使用）：名称、分类、可选估算热量、情境与餐后体感。 */
export interface DayMealInput {
  mealType: string
  eatenAt: number
  foods: string[]
  categories: string[]
  /** 这一餐里已识别包装的配料原文。没有则为空。 */
  ingredients: string[]
  review: string
  kcal: number | null
  context: string
  satiety: string
  feelings: Set<string>
}

export type DayMealInputInit = Pick<DayMealInput, 'mealType' | 'eatenAt' | 'foods' | 'categories'> &
  Partial<Pick<DayMealInput, 'ingredients' | 'review' | 'kcal' | 'context' | 'satiety' | 'feelings'>>

export function DayMealInput(init: DayMealInputInit): DayMealInput {
  return {
    mealType: init.mealType,
    eatenAt: init.eatenAt,
    foods: init.foods,
    categories: init.categories,
    ingredients: init.ingredients ?? [],
    review: init.review ?? '',
    kcal: init.kcal ?? null,
    context: init.context ?? '',
    satiety: init.satiety ?? '',
    feelings: init.feelings ?? new Set<string>()
  }
}

/** 当天小结的输入（融合膳食结构 + 估算营养进度 + 餐后体感 + 进食节律 + 饮食流派 + 个人目标）。 */
export interface DayReviewInput {
  dateLabel: string
  meals: DayMealInput[]
  waterMl: number
  /** 本地规则引擎给出的膳食结构摘要（多样性、需注意的维度、特定人群关注点）。 */
  structureSummary: string
  /** 估算营养与目标对照（可选，例如「已摄入约 1240/1900 kcal，蛋白 58/95g」）。 */
  nutritionSummary: string
  /** 用户的个人情况与目标（人群、饮食目标、忌口等，来自本地记忆），用于个性化解读。 */
  profile: string
  /**
   * 生成点评的时刻；大于 0 表示「今天、而且可能还没过完」。
   * 为 0 时按完整一天处理（历史日期或单测）。
   */
  nowMillis: number
  /** 可选：用户的进食方法与自定义时间窗配置（如 16+8 08:00–16:00、戒夜宵等）。 */
  eatingSchedule?: EatingScheduleInput | null
  /** 可选：用户当前选中的饮食流派名（如「地中海饮食」「控碳水」）。 */
  dietSchoolTitle?: string
}

export type DayReviewInputInit = Pick<DayReviewInput, 'dateLabel' | 'meals'> &
  Partial<
    Pick<
      DayReviewInput,
      'waterMl' | 'structureSummary' | 'nutritionSummary' | 'profile' | 'nowMillis' | 'eatingSchedule' | 'dietSchoolTitle'
    >
  >

export function DayReviewInput(init: DayReviewInputInit): DayReviewInput {
  return {
    dateLabel: init.dateLabel,
    meals: init.meals,
    waterMl: init.waterMl ?? 0,
    structureSummary: init.structureSummary ?? '',
    nutritionSummary: init.nutritionSummary ?? '',
    profile: init.profile ?? '',
    nowMillis: init.nowMillis ?? 0,
    eatingSchedule: init.eatingSchedule ?? null,
    dietSchoolTitle: init.dietSchoolTitle ?? ''
  }
}

/**
 * 当日饮食小结的提示词与缓存键。
 */
const TIMEOUT_MS = 30_000

const MAX_TOKENS = 400

const SYSTEM_PROMPT = `你是「食鉴 NutriLens」App 里的温暖饮食陪伴助手，负责在用户记录一天的饮食后给一段简短、贴心、务实的小结。

写作要求：
1. 先用一句话给温暖的整体判断，再说 1–2 句具体观察，总长 2–4 句、不超过 120 字。
2. 只根据给出的食物、分类、估算宏量、餐后体感与结构摘要说话，不要编造未给出的数字或食物。
2b. 食物若是混合饮品或调配饮料，按其中的主要食材分开看营养，不要只评价饮料这个名字。例如姜黄柠檬饮要分别看姜黄和柠檬。给出了配料表时，以配料表里靠前的食材为准；没有配料表时只拆名称里能确定的食材，不确定的不要编。
3. 关注结构（蔬果、蛋白、全谷、油盐）、规律与饱腹/体感反馈；给了估算热量或蛋白目标时，顺带点出余量或蛋白缺口，但绝不制造热量焦虑。
3b. 若用户消息说明「今天还没过完」，只评价已经到时间的餐次：未到时间的餐次不算漏餐，也不要因此说三餐不规律；重点说现在已经吃得如何，以及接下来怎么补。
3c. 若给出了「进食方法/节律」（如 16+8、14+10、睡前禁食、进餐顺序）或「饮食流派」：必须严格遵守用户的进食窗口与主动跳过的餐次——不在窗口内的餐次（如早吃型 16+8 不吃晚餐、晚吃型 16+8 不吃早餐）绝不算漏餐，也绝对不要建议去安排那一餐；若今日进食窗口已收口或已过最晚进食时间，不再推荐今晚吃东西，只提醒补水/无糖茶并把营养缺口留到明日开窗首餐。
4. 给出一条具体可照抄的下一步建议（须贴合当前时段、进食窗口与饮食流派，例如窗口内下一餐或明日开窗首餐怎么补），像了解用户的朋友，不说教。
4b. 若给出了「个人情况与目标」、特定人群关注或餐后体感（如犯困/胀气/吃撑），请结合它说明「对你意味着什么」并回应体感；没有提供时不要臆测。
5. 不做疾病诊断，不给药物、剂量或治疗方案；涉及疾病时建议咨询医生或注册营养师。
6. 用中文口语，不用 Markdown、不用项目符号。
7. 若「个人情况与目标」提到需要定时服用的药物（如随餐、早餐后），只在当前时段与它相关时提一句饮食安排；其他时段不要重复提醒服药，也不建议改变药量或服用时间。`

function timeLabel(epochMillis: number): string {
  const d = new Date(epochMillis)
  const hh = String(d.getHours()).padStart(2, '0')
  const mm = String(d.getMinutes()).padStart(2, '0')
  return `${hh}:${mm}`
}

function systemPrompt(): string {
  return SYSTEM_PROMPT
}

function dayUserText(input: DayReviewInput): string {
  const out: string[] = []
  const nowForPlan = input.nowMillis > 0 ? input.nowMillis : null
  const plan = input.eatingSchedule ? EatingMethod.plan(input.eatingSchedule, input.meals, nowForPlan) : null
  const activePlan = plan && plan.active ? plan : null
  const phase = input.nowMillis > 0 ? MealClock.phaseOf(input.nowMillis, activePlan) : null
  const dayInProgress =
    phase !== null &&
    !(activePlan && activePlan.eatingClosedToday) &&
    (phase.upcomingMainMeals.length > 0 ||
      (activePlan !== null &&
        activePlan.isTimeRestricted &&
        activePlan.windowPhase === 'in_window'))

  out.push(
    dayInProgress
      ? `请小结今天到目前为止的饮食（${input.dateLabel}）：`
      : `请小结这一天的饮食（${input.dateLabel}）：`
  )
  if (phase !== null) {
    const time = MealClock.timeLabel(input.nowMillis)
    if (activePlan && activePlan.eatingClosedToday) {
      out.push(`现在是 ${time}（${phase.label}），今日进食窗口已收口，今天不再安排进食。`)
    } else if (activePlan && activePlan.fastingBeforeOpen) {
      out.push(`现在是 ${time}（${phase.label}），目前仍在开窗前的空腹期（目标窗口 ${activePlan.targetWindowText}），不要催促现在进食。`)
    } else if (phase.upcomingMainMeals.length > 0) {
      out.push(`现在是 ${time}（${phase.label}），今天还没过完。`)
      out.push(`还没到时间的餐次：${phase.upcomingMainMeals.join('、')}（不要当成漏餐或没吃）。`)
    } else if (
      activePlan &&
      activePlan.isTimeRestricted &&
      activePlan.windowPhase === 'in_window' &&
      activePlan.windowEndMinutes !== null
    ) {
      const leftText =
        activePlan.remainingWindowMinutes !== null ? formatDuration(activePlan.remainingWindowMinutes) : ''
      out.push(
        `现在是 ${time}（${phase.label}），今日常规正餐已过点，但距离 ${formatMinutes(activePlan.windowEndMinutes)} 关窗还有约 ${leftText}。`,
      )
    } else {
      out.push(`现在是 ${time}（${phase.label}）。`)
    }
  }
  if (input.meals.length === 0) {
    out.push('今天还没有记录任何餐食。')
  } else {
    for (const meal of input.meals) {
      const foods = meal.foods.length === 0 ? '未记录具体食物' : meal.foods.join('、')
      const cats = meal.categories.length === 0 ? '' : `（${meal.categories.join('、')}）`
      const ingredients = meal.ingredients
        .map((it) => it.trim())
        .filter((it) => it !== '')
        .slice(0, 3)
        .join('；')
        .slice(0, 180)
      const extra: string[] = []
      if (meal.kcal !== null && meal.kcal > 0) extra.push(`约${meal.kcal}kcal`)
      if (meal.context.trim() !== '') extra.push(meal.context)
      if (meal.satiety.trim() !== '') extra.push(meal.satiety)
      if (meal.feelings.size > 0) extra.push('餐后' + Array.from(meal.feelings).join('/'))
      const suffix = extra.length === 0 ? '' : ` [${extra.join('·')}]`
      out.push(`- ${meal.mealType} ${timeLabel(meal.eatenAt)}：${foods}${cats}${suffix}`)
      if (ingredients !== '') out.push(`  配料：${ingredients}`)
    }
  }
  if (input.waterMl > 0) out.push(`饮水：约 ${input.waterMl} ml`)
  if (input.nutritionSummary.trim() !== '') out.push(`营养估算进度：${input.nutritionSummary}`)
  if ((input.dietSchoolTitle ?? '').trim() !== '') {
    out.push(`饮食流派偏好：${input.dietSchoolTitle!.trim()}`)
  }
  if (activePlan) {
    out.push(
      `进食方法/节律：${activePlan.method.title}${activePlan.targetWindowText ? `（${activePlan.targetWindowText}）` : ''}；${activePlan.scheduleSummary}`,
    )
    if (activePlan.skippedMainMeals.length > 0) {
      out.push(
        `注意：用户不安排${activePlan.skippedMainMeals.join('、')}，绝不要当成漏餐，也绝不要建议安排${activePlan.skippedMainMeals.join('、')}。`,
      )
    }
  } else if (plan && plan.isFastingSchool) {
    out.push('进食节律：用户偏好间歇性禁食/轻断食，两餐节奏属正常，不要强求三餐或额外加餐。')
  }
  if (input.profile.trim() !== '') out.push(`个人情况与目标：${input.profile}`)
  if (input.structureSummary.trim() !== '') out.push(`膳食结构评估：${input.structureSummary}`)

  if (activePlan && activePlan.eatingClosedToday && input.meals.length > 0) {
    out.push(
      `请按系统要求输出 2–4 句中文小结：总结今天已吃餐食，不要建议今晚再吃东西；如需补齐营养缺口，请把下一步建议安排在${activePlan.tomorrowFirstMealLabel}。`,
    )
  } else if (phase !== null && phase.upcomingMainMeals.length > 0 && input.meals.length > 0) {
    const windowHint =
      activePlan && activePlan.isTimeRestricted && activePlan.windowEndMinutes !== null
        ? `（记得在 ${formatMinutes(activePlan.windowEndMinutes)} 关窗前完成）`
        : activePlan && activePlan.method.id === 'no_late_snack'
          ? `（在 ${formatMinutes(activePlan.cutoffMinutes ?? 20 * 60)} 前结束）`
          : ''
    out.push(
      `请按系统要求输出 2–4 句中文小结：先评价现在已经吃了的餐食，再说后面几顿（${phase.upcomingMainMeals.join('、')}）怎么补${windowHint}。`,
    )
  } else if (
    activePlan &&
    activePlan.isTimeRestricted &&
    activePlan.windowPhase === 'in_window' &&
    input.meals.length > 0
  ) {
    const closeText = activePlan.windowEndMinutes !== null ? formatMinutes(activePlan.windowEndMinutes) : ''
    const lead = activePlan.skippedMainMeals.includes('晚餐')
      ? '今日不安排常规晚餐'
      : '今日常规正餐已过点'
    out.push(
      `请按系统要求输出 2–4 句中文小结：评价今天已吃餐食；${lead}，如有明显缺口可建议在 ${closeText} 关窗前轻量补充，否则建议留到${activePlan.tomorrowFirstMealLabel}。`,
    )
  } else {
    out.push('请按系统要求输出 2–4 句中文小结，指出最值得调整的一点。')
  }
  return out.join('\n')
}

/**
 * 小结缓存键：日期、各餐食物/分类/体感/热量、饮水、营养进度、结构摘要、画像、进食节律与流派任一变化都需要重新生成。
 */
function daySignature(input: DayReviewInput): string {
  let out = ''
  out += input.dateLabel + '|'
  for (const meal of input.meals) {
    out += meal.mealType + '@' + meal.eatenAt + ':'
    for (const food of meal.foods) out += food + ','
    out += '|' + meal.categories.join(',')
    if (meal.ingredients.length > 0) out += '|ingredients=' + meal.ingredients.join(',')
    if (meal.kcal !== null) out += '|' + meal.kcal
    if (meal.context.trim() !== '') out += '|' + meal.context
    if (meal.satiety.trim() !== '') out += '|' + meal.satiety
    if (meal.feelings.size > 0) out += '|' + Array.from(meal.feelings).sort().join(',')
    out += '#'
  }
  out += 'water=' + input.waterMl
  out += '|nut=' + input.nutritionSummary
  out += '|structure=' + input.structureSummary
  out += '|profile=' + input.profile
  if ((input.dietSchoolTitle ?? '').trim() !== '') out += '|school=' + input.dietSchoolTitle!.trim()
  const nowForPlan = input.nowMillis > 0 ? input.nowMillis : null
  const plan = input.eatingSchedule ? EatingMethod.plan(input.eatingSchedule, input.meals, nowForPlan) : null
  if (plan && (plan.active || plan.isFastingSchool)) {
    out += `|eating=${plan.method.id}:${plan.targetWindowText ?? ''}:${plan.windowPhase}`
  }
  if (input.nowMillis > 0) {
    out += '|phase=' + MealClock.phaseOf(input.nowMillis, plan && plan.active ? plan : null).key
  }
  return out
}

export const MealReview = {
  TIMEOUT_MS,
  maxTokens: MAX_TOKENS,
  systemPrompt,
  dayUserText,
  daySignature
}

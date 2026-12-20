/* [INPUT]: 依赖 ../engine/MealClock（phaseOf/timeLabel）与本地时区时间格式 */
/* [OUTPUT]: 导出 DayMealInput/DayReviewInput 接口与工厂、MealReview（SYSTEM_PROMPT、systemPrompt、dayUserText、daySignature、maxTokens 等） */
/* [POS]: core/ai 的当日饮食小结提示词、用户文本与缓存键，对应 Android app/ai/MealReview.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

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

/** 当天小结的输入（融合膳食结构 + 估算营养进度 + 餐后体感 + 个人目标）。 */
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
}

export type DayReviewInputInit = Pick<DayReviewInput, 'dateLabel' | 'meals'> &
  Partial<Pick<DayReviewInput, 'waterMl' | 'structureSummary' | 'nutritionSummary' | 'profile' | 'nowMillis'>>

export function DayReviewInput(init: DayReviewInputInit): DayReviewInput {
  return {
    dateLabel: init.dateLabel,
    meals: init.meals,
    waterMl: init.waterMl ?? 0,
    structureSummary: init.structureSummary ?? '',
    nutritionSummary: init.nutritionSummary ?? '',
    profile: init.profile ?? '',
    nowMillis: init.nowMillis ?? 0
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
3b. 若用户消息说明「今天还没过完」，只评价已经到时间的餐次：未到时间的餐次不算漏餐，也不要因此说三餐不规律；重点说现在已经吃得如何，以及后面几顿怎么补。
4. 给出一条具体可照抄的下一步建议（例如「晚餐加一份清炒西兰花 + 掌心大小鱼或豆腐」），像了解用户的朋友，不说教。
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
  const phase = input.nowMillis > 0 ? MealClock.phaseOf(input.nowMillis) : null
  const dayInProgress = phase !== null && phase.upcomingMainMeals.length > 0
  out.push(
    dayInProgress
      ? `请小结今天到目前为止的饮食（${input.dateLabel}）：`
      : `请小结这一天的饮食（${input.dateLabel}）：`
  )
  if (phase !== null) {
    const time = MealClock.timeLabel(input.nowMillis)
    if (phase.upcomingMainMeals.length > 0) {
      out.push(`现在是 ${time}（${phase.label}），今天还没过完。`)
      out.push(`还没到时间的餐次：${phase.upcomingMainMeals.join('、')}（不要当成漏餐或没吃）。`)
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
  if (input.profile.trim() !== '') out.push(`个人情况与目标：${input.profile}`)
  if (input.structureSummary.trim() !== '') out.push(`膳食结构评估：${input.structureSummary}`)
  out.push(
    dayInProgress && input.meals.length > 0
      ? '请按系统要求输出 2–4 句中文小结：先评价现在已经吃了的餐食，再说后面几顿（' +
          phase!.upcomingMainMeals.join('、') +
          '）怎么补。'
      : '请按系统要求输出 2–4 句中文小结，指出最值得调整的一点。'
  )
  return out.join('\n')
}

/**
 * 小结缓存键：日期、各餐食物/分类/体感/热量、饮水、营养进度、结构摘要、画像任一变化都需要重新生成。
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
  if (input.nowMillis > 0) out += '|phase=' + MealClock.phaseOf(input.nowMillis).key
  return out
}

export const MealReview = {
  TIMEOUT_MS,
  maxTokens: MAX_TOKENS,
  systemPrompt,
  dayUserText,
  daySignature
}

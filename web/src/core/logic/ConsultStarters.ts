/* [INPUT]: 依赖 ../engine/EatingMethod 的 EatingMealPlan 与 ../engine/SeasonalVegetables 的当季蔬菜数据 */
/* [OUTPUT]: 导出 ConsultStarters（DEFAULT/build/isFoodTitle/slotOf） */
/* [POS]: core/logic 的咨询空态开场问题生成，对应 Android app/vm/ConsultStarters.kt；失败或未配置 AI 时供 AppModel 回调使用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { EatingMealPlan } from '../engine/EatingMethod'
import { SeasonalVegetables } from '../engine/SeasonalVegetables'

/**
 * 咨询页空态的三个开场问题。
 * 结合用户最近扫过/吃过/记过的东西、当前时段、进食节律与当季食材本地生成，
 * 避免“减脂晚餐怎么吃”这类老套教科书问法；支持按 variant 轮换（供「换一批」使用）。
 */

const DEFAULT: readonly string[] = [
  '轻食沙拉淋芝麻酱，热量其实比盖浇饭还高吗？',
  '配料表里的“0 蔗糖”和“零添加”，藏着哪些文字游戏？',
  '吃完午饭总犯晕碳，改一下吃饭顺序真的管用吗？',
]

const DEFAULT_NO_DINNER: readonly string[] = [
  '不吃晚餐，白天两餐怎么搭才能把蛋白和蔬菜吃够？',
  '空腹期嘴馋想嚼点东西，有哪些不破窗的缓解法？',
  '配料表里的“0 蔗糖”和“零添加”，藏着哪些文字游戏？',
]

const GOAL_WORDS = ['减脂', '减肥', '增重', '增肌', '控糖', '血糖', '备孕', '孕期']
const HEALTH_WORDS = ['高血压', '高血脂', '痛风', '过敏', '乳糖', '素食', '糖尿病', '肾病']

/** 扫描记录里常见的非食品标题，不能套进「适合经常吃吗」。 */
const NON_FOOD_TITLES = [
  '营养成分表', '配料表', '食品标签', '识别结果', '标签', '未知', '未识别',
  'nutrition', 'ingredient', 'label',
]

/** 真食品名才可套进「适合经常吃吗」；纯标签类标题会生成怪句。 */
export function isFoodTitle(title: string): boolean {
  const t = title.trim()
  if (t.length < 2) return false
  const lower = t.toLowerCase()
  return NON_FOOD_TITLES.every((it) => lower !== it.toLowerCase() && !lower.startsWith(it.toLowerCase()))
}

/** 当前时段：一天里不同时间，用户打开咨询页想问的事不一样。 */
export function consultSlotOf(now: number): string {
  const hour = new Date(now).getHours()
  if (hour >= 5 && hour <= 9) return '早餐'
  if (hour >= 10 && hour <= 11) return '上午'
  if (hour >= 12 && hour <= 14) return '午餐'
  if (hour >= 15 && hour <= 17) return '下午'
  if (hour >= 18 && hour <= 21) return '晚餐'
  if (hour >= 22 && hour <= 23) return '晚上'
  return '深夜'
}

function rotate<T>(items: readonly T[], offset: number): T[] {
  if (items.length <= 1) return [...items]
  const shift = ((offset % items.length) + items.length) % items.length
  return [...items.slice(shift), ...items.slice(0, shift)]
}

function seasonalQuestions(now: number): string[] {
  const month = SeasonalVegetables.currentMonth(now)
  const peak = SeasonalVegetables.inSeasonForMonth(month).slice(0, 3)
  const off = SeasonalVegetables.entries.filter((v) => !SeasonalVegetables.isInSeason(v, month))
  const out: string[] = []
  if (peak.length >= 2) {
    out.push(`${month}月正当时的${peak[0].name}和${peak[1].name}，怎么搭最鲜又不吸油？`)
  } else if (peak.length === 1) {
    out.push(`${month}月吃当季${peak[0].name}，怎么做法最保留营养？`)
  }
  if (off.length > 0 && peak.length > 0) {
    out.push(`${month}月买${off[0].name}算反季菜吗，换成${peak[0].name}有什么讲究？`)
  }
  return out
}

function timeQuestions(slot: string, now: number, plan?: EatingMealPlan | null, variant = 0): string[] {
  const seasonal = seasonalQuestions(now)
  if (plan && plan.active) {
    const skipsDinner = plan.skippedMainMeals.includes('晚餐')
    const skipsBreakfast = plan.skippedMainMeals.includes('早餐')
    if (plan.eatingClosedToday) {
      return rotate(
        [
          '空腹期嘴馋想嚼点东西，喝黑咖啡、淡茶还是气泡水不破窗？',
          `${plan.tomorrowFirstMealLabel}第一口先吃蛋白还是蔬菜，血糖更稳？`,
          '进食窗里吃得急，怎样避免掉肌肉又吃够全天蛋白？',
          ...seasonal,
          '轻断食关窗后突然口渴或头晕，补电解质算破窗吗？',
        ],
        variant * 2,
      )
    }
    if (plan.fastingBeforeOpen) {
      return rotate(
        [
          '开窗前空腹喝美式或无糖茶，会刺激胃还是帮燃脂？',
          '今天开窗第一餐直接吃碳水，血糖会坐过山车吗？',
          skipsBreakfast
            ? '不吃早餐把热量留给午晚两餐，怎么配才不容易犯晕碳？'
            : '限时进食期间怎样安排主食和蛋白，才不容易掉肌肉？',
          ...seasonal,
          '空腹晨练完离进食窗还有两小时，到底该不该提前开窗？',
        ],
        variant * 2,
      )
    }
    if (skipsDinner && (slot === '午餐' || slot === '下午' || slot === '晚餐' || slot === '晚上')) {
      return rotate(
        [
          '不吃晚餐，白天两餐怎么搭才能把蛋白和蔬菜吃够？',
          '关窗前最后一顿怎么吃，晚上八点才不容易饿到心慌？',
          `${plan.tomorrowFirstMealLabel}怎么配，既扛饿又不会一早犯困？`,
          ...seasonal,
          '早吃型 16+8 遇到朋友聚餐，偶尔调一次窗口影响大吗？',
        ],
        variant * 2,
      )
    }
    if (skipsBreakfast && (slot === '早餐' || slot === '上午')) {
      return rotate(
        [
          '上午空腹除了白水，还能喝什么提神又不破窗？',
          '午晚两餐怎么分配主食和蛋白，才不会下午掉精力？',
          '开窗第一餐先喝汤还是先吃菜，饱腹感差别大吗？',
          ...seasonal,
          '跳过早餐容易胆结石吗，日常有什么要留意的？',
        ],
        variant * 2,
      )
    }
    if (plan.method.id === 'no_late_snack' && (slot === '晚上' || slot === '深夜')) {
      return rotate(
        [
          '睡前禁食突然馋得不行，喝温洋甘菊茶还是刷个牙更管用？',
          '明天早餐怎么搭，能把今天没吃够的营养顺手补上？',
          '晚餐加哪类慢消化食物，最容易稳稳顶饱到睡前？',
          ...seasonal,
        ],
        variant * 2,
      )
    }
  } else if (plan && plan.isFastingSchool && (slot === '晚餐' || slot === '晚上' || slot === '深夜')) {
    return rotate(
      [
        '轻断食空腹期有点饿，喝黑咖啡、无糖茶还是电解质水不破窗？',
        '轻断食每天两餐怎么配，才能吃够蛋白和深色蔬菜？',
        '明日开窗首餐先吃什么，血糖和饱腹感最稳？',
        ...seasonal,
      ],
      variant * 2,
    )
  }

  let base: string[]
  switch (slot) {
    case '早餐':
      base = [
        '早餐喝燕麦奶配全麦吐司，其实升糖比白米粥还快吗？',
        '早上只吃鸡蛋和黑咖啡，到十点半就手抖是怎么回事？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '豆浆油条和拿铁贝果，哪个对上午精力拖累更大？',
        '隔夜燕麦放冰箱一宿，抗性淀粉真的会变多吗？',
        '早餐第一口先吃水果，会不会比先吃鸡蛋更容易犯困？',
      ]
      break
    case '上午':
      base = [
        '0 蔗糖酸奶配料表里，藏着哪些容易忽略的升糖陷阱？',
        '上午喝一瓶 NFC 果汁，和直接啃一个苹果差别有多大？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '同样标“全麦面包”，配料表排第几位才不是假全麦？',
        '上午嘴馋抓两把每日坚果，为什么热量不知不觉就超了？',
        '办公室冲挂耳咖啡还是无糖乌龙茶，更适合上午稳精力？',
      ]
      break
    case '午餐':
      base = [
        '轻食沙拉淋满焙煎芝麻酱，热量其实比盖浇饭还高吗？',
        '午饭吃完总犯“晕碳”，改一下吃饭顺序真的管用吗？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '麻辣烫自选怎么挑，能吃得过瘾又避开高钠油汤？',
        '同样吃米饭，放凉一点再吃或换杂粮饭，升糖差多少？',
        '午餐太咸了，下午喝椰子水或吃香蕉真能帮排钠吗？',
      ]
      break
    case '下午':
      base = [
        '下午三点疯狂想吃甜食，是缺碳水还是午饭蛋白没吃够？',
        '点奶茶选三分糖换鲜奶，实际还会喝进去几块方糖？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '黑巧克力配无糖气泡水，真的能压住下午茶嘴馋吗？',
        '无糖苏打饼干当办公室零食，为什么越吃越渴还扛不了饿？',
        '下班前去健身，提前 40 分钟吃香蕉还是全麦面包更好？',
      ]
      break
    case '晚餐':
      base = [
        '晚饭只啃水煮鸡胸和生菜，为什么坚持三天就想暴食？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '晚上吃火锅怎么挑锅底和蘸料，第二天脸不容易肿？',
        '下班累到不想开火，10 分钟能搞定哪些低负担家常菜？',
        '晚上吃主食真的会直接囤脂肪，还是看全天总热量？',
        '夜跑完九点到家，到底该不该补一顿碳水和蛋白？',
      ]
      break
    case '晚上':
      base = [
        '晚上十点饿得睡不着，吃毛豆还是无糖酸奶负担更小？',
        '睡前喝温牛奶助眠是真的，还是心理安慰占大头？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '晚上吃重口夜宵第二天水肿，醒来喝黑咖啡管用吗？',
        '晚上刷手机总想嚼脆脆的零食，有什么低负担平替？',
        '同样是宵夜，烤串去皮和关东煮萝卜海带，钠含量差多少？',
      ]
      break
    default:
      base = [
        '熬夜加班饿得心慌，吃什么既稳血糖又不影响一会儿睡觉？',
        '睡眠不足 6 小时，第二天为什么会疯狂想吃炸鸡奶茶？',
        ...(seasonal[0] ? [seasonal[0]] : []),
        '半夜醒来口干想喝东西，温水、淡茶还是电解质水合适？',
        '熬完夜第二天第一顿，怎么吃能把精力快速拉回来？',
        '夜班作息颠倒，三餐和喝水节律该怎么顺着班次排？',
      ]
      break
  }
  return rotate(base, variant * 2)
}

function mealQuestionFor(mealCount: number, slot: string, plan?: EatingMealPlan | null): string {
  if (plan && plan.active) {
    if (plan.eatingClosedToday) {
      return `今天已记 ${mealCount} 餐，${plan.tomorrowFirstMealLabel}第一口怎么配更稳？`
    }
    if (plan.fastingBeforeOpen) {
      return `今天开窗后第一餐怎么搭，血糖和饱腹感最稳？`
    }
    const skipsDinner = plan.skippedMainMeals.includes('晚餐')
    if (skipsDinner) {
      if (slot === '早餐' || slot === '上午') return `今天已记 ${mealCount} 餐，午餐补点什么最合适？`
      return `今天已记 ${mealCount} 餐，关窗前还需要补哪类营养？`
    }
    if (plan.isTimeRestricted) {
      if (slot === '早餐' || slot === '上午') return `今天已记 ${mealCount} 餐，窗口内下一餐怎么补短板？`
      if (slot === '午餐' || slot === '下午') return `今天已记 ${mealCount} 餐，关窗前这顿怎么配更扛饿？`
      return `今天已记 ${mealCount} 餐，${plan.tomorrowFirstMealLabel}怎么配更稳？`
    }
    if (plan.method.id === 'no_late_snack' && (slot === '晚上' || slot === '深夜')) {
      return `今天已记 ${mealCount} 餐，明天早餐怎么补齐今天短板？`
    }
  } else if (plan && plan.isFastingSchool && (slot === '晚餐' || slot === '晚上' || slot === '深夜')) {
    return `今天已记 ${mealCount} 餐，明日开窗首餐怎么配更稳？`
  }
  if (slot === '早餐' || slot === '上午') {
    return `今天已记 ${mealCount} 餐，午餐补点什么能让结构更齐？`
  }
  if (slot === '午餐' || slot === '下午') {
    return `今天已记 ${mealCount} 餐，晚餐怎么搭能补齐今天短板？`
  }
  if (slot === '晚餐' || slot === '晚上') {
    return `今天已记 ${mealCount} 餐，晚上饿了有什么低负担补救？`
  }
  return `今天已记 ${mealCount} 餐，现在加点什么最没负担？`
}

function build(
  scanTitles: readonly string[],
  mealCount: number,
  memoryTexts: readonly string[],
  recentConsultTitle: string | null,
  now: number = Date.now(),
  eatingPlan?: EatingMealPlan | null,
  variant = 0,
): string[] {
  const slot = consultSlotOf(now)
  const personal: string[] = []

  const firstFood = scanTitles.find((t) => isFoodTitle(t))
  if (firstFood !== undefined) {
    personal.push(`「${firstFood.slice(0, 14)}」配料和营养有什么暗坑，适合常吃吗？`)
  }
  if (mealCount > 0) {
    personal.push(mealQuestionFor(mealCount, slot, eatingPlan))
  }
  const goal = memoryTexts.find((text) => GOAL_WORDS.some((w) => text.includes(w)))
  if (goal !== undefined) {
    personal.push(`${goal.slice(0, 12)}，日常最容易踩的 2 个饮食误区是什么？`)
  }
  const health = memoryTexts.find((text) => HEALTH_WORDS.some((w) => text.includes(w)))
  if (health !== undefined) {
    personal.push(`${health.slice(0, 12)}，看配料表最该盯紧哪几个字？`)
  }
  if (personal.length < 3 && recentConsultTitle !== null && recentConsultTitle.trim().length > 0) {
    personal.push(`接着上次「${recentConsultTitle.slice(0, 12)}」继续聊聊`)
  }

  const defaults =
    eatingPlan &&
    ((eatingPlan.active && eatingPlan.skippedMainMeals.includes('晚餐')) || eatingPlan.isFastingSchool)
      ? DEFAULT_NO_DINNER
      : DEFAULT
  const timed = timeQuestions(slot, now, eatingPlan, variant)

  // variant === 0 时优先保留用户个性化问题；点击「换一批」(variant > 0) 时把时令/脑洞池混入轮换，保证每次点都有新鲜感。
  const merged =
    variant > 0
      ? [...timed.slice(0, 2), ...personal, ...timed.slice(2), ...defaults]
      : [...personal, ...timed, ...defaults]
  return [...new Set(merged)].slice(0, 3)
}

export const ConsultStarters = {
  DEFAULT,
  build,
  isFoodTitle,
  slotOf: consultSlotOf,
}


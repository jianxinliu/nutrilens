/* [INPUT]: 无外部依赖（用 Date 本地时区取小时，对齐 Kotlin Calendar.getInstance） */
/* [OUTPUT]: 导出 ConsultStarters（DEFAULT/build/isFoodTitle/slotOf） */
/* [POS]: core/logic 的咨询空态开场问题生成，对应 Android app/vm/ConsultStarters.kt；失败或未配置 AI 时供 AppModel 回调使用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 咨询页空态的三个开场问题。按用户最近扫过/吃过/记过的东西本地生成，不额外调模型。
 * 数据不足时按当前时段推测此刻最可能想问什么，再回落到通用问题，保证永远是 3 条。
 */

const DEFAULT: readonly string[] = [
  '帮我看看最近扫的食品哪个更健康？',
  '减脂期晚餐怎么搭配比较好？',
  '高血压要避开哪些食品？',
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

function timeQuestions(slot: string): string[] {
  switch (slot) {
    case '早餐':
      return ['早餐怎么搭配更扛饿？', '早上赶时间，路上能买点什么吃？', '空腹喝咖啡或牛奶要紧吗？']
    case '上午':
      return ['上午加餐吃什么不容易长胖？', '早饭没吃好，中午怎么补？', '工作时总想吃零食，怎么选？']
    case '午餐':
      return ['点外卖怎么选更健康？', '中午吃多少算合适？', '午餐重口味，晚餐怎么平衡？']
    case '下午':
      return ['下午想吃甜的，怎么选？', '下午茶怎么吃不影响晚饭？', '下午犯困，吃什么能提神又不长胖？']
    case '晚餐':
      return ['晚餐吃什么不容易长胖？', '晚餐吃太晚有影响吗？', '晚上应酬多，怎么控制？']
    case '晚上':
      return ['晚上饿了能吃点什么？', '睡前喝牛奶合适吗？', '夜宵怎么吃影响小一点？']
    default:
      return ['熬夜了，第二天饮食怎么调整？', '半夜饿了吃什么影响小？', '睡眠不足会影响体重吗？']
  }
}

function build(
  scanTitles: readonly string[],
  mealCount: number,
  memoryTexts: readonly string[],
  recentConsultTitle: string | null,
  now: number = Date.now(),
): string[] {
  const slot = consultSlotOf(now)
  const out = new Set<string>()

  const firstFood = scanTitles.find((t) => isFoodTitle(t))
  if (firstFood !== undefined) {
    out.add(`「${firstFood.slice(0, 14)}」适合经常吃吗？`)
  }
  if (mealCount > 0) {
    if (slot === '早餐' || slot === '上午') {
      out.add(`今天已记 ${mealCount} 餐，午餐怎么安排？`)
    } else if (slot === '午餐' || slot === '下午') {
      out.add(`今天已记 ${mealCount} 餐，晚餐怎么安排？`)
    } else if (slot === '晚餐' || slot === '晚上') {
      out.add(`今天已记 ${mealCount} 餐，晚上饿了能吃什么？`)
    } else {
      out.add(`今天已记 ${mealCount} 餐，现在想吃点什么合适？`)
    }
  }
  const goal = memoryTexts.find((text) => GOAL_WORDS.some((w) => text.includes(w)))
  if (goal !== undefined) {
    out.add(`${goal.slice(0, 12)}，平时怎么吃更合适？`)
  }
  const health = memoryTexts.find((text) => HEALTH_WORDS.some((w) => text.includes(w)))
  if (health !== undefined) {
    out.add(`${health.slice(0, 12)}，挑食品要注意什么？`)
  }
  if (out.size < 3 && recentConsultTitle !== null && recentConsultTitle.trim().length > 0) {
    out.add(`继续聊「${recentConsultTitle.slice(0, 12)}」`)
  }

  const merged = [...out, ...timeQuestions(slot), ...DEFAULT]
  return [...new Set(merged)].slice(0, 3)
}

export const ConsultStarters = {
  DEFAULT,
  build,
  isFoodTitle,
  slotOf: consultSlotOf,
}

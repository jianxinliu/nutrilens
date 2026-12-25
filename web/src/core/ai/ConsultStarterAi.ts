/* [INPUT]: 依赖 ./MiniJson（parse）与纯字符串上下文 */
/* [OUTPUT]: 导出 ConsultStarterAi（TIMEOUT_MS、MAX_TOKENS、SYSTEM_PROMPT、userText、parse） */
/* [POS]: core/ai 的咨询页空态开场问题提示词与解析，对应 Android app/ai/ConsultStarterAi.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { MiniJson } from './MiniJson'

/**
 * 咨询页空态开场问题：由模型根据最近使用上下文总结出 3 条短问题。
 * 本地模板只作失败回落，避免再拼出「营养成分表适合经常吃吗」这类怪句。
 */
const TIMEOUT_MS = 20_000
const MAX_TOKENS = 180

const SYSTEM_PROMPT = `你为饮食健康 App 的咨询页生成 3 个有新意、让人忍不住想点的开场问题按钮文案。
要求：
- 只输出严格 JSON：{"questions":["问题1","问题2","问题3"]}，不要解释、不要 Markdown。
- 每条 10–26 个汉字，像真人在日常吃饭、点外卖、逛超市时会脱口而出的具体好问题，用中文问号结尾。
- 【强约束：拒绝老套与教科书口吻】绝对禁止生成“减脂期晚餐怎么搭配比较好”“高血压要避开哪些食品”“早餐怎么搭配更扛饿”“下午想吃甜的怎么选”“多吃蔬菜有什么好处”这种泛泛而谈的陈词滥调！
- 【如何有新意】写出具体食物对比、反常识真相、配料表暗坑、真实生活场景或当季食材灵感——例如“轻食沙拉淋芝麻酱，热量其实比盖浇饭还高吗？”“0蔗糖酸奶配料表里藏着哪些升糖陷阱？”“12月正当时的白萝卜和冬笋怎么搭最鲜不吸油？”。
- 结合下方上下文（最近扫过的食品名、今日已记餐数、记忆里的目标/健康状况、当前时段、当季蔬菜、进食方法/时间窗、饮食流派）；没有某项就跳过，绝不编造用户没做过的事。
- 严格遵守「进食方法/时间窗」：用户不吃的餐次（如早吃型 16+8 不吃晚餐、晚吃型 16+8 不吃早餐）以及关窗/禁食期，绝不要生成违背其节律的问题，改为问窗口内怎么吃够蛋白、空腹期缓解技巧、明日开窗首餐怎么配等。
- 禁止把「营养成分表」「配料表」「识别结果」「标签」这类非食品名当成食物来问。
- 三条角度明显错开（例如：一条贴合用户记录或此刻饮食痛点、一条反常识/配料真相、一条当季食材或有趣的生活场景）。
- 不要医疗诊断口吻，不要推销。`

function userText(
  scanTitles: string[],
  mealCount: number,
  memoryTexts: string[],
  recentConsultTitle: string | null,
  timeSlot: string,
  eatingNote?: string | null,
  dietSchoolTitle?: string | null,
  seasonalVegNames?: string[] | null,
  shuffleSeed?: number,
): string {
  const out: string[] = []
  out.push(`当前时段：${timeSlot}`)
  if (scanTitles.length > 0) out.push('最近扫过的食品：' + scanTitles.slice(0, 5).join('、'))
  if (mealCount > 0) out.push(`今天已记 ${mealCount} 餐`)
  if (dietSchoolTitle && dietSchoolTitle.trim() !== '') {
    out.push('饮食流派：' + dietSchoolTitle.trim())
  }
  if (eatingNote && eatingNote.trim() !== '') {
    out.push('进食方法与当前状态：' + eatingNote.trim())
  }
  if (seasonalVegNames && seasonalVegNames.length > 0) {
    out.push('本月当季蔬菜参考：' + seasonalVegNames.slice(0, 4).join('、'))
  }
  if (memoryTexts.length > 0) out.push('相关记忆：' + memoryTexts.slice(0, 4).join('；'))
  if (recentConsultTitle !== null && recentConsultTitle.trim() !== '') {
    out.push('最近一次咨询：' + recentConsultTitle.slice(0, 20))
  }
  if (scanTitles.length === 0 && mealCount === 0 && memoryTexts.length === 0) {
    out.push('用户暂无近期记录，请结合当前时段、进食节律与本月当季蔬菜，给 3 个具体有趣、反常识或解决日常小痛点的问题。')
  }
  if (typeof shuffleSeed === 'number' && shuffleSeed > 0) {
    out.push(`（用户点了第 ${shuffleSeed} 次「换一批」，请换一套全新的切入角度，不要重复常见套话。）`)
  }
  out.push('请输出 JSON。')
  return out.join('\n')
}

function extractJsonObject(text: string): string {
  const start = text.indexOf('{')
  const end = text.lastIndexOf('}')
  return start >= 0 && end > start ? text.slice(start, end + 1) : text
}

function parse(text: string | null | undefined): string[] {
  let parsed: unknown
  try {
    parsed = MiniJson.parse(extractJsonObject(text ?? ''))
  } catch {
    return []
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) return []
  const root = parsed as Record<string, unknown>
  const items = root['questions']
  if (!Array.isArray(items)) return []
  const out: string[] = []
  for (const it of items) {
    if (typeof it !== 'string') continue
    const q = it.trim()
    if (q.length >= 4 && q.length <= 40 && !out.includes(q)) out.push(q)
  }
  return out.slice(0, 3)
}

export const ConsultStarterAi = {
  TIMEOUT_MS,
  MAX_TOKENS,
  SYSTEM_PROMPT,
  userText,
  parse
}

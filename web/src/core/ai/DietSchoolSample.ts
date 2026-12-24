/* [INPUT]: 依赖 ../engine/AdvisorKnowledge 的 AdvisorKnowledgeEntry 与 ../engine/DietSchoolFit 的 localizationNote */
/* [OUTPUT]: 导出 DietSchoolSample（TIMEOUT_MS、MAX_TOKENS、SYSTEM_PROMPT、systemPrompt、userText） */
/* [POS]: core/ai 的「一日食谱样例」提示词与用户文本，对应 Android app/ai/DietSchoolSample.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AdvisorKnowledgeEntry } from '../engine/AdvisorKnowledge'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import { EatingMethod, type EatingScheduleInput } from '../engine/EatingMethod'

/**
 * 按用户常吃食物与进食节律生成「一日食谱样例」的提示词。
 * 目标：少改动即可贴近所选流派，同时严格遵守用户的进食时间窗（如 16+8 不吃晚餐/不吃早餐）。
 */
const TIMEOUT_MS = 45_000
const MAX_TOKENS = 700

const SYSTEM_PROMPT = `你是「食鉴 NutriLens」里的饮食顾问，为用户生成一天的食谱样例。
目的是让用户用自己常吃的东西、少改动地贴近所选饮食流派，同时严格贴合用户的进食方法与时间窗，而不是炫技或开小灶。

硬性要求：
1. 优先使用「用户常吃食物」列表里的名称做替换与组合；列表没有的，只用中国超市/菜市场常见食材。
2. 本土化：地中海的橄榄油可用菜籽油、茶油等常见植物油；鱼类用鲈鱼带鱼虾等常见品种即可，不硬推进口三文鱼/奇亚籽等小众货。
3. 输出结构固定为中文，短句：先 1 句总说明（为何这样配、改动点），再按用户实际餐次列出菜名；每餐 2–4 个食物名即可。
3b. 若给出了「进食方法与时间窗」（如 16+8 早吃型不吃晚餐、晚吃型不吃早餐、睡前禁食、进餐顺序）：必须严格按窗口安排餐次并标出建议用餐时间——主动跳过的餐次不要列出，关窗后只写「仅喝水/无糖茶」即可；若未给出特殊进食方法，按 早餐/午餐/晚餐/加餐（可省略）列出。
4. 不要写克数、热量、营养素数值；不做疾病诊断；不推销补剂或药物。
5. 若流派是低 FODMAP / 孕期 / GLP-1 等特殊场景：只给温和框架，并写明需遵医嘱/营养师，不装作处方。
6. 不用 Markdown 表格；可用简单换行与「·」列表。总长控制在约 350 字以内。`

function systemPrompt(): string {
  return SYSTEM_PROMPT
}

function userText(
  school: AdvisorKnowledgeEntry,
  frequentFoods: [string, string][],
  recentFoods: string[] = [],
  eatingSchedule?: EatingScheduleInput | null,
): string {
  const out: string[] = []
  out.push(`请为用户生成贴近「${school.title}」的一日食谱样例。`)
  out.push(`流派结论：${school.summary}`)
  if (school.principles.length > 0) {
    out.push(`要点：${school.principles.join('；')}`)
  }
  if (school.howToPractice.length > 0) {
    out.push(`落地建议：${school.howToPractice.join('；')}`)
  }
  out.push(`本土化说明：${DietSchoolFit.localizationNote(school.id)}`)
  if (eatingSchedule) {
    const plan = EatingMethod.plan(eatingSchedule, [], null)
    if (plan.active) {
      out.push(
        `进食方法与时间窗：${plan.method.title}${plan.targetWindowText ? `（${plan.targetWindowText}）` : ''}；${plan.scheduleSummary}`,
      )
      if (plan.skippedMainMeals.length > 0) {
        out.push(`必须省略以下餐次（不要排进食谱）：${plan.skippedMainMeals.join('、')}。`)
      }
    }
  }
  if (frequentFoods.length > 0) {
    out.push('用户常吃（优先使用）：')
    for (const [name, cat] of frequentFoods.slice(0, 16)) {
      out.push(`- ${name}（${cat}）`)
    }
  } else {
    out.push('用户暂无足够常吃记录：请用中国家庭常见食材，并说明这是通用样例。')
  }
  if (recentFoods.length > 0) {
    out.push(`近几天还出现过：${recentFoods.slice(0, 12).join('、')}`)
  }
  out.push('请按系统要求输出一日样例。')
  return out.join('\n')
}

export const DietSchoolSample = {
  TIMEOUT_MS,
  MAX_TOKENS,
  SYSTEM_PROMPT,
  systemPrompt,
  userText
}

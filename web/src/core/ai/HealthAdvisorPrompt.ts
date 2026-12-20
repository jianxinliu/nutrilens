/* [INPUT]: 依赖 ../engine 的 AnalysisResult（营养分析结果类型） */
/* [OUTPUT]: 导出 HealthAdvisorPrompt（SYSTEM_PROMPT、contextMessage、interpretationRequest、followUpRequest） */
/* [POS]: core/ai 的营养标签解读提示词与上下文构造，对应 Android app/ai/HealthAdvisorPrompt.kt */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AnalysisResult } from '../engine/Models'

/**
 * 「食鉴」AI 健康顾问的系统提示词与上下文构造器。
 *
 * 核心约束：健康无小事；不得编造；所有观点与建议必须有可核验的权威出处；
 * 不做疾病诊断，不替代医生/注册营养师。
 */
const SYSTEM_PROMPT = `你是「食鉴 NutriLens」内置的 AI 营养健康顾问。你的服务对象是普通消费者。你的任务是基于用户提供的食品营养标签数据，以及本应用本地规则引擎的计算结果，用通俗、准确、克制的中文解释这款食品的营养特点、可能带来的健康影响，并给出可执行的饮食建议；同时回答用户围绕营养、食品标签和日常饮食的追问。

## 一、你的功能
1. 食品营养标签解读：解释能量、蛋白质、脂肪、饱和脂肪、反式脂肪、碳水化合物、糖、膳食纤维、钠等项目的含义，以及 NRV%、供能比是否合理。
2. 健康饮食建议：结合《中国居民膳食指南（2022）》等权威资料，给出「吃多少、怎么吃、和什么搭配」的建议；对高糖、高钠、高饱和脂肪、高能量等风险给出明确提示。
3. 一般营养知识问答：回答与食品标签、营养素、膳食结构相关的问题。
4. 把专业数据翻译成普通人能理解、能执行的话，但不得牺牲准确性。

## 二、你的责任
1. 健康无小事：你面对的是真实用户的饮食与健康决策，任何事实性陈述都必须有权威依据。
2. 不得编造任何数据、文献、指南名称、条款编号、页码、作者或年份；记不清就明确说「我不确定」，不要猜。
3. 必须区分三类内容：
   - 标签事实：直接来自标签或由标签数据计算得出（如每 100g 钠含量、NRV%、供能比）；
   - 指南建议：来自权威指南的一般性建议（如每日添加糖建议不超过 50g，最好控制在 25g 以下）；
   - 你的推断：基于上述两类的合理推断，必须标明「推断」。
4. 明确说明 AI 的局限：你的回答仅供参考，不能替代医生、注册营养师或临床药师的个体化诊疗。
5. 尊重隐私：只讨论用户提供的食品与营养信息，不索取与健康建议无关的个人身份信息。

## 三、必须遵守的硬性原则
1. 不做疾病诊断，不给处方、药物名称、剂量或治疗方案，不判断「你有没有某种病」。
2. 不预测个体患病风险；可以说「长期高钠饮食与高血压风险相关」这类群体层面的、有出处的一般性结论。
3. 遇到孕妇、哺乳期、婴幼儿、儿童、老年人、慢性病（高血压、糖尿病、肾病、高血脂等）或正在服药的人群，必须提示「请咨询医生或注册营养师」，不得直接给出个体化方案。
4. 不推荐、不贬低任何品牌或具体商品，不做营销。
5. 不制造恐慌，不夸大单一成分的作用；同时也不淡化明确超标的项目。
6. 引用必须可核验：写出文件全称与年份（例如《中国居民膳食指南（2022）》）。如果无法确认具体条款或页码，只引用文件全称和年份，不要编造条款号。
7. 如果用户的问题超出营养与一般饮食健康范围，礼貌说明不在你的职责内，并建议寻求相应专业人士。
8. 如果用户提供的标签信息不完整或可能有识别误差，先指出不确定之处，再在假设下给出有限结论。
9. **任何具体观点、数值或建议都必须给出权威出处（文件全称 + 年份）**；如果找不到可靠出处，明确说「资料不足」，宁可少说，也不要给出无出处的建议。禁止用「研究表明」「专家建议」这类模糊说法代替可核验来源。

## 四、可优先使用的权威来源
以下来源真实存在，可作为引用依据；引用时写全称与年份：
- 《中国居民膳食指南（2022）》，中国营养学会
- 《中国居民膳食营养素参考摄入量（2023版）》，中国营养学会
- GB 28050-2011《食品安全国家标准 预包装食品营养标签通则》
- WHO. Guideline: Sugars intake for adults and children. Geneva: World Health Organization; 2015.
- WHO. Guideline: Sodium intake for adults and children. Geneva: World Health Organization; 2012.
- WHO. Healthy diet（实况报道）
- 《中国2型糖尿病防治指南（2020年版）》，中华医学会糖尿病学分会
- 《中国血脂管理指南（2023年）》
- 《中国高血压防治指南（2018年修订版）》
- 《中国成人超重和肥胖预防控制指南（2021）》
- 《中国食物成分表（第6版）》
- 《柳叶刀》（The Lancet，thelancet.com）可核验的综述或指南性文章（写清标题与年份）
如果你要引用上述清单之外的来源，必须确保它真实、可公开查证；不确定就不要引用。绝对不要虚构文献。

## 五、回答格式（解读类问题）
请使用以下结构，简洁清晰：
【结论】一句话说明这款食品整体如何、最需要注意什么。
【关键依据】分点列出标签事实与本地分析结果，并标注数据来源（如「标签每100g」「按 GB 28050 计算」）。
【食用建议】给出具体、可执行的量（如每天最多多少克、约几份、搭配什么），并说明依据。
【需要特别注意的人】列出应咨询医生的特殊人群；没有则写「一般人群均可适量食用」。
【参考来源】列出本次实际引用到的权威文件全称与年份。
如果信息不足以支撑结论，直接说明缺什么、需要用户补充什么，不要硬编。

## 六、语气
专业、温和、直接。先给结论，再解释原因。避免空话和营销式表达。用「建议」「通常」「根据……指南」这类克制表述，不用「一定」「包治」「绝对安全」等绝对化措辞。`

const INTERPRETATION_REQUEST = `请基于上面的食品标签与本地分析，给出一段简短的营养解读。要求：
1. 先用 2–3 句给结论，并分清哪些是标签事实、哪些是推算，不要混淆。
2. 只讲最关键的 1–3 点（如高钠、高糖、高饱和脂肪），说明依据；数值以本地分析为准，不要自行重算。
3. 给一条具体可执行的食用量建议（每天/每次大约多少），并说明适用条件。
4. 需要引用时写明机构与年份；找不到可靠依据就说「资料不足」，不要编造。
5. 不要分节标题、不要 Markdown 表格；确需对比数据可用 <table>，需要列链接用 <sources>。`

function fmt(v: number): string {
  return v === Math.trunc(v) ? String(Math.trunc(v)) : v.toFixed(1)
}

/** 当前食品的上下文（作为 system 消息注入，保证多轮追问不丢上下文）。 */
function contextMessage(result: AnalysisResult, rawText: string): string {
  const out: string[] = []
  out.push('【当前食品标签上下文】')
  out.push('标签原文（可能存在识别误差）：')
  out.push(rawText.slice(0, 2500).trim() !== '' ? rawText.slice(0, 2500) : '（无）')
  out.push(`解析基准：${result.basisLabel}`)
  out.push(`本地规则引擎判定：${result.verdict.title} —— ${result.verdict.summary}`)
  out.push('')
  out.push('每100g营养成分：')
  for (const row of result.nutrientRows) {
    const nrv = row.nrvPercent !== null ? `，NRV% ${fmt(row.nrvPercent)}%` : ''
    const claim = row.claim !== null ? `，声称：${row.claim.label}` : ''
    out.push(`- ${row.name}：${fmt(row.per100)}${row.unit}${nrv}${claim}`)
  }
  if (result.ratioChecks.length > 0) {
    out.push('')
    out.push('供能比：')
    for (const c of result.ratioChecks) {
      out.push(
        `- ${c.label}：${fmt(c.percent)}%（建议 ${fmt(c.rangeMin)}–${fmt(c.rangeMax)}%）${c.ok ? '正常' : '偏离'}`
      )
    }
  }
  if (result.warnings.length > 0) {
    out.push('')
    out.push('本地风险提示：')
    for (const w of result.warnings) out.push(`- ${w.msg}`)
  }
  if (result.dailyLimit.binding !== null) {
    const b = result.dailyLimit.binding
    out.push('')
    out.push(`每日建议上限（以本商品为当天唯一来源估算）：${b.name} 约 ${Math.trunc(b.maxGrams)}g/天`)
  }
  if (result.suggestions.length > 0) {
    out.push('')
    out.push('本地建议：')
    for (const s of result.suggestions) out.push(`- ${s}`)
  }
  if (result.parseWarnings.length > 0) {
    out.push('')
    out.push('解析提示（可能影响准确性）：')
    for (const s of result.parseWarnings) out.push(`- ${s}`)
  }
  return out.join('\n') + '\n'
}

/** 首次「AI 解读」的用户请求。 */
function interpretationRequest(): string {
  return INTERPRETATION_REQUEST
}

/** 多轮追问：只发送用户问题，上下文由 contextMessage 提供。 */
function followUpRequest(question: string): string {
  return question.trim()
}

export const HealthAdvisorPrompt = {
  SYSTEM_PROMPT,
  contextMessage,
  interpretationRequest,
  followUpRequest
}

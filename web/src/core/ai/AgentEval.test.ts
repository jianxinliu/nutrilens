import { describe, expect, test } from 'vitest'
import { AI_LANG, AI_PROVIDERS, makeAiSettings } from '../data/AiSettings'
import { AdvisorCapabilities } from './AdvisorCapabilities'
import { AgentPrompt } from './AgentPrompt'

describe('AgentEval', () => {
  // ---------- 卡片解析 ----------
  test('cards_normalJson', () => {
    const [body, cards] = AgentPrompt.splitCards('结论一句话。\n<cards>["孩子能吃吗？","一天吃多少？","替代品"]</cards>')
    expect(body).toBe('结论一句话。')
    expect(cards).toEqual(['孩子能吃吗？', '一天吃多少？', '替代品'])
  })

  test('cards_absentGivesEmptyList', () => {
    const [body, cards] = AgentPrompt.splitCards('只有正文，没有卡片。')
    expect(body).toBe('只有正文，没有卡片。')
    expect(cards).toEqual([])
  })

  test('cards_partialMarkerHiddenWhileStreaming', () => {
    const [body, cards] = AgentPrompt.splitCards('正文内容<car')
    expect(body).toBe('正文内容')
    expect(cards).toEqual([])
  })

  test('cards_unclosedIgnored', () => {
    const [body, cards] = AgentPrompt.splitCards('正文\n<cards>["甲","乙"]')
    expect(body).toBe('正文')
    expect(cards).toEqual([])
  })

  test('cards_brokenJsonFallsBackToSplitting', () => {
    const [, cards] = AgentPrompt.splitCards('正文<cards>["孩子能吃吗？","一天吃多少？",]</cards>')
    expect(cards.length).toBeGreaterThanOrEqual(2)
    expect(cards).toContain('孩子能吃吗？')
  })

  test('cards_dedupAndCapAtSix', () => {
    const raw = Array.from({ length: 9 }, (_, i) => `"问题${i + 1}"`).join(',')
    const [, cards] = AgentPrompt.splitCards(`正文<cards>[${raw},"问题1"]</cards>`)
    expect(cards).toHaveLength(6)
    expect(cards).toEqual([...new Set(cards)])
  })

  test('cards_emptyEntriesFiltered', () => {
    const [, cards] = AgentPrompt.splitCards('正文<cards>["","  ","有效问题"]</cards>')
    expect(cards).toEqual(['有效问题'])
  })

  // ---------- 多选问题合成 ----------
  test('multi_singleQuestionUnchanged', () => {
    expect(AgentPrompt.multiQuestion(['孩子能吃吗？'])).toBe('孩子能吃吗？')
  })

  test('multi_multipleNumbered', () => {
    const q = AgentPrompt.multiQuestion(['孩子能吃吗？', '一天吃多少？'])
    expect(q).toContain('1. 孩子能吃吗？')
    expect(q).toContain('2. 一天吃多少？')
    expect(q.startsWith('请分别简要回答')).toBe(true)
  })

  // ---------- 提示词约束 ----------
  test('prompt_usesAdaptiveDepth', () => {
    const p = AgentPrompt.SYSTEM_PROMPT
    expect(p).toContain('回答深度（自适应')
    expect(p).toContain('300–450 字')
    expect(p).not.toContain('一般不超过 150 字')
    expect(p).toContain('全能营养健康顾问')
    expect(p).toContain('饮食流派')
    expect(p).toContain('健康生活方式')
    expect(p).toContain('lookup_advisor_knowledge')
  })

  test('prompt_requiresCardsEveryAnswer', () => {
    expect(AgentPrompt.SYSTEM_PROMPT).toContain(AgentPrompt.CARDS_OPEN)
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('3–5 个')
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('不要随手挑一个细节凑数')
  })

  test('prompt_noTablesOnPhone', () => {
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('不用 Markdown 表格')
  })

  test('prompt_forbidsFabrication', () => {
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('不得编造')
  })

  test('prompt_hasAuthoritativeSources', () => {
    for (const s of ['膳食指南（2022）', 'GB 28050', 'GB 7718', 'GB 2760-2024', 'WHO']) {
      expect(AgentPrompt.SYSTEM_PROMPT, `缺少权威依据：${s}`).toContain(s)
    }
  })

  test('prompt_followsUserLanguage', () => {
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('## 语言')
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('中文问就用中文')
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('英文问就用英文')
  })

  test('prompt_limitsScopeToFoodAndHealth', () => {
    const p = AgentPrompt.SYSTEM_PROMPT
    for (const s of ['编程', '政治', '歧视']) {
      expect(p, `缺少范围限制：${s}`).toContain(s)
    }
    expect(p).toContain('回答范围以饮食、营养、食品标签、食品安全与健康生活方式为主')
  })

  test('prompt_balancesRiskJudgement', () => {
    const p = AgentPrompt.SYSTEM_PROMPT
    expect(p).toContain('制造焦虑')
    expect(p).toContain('不冤枉')
    expect(p).toContain('部分氢化油')
    expect(p).toContain('牛奶里的乳糖')
  })

  test('prompt_tellsModelToAskStructuredQuestions', () => {
    const p = AgentPrompt.SYSTEM_PROMPT
    expect(p).toContain('ask_user_question')
    expect(p).toContain('单选/多选/滑块')
  })

  test('prompt_requiresMedicalBoundary', () => {
    expect(AgentPrompt.SYSTEM_PROMPT).toContain('诊断')
  })

  test('effective_defaultIsSystemPrompt', () => {
    expect(AgentPrompt.effective('').startsWith(AgentPrompt.SYSTEM_PROMPT)).toBe(true)
    expect(AgentPrompt.effective('   ').startsWith(AgentPrompt.SYSTEM_PROMPT)).toBe(true)
  })

  test('effective_customWithoutCardsGetsRuleAppended', () => {
    const p = AgentPrompt.effective('你是营养师。')
    expect(p.startsWith('你是营养师。')).toBe(true)
    expect(p).toContain(AgentPrompt.CARDS_OPEN)
  })

  test('effective_customWithCardsLeftAlone', () => {
    const custom = '你是营养师。\n<cards>["a","b"]</cards>'
    expect(AgentPrompt.effective(custom).startsWith(custom)).toBe(true)
  })

  test('languageRule_followsSetting', () => {
    expect(AgentPrompt.effective('', AI_LANG.ZH, 'en')).toContain('一律用简体中文')
    expect(AgentPrompt.effective('', 'en', 'zh')).toContain('一律用英文')
    const auto = AgentPrompt.effective('', AI_LANG.AUTO, 'en')
    expect(auto).toContain('英文')
  })

  test('requests_areShortAndSpecific', () => {
    expect(AgentPrompt.NUTRITION_REQUEST.length).toBeLessThan(120)
    expect(AgentPrompt.NUTRITION_REQUEST).toContain('营养成分表')
    expect(AgentPrompt.INGREDIENT_REQUEST.length).toBeLessThan(120)
    expect(AgentPrompt.INGREDIENT_REQUEST).toContain('配料表')
  })

  test('capabilityNote_mentionsPhotoRuleWhenEnabled', () => {
    const cfg = makeAiSettings({
      provider: AI_PROVIDERS.DEEPSEEK,
      baseUrl: 'https://api.deepseek.com/v1',
      apiKey: 'k',
      model: 'deepseek-flash'
    })
    const note = AdvisorCapabilities.note(cfg, true)
    expect(note.trim().length).toBeGreaterThan(0)
    expect(note).not.toContain('不可用')
  })
})

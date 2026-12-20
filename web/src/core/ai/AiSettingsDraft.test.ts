import { describe, expect, test } from 'vitest'
import { AI_LANG, AI_STYLE, AI_THINKING, makeAiSettings } from '../data/AiSettings'
import { draftAiSettings } from './AiSettingsDraft'

describe('AiSettingsDraft', () => {
  test('draftKeepsFieldsNotEditedOnThePage', () => {
    const base = makeAiSettings({
      provider: 'deepseek',
      baseUrl: 'https://api.deepseek.com/v1',
      apiKey: 'k',
      model: 'm',
      customPrompt: '你是营养师，先给结论',
      showThinking: true,
      answerStyle: AI_STYLE.CONCISE
    })

    const draft = draftAiSettings(
      base,
      'deepseek',
      ' https://api.deepseek.com/v1 ',
      ' k ',
      ' m ',
      0.3,
      4000,
      AI_THINKING.LOW,
      true,
      true,
      AI_LANG.AUTO,
      true,
      AI_STYLE.CONCISE
    )

    expect(draft.customPrompt).toBe('你是营养师，先给结论')
    expect(draft.baseUrl).toBe('https://api.deepseek.com/v1')
    expect(draft.apiKey).toBe('k')
    expect(draft.model).toBe('m')
  })

  test('draftClampsNumbers', () => {
    const base = makeAiSettings()
    const low = draftAiSettings(
      base,
      'p',
      'u',
      'k',
      'm',
      -1.0,
      1,
      AI_THINKING.LOW,
      true,
      true,
      AI_LANG.AUTO,
      false,
      AI_STYLE.BALANCED
    )
    expect(low.temperature).toBe(0.0)
    expect(low.maxTokens).toBe(256)

    const high = draftAiSettings(
      base,
      'p',
      'u',
      'k',
      'm',
      5.0,
      100_000,
      AI_THINKING.LOW,
      true,
      true,
      AI_LANG.AUTO,
      false,
      AI_STYLE.BALANCED
    )
    expect(high.temperature).toBe(2.0)
    expect(high.maxTokens).toBe(64_000)
  })
})

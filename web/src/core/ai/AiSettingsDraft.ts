/* [INPUT]: 依赖 ../data/AiSettings 的 aiSettingsFields/makeAiSettings 与 AiSettings 类型 */
/* [OUTPUT]: 导出 draftAiSettings(base, provider, baseUrl, apiKey, model, temperature, maxTokens, thinking, webSearch, aiRecognition, language, showThinking, answerStyle) */
/* [POS]: core/ai 的设置页编辑态转待保存配置，对应 Android app/ai/AiSettingsDraft.kt；保留页面未编辑的 customPrompt 等字段并裁剪数值 */
/* [PROTOCOL]: 更新此头部时同步检查 ../../../CLAUDE.md */

import { aiSettingsFields, makeAiSettings, type AiSettings } from '../data/AiSettings'

function coerceIn(value: number, min: number, max: number): number {
  return Math.min(Math.max(value, min), max)
}

/**
 * 由设置页的编辑态构造待保存的 AiSettings。
 *
 * 设置页只编辑其中一部分字段，未编辑的字段（如自定义提示词）必须原样保留，
 * 否则「保存」会把用户之前写过、但当前页面上没有显示的配置清掉。
 */
export function draftAiSettings(
  base: AiSettings,
  provider: string,
  baseUrl: string,
  apiKey: string,
  model: string,
  temperature: number,
  maxTokens: number,
  thinking: string,
  webSearch: boolean,
  aiRecognition: boolean,
  language: string,
  showThinking: boolean,
  answerStyle: string
): AiSettings {
  return makeAiSettings({
    ...aiSettingsFields(base),
    provider,
    baseUrl: baseUrl.trim(),
    apiKey: apiKey.trim(),
    model: model.trim(),
    temperature: coerceIn(temperature, 0.0, 2.0),
    maxTokens: coerceIn(maxTokens, 256, 64_000),
    thinking,
    webSearch,
    aiRecognition,
    language,
    showThinking,
    answerStyle
  })
}

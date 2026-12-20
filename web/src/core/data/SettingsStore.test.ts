import { describe, expect, it } from 'vitest'
import {
  AI_LANG,
  AI_PROVIDERS,
  AI_STYLE,
  AI_THINKING,
  AiProviders,
  aiSettingsFields,
  canRecognize,
  canUseWebSearch,
  capabilityLabel,
  defaultAiSettings,
  isAiConfigured,
  isDeepSeek,
  makeAiSettings,
  supportsVision
} from './AiSettings'
import { EndpointPolicy } from './EndpointPolicy'
import {
  CURRENT_BACKUP_DEDUPE_VERSION,
  DEFAULT_DIET_SCHOOL_ID,
  MemorySettingsStorage,
  SETTINGS_KEYS,
  SettingsStore
} from './SettingsStore'

function freshStore(): { store: SettingsStore; storage: MemorySettingsStorage } {
  const storage = new MemorySettingsStorage()
  return { store: new SettingsStore(storage), storage }
}

describe('AiSettings 默认值与能力判定', () => {
  it('默认未配置，字段默认值与 Android 一致', () => {
    const s = makeAiSettings()
    expect(s.provider).toBe('off')
    expect(s.baseUrl).toBe('')
    expect(s.apiKey).toBe('')
    expect(s.model).toBe('')
    expect(s.temperature).toBe(0.2)
    expect(s.maxTokens).toBe(8000)
    expect(s.thinking).toBe('low')
    expect(s.showThinking).toBe(false)
    expect(s.answerStyle).toBe('balanced')
    expect(s.webSearch).toBe(true)
    expect(s.aiRecognition).toBe(true)
    expect(s.language).toBe('auto')
    expect(s.isConfigured).toBe(false)
    expect(s.capabilityLabel).toBe('')
    expect(s.providerLabel).toBe('关闭')
  })

  it('已配置 deepseek flash 支持看图、联网与思考', () => {
    const s = makeAiSettings({
      provider: AI_PROVIDERS.DEEPSEEK,
      baseUrl: 'https://api.deepseek.com/v1',
      apiKey: 'k',
      model: 'deepseek-flash'
    })
    expect(s.isConfigured).toBe(true)
    expect(s.isDeepSeek).toBe(true)
    expect(s.supportsVision).toBe(true)
    expect(s.canUseWebSearch).toBe(true)
    expect(s.canRecognize).toBe(true)
    expect(s.capabilityLabel).toContain('看图')
    expect(s.capabilityLabel).toContain('联网检索')
    expect(s.capabilityLabel).toContain('深度思考')
    expect(s.providerLabel).toBe('DeepSeek')
  })

  it('缺地址或方向未选不算已配置（自定义服务可无 Key）；非看图模型不能识别；关闭联网/识别后能力关闭', () => {
    expect(isAiConfigured(makeAiSettings({ provider: 'deepseek', baseUrl: 'https://x', apiKey: '', model: 'deepseek-flash' }))).toBe(true)
    expect(isAiConfigured(makeAiSettings({ provider: 'off', baseUrl: 'https://x', apiKey: '', model: 'm' }))).toBe(false)
    expect(isAiConfigured(makeAiSettings({ provider: 'deepseek', baseUrl: 'https://x', apiKey: 'k', model: '' }))).toBe(false)
    expect(isAiConfigured(makeAiSettings({ provider: 'deepseek', baseUrl: '', apiKey: 'k', model: 'deepseek-flash' }))).toBe(false)
    const plain = makeAiSettings({
      provider: 'openai',
      baseUrl: 'https://example.test/v1',
      apiKey: 'k',
      model: 'gpt-3.5-turbo',
      webSearch: false,
      aiRecognition: false
    })
    expect(plain.isDeepSeek).toBe(false)
    expect(plain.supportsVision).toBe(false)
    expect(plain.canUseWebSearch).toBe(false)
    expect(plain.canRecognize).toBe(false)
    expect(plain.capabilityLabel).toBe('')
    expect(supportsVision({ provider: 'openai', baseUrl: 'https://api.openai.com/v1', model: 'gpt-4o-mini' })).toBe(true)
    expect(supportsVision({ provider: 'custom', baseUrl: 'https://x', model: 'my-vision-model' })).toBe(true)
    expect(supportsVision({ provider: 'custom', baseUrl: 'https://x', model: 'my-model' })).toBe(false)
    expect(isDeepSeek({ provider: 'openai', baseUrl: 'https://api.openai.com/v1' })).toBe(false)
    expect(canUseWebSearch(makeAiSettings({ provider: 'deepseek', apiKey: 'k', baseUrl: 'https://x', model: 'deepseek-chat', webSearch: true }))).toBe(true)
    expect(canRecognize(makeAiSettings({ provider: 'deepseek', apiKey: 'k', baseUrl: 'https://x', model: 'deepseek-flash', aiRecognition: false }))).toBe(false)
  })

  it('provider 预设与思考档位标签', () => {
    expect(AI_PROVIDERS.OFF).toBe('off')
    expect(AiProviders.presets.map((p) => p.id)).toEqual(['openai', 'deepseek', 'qwen', 'moonshot', 'custom'])
    expect(AiProviders.preset('deepseek')?.baseUrl).toBe('https://api.deepseek.com/v1')
    expect(AiProviders.preset('deepseek')?.model).toBe('deepseek-flash')
    expect(AiProviders.preset('nope')).toBeUndefined()
    expect(AiProviders.label('deepseek')).toBe('DeepSeek')
    expect(AiProviders.label('nope')).toBe('nope')
    expect(Object.values(AI_THINKING)).toEqual(['off', 'low', 'high', 'max'])
    expect(AI_STYLE.CONCISE).toBe('concise')
    expect(AI_LANG.AUTO).toBe('auto')
    expect(aiSettingsFields(defaultAiSettings()).provider).toBe('off')
  })

  it('capabilityLabel 的 thinking=max 与仅看图', () => {
    const s = makeAiSettings({ provider: 'deepseek', baseUrl: 'https://x', apiKey: 'k', model: 'deepseek-flash', thinking: 'max', webSearch: false })
    expect(s.capabilityLabel).toBe('看图 · 深度思考(最强)')
    const nonDeepSeek = makeAiSettings({ provider: 'custom', baseUrl: 'https://x', apiKey: 'k', model: 'vl', thinking: 'max', webSearch: false })
    expect(nonDeepSeek.capabilityLabel).toBe('看图')
    expect(nonDeepSeek.isDeepSeek).toBe(false)
  })
})

describe('EndpointPolicy', () => {
  const cur = { provider: 'deepseek', baseUrl: 'https://api.deepseek.com/v1', model: 'deepseek-flash', apiKey: 'local' }

  it('本机 baseUrl 为空时采用备份端点全部配置', () => {
    const out = EndpointPolicy.merge(
      { provider: 'off', baseUrl: '', model: '', apiKey: '' },
      { provider: 'qwen', baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1', model: 'qwen-plus', apiKey: 'imp' }
    )
    expect(out).toEqual({
      provider: 'qwen',
      baseUrl: 'https://dashscope.aliyuncs.com/compatible-mode/v1',
      model: 'qwen-plus',
      apiKey: 'imp'
    })
  })

  it('地址不同时不采纳备份配置也不换 Key；规范等价地址视为一致', () => {
    const different = EndpointPolicy.merge(cur, { provider: 'evil', baseUrl: 'https://evil.test/v1', model: 'x', apiKey: 'imp' })
    expect(different).toEqual(cur)
    expect(EndpointPolicy.sameEndpoint('https://API.deepseek.com/v1/', 'https://api.deepseek.com/v1')).toBe(true)
    const same = EndpointPolicy.merge(cur, {
      provider: 'openai',
      baseUrl: 'https://api.deepseek.com/v1/',
      model: 'gpt-4o',
      apiKey: 'imp'
    })
    expect(same.apiKey).toBe('imp')
    expect(same.model).toBe('gpt-4o')
  })

  it('地址一致但备份 Key 为空保留本机 Key 与 model 空值回退', () => {
    const out = EndpointPolicy.merge(cur, { provider: '', baseUrl: 'https://api.deepseek.com/v1', model: '', apiKey: '' })
    expect(out.apiKey).toBe('local')
    expect(out.provider).toBe('deepseek')
    expect(out.model).toBe('deepseek-flash')
  })
})

describe('SettingsStore', () => {
  it('键名与 Android 偏好键一致，默认值正确', () => {
    const { store } = freshStore()
    expect(SETTINGS_KEYS.AI_PROVIDER).toBe('ai_provider')
    expect(SETTINGS_KEYS.AI_API_KEY).toBe('ai_api_key')
    expect(SETTINGS_KEYS.AI_BASE_URL).toBe('ai_base_url')
    expect(SETTINGS_KEYS.MEMORY_ENABLED).toBe('memory_enabled')
    expect(store.aiSettings().provider).toBe('off')
    expect(store.memoryEnabled()).toBe(false)
    expect(store.memoryConsentAsked()).toBe(false)
    expect(store.profileIntroDone()).toBe(false)
    expect(store.memoryTidySummary()).toBe('')
    expect(store.memoryLastTidyAt()).toBe(0)
    expect(store.themeMode()).toBe('system')
    expect(store.fontSize()).toBe('default')
    expect(store.visualStyle()).toBe('bento')
    expect(store.syncLauncherIcon()).toBe(true)
    expect(store.waterCupMl()).toBe(250)
    expect(store.dietSchoolId()).toBe(DEFAULT_DIET_SCHOOL_ID)
    expect(store.lastBackupAt()).toBe(0)
    expect(store.backupPromptedAt()).toBe(0)
    expect(store.lastWeekReportShownAt()).toBe(0)
    expect(store.backupDedupeVersion()).toBe(0)
  })

  it('读写设置到注入的 storage，并可用相同 storage 重建 store 读回', () => {
    const storage = new MemorySettingsStorage()
    const store = new SettingsStore(storage)
    store.setAiSettings({
      ...defaultAiSettings(),
      provider: 'deepseek',
      baseUrl: 'https://api.deepseek.com/v1',
      apiKey: 'secret-key',
      model: 'deepseek-flash',
      temperature: 0.5,
      maxTokens: 4000,
      thinking: 'high',
      showThinking: true,
      answerStyle: 'friendly',
      webSearch: false,
      aiRecognition: false,
      language: 'zh',
      customPrompt: '  prompt  '
    })
    store.setThemeMode('dark')
    store.setFontSize('large')
    store.setVisualStyle('magazine')
    store.setSyncLauncherIcon(false)
    store.setMemoryEnabled(true)
    store.setMemoryConsentAsked(true)
    store.setProfileIntroDone()
    store.setWaterCupMl(300)
    store.setDietSchoolId('dash')
    store.setMemoryTidy(12345, '合并 1 条')
    store.setLastBackupAt(999)
    store.setBackupPromptedAt(888)
    store.setLastWeekReportShownAt(777)

    const reloaded = new SettingsStore(storage)
    const s = reloaded.aiSettings()
    expect(s.provider).toBe('deepseek')
    expect(s.apiKey).toBe('secret-key')
    expect(s.temperature).toBe(0.5)
    expect(s.maxTokens).toBe(4000)
    expect(s.thinking).toBe('high')
    expect(s.showThinking).toBe(true)
    expect(s.answerStyle).toBe('friendly')
    expect(s.webSearch).toBe(false)
    expect(s.aiRecognition).toBe(false)
    expect(s.language).toBe('zh')
    expect(s.customPrompt).toBe('  prompt  ')
    expect(s.isConfigured).toBe(true)
    expect(reloaded.themeMode()).toBe('dark')
    expect(reloaded.fontSize()).toBe('large')
    expect(reloaded.visualStyle()).toBe('magazine')
    expect(reloaded.syncLauncherIcon()).toBe(false)
    expect(reloaded.memoryEnabled()).toBe(true)
    expect(reloaded.memoryConsentAsked()).toBe(true)
    expect(reloaded.profileIntroDone()).toBe(true)
    expect(reloaded.waterCupMl()).toBe(300)
    expect(reloaded.dietSchoolId()).toBe('dash')
    expect(reloaded.memoryTidySummary()).toBe('合并 1 条')
    expect(reloaded.memoryLastTidyAt()).toBe(12345)
    expect(reloaded.lastBackupAt()).toBe(999)
    expect(reloaded.backupPromptedAt()).toBe(888)
    expect(reloaded.lastWeekReportShownAt()).toBe(777)
  })

  it('setCustomPrompt 空串删除键；dietSchoolId 空白回默认；waterCupMl 非正数回退', () => {
    const { store, storage } = freshStore()
    store.setCustomPrompt('自定义')
    expect(storage.getItem(SETTINGS_KEYS.AI_CUSTOM_PROMPT)).toBe('自定义')
    store.setCustomPrompt('   ')
    expect(storage.getItem(SETTINGS_KEYS.AI_CUSTOM_PROMPT)).toBeNull()
    store.setDietSchoolId('  ')
    expect(store.dietSchoolId()).toBe(DEFAULT_DIET_SCHOOL_ID)
    store.setWaterCupMl(0)
    expect(store.waterCupMl()).toBe(0)
    store.setWaterCupMl(500)
    expect(store.waterCupMl()).toBe(500)
  })

  it('非数字/损坏的存储值使用默认值', () => {
    const storage = new MemorySettingsStorage()
    storage.setItem(SETTINGS_KEYS.AI_TEMPERATURE, 'abc')
    storage.setItem(SETTINGS_KEYS.AI_MAX_TOKENS, 'NaN')
    storage.setItem(SETTINGS_KEYS.WATER_CUP_ML, '0')
    storage.setItem(SETTINGS_KEYS.AI_WEB_SEARCH, 'not-bool')
    storage.setItem(SETTINGS_KEYS.THEME_MODE, '  ')
    const store = new SettingsStore(storage)
    expect(store.aiSettings().temperature).toBe(0.2)
    expect(store.aiSettings().maxTokens).toBe(8000)
    expect(store.aiSettings().webSearch).toBe(true)
    expect(store.waterCupMl()).toBe(0)
    expect(store.themeMode()).toBe('  ')
  })

  it('backup_dedupe_version 兼容旧完成标记 done=true', () => {
    const storage = new MemorySettingsStorage()
    const store = new SettingsStore(storage)
    storage.setItem(SETTINGS_KEYS.BACKUP_DEDUPE_DONE, 'true')
    expect(store.backupDedupeVersion()).toBe(1)
    store.setBackupDedupeVersion(3)
    expect(store.backupDedupeVersion()).toBe(CURRENT_BACKUP_DEDUPE_VERSION)
    expect(storage.getItem(SETTINGS_KEYS.BACKUP_DEDUPE_DONE)).toBe('true')
    storage.setItem(SETTINGS_KEYS.BACKUP_DEDUPE_VERSION, '2')
    expect(store.backupDedupeVersion()).toBe(2)
    store.setBackupDedupeVersion(0)
    expect(store.backupDedupeVersion()).toBe(0)
    expect(storage.getItem(SETTINGS_KEYS.BACKUP_DEDUPE_DONE)).toBeNull()
  })

  it('exportSettings 可隐藏 API Key，字段与备份 settings 一致', () => {
    const { store } = freshStore()
    store.setAiSettings({ ...defaultAiSettings(), provider: 'deepseek', apiKey: 'k', model: 'deepseek-flash' })
    const withKey = store.exportSettings(true)
    expect(withKey.apiKey).toBe('k')
    expect(withKey.provider).toBe('deepseek')
    expect(withKey.themeMode).toBe('system')
    expect(withKey.waterCupMl).toBe(250)
    const without = store.exportSettings(false)
    expect(without.apiKey).toBeUndefined()
    expect(Object.keys(without)).not.toContain('apiKey')
  })

  it('clearAllSettings 清空所有已知键', () => {
    const { store, storage } = freshStore()
    store.setAiSettings({ ...defaultAiSettings(), provider: 'deepseek', apiKey: 'k', baseUrl: 'https://x', model: 'm' })
    store.setMemoryTidy(1, 'x')
    store.clearAllSettings()
    expect(store.aiSettings().provider).toBe('off')
    expect(store.aiSettings().apiKey).toBe('')
    expect(store.memoryTidySummary()).toBe('')
    expect(store.memoryLastTidyAt()).toBe(0)
    expect(storage.getItem(SETTINGS_KEYS.AI_API_KEY)).toBeNull()
  })
})

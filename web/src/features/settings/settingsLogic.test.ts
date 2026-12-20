import { describe, expect, it } from 'vitest'
import { AiProviders, defaultAiSettings, makeAiSettings, type AiSettingsFields } from '../../core/data/AiSettings'
import type { AiUsageEntity, MemoryEntity } from '../../core/data/Entities'
import {
  aiFormFromSettings,
  aiProfileRowSubtitle,
  aiSettingsFromForm,
  aiSetupHint,
  aiStatusBadgeText,
  appearanceSummary,
  backupExportDialogBody,
  backupExportSubtitle,
  canTestAiForm,
  dailySummaries,
  filterUsageByPeriod,
  fontSizeLabel,
  formatBackupTime,
  formatTokens,
  formatYuan,
  groupMemories,
  isAiFormDirty,
  isAiTestSuccess,
  memoryEntrySubtitle,
  memoryVersionGroups,
  modelKeyOf,
  relativeTime,
  selectAiProvider,
  startOfPeriod,
  themeModeLabel,
  usageByPurpose,
  usageDayLabel,
  usageHitRate,
  usagePriceDisclaimer,
  usageSummary,
  usageTokens,
  usageTotals,
  versionChoiceText,
  versionGroupKey,
  visualStyleLabel
} from './settingsLogic'

function memory(overrides: Partial<MemoryEntity> & Pick<MemoryEntity, 'id' | 'content'>): MemoryEntity {
  return {
    category: 'profile',
    source: 'chat',
    firstSeenAt: 1_000,
    lastSeenAt: 1_000,
    mentions: 1,
    status: 'active',
    ...overrides
  }
}

function usage(overrides: Partial<AiUsageEntity> & Pick<AiUsageEntity, 'id' | 'createdAt'>): AiUsageEntity {
  return {
    purpose: 'recognize_product',
    provider: 'deepseek',
    model: 'deepseek-flash',
    requests: 1,
    promptTokens: 0,
    cacheHitTokens: 0,
    cacheMissTokens: 0,
    completionTokens: 0,
    reasoningTokens: 0,
    searchCalls: 0,
    fetchCalls: 0,
    costYuan: 0,
    elapsedMs: 100,
    ok: true,
    note: '',
    ...overrides
  }
}

describe('外观标签', () => {
  it('已知键返回中文标签，未知键回退默认', () => {
    expect(themeModeLabel('dark')).toBe('深色')
    expect(themeModeLabel('mystery')).toBe('跟随系统')
    expect(fontSizeLabel('xlarge')).toBe('特大')
    expect(fontSizeLabel('')).toBe('标准')
    expect(visualStyleLabel('neo')).toBe('手账新粗野')
    expect(visualStyleLabel('unknown')).toBe('温润液态便当')
  })

  it('外观入口摘要按风格、主题、字体拼接', () => {
    expect(appearanceSummary('aurora', 'system', 'large')).toBe('深色极光玻璃 · 跟随系统 · 字体大')
  })
})

describe('记忆分组与版本冲突', () => {
  it('按固定分类顺序排列，组内最近提及优先，未知分类最后', () => {
    const groups = groupMemories([
      memory({ id: 1, category: 'zzz', content: '未知分类' }),
      memory({ id: 2, category: 'health', content: '少盐', lastSeenAt: 10 }),
      memory({ id: 3, category: 'profile', content: '身高 170', lastSeenAt: 20 }),
      memory({ id: 4, category: 'health', content: '控糖', lastSeenAt: 30 })
    ])
    expect(groups.map((g) => g.category)).toEqual(['profile', 'health', 'zzz'])
    expect(groups[1].items.map((m) => m.id)).toEqual([4, 2])
  })

  it('受保护的同一分类里只有数字不同的说法进入版本组', () => {
    const memories = [
      memory({ id: 1, category: 'profile', content: '我体重 60 公斤', lastSeenAt: 100 }),
      memory({ id: 2, category: 'profile', content: '我体重 62 公斤', lastSeenAt: 200 }),
      memory({ id: 3, category: 'health', content: '血压 130', lastSeenAt: 100 }),
      memory({ id: 4, category: 'health', content: '血压 130', lastSeenAt: 150 }),
      memory({ id: 5, category: 'knowledge', content: '喝水 1500 毫升', lastSeenAt: 100 }),
      memory({ id: 6, category: 'knowledge', content: '喝水 2000 毫升', lastSeenAt: 200 })
    ]
    const groups = memoryVersionGroups(memories)
    expect(groups).toHaveLength(1)
    expect(groups[0].map((m) => m.id).sort((a, b) => a - b)).toEqual([1, 2])
    expect(versionGroupKey(groups[0])).toBe('1-2')
    // 成员变化后标识变化，先不处理的状态随之失效
    expect(versionGroupKey(groups[0].slice(0, 1))).not.toBe(versionGroupKey(groups[0]))
  })

  it('确认框正文写明保留项与删除项', () => {
    const keep = memory({ id: 1, content: '体重 62 公斤' })
    const drop = [memory({ id: 2, content: '体重 60 公斤' }), memory({ id: 3, content: '体重 58 公斤' })]
    expect(versionChoiceText({ keep, drop })).toBe('保留：体重 62 公斤\n删除：体重 60 公斤；体重 58 公斤')
  })

  it('记忆入口副标题覆盖空、无冲突、有冲突三种状态', () => {
    expect(memoryEntrySubtitle(0, 0)).toBe('记住你的健康状况、饮食目标与忌口')
    expect(memoryEntrySubtitle(5, 0)).toBe('已记住 5 条 · 点此查看修改')
    expect(memoryEntrySubtitle(5, 2)).toBe('已记住 5 条 · 2 处说法不一样，等你确认')
  })
})

describe('相对时间', () => {
  const now = new Date(2026, 11, 20, 12, 0, 0).getTime()

  it('刚刚、分钟、小时、昨天、天、日期依次降级', () => {
    expect(relativeTime(now, now - 30_000)).toBe('刚刚')
    expect(relativeTime(now, now - 5 * 60_000)).toBe('5分钟前')
    expect(relativeTime(now, new Date(2026, 11, 20, 9, 30).getTime())).toBe('2小时前')
    expect(relativeTime(now, new Date(2026, 11, 19, 23, 0).getTime())).toBe('昨天')
    expect(relativeTime(now, new Date(2026, 11, 17, 20, 0).getTime())).toBe('3天前')
    expect(relativeTime(now, new Date(2026, 11, 14, 8, 0).getTime())).toBe('6天前')
    expect(relativeTime(now, new Date(2026, 11, 13, 8, 0).getTime())).toBe('2026年12月13日')
    expect(relativeTime(now, new Date(2025, 0, 2, 8, 0).getTime())).toBe('2025年1月2日')
  })
})

describe('AI 用量与费用', () => {
  const now = new Date(2026, 11, 20, 12, 0, 0).getTime()
  const records: AiUsageEntity[] = [
    usage({
      id: 1,
      createdAt: now - 3_600_000,
      promptTokens: 200,
      cacheHitTokens: 50,
      completionTokens: 100,
      costYuan: 0.02,
      searchCalls: 1
    }),
    usage({
      id: 2,
      createdAt: now - 7_200_000,
      purpose: 'lookup_food',
      provider: 'qwen',
      promptTokens: 1_000,
      costYuan: null
    }),
    usage({
      id: 3,
      createdAt: new Date(2026, 11, 17, 10, 0).getTime(),
      purpose: 'review_meal',
      ok: false,
      fetchCalls: 2
    }),
    usage({
      id: 4,
      createdAt: new Date(2026, 10, 1, 10, 0).getTime(),
      purpose: 'consult_general',
      promptTokens: 500,
      completionTokens: 200,
      costYuan: 1.5
    })
  ]

  it('汇总调用、失败、token、检索、费用与未定价次数', () => {
    const total = usageTotals(records)
    expect(total).toEqual({
      calls: 4,
      failed: 1,
      requests: 4,
      prompt: 1_700,
      hit: 50,
      completion: 300,
      reasoning: 0,
      search: 1,
      fetch: 2,
      cost: 1.52,
      unpriced: 1
    })
    expect(usageTokens(total)).toBe(2_000)
    expect(usageHitRate(total)).toBeCloseTo((50 * 100) / 1_700)
    expect(usageHitRate(usageTotals([]))).toBe(0)
  })

  it('周期起点与过滤：今天 / 近 7 天 / 本月 / 全部', () => {
    expect(startOfPeriod('all', now)).toBe(0)
    expect(startOfPeriod('today', now)).toBe(new Date(2026, 11, 20).getTime())
    expect(startOfPeriod('week', now)).toBe(new Date(2026, 11, 14).getTime())
    expect(startOfPeriod('month', now)).toBe(new Date(2026, 11, 1).getTime())
    expect(filterUsageByPeriod(records, 'today', now).map((r) => r.id)).toEqual([1, 2])
    expect(filterUsageByPeriod(records, 'week', now).map((r) => r.id)).toEqual([1, 2, 3])
    expect(filterUsageByPeriod(records, 'month', now).map((r) => r.id)).toEqual([1, 2, 3])
    expect(filterUsageByPeriod(records, 'all', now)).toHaveLength(4)
  })

  it('按用途汇总按费用降序，同费用保持首次出现顺序', () => {
    const byPurpose = usageByPurpose(records)
    expect(byPurpose.map((p) => [p.purpose, p.totals.cost])).toEqual([
      ['consult_general', 1.5],
      ['recognize_product', 0.02],
      ['lookup_food', 0],
      ['review_meal', 0]
    ])
  })

  it('金额与 token 缩写遵循 Android 格式', () => {
    expect(formatYuan(0)).toBe('¥0')
    expect(formatYuan(0.004)).toBe('¥0.0040')
    expect(formatYuan(0.123)).toBe('¥0.123')
    expect(formatYuan(1.5)).toBe('¥1.50')
    expect(formatTokens(999)).toBe('999')
    expect(formatTokens(1_000)).toBe('1.00k')
    expect(formatTokens(10_000)).toBe('10.0k')
    expect(formatTokens(1_500_000)).toBe('1.50M')
  })

  it('按天汇总近 14 天（旧在前），含日期标签、失败与检索次数', () => {
    const days = dailySummaries(records, now, 14)
    expect(days).toHaveLength(14)
    expect(days[0].date).toBe('12/7 (周一)')
    expect(days[13].date).toBe(usageDayLabel(new Date(now)))
    expect(days[13]).toMatchObject({ calls: 2, failed: 0, cost: 0.02, tokens: 1_300, search: 1, unpriced: 1 })
    expect(days[10]).toMatchObject({ calls: 1, failed: 1, tokens: 0, search: 2, cost: 0 })
  })

  it('用量摘要展示本月次数、约本月费用与累计费用', () => {
    expect(usageSummary([], now)).toBe('暂无调用')
    expect(usageSummary(records, now)).toBe('本月 3 次 · 约 ¥0.020 · 累计 ¥1.52')
  })

  it('价格说明包含价格来源与联网检索单价', () => {
    const text = usagePriceDisclaimer('DeepSeek 官方价格')
    expect(text).toContain('按 DeepSeek 官方价格')
    expect(text).toContain('联网检索每次 ¥0.005')
    expect(text).toContain('实际扣费以服务商账单为准')
  })
})

describe('备份文案与时间', () => {
  it('时间格式为 M月d日 HH:mm', () => {
    expect(formatBackupTime(new Date(2026, 11, 5, 9, 5).getTime())).toBe('12月5日 09:05')
  })

  it('导出入口副标题区分首次与已有备份', () => {
    expect(backupExportSubtitle(0)).toBe('打包记录、记忆、照片与设置，保存为 zip 文件')
    expect(backupExportSubtitle(new Date(2026, 11, 5, 9, 5).getTime())).toBe(
      '上次备份：12月5日 09:05 · 支持增量'
    )
  })

  it('导出对话框正文区分全量与增量，并说明浏览器下载', () => {
    expect(backupExportDialogBody(false)).toContain('会打包全部记录、记忆、照片')
    expect(backupExportDialogBody(true)).toContain('增量备份只包含上次备份之后新增的记录和记忆')
    expect(backupExportDialogBody(true)).toContain('由浏览器下载 zip 文件')
  })
})

describe('AI 设置表单', () => {
  const base: AiSettingsFields = {
    ...defaultAiSettings(),
    provider: AiProviders.DEEPSEEK,
    baseUrl: 'https://api.deepseek.com/v1',
    apiKey: 'sk-test',
    model: 'deepseek-flash'
  }

  it('从设置生成草稿，不修改时 dirty 为 false，往返保留字段与 getter', () => {
    const settings = makeAiSettings(base)
    const form = aiFormFromSettings(settings)
    expect(isAiFormDirty(settings, form)).toBe(false)
    const rebuilt = aiSettingsFromForm(settings, form)
    expect(rebuilt.providerLabel).toBe('DeepSeek')
    expect(rebuilt.isConfigured).toBe(true)
    expect(rebuilt.temperature).toBe(0.2)
    expect(rebuilt.maxTokens).toBe(8000)
  })

  it('修改任意字段即视为有未保存改动', () => {
    const settings = makeAiSettings(base)
    const form = aiFormFromSettings(settings)
    expect(isAiFormDirty(settings, { ...form, apiKey: 'sk-other' })).toBe(true)
    expect(isAiFormDirty(settings, { ...form, showThinking: true })).toBe(true)
    expect(isAiFormDirty(settings, { ...form, customPrompt: '只用短句' })).toBe(true)
  })

  it('切换预设服务商带入 Base URL 与默认模型，自定义保留手填值', () => {
    const form = aiFormFromSettings(makeAiSettings(base))
    const qwen = selectAiProvider(form, AiProviders.QWEN)
    expect(qwen.provider).toBe('qwen')
    expect(qwen.baseUrl).toBe('https://dashscope.aliyuncs.com/compatible-mode/v1')
    expect(qwen.model).toBe('qwen-plus')
    const custom = selectAiProvider({ ...qwen, baseUrl: 'http://192.168.1.8:11434/v1', model: 'local' }, 'custom')
    expect(custom.baseUrl).toBe('http://192.168.1.8:11434/v1')
    expect(custom.model).toBe('local')
  })

  it('无法解析的温度与 Max tokens 回退到默认值，Max tokens 取整', () => {
    const settings = makeAiSettings(base)
    const rebuilt = aiSettingsFromForm(settings, {
      ...aiFormFromSettings(settings),
      temperatureText: 'abc',
      maxTokensText: '12000.9'
    })
    expect(rebuilt.temperature).toBe(0.2)
    expect(rebuilt.maxTokens).toBe(12000)
  })

  it('模型列表键按服务商与去掉末尾斜杠的 Base URL 生成', () => {
    expect(modelKeyOf({ provider: 'deepseek', baseUrl: ' https://api.deepseek.com/v1/// ' })).toBe(
      'deepseek|https://api.deepseek.com/v1'
    )
  })

  it('测试连接需要非关闭服务商、Base URL 与模型', () => {
    const form = aiFormFromSettings(makeAiSettings(base))
    expect(canTestAiForm(form)).toBe(true)
    expect(canTestAiForm({ ...form, provider: 'off' })).toBe(false)
    expect(canTestAiForm({ ...form, baseUrl: '   ' })).toBe(false)
    expect(canTestAiForm({ ...form, model: '' })).toBe(false)
  })

  it('状态文案与测试结果判定', () => {
    expect(aiSetupHint(false)).toContain('填入 API Key')
    expect(aiSetupHint(true)).toContain('AI 已配置')
    expect(aiProfileRowSubtitle(false, 'DeepSeek')).toBe('尚未就绪 · 点此填写 API Key')
    expect(aiProfileRowSubtitle(true, 'DeepSeek')).toBe('DeepSeek · 回答方式')
    expect(aiStatusBadgeText(true)).toBe('已就绪')
    expect(aiStatusBadgeText(false)).toBe('待配置')
    expect(isAiTestSuccess('连接成功：你好')).toBe(true)
    expect(isAiTestSuccess('连接失败：401')).toBe(false)
  })
})

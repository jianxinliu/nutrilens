import {
  AI_PROVIDERS,
  AiProviders,
  aiSettingsFields,
  defaultAiSettings,
  makeAiSettings,
  type AiSettings,
  type AiSettingsFields
} from '../../core/data/AiSettings'
import type { AiUsageEntity, MemoryEntity } from '../../core/data/Entities'
import { AI_LANGUAGE_LABELS, AI_STYLE_LABELS } from '../../core/data/SettingsStore'
import { MemoryCategory } from '../../core/engine/Memory'
import { MemoryConsolidator, type MemoryRecord } from '../../core/engine/MemoryConsolidator'

/** 与 Android BuildConfig.VERSION_NAME 对齐（android/app/build.gradle.kts）。 */
export const APP_VERSION = '1.3.42'

export const PRIVACY_FOOTNOTE =
  '数据都保存在本机；用到 AI 时，拍的照片、你的提问，以及相关的饮食记录和记忆摘要会发给 AI 服务商。'

export interface LabeledChoice {
  key: string
  label: string
  subtitle?: string
}

// ── 外观偏好 ──────────────────────────────────────────────────

export const THEME_MODES: readonly LabeledChoice[] = [
  { key: 'system', label: '跟随系统' },
  { key: 'light', label: '浅色' },
  { key: 'dark', label: '深色' }
]

export const FONT_SIZES: readonly LabeledChoice[] = [
  { key: 'small', label: '小' },
  { key: 'default', label: '标准' },
  { key: 'large', label: '大' },
  { key: 'xlarge', label: '特大' }
]

export const VISUAL_STYLES: readonly LabeledChoice[] = [
  { key: 'bento', label: '温润液态便当', subtitle: '柔和弥散光晕 · 有色环境投影 · 悬浮玻璃底栏' },
  { key: 'aurora', label: '深色极光玻璃', subtitle: '流动极光渐变 · 磨砂半透玻璃 · 渐变微光描边' },
  { key: 'neo', label: '手账新粗野', subtitle: '2dp 粗墨描边 · 4dp 硬偏移影 · 复古印刷网点' }
]

function labelOf(options: readonly LabeledChoice[], key: string, fallback: string): string {
  return options.find((item) => item.key === key)?.label ?? fallback
}

export function themeModeLabel(key: string): string {
  return labelOf(THEME_MODES, key, '跟随系统')
}

export function fontSizeLabel(key: string): string {
  return labelOf(FONT_SIZES, key, '标准')
}

export function visualStyleLabel(key: string): string {
  return labelOf(VISUAL_STYLES, key, '温润液态便当')
}

export function appearanceSummary(visualStyle: string, themeMode: string, fontSize: string): string {
  return `${visualStyleLabel(visualStyle)} · ${themeModeLabel(themeMode)} · 字体${fontSizeLabel(fontSize)}`
}

// ── 记忆 ──────────────────────────────────────────────────────

export interface MemoryGroup {
  category: string
  items: MemoryEntity[]
}

export interface VersionChoice {
  keep: MemoryEntity
  drop: MemoryEntity[]
}

/** 按 Android 的分类顺序分组，组内最近提及的在前；未知分类排在最后。 */
export function groupMemories(memories: readonly MemoryEntity[]): MemoryGroup[] {
  const byCategory = new Map<string, MemoryEntity[]>()
  for (const memory of memories) {
    const bucket = byCategory.get(memory.category)
    if (bucket) bucket.push(memory)
    else byCategory.set(memory.category, [memory])
  }
  const unknown = [...byCategory.keys()]
    .filter((key) => !MemoryCategory.all.includes(key))
    .sort((a, b) => a.localeCompare(b))
  const order = [...MemoryCategory.all, ...unknown]
  const groups: MemoryGroup[] = []
  for (const category of order) {
    const items = byCategory.get(category)
    if (!items) continue
    groups.push({
      category,
      items: [...items].sort((a, b) => b.lastSeenAt - a.lastSeenAt)
    })
  }
  return groups
}

/** 同一受保护分类里只有数字不同的版本组；只读取现有记忆，不自动删改。 */
export function memoryVersionGroups(memories: readonly MemoryEntity[]): MemoryEntity[][] {
  const byId = new Map(memories.map((memory) => [memory.id, memory]))
  const records: MemoryRecord[] = memories.map((memory) => ({
    id: memory.id,
    category: memory.category,
    content: memory.content,
    firstSeenAt: memory.firstSeenAt,
    lastSeenAt: memory.lastSeenAt,
    mentions: memory.mentions
  }))
  return MemoryConsolidator.versionConflicts(records)
    .map((group) => group.flatMap((record) => {
      const entity = byId.get(record.id)
      return entity ? [entity] : []
    }))
    .filter((group) => group.length > 0)
}

/** 一组版本的标识：成员变了（删了一条、又记了一条）就是新的一组。 */
export function versionGroupKey(group: readonly MemoryEntity[]): string {
  return group.map((memory) => memory.id).sort((a, b) => a - b).join('-')
}

export function versionChoiceText(choice: VersionChoice): string {
  return `保留：${choice.keep.content}\n删除：${choice.drop.map((memory) => memory.content).join('；')}`
}

export function memoryEntrySubtitle(count: number, pendingChoices: number): string {
  if (count <= 0) return '记住你的健康状况、饮食目标与忌口'
  if (pendingChoices > 0) return `已记住 ${count} 条 · ${pendingChoices} 处说法不一样，等你确认`
  return `已记住 ${count} 条 · 点此查看修改`
}

/** 本地日历日差，对齐 Android calendarDaysBetween：按日界而不是固定 24 小时。 */
function calendarDaysBetween(from: number, to: number): number {
  const a = new Date(from)
  const b = new Date(to)
  const startA = Date.UTC(a.getFullYear(), a.getMonth(), a.getDate())
  const startB = Date.UTC(b.getFullYear(), b.getMonth(), b.getDate())
  return Math.round((startB - startA) / 86_400_000)
}

/** 对齐 Android relativeTime：刚刚 / N分钟前 / N小时前 / 昨天 / N天前 / Y年M月D日。 */
export function relativeTime(now: number, ts: number): string {
  const diff = now - ts
  if (diff < 60_000) return '刚刚'
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)}分钟前`
  const days = calendarDaysBetween(ts, now)
  if (days === 0) return `${Math.floor(diff / 3_600_000)}小时前`
  if (days === 1) return '昨天'
  if (days < 7) return `${days}天前`
  const date = new Date(ts)
  return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日`
}

// ── AI 用量与费用 ──────────────────────────────────────────────

export type UsagePeriod = 'today' | 'week' | 'month' | 'all'

export const USAGE_PERIODS: readonly { key: UsagePeriod; label: string }[] = [
  { key: 'today', label: '今天' },
  { key: 'week', label: '近 7 天' },
  { key: 'month', label: '本月' },
  { key: 'all', label: '全部' }
]

export interface UsageTotals {
  calls: number
  failed: number
  requests: number
  prompt: number
  hit: number
  completion: number
  reasoning: number
  search: number
  fetch: number
  cost: number
  unpriced: number
}

export function emptyUsageTotals(): UsageTotals {
  return {
    calls: 0,
    failed: 0,
    requests: 0,
    prompt: 0,
    hit: 0,
    completion: 0,
    reasoning: 0,
    search: 0,
    fetch: 0,
    cost: 0,
    unpriced: 0
  }
}

export function usageTokens(total: UsageTotals): number {
  return total.prompt + total.completion
}

export function usageHitRate(total: UsageTotals): number {
  return total.prompt > 0 ? (total.hit * 100) / total.prompt : 0
}

export function usageTotals(records: readonly AiUsageEntity[]): UsageTotals {
  const total = emptyUsageTotals()
  for (const record of records) {
    const tokens = record.promptTokens + record.completionTokens
    total.calls += 1
    if (!record.ok) total.failed += 1
    total.requests += record.requests
    total.prompt += record.promptTokens
    total.hit += record.cacheHitTokens
    total.completion += record.completionTokens
    total.reasoning += record.reasoningTokens
    total.search += record.searchCalls
    total.fetch += record.fetchCalls
    total.cost += record.costYuan ?? 0
    if (record.costYuan == null && tokens > 0) total.unpriced += 1
  }
  return total
}

export function startOfPeriod(period: UsagePeriod, now: number): number {
  if (period === 'all') return 0
  const date = new Date(now)
  date.setHours(0, 0, 0, 0)
  if (period === 'week') date.setDate(date.getDate() - 6)
  if (period === 'month') date.setDate(1)
  return date.getTime()
}

export function filterUsageByPeriod(
  records: readonly AiUsageEntity[],
  period: UsagePeriod,
  now: number
): AiUsageEntity[] {
  const from = startOfPeriod(period, now)
  return records.filter((record) => record.createdAt >= from)
}

export interface PurposeUsage {
  purpose: string
  totals: UsageTotals
}

/** 按用途汇总，花费高的在前；同费用保持首次出现顺序。 */
export function usageByPurpose(records: readonly AiUsageEntity[]): PurposeUsage[] {
  const groups = new Map<string, AiUsageEntity[]>()
  for (const record of records) {
    const bucket = groups.get(record.purpose)
    if (bucket) bucket.push(record)
    else groups.set(record.purpose, [record])
  }
  return [...groups.entries()]
    .map(([purpose, list]) => ({ purpose, totals: usageTotals(list) }))
    .sort((a, b) => b.totals.cost - a.totals.cost)
}

export function formatYuan(v: number): string {
  if (v === 0) return '¥0'
  if (v < 0.01) return `¥${v.toFixed(4)}`
  if (v < 1) return `¥${v.toFixed(3)}`
  return `¥${v.toFixed(2)}`
}

export function formatTokens(n: number): string {
  if (n >= 1_000_000) return `${(n / 1_000_000).toFixed(2)}M`
  if (n >= 10_000) return `${(n / 1_000).toFixed(1)}k`
  if (n >= 1_000) return `${(n / 1_000).toFixed(2)}k`
  return String(n)
}

const WEEKDAYS = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']

export function usageDayLabel(date: Date): string {
  return `${date.getMonth() + 1}/${date.getDate()} (${WEEKDAYS[date.getDay()]})`
}

export interface DaySummary {
  date: string
  cost: number
  calls: number
  failed: number
  tokens: number
  search: number
  unpriced: number
}

/** 最近 n 天（含今天）按天汇总，旧的在前。 */
export function dailySummaries(records: readonly AiUsageEntity[], now: number, n: number): DaySummary[] {
  const base = new Date(now)
  base.setHours(0, 0, 0, 0)
  return Array.from({ length: n }, (_, index) => {
    const day = new Date(base.getFullYear(), base.getMonth(), base.getDate() - (n - 1) + index)
    const nextDay = new Date(day.getFullYear(), day.getMonth(), day.getDate() + 1)
    const total = usageTotals(
      records.filter((record) => record.createdAt >= day.getTime() && record.createdAt < nextDay.getTime())
    )
    return {
      date: usageDayLabel(day),
      cost: total.cost,
      calls: total.calls,
      failed: total.failed,
      tokens: usageTokens(total),
      search: total.search + total.fetch,
      unpriced: total.unpriced
    }
  })
}

export function usageSummary(records: readonly AiUsageEntity[], now: number): string {
  if (records.length === 0) return '暂无调用'
  const monthStart = startOfPeriod('month', now)
  const month = records.filter((record) => record.createdAt >= monthStart)
  const monthCost = month.reduce((sum, record) => sum + (record.costYuan ?? 0), 0)
  const totalCost = records.reduce((sum, record) => sum + (record.costYuan ?? 0), 0)
  return `本月 ${month.length} 次 · 约 ${formatYuan(monthCost)} · 累计 ${formatYuan(totalCost)}`
}

export function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

/** 备份时间：M月d日 HH:mm（本地时区）。 */
export function formatBackupTime(ts: number): string {
  const date = new Date(ts)
  return `${date.getMonth() + 1}月${date.getDate()}日 ${pad2(date.getHours())}:${pad2(date.getMinutes())}`
}

export function backupExportSubtitle(lastBackupAt: number): string {
  return lastBackupAt > 0
    ? `上次备份：${formatBackupTime(lastBackupAt)} · 支持增量`
    : '打包记录、记忆、照片与设置，保存为 zip 文件'
}

/** 导出对话框正文；Web 端文件由浏览器下载，不提供系统文件夹/另存为选择。 */
export function backupExportDialogBody(hasPrevious: boolean): string {
  const intro = hasPrevious
    ? '增量备份只包含上次备份之后新增的记录和记忆，文件更小、更快。\n\n'
    : '会打包全部记录、记忆、照片、AI 用量与费用、AI 点评、AI 设置、外观、记忆开关与整理记录、饮水杯量、饮食模式与自定义食品标准，之后可改为增量备份。\n\n'
  return `${intro}导出后由浏览器下载 zip 文件，请自行保存到安全的位置。`
}

// ── AI 状态与设置表单 ──────────────────────────────────────────

export const AI_THINKING_OPTIONS: readonly { key: string; label: string }[] = [
  { key: 'off', label: '关闭' },
  { key: 'low', label: '低' },
  { key: 'high', label: '高' },
  { key: 'max', label: '最强' }
]

export const AI_SHOW_THINKING_OPTIONS: readonly { key: string; label: string }[] = [
  { key: 'off', label: '关闭' },
  { key: 'on', label: '显示' }
]

const AI_STYLE_ORDER = ['balanced', 'friendly', 'professional', 'concise']
const AI_LANGUAGE_ORDER = ['auto', 'zh', 'en']

export const AI_STYLE_OPTIONS: readonly LabeledChoice[] = AI_STYLE_ORDER.map((key) => ({
  key,
  label: AI_STYLE_LABELS[key] ?? key
}))

export const AI_LANGUAGE_OPTIONS: readonly LabeledChoice[] = AI_LANGUAGE_ORDER.map((key) => ({
  key,
  label: AI_LANGUAGE_LABELS[key] ?? key
}))

export interface AiFormState {
  provider: string
  baseUrl: string
  apiKey: string
  model: string
  temperatureText: string
  maxTokensText: string
  thinking: string
  showThinking: boolean
  answerStyle: string
  webSearch: boolean
  aiRecognition: boolean
  language: string
  customPrompt: string
}

export function aiFormFromSettings(settings: AiSettingsFields): AiFormState {
  return {
    provider: settings.provider,
    baseUrl: settings.baseUrl,
    apiKey: settings.apiKey,
    model: settings.model,
    temperatureText: String(settings.temperature),
    maxTokensText: String(settings.maxTokens),
    thinking: settings.thinking,
    showThinking: settings.showThinking,
    answerStyle: settings.answerStyle,
    webSearch: settings.webSearch,
    aiRecognition: settings.aiRecognition,
    language: settings.language,
    customPrompt: settings.customPrompt
  }
}

function parseNumberText(text: string, fallback: number): number {
  const trimmed = text.trim()
  if (trimmed === '') return fallback
  const value = Number(trimmed)
  return Number.isFinite(value) ? value : fallback
}

export function aiSettingsFromForm(base: AiSettingsFields, form: AiFormState): AiSettings {
  const defaults = defaultAiSettings()
  return makeAiSettings({
    ...aiSettingsFields(base),
    provider: form.provider,
    baseUrl: form.baseUrl,
    apiKey: form.apiKey,
    model: form.model,
    temperature: parseNumberText(form.temperatureText, defaults.temperature),
    maxTokens: Math.trunc(parseNumberText(form.maxTokensText, defaults.maxTokens)),
    thinking: form.thinking,
    showThinking: form.showThinking,
    answerStyle: form.answerStyle,
    webSearch: form.webSearch,
    aiRecognition: form.aiRecognition,
    customPrompt: form.customPrompt,
    language: form.language
  })
}

const AI_FIELD_KEYS: readonly (keyof AiSettingsFields)[] = [
  'provider',
  'baseUrl',
  'apiKey',
  'model',
  'temperature',
  'maxTokens',
  'thinking',
  'showThinking',
  'answerStyle',
  'webSearch',
  'aiRecognition',
  'customPrompt',
  'language'
]

export function isAiFormDirty(base: AiSettingsFields, form: AiFormState): boolean {
  const current = aiSettingsFromForm(base, form)
  return AI_FIELD_KEYS.some((key) => current[key] !== base[key])
}

/** 切换服务商：预设服务商自动带入 Base URL 与默认模型；自定义保留手填内容。 */
export function selectAiProvider(form: AiFormState, providerId: string): AiFormState {
  const next: AiFormState = { ...form, provider: providerId }
  const preset = AiProviders.preset(providerId)
  if (preset && providerId !== AI_PROVIDERS.CUSTOM) {
    next.baseUrl = preset.baseUrl
    next.model = preset.model
  }
  return next
}

/** 模型列表缓存键：服务商 + 规范化后的 Base URL。 */
export function modelKeyOf(settings: Pick<AiSettingsFields, 'provider' | 'baseUrl'>): string {
  return `${settings.provider}|${settings.baseUrl.trim().replace(/\/+$/, '')}`
}

/** 测试连接需要可用的服务商、Base URL 与模型名。 */
export function canTestAiForm(form: AiFormState): boolean {
  return form.provider !== AI_PROVIDERS.OFF && form.baseUrl.trim() !== '' && form.model.trim() !== ''
}

/** 设置页顶部说明：Web 没有内置 Key，未配置时提示填写。 */
export function aiSetupHint(configured: boolean): string {
  return configured
    ? 'AI 已配置，可在下方修改服务商、模型与回答方式。'
    : '填入 API Key 就能开始。推荐 DeepSeek，支持看图识别标签。'
}

export function aiProfileRowSubtitle(configured: boolean, providerLabel: string): string {
  return configured ? `${providerLabel} · 回答方式` : '尚未就绪 · 点此填写 API Key'
}

export function aiStatusBadgeText(configured: boolean): string {
  return configured ? '已就绪' : '待配置'
}

export function isAiTestSuccess(message: string): boolean {
  return message.startsWith('连接成功')
}

export function usagePriceDisclaimer(priceSource: string): string {
  return (
    `费用为估算：按 ${priceSource}，区分缓存命中 / 未命中和高峰 / 空闲时段` +
    '（高峰为北京时间工作日 9–12 点、14–18 点，法定节假日按工作日估算），联网检索每次 ¥0.005。' +
    '其他服务商没有内置价格，只记录 token。实际扣费以服务商账单为准。'
  )
}

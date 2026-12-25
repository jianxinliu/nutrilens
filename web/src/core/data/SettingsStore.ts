import {
  AI_LANG,
  AI_STYLE,
  AI_THINKING,
  AiProviders,
  defaultAiSettings,
  makeAiSettings,
  type AiSettings,
  type AiSettingsFields
} from './AiSettings'

/** 与 Android `SettingsRepository` 完全同名的偏好键。 */
export const SETTINGS_KEYS = {
  AI_PROVIDER: 'ai_provider',
  AI_BASE_URL: 'ai_base_url',
  AI_API_KEY: 'ai_api_key',
  AI_MODEL: 'ai_model',
  AI_TEMPERATURE: 'ai_temperature',
  AI_MAX_TOKENS: 'ai_max_tokens',
  AI_THINKING: 'ai_thinking',
  AI_SHOW_THINKING: 'ai_show_thinking',
  AI_ANSWER_STYLE: 'ai_answer_style',
  AI_WEB_SEARCH: 'ai_web_search',
  AI_RECOGNITION: 'ai_recognition',
  AI_CUSTOM_PROMPT: 'ai_custom_prompt',
  AI_LANGUAGE: 'ai_language',
  MEMORY_ENABLED: 'memory_enabled',
  MEMORY_CONSENT_ASKED: 'memory_consent_asked',
  PROFILE_INTRO_DONE: 'profile_intro_done',
  MEMORY_TIDY_SUMMARY: 'memory_tidy_summary',
  MEMORY_LAST_TIDY: 'memory_last_tidy',
  THEME_MODE: 'theme_mode',
  FONT_SIZE: 'font_size',
  VISUAL_STYLE: 'visual_style',
  SYNC_LAUNCHER_ICON: 'sync_launcher_icon',
  WATER_CUP_ML: 'water_cup_ml',
  DIET_SCHOOL_ID: 'diet_school_id',
  EATING_METHOD_ID: 'eating_method_id',
  EATING_WINDOW_START: 'eating_window_start',
  EATING_WINDOW_START_MIN: 'eating_window_start_min',
  EATING_CUTOFF_MIN: 'eating_cutoff_min',
  HISTORY_TAGS: 'history_tags',
  CLOUD_SYNC_TOKEN: 'cloud_sync_token',
  CLOUD_SYNC_AUTO: 'cloud_sync_auto',
  CLOUD_SYNC_INCLUDE_KEY: 'cloud_sync_include_key',
  CLOUD_LAST_SYNC_AT: 'cloud_last_sync_at',
  USER_NICKNAME: 'user_nickname',
  HEALTH_PROFILE: 'health_profile_json',
  WEEKLY_EXPERIMENT: 'weekly_experiment_json',
  BACKUP_DEDUPE_DONE: 'backup_dedupe_done',
  BACKUP_DEDUPE_VERSION: 'backup_dedupe_version',
  LAST_BACKUP_AT: 'last_backup_at',
  BACKUP_PROMPTED_AT: 'backup_prompted_at',
  WEEK_REPORT_SHOWN_AT: 'week_report_shown_at'
} as const

export const CURRENT_BACKUP_DEDUPE_VERSION = 3
export const DEFAULT_DIET_SCHOOL_ID = 'mediterranean'
export type HistoryTag = 'fav' | 'avoid'

/** 只依赖这三个方法；window.localStorage 与测试用内存实现都满足。 */
export interface SettingsStorage {
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

/** 测试与无 localStorage 环境（worker/SSR 预渲染）使用的内存实现。 */
export class MemorySettingsStorage implements SettingsStorage {
  private readonly map = new Map<string, string>()

  getItem(key: string): string | null {
    return this.map.has(key) ? (this.map.get(key) as string) : null
  }

  setItem(key: string, value: string): void {
    this.map.set(key, String(value))
  }

  removeItem(key: string): void {
    this.map.delete(key)
  }
}

function defaultStorage(): SettingsStorage {
  try {
    const ls = (globalThis as { localStorage?: SettingsStorage }).localStorage
    if (!ls) return new MemorySettingsStorage()
    const probeKey = '__nl_storage_probe__'
    ls.setItem(probeKey, '1')
    ls.removeItem(probeKey)
    return ls
  } catch {
    return new MemorySettingsStorage()
  }
}

/**
 * 设置仓库：保存 AI 配置、记忆开关等本地偏好。
 *
 * - Android 是 DataStore + Flow；Web 用 localStorage（键名一致）+ 同步读取，
 *   UI 订阅可通过调用方自己薄包装（例如 useSyncExternalStore 读后触发刷新）。
 * - **安全边界**：`ai_api_key` 与其它设置一样以明文存于浏览器 localStorage，
 *   同源脚本（含任何注入/XSS）可读，且用户可借开发者工具查看。它是「本机浏览器的
 *   本机存储」，不是系统钥匙串；公共设备上不要配置 Key，退出时应清空。
 * - 所有 `set*` 同步写；`localStorage.setItem` 在隐私模式/配额用尽时可能抛异常，按原样向上抛。
 */
export class SettingsStore {
  readonly storage: SettingsStorage

  constructor(storage?: SettingsStorage) {
    this.storage = storage ?? defaultStorage()
  }

  private str(key: string, fallback: string): string {
    const v = this.storage.getItem(key)
    return v === null ? fallback : v
  }

  private int(key: string, fallback: number): number {
    const raw = this.storage.getItem(key)
    if (raw === null) return fallback
    const n = Number(raw)
    return Number.isFinite(n) ? Math.trunc(n) : fallback
  }

  private double(key: string, fallback: number): number {
    const raw = this.storage.getItem(key)
    if (raw === null) return fallback
    const n = Number(raw)
    return Number.isFinite(n) ? n : fallback
  }

  private bool(key: string, fallback: boolean): boolean {
    const raw = this.storage.getItem(key)
    if (raw === 'true') return true
    if (raw === 'false') return false
    return fallback
  }

  // ---- AI ----

  /** 一次读出整份 AI 配置，缺省值对齐 Android 默认。 */
  aiSettings(): AiSettings {
    const d = defaultAiSettings()
    return makeAiSettings({
      provider: this.str(SETTINGS_KEYS.AI_PROVIDER, d.provider),
      baseUrl: this.str(SETTINGS_KEYS.AI_BASE_URL, d.baseUrl),
      apiKey: this.str(SETTINGS_KEYS.AI_API_KEY, d.apiKey),
      model: this.str(SETTINGS_KEYS.AI_MODEL, d.model),
      temperature: this.double(SETTINGS_KEYS.AI_TEMPERATURE, d.temperature),
      maxTokens: this.int(SETTINGS_KEYS.AI_MAX_TOKENS, d.maxTokens),
      thinking: this.str(SETTINGS_KEYS.AI_THINKING, d.thinking),
      showThinking: this.bool(SETTINGS_KEYS.AI_SHOW_THINKING, d.showThinking),
      answerStyle: this.str(SETTINGS_KEYS.AI_ANSWER_STYLE, d.answerStyle),
      webSearch: this.bool(SETTINGS_KEYS.AI_WEB_SEARCH, d.webSearch),
      aiRecognition: this.bool(SETTINGS_KEYS.AI_RECOGNITION, d.aiRecognition),
      customPrompt: this.str(SETTINGS_KEYS.AI_CUSTOM_PROMPT, d.customPrompt),
      language: this.str(SETTINGS_KEYS.AI_LANGUAGE, d.language)
    })
  }

  setAiSettings(settings: AiSettingsFields): void {
    const s = this.storage
    s.setItem(SETTINGS_KEYS.AI_PROVIDER, settings.provider)
    s.setItem(SETTINGS_KEYS.AI_BASE_URL, settings.baseUrl)
    s.setItem(SETTINGS_KEYS.AI_API_KEY, settings.apiKey)
    s.setItem(SETTINGS_KEYS.AI_MODEL, settings.model)
    s.setItem(SETTINGS_KEYS.AI_TEMPERATURE, String(settings.temperature))
    s.setItem(SETTINGS_KEYS.AI_MAX_TOKENS, String(settings.maxTokens))
    s.setItem(SETTINGS_KEYS.AI_THINKING, settings.thinking)
    s.setItem(SETTINGS_KEYS.AI_SHOW_THINKING, String(settings.showThinking))
    s.setItem(SETTINGS_KEYS.AI_ANSWER_STYLE, settings.answerStyle)
    s.setItem(SETTINGS_KEYS.AI_WEB_SEARCH, String(settings.webSearch))
    s.setItem(SETTINGS_KEYS.AI_RECOGNITION, String(settings.aiRecognition))
    s.setItem(SETTINGS_KEYS.AI_LANGUAGE, settings.language)
    // 自定义提示词为空表示用内置提示词：移除键而不是写空串，与 Android 一致。
    if (settings.customPrompt.trim().length === 0) s.removeItem(SETTINGS_KEYS.AI_CUSTOM_PROMPT)
    else s.setItem(SETTINGS_KEYS.AI_CUSTOM_PROMPT, settings.customPrompt)
  }

  /** 单独保存自定义提示词（空字符串 = 恢复默认），不影响其他未保存的设置项。 */
  setCustomPrompt(text: string): void {
    if (text.trim().length === 0) this.storage.removeItem(SETTINGS_KEYS.AI_CUSTOM_PROMPT)
    else this.storage.setItem(SETTINGS_KEYS.AI_CUSTOM_PROMPT, text)
  }

  // ---- 记忆 ----

  memoryEnabled(): boolean {
    return this.bool(SETTINGS_KEYS.MEMORY_ENABLED, false)
  }

  setMemoryEnabled(v: boolean): void {
    this.storage.setItem(SETTINGS_KEYS.MEMORY_ENABLED, String(v))
  }

  memoryConsentAsked(): boolean {
    return this.bool(SETTINGS_KEYS.MEMORY_CONSENT_ASKED, false)
  }

  setMemoryConsentAsked(v: boolean): void {
    this.storage.setItem(SETTINGS_KEYS.MEMORY_CONSENT_ASKED, String(v))
  }

  profileIntroDone(): boolean {
    return this.bool(SETTINGS_KEYS.PROFILE_INTRO_DONE, false)
  }

  setProfileIntroDone(done: boolean = true): void {
    this.storage.setItem(SETTINGS_KEYS.PROFILE_INTRO_DONE, String(done))
  }

  memoryTidySummary(): string {
    return this.str(SETTINGS_KEYS.MEMORY_TIDY_SUMMARY, '')
  }

  memoryLastTidyAt(): number {
    return this.int(SETTINGS_KEYS.MEMORY_LAST_TIDY, 0)
  }

  setMemoryTidy(at: number, summary: string): void {
    this.storage.setItem(SETTINGS_KEYS.MEMORY_LAST_TIDY, String(at))
    this.storage.setItem(SETTINGS_KEYS.MEMORY_TIDY_SUMMARY, summary)
  }

  // ---- 外观 ----

  themeMode(): string {
    return this.str(SETTINGS_KEYS.THEME_MODE, 'system')
  }

  setThemeMode(v: string): void {
    this.storage.setItem(SETTINGS_KEYS.THEME_MODE, v)
  }

  fontSize(): string {
    return this.str(SETTINGS_KEYS.FONT_SIZE, 'default')
  }

  setFontSize(v: string): void {
    this.storage.setItem(SETTINGS_KEYS.FONT_SIZE, v)
  }

  visualStyle(): string {
    return this.str(SETTINGS_KEYS.VISUAL_STYLE, 'bento')
  }

  setVisualStyle(v: string): void {
    this.storage.setItem(SETTINGS_KEYS.VISUAL_STYLE, v)
  }

  syncLauncherIcon(): boolean {
    return this.bool(SETTINGS_KEYS.SYNC_LAUNCHER_ICON, true)
  }

  setSyncLauncherIcon(v: boolean): void {
    this.storage.setItem(SETTINGS_KEYS.SYNC_LAUNCHER_ICON, String(v))
  }

  // ---- 饮水 / 饮食 ----

  waterCupMl(): number {
    return this.int(SETTINGS_KEYS.WATER_CUP_ML, 250)
  }

  setWaterCupMl(v: number): void {
    this.storage.setItem(SETTINGS_KEYS.WATER_CUP_ML, String(v))
  }

  dietSchoolId(): string {
    return this.str(SETTINGS_KEYS.DIET_SCHOOL_ID, DEFAULT_DIET_SCHOOL_ID)
  }

  setDietSchoolId(id: string): void {
    const v = id.trim()
    this.storage.setItem(SETTINGS_KEYS.DIET_SCHOOL_ID, v.length === 0 ? DEFAULT_DIET_SCHOOL_ID : v)
  }

  // ---- 备份内部状态 ----

  lastBackupAt(): number {
    return this.int(SETTINGS_KEYS.LAST_BACKUP_AT, 0)
  }

  setLastBackupAt(v: number): void {
    this.storage.setItem(SETTINGS_KEYS.LAST_BACKUP_AT, String(v))
  }

  backupPromptedAt(): number {
    return this.int(SETTINGS_KEYS.BACKUP_PROMPTED_AT, 0)
  }

  setBackupPromptedAt(v: number): void {
    this.storage.setItem(SETTINGS_KEYS.BACKUP_PROMPTED_AT, String(v))
  }

  lastWeekReportShownAt(): number {
    return this.int(SETTINGS_KEYS.WEEK_REPORT_SHOWN_AT, 0)
  }

  setLastWeekReportShownAt(v: number): void {
    this.storage.setItem(SETTINGS_KEYS.WEEK_REPORT_SHOWN_AT, String(v))
  }

  /** 旧版本只写过 `backup_dedupe_done=true` 时视作版本 1（与 Android 一致）。 */
  backupDedupeVersion(): number {
    const raw = this.storage.getItem(SETTINGS_KEYS.BACKUP_DEDUPE_VERSION)
    if (raw !== null) {
      const n = Number(raw)
      return Number.isFinite(n) ? Math.trunc(n) : 0
    }
    return this.bool(SETTINGS_KEYS.BACKUP_DEDUPE_DONE, false) ? 1 : 0
  }

  setBackupDedupeVersion(v: number): void {
    this.storage.setItem(SETTINGS_KEYS.BACKUP_DEDUPE_VERSION, String(v))
    if (v > 0) this.storage.setItem(SETTINGS_KEYS.BACKUP_DEDUPE_DONE, 'true')
    else this.storage.removeItem(SETTINGS_KEYS.BACKUP_DEDUPE_DONE)
  }

  eatingMethodId(): string {
    return this.str(SETTINGS_KEYS.EATING_METHOD_ID, 'none')
  }

  setEatingMethodId(id: string): void {
    this.storage.setItem(SETTINGS_KEYS.EATING_METHOD_ID, id)
  }

  eatingWindowStartHour(): number {
    const raw = this.storage.getItem(SETTINGS_KEYS.EATING_WINDOW_START)
    const n = raw === null ? NaN : Number(raw)
    return Number.isFinite(n) ? Math.max(0, Math.min(23, Math.round(n))) : 11
  }

  setEatingWindowStartHour(hour: number): void {
    const clamped = Math.max(0, Math.min(23, Math.round(hour)))
    this.storage.setItem(SETTINGS_KEYS.EATING_WINDOW_START, String(clamped))
    this.storage.setItem(SETTINGS_KEYS.EATING_WINDOW_START_MIN, String(clamped * 60))
  }

  eatingWindowStartMinutes(): number {
    const rawMin = this.storage.getItem(SETTINGS_KEYS.EATING_WINDOW_START_MIN)
    if (rawMin !== null) {
      const n = Number(rawMin)
      if (Number.isFinite(n)) return Math.max(0, Math.min(24 * 60 - 1, Math.round(n)))
    }
    return this.eatingWindowStartHour() * 60
  }

  setEatingWindowStartMinutes(minutes: number): void {
    const clamped = Math.max(0, Math.min(24 * 60 - 1, Math.round(minutes)))
    this.storage.setItem(SETTINGS_KEYS.EATING_WINDOW_START_MIN, String(clamped))
    this.storage.setItem(SETTINGS_KEYS.EATING_WINDOW_START, String(Math.floor(clamped / 60)))
  }

  eatingCutoffMinutes(): number {
    const raw = this.storage.getItem(SETTINGS_KEYS.EATING_CUTOFF_MIN)
    const n = raw === null ? NaN : Number(raw)
    return Number.isFinite(n) ? Math.max(15 * 60, Math.min(23 * 60 + 30, Math.round(n))) : 20 * 60
  }

  setEatingCutoffMinutes(minutes: number): void {
    const clamped = Math.max(15 * 60, Math.min(23 * 60 + 30, Math.round(minutes)))
    this.storage.setItem(SETTINGS_KEYS.EATING_CUTOFF_MIN, String(clamped))
  }

  historyTags(): Record<string, HistoryTag> {
    const raw = this.storage.getItem(SETTINGS_KEYS.HISTORY_TAGS)
    if (!raw) return {}
    try {
      const parsed = JSON.parse(raw) as unknown
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return {}
      const out: Record<string, HistoryTag> = {}
      for (const [k, v] of Object.entries(parsed as Record<string, unknown>)) {
        if (v === 'fav' || v === 'avoid') out[k] = v
      }
      return out
    } catch {
      return {}
    }
  }

  setHistoryTags(tags: Record<string, HistoryTag>): void {
    const entries = Object.entries(tags).filter(([, v]) => v === 'fav' || v === 'avoid')
    if (entries.length === 0) {
      this.storage.removeItem(SETTINGS_KEYS.HISTORY_TAGS)
    } else {
      this.storage.setItem(SETTINGS_KEYS.HISTORY_TAGS, JSON.stringify(Object.fromEntries(entries)))
    }
  }

  cloudSyncToken(): string {
    return this.str(SETTINGS_KEYS.CLOUD_SYNC_TOKEN, '')
  }

  setCloudSyncToken(token: string): void {
    const t = token.trim()
    if (t === '') this.storage.removeItem(SETTINGS_KEYS.CLOUD_SYNC_TOKEN)
    else this.storage.setItem(SETTINGS_KEYS.CLOUD_SYNC_TOKEN, t)
  }

  cloudSyncAuto(): boolean {
    return this.bool(SETTINGS_KEYS.CLOUD_SYNC_AUTO, false)
  }

  setCloudSyncAuto(enabled: boolean): void {
    this.storage.setItem(SETTINGS_KEYS.CLOUD_SYNC_AUTO, String(Boolean(enabled)))
  }

  cloudSyncIncludeKey(): boolean {
    return this.bool(SETTINGS_KEYS.CLOUD_SYNC_INCLUDE_KEY, true)
  }

  setCloudSyncIncludeKey(enabled: boolean): void {
    this.storage.setItem(SETTINGS_KEYS.CLOUD_SYNC_INCLUDE_KEY, String(Boolean(enabled)))
  }

  cloudLastSyncAt(): number {
    return this.int(SETTINGS_KEYS.CLOUD_LAST_SYNC_AT, 0)
  }

  setCloudLastSyncAt(at: number): void {
    this.storage.setItem(SETTINGS_KEYS.CLOUD_LAST_SYNC_AT, String(Math.max(0, Math.trunc(at))))
  }

  /** 用户称呼（用于个性化问候、AI 对话称呼及多用户云备份空间隔离）。 */
  userNickname(): string {
    return this.str(SETTINGS_KEYS.USER_NICKNAME, '').trim().replace(/\s+/g, ' ').slice(0, 24)
  }

  setUserNickname(name: string): void {
    const clean = name.trim().replace(/\s+/g, ' ').slice(0, 24)
    if (clean === '') this.storage.removeItem(SETTINGS_KEYS.USER_NICKNAME)
    else this.storage.setItem(SETTINGS_KEYS.USER_NICKNAME, clean)
  }

  /** 结构化个人与家庭健康档案 JSON。 */
  healthProfileJson(): string {
    return this.str(SETTINGS_KEYS.HEALTH_PROFILE, '')
  }

  setHealthProfileJson(raw: string): void {
    const clean = raw.trim()
    if (clean === '') this.storage.removeItem(SETTINGS_KEYS.HEALTH_PROFILE)
    else this.storage.setItem(SETTINGS_KEYS.HEALTH_PROFILE, clean)
  }

  /** 本周微实验打卡进度 JSON。 */
  weeklyExperimentJson(): string {
    return this.str(SETTINGS_KEYS.WEEKLY_EXPERIMENT, '')
  }

  setWeeklyExperimentJson(raw: string): void {
    const clean = raw.trim()
    if (clean === '') this.storage.removeItem(SETTINGS_KEYS.WEEKLY_EXPERIMENT)
    else this.storage.setItem(SETTINGS_KEYS.WEEKLY_EXPERIMENT, clean)
  }

  // ---- 备份导出 ----

  /** 导出给 backup.json 的 `settings` 字段，字段名与 Android 一致。 */
  exportSettings(includeApiKey: boolean): Record<string, unknown> {
    const a = this.aiSettings()
    return {
      provider: a.provider,
      baseUrl: a.baseUrl,
      model: a.model,
      ...(includeApiKey ? { apiKey: a.apiKey } : {}),
      temperature: a.temperature,
      maxTokens: a.maxTokens,
      thinking: a.thinking,
      showThinking: a.showThinking,
      answerStyle: a.answerStyle,
      webSearch: a.webSearch,
      aiRecognition: a.aiRecognition,
      language: a.language,
      customPrompt: a.customPrompt,
      themeMode: this.themeMode(),
      fontSize: this.fontSize(),
      visualStyle: this.visualStyle(),
      syncLauncherIcon: this.syncLauncherIcon(),
      memoryEnabled: this.memoryEnabled(),
      waterCupMl: this.waterCupMl(),
      dietSchoolId: this.dietSchoolId(),
      eatingMethodId: this.eatingMethodId(),
      eatingWindowStartHour: this.eatingWindowStartHour(),
      eatingWindowStartMinutes: this.eatingWindowStartMinutes(),
      eatingCutoffMinutes: this.eatingCutoffMinutes(),
      historyTags: this.historyTags(),
      profileIntroDone: this.profileIntroDone(),
      userNickname: this.userNickname(),
      healthProfileJson: this.healthProfileJson(),
      weeklyExperimentJson: this.weeklyExperimentJson(),
      memoryConsentAsked: this.memoryConsentAsked(),
      memoryTidyAt: this.memoryLastTidyAt(),
      memoryTidySummary: this.memoryTidySummary(),
      lastBackupAt: this.lastBackupAt(),
      backupPromptedAt: this.backupPromptedAt(),
      weekReportShownAt: this.lastWeekReportShownAt()
    }
  }

  /** 仅测试里重置时使用：清掉本仓库管理的全部键。 */
  clearAllSettings(): void {
    for (const key of Object.values(SETTINGS_KEYS)) this.storage.removeItem(key)
  }
}

/** 可选：设置值的展示名（与 Android 设置页一致）。 */
export const AI_LANGUAGE_LABELS: Record<string, string> = {
  [AI_LANG.AUTO]: '跟随系统',
  [AI_LANG.ZH]: '中文',
  [AI_LANG.EN]: 'English'
}

export const AI_STYLE_LABELS: Record<string, string> = {
  [AI_STYLE.BALANCED]: '平实中立',
  [AI_STYLE.FRIENDLY]: '亲切耐心',
  [AI_STYLE.PROFESSIONAL]: '严谨专业',
  [AI_STYLE.CONCISE]: '简洁直接'
}

export { AiProviders, AI_THINKING, AI_STYLE, AI_LANG }

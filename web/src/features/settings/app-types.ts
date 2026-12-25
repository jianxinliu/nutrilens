import type { Screen } from '../../core/app/Navigation'
import type { AiSettings } from '../../core/data/AiSettings'
import type { AiUsageEntity, BodyMetricEntity, MemoryEntity } from '../../core/data/Entities'
import type { UserHealthProfile } from '../../core/engine/HealthProfile'
import type { DailyNutritionTarget } from '../../core/engine/MealLog'
import type { AppStore } from '../../ui/app/AppContext'

/**
 * 「我的」分组依赖的 AppModel 局部视图。
 *
 * 命名与 docs/APP_MODEL_CONTRACT.md 对齐；AppModel 尚未由页面直接导入，
 * 这里只声明页面实际读取的状态与调用的方法，方便并行实现时保持类型一致。
 */
export interface SettingsUiState {
  aiTesting: boolean
  aiTestMessage?: string | null
}

export interface ModelListState {
  key: string
  models: string[]
  loading: boolean
  error: string | null
}

/** 与契约中的 BackupFile 同形：导出完成后由页面触发浏览器下载。 */
export interface BackupFile {
  fileName: string
  blob: Blob
  exportedAt?: number
  summaryText?: string
}

export interface SettingsApp extends AppStore {
  ui: SettingsUiState
  aiSettings: AiSettings
  aiUsage: AiUsageEntity[]
  modelList: ModelListState

  memories: MemoryEntity[]
  memoryEnabled: boolean
  memoryConsentAsked: boolean
  memoryTidySummary: string

  lastBackupAt: number
  userNickname?: string
  healthProfile?: UserHealthProfile
  bodyMetrics?: BodyMetricEntity[]
  dailyNutritionTarget?: DailyNutritionTarget | null
  cloudSyncToken?: string
  cloudSyncAuto?: boolean
  cloudSyncIncludeKey?: boolean
  cloudLastSyncAt?: number
  cloudSyncing?: boolean
  cloudSyncProgress?: string
  cloudSyncError?: string | null
  themeMode: string
  fontSize: string
  visualStyle: string
  syncLauncherIcon: boolean

  navigate: (screen: Screen) => void
  back: () => boolean
  openBodyMetrics: () => void
  setUserNickname?: (name: string) => void
  saveHealthProfile?: (profile: UserHealthProfile) => void

  setMemoryEnabled: (enabled: boolean) => void
  markMemoryConsentAsked: () => void
  updateMemory: (id: number, content: string) => void
  deleteMemory: (id: number) => void
  clearMemories: () => void
  tidyMemoriesNow: () => void

  prepareExport: (incremental: boolean, onProceed: () => void) => void
  exportBackupDefault: (includeApiKey?: boolean, incremental?: boolean, deferTimestamp?: boolean) => Promise<BackupFile | null>
  markBackupDelivered?: (at: number, summaryText?: string) => void
  importBackup: (file: Blob) => Promise<void>
  saveCloudSyncSettings?: (token: string, auto: boolean, includeApiKey: boolean) => void
  listCloudProfiles?: (token?: string) => Promise<Array<{
    nickname: string
    isDefault: boolean
    exportedAt: number
    totalRecords: number
    updatedAt: number
  }>>
  testCloudSync?: (token?: string, profile?: string) => Promise<{
    hasSnapshot: boolean
    snapshotBytes: number
    exportedAt: number
    totalRecords: number
    imageCount: number
    historyCount: number
    profile?: string
  } | null>
  pushCloudBackup?: (options?: { silent?: boolean; token?: string; profile?: string; includeApiKey?: boolean }) => Promise<boolean>
  pullCloudBackup?: (token?: string, profile?: string) => Promise<boolean>

  setThemeMode: (mode: string) => void
  setFontSize: (size: string) => void
  setVisualStyle: (style: string) => void
  setSyncLauncherIcon: (enabled: boolean) => void

  saveAiSettings: (settings: AiSettings) => void
  saveCustomPrompt: (text: string) => void
  testAiSettings: (settings: AiSettings) => void
  loadModels: (settings: AiSettings, force?: boolean) => void
  resetModels: (settings: AiSettings) => void
  dismissAiTest: () => void

  clearAiUsage: () => void
}

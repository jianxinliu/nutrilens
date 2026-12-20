/**
 * 应用数据层公开入口（Android `com.nutrilens.app.data` 的 Web 对照）。
 *
 * 后续 ViewModel / AI 层从这里导入，不要依赖具体实现文件名。
 * 架构说明与与 Android 的差异见 `./CLAUDE.md`。
 */
export * from './Entities'
export * from './DatabaseSchema'
export { AppDatabase, type AppDatabaseOptions } from './AppDatabase'
export type { DataContext } from './AppDatabase'
export * from './EndpointPolicy'
export * from './ImagePaths'
export * from './MealBackupCodec'
export * from './BackupDedupe'
export * from './MealMigrations'
export {
  ScanImageStore,
  ScanImageStore as ImageStore,
  IMAGE_DIR,
  IMAGE_NAME_PREFIX,
  imagePathFor,
  basenameOfPath,
  dataUrlToBlob,
  type ImageInput,
  type ScanImageStoreOptions
} from './ScanImageStore'
export {
  MealReviewStore,
  MEAL_REVIEW_PREFIX,
  DAY_REVIEW_PREFIX,
  DAY_REVIEW_FILE_PATTERN,
  type StoredReview
} from './MealReviewStore'
export {
  SettingsStore,
  MemorySettingsStorage,
  SETTINGS_KEYS,
  CURRENT_BACKUP_DEDUPE_VERSION,
  DEFAULT_DIET_SCHOOL_ID,
  AI_LANGUAGE_LABELS,
  AI_STYLE_LABELS,
  type SettingsStorage
} from './SettingsStore'
export {
  AI_PROVIDERS,
  AI_THINKING,
  AI_STYLE,
  AI_LANG,
  AiProviders,
  defaultAiSettings,
  isAiConfigured,
  isDeepSeek,
  supportsVision,
  canUseWebSearch,
  canRecognize,
  capabilityLabel,
  makeAiSettings,
  aiSettingsFields,
  type AiProviderPreset,
  type AiSettingsFields,
  type AiSettings,
  type AiSettingsInput
} from './AiSettings'
export * from './ScanSessions'
export * from './MemoryRepository'
export * from './Zip'
export {
  BACKUP_FORMAT,
  BACKUP_VERSION,
  DEFAULT_BACKUP_FILE_NAME,
  MAX_ENTRY_BYTES,
  MAX_IMAGE_BYTES,
  MAX_EXPANDED_BYTES,
  MAX_ENTRIES,
  REVIEW_KEY_PATTERN,
  exportCountsTotal,
  emptyBackupStats,
  isSampleFlag,
  mergeReviews,
  backupImageNames,
  backupFileName,
  collectBackup,
  packBackup,
  exportBackup,
  readArchive,
  importArchive,
  importBackup,
  purgeDuplicateRecords,
  PurgeResult,
  type ExportCounts,
  type ExportImage,
  type ExportData,
  type BackupStats,
  type ParsedArchive,
  type BackupExportOptions,
  type BackupExportResult,
  type ImportedReview
} from './Backup'

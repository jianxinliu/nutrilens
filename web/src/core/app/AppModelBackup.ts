/* [INPUT]: 依赖 ./AppModel 的 AppModel、../data/Backup 的 exportBackup/importBackup/purgeDuplicateRecords/exportCountsTotal、../data/SettingsStore 的 CURRENT_BACKUP_DEDUPE_VERSION、./AppModelConstants 的 7 天阈值
 * [OUTPUT]: 导出 backupActions 原型对象（prepareExport/exportBackup/exportBackupDefault/importBackup/maybePromptBackup/maybePurgeDuplicateRecords）与 BackupActions 接口、BackupFile 类型
 * [POS]: src/core/app 的备份导出/导入/提醒动作，混入 AppModel.prototype；对应 MainViewModel 备份方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { errorMessage } from './AppModel'
import { CURRENT_BACKUP_DEDUPE_VERSION } from '../data/SettingsStore'
import {
  exportBackup as collectAndPackBackup,
  exportCountsTotal,
  importBackup as importBackupArchive,
  purgeDuplicateRecords,
} from '../data/Backup'
import type { BackupStats, PurgeResult } from '../data/Backup'
import {
  fetchCloudProfiles,
  fetchCloudStatus,
  pullCloudSync,
  pushCloudSync,
  type CloudProfileSummary,
  type CloudSyncStatus,
} from '../data/CloudSync'

/** 导出结果：文件名（不含路径）+ zip Blob；由 shell 负责下载或保存。 */
export interface BackupFile {
  fileName: string
  blob: Blob
  exportedAt?: number
  summaryText?: string
}

export interface BackupActions {
  exportBackupDefault(includeApiKey?: boolean, incremental?: boolean, deferTimestamp?: boolean): Promise<BackupFile | null>
  exportBackup(includeApiKey?: boolean, incremental?: boolean, deferTimestamp?: boolean): Promise<BackupFile | null>
  markBackupDelivered(at: number, summaryText?: string): void
  importBackup(file: Blob | ArrayBuffer | Uint8Array): Promise<void>
  prepareExport(incremental: boolean, onProceed: () => void): void
  maybePromptBackup(): void
  maybePurgeDuplicateRecords(): Promise<void>
  saveCloudSyncSettings(token: string, auto: boolean, includeApiKey: boolean): void
  listCloudProfiles(token?: string): Promise<CloudProfileSummary[]>
  testCloudSync(token?: string, profile?: string): Promise<CloudSyncStatus | null>
  pushCloudBackup(options?: { silent?: boolean; token?: string; profile?: string; includeApiKey?: boolean }): Promise<boolean>
  pullCloudBackup(token?: string, profile?: string): Promise<boolean>
  maybeAutoCloudBackup(): void
}

const NO_NEW_BACKUP_TEXT = '没有新增的记录、餐食、咨询或记忆，无需备份'
const BACKUP_PROMPT_INTERVAL_MS = 7 * 24 * 3600 * 1000

function purgeSummary(purged: PurgeResult): string {
  return [
    ['标签', purged.historyRemoved],
    ['餐食', purged.mealsRemoved],
    ['记忆', purged.memoriesRemoved],
    ['咨询', purged.consultsRemoved],
    ['饮水', purged.waterRemoved],
  ]
    .filter(([, n]) => (n as number) > 0)
    .map(([label, n]) => `${label} ${n} 条`)
    .join('、')
}

function buildImportedMessage(stats: BackupStats, purged: PurgeResult): string {
  const parts: string[] = [
    `已导入：标签记录 ${stats.history} 条、餐食 ${stats.meals} 条、咨询 ${stats.consults} 条、记忆 ${stats.memories} 条、图片 ${stats.images} 张`,
  ]
  const extras: string[] = []
  if (stats.customStandards > 0) extras.push(`自定义标准 ${stats.customStandards} 条`)
  if (stats.customGi > 0) extras.push(`食物升糖指数 ${stats.customGi} 条`)
  if (stats.bodyMetrics > 0) extras.push(`身体指标 ${stats.bodyMetrics} 条`)
  if (stats.usage > 0) extras.push(`AI 用量 ${stats.usage} 条`)
  for (const extra of extras) parts.push(`、${extra}`)
  parts.push('；设置与本地偏好已按备份恢复')
  const skipped: Array<[string, number]> = [
    ['标签', stats.skippedHistory],
    ['餐食', stats.skippedMeals],
    ['记忆', stats.skippedMemories],
    ['咨询', stats.skippedConsults],
    ['饮水', stats.skippedWater],
  ]
  const skippedText = skipped.filter(([, n]) => n > 0).map(([k, n]) => `${k} ${n}`).join('、')
  if (skippedText !== '') parts.push(`（跳过重复：${skippedText}）`)
  if (purged.totalRemoved > 0) parts.push(`；已清理本地重复：${purgeSummary(purged)}`)
  return parts.join('')
}

async function purgeInternal(app: AppModel): Promise<PurgeResult> {
  const purged = purgeDuplicateRecords(app.database)
  for (const path of purged.imagePaths) {
    try {
      await app.database.images.delete(path)
    } catch {
      // 图片记录已不在压缩/删除后无碍，继续清理其余文件。
    }
  }
  return purged
}

export const backupActions: BackupActions = {
  prepareExport(this: AppModel, incremental, onProceed) {
    if (!incremental) {
      onProceed()
      return
    }
    let hasNew: boolean
    try {
      const since = this.settings.lastBackupAt()
      hasNew =
        this.database.history.all().some((it) => it.createdAt > since) ||
        this.database.meal.all().some((it) => Math.max(it.createdAt, it.updatedAt) > since) ||
        this.database.consultSession.all().some((it) => it.updatedAt > since) ||
        this.database.water.all().some((it) => it.at > since) ||
        this.database.memory.allActive().some((it) => Math.max(it.firstSeenAt, it.lastSeenAt) > since) ||
        this.database.bodyMetric.all().some((it) => it.at > since) ||
        this.database.customGlycemic.all().some((it) => it.createdAt > since) ||
        this.database.customStandard.all().some((it) => it.createdAt > since) ||
        this.database.aiUsage.observeAll().some((it) => it.createdAt > since) ||
        Object.values(this.database.reviewStore.allDays()).some((r) => r.createdAt > since)
    } catch {
      // 判断有无新增失败时宁可让用户继续导出。
      hasNew = true
    }
    if (hasNew) {
      onProceed()
    } else {
      this.showMessage(NO_NEW_BACKUP_TEXT, 'INFO')
    }
  },

  exportBackupDefault(this: AppModel, includeApiKey = true, incremental = false, deferTimestamp = false) {
    return this.exportBackup(includeApiKey, incremental, deferTimestamp)
  },

  markBackupDelivered(this: AppModel, at: number, summaryText?: string) {
    if (at <= 0) return
    this.settings.setLastBackupAt(at)
    this.lastBackupAt = at
    if (summaryText) this.showMessage(summaryText, 'SUCCESS', 4000)
    else this.emit()
  },

  async exportBackup(this: AppModel, includeApiKey = true, incremental = false, deferTimestamp = false): Promise<BackupFile | null> {
    const now = this.now()
    try {
      const since = incremental ? this.settings.lastBackupAt() : 0
      const res = await collectAndPackBackup(this.database, this.settings, { includeApiKey, since, now })
      if (incremental && exportCountsTotal(res.counts) === 0) {
        this.showMessage(NO_NEW_BACKUP_TEXT, 'SUCCESS', 4000)
        return null
      }
      const text = incremental
        ? `已导出增量备份（${exportCountsTotal(res.counts)} 条新增）`
        : '已导出完整备份'
      if (!deferTimestamp) {
        this.settings.setLastBackupAt(now)
        this.lastBackupAt = now
        this.showMessage(text, 'SUCCESS', 4000)
      }
      return { fileName: res.filename, blob: res.blob, exportedAt: now, summaryText: text }
    } catch (err) {
      this.showMessage(`导出失败：${errorMessage(err)}`, 'ERROR', 4000)
      return null
    }
  },

  async importBackup(this: AppModel, file: Blob | ArrayBuffer | Uint8Array): Promise<void> {
    try {
      const input = file instanceof ArrayBuffer ? new Uint8Array(file) : file
      const stats = await importBackupArchive(this.database, this.settings, input, this.now())
      const purged = await purgeInternal(this)
      await this.database.flush()
      this.settings.setBackupDedupeVersion(CURRENT_BACKUP_DEDUPE_VERSION)
      this.applySettingsFromStore()
      this.restoreCustomExtras()
      this.refreshDerived()
      this.emit()
      this.showMessage(buildImportedMessage(stats, purged), 'SUCCESS', 5000)
    } catch (err) {
      this.showMessage(`导入失败：${errorMessage(err)}`, 'ERROR', 5000)
    }
  },

  maybePromptBackup(this: AppModel) {
    try {
      const now = this.now()
      const last = this.settings.lastBackupAt()
      const prompted = this.settings.backupPromptedAt()
      const history = this.database.history.all()
      const meals = this.database.meal.all()
      const memories = this.database.memory.allActive()
      if (history.length === 0 && meals.length === 0 && memories.length === 0) return
      const earliestRecord = Math.min(
        ...history.map((it) => it.createdAt),
        ...meals.map((it) => it.createdAt),
        ...memories.map((it) => Math.min(it.firstSeenAt, it.lastSeenAt)),
      )
      const lastTouch = last > 0 ? last : earliestRecord
      if (now - lastTouch < BACKUP_PROMPT_INTERVAL_MS) return
      if (now - prompted < BACKUP_PROMPT_INTERVAL_MS) return
      this.settings.setBackupPromptedAt(now)
      this.showMessage('距上次备份已超过 7 天，建议到「我的 → 备份与恢复」导出增量备份', 'WARNING', 5000)
    } catch {
      // 备份提醒失败不打扰用户，下次前台恢复再判断。
    }
  },

  async maybePurgeDuplicateRecords(this: AppModel): Promise<void> {
    try {
      const current = CURRENT_BACKUP_DEDUPE_VERSION
      if (this.settings.backupDedupeVersion() >= current) return
      const purged = await purgeInternal(this)
      this.settings.setBackupDedupeVersion(current)
      if (purged.totalRemoved > 0) {
        this.showMessage(`已清理重复记录：${purgeSummary(purged)}`, 'INFO', 4000)
      }
    } catch {
      // 去重失败不阻断启动；下次启动按版本号重试。
    }
  },

  saveCloudSyncSettings(this: AppModel, token: string, auto: boolean, includeApiKey: boolean) {
    const trimmed = token.trim()
    try {
      this.settings.setCloudSyncToken(trimmed)
      this.settings.setCloudSyncAuto(auto)
      this.settings.setCloudSyncIncludeKey(includeApiKey)
      this.cloudSyncToken = trimmed
      this.cloudSyncAuto = auto
      this.cloudSyncIncludeKey = includeApiKey
      this.cloudSyncError = null
      this.emit()
    } catch {
      this.showMessage('云同步设置没存上，请再试一次', 'ERROR')
    }
  },

  async listCloudProfiles(this: AppModel, tokenOverride?: string): Promise<CloudProfileSummary[]> {
    const token = (tokenOverride ?? this.cloudSyncToken).trim()
    if (token === '') return []
    try {
      return await fetchCloudProfiles({ token })
    } catch {
      return []
    }
  },

  async testCloudSync(this: AppModel, tokenOverride?: string, profileOverride?: string): Promise<CloudSyncStatus | null> {
    const token = (tokenOverride ?? this.cloudSyncToken).trim()
    const profile = (profileOverride ?? this.userNickname).trim()
    this.cloudSyncError = null
    this.emit()
    try {
      return await fetchCloudStatus({ token, profile })
    } catch (err) {
      this.cloudSyncError = errorMessage(err)
      this.emit()
      return null
    }
  },

  async pushCloudBackup(
    this: AppModel,
    options: { silent?: boolean; token?: string; profile?: string; includeApiKey?: boolean } = {},
  ): Promise<boolean> {
    if (this.cloudSyncing) return false
    const token = (options.token ?? this.cloudSyncToken).trim()
    const profile = (options.profile ?? this.userNickname).trim()
    if (token === '') {
      if (!options.silent) this.showMessage('请先填写云同步口令', 'WARNING')
      return false
    }
    this.cloudSyncing = true
    this.cloudSyncError = null
    this.cloudSyncProgress = profile ? `正在准备「${profile}」的云同步…` : '正在准备云同步…'
    this.emit()
    try {
      const now = this.now()
      const res = await pushCloudSync(this.database, this.settings, {
        token,
        profile,
        includeApiKey: options.includeApiKey ?? this.cloudSyncIncludeKey,
        now,
        onProgress: (text) => {
          this.cloudSyncProgress = text
          this.emit()
        },
      })
      this.settings.setCloudLastSyncAt(now)
      this.cloudLastSyncAt = now
      this.cloudSyncError = null
      if (!options.silent) {
        const photoNote =
          res.uploadedImages > 0
            ? `，新上传 ${res.uploadedImages} 张照片`
            : res.skippedImages > 0
              ? '，照片均已同步'
              : ''
        const who = profile ? `「${profile}」的` : ''
        this.showMessage(`${who}云端备份完成${photoNote}`, 'SUCCESS', 4000)
      }
      return true
    } catch (err) {
      const msg = errorMessage(err)
      this.cloudSyncError = msg
      if (!options.silent) this.showMessage(`云备份失败：${msg}`, 'ERROR', 5000)
      return false
    } finally {
      this.cloudSyncing = false
      this.cloudSyncProgress = ''
      this.emit()
    }
  },

  async pullCloudBackup(this: AppModel, tokenOverride?: string, profileOverride?: string): Promise<boolean> {
    if (this.cloudSyncing) return false
    const token = (tokenOverride ?? this.cloudSyncToken).trim()
    const profile = (profileOverride ?? this.userNickname).trim()
    if (token === '') {
      this.showMessage('请先填写云同步口令', 'WARNING')
      return false
    }
    this.cloudSyncing = true
    this.cloudSyncError = null
    this.cloudSyncProgress = profile ? `正在连接「${profile}」的云端空间…` : '正在连接云端…'
    this.emit()
    try {
      const now = this.now()
      const res = await pullCloudSync(this.database, this.settings, {
        token,
        profile,
        now,
        onProgress: (text) => {
          this.cloudSyncProgress = text
          this.emit()
        },
      })
      const purged = await purgeInternal(this)
      await this.database.flush()
      this.settings.setBackupDedupeVersion(CURRENT_BACKUP_DEDUPE_VERSION)
      this.settings.setCloudLastSyncAt(now)
      // 明确从某个称呼空间拉取时，如果本机还没有称呼，自动把称呼也对齐过来。
      if (profile && !this.settings.userNickname()) {
        this.settings.setUserNickname(profile)
      }
      this.applySettingsFromStore()
      this.restoreCustomExtras()
      this.refreshDerived()
      this.cloudSyncError = null
      this.emit()
      const prefix = profile ? `「${profile}」` : ''
      this.showMessage(`${prefix}${buildImportedMessage(res.stats, purged)}`, 'SUCCESS', 5000)
      return true
    } catch (err) {
      const msg = errorMessage(err)
      this.cloudSyncError = msg
      this.showMessage(`云恢复失败：${msg}`, 'ERROR', 5000)
      return false
    } finally {
      this.cloudSyncing = false
      this.cloudSyncProgress = ''
      this.emit()
    }
  },

  maybeAutoCloudBackup(this: AppModel) {
    if (!this.cloudSyncAuto || this.cloudSyncToken.trim() === '' || this.cloudSyncing) return
    if (typeof navigator !== 'undefined' && navigator.onLine === false) return
    const now = this.now()
    // 距离上次云备份不足 5 分钟不重复触发。
    if (this.cloudLastSyncAt > 0 && now - this.cloudLastSyncAt < 5 * 60_000) return
    const hasRealData =
      this.database.history.all().some((h) => !h.isSample) ||
      this.database.meal.all().length > 0 ||
      this.database.consultSession.all().length > 0 ||
      this.database.memory.allActive().length > 0
    if (!hasRealData) return
    void this.pushCloudBackup({ silent: true })
  },
}

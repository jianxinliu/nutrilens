import { useEffect, useRef, useState, type ChangeEvent } from 'react'
import { Screen } from '../../core/app/Navigation'
import { isAiConfigured } from '../../core/data/AiSettings'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppIcon } from '../../ui/components/BrandIcons'
import {
  AppCard,
  AppDivider,
  EditorialNoteCard,
  SectionHeader,
  SettingRow,
  StatusBadge,
  StatusTone
} from '../../ui/components/Components'
import type { BackupFile, SettingsApp } from './app-types'
import { backupDeliveryEnvironment, deliverBackupFile, downloadBackupFile, prefersShare } from './backupDelivery'
import {
  APP_VERSION,
  PRIVACY_FOOTNOTE,
  aiProfileRowSubtitle,
  aiStatusBadgeText,
  appearanceSummary,
  backupExportDialogBody,
  backupExportSubtitle,
  memoryEntrySubtitle,
  memoryVersionGroups,
  usageSummary
} from './settingsLogic'
import {
  DialogActionButton,
  MemoryConsentDialog,
  SettingsDialog,
  SettingsSwitch
} from './SettingsSupport'

export function ProfileScreenView() {
  const app = useApp<SettingsApp>()
  useAppState(app)

  const [exportOpen, setExportOpen] = useState(false)
  const [includeApiKey, setIncludeApiKey] = useState(true)
  const [memoryConsentOpen, setMemoryConsentOpen] = useState(false)
  const [pendingBackup, setPendingBackup] = useState<BackupFile | null>(null)
  const [storageInfo, setStorageInfo] = useState<{
    usageMb: string | null
    ratio: number | null
    persisted: boolean | null
  }>({ usageMb: null, ratio: null, persisted: null })

  useEffect(() => {
    let active = true
    const storage = typeof navigator !== 'undefined' ? navigator.storage : undefined
    if (!storage) return
    const pPersisted =
      typeof storage.persisted === 'function' ? storage.persisted().catch(() => null) : Promise.resolve(null)
    const pEstimate =
      typeof storage.estimate === 'function' ? storage.estimate().catch(() => null) : Promise.resolve(null)
    void Promise.all([pPersisted, pEstimate]).then(([persisted, est]) => {
      if (!active) return
      const usage = typeof est?.usage === 'number' ? est.usage : null
      const quota = typeof est?.quota === 'number' && est.quota > 0 ? est.quota : null
      const usageMb = usage !== null ? `${(usage / (1024 * 1024)).toFixed(1)} MB` : null
      const ratio = usage !== null && quota !== null ? usage / quota : null
      setStorageInfo({ usageMb, ratio, persisted })
    })
    return () => {
      active = false
    }
  }, [])
  const fileInputRef = useRef<HTMLInputElement>(null)
  const exportingRef = useRef(false)

  const now = Date.now()
  const aiConfigured = isAiConfigured(app.aiSettings)
  const pendingChoices = memoryVersionGroups(app.memories).length
  const hasPreviousBackup = app.lastBackupAt > 0

  function handleMemoryToggle(next: boolean) {
    if (next && !app.memoryConsentAsked) {
      setMemoryConsentOpen(true)
      return
    }
    app.setMemoryEnabled(next)
  }

  async function runExport(incremental: boolean) {
    if (exportingRef.current) return
    exportingRef.current = true
    try {
      const shareMode = prefersShare(backupDeliveryEnvironment().platform)
      const file = await app.exportBackupDefault(includeApiKey, incremental, shareMode)
      if (!file) return
      if (shareMode) {
        // 导出耗时可能超过用户手势有效期，先收下文件，让用户点按后再唤起分享面板
        setPendingBackup(file)
        return
      }
      downloadBackupFile(file)
    } finally {
      exportingRef.current = false
    }
  }

  async function sharePendingBackup() {
    if (!pendingBackup) return
    const file = pendingBackup
    const outcome = await deliverBackupFile(file, backupDeliveryEnvironment())
    if (outcome === 'shared' || outcome === 'downloaded') {
      if (file.exportedAt) app.markBackupDelivered?.(file.exportedAt, file.summaryText)
      setPendingBackup(null)
    }
  }

  function downloadPendingBackup() {
    if (!pendingBackup) return
    const file = pendingBackup
    downloadBackupFile(file)
    if (file.exportedAt) app.markBackupDelivered?.(file.exportedAt, file.summaryText)
    setPendingBackup(null)
  }

  function startExport(incremental: boolean) {
    setExportOpen(false)
    if (incremental) {
      app.prepareExport(true, () => {
        void runExport(true).catch((error: unknown) => {
          console.error('导出增量备份失败', error)
        })
      })
      return
    }
    void runExport(false).catch((error: unknown) => {
      console.error('导出完整备份失败', error)
    })
  }

  function handleImportChange(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    // 清空选择，使同一个 zip 修改后还能再次选中导入
    event.target.value = ''
    if (!file) return
    void app.importBackup(file).catch((error: unknown) => {
      console.error('导入备份失败', error)
    })
  }

  return (
    <div className="st-screen">
      <header className="st-profile__header">
        <p className="st-eyebrow">食鉴 · 个人中心</p>
        <div className="st-profile__title-row">
          <h1 className="st-profile__title">我的</h1>
          <StatusBadge
            text={aiStatusBadgeText(aiConfigured)}
            tone={aiConfigured ? StatusTone.SUCCESS : StatusTone.WARNING}
          />
        </div>
        <p className="st-profile__subtitle">记忆、模型偏好与数据备份</p>
      </header>

      <main className="st-content">
        <section className="st-group">
          <SectionHeader title="数据与记忆" />
          <AppCard contentPadding="0" className="st-list-card">
            <SettingRow
              title="我的记忆"
              subtitle={memoryEntrySubtitle(app.memories.length, pendingChoices)}
              icon={<AppIcon name="leaf" size={20} />}
              iconContainer="var(--brand-soft)"
              iconTint="var(--brand)"
              showChevron={false}
              onClick={() => app.navigate(Screen.MEMORY)}
              trailing={
                <SettingsSwitch
                  checked={app.memoryEnabled}
                  onChange={handleMemoryToggle}
                  label="记忆开关"
                />
              }
            />
          </AppCard>
          <AppCard contentPadding="0" className="st-list-card">
            <SettingRow
              title="身体指标"
              subtitle="体重、血压、血糖等"
              icon={<AppIcon name="heart" size={20} />}
              iconContainer="var(--accent-soft)"
              iconTint="var(--accent)"
              onClick={() => app.openBodyMetrics()}
            />
          </AppCard>
        </section>

        <section className="st-group">
          <SectionHeader title="AI 解读 / 健康顾问" />
          <AppCard contentPadding="0" className="st-list-card">
            <SettingRow
              title="AI 设置"
              subtitle={aiProfileRowSubtitle(aiConfigured, app.aiSettings.providerLabel)}
              icon={<AppIcon name="chat" size={20} />}
              iconContainer="var(--info-soft)"
              iconTint="var(--info)"
              onClick={() => app.navigate(Screen.AI_SETTINGS)}
            />
            <AppDivider />
            <SettingRow
              title="AI 费用与用量"
              subtitle={usageSummary(app.aiUsage, now)}
              icon={<AppIcon name="clock" size={20} />}
              iconContainer="var(--success-soft)"
              iconTint="var(--success)"
              onClick={() => app.navigate(Screen.USAGE)}
            />
          </AppCard>
        </section>

        <section className="st-group">
          <SectionHeader title="备份与恢复" />
          <AppCard contentPadding="0" className="st-list-card">
            <SettingRow
              title="导出备份"
              subtitle={backupExportSubtitle(app.lastBackupAt)}
              icon={<AppIcon name="check-circle" size={20} />}
              iconContainer="var(--brand-soft)"
              iconTint="var(--brand)"
              showChevron={false}
              onClick={() => {
                setIncludeApiKey(true)
                setExportOpen(true)
              }}
            />
            <AppDivider />
            <SettingRow
              title="从备份恢复"
              icon={<AppIcon name="history" size={20} />}
              iconContainer="var(--info-soft)"
              iconTint="var(--info)"
              showChevron={false}
              onClick={() => fileInputRef.current?.click()}
            />
          </AppCard>
          <input
            ref={fileInputRef}
            type="file"
            accept=".zip,application/zip"
            hidden
            onChange={handleImportChange}
          />
          <EditorialNoteCard containerColor="var(--accent-soft)">
            <p className="st-backup-note__title">卸载或换机前请先导出备份</p>
            <p className="st-backup-note__body">
              卸载或清理浏览器站点数据会清空记录与照片。
              {storageInfo.usageMb ? ` 当前本地已占用约 ${storageInfo.usageMb}` : ''}
              {storageInfo.ratio !== null && storageInfo.ratio >= 0.8 ? '（空间接近上限，建议尽快导出备份）' : ''}
              {storageInfo.persisted === false ? '；浏览器尚未授予持久化存储，长期不访问可能被系统清理，建议添加到主屏幕并定期备份。' : ''}
            </p>
          </EditorialNoteCard>
        </section>

        <section className="st-group">
          <SectionHeader title="通用" />
          <AppCard contentPadding="0" className="st-list-card">
            <SettingRow
              title="外观"
              subtitle={appearanceSummary(app.visualStyle, app.themeMode, app.fontSize)}
              icon={<AppIcon name="image" size={20} />}
              iconContainer="var(--accent-soft)"
              iconTint="var(--accent)"
              onClick={() => app.navigate(Screen.APPEARANCE)}
            />
            <AppDivider />
            <SettingRow
              title="关于食鉴"
              subtitle={`版本 ${APP_VERSION}`}
              icon={<AppIcon name="info" size={20} />}
              iconContainer="var(--info-soft)"
              iconTint="var(--info)"
              onClick={() => app.navigate(Screen.ABOUT)}
            />
          </AppCard>
        </section>

        <EditorialNoteCard>
          <p className="st-privacy-note">{PRIVACY_FOOTNOTE}</p>
        </EditorialNoteCard>
      </main>

      {exportOpen && (
        <SettingsDialog
          title="导出备份"
          onDismiss={() => setExportOpen(false)}
          footer={
            <>
              <DialogActionButton
                variant="primary"
                text={hasPreviousBackup ? '仅导出新增' : '全量导出'}
                onClick={() => startExport(hasPreviousBackup)}
              />
              {hasPreviousBackup && (
                <DialogActionButton text="全量导出" onClick={() => startExport(false)} />
              )}
              <DialogActionButton
                variant="quiet"
                text="取消"
                onClick={() => setExportOpen(false)}
              />
            </>
          }
        >
          <p>{backupExportDialogBody(hasPreviousBackup)}</p>
          <label className="st-check-row">
            <input
              type="checkbox"
              checked={includeApiKey}
              onChange={(event) => setIncludeApiKey(event.target.checked)}
            />
            <span>把 API Key 一起写进备份（换机后免重填；文件请勿外传）</span>
          </label>
        </SettingsDialog>
      )}

      {pendingBackup && (
        <SettingsDialog
          title="备份已生成"
          onDismiss={() => setPendingBackup(null)}
          footer={
            <>
              <DialogActionButton variant="primary" text="存储或分享…" onClick={() => void sharePendingBackup()} />
              <DialogActionButton text="下载到文件" onClick={downloadPendingBackup} />
              <DialogActionButton variant="quiet" text="取消" onClick={() => setPendingBackup(null)} />
            </>
          }
        >
          <p>{pendingBackup.fileName}</p>
          <p>点「存储或分享…」可在系统面板里保存到「文件」、隔空投送或发到其他设备。</p>
        </SettingsDialog>
      )}

      <MemoryConsentDialog
        open={memoryConsentOpen}
        onClose={() => setMemoryConsentOpen(false)}
        onEnable={() => {
          app.markMemoryConsentAsked()
          app.setMemoryEnabled(true)
          setMemoryConsentOpen(false)
        }}
      />
    </div>
  )
}

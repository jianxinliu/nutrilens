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
import { HEALTH_GOAL_OPTIONS, HealthProfile } from '../../core/engine/HealthProfile'
import { HealthProfileDialog } from './HealthProfileDialog'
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
  const [nicknameOpen, setNicknameOpen] = useState(false)
  const [healthProfileOpen, setHealthProfileOpen] = useState(false)
  const [nicknameInput, setNicknameInput] = useState(() => app.userNickname ?? '')
  const [cloudOpen, setCloudOpen] = useState(false)
  const [cloudTokenInput, setCloudTokenInput] = useState(() => app.cloudSyncToken ?? '')
  const [cloudProfileInput, setCloudProfileInput] = useState(() => app.userNickname ?? '')
  const [cloudAutoInput, setCloudAutoInput] = useState(() => Boolean(app.cloudSyncAuto))
  const [cloudKeyInput, setCloudKeyInput] = useState(() => app.cloudSyncIncludeKey !== false)
  const [cloudTesting, setCloudTesting] = useState(false)
  const [cloudInfo, setCloudInfo] = useState<string | null>(null)
  const [cloudProfiles, setCloudProfiles] = useState<
    Array<{
      nickname: string
      isDefault: boolean
      exportedAt: number
      totalRecords: number
      updatedAt: number
    }>
  >([])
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
  const currentNickname = (app.userNickname ?? '').trim()
  const avatarGlyph = currentNickname ? Array.from(currentNickname)[0] : ''

  async function inspectCloud(token: string, profile: string) {
    const t = token.trim()
    const p = profile.trim()
    if (!t) return
    setCloudTesting(true)
    setCloudInfo(null)
    const [st, list] = await Promise.all([
      app.testCloudSync?.(t, p) ?? Promise.resolve(null),
      app.listCloudProfiles?.(t) ?? Promise.resolve([]),
    ])
    setCloudTesting(false)
    setCloudProfiles(list)
    if (st) {
      const spaceLabel = p ? `「${p}」空间` : '默认空间'
      setCloudInfo(
        st.hasSnapshot
          ? `连接正常（${spaceLabel}）：已有 ${st.totalRecords} 条记录、${st.imageCount} 张照片（${st.historyCount} 份历史快照）`
          : `连接正常（${spaceLabel}）：尚未备份（已有 ${st.imageCount} 张照片）`,
      )
    }
  }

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
    <div className="st-screen st-screen--profile">
      <header className="st-profile__header">
        <p className="st-eyebrow">食鉴 · 个人中心</p>
        <div className="st-profile__title-row">
          <h1 className="st-profile__title">{currentNickname ? `${currentNickname}的食鉴` : '我的'}</h1>
          <StatusBadge
            text={aiStatusBadgeText(aiConfigured)}
            tone={aiConfigured ? StatusTone.SUCCESS : StatusTone.WARNING}
          />
        </div>
        <p className="st-profile__subtitle">个人称呼、记忆、模型偏好与多用户云备份</p>
      </header>

      <main className="st-content">
        <AppCard
          className="st-user-card"
          contentPadding="14px 16px"
          onClick={() => {
            setNicknameInput(currentNickname)
            setNicknameOpen(true)
          }}
          ariaLabel="设置个人称呼"
        >
          <div className="st-user-card__row">
            <span className={`st-user-avatar ${currentNickname ? 'is-named' : ''}`} aria-hidden="true">
              {avatarGlyph || <AppIcon name="leaf" size={20} />}
            </span>
            <div className="st-user-card__body">
              <div className="st-user-card__name-row">
                <span className="st-user-card__name">{currentNickname || '还没有称呼'}</span>
                <span className="st-user-card__space">
                  {currentNickname ? `云空间：${currentNickname}` : '默认云空间'}
                </span>
              </div>
              <p className="st-user-card__hint">
                {currentNickname
                  ? 'AI 顾问会这样称呼你，云备份也按此称呼独立隔离'
                  : '填一个称呼（如 小明、妈妈），支持多用户独立云备份'}
              </p>
            </div>
            <span className="st-user-card__edit">{currentNickname ? '修改' : '去设置'}</span>
          </div>
        </AppCard>

        <section className="st-group">
          <SectionHeader title="数据与记忆" />
          <AppCard contentPadding="0" className="st-list-card">
            <SettingRow
              title="个人与家庭健康档案"
              subtitle={(() => {
                const hp = app.healthProfile ?? HealthProfile.empty()
                const goalLabel = HEALTH_GOAL_OPTIONS.find((g) => g.id === hp.primaryGoal)?.label ?? '均衡精力好'
                const target = app.dailyNutritionTarget ?? null
                if (target !== null) {
                  return `${goalLabel} · 日参考 ${Math.round(target.kcal)} kcal / 蛋白 ${Math.round(target.proteinGrams)}g${hp.familyNote ? ' · 含家人约束' : ''}`
                }
                return `${goalLabel} · 填身高体重自动算每日参考与全家方案`
              })()}
              icon={<AppIcon name="person" size={20} />}
              iconContainer="var(--brand-soft)"
              iconTint="var(--brand)"
              onClick={() => setHealthProfileOpen(true)}
            />
            <AppDivider />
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
              subtitle="体重、血压、血糖等（体重自动同步到档案目标）"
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
              title="私有云同步（Cloudflare R2）"
              subtitle={
                app.cloudSyncing
                  ? app.cloudSyncProgress || '正在同步…'
                  : (app.cloudSyncToken ?? '') !== ''
                    ? app.cloudLastSyncAt && app.cloudLastSyncAt > 0
                      ? `${currentNickname ? `空间「${currentNickname}」` : '默认空间'} · 上次同步 ${backupExportSubtitle(app.cloudLastSyncAt).replace(/^上次备份：/, '')}`
                      : `${currentNickname ? `空间「${currentNickname}」` : '默认空间'} · 点击立即备份或恢复`
                    : '按用户称呼分空间存私有 R2，家人共用也互不覆盖'
              }
              icon={<AppIcon name="check-circle" size={20} />}
              iconContainer="var(--success-soft)"
              iconTint="var(--success)"
              onClick={() => {
                const token = app.cloudSyncToken ?? ''
                setCloudTokenInput(token)
                setCloudProfileInput(currentNickname)
                setCloudAutoInput(Boolean(app.cloudSyncAuto))
                setCloudKeyInput(app.cloudSyncIncludeKey !== false)
                setCloudInfo(null)
                setCloudProfiles([])
                setCloudOpen(true)
                if (token.trim()) {
                  void inspectCloud(token, currentNickname)
                }
              }}
            />
            <AppDivider />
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

      {nicknameOpen && (
        <SettingsDialog
          title="怎么称呼你？"
          onDismiss={() => setNicknameOpen(false)}
          footer={
            <>
              <DialogActionButton
                variant="primary"
                text="保存称呼"
                onClick={() => {
                  app.setUserNickname?.(nicknameInput.trim())
                  setNicknameOpen(false)
                }}
              />
              <DialogActionButton variant="quiet" text="取消" onClick={() => setNicknameOpen(false)} />
            </>
          }
        >
          <p>首页问候、AI 营养顾问都会使用这个称呼；私有云备份也会按称呼自动隔开，方便家人或不同设备各自保存数据。</p>
          <label className="st-field">
            <span className="st-field__label">你的称呼</span>
            <input
              className="st-input"
              type="text"
              maxLength={24}
              value={nicknameInput}
              placeholder="比如：小明、妈妈、Kevin（留空使用默认空间）"
              onChange={(event) => setNicknameInput(event.target.value)}
            />
          </label>
        </SettingsDialog>
      )}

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

      {cloudOpen && (
        <SettingsDialog
          title="私有云同步（R2）"
          onDismiss={() => setCloudOpen(false)}
          footer={
            <>
              <DialogActionButton
                text={app.cloudSyncing ? '后台运行' : '关闭'}
                onClick={() => setCloudOpen(false)}
              />
              <DialogActionButton
                text={app.cloudSyncing ? '同步中…' : `从「${cloudProfileInput.trim() || '默认空间'}」恢复`}
                disabled={Boolean(app.cloudSyncing) || cloudTokenInput.trim() === ''}
                onClick={() => {
                  const chosen = cloudProfileInput.trim()
                  app.saveCloudSyncSettings?.(cloudTokenInput, cloudAutoInput, cloudKeyInput)
                  if (chosen) app.setUserNickname?.(chosen)
                  void app.pullCloudBackup?.(cloudTokenInput, chosen)
                }}
              />
              <DialogActionButton
                text={app.cloudSyncing ? '同步中…' : `备份到「${cloudProfileInput.trim() || '默认空间'}」`}
                variant="primary"
                disabled={Boolean(app.cloudSyncing) || cloudTokenInput.trim() === ''}
                onClick={() => {
                  const chosen = cloudProfileInput.trim()
                  app.saveCloudSyncSettings?.(cloudTokenInput, cloudAutoInput, cloudKeyInput)
                  if (chosen !== currentNickname) app.setUserNickname?.(chosen)
                  void app.pushCloudBackup?.({ token: cloudTokenInput, profile: chosen, includeApiKey: cloudKeyInput })
                }}
              />
            </>
          }
        >
          <p className="st-dialog__body">
            按用户称呼在你的 Cloudflare R2 中独立存放快照与照片，不同成员互不覆盖；照片按文件名增量上传，已删除记录的旧图自动清理。
          </p>
          <label className="st-field" style={{ marginTop: 8 }}>
            <span className="st-field__label">当前云备份用户（称呼）</span>
            <input
              className="st-input"
              type="text"
              maxLength={24}
              value={cloudProfileInput}
              disabled={Boolean(app.cloudSyncing)}
              placeholder="填称呼如 小明、妈妈；留空使用默认空间"
              onChange={(event) => {
                setCloudProfileInput(event.target.value)
                setCloudInfo(null)
              }}
            />
          </label>
          {cloudProfiles.length > 0 && (
            <div className="st-cloud-profiles" aria-label="云端已有用户空间">
              <span className="st-field__label">云端已有空间（点选切换）</span>
              <div className="st-cloud-profiles__list">
                {cloudProfiles.map((p) => {
                  const targetName = p.isDefault ? '' : p.nickname
                  const selected = cloudProfileInput.trim() === targetName
                  return (
                    <button
                      key={p.isDefault ? '__default__' : p.nickname}
                      type="button"
                      className={`st-cloud-chip ${selected ? 'is-selected' : ''}`}
                      disabled={Boolean(app.cloudSyncing)}
                      onClick={() => {
                        setCloudProfileInput(targetName)
                        void inspectCloud(cloudTokenInput, targetName)
                      }}
                    >
                      <span>{p.isDefault ? '默认空间' : p.nickname}</span>
                      <span className="st-cloud-chip__count">{p.totalRecords}条</span>
                    </button>
                  )
                })}
              </div>
            </div>
          )}
          <label className="st-field" style={{ marginTop: 10 }}>
            <span className="st-field__label">同步口令（SYNC_TOKEN）</span>
            <input
              className="st-input"
              type="password"
              autoComplete="off"
              spellCheck={false}
              value={cloudTokenInput}
              disabled={Boolean(app.cloudSyncing)}
              placeholder="输入服务端配置的私有口令"
              onChange={(event) => {
                setCloudTokenInput(event.target.value)
                setCloudInfo(null)
              }}
            />
          </label>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 10 }}>
            <button
              type="button"
              className="st-text-button"
              disabled={cloudTesting || Boolean(app.cloudSyncing) || cloudTokenInput.trim() === ''}
              onClick={() => {
                app.saveCloudSyncSettings?.(cloudTokenInput, cloudAutoInput, cloudKeyInput)
                void inspectCloud(cloudTokenInput, cloudProfileInput)
              }}
            >
              {cloudTesting ? '正在检查云端…' : '测试连接并查看全部用户空间'}
            </button>
          </div>
          <label className="st-checkbox-row" style={{ marginTop: 10 }}>
            <input
              type="checkbox"
              checked={cloudAutoInput}
              disabled={Boolean(app.cloudSyncing)}
              onChange={(event) => {
                const next = event.target.checked
                setCloudAutoInput(next)
                app.saveCloudSyncSettings?.(cloudTokenInput, next, cloudKeyInput)
              }}
            />
            <span>切到后台时自动静默云备份（最少间隔 5 分钟）</span>
          </label>
          <label className="st-checkbox-row">
            <input
              type="checkbox"
              checked={cloudKeyInput}
              disabled={Boolean(app.cloudSyncing)}
              onChange={(event) => {
                const next = event.target.checked
                setCloudKeyInput(next)
                app.saveCloudSyncSettings?.(cloudTokenInput, cloudAutoInput, next)
              }}
            />
            <span>同步时包含 AI Key 与服务商配置</span>
          </label>
          {app.cloudSyncing && (
            <p className="st-field__hint" role="status" style={{ marginTop: 8 }}>
              {app.cloudSyncProgress || '正在同步…'}（可关闭窗口，同步将在后台继续并在完成后提示）
            </p>
          )}
          {cloudInfo && (
            <p className="st-field__hint" role="status" style={{ marginTop: 8, color: 'var(--brand)' }}>
              {cloudInfo}
            </p>
          )}
          {app.cloudSyncError && !app.cloudSyncing && (
            <p className="st-field__error" role="alert" style={{ marginTop: 8 }}>
              {app.cloudSyncError}
            </p>
          )}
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

      {healthProfileOpen && (
        <HealthProfileDialog
          initialProfile={app.healthProfile ?? HealthProfile.empty()}
          bodyMetrics={app.bodyMetrics ?? []}
          onSave={(next) => app.saveHealthProfile?.(next)}
          onClose={() => setHealthProfileOpen(false)}
        />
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

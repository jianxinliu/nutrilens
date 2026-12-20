import { useState } from 'react'
import type { MemoryEntity } from '../../core/data/Entities'
import { MemoryCategory } from '../../core/engine/Memory'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppIcon } from '../../ui/components/BrandIcons'
import {
  AppCard,
  EditorialNoteCard,
  EmptyState,
  SectionHeader,
  SettingRow
} from '../../ui/components/Components'
import type { SettingsApp } from './app-types'
import {
  groupMemories,
  memoryVersionGroups,
  relativeTime,
  versionChoiceText,
  versionGroupKey,
  type VersionChoice
} from './settingsLogic'
import {
  DialogActionButton,
  MemoryConsentDialog,
  SettingsDialog,
  SettingsPage,
  SettingsSwitch,
  goBack
} from './SettingsSupport'

export function MemoryScreenView() {
  const app = useApp<SettingsApp>()
  useAppState(app)

  const [editing, setEditing] = useState<MemoryEntity | null>(null)
  const [deleting, setDeleting] = useState<MemoryEntity | null>(null)
  const [keeping, setKeeping] = useState<VersionChoice | null>(null)
  const [confirmClear, setConfirmClear] = useState(false)
  const [postponed, setPostponed] = useState<string[]>([])
  const [memoryConsentOpen, setMemoryConsentOpen] = useState(false)

  const now = Date.now()
  const versionGroups = memoryVersionGroups(app.memories).filter(
    (group) => !postponed.includes(versionGroupKey(group))
  )
  const groups = groupMemories(app.memories)

  function handleMemoryToggle(next: boolean) {
    if (next && !app.memoryConsentAsked) {
      setMemoryConsentOpen(true)
      return
    }
    app.setMemoryEnabled(next)
  }

  const actions = app.memories.length > 0 ? (
    <button type="button" className="st-topbar-action" onClick={() => app.tidyMemoriesNow()}>
      <AppIcon name="leaf" size={14} />
      整理
    </button>
  ) : undefined

  return (
    <SettingsPage
      title="我的记忆"
      subtitle={app.memories.length > 0 ? `${app.memories.length} 条` : null}
      onBack={() => goBack(app)}
      actions={actions}
    >
      <AppCard contentPadding="0" className="st-list-card">
        <SettingRow
          title="记忆功能"
          subtitle={
            app.memoryEnabled
              ? '已开启 · 会记住你的健康状况、饮食目标与忌口'
              : '已关闭 · 不再新增记忆，已有记忆仍可查看和删除'
          }
          icon={<AppIcon name="leaf" size={20} />}
          iconContainer="var(--brand-soft)"
          iconTint="var(--brand)"
          showChevron={false}
          trailing={
            <SettingsSwitch
              checked={app.memoryEnabled}
              onChange={handleMemoryToggle}
              label="记忆开关"
            />
          }
        />
      </AppCard>

      {versionGroups.map((group) => (
        <AppCard
          key={`v_${versionGroupKey(group)}`}
          className="st-version-card"
          contentPadding="var(--space-md)"
          containerColor="var(--warning-soft)"
          elevated={false}
        >
          <p className="st-version-card__title">
            「{MemoryCategory.label(group[0].category)}」里有 {group.length} 条说法不一样
          </p>
          <p className="st-version-card__hint">这类记忆不会自动清理，留哪条由你定。</p>
          {group.map((memory) => (
            <div key={memory.id} className="st-version-item">
              <div className="st-version-item__text">
                <p className="st-version-item__content">{memory.content}</p>
                <span className="st-version-item__time">{relativeTime(now, memory.lastSeenAt)}</span>
              </div>
              <button
                type="button"
                className="st-text-button"
                onClick={() =>
                  setKeeping({
                    keep: memory,
                    drop: group.filter((item) => item.id !== memory.id)
                  })
                }
              >
                留这条
              </button>
            </div>
          ))}
          <div className="st-version-card__footer">
            <button
              type="button"
              className="st-text-button"
              onClick={() => setPostponed((prev) => [...prev, versionGroupKey(group)])}
            >
              先不处理
            </button>
          </div>
        </AppCard>
      ))}

      <EditorialNoteCard>
        <p className="st-note-title">隐私与整理</p>
        <p className="st-note-body">
          记忆只保存在本机，可随时修改或删除。识别或咨询时会作为参考发送给你配置的 AI 服务商。
        </p>
        <p className="st-note-meta">
          {app.memoryTidySummary.trim() === ''
            ? '开启后每天闲时自动整理：合并重复、归档长期未再提及的内容。'
            : `${app.memoryTidySummary}（合并重复、归档过期）`}
        </p>
      </EditorialNoteCard>

      {app.memories.length === 0 ? (
        <EmptyState
          icon={<AppIcon name="leaf" size={32} />}
          title="还没有记忆"
          subtitle="聊天时告诉我你的健康状况、饮食目标或忌口，我会记住"
        />
      ) : (
        <>
          {groups.map((group) => (
            <section key={group.category} className="st-group">
              <SectionHeader title={MemoryCategory.label(group.category)} />
              <div className="st-stack">
                {group.items.map((memory) => (
                  <AppCard
                    key={memory.id}
                    className="st-memory-card"
                    contentPadding="var(--space-md)"
                  >
                    <div className="st-memory-row">
                      <div className="st-memory-row__text">
                        <p className="st-memory-row__content">{memory.content}</p>
                        <p className="st-memory-row__meta">
                          {memory.mentions} 次 · {relativeTime(now, memory.lastSeenAt)}
                        </p>
                      </div>
                      <div className="st-memory-row__actions">
                        <button
                          type="button"
                          className="st-icon-button st-icon-button--ghost"
                          aria-label="修改"
                          onClick={() => setEditing(memory)}
                        >
                          <AppIcon name="edit" size={20} />
                        </button>
                        <button
                          type="button"
                          className="st-icon-button st-icon-button--ghost"
                          aria-label="删除"
                          onClick={() => setDeleting(memory)}
                        >
                          <AppIcon name="trash" size={20} />
                        </button>
                      </div>
                    </div>
                  </AppCard>
                ))}
              </div>
            </section>
          ))}
          <div className="st-clear-row">
            <button
              type="button"
              className="st-text-button st-text-button--danger"
              onClick={() => setConfirmClear(true)}
            >
              清空全部
            </button>
          </div>
        </>
      )}

      {editing && (
        <MemoryEditDialog
          key={editing.id}
          memory={editing}
          onClose={() => setEditing(null)}
          onSave={(text) => {
            app.updateMemory(editing.id, text)
            setEditing(null)
          }}
        />
      )}

      {deleting && (
        <SettingsDialog
          title="删除这条记忆？"
          onDismiss={() => setDeleting(null)}
          footer={
            <>
              <DialogActionButton
                variant="danger"
                text="删除"
                onClick={() => {
                  app.deleteMemory(deleting.id)
                  setDeleting(null)
                }}
              />
              <DialogActionButton
                variant="quiet"
                text="取消"
                onClick={() => setDeleting(null)}
              />
            </>
          }
        >
          <p>{deleting.content}</p>
        </SettingsDialog>
      )}

      {keeping && (
        <SettingsDialog
          title="只保留这一条？"
          onDismiss={() => setKeeping(null)}
          footer={
            <>
              <DialogActionButton
                variant="danger"
                text="删除其余"
                onClick={() => {
                  keeping.drop.forEach((memory) => app.deleteMemory(memory.id))
                  setKeeping(null)
                }}
              />
              <DialogActionButton
                variant="quiet"
                text="取消"
                onClick={() => setKeeping(null)}
              />
            </>
          }
        >
          <p>{versionChoiceText(keeping)}</p>
        </SettingsDialog>
      )}

      {confirmClear && (
        <SettingsDialog
          title="清空全部记忆？"
          onDismiss={() => setConfirmClear(false)}
          footer={
            <>
              <DialogActionButton
                variant="danger"
                text="清空"
                onClick={() => {
                  app.clearMemories()
                  setConfirmClear(false)
                }}
              />
              <DialogActionButton
                variant="quiet"
                text="取消"
                onClick={() => setConfirmClear(false)}
              />
            </>
          }
        >
          <p>删除后无法恢复。</p>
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
    </SettingsPage>
  )
}

function MemoryEditDialog({
  memory,
  onSave,
  onClose
}: {
  memory: MemoryEntity
  onSave: (text: string) => void
  onClose: () => void
}) {
  const [text, setText] = useState(memory.content)

  return (
    <SettingsDialog
      title="修改记忆"
      onDismiss={onClose}
      footer={
        <>
          <DialogActionButton
            variant="primary"
            text="保存"
            disabled={text.trim() === ''}
            onClick={() => onSave(text)}
          />
          <DialogActionButton variant="quiet" text="取消" onClick={onClose} />
        </>
      }
    >
      <label className="st-field">
        <span className="st-field__label">记忆内容</span>
        <textarea
          className="st-textarea st-memory-editor"
          value={text}
          rows={4}
          autoFocus
          onChange={(event) => setText(event.target.value)}
        />
      </label>
    </SettingsDialog>
  )
}

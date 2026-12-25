/* [INPUT]: 依赖 ./AppModel 的 AppModel、./Navigation 的 MemoryAlert/PendingMemory、./AppModelConstants 的阈值、../engine 的 MemoryRules/DrugFoodRules/MemoryCategory、../ai 的 ChatContext 状态
 * [OUTPUT]: 导出 memoryActions 原型对象（画像引导、记忆开关/同意、整理、改/删/清、待确认记忆队列与撤销、本地提醒计算、AI 用量清空）与 MemoryActions 接口
 * [POS]: src/core/app 的记忆与用量动作，混入 AppModel.prototype；对应 MainViewModel 记忆/提醒方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { CONFIRM_SECONDS, MEMORY_SAVE_FAILED, TIDY_MIN_INTERVAL_MS } from './AppModelConstants'
import { AiTopic } from './Navigation'
import type { MemoryAlert, PendingMemory } from './Navigation'
import type { AnalysisResult } from '../engine/Models'
import { DrugFoodRules } from '../engine/DrugFoodRules'
import { MemoryCategory, MemoryRules } from '../engine/Memory'
import type { MemoryEntry } from '../engine/Memory'

export interface MemoryAlertContext {
  analysis: AnalysisResult | null
  ingredientText: string | null
  foodName: string | null
}

export interface MemoryActions {
  saveProfileIntro(answers: Record<string, string | undefined>): void
  dismissProfileIntro(): void
  setMemoryEnabled(enabled: boolean): void
  markMemoryConsentAsked(): void
  maybeTidyMemories(): Promise<void>
  tidyMemoriesNow(): Promise<void>
  updateMemory(id: number, content: string): void
  deleteMemory(id: number): void
  clearMemories(): void
  offerMemory(category: string, content: string): void
  undoPendingMemory(id: string): void
  confirmPendingMemory(id: string): void
  computeMemoryAlerts(analysis?: AnalysisResult | null, ingredientText?: string | null, foodName?: string | null): void
  clearAiUsage(): void
}

function pad2(n: number): string {
  return String(n).padStart(2, '0')
}

function formatTidyTime(ms: number): string {
  const d = new Date(ms)
  return `${d.getMonth() + 1}月${d.getDate()}日 ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

function engineEntries(app: AppModel): MemoryEntry[] {
  return app.memoryRepository.allActive().map((it) => ({
    id: it.id,
    category: it.category,
    content: it.content,
    firstSeenAt: it.firstSeenAt,
    lastSeenAt: it.lastSeenAt,
    mentions: it.mentions,
  }))
}

export const memoryActions: MemoryActions = {
  saveProfileIntro(this: AppModel, answers) {
    const nick = (answers.nickname ?? '').trim().replace(/\s+/g, ' ').slice(0, 24)
    if (nick !== '') {
      try {
        this.settings.setUserNickname(nick)
        this.userNickname = nick
      } catch {
        // 称呼写入失败不阻断其余画像记忆保存
      }
    }
    const pairs: Array<[string, string | null]> = [
      [MemoryCategory.PROFILE, answers.age?.trim() ? `年龄段 ${answers.age.trim()}` : null],
      [
        MemoryCategory.PROFILE,
        answers.sex?.trim() && answers.sex.trim() !== '不便透露' ? `性别 ${answers.sex.trim()}` : null,
      ],
      [MemoryCategory.GOAL, answers.goal?.trim() ? `目标：${answers.goal.trim()}` : null],
      [
        MemoryCategory.DIET,
        answers.diet?.trim() && !(answers.diet ?? '').includes('无忌口') ? `饮食：${answers.diet!.trim()}` : null,
      ],
      [
        MemoryCategory.ALLERGY,
        answers.allergy?.trim() && answers.allergy.trim() !== '无' ? `避开：${answers.allergy.trim()}` : null,
      ],
    ]
    let firstFailure: unknown = null
    for (const [category, text] of pairs) {
      if (text === null) continue
      try {
        this.memoryRepository.remember(category, text, 'profile_intro')
      } catch (err) {
        if (firstFailure === null) firstFailure = err
      }
    }
    try {
      this.settings.setProfileIntroDone(true)
    } catch (err) {
      if (firstFailure === null) firstFailure = err
    }
    this.commit()
    if (firstFailure !== null) this.showMessage('资料没有全部存上，可在记忆里补充', 'ERROR')
  },

  dismissProfileIntro(this: AppModel) {
    try {
      this.settings.setProfileIntroDone(true)
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('没能记住这次跳过，下次可能还会询问', 'ERROR')
    }
  },

  setMemoryEnabled(this: AppModel, enabled) {
    try {
      this.settings.setMemoryEnabled(enabled)
      this.memoryEnabled = enabled
      this.computeMemoryAlerts(
        this.memoryAlertContext.analysis,
        this.memoryAlertContext.ingredientText,
        this.memoryAlertContext.foodName,
      )
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('记忆开关没存上，请再试一次', 'ERROR')
    }
  },

  markMemoryConsentAsked(this: AppModel) {
    try {
      this.settings.setMemoryConsentAsked(true)
      this.memoryConsentAsked = true
      this.emit()
    } catch {
      this.showMessage('这次状态没存上，请再试一次', 'ERROR')
    }
  },

  async maybeTidyMemories(this: AppModel) {
    await startTidy(this, false)
  },

  async tidyMemoriesNow(this: AppModel) {
    await startTidy(this, true)
  },

  updateMemory(this: AppModel, id, content) {
    try {
      this.memoryRepository.updateContent(id, content)
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('记忆没改成，请再试一次', 'ERROR')
    }
  },

  deleteMemory(this: AppModel, id) {
    try {
      this.memoryRepository.delete(id)
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('记忆没删掉，请再试一次', 'ERROR')
    }
  },

  clearMemories(this: AppModel) {
    try {
      this.memoryRepository.clear()
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('记忆没清空，请再试一次', 'ERROR')
    }
  },

  offerMemory(this: AppModel, category, content) {
    if (!this.memoryEnabled) return
    this.memorySeq += 1
    const id = `${this.now()}-${this.memorySeq}`
    const item: PendingMemory = { id, category, content, remainingSec: CONFIRM_SECONDS }
    this.memoryBacklog.push(item)
    if (!aiBusy(this)) flushBacklog(this)
  },

  undoPendingMemory(this: AppModel, id) {
    const timer = this.memoryTimers.get(id)
    if (timer !== undefined) clearInterval(timer)
    this.memoryTimers.delete(id)
    this.pendingMemories = this.pendingMemories.filter((it) => it.id !== id)
    this.emit()
  },

  confirmPendingMemory(this: AppModel, id) {
    const item = this.pendingMemories.find((it) => it.id === id)
    if (item === undefined) return
    const timer = this.memoryTimers.get(id)
    if (timer !== undefined) clearInterval(timer)
    this.memoryTimers.delete(id)
    this.pendingMemories = this.pendingMemories.filter((it) => it.id !== id)
    this.emit()
    saveMemoryItem(this, item)
  },

  computeMemoryAlerts(this: AppModel, analysis = null, ingredientText = null, foodName = null) {
    this.memoryAlertContext = { analysis, ingredientText, foodName }
    const next = computeAlerts(this, this.memoryEnabled, analysis, ingredientText, foodName)
    if (next.length !== this.memoryAlerts.length || next.some((a, i) => a.title !== this.memoryAlerts[i]?.title || a.detail !== this.memoryAlerts[i]?.detail)) {
      this.memoryAlerts = next
    }
  },

  clearAiUsage(this: AppModel) {
    try {
      this.database.aiUsage.clearAll()
      this.aiUsage = []
      this.emit()
    } catch {
      this.showMessage('用量记录没清掉，请再试一次', 'ERROR')
    }
  },
}

function computeAlerts(
  app: AppModel,
  enabled: boolean,
  analysis: AnalysisResult | null,
  ingredientText: string | null,
  foodName: string | null,
): MemoryAlert[] {
  if (!enabled) return []
  let entries: MemoryEntry[] = []
  try {
    entries = engineEntries(app)
  } catch {
    entries = []
  }
  if (entries.length === 0) return []
  const out: MemoryAlert[] = []
  try {
    if (analysis !== null && analysis.ok) {
      const p = analysis.per100
      const list = MemoryRules.nutritionAlerts(
        entries,
        p['sodium'] ?? null,
        p['sugar'] ?? null,
        p['saturatedFat'] ?? null,
        p['energy'] ?? null,
      )
      for (const it of list) out.push({ level: it.level, title: it.title, detail: it.detail })
    } else if (ingredientText !== null && ingredientText.trim() !== '') {
      for (const it of MemoryRules.ingredientAlerts(entries, ingredientText)) {
        out.push({ level: it.level, title: it.title, detail: it.detail })
      }
    }
    const foodText = [foodName ?? '', ingredientText ?? ''].map((s) => s.trim()).filter((s) => s !== '').join(' ')
    if (foodText !== '') {
      const rejects = DrugFoodRules.alerts(entries.map((e) => e.content).join('；'), foodText)
      for (const it of rejects) out.push({ level: 'warn', title: it.title, detail: it.detail })
    }
  } catch {
    return out
  }
  return out
}

function aiBusy(app: AppModel): boolean {
  return Object.values(app.aiChats).some((chat) => chat.loading)
}

function flushBacklog(app: AppModel): void {
  while (app.memoryBacklog.length > 0) {
    const item = app.memoryBacklog.shift()
    if (item !== undefined) showPendingMemory(app, item)
  }
}

function saveMemoryItem(app: AppModel, item: PendingMemory): void {
  try {
    app.memoryRepository.remember(item.category, item.content)
    app.refreshDerived()
    app.emit()
  } catch {
    app.showMessage(MEMORY_SAVE_FAILED, 'ERROR')
  }
}

function showPendingMemory(app: AppModel, item: PendingMemory): void {
  const id = item.id
  app.pendingMemories = [...app.pendingMemories, { ...item }]
  app.emit()
  const old = app.memoryTimers.get(id)
  if (old !== undefined) clearInterval(old)
  const timer = setInterval(() => {
    const current = app.pendingMemories.find((it) => it.id === id)
    if (current === undefined) {
      clearInterval(timer)
      app.memoryTimers.delete(id)
      return
    }
    const nextSec = current.remainingSec - 1
    if (nextSec <= 0) {
      clearInterval(timer)
      app.memoryTimers.delete(id)
      app.pendingMemories = app.pendingMemories.filter((it) => it.id !== id)
      app.emit()
      saveMemoryItem(app, current)
    } else {
      app.pendingMemories = app.pendingMemories.map((it) => (it.id === id ? { ...it, remainingSec: nextSec } : it))
      app.emit()
    }
  }, 1000)
  app.memoryTimers.set(id, timer)
}

async function startTidy(app: AppModel, force: boolean): Promise<void> {
  if (app.tidyRunning) return
  app.tidyRunning = true
  try {
    let enabled = false
    try {
      enabled = app.settings.memoryEnabled()
    } catch {
      enabled = app.memoryEnabled
    }
    if (!enabled) return
    const now = app.now()
    if (!force && now - app.settings.memoryLastTidyAt() < TIDY_MIN_INTERVAL_MS) return
    const r = app.memoryRepository.consolidate(now)
    const detail = !r.changed
      ? '无重复或过期条目'
      : [
          r.merged > 0 ? `合并 ${r.merged} 条` : null,
          r.archived > 0 ? `归档 ${r.archived} 条` : null,
          r.conflicts > 0 ? `标注 ${r.conflicts} 条冲突` : null,
        ].filter((s): s is string => s !== null).join('，') || '无重复或过期条目'
    app.settings.setMemoryTidy(now, `上次整理：${formatTidyTime(now)} · ${detail}`)
    app.memoryTidySummary = `上次整理：${formatTidyTime(now)} · ${detail}`
    app.commit()
  } catch {
    if (force) app.showMessage('记忆整理失败，请稍后再试', 'ERROR')
  } finally {
    app.tidyRunning = false
  }
}

export { aiBusy, flushBacklog, AiTopic }

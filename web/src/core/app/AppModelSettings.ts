/* [INPUT]: 依赖 ./AppModel 的 AppModel、../ai/AgentPrompt.SYSTEM_PROMPT、../ai/AiModels 与 ../data/AiSettings 字段类型、../engine/DietSchoolFit
 * [OUTPUT]: 导出 settingsActions 原型对象（主题/字号/视觉风格/图标同步/杯量/饮食流派设置、AI 设置保存与连接测试、模型列表加载/重置）与 SettingsActions 接口
 * [POS]: src/core/app 的设置类动作，混入 AppModel.prototype；对应 MainViewModel 设置/偏好方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { AgentPrompt } from '../ai/AgentPrompt'
import type { AiSettings, AiSettingsFields } from '../data/AiSettings'
import { aiSettingsFields } from '../data/AiSettings'
import type { HistoryEntity } from '../data/Entities'
import type { HistoryTag } from '../data/SettingsStore'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import { EatingMethod, type EatingMethodId } from '../engine/EatingMethod'
import { HealthProfile, type UserHealthProfile } from '../engine/HealthProfile'
import { errorMessage, localDayKey } from './AppModel'

/** 红黑榜稳定内容键：不拼入可变的 rawText（AI 解读会回写 review），换机恢复与示例记录都稳定。 */
export function historyTagKey(item: Pick<HistoryEntity, 'createdAt' | 'kind' | 'title' | 'isSample'>): string {
  const kind = item.kind.trim()
  const title = item.title.trim()
  if (item.isSample) return `sample|${kind}|${title}`
  return `rec|${item.createdAt}|${kind}|${title}`
}

export interface SettingsActions {
  setThemeMode(mode: string): void
  setFontSize(size: string): void
  setVisualStyle(style: string): void
  setSyncLauncherIcon(enabled: boolean): void
  setWaterCupMl(ml: number): void
  setUserNickname(name: string): void
  saveHealthProfile(profile: UserHealthProfile): void
  toggleWeeklyExperimentToday(): void
  setDietSchoolId(id: string): void
  setEatingMethod(
    id: EatingMethodId,
    startOrOptions?: number | { startMinutes?: number; cutoffMinutes?: number },
    cutoffMinutes?: number,
  ): void
  getHistoryTag(item: HistoryEntity): HistoryTag | null
  setHistoryTag(item: HistoryEntity, tag: HistoryTag | null): void
  saveAiSettings(cfg: AiSettingsFields): void
  saveCustomPrompt(text: string): void
  testAiSettings(cfg: AiSettings): Promise<void>
  loadModels(cfg: AiSettings, force?: boolean): void
  resetModels(cfg: AiSettings): void
}

function modelKey(cfg: Pick<AiSettings, 'provider' | 'baseUrl'>): string {
  return `${cfg.provider}|${cfg.baseUrl.trim().replace(/\/+$/, '')}`
}

export const settingsActions: SettingsActions = {
  setUserNickname(this: AppModel, name) {
    const clean = name.trim().replace(/\s+/g, ' ').slice(0, 24)
    try {
      this.settings.setUserNickname(clean)
      this.userNickname = clean
      this.emit()
    } catch {
      this.showMessage('称呼没存上，请再试一次', 'ERROR')
    }
  },

  saveHealthProfile(this: AppModel, profile) {
    const normalized = HealthProfile.decode(HealthProfile.encode(profile))
    try {
      this.settings.setHealthProfileJson(HealthProfile.encode(normalized))
      this.healthProfile = normalized
      this.refreshDerived()
      this.emit()
      this.showMessage('个人与家庭档案已更新', 'SUCCESS')
    } catch {
      this.showMessage('档案没存上，请再试一次', 'ERROR')
    }
  },

  toggleWeeklyExperimentToday(this: AppModel) {
    const todayKey = localDayKey(this.now())
    const expId = this.weeklyExperiment.id
    const cur = new Set(HealthProfile.recentExperimentDays(this.experimentDoneDays, todayKey))
    const added = !cur.has(todayKey)
    if (added) cur.add(todayKey)
    else cur.delete(todayKey)
    const next = HealthProfile.recentExperimentDays([...cur], todayKey)
    try {
      this.settings.setWeeklyExperimentJson(
        HealthProfile.encodeExperimentProgress({ experimentId: expId, doneDateKeys: next }),
      )
      this.experimentDoneDays = next
      this.emit()
      this.showMessage(added ? '已完成今日微实验打卡' : '已取消今日微实验打卡', 'SUCCESS')
    } catch {
      this.showMessage('打卡没存上，请再试一次', 'ERROR')
    }
  },

  setThemeMode(this: AppModel, mode) {
    try {
      this.settings.setThemeMode(mode)
      this.themeMode = mode
      this.emit()
    } catch {
      this.showMessage('外观设置没存上，请再试一次', 'ERROR')
    }
  },

  setFontSize(this: AppModel, size) {
    try {
      this.settings.setFontSize(size)
      this.fontSize = size
      this.emit()
    } catch {
      this.showMessage('外观设置没存上，请再试一次', 'ERROR')
    }
  },

  setVisualStyle(this: AppModel, style) {
    try {
      this.settings.setVisualStyle(style)
      this.visualStyle = style
      this.emit()
    } catch {
      this.showMessage('外观设置没存上，请再试一次', 'ERROR')
    }
  },

  setSyncLauncherIcon(this: AppModel, enabled) {
    try {
      this.settings.setSyncLauncherIcon(enabled)
      this.syncLauncherIcon = enabled
      this.emit()
    } catch {
      this.showMessage('外观设置没存上，请再试一次', 'ERROR')
    }
  },

  setWaterCupMl(this: AppModel, ml) {
    if (!Number.isFinite(ml)) return
    const next = Math.min(1000, Math.max(100, Math.trunc(ml)))
    try {
      this.settings.setWaterCupMl(next)
      this.waterCupMl = next
      this.emit()
    } catch {
      this.showMessage('杯量没存上，请再试一次', 'ERROR')
    }
  },

  setDietSchoolId(this: AppModel, id) {
    const resolved = DietSchoolFit.resolveId(id)
    try {
      this.settings.setDietSchoolId(resolved)
      this.dietSchoolId = resolved
      this.dietSchoolFit = this.computeDietSchoolFit(resolved)
      this.dietSchoolSample = { ...this.dietSchoolSample, schoolId: resolved }
      this.refreshDerived()
      this.showMessage(`已切换为「${DietSchoolFit.schoolOrDefault(resolved).title}」`, 'SUCCESS')
      this.refreshDayReviewIfVisible()
      void this.refreshConsultStarters()
    } catch {
      this.showMessage('饮食模式没存上，请再试一次', 'ERROR')
    }
  },

  setEatingMethod(this: AppModel, id, startOrOptions, cutoffMinutes) {
    const resolved = EatingMethod.resolveId(id)
    const spec = EatingMethod.spec(resolved)
    const defaultStartMin = spec.defaultStartHour * 60
    const isObj = typeof startOrOptions === 'object' && startOrOptions !== null
    let rawStart: number
    if (isObj && startOrOptions.startMinutes !== undefined) {
      rawStart = startOrOptions.startMinutes
    } else if (typeof startOrOptions === 'number') {
      rawStart =
        startOrOptions >= 0 && startOrOptions <= 23
          ? Math.round(startOrOptions) * 60
          : startOrOptions
    } else {
      rawStart = resolved !== this.eatingMethodId ? defaultStartMin : this.eatingWindowStartMinutes
    }
    const rawCutoff =
      isObj && startOrOptions.cutoffMinutes !== undefined
        ? startOrOptions.cutoffMinutes
        : cutoffMinutes !== undefined
          ? cutoffMinutes
          : this.eatingCutoffMinutes
    const nextStartMin = EatingMethod.clampStartMinutes(rawStart, defaultStartMin)
    const nextCutoffMin = EatingMethod.clampCutoffMinutes(
      rawCutoff,
      (spec.cutoffHour ?? 20) * 60,
    )
    try {
      this.settings.setEatingMethodId(resolved)
      this.settings.setEatingWindowStartMinutes(nextStartMin)
      this.settings.setEatingCutoffMinutes(nextCutoffMin)
      this.eatingMethodId = resolved
      this.eatingWindowStartMinutes = nextStartMin
      this.eatingWindowStartHour = Math.floor(nextStartMin / 60)
      this.eatingCutoffMinutes = nextCutoffMin
      this.refreshDerived()
      this.showMessage(
        resolved === 'none' ? '已关闭进食节律限制' : `已启用「${spec.title}」`,
        'SUCCESS',
      )
      this.refreshDayReviewIfVisible()
      void this.refreshConsultStarters()
    } catch {
      this.showMessage('进食方法没存上，请再试一次', 'ERROR')
    }
  },

  getHistoryTag(this: AppModel, item) {
    const key = historyTagKey(item)
    return this.historyTags[key] ?? null
  },

  setHistoryTag(this: AppModel, item, tag) {
    const key = historyTagKey(item)
    const next = { ...this.historyTags }
    if (tag === null) delete next[key]
    else next[key] = tag
    try {
      this.settings.setHistoryTags(next)
      this.historyTags = next
      this.showMessage(
        tag === 'fav' ? '已加入常购红榜' : tag === 'avoid' ? '已加入避雷黑榜' : '已取消红黑榜标记',
        'SUCCESS',
        2500,
      )
    } catch {
      this.showMessage('标记没存上，请再试一次', 'ERROR')
    }
  },

  saveAiSettings(this: AppModel, cfg) {
    try {
      this.settings.setAiSettings(aiSettingsFields(cfg))
      this.aiSettings = this.readAiSettings()
      this.showMessage('AI 设置已保存', 'SUCCESS')
    } catch (err) {
      this.ui = { ...this.ui, error: `保存失败：${errorMessage(err)}` }
      this.emit()
    }
  },

  saveCustomPrompt(this: AppModel, text) {
    const trimmed = text.trim()
    const t = trimmed === AgentPrompt.SYSTEM_PROMPT ? '' : trimmed
    try {
      this.settings.setCustomPrompt(t)
      this.aiSettings = this.readAiSettings()
      this.showMessage(
        t === '' ? '已恢复默认提示词' : '提示词已保存，新对话生效',
        'SUCCESS',
      )
    } catch (err) {
      this.ui = { ...this.ui, error: `保存失败：${errorMessage(err)}` }
      this.emit()
    }
  },

  async testAiSettings(this: AppModel, cfg) {
    if (!cfg.isConfigured) {
      this.ui = { ...this.ui, aiTestMessage: '请先选择 Provider，并填写 Base URL 与模型' }
      this.emit()
      return
    }
    this.ui = { ...this.ui, aiTesting: true, aiTestMessage: null }
    this.emit()
    try {
      const reply = await this.aiDeps.testConnection(cfg)
      this.ui = { ...this.ui, aiTesting: false, aiTestMessage: `连接成功：${reply.slice(0, 120)}` }
    } catch (err) {
      this.ui = { ...this.ui, aiTesting: false, aiTestMessage: `连接失败：${errorMessage(err)}` }
    }
    this.emit()
  },

  loadModels(this: AppModel, cfg, force = false) {
    const key = modelKey(cfg)
    if (!force) {
      const cached = this.modelCache.get(key)
      if (cached !== undefined) {
        this.modelList = { key, models: [...cached], loading: false, error: null }
        this.emit()
        return
      }
      if (this.modelList.key === key && this.modelList.loading) return
    }
    if (cfg.baseUrl.trim() === '') {
      this.modelList = { key, models: [], loading: false, error: '请先填写 Base URL' }
      this.emit()
      return
    }
    this.modelJob?.abort()
    this.modelList = { key, models: [], loading: true, error: null }
    this.emit()
    const ctrl = new AbortController()
    this.modelJob = ctrl
    void this.aiDeps.listModels(cfg, { signal: ctrl.signal }).then(
      (models) => {
        if (this.modelJob !== ctrl || this.modelList.key !== key) return
        this.modelCache.set(key, [...models])
        this.modelList = { key, models: [...models], loading: false, error: null }
        this.emit()
      },
      (err: unknown) => {
        if (this.modelJob !== ctrl || this.modelList.key !== key) return
        this.modelList = { key, models: [], loading: false, error: errorMessage(err) }
        this.emit()
      },
    )
  },

  resetModels(this: AppModel, cfg) {
    const key = modelKey(cfg)
    if (this.modelList.key === key) return
    this.modelJob?.abort()
    this.modelJob = null
    const cached = this.modelCache.get(key)
    this.modelList = cached !== undefined
      ? { key, models: [...cached], loading: false, error: null }
      : { key, models: [], loading: false, error: null }
    this.emit()
  },
}

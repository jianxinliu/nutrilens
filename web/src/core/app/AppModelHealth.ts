/* [INPUT]: 依赖 ./AppModel 的 AppModel、../engine 的 BodyMetricKind/FoodStandardLibrary/GlycemicIndex/StandardLookup/GlycemicLookup 解析、../ai 的 AiMessage 工厂、../data/Entities 的 normalizeGlycemicName、../data/AiSettings 的 makeAiSettings
 * [OUTPUT]: 导出 healthActions 原型对象（restoreCustomExtras/addBodyMetric/deleteBodyMetric/lookupMissingStandard/lookupMissingGlycemic/markWeekReportSeen）与 HealthActions 接口
 * [POS]: src/core/app 的健康指标、本地标准/GI 补查与周报已读动作，混入 AppModel.prototype；对应 MainViewModel 对应方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { errorMessage, isCancel } from './AppModel'
import { aiMessage } from '../ai/AiModels'
import { AiPurpose } from '../ai/AiModels'
import { GlycemicLookup } from '../ai/GlycemicLookup'
import { StandardLookup } from '../ai/StandardLookup'
import { aiSettingsFields, makeAiSettings } from '../data/AiSettings'
import { normalizeGlycemicName } from '../data/Entities'
import type { CustomGlycemicEntity, CustomStandardEntity } from '../data/Entities'
import { BodyMetricKind } from '../engine/BodyMetrics'
import { FoodStandardLibrary } from '../engine/FoodStandards'
import type { FoodStandard } from '../engine/FoodStandards'
import { GlycemicFood, GlycemicIndex } from '../engine/GlycemicIndex'

export interface HealthActions {
  restoreCustomExtras(): void
  addBodyMetric(kind: string, value: number, second: number | null, at: number, note?: string): void
  deleteBodyMetric(id: number): void
  lookupMissingStandard(query: string): Promise<void>
  lookupMissingGlycemic(query: string): Promise<void>
  markWeekReportSeen(): void
}

function parseStringList(raw: string): string[] {
  try {
    const value: unknown = JSON.parse(raw)
    if (!Array.isArray(value)) return []
    return value.filter((it): it is string => typeof it === 'string')
  } catch {
    return []
  }
}

function standardFromEntity(e: CustomStandardEntity): FoodStandard {
  return {
    code: e.code,
    year: e.year,
    title: e.title,
    category: e.category,
    kind: e.kind,
    scope: e.scope,
    keyPoints: parseStringList(e.keyPointsJson),
    grades: e.grades,
    howToPick: e.howToPick,
    related: parseStringList(e.relatedJson),
    sources: parseStringList(e.sourcesJson),
    pending: '',
  }
}

function foodFromCustomEntity(e: CustomGlycemicEntity): ReturnType<typeof GlycemicFood> | null {
  try {
    return GlycemicFood(e.id, e.name, e.category, e.gi, e.note, [], e.source)
  } catch {
    return null
  }
}

function lastAnswerText(messages: Array<{ role: string; toolCalls: readonly unknown[]; content: string }>): string {
  for (let i = messages.length - 1; i >= 0; i -= 1) {
    const m = messages[i]
    if (m.role === 'assistant' && m.toolCalls.length === 0) return m.content
  }
  return ''
}

export const healthActions: HealthActions = {
  restoreCustomExtras(this: AppModel) {
    try {
      const standards = this.database.customStandard.all().map(standardFromEntity)
      FoodStandardLibrary.setExtras(standards)
      this.standardExtrasVersion += 1
    } catch {
      // 读取旧标准失败时保留内置标准，不让启动失败。
    }
    try {
      const foods = this.database.customGlycemic
        .all()
        .map(foodFromCustomEntity)
        .filter((it): it is NonNullable<typeof it> => it !== null)
      GlycemicIndex.setExtras(foods)
      this.glycemicExtrasVersion += 1
    } catch {
      // 同上。
    }
  },

  addBodyMetric(this: AppModel, kind, value, second, at, note = '') {
    const k = BodyMetricKind.fromKey(kind)
    if (k === null) return
    if (!Number.isFinite(value) || value <= 0) return
    if (k === BodyMetricKind.BLOOD_PRESSURE && (second === null || !Number.isFinite(second) || second <= 0)) return
    try {
      this.database.bodyMetric.insert({
        kind: k,
        value,
        second,
        at,
        note: note.trim(),
      })
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('这次记录没存上，请重新记一次', 'ERROR')
    }
  },

  deleteBodyMetric(this: AppModel, id) {
    try {
      this.database.bodyMetric.deleteById(id)
      this.refreshDerived()
      this.emit()
    } catch {
      this.showMessage('这条记录没删掉，请再试一次', 'ERROR')
    }
  },

  async lookupMissingStandard(this: AppModel, query): Promise<void> {
    const q = query.trim()
    if (q.length < 2) return
    if (this.standardLookupLoading && this.lastStandardLookupQuery === q) return
    this.standardLookupJob?.abort()
    const ctrl = new AbortController()
    this.standardLookupJob = ctrl
    this.lastStandardLookupQuery = q
    this.standardLookupLoading = true
    this.standardLookupHint = `正在联网查「${q}」…`
    this.emit()
    try {
      const cfg = this.readAiSettings()
      if (!cfg.isConfigured) {
        this.standardLookupHint = '未配置 AI，无法自动补充标准'
        return
      }
      const history = [
        aiMessage({ role: 'system', content: StandardLookup.SYSTEM_PROMPT }),
        aiMessage({ role: 'user', content: StandardLookup.userText(q) }),
      ]
      const out = await this.aiDeps.converse(
        makeAiSettings({ ...aiSettingsFields(cfg), webSearch: true, temperature: 0 }),
        history,
        AiPurpose.LOOKUP_STANDARD,
        null,
        () => undefined,
        { signal: ctrl.signal },
      )
      if (this.disposedFlag || this.standardLookupJob !== ctrl) return
      const text = lastAnswerText(out.messages)
      const found = StandardLookup.parse(text)
      if (found.length === 0) {
        this.standardLookupHint = `没查到「${q}」对应的公开标准，可换关键词或去咨询里问`
        return
      }
      const now = this.now()
      for (const s of found) {
        this.database.customStandard.insert({
          code: s.code,
          year: s.year,
          title: s.title,
          category: s.category,
          kind: s.kind,
          scope: s.scope,
          keyPointsJson: JSON.stringify(s.keyPoints),
          grades: s.grades,
          howToPick: s.howToPick,
          relatedJson: JSON.stringify(s.related),
          sourcesJson: JSON.stringify(s.sources),
          createdAt: now,
        })
      }
      const first = found[0]
      this.standardCode = first.code
      this.standardLookupHint = `已补充 ${found.map((s) => `${s.code} ${s.title}`).join('、')}`
      this.restoreCustomExtras()
      this.showMessage(`已写入标准库：${first.code} ${first.title}`, 'SUCCESS')
    } catch (err) {
      if (isCancel(err) || this.disposedFlag || this.standardLookupJob !== ctrl) return
      this.standardLookupHint = `查证失败：${errorMessage(err) === '未知错误' ? '网络错误' : errorMessage(err)}`
    } finally {
      if (this.standardLookupJob === ctrl) {
        this.standardLookupJob = null
        this.standardLookupLoading = false
        this.emit()
      }
    }
  },

  async lookupMissingGlycemic(this: AppModel, query): Promise<void> {
    const q = query.trim()
    if (q.length < 1) return
    const hit = GlycemicIndex.find(q)
    if (hit !== null) {
      this.glycemicLookupHint = `本地已有「${hit.name}」：GI ${GlycemicIndex.formatGi(hit.gi)}`
      this.emit()
      return
    }
    if (this.glycemicLookupLoading && this.lastGlycemicLookupQuery === q) return
    this.glycemicLookupJob?.abort()
    const ctrl = new AbortController()
    this.glycemicLookupJob = ctrl
    this.lastGlycemicLookupQuery = q
    this.glycemicLookupLoading = true
    this.glycemicLookupHint = `正在联网查「${q}」…`
    this.emit()
    try {
      const cfg = this.readAiSettings()
      if (!cfg.isConfigured) {
        this.glycemicLookupHint = '未配置 AI，无法自动补查'
        return
      }
      const history = [
        aiMessage({ role: 'system', content: GlycemicLookup.SYSTEM_PROMPT }),
        aiMessage({ role: 'user', content: GlycemicLookup.userText(q) }),
      ]
      const out = await this.aiDeps.converse(
        makeAiSettings({ ...aiSettingsFields(cfg), webSearch: true, temperature: 0 }),
        history,
        AiPurpose.LOOKUP_GI,
        null,
        () => undefined,
        { signal: ctrl.signal },
      )
      if (this.disposedFlag || this.glycemicLookupJob !== ctrl) return
      const text = lastAnswerText(out.messages)
      const found = GlycemicLookup.parse(text)
      if (found === null) {
        this.glycemicLookupHint = `没查到「${q}」的可靠 GI 数据，可换个叫法或问咨询`
        return
      }
      this.database.customGlycemic.insert({
        id: normalizeGlycemicName(found.name),
        name: found.name,
        category: found.category,
        gi: found.gi,
        note: found.note,
        source: found.source,
        createdAt: this.now(),
      })
      this.glycemicLookupHint = `已补充「${found.name}」：GI ${GlycemicIndex.formatGi(found.gi)}，已写入本地`
      this.restoreCustomExtras()
      this.showMessage(`已写入本地 GI 表：${found.name}`, 'SUCCESS')
    } catch (err) {
      if (isCancel(err) || this.disposedFlag || this.glycemicLookupJob !== ctrl) return
      this.glycemicLookupHint = `查证失败：${errorMessage(err) === '未知错误' ? '网络错误' : errorMessage(err)}`
    } finally {
      if (this.glycemicLookupJob === ctrl) {
        this.glycemicLookupJob = null
        this.glycemicLookupLoading = false
        this.emit()
      }
    }
  },

  markWeekReportSeen(this: AppModel) {
    if (!this.weekReportIsFresh) return
    this.weekReportIsFresh = false
    try {
      this.settings.setLastWeekReportShownAt(this.now())
    } catch {
      // 仅影响角标是否再次提示，不打断用户。
    }
    this.emit()
  },
}

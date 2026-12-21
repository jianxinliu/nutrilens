/* [INPUT]: 依赖 ./AppModel 的 AppModel、./AppModelScanning 的 analyzeLabelText/reviewProductImpl/safeTrustOrigin、./Navigation 的 Screen/AiTopic、../ai 的 AiChatState/ProductRecord/IngredientParser、../data 的 ImagePaths、../engine 的 Analyzer、../logic 的 LabelSamples/TrustOrigin
 * [OUTPUT]: 导出 historyActions（openHistory/deleteHistory/clearHistory/seedSampleRecordsIfNeeded/markLegacySamples）与 HistoryActions 接口
 * [POS]: src/core/app 历史记录打开、删除、示例播入，混入 AppModel.prototype；对应 MainViewModel 的同名方法
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { analyzeLabelText, reviewProductImpl, safeTrustOrigin } from './AppModelScanning'
import { AiTopic, Screen } from './Navigation'
import { historyTagKey } from './AppModelSettings'
import { AiChatState } from '../ai/AiChatState'
import { decodeProductRecord, ProductRecord } from '../ai/ProductRecord'
import type { HistoryEntity } from '../data/Entities'
import { IngredientParser } from '../engine/IngredientParser'
import type { IngredientAnalysis } from '../engine/IngredientParser'
import type { AnalysisResult } from '../engine/Models'
import { LabelSamples } from '../logic/LabelSamples'
import { TrustOrigin, trustOriginBadgeText, trustOriginFromStoredSource } from '../logic/TrustOrigin'

export interface HistoryActions {
  openHistory(item: HistoryEntity): Promise<void>
  deleteHistory(item: HistoryEntity): Promise<void>
  clearHistory(): Promise<void>
  seedSampleRecordsIfNeeded(): Promise<void>
  markLegacySamples(): void
}

const SEED_MARKER_KEY = 'nutrilens_sample_records_seeded'
const SEED_OFFSETS = [35 * 60_000, 3 * 3600_000, 26 * 3600_000]

function readSeedMarker(): boolean {
  try {
    return typeof localStorage !== 'undefined' && localStorage.getItem(SEED_MARKER_KEY) === '1'
  } catch {
    return false
  }
}

function writeSeedMarker(): void {
  try {
    if (typeof localStorage !== 'undefined') localStorage.setItem(SEED_MARKER_KEY, '1')
  } catch {
    // 标记写失败时下次启动会因历史非空而跳过示例。
  }
}


export const historyActions: HistoryActions = {
  async openHistory(this: AppModel, item) {
    if (item.kind === 'product') {
      let record: ProductRecord | null = null
      try {
        record = decodeProductRecord(item.rawText)
      } catch {
        record = null
      }
      if (record === null) return
      let nutrition: AnalysisResult | null = null
      if (record.nutritionText.trim() !== '') {
        const a = analyzeLabelText(record.nutritionText)
        if (a.ok) nutrition = a
      }
      let ingredients: IngredientAnalysis | null = null
      if (record.ingredientsRaw.trim() !== '') {
        const a = IngredientParser.parse(record.ingredientsRaw)
        if (a.ok) ingredients = a
      }
      this.productInfo = record.product
      this.productNutrition = nutrition
      this.productIngredients = ingredients
      this.productImage = item.imagePath
      const stored = trustOriginFromStoredSource(item.source)
      this.productSourceLabel = stored !== null ? trustOriginBadgeText(stored) : ''
      this.currentProductRecord = record
      this.currentProductHistoryId = item.id
      this.productReviewError = null
      const saved = record.review?.trim() ?? ''
      if (saved !== '') {
        this.productReviewJob?.abort()
        this.productReviewJob = null
        this.productReviewLoading = false
        this.productReview = saved
        this.goTo(Screen.PRODUCT_RESULT, false, { error: null })
      } else {
        this.productReview = null
        this.goTo(Screen.PRODUCT_RESULT, false, { error: null })
        void reviewProductImpl(this)
      }
      return
    }
    if (item.kind === 'ingredients' || item.title.includes('配料')) {
      const analysis = IngredientParser.parse(item.rawText)
      this.ingredientResult = analysis
      this.ingredientImage = item.imagePath
      const origin = safeTrustOrigin(item.source, TrustOrigin.HISTORY)
      this.ingredientSource = origin === TrustOrigin.HISTORY ? null : trustOriginBadgeText(origin)
      this.ingredientOrigin = origin
      this.ingredientRawText = item.rawText
      this.ingredientProductName = item.title.startsWith('配料表') ? null : item.title
      this.ingredientTitle = this.ingredientProductName
      this.setChatState(AiTopic.INGREDIENTS, AiChatState())
      this.resetSessionAgentState(AiTopic.INGREDIENTS)
      this.computeMemoryAlerts(null, item.rawText, null)
      this.goTo(Screen.INGREDIENT_RESULT, false, { error: null })
      return
    }
    const analysis = analyzeLabelText(item.rawText)
    this.result = analysis
    this.resultImage = item.imagePath
    const origin = safeTrustOrigin(item.source, TrustOrigin.HISTORY)
    this.resultSource = null
    this.resultOrigin = origin
    this.currentRawText = item.rawText
    this.currentProductName = null
    this.resultTitle = item.title.trim() !== '' ? item.title : null
    this.setChatState(AiTopic.NUTRITION, AiChatState())
    this.resetSessionAgentState(AiTopic.NUTRITION)
    this.computeMemoryAlerts(analysis, null, null)
    this.goTo(Screen.RESULT, false, { error: null })
  },

  async deleteHistory(this: AppModel, item) {
    const deleted = await this.writeOrNotify('这条记录没删掉，请再试一次', () => {
      this.database.history.deleteById(item.id)
      const tagKey = historyTagKey(item)
      if (this.historyTags[tagKey] !== undefined) {
        const nextTags = { ...this.historyTags }
        delete nextTags[tagKey]
        try {
          this.settings.setHistoryTags(nextTags)
          this.historyTags = nextTags
        } catch {
          // 清理标记失败不影响删记录
        }
      }
      this.refreshDerived()
      this.emit()
    })
    if (deleted && item.imagePath !== null) {
      try {
        await this.database.images.delete(item.imagePath)
      } catch {
        // 记录已删掉，图片清理失败不提示。
      }
    }
  },

  async clearHistory(this: AppModel) {
    const cleared = await this.writeOrNotify('记录没清空，请再试一次', () => {
      this.database.history.clearAll()
      if (Object.keys(this.historyTags).length > 0) {
        try {
          this.settings.setHistoryTags({})
          this.historyTags = {}
        } catch {
          // 同上
        }
      }
      this.refreshDerived()
      this.emit()
    })
    if (cleared) {
      try {
        await this.database.images.clearHistoryImages()
      } catch {
        // 同上。
      }
    }
  },

  async seedSampleRecordsIfNeeded(this: AppModel) {
    if (readSeedMarker()) return
    try {
      if (this.database.history.all().length > 0) {
        writeSeedMarker()
        return
      }
      const now = this.now()
      const samples = LabelSamples.all
      for (let i = 0; i < samples.length; i += 1) {
        const sample = samples[i]
        let imagePath: string | null = null
        try {
          const blob = await this.aiDeps.loadSampleImage(sample.asset)
          if (blob !== null) imagePath = await this.database.images.saveForHistory(blob)
        } catch {
          imagePath = null
        }
        const offset = SEED_OFFSETS[i] ?? (i + 1) * 3600_000
        this.database.history.insert({
          createdAt: now - offset,
          title: sample.title,
          rawText: sample.text,
          verdictLevel: sample.verdictLevel,
          verdictTitle: sample.verdictTitle,
          verdictSummary: sample.verdictSummary,
          energyKJ: sample.energyKJ,
          sodiumMg: sample.sodiumMg,
          sugarG: sample.sugarG,
          imagePath,
          kind: sample.ingredient ? 'ingredients' : 'nutrition',
          subtitle: sample.subtitle,
          isSample: true,
        })
      }
      writeSeedMarker()
      this.refreshDerived()
      this.emit()
    } catch {
      // 示例数据写入失败不阻断启动。
    }
  },

  markLegacySamples(this: AppModel) {
    try {
      const all = this.database.history.all()
      if (!all.some((it) => !it.isSample)) return
      for (const sample of LabelSamples.all) {
        this.database.history.markSample(sample.title, sample.text)
      }
      this.refreshDerived()
      this.emit()
    } catch {
      // 旧示例标记失败不影响使用。
    }
  },
}

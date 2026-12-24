/* [INPUT]: 依赖 ./AppModel 的 AppModel/localDayBounds/errorMessage、./AppModelConstants 的 AI_REQUIRED_HINT、./AiImagePayload 的 encodeImageForAi（发送前缩放编码）、./Navigation 的 RecognitionSource/Screen/TrustOrigin 等、../ai 的 LabelVision/ProductInfo/ProductRecord/ProductReview/OpenFoodFacts/AiPurpose、../engine 的 Analyzer/LabelParser/IngredientParser/Models、../data 的 dataUrlToBlob/ImagePaths/ScanImageStore 与实体、../logic 的 TrustOrigin/LabelSamples
 * [OUTPUT]: 导出 scanningActions（标签/条码/单图识别、历史打开/删除/清空、产品解读、示例种入/旧示例标记）与 ScanningActions 接口、historyTitleOf 辅助
 * [POS]: src/core/app 的扫描识别与历史动作，混入 AppModel.prototype；对应 Android MainViewModel 的 process/lookupBarcode/reviewProduct/openHistory/persist
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { errorMessage, isCancel } from './AppModel'
import { AI_REQUIRED_HINT } from './AppModelConstants'
import { encodeImageForAi } from './AiImagePayload'
import { AiTopic, Screen } from './Navigation'
import { AiChatState } from '../ai/AiChatState'
import { AiPurpose } from '../ai/AiModels'
import type { AiImageInput } from '../ai/AiClient'
import { LabelVision, visionLabelIngredientText, visionLabelNutritionText, visionLabelRemark } from '../ai/LabelVision'
import type { VisionLabel } from '../ai/LabelVision'
import { ProductInfo as makeProductInfo } from '../ai/ProductInfo'
import { decodeProductRecord, encodeProductRecord, ProductRecord } from '../ai/ProductRecord'
import { ProductReview } from '../ai/ProductReview'
import { RecognizePolicy } from '../ai/RecognizePolicy'
import type { HistoryEntity } from '../data/Entities'
import { dataUrlToBlob } from '../data/ScanImageStore'
import { ImagePaths } from '../data/ImagePaths'
import { Analyzer } from '../engine/Analyzer'
import { IngredientParser } from '../engine/IngredientParser'
import type { IngredientAnalysis } from '../engine/IngredientParser'
import { hasSevereIssue } from '../engine/Models'
import type { AnalysisResult } from '../engine/Models'
import { LabelParser } from '../engine/LabelParser'
import { FineRecognition } from '../logic/FineRecognition'
import { LabelSamples } from '../logic/LabelSamples'
import { TrustOrigin, trustOriginBadgeText, trustOriginFromStoredSource, trustOriginToStoredSource } from '../logic/TrustOrigin'

export interface ScanningActions {
  processLabelImages(dataUrls: string[], fine?: boolean): Promise<void>
  processLabelImage(dataUrl: string): Promise<void>
  processNutritionImage(dataUrl: string): Promise<void>
  processIngredientImage(dataUrl: string): Promise<void>
  processIngredientText(text: string): Promise<void>
  processText(text: string): Promise<void>
  lookupBarcode(rawCode: string): Promise<void>
  reviewProduct(): Promise<void>
}

function messageOf(err: unknown, fallback: string): string {
  if (err instanceof Error && err.message.trim() !== '') return err.message
  return fallback
}

function labelErrorText(err: unknown): string {
  return err instanceof Error && err.message.trim() !== '' ? err.message.trim().slice(0, 140) : ''
}

export async function dataUrlToAiInput(
  dataUrl: string,
  maxSide?: number,
  quality?: number,
): Promise<AiImageInput> {
  const blob = dataUrlToBlob(dataUrl)
  if (blob === null) throw new Error('图片读取失败，请重新选择或拍摄')
  const mimeType = blob.type.startsWith('image/') ? blob.type : (/^data:([^;,]+)/i.exec(dataUrl)?.[1] ?? 'image/jpeg')
  const typed = blob.type === mimeType ? blob : new Blob([blob], { type: mimeType })
  const input = await encodeImageForAi(typed, maxSide, quality)
  if (input === null) throw new Error('图片为空，请重新选择或拍摄')
  return input
}

async function blobsToImageInputs(blobs: Blob[]): Promise<AiImageInput[]> {
  const enc = RecognizePolicy.imageEncodingForCount(blobs.length)
  const out: AiImageInput[] = []
  for (const blob of blobs) {
    const input = await encodeImageForAi(blob, enc.maxSide, enc.quality)
    if (input === null) continue
    out.push(input)
  }
  if (out.length === 0) throw new Error('图片为空，请重新选择或拍摄')
  return out
}

/** 精细模式：原图 + 每张长边按 FineRecognition 规划切两块重叠图（最多 6 张）；环境不支持时退回原图。 */
async function fineInputs(blobs: Blob[]): Promise<Blob[]> {
  try {
    const createBitmap = (
      globalThis as {
        createImageBitmap?: (b: Blob, opts?: { imageOrientation?: 'from-image' | 'none' }) => Promise<ImageBitmap>
      }
    ).createImageBitmap
    const hasCanvas = typeof OffscreenCanvas !== 'undefined'
    if (typeof createBitmap !== 'function' || !hasCanvas) return blobs
    const out: Blob[] = [...blobs]
    for (const blob of blobs) {
      if (out.length >= 6) break
      const bitmap = await createBitmap(blob, { imageOrientation: 'from-image' })
      try {
        const crops = FineRecognition.plan(bitmap.width, bitmap.height)
        for (const c of crops) {
          if (out.length >= 6) break
          const sw = Math.max(1, Math.round((c.right - c.left) * bitmap.width))
          const sh = Math.max(1, Math.round((c.bottom - c.top) * bitmap.height))
          const sx = Math.round(c.left * bitmap.width)
          const sy = Math.round(c.top * bitmap.height)
          const canvas = new OffscreenCanvas(sw, sh)
          const ctx = canvas.getContext('2d')
          if (ctx === null) continue
          ctx.drawImage(bitmap, sx, sy, sw, sh, 0, 0, sw, sh)
          const part = await canvas.convertToBlob({ type: 'image/jpeg', quality: 0.9 })
          if (part.size > 0) out.push(part)
        }
      } finally {
        if (typeof bitmap.close === 'function') bitmap.close()
      }
    }
    return out.slice(0, 6)
  } catch {
    return blobs
  }
}

/** 让 AI 识别标签图片（文字/配料由模型转录）；失败返回 null 并记录 aiLastError，主动取消原样向上抛。 */
async function aiRecognize(app: AppModel, images: Blob[], purpose: string, recheckIssues: string[] = []): Promise<VisionLabel | null> {
  const cfg = app.readAiSettings()
  if (!cfg.canRecognize) return null
  const recheck = recheckIssues.length > 0
  const setStatus = (statusText: string) => {
    if (!app.ui.processing) return
    app.ui = { ...app.ui, statusText }
    app.emit()
  }
  setStatus(recheck ? '数值对不上，AI 正在复核…' : 'AI 正在读取标签…')
  const t0 = app.now()
  try {
    const inputs = await blobsToImageInputs(images)
    const res = await app.aiDeps.recognize(
      cfg,
      inputs,
      LabelVision.SYSTEM_PROMPT,
      recheck ? LabelVision.recheckText(recheckIssues) : LabelVision.USER_TEXT,
      recheck ? LabelVision.RECHECK_TIMEOUT_MS : LabelVision.TIMEOUT_MS,
      purpose,
      recheck ? (cfg.isDeepSeek ? 'low' : 'off') : 'off',
      { signal: app.processingJob?.signal, onStatus: setStatus },
    )
    app.aiLastMs = app.now() - t0
    const label = LabelVision.parse(res)
    if (label === null) app.aiLastError = '输出无法解析'
    return label
  } catch (err) {
    if (isCancel(err)) throw err
    app.aiLastMs = app.now() - t0
    app.aiLastError = labelErrorText(err) || '输出无法解析'
    return null
  }
}

export function analyzeLabelText(text: string): AnalysisResult {
  return Analyzer.analyze(LabelParser.parse(text))
}

function persistProduct(
  app: AppModel,
  record: ProductRecord,
  nutrition: AnalysisResult | null,
  ingredients: IngredientAnalysis | null,
  imagePath: string | null,
  origin: TrustOrigin | null = null,
): number {
  const per100 = nutrition?.per100 ?? {}
  const title = record.product.name.trim() !== '' ? record.product.name.trim().slice(0, 30) : '食品标签'
  const parts: string[] = []
  if (nutrition !== null) parts.push(`营养 ${nutrition.nutrientRows.length} 项`)
  if (ingredients !== null) parts.push(`配料 ${ingredients.items.length} 项 · 添加剂 ${ingredients.additives.length} 种`)
  if (record.product.standardCode.trim() !== '') parts.push(`标准 ${record.product.standardCode.trim()}`)
  return app.database.history.insert({
    createdAt: app.now(),
    title,
    rawText: encodeProductRecord(record),
    verdictLevel: nutrition?.verdict.level ?? ingredients?.verdictLevel ?? 'info',
    verdictTitle: nutrition?.verdict.title ?? ingredients?.verdictTitle ?? '食品标签',
    verdictSummary: nutrition?.verdict.summary ?? ingredients?.verdictSummary ?? '',
    energyKJ: Math.trunc(per100['energy'] ?? 0),
    sodiumMg: Math.trunc(per100['sodium'] ?? 0),
    sugarG: per100['sugar'] ?? 0,
    imagePath,
    kind: 'product',
    subtitle: parts.join(' · '),
    source: trustOriginToStoredSource(origin),
  })
}

function persistNutritionHistory(
  app: AppModel,
  analysis: AnalysisResult,
  rawText: string,
  imagePath: string | null,
  productName: string | null,
  origin: TrustOrigin | null,
): number {
  let firstLine: string | null = productName !== null && productName.trim() !== '' ? productName.trim().slice(0, 30) : null
  if (firstLine === null) {
    const line = rawText.split(/\r?\n/).find((l) => l.trim() !== '')
    firstLine = line !== undefined ? line.trim().slice(0, 24) : '食品标签'
  }
  const per100 = analysis.per100
  return app.database.history.insert({
    createdAt: app.now(),
    title: firstLine,
    rawText,
    verdictLevel: analysis.verdict.level,
    verdictTitle: analysis.verdict.title,
    verdictSummary: analysis.verdict.summary,
    energyKJ: Math.trunc(per100['energy'] ?? 0),
    sodiumMg: Math.trunc(per100['sodium'] ?? 0),
    sugarG: per100['sugar'] ?? 0,
    imagePath,
    source: trustOriginToStoredSource(origin),
  })
}

function persistIngredientsHistory(
  app: AppModel,
  a: IngredientAnalysis,
  rawText: string,
  imagePath: string | null,
  productName: string | null,
  origin: TrustOrigin | null,
): number {
  const ins = a.insights
  let fallback = ins.mainIngredients
    .slice(0, 3)
    .map((it) => it.replace(/[（(].*?[）)]/g, ''))
    .join('、')
  if (fallback.trim() === '') fallback = a.items[0]?.text ?? '配料表'
  fallback = fallback.slice(0, 24)
  const title = productName !== null && productName.trim() !== '' ? productName.trim().slice(0, 30) : `配料表 · ${fallback}`
  return app.database.history.insert({
    createdAt: app.now(),
    title,
    rawText,
    verdictLevel: ins.level,
    verdictTitle: ins.title,
    verdictSummary: ins.summary,
    energyKJ: 0,
    sodiumMg: 0,
    sugarG: 0,
    imagePath,
    kind: 'ingredients',
    subtitle: `配料 ${a.items.length} 项 · 添加剂 ${a.additives.length} 种`,
    source: trustOriginToStoredSource(origin),
  })
}

export function safeTrustOrigin(source: string | null | undefined, fallback: TrustOrigin): TrustOrigin {
  return trustOriginFromStoredSource(source) ?? fallback
}

export async function reviewProductImpl(app: AppModel): Promise<void> {
  const record = app.currentProductRecord
  if (record === null) return
  const historyIdAtStart = app.currentProductHistoryId
  app.productReviewJob?.abort()
  const job = new AbortController()
  app.productReviewJob = job
  app.productReviewToken += 1
  const token = app.productReviewToken
  app.productReviewLoading = true
  app.productReviewError = null
  app.productReview = null
  app.emit()
  try {
    const cfg = app.readAiSettings()
    if (!cfg.isConfigured) {
      app.productReviewError = '请先在「我的 → AI 设置」配置模型'
      app.productReviewLoading = false
      app.emit()
      return
    }
    const text = await app.aiDeps.completeText(
      cfg,
      ProductReview.SYSTEM_PROMPT,
      ProductReview.userText(
        record.product,
        app.productNutrition,
        app.productIngredients,
        record.nutritionText,
        record.ingredientsRaw,
      ),
      ProductReview.MAX_TOKENS,
      ProductReview.TIMEOUT_MS,
      AiPurpose.REVIEW_PRODUCT,
      'off',
      { signal: job.signal },
    )
    const cur = app.currentProductRecord
    const sameProduct =
      cur === record ||
      (cur !== null &&
        cur.product.name === record.product.name &&
        cur.product.manufacturer === record.product.manufacturer &&
        cur.product.standardCode === record.product.standardCode &&
        cur.product.netContent === record.product.netContent &&
        cur.product.shelfLife === record.product.shelfLife &&
        cur.product.storage === record.product.storage &&
        cur.nutritionText === record.nutritionText &&
        cur.ingredientsRaw === record.ingredientsRaw)
    if (token !== app.productReviewToken || !sameProduct) return
    const trimmed = text.trim()
    const updated = ProductRecord({
      product: record.product,
      nutritionText: record.nutritionText,
      ingredientsRaw: record.ingredientsRaw,
      review: trimmed,
    })
    app.currentProductRecord = updated
    app.productReview = trimmed
    const id = historyIdAtStart ?? app.currentProductHistoryId
    if (id !== null && trimmed !== '') {
      await app.writeOrNotify('解读没存进历史记录', () => {
        app.database.history.updateRawText(id, encodeProductRecord(updated))
        app.refreshDerived()
      })
    }
    app.emit()
  } catch (err) {
    if (isCancel(err) || token !== app.productReviewToken) return
    app.productReviewError = messageOf(err, '解读失败，可重试')
    app.emit()
  } finally {
    if (token === app.productReviewToken) {
      app.productReviewLoading = false
      app.emit()
    }
  }
}

export const scanningActions: ScanningActions = {
  async processLabelImage(this: AppModel, dataUrl) {
    await this.processLabelImages([dataUrl], false)
  },

  async processLabelImages(this: AppModel, dataUrls, fine = false) {
    if (dataUrls.length === 0) return
    if (this.ui.processing) return
    const blobs = dataUrls.map(dataUrlToBlob).filter((b): b is Blob => b !== null)
    if (blobs.length === 0) {
      this.showMessage('图片读取失败，请重新拍摄', 'ERROR')
      return
    }
    this.ui = { ...this.ui, processing: true, statusText: '正在识别食品标签…', error: null }
    this.emit()
    const cfg = this.readAiSettings()
    if (!cfg.canRecognize) {
      this.ui = { ...this.ui, processing: false, error: AI_REQUIRED_HINT }
      this.emit()
      return
    }
    this.processingJob?.abort()
    const job = new AbortController()
    this.processingJob = job
    try {
      const inputs = fine ? await fineInputs(blobs) : blobs
      let vision = await aiRecognize(this, inputs, AiPurpose.RECOGNIZE_PRODUCT)
      if (vision === null) {
        throw new Error(
          `没能识别出标签。${this.aiLastError !== '' ? `（${this.aiLastError}）` : ''}请重拍或换一张更清晰的照片。`,
        )
      }
      let nutritionText = vision.hasNutrition ? visionLabelNutritionText(vision) : ''
      let nutrition: AnalysisResult | null =
        nutritionText.trim() !== '' ? (() => {
          const a = analyzeLabelText(nutritionText)
          return a.ok ? a : null
        })() : null
      if (nutrition !== null && hasSevereIssue(nutrition)) {
        const issues = nutrition.labelIssues.filter((it) => it.severe).map((it) => it.message)
        const v2 = await aiRecognize(this, inputs, AiPurpose.RECOGNIZE_PRODUCT, issues)
        const t2 = v2 !== null && v2.hasNutrition ? visionLabelNutritionText(v2) : ''
        const a2 = t2.trim() !== '' ? (() => {
          const a = analyzeLabelText(t2)
          return a.ok ? a : null
        })() : null
        if (
          v2 !== null &&
          a2 !== null &&
          a2.labelIssues.filter((it) => it.severe).length < nutrition.labelIssues.filter((it) => it.severe).length
        ) {
          vision = v2
          nutritionText = t2
          nutrition = a2
        }
      }
      const ingredientText = vision.hasIngredients ? vision.ingredientsRaw : ''
      let ingredients: IngredientAnalysis | null = null
      if (ingredientText.trim() !== '') {
        const parsed = IngredientParser.parse(ingredientText)
        if (parsed.ok) ingredients = parsed
      }
      if (nutrition === null && ingredients === null) {
        throw new Error('没有识别到营养成分表或配料表，请对准包装背面重拍。')
      }
      const info = makeProductInfo({
        name: vision.productName,
        manufacturer: vision.manufacturer,
        standardCode: vision.standardCode,
        netContent: vision.netContent,
        shelfLife: vision.shelfLife,
        storage: vision.storage,
      })
      const paths = await this.database.images.saveAllForHistory(blobs)
      const imagePath = ImagePaths.join(paths)
      const record = ProductRecord({ product: info, nutritionText, ingredientsRaw: ingredientText })
      this.productInfo = record.product
      this.productNutrition = nutrition
      this.productIngredients = ingredients
      this.productImage = imagePath
      this.productSourceLabel = trustOriginBadgeText(TrustOrigin.AI_VISION)
      this.currentProductRecord = record
      this.currentProductHistoryId = null
      this.productReview = null
      this.productReviewError = null
      this.currentProductHistoryId = persistProduct(this, record, nutrition, ingredients, imagePath, TrustOrigin.AI_VISION)
      this.refreshDerived()
      this.computeMemoryAlerts(nutrition, record.ingredientsRaw.trim() !== '' ? record.ingredientsRaw : null, record.product.name.trim() !== '' ? record.product.name : null)
      this.refreshDerived()
      if (job.signal.aborted) return
      this.goTo(Screen.PRODUCT_RESULT, false, { processing: false, error: null, debugText: null })
      void reviewProductImpl(this)
    } catch (err) {
      if (isCancel(err) || job.signal.aborted) {
        this.ui = { ...this.ui, processing: false }
        this.emit()
        return
      }
      this.ui = { ...this.ui, processing: false, error: messageOf(err, '识别失败，请重试') }
      this.emit()
    } finally {
      if (this.processingJob === job) this.processingJob = null
    }
  },

  async processNutritionImage(this: AppModel, dataUrl) {
    if (this.ui.processing) return
    this.ui = { ...this.ui, processing: true, statusText: '正在识别标签…', error: null }
    this.emit()
    const cfg = this.readAiSettings()
    if (!cfg.canRecognize) {
      this.ui = { ...this.ui, processing: false, error: AI_REQUIRED_HINT }
      this.emit()
      return
    }
    this.processingJob?.abort()
    const job = new AbortController()
    this.processingJob = job
    try {
      const blob = dataUrlToBlob(dataUrl)
      if (blob === null) throw new Error('图片读取失败，请重新拍摄')
      let vision = await aiRecognize(this, [blob], AiPurpose.RECOGNIZE_NUTRITION)
      if (job.signal.aborted) return
      let aiText = vision !== null && vision.hasNutrition ? visionLabelNutritionText(vision) : ''
      let aiAnalysis = aiText.trim() !== '' ? (() => {
        const a = analyzeLabelText(aiText)
        return a.ok ? a : null
      })() : null
      if (aiAnalysis !== null && hasSevereIssue(aiAnalysis)) {
        const firstMs = this.aiLastMs
        const issues = aiAnalysis.labelIssues.filter((it) => it.severe).map((it) => it.message)
        const v2 = await aiRecognize(this, [blob], AiPurpose.RECOGNIZE_NUTRITION, issues)
        const t2 = v2 !== null && v2.hasNutrition ? visionLabelNutritionText(v2) : ''
        const a2 = t2.trim() !== '' ? (() => {
          const a = analyzeLabelText(t2)
          return a.ok ? a : null
        })() : null
        if (
          v2 !== null &&
          a2 !== null &&
          aiAnalysis !== null &&
          a2.labelIssues.filter((it) => it.severe).length < aiAnalysis.labelIssues.filter((it) => it.severe).length
        ) {
          vision = v2
          aiText = t2
          aiAnalysis = a2
        }
        this.aiLastMs += firstMs
      }
      if (aiAnalysis === null || vision === null) {
        throw new Error(
          `没能读出营养成分表。${this.aiLastError !== '' ? `（${this.aiLastError}）` : ''}请重拍或换一张更清晰的照片。`,
        )
      }
      const analysis = aiAnalysis
      const source = {
        note: visionLabelRemark(vision),
        origin: TrustOrigin.AI_VISION as TrustOrigin,
      }
      const productName = vision.productName.trim() !== '' ? vision.productName : null
      if (job.signal.aborted) return
      const imagePath = await this.database.images.saveForHistory(blob)
      if (job.signal.aborted) {
        if (imagePath) await this.database.images.delete(imagePath).catch(() => undefined)
        return
      }
      this.result = analysis
      this.resultSource = source.note
      this.resultImage = imagePath
      this.resultOrigin = source.origin
      this.currentRawText = aiText
      this.currentProductName = productName
      this.resultTitle = productName
      this.setChatState(AiTopic.NUTRITION, AiChatState())
      this.resetSessionAgentState(AiTopic.NUTRITION)
      persistNutritionHistory(this, analysis, aiText, imagePath, productName, source.origin)
      this.refreshDerived()
      this.computeMemoryAlerts(analysis, null, null)
      this.goTo(Screen.RESULT, false, { processing: false, error: null, debugText: null })
    } catch (err) {
      if (isCancel(err) || job.signal.aborted) {
        this.ui = { ...this.ui, processing: false }
        this.emit()
        return
      }
      this.ui = { ...this.ui, processing: false, error: messageOf(err, '识别失败，请重试') }
      this.emit()
    } finally {
      if (this.processingJob === job) this.processingJob = null
    }
    void cfg
  },

  async processIngredientImage(this: AppModel, dataUrl) {
    if (this.ui.processing) return
    this.ui = { ...this.ui, processing: true, statusText: '正在识别配料表…', error: null }
    this.emit()
    const cfg = this.readAiSettings()
    if (!cfg.canRecognize) {
      this.ui = { ...this.ui, processing: false, error: AI_REQUIRED_HINT }
      this.emit()
      return
    }
    this.processingJob?.abort()
    const job = new AbortController()
    this.processingJob = job
    try {
      const blob = dataUrlToBlob(dataUrl)
      if (blob === null) throw new Error('图片读取失败，请重新拍摄')
      const vision = await aiRecognize(this, [blob], AiPurpose.RECOGNIZE_INGREDIENTS)
      if (job.signal.aborted) return
      const aiText = vision !== null && vision.hasIngredients ? visionLabelIngredientText(vision) : ''
      const parsed = aiText.trim() !== '' ? IngredientParser.parse(aiText) : null
      const analysis = parsed !== null && parsed.ok ? parsed : null
      if (analysis === null || vision === null) {
        throw new Error(
          `没能读出配料表。${this.aiLastError !== '' ? `（${this.aiLastError}）` : ''}请重拍或换一张更清晰的照片。`,
        )
      }
      const origin = TrustOrigin.AI_VISION
      const productName = vision.productName.trim() !== '' ? vision.productName : null
      const imagePath = await this.database.images.saveForHistory(blob)
      this.ingredientResult = analysis
      this.ingredientSource = visionLabelRemark(vision) || null
      this.ingredientOrigin = origin
      this.ingredientImage = imagePath
      this.ingredientRawText = aiText
      this.ingredientProductName = productName
      this.ingredientTitle = productName
      this.setChatState(AiTopic.INGREDIENTS, AiChatState())
      this.resetSessionAgentState(AiTopic.INGREDIENTS)
      persistIngredientsHistory(this, analysis, aiText, imagePath, productName, origin)
      this.refreshDerived()
      this.computeMemoryAlerts(null, aiText, null)
      if (job.signal.aborted) return
      this.goTo(Screen.INGREDIENT_RESULT, false, { processing: false, error: null, debugText: null })
    } catch (err) {
      if (isCancel(err) || job.signal.aborted) {
        this.ui = { ...this.ui, processing: false }
        this.emit()
        return
      }
      this.ui = { ...this.ui, processing: false, error: messageOf(err, '识别失败，请重试') }
      this.emit()
    } finally {
      if (this.processingJob === job) this.processingJob = null
    }
  },

  async processIngredientText(this: AppModel, text) {
    if (text.trim() === '') {
      this.ui = { ...this.ui, error: '请输入配料表文本' }
      this.emit()
      return
    }
    this.ui = { ...this.ui, processing: true, statusText: '正在分析配料表…', error: null }
    this.emit()
    const analysis = IngredientParser.parse(text)
    this.ingredientResult = analysis
    this.ingredientImage = null
    this.ingredientSource = TrustOrigin.MANUAL
    this.ingredientOrigin = TrustOrigin.MANUAL
    if (analysis.ok) {
      this.ingredientRawText = text
      this.ingredientProductName = null
      this.ingredientTitle = null
      this.setChatState(AiTopic.INGREDIENTS, AiChatState())
      this.resetSessionAgentState(AiTopic.INGREDIENTS)
      persistIngredientsHistory(this, analysis, text, null, null, TrustOrigin.MANUAL)
      this.refreshDerived()
      this.computeMemoryAlerts(null, text, null)
      this.goTo(Screen.INGREDIENT_RESULT, false, { processing: false, error: null })
    } else {
      this.ui = { ...this.ui, processing: false, error: '未能解析出配料表，请检查文本' }
      this.emit()
    }
  },

  async processText(this: AppModel, text) {
    if (text.trim() === '') {
      this.ui = { ...this.ui, error: '请输入营养成分文本' }
      this.emit()
      return
    }
    this.ui = { ...this.ui, processing: true, statusText: '正在分析…', error: null }
    this.emit()
    const analysis = analyzeLabelText(text)
    this.result = analysis
    this.resultImage = null
    this.resultSource = TrustOrigin.MANUAL
    this.resultOrigin = TrustOrigin.MANUAL
    this.currentRawText = text
    this.currentProductName = null
    this.resultTitle = null
    if (analysis.ok) {
      this.goTo(Screen.RESULT, false, { processing: false, error: null })
      this.setChatState(AiTopic.NUTRITION, AiChatState())
      this.resetSessionAgentState(AiTopic.NUTRITION)
      persistNutritionHistory(this, analysis, text, null, null, TrustOrigin.MANUAL)
      this.refreshDerived()
      this.computeMemoryAlerts(analysis, null, null)
    } else {
      this.ui = { ...this.ui, processing: false, error: '未能解析出营养信息，请检查文本' }
      this.emit()
    }
  },

  async lookupBarcode(this: AppModel, rawCode) {
    const code = rawCode.replace(/\D/g, '')
    if (code.length < 8 || code.length > 14) {
      this.showMessage('条码无效，请重试', 'ERROR')
      return
    }
    if (this.ui.processing) return
    if (this.barcodeLookupInFlight === code) return
    this.barcodeLookupInFlight = code
    this.ui = { ...this.ui, processing: true, statusText: `正在查询条码 ${code}…`, error: null }
    this.emit()
    try {
      const outcome = await this.aiDeps.lookupBarcode(code)
      if (outcome.kind === 'found') {
        const record = outcome.result.record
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
        const prodEmpty =
          record.product.name.trim() === '' &&
          record.product.manufacturer.trim() === '' &&
          record.product.standardCode.trim() === '' &&
          record.product.netContent.trim() === '' &&
          record.product.shelfLife.trim() === '' &&
          record.product.storage.trim() === ''
        if (nutrition === null && ingredients === null && prodEmpty) {
          this.barcodeLookupInFlight = null
          this.ui = {
            ...this.ui,
            processing: false,
            error: `条码 ${code} 在商品库里信息不完整，请改用拍照识别包装上的营养成分表。`,
          }
          this.emit()
          return
        }
        this.productInfo = record.product
        this.productNutrition = nutrition
        this.productIngredients = ingredients
        this.productImage = null
        this.productSourceLabel = `${outcome.result.sourceLabel} · ${code}`
        this.currentProductRecord = record
        this.currentProductHistoryId = null
        this.productReview = null
        this.productReviewError = null
        this.currentProductHistoryId = persistProduct(this, record, nutrition, ingredients, null, TrustOrigin.BARCODE)
        this.refreshDerived()
        this.computeMemoryAlerts(nutrition, record.ingredientsRaw.trim() !== '' ? record.ingredientsRaw : null, record.product.name.trim() !== '' ? record.product.name : null)
        this.barcodeLookupInFlight = null
        this.refreshDerived()
        this.goTo(Screen.PRODUCT_RESULT, false, { processing: false, error: null, debugText: null })
        void reviewProductImpl(this)
      } else if (outcome.kind === 'notFound') {
        this.barcodeLookupInFlight = null
        this.ui = {
          ...this.ui,
          processing: false,
          error: `条码 ${code} 在公开商品库中未找到。可切换回拍照，对准营养成分表识别。`,
        }
        this.emit()
      } else {
        this.barcodeLookupInFlight = null
        this.ui = { ...this.ui, processing: false, error: `条码查询失败：${outcome.message}。可切换回拍照识别。` }
        this.emit()
      }
    } catch (err) {
      this.barcodeLookupInFlight = null
      this.ui = { ...this.ui, processing: false, error: `条码查询失败：${errorMessage(err)}。可切换回拍照识别。` }
      this.emit()
    }
  },

  async reviewProduct(this: AppModel) {
    await reviewProductImpl(this)
  },
}

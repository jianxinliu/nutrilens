/* [INPUT]: 依赖 React、AppContext、ui/components、engine（BuyGuide/FoodStandards/NutritionLabelFocus/ProcessingLevel/AdditiveLibrary）、scan 展示组件与本地 resultHelpers */
/* [OUTPUT]: 导出零参数组件 ProductResultScreenView（商品结果页，含添加剂/执行标准底部速查弹层） */
/* [POS]: features/results 的商品结果页；数据取 app.productInfo/productNutrition/productIngredients/productReview 等 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import { useEffect, useMemo, useState } from 'react'
import {
  AppCard,
  AppTopBar,
  PrimaryButton,
  SecondaryButton,
  SectionHeader,
  SkeletonLines,
  StatusBadge,
  StatusTone,
  severityTone,
} from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { BuyGuideLibrary } from '../../core/engine/BuyGuide'
import { FoodHerbSafety } from '../../core/engine/FoodHerbSafety'
import { FoodStandardLibrary } from '../../core/engine/FoodStandards'
import type { FoodStandard } from '../../core/engine/FoodStandards'
import { NutritionLabelFocus } from '../../core/engine/NutritionLabelFocus'
import { ProcessingLevel } from '../../core/engine/ProcessingLevel'
import { AdditiveLibrary } from '../../core/engine/Additives'
import type { Additive } from '../../core/engine/Additives'
import { MemoryAlertCard, ModalDialog, ScanImagePreview, TrustBadge } from '../scan/ScanComponents'
import '../scan/scan.css'
import './results.css'
import type { ProductResultApp } from './resultTypes'
import {
  PRODUCT_DISCLAIMER,
  PRODUCT_REVIEW_FALLBACK,
  REVIEW_LOADING_TEXT,
  conclusionSlot,
  displayReview,
  processingBadge,
  trimNum,
} from './resultHelpers'

function macroInt(value: number | undefined): string {
  if (value == null || !Number.isFinite(value)) return '—'
  return String(Math.trunc(value))
}

function macroNum(value: number | undefined): string {
  if (value == null || !Number.isFinite(value)) return '—'
  return trimNum(value)
}

function MacroValue({
  label,
  value,
  unit,
  accent = false,
}: {
  label: string
  value: string
  unit: string
  accent?: boolean
}) {
  return (
    <div className={`nl-macro${accent ? ' nl-macro--accent' : ''}`}>
      <span className="nl-macro__label">{label}</span>
      <span className="nl-macro__value">
        <strong>{value}</strong>
        <span className="nl-macro__unit">{unit}</span>
      </span>
    </div>
  )
}

/** 商品结果页：原图 → 综合判断 → 关键信息 → 糖与饱和脂肪 → 加工程度 → 记忆提醒 → 选购卡 → 产品/营养/配料细节 → 底部动作。 */
export function ProductResultScreenView() {
  const app = useApp<ProductResultApp>()
  useAppState(app)

  const product = app.productInfo
  const nutrition = app.productNutrition
  const ingredients = app.productIngredients
  const aiConfigured = !app.scanNeedsAiSetup

  const [showDetails, setShowDetails] = useState(false)
  const [showGuide, setShowGuide] = useState(false)
  const [previewAdditive, setPreviewAdditive] = useState<Additive | null>(null)
  const [previewStandard, setPreviewStandard] = useState<FoodStandard | null>(null)

  useEffect(() => {
    setShowDetails(false)
    setShowGuide(false)
    setPreviewAdditive(null)
    setPreviewStandard(null)
  }, [product.name, product.standardCode])

  const standards = useMemo(
    () => FoodStandardLibrary.matchLabel(product.standardCode),
    [product.standardCode],
  )
  const buyGuide = useMemo(
    () => BuyGuideLibrary.match(product.name, product.standardCode),
    [product.name, product.standardCode],
  )
  const label2027 = useMemo(() => {
    if (!nutrition || !nutrition.ok) return null
    const per100 = nutrition.per100
    if (!per100 || Object.keys(per100).length === 0) return null
    return NutritionLabelFocus.assess(per100)
  }, [nutrition])
  const processing = useMemo(() => {
    if (!ingredients || !ingredients.ok || !ingredients.rawText.trim()) return null
    return ProcessingLevel.assess(
      ingredients.rawText,
      ingredients.additives.map((additive) => additive.name),
    )
  }, [ingredients])

  const reviewText = displayReview(app.productReview)
  const slot = conclusionSlot({
    review: app.productReview,
    reviewLoading: app.productReviewLoading,
    nutrition: nutrition
      ? { text: nutrition.verdict.title, level: nutrition.verdict.level }
      : null,
    ingredients: ingredients
      ? { text: ingredients.verdictTitle, level: ingredients.verdictLevel }
      : null,
  })
  const canRegenerate =
    !app.productReviewLoading && (reviewText.length === 0 || app.productReviewError != null)

  const handleAdditiveTap = (name: string) => {
    const needle = name.trim().toLowerCase()
    const matches = AdditiveLibrary.search(name)
    const found =
      matches.find(
        (item) =>
          item.name.trim().toLowerCase() === needle ||
          item.aliases.some((alias) => alias.trim().toLowerCase() === needle),
      ) ??
      matches[0] ??
      null
    if (found) setPreviewAdditive(found)
    else app.openAdditiveLibrary(name)
  }

  const handleStandardTap = (code: string) => {
    const found = FoodStandardLibrary.byCode(code)
    if (found) setPreviewStandard(found)
    else app.openFoodStandards(code)
  }

  const macroPer100 = nutrition?.per100 ?? {}
  const hasLog = typeof app.logScannedProductAsMeal === 'function'
  const title = product.name.trim()
  const sourceLabel = app.productSourceLabel.trim()
  const extraWarnings = nutrition ? nutrition.warnings.slice(2, 6) : []
  const extraAdditives = ingredients ? ingredients.additives.slice(12) : []
  const hasProductMeta = Boolean(
    product.manufacturer.trim() ||
      product.standardCode.trim() ||
      product.netContent.trim() ||
      product.shelfLife.trim() ||
      product.storage.trim(),
  )
  const hasExtraDetails =
    hasProductMeta ||
    Boolean(nutrition?.verdict.summary) ||
    extraWarnings.length > 0 ||
    Boolean(ingredients?.verdictSummary) ||
    extraAdditives.length > 0 ||
    Boolean(ingredients?.rawText.trim())

  return (
    <div className="nl-result">
      <AppTopBar
        title={title ? title.slice(0, 24) : '识别结果'}
        subtitle={sourceLabel || undefined}
        onBack={() => {
          app.back()
        }}
      />
      <div className="nl-result__body">
        <AppCard
          elevated={false}
          accentGradientBorder
          containerColor="var(--editorial-surface)"
          className="nl-conclusion"
        >
          <SectionHeader title="值不值得买" />

          {!slot.aiLeads && slot.chips.length > 0 && (
            <div className="nl-conclusion__chips">
              {slot.chips.map((chip) => (
                <StatusBadge key={chip.text} text={chip.text} tone={chip.tone} />
              ))}
            </div>
          )}

          {app.productReviewLoading ? (
            <div role="status">
              <div className="nl-conclusion__loading">
                <span className="nl-thinking-orb" aria-hidden="true" />
                <span>{REVIEW_LOADING_TEXT}</span>
              </div>
              <SkeletonLines lines={2} />
            </div>
          ) : reviewText.length > 0 ? (
            <p className="nl-conclusion__review">{reviewText}</p>
          ) : app.productReviewError != null ? (
            <p className="nl-conclusion__error">{app.productReviewError}</p>
          ) : (
            <p className="nl-conclusion__fallback">{PRODUCT_REVIEW_FALLBACK}</p>
          )}

          {slot.aiLeads && slot.chips.length > 0 && (
            <div className="nl-conclusion__chips">
              {slot.chips.map((chip) => (
                <StatusBadge key={chip.text} text={chip.text} tone={chip.tone} />
              ))}
            </div>
          )}

          {canRegenerate && (
            <button
              type="button"
              className="nl-text-button"
              onClick={() => void app.reviewProduct()}
            >
              {app.productReviewError != null ? '重试' : '生成解读'}
            </button>
          )}

          <p className="nl-conclusion__disclaimer">{PRODUCT_DISCLAIMER}</p>
        </AppCard>

        {app.memoryAlerts.length > 0 && <MemoryAlertCard alerts={app.memoryAlerts} />}

        {(nutrition != null || ingredients != null) && (
          <AppCard border={false} elevated={false} className="nl-section-card">
            <SectionHeader
              title="营养与配料速览"
              trailing={
                processing ? (
                  <StatusBadge
                    text={processingBadge(processing).text}
                    tone={processingBadge(processing).tone}
                  />
                ) : undefined
              }
            />
            <div className="nl-stack">
              {nutrition != null && (
                <>
                  <div className="nl-macro-grid">
                    <MacroValue
                      label="能量/100g"
                      value={macroInt(macroPer100.energy)}
                      unit="kJ"
                    />
                    <MacroValue
                      label="蛋白质/100g"
                      value={macroNum(macroPer100.protein)}
                      unit="g"
                      accent
                    />
                    <MacroValue
                      label="钠/100g"
                      value={macroInt(macroPer100.sodium)}
                      unit="mg"
                    />
                    <MacroValue
                      label={macroPer100.sugar != null ? '糖/100g' : '脂肪/100g'}
                      value={macroNum(macroPer100.sugar ?? macroPer100.fat)}
                      unit="g"
                    />
                  </div>
                  {nutrition.warnings.slice(0, 2).map((warning) => (
                    <p key={warning.key} className="nl-fact-line">
                      · {warning.name}：{warning.msg}
                    </p>
                  ))}
                  {(() => {
                    const sodiumHint = FoodHerbSafety.condimentSodiumHint(product.name, macroPer100.sodium)
                    if (!sodiumHint) return null
                    return (
                      <div className="nl-condiment-sodium" role="note">
                        <p className="nl-fact-line nl-fact-line--strong">{sodiumHint.headline}</p>
                        <p className="nl-fact-line">{sodiumHint.tip}</p>
                      </div>
                    )
                  })()}
                </>
              )}

              {label2027 && (label2027.sugarLevel || label2027.saturatedFatLevel || label2027.missing.length > 0) && (
                <div className="nl-sub-block">
                  {(label2027.sugarPer100 != null && label2027.sugarLevel) ||
                  (label2027.saturatedFatPer100 != null && label2027.saturatedFatLevel) ? (
                    <p className="nl-fact-line nl-fact-line--strong">
                      {[
                        label2027.sugarPer100 != null && label2027.sugarLevel
                          ? `糖 ${trimNum(label2027.sugarPer100)}g（${label2027.sugarLevel}）`
                          : null,
                        label2027.saturatedFatPer100 != null && label2027.saturatedFatLevel
                          ? `饱和脂肪 ${trimNum(label2027.saturatedFatPer100)}g（${label2027.saturatedFatLevel}）`
                          : null,
                      ]
                        .filter((v): v is string => v !== null)
                        .join(' · ')}
                    </p>
                  ) : null}
                  {label2027.missing.length > 0 && (
                    <p className="nl-muted">未标注：{label2027.missing.join('、')}</p>
                  )}
                </div>
              )}

              {processing && (
                <div className="nl-sub-block">
                  <p className="nl-fact-line">
                    {processing.markers.length > 0
                      ? `加工特征：${processing.markers.slice(0, 3).join('、')} · ${processing.detail}`
                      : processing.detail}
                  </p>
                </div>
              )}

              {ingredients != null && (
                <div className="nl-sub-block">
                  <p className="nl-fact-line nl-fact-line--strong">
                    配料 {ingredients.items.length} 项 · 添加剂 {ingredients.additives.length} 种
                  </p>
                  {ingredients.additives.length > 0 && (
                    <>
                      <div className="nl-additive-chips">
                        {ingredients.additives.slice(0, 12).map((additive) => (
                          <button
                            key={additive.id}
                            type="button"
                            className="nl-additive-chip"
                            onClick={() => handleAdditiveTap(additive.name)}
                          >
                            {additive.name}
                          </button>
                        ))}
                      </div>
                      <p className="nl-muted">点添加剂名称可查看百科</p>
                    </>
                  )}
                  {Object.keys(ingredients.insights.allergens).length > 0 && (
                    <p className="nl-fact-line">
                      含致敏物质：{Object.keys(ingredients.insights.allergens).join('、')}
                    </p>
                  )}
                </div>
              )}
            </div>
          </AppCard>
        )}

        {app.productImage && (
          <AppCard border={false} elevated={false} className="nl-product-image nl-product-image--compact">
            <ScanImagePreview path={app.productImage} />
          </AppCard>
        )}

        {buyGuide && (
          <AppCard border={false} elevated={false} className="nl-section-card">
            <button
              type="button"
              className="nl-fold-head nl-pressable"
              aria-expanded={showGuide}
              onClick={() => setShowGuide((v) => !v)}
            >
              <span className="nl-fold-head__title">{buyGuide.title}怎么选（选购参考）</span>
              <AppIcon name={showGuide ? 'chevron-down' : 'chevron-right'} size={16} />
            </button>
            {showGuide && (
              <div className="nl-guide-lines nl-stack">
                {buyGuide.purpose && (
                  <p className="nl-guide-line">
                    <span className="nl-guide-line__label">目的</span>
                    {buyGuide.purpose}
                  </p>
                )}
                {buyGuide.health && (
                  <p className="nl-guide-line">
                    <span className="nl-guide-line__label">健康</span>
                    {buyGuide.health}
                  </p>
                )}
                {buyGuide.effect && (
                  <p className="nl-guide-line">
                    <span className="nl-guide-line__label">效果</span>
                    {buyGuide.effect}
                  </p>
                )}
                {buyGuide.economy && (
                  <p className="nl-guide-line">
                    <span className="nl-guide-line__label">经济</span>
                    {buyGuide.economy}
                  </p>
                )}
                <p className="nl-muted">按品类给的通用选购要点，不评价具体品牌。</p>
              </div>
            )}
          </AppCard>
        )}

        {hasExtraDetails && (
          <>
            <button
              type="button"
              className="nl-details-toggle"
              aria-expanded={showDetails}
              onClick={() => setShowDetails((value) => !value)}
            >
              {showDetails ? '收起产品与配料细节' : '查看产品参数、标准与配料原文'}
            </button>

            {showDetails && (
              <>
                {hasProductMeta && (
                  <AppCard border={false} elevated={false} className="nl-section-card">
                    <SectionHeader title="产品信息" />
                    <div className="nl-info-list">
                      {product.manufacturer.trim() && (
                        <div className="nl-info-row">
                          <span className="nl-info-row__label">生产厂家</span>
                          <p className="nl-info-row__value">{product.manufacturer}</p>
                        </div>
                      )}
                      {product.standardCode.trim() && (
                        <div className="nl-info-row">
                          <span className="nl-info-row__label">执行标准</span>
                          <div className="nl-info-row__value">
                            <div className="nl-standard-row">
                              <div className="nl-standard-row__body">
                                <div className="nl-standard-row__line">
                                  <span className="nl-standard-row__code">
                                    {product.standardCode}
                                  </span>
                                  {(() => {
                                    const codes =
                                      standards.length > 0
                                        ? standards.map((standard) => standard.code)
                                        : FoodStandardLibrary.extractCodes(
                                            product.standardCode,
                                          ).slice(0, 3)
                                    return codes.slice(0, 2).map((code) => (
                                      <button
                                        key={code}
                                        type="button"
                                        className="nl-inline-link"
                                        onClick={() => handleStandardTap(code)}
                                      >
                                        {FoodStandardLibrary.byCode(code)
                                          ? '查看 ›'
                                          : '补充 ›'}
                                      </button>
                                    ))
                                  })()}
                                </div>
                                {standards[0] && (
                                  <p className="nl-standard-row__title">
                                    {standards[0].title}（{standards[0].kind}）
                                  </p>
                                )}
                              </div>
                            </div>
                          </div>
                        </div>
                      )}
                      {product.netContent.trim() && (
                        <div className="nl-info-row">
                          <span className="nl-info-row__label">净含量</span>
                          <p className="nl-info-row__value">{product.netContent}</p>
                        </div>
                      )}
                      {product.shelfLife.trim() && (
                        <div className="nl-info-row">
                          <span className="nl-info-row__label">保质期</span>
                          <p className="nl-info-row__value">{product.shelfLife}</p>
                        </div>
                      )}
                      {product.storage.trim() && (
                        <div className="nl-info-row">
                          <span className="nl-info-row__label">贮存条件</span>
                          <p className="nl-info-row__value">{product.storage}</p>
                        </div>
                      )}
                    </div>
                  </AppCard>
                )}

                {nutrition != null && (nutrition.verdict.summary || extraWarnings.length > 0) && (
                  <AppCard border={false} elevated={false} className="nl-section-card">
                    <SectionHeader
                      title="营养解读补充"
                      trailing={
                        <StatusBadge
                          text={nutrition.verdict.title}
                          tone={severityTone(nutrition.verdict.level)}
                        />
                      }
                    />
                    <div className="nl-stack">
                      {nutrition.verdict.summary && (
                        <p className="nl-body-text nl-muted">{nutrition.verdict.summary}</p>
                      )}
                      {extraWarnings.map((warning) => (
                        <p key={warning.key} className="nl-fact-line">
                          · {warning.name}：{warning.msg}
                        </p>
                      ))}
                    </div>
                  </AppCard>
                )}

                {ingredients != null &&
                  (ingredients.verdictSummary || extraAdditives.length > 0 || ingredients.rawText.trim()) && (
                    <AppCard border={false} elevated={false} className="nl-section-card">
                      <SectionHeader
                        title="配料原文与补充"
                        trailing={
                          <StatusBadge
                            text={ingredients.verdictTitle}
                            tone={severityTone(ingredients.verdictLevel)}
                          />
                        }
                      />
                      <div className="nl-stack">
                        {ingredients.verdictSummary && (
                          <p className="nl-body-text nl-muted">{ingredients.verdictSummary}</p>
                        )}
                        {extraAdditives.length > 0 && (
                          <div className="nl-additive-chips">
                            {extraAdditives.map((additive) => (
                              <button
                                key={additive.id}
                                type="button"
                                className="nl-additive-chip"
                                onClick={() => handleAdditiveTap(additive.name)}
                              >
                                {additive.name}
                              </button>
                            ))}
                          </div>
                        )}
                        {ingredients.rawText.trim() && (
                          <p className="nl-body-text">{ingredients.rawText.trim()}</p>
                        )}
                      </div>
                    </AppCard>
                  )}
              </>
            )}
          </>
        )}

      </div>

      <ModalDialog
        open={previewAdditive != null}
        onClose={() => setPreviewAdditive(null)}
        label="添加剂速查"
        className="nl-sheet"
      >
        {previewAdditive && (
          <div className="nl-sheet__body">
            <div className="nl-sheet__head">
              <h2 className="nl-sheet__title">{previewAdditive.name}</h2>
              <StatusBadge text={previewAdditive.category} tone={StatusTone.INFO} />
            </div>
            {previewAdditive.function && (
              <p className="nl-sheet__line nl-sheet__line--muted">
                {previewAdditive.function}
              </p>
            )}
            {previewAdditive.safetyNote && (
              <p className="nl-sheet__line">{previewAdditive.safetyNote}</p>
            )}
            {previewAdditive.sensitiveGroups.length > 0 && (
              <p className="nl-sheet__line nl-sheet__line--warning">
                留意人群：{previewAdditive.sensitiveGroups.join('、')}
              </p>
            )}
            <div className="nl-sheet__actions">
              <SecondaryButton
                text="在添加剂百科中查看完整条目 ›"
                onClick={() => {
                  const name = previewAdditive.name
                  setPreviewAdditive(null)
                  app.openAdditiveLibrary(name)
                }}
              />
            </div>
          </div>
        )}
      </ModalDialog>

      <ModalDialog
        open={previewStandard != null}
        onClose={() => setPreviewStandard(null)}
        label="执行标准速查"
        className="nl-sheet"
      >
        {previewStandard && (
          <div className="nl-sheet__body">
            <div className="nl-sheet__head">
              <h2 className="nl-sheet__title">
                {previewStandard.code}
                {previewStandard.year ? `-${previewStandard.year}` : ''}
              </h2>
              <StatusBadge text={previewStandard.kind} tone={StatusTone.INFO} />
            </div>
            <p className="nl-sheet__line nl-sheet__line--muted">{previewStandard.title}</p>
            {previewStandard.scope && (
              <p className="nl-sheet__line">{previewStandard.scope}</p>
            )}
            {previewStandard.keyPoints.length > 0 && (
              <ul className="nl-sheet__points">
                {previewStandard.keyPoints.slice(0, 4).map((point) => (
                  <li key={point} className="nl-sheet__point">
                    · {point}
                  </li>
                ))}
              </ul>
            )}
            {previewStandard.howToPick && (
              <p className="nl-sheet__line nl-primary-text">
                选购参考：{previewStandard.howToPick}
              </p>
            )}
            <div className="nl-sheet__actions">
              <SecondaryButton
                text="在食品标准百科中查看详情 ›"
                onClick={() => {
                  const code = previewStandard.code
                  setPreviewStandard(null)
                  app.openFoodStandards(code)
                }}
              />
            </div>
          </div>
        )}
      </ModalDialog>

      {(hasLog || aiConfigured) && (
        <div className="nl-result__sticky-bar" aria-label="快捷操作">
          {hasLog && (
            <SecondaryButton
              text="记一餐"
              icon={<AppIcon name="utensils" size={16} />}
              onClick={() => void app.logScannedProductAsMeal()}
            />
          )}
          {aiConfigured && (
            <PrimaryButton
              text="问 AI 顾问"
              icon={<AppIcon name="chat" size={16} />}
              onClick={() => app.openProductConsult()}
            />
          )}
        </div>
      )}
    </div>
  )
}

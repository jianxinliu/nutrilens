/* [INPUT]: 依赖 React、AppContext、ui/components、scan 的 TrustNote/MemoryAlertCard/ScanImagePreview、engine 与本地 resultHelpers */
/* [OUTPUT]: 导出零参数组件 ResultScreenView（营养成分结果页） */
/* [POS]: features/results 的营养结果页；数据取 app.result / app.resultImage / app.resultSource / app.resultTitle */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import { useState } from 'react'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EmptyState,
  IconTile,
  PrimaryButton,
  SecondaryButton,
  SectionHeader,
  StatusBadge,
  StatusTone,
  severityTone,
} from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { Screen } from '../../core/app/Navigation'
import { FoodHerbSafety } from '../../core/engine/FoodHerbSafety'
import { MemoryAlertCard, ScanImagePreview, TrustBadge, TrustNote } from '../scan/ScanComponents'
import '../scan/scan.css'
import './results.css'
import type { ResultApp } from './resultTypes'
import {
  barWidth,
  bindingExtraText,
  pctText,
  toneContainer,
  toneKey,
  trimNum,
  verdictMark,
} from './resultHelpers'

/** 营养成分结果页：结论 → 重点关注 → 记忆提醒 → 原图 → AI 解读 → 供能比/风险/每日上限/营养表/建议。 */
export function ResultScreenView() {
  const app = useApp<ResultApp>()
  useAppState(app)
  const [showDetails, setShowDetails] = useState(false)

  const result = app.result
  const title = app.resultTitle ?? ''
  const aiConfigured = !app.scanNeedsAiSetup
  const productTitle = title.trim() ? title.trim().slice(0, 24) : '分析结果'

  const topbar = (
    <AppTopBar
      title={productTitle}
      onBack={() => {
        app.back()
      }}
    />
  )

  if (!result || !result.ok) {
    return (
      <div className="nl-result">
        {topbar}
        <div className="nl-result__empty">
          <EmptyState
            icon={<AppIcon name="search" size={28} />}
            title="未能识别到营养成分信息"
            subtitle={
              aiConfigured
                ? '请重拍，或从相册选一张更清晰的照片。'
                : 'AI 还没有配置好，无法看图识别。'
            }
            action={
              <div className="nl-empty-actions">
                <PrimaryButton
                  text="重新拍照"
                  icon={<AppIcon name="camera" size={18} />}
                  onClick={() => app.retakeScan()}
                />
                <SecondaryButton text="手动输入标签文字" onClick={() => app.openManual()} />
                {!aiConfigured && (
                  <SecondaryButton
                    text="去配置 AI"
                    icon={<AppIcon name="info" size={18} />}
                    onClick={() => app.navigate(Screen.AI_SETTINGS)}
                  />
                )}
              </div>
            }
          />
        </div>
      </div>
    )
  }

  const verdict = result.verdict
  const tone = severityTone(verdict.level)
  const warnings = result.warnings
  const ratios = result.ratioChecks
  const nutrients = result.nutrientRows

  const firstWarn = warnings[0]
  const focusRow = ['sugar', 'salt', 'fat']
    .map((key) => nutrients.find((row) => row.key === key))
    .find((row) => row != null)
  const firstRatio = ratios[0]
  const focusPoints = [
    firstWarn ? `${firstWarn.name}：${firstWarn.msg}` : '',
    focusRow ? `重点数据：${focusRow.name} ${trimNum(focusRow.per100)}${focusRow.unit}` : '',
    firstRatio ? `供能比：${firstRatio.label} ${Math.trunc(firstRatio.percent)}%` : '',
  ]
    .filter((line) => line.length > 0)
    .slice(0, 3)

  const dailyLimit = result.dailyLimit
  const binding = dailyLimit?.binding ?? null
  const hasClaim = nutrients.some((row) => row.claim != null)

  return (
    <div className="nl-result">
      {topbar}
      <div className="nl-result__body">
        <AppCard
          border={false}
          elevated={false}
          containerColor={toneContainer(tone)}
          className={`nl-verdict nl-tone-card nl-tone--${toneKey(tone)}`}
        >
          <span className="nl-verdict__mark" aria-hidden="true">
            {verdictMark(verdict.level)}
          </span>
          <div className="nl-verdict__body">
            <h1 className="nl-verdict__title">{verdict.title || productTitle}</h1>
            <p className="nl-verdict__summary">{verdict.summary}</p>
            {app.resultSource && (
              <div className="nl-verdict__trust">
                <TrustBadge origin={app.resultSource.origin} />
              </div>
            )}
            <p className="nl-verdict__basis">基准：{result.basisLabel}</p>
          </div>
        </AppCard>

        <AppCard border={false} elevated={false} className="nl-section-card">
          <SectionHeader title="重点关注" />
          {focusPoints.length > 0 ? (
            <ul className="nl-focus-list nl-stack">
              {focusPoints.map((line) => (
                <li key={line} className="nl-focus-item">
                  <span className="nl-dot nl-tone--info" aria-hidden="true" />
                  <span>{line}</span>
                </li>
              ))}
            </ul>
          ) : (
            <p className="nl-muted nl-stack">本次识别结果较稳定，继续查看详细数据即可。</p>
          )}
          {(() => {
            const sodiumHint = FoodHerbSafety.condimentSodiumHint(productTitle, result.per100['sodium'])
            if (!sodiumHint) return null
            return (
              <div className="nl-condiment-sodium" role="note">
                <p className="nl-fact-line nl-fact-line--strong">{sodiumHint.headline}</p>
                <p className="nl-fact-line">{sodiumHint.tip}</p>
              </div>
            )
          })()}
        </AppCard>

        {app.memoryAlerts.length > 0 && <MemoryAlertCard alerts={app.memoryAlerts} />}

        {app.resultImage && <ScanImagePreview path={app.resultImage} />}

        {app.resultSource && (
          <TrustNote origin={app.resultSource.origin} note={app.resultSource.note} />
        )}

        <AppCard border={false} elevated={false} containerColor="var(--brand-soft)" className="nl-tone-card nl-ai-card">
          <div className="nl-ai-card__head">
            <IconTile icon={<AppIcon name="chat" size={20} />} tint="var(--brand)" />
            <p className="nl-ai-card__title">AI 健康解读</p>
          </div>
          <p className="nl-muted">
            {aiConfigured
              ? '解读营养特点与食用建议（会发送营养数据、文字和照片）。'
              : '配置 AI 后可进一步解读。'}
          </p>
          {aiConfigured ? (
            <PrimaryButton
              text="生成 AI 解读"
              icon={<AppIcon name="chat" size={18} />}
              onClick={() => app.openNutritionConsult()}
            />
          ) : (
            <SecondaryButton
              text="去配置 Provider"
              onClick={() => app.navigate(Screen.AI_SETTINGS)}
            />
          )}
        </AppCard>

        {result.parseWarnings.length > 0 && (
          <AppCard border={false} elevated={false} className="nl-tone-card nl-tone--warning" containerColor="var(--warning-soft)">
            <SectionHeader title="解析提示" />
            <ul className="nl-warn-list nl-stack">
              {result.parseWarnings.map((line) => (
                <li key={line} className="nl-muted nl-warning-text">
                  · {line}
                </li>
              ))}
            </ul>
          </AppCard>
        )}

        {ratios.length > 0 && (
          <AppCard border={false} elevated={false} className="nl-section-card">
            <SectionHeader title="供能比分析" />
            <div className="nl-stack nl-stack--loose">
              {ratios.map((ratio) => (
                <div key={ratio.key} className="nl-energy">
                  <div className="nl-energy__head">
                    <span className="nl-energy__label">{ratio.label}</span>
                    <span className="nl-energy__pct">{pctText(ratio.percent)}</span>
                  </div>
                  <div className="nl-ratio-bar" aria-hidden="true">
                    <div className="nl-ratio-bar__fill" style={{ width: barWidth(ratio.percent) }} />
                  </div>
                  {ratio.msg && <p className="nl-energy__msg">{ratio.msg}</p>}
                </div>
              ))}
            </div>
          </AppCard>
        )}

        {warnings.length > 0 && (
          <AppCard border={false} elevated={false} className="nl-section-card">
            <SectionHeader title="风险提示" />
            <ul className="nl-warn-list nl-stack">
              {warnings.map((warning) => (
                <li key={warning.key} className="nl-warn-item">
                  <span className="nl-dot nl-warn-dot" aria-hidden="true" />
                  <span>{warning.msg}</span>
                </li>
              ))}
            </ul>
          </AppCard>
        )}

        <button
          type="button"
          className="nl-details-toggle"
          aria-expanded={showDetails}
          onClick={() => setShowDetails((value) => !value)}
        >
          {showDetails ? '收起营养数据' : `查看完整营养数据（${nutrients.length} 项）`}
        </button>

        {showDetails && (
          <>
            {dailyLimit && (binding != null || dailyLimit.items.length > 0) && (
              <AppCard border={false} elevated={false} className="nl-section-card">
                <SectionHeader title="每日建议上限" />
                {binding && (
                  <div className="nl-daily-binding nl-stack">
                    <p className="nl-daily-binding__title">主要限制 · {binding.name}</p>
                    <p className="nl-daily-binding__line">
                      以本商品为当天唯一来源，每天建议不超过约 {Math.trunc(binding.maxGrams)}g
                      {bindingExtraText(dailyLimit)}
                    </p>
                    {binding.advice && <p className="nl-muted">{binding.advice}</p>}
                  </div>
                )}
                {dailyLimit.items.length > 0 && (
                  <div className="nl-daily-list">
                    {dailyLimit.items.map((item, index) => (
                      <div key={item.key}>
                        {index > 0 && <AppDivider />}
                        <div className="nl-daily-row">
                          <span className="nl-daily-row__name">{item.name}</span>
                          <span className="nl-daily-row__value">≤ {Math.trunc(item.maxGrams)}g</span>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </AppCard>
            )}

            <AppCard border={false} elevated={false} className="nl-section-card">
              <SectionHeader title="营养成分（每100g）" />
              <div className="nl-nutri-table" role="table" aria-label="营养成分表">
                <div
                  className="nl-nutri-row nl-nutri-row--head"
                  role="row"
                  style={{
                    gridTemplateColumns: hasClaim
                      ? 'minmax(0, 1.4fr) minmax(0, 1fr) minmax(0, 0.8fr) minmax(0, 1.2fr)'
                      : 'minmax(0, 1.4fr) minmax(0, 1fr) minmax(0, 0.8fr)',
                  }}
                >
                  <span className="nl-nutri-row__name" role="columnheader">项目</span>
                  <span className="nl-nutri-row__num" role="columnheader">每100g</span>
                  <span className="nl-nutri-row__num" role="columnheader">NRV%</span>
                  {hasClaim && <span className="nl-nutri-row__claim" role="columnheader">声称</span>}
                </div>
                <AppDivider />
                {nutrients.map((row, index) => (
                  <div key={row.key}>
                    {index > 0 && <AppDivider />}
                    <div
                      className={`nl-nutri-row${index % 2 === 1 ? ' nl-nutri-row--striped' : ''}`}
                      role="row"
                      style={{
                        gridTemplateColumns: hasClaim
                          ? 'minmax(0, 1.4fr) minmax(0, 1fr) minmax(0, 0.8fr) minmax(0, 1.2fr)'
                          : 'minmax(0, 1.4fr) minmax(0, 1fr) minmax(0, 0.8fr)',
                      }}
                    >
                      <span className="nl-nutri-row__name" role="cell">
                        {row.name}
                      </span>
                      <span className="nl-nutri-row__num" role="cell">
                        {trimNum(row.per100)}
                        {row.unit}
                      </span>
                      <span className="nl-nutri-row__muted" role="cell">
                        {row.nrvPercent != null ? `${trimNum(row.nrvPercent)}%` : '-'}
                      </span>
                      {hasClaim && (
                        <span className="nl-nutri-row__claim" role="cell">
                          {row.claim && (
                            <StatusBadge
                              text={row.claim.label}
                              tone={severityTone(row.claim.severity)}
                            />
                          )}
                        </span>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </AppCard>

            <AppCard border={false} elevated={false} className="nl-section-card">
              <SectionHeader title="给您的建议" />
              {result.suggestions.length > 0 ? (
                <ul className="nl-suggestion-list nl-stack">
                  {result.suggestions.map((suggestion, index) => (
                    <li key={`${index}-${suggestion}`} className="nl-suggestion">
                      <span className="nl-suggestion__num" aria-hidden="true">
                        {index + 1}
                      </span>
                      <span className="nl-body-text">{suggestion}</span>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="nl-muted nl-stack">暂无额外建议，按包装上的食用说明适量食用即可。</p>
              )}
            </AppCard>
          </>
        )}
      </div>
    </div>
  )
}

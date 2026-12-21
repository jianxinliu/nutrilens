/* [INPUT]: 依赖 React、AppContext、ui/components、scan 的 TrustBadge/TrustNote/MemoryAlertCard/ScanImagePreview、本地 resultHelpers */
/* [OUTPUT]: 导出零参数组件 IngredientResultScreenView（配料表结果页） */
/* [POS]: features/results 的配料结果页；数据取 app.ingredientResult / ingredientImage / ingredientTitle / ingredientSource */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import {
  AppCard,
  AppTopBar,
  EmptyState,
  IconTile,
  PrimaryButton,
  SecondaryButton,
  SectionHeader,
  StatusBadge,
} from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { Screen } from '../../core/app/Navigation'
import type { Additive } from '../../core/engine/Additives'
import { MemoryAlertCard, ScanImagePreview, TrustBadge, TrustNote } from '../scan/ScanComponents'
import '../scan/scan.css'
import './results.css'
import type { IngredientResultApp } from './resultTypes'
import {
  SCIENCE_NOTE,
  flagLabel,
  levelTone,
  riskLabel,
  riskTone,
  toneContainer,
  toneKey,
} from './resultHelpers'

/** 添加剂摘要：点击打开配料百科中的对应条目（无参数快捷入口则用当前名称）。 */
function AdditiveBrief({
  additive,
  onOpen,
}: {
  additive: Additive
  onOpen: (name: string) => void
}) {
  const tone = riskTone(additive.risk)
  return (
    <button
      type="button"
      className={`nl-additive-brief nl-additive-brief--${toneKey(tone)}`}
      aria-label={`查看添加剂 ${additive.name}`}
      onClick={() => onOpen(additive.name)}
    >
      <span className="nl-additive-brief__head">
        <span className="nl-additive-brief__name">{additive.name}</span>
        <StatusBadge text={riskLabel(additive.risk)} tone={tone} />
      </span>
      <span className="nl-additive-brief__meta">
        {additive.category} · {additive.function}
      </span>
      {additive.commonFoods.length > 0 && (
        <span className="nl-additive-brief__meta">
          常见于：{additive.commonFoods.join('、')}
        </span>
      )}
      {additive.adi && (
        <span className="nl-additive-brief__meta">参考摄入：{additive.adi}</span>
      )}
      {additive.safetyNote && (
        <span className="nl-additive-brief__note">{additive.safetyNote}</span>
      )}
    </button>
  )
}

/** 配料表结果页：结论 → 记忆提醒 → 配料解读 → AI 配料解读 → 成分清单 → 添加剂 → 科学看待添加剂。 */
export function IngredientResultScreenView() {
  const app = useApp<IngredientResultApp>()
  useAppState(app)

  const analysis = app.ingredientResult
  const aiConfigured = !app.scanNeedsAiSetup
  const title = (app.ingredientTitle ?? '').trim()
  const topbar = (
    <AppTopBar
      title={title ? title.slice(0, 24) : '配料表分析'}
      subtitle="配料表分析"
      onBack={() => {
        app.back()
      }}
    />
  )

  if (!analysis || !analysis.ok) {
    return (
      <div className="nl-result">
        {topbar}
        <div className="nl-result__empty">
          <EmptyState
            icon={<AppIcon name="search" size={28} />}
            title="还没有配料表识别结果"
            subtitle={
              aiConfigured
                ? '请拍摄配料表，或从相册选择照片。'
                : 'AI 还没有配置好，无法看图识别。'
            }
            action={
              <div className="nl-empty-actions">
                <PrimaryButton
                  text="重新拍照"
                  icon={<AppIcon name="camera" size={18} />}
                  onClick={() => app.retakeScan()}
                />
                <SecondaryButton text="手动输入配料表" onClick={() => app.openManual()} />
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

  const insights = analysis.insights
  const origin = app.ingredientSource?.origin
  const tone = levelTone(insights.level)
  const allergenCats = Object.keys(insights.allergens)

  return (
    <div className="nl-result">
      {topbar}
      <div className="nl-result__body">
        {app.ingredientImage && <ScanImagePreview path={app.ingredientImage} />}

        {app.ingredientSource && (
          <TrustNote origin={app.ingredientSource.origin} note={app.ingredientSource.note} />
        )}

        <AppCard
          border={false}
          elevated={false}
          containerColor={toneContainer(tone)}
          className={`nl-tone-card nl-tone--${toneKey(tone)} nl-ingredient-verdict`}
        >
          <div className="nl-verdict__body">
            <h1 className="nl-verdict__title">{insights.title}</h1>
            {origin && (
              <div className="nl-verdict__trust">
                <TrustBadge origin={origin} />
              </div>
            )}
            <p className="nl-verdict__summary">{insights.summary}</p>
            {allergenCats.length > 0 && (
              <div className="nl-allergen-row">
                <span className="nl-allergen-row__label">致敏物质</span>
                <p className="nl-allergen-row__value">{allergenCats.join('、')}</p>
              </div>
            )}
          </div>
        </AppCard>

        {app.memoryAlerts.length > 0 && <MemoryAlertCard alerts={app.memoryAlerts} />}

        {insights.flags.length > 0 && (
          <AppCard border={false} elevated={false} className="nl-section-card">
            <SectionHeader title="配料解读" />
            <ul className="nl-flag-list nl-stack nl-stack--loose">
              {insights.flags.map((flag) => (
                <li key={`${flag.level}-${flag.title}`} className="nl-flag-item">
                  <div className="nl-flag-item__head">
                    <StatusBadge text={flagLabel(flag.level)} tone={levelTone(flag.level)} />
                    <p className="nl-flag-item__title">{flag.title}</p>
                  </div>
                  <p className="nl-flag-item__detail">{flag.detail}</p>
                  {flag.source && <p className="nl-flag-item__source">依据：{flag.source}</p>}
                </li>
              ))}
            </ul>
            <p className="nl-muted nl-stack nl-stack--loose">
              配料按加入量从多到少排列（GB 7718-2011），排位只说明相对多少，具体含量请看营养成分表。
            </p>
          </AppCard>
        )}

        <AppCard
          border={false}
          elevated={false}
          containerColor="var(--brand-soft)"
          className="nl-tone-card nl-ai-card"
        >
          <div className="nl-ai-card__head">
            <IconTile icon={<AppIcon name="chat" size={20} />} tint="var(--brand)" />
            <p className="nl-ai-card__title">AI 配料表解读</p>
          </div>
          <p className="nl-muted">
            {aiConfigured
              ? '结合国标与膳食指南，逐项解释主要配料和添加剂。会发送配料文字和标签照片。'
              : '配置 AI Provider 后，可由 AI 进一步解读配料表；本地判断不受影响。'}
          </p>
          {aiConfigured ? (
            <PrimaryButton
              text="生成 AI 解读"
              icon={<AppIcon name="chat" size={18} />}
              onClick={() => app.openIngredientAi()}
            />
          ) : (
            <SecondaryButton
              text="去配置 Provider"
              onClick={() => app.navigate(Screen.AI_SETTINGS)}
            />
          )}
        </AppCard>

        <AppCard border={false} elevated={false} className="nl-section-card">
          <SectionHeader title={`成分清单 · ${analysis.items.length} 项`} />
          {analysis.items.length === 0 ? (
            <p className="nl-muted nl-stack">未拆出具体成分。</p>
          ) : (
            <ul className="nl-ingredient-list">
              {analysis.items.map((item, index) => (
                <li key={`${index}-${item.text}`} className="nl-ingredient-row">
                  <span className="nl-ingredient-row__dot" aria-hidden="true" />
                  <div className="nl-ingredient-row__body">
                    <p className="nl-ingredient-row__text">{item.text}</p>
                    {item.additives.length > 0 && (
                      <p className="nl-ingredient-row__additives">
                        {item.additives.map((additive) => additive.name).join('、')}
                      </p>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </AppCard>

        <AppCard border={false} elevated={false} className="nl-section-card">
          <SectionHeader title={`识别到的食品添加剂 · ${analysis.additives.length} 种`} />
          {analysis.verdictSummary && (
            <p className="nl-muted nl-stack">{analysis.verdictSummary}</p>
          )}
          {analysis.additives.length === 0 ? (
            <p className="nl-muted nl-stack">未识别到本库收录的常见食品添加剂。</p>
          ) : (
            <div className="nl-additive-list">
              {analysis.additives.map((additive) => (
                <AdditiveBrief
                  key={additive.id}
                  additive={additive}
                  onOpen={(name) => app.openAdditiveLibrary(name)}
                />
              ))}
            </div>
          )}
          <SecondaryButton
            text="打开食品添加剂百科"
            className="nl-library-button"
            onClick={() => app.openAdditiveLibrary()}
          />
        </AppCard>

        <AppCard border={false} elevated={false} className="nl-section-card">
          <SectionHeader title="怎么科学看待添加剂" />
          <p className="nl-science-note nl-stack">{SCIENCE_NOTE}</p>
        </AppCard>
      </div>
    </div>
  )
}

/**
 * [INPUT]: 依赖 React 状态、AppContext 的 useApp/useAppState、局部 ReferenceApp、通用卡片/搜索栏/筛选组件与 referenceUtils 的添加剂查询函数
 * [OUTPUT]: 导出零参数页面组件 AdditiveLibraryScreenView，提供搜索、风险筛选、可展开详解与阅读提示
 * [POS]: features/reference 的添加剂百科页，对应 Android AdditiveLibraryScreen.kt；路由与外壳由 App 负责
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useMemo, useState } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppCard, AppDivider, AppTopBar, EditorialSearchBar, StatusBadge } from '../../ui/components/Components'
import type { AdditiveRisk } from '../../core/engine/Additives'
import type { ReferenceApp } from './ReferenceAppModel'
import { Chevron, FilterChips, RefInfoSheet, RefTopbarHelpButton, type FilterOption } from './ReferenceBits'
import {
  ADDITIVE_RISK_LABEL,
  ADDITIVE_RISK_ORDER,
  additiveRiskTone,
  filterAdditives,
  initialAdditiveId,
  toggleAdditiveRisk,
} from './referenceUtils'
import './reference.css'

const ALL_RISK = 'all'

const RISK_OPTIONS: FilterOption[] = [
  { key: ALL_RISK, label: '全部' },
  ...ADDITIVE_RISK_ORDER.map((risk) => ({ key: risk as string, label: ADDITIVE_RISK_LABEL[risk] })),
]

/** 常用食品添加剂查询百科：可按名称/别名/INS 编号/食品类别搜索。 */
export function AdditiveLibraryScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const [query, setQuery] = useState(() => app.additiveQuery ?? '')
  const [riskFilter, setRiskFilter] = useState<AdditiveRisk | null>(null)
  const [expandedId, setExpandedId] = useState<string | null>(() => initialAdditiveId(app.additiveQuery))
  const [guideOpen, setGuideOpen] = useState(false)

  const results = useMemo(() => filterAdditives(query, riskFilter), [query, riskFilter])

  function selectRisk(key: string): void {
    if (key === ALL_RISK) {
      setRiskFilter(null)
      return
    }
    const picked = ADDITIVE_RISK_ORDER.find((risk) => risk === key)
    if (picked) setRiskFilter((current) => toggleAdditiveRisk(current, picked))
  }

  return (
    <main className="ref-page">
      <AppTopBar
        title="添加剂百科"
        onBack={() => {
          app.back()
        }}
        actions={<RefTopbarHelpButton onClick={() => setGuideOpen(true)} label="添加剂阅读提示" />}
      />

      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder="搜名称、别名或 INS 编号"
        ariaLabel="搜索添加剂"
      />

      <FilterChips
        options={RISK_OPTIONS}
        selectedKey={riskFilter ?? ALL_RISK}
        onSelect={selectRisk}
        ariaLabel="按风险等级筛选"
        scrollable
      />

      <p className="ref-count" role="status" aria-live="polite">
        共 {results.length} 条
      </p>

      {results.map((additive) => {
        const open = expandedId === additive.id
        const detailId = `additive-detail-${additive.id}`
        return (
          <AppCard key={additive.id} className="ref-card" contentPadding="0">
            <button
              type="button"
              className="ref-toggle"
              aria-expanded={open}
              aria-controls={detailId}
              onClick={() => setExpandedId(open ? null : additive.id)}
            >
              <span className="ref-toggle__main">
                <span className="ref-title-line">
                  <span className="ref-row-title">{additive.name}</span>
                  <StatusBadge text={ADDITIVE_RISK_LABEL[additive.risk]} tone={additiveRiskTone(additive.risk)} />
                </span>
                <span className="ref-sub">
                  {additive.category} · {additive.function}
                </span>
                {additive.commonFoods.length > 0 && (
                  <span className="ref-sub">常见于：{additive.commonFoods.join('、')}</span>
                )}
              </span>
              <Chevron open={open} />
            </button>

            {open && (
              <div className="ref-detail" id={detailId} role="region" aria-label={`${additive.name}详情`}>
                <AppDivider />
                <dl className="ref-details">
                  <div className="ref-kv">
                    <dt>别名：</dt>
                    <dd>{additive.aliases.join('、') || '—'}</dd>
                  </div>
                  <div className="ref-kv">
                    <dt>编号：</dt>
                    <dd>{additive.ins || '—'}</dd>
                  </div>
                  <div className="ref-kv">
                    <dt>参考摄入量：</dt>
                    <dd>{additive.adi}</dd>
                  </div>
                  {additive.useNote.trim() !== '' && (
                    <div className="ref-kv">
                      <dt>使用说明：</dt>
                      <dd>{additive.useNote}</dd>
                    </div>
                  )}
                  {additive.safetyNote.trim() !== '' && (
                    <div className="ref-kv">
                      <dt>安全提示：</dt>
                      <dd>{additive.safetyNote}</dd>
                    </div>
                  )}
                  {additive.sensitiveGroups.length > 0 && (
                    <div className="ref-kv ref-kv--warn">
                      <dt>需要留意：</dt>
                      <dd>{additive.sensitiveGroups.join('、')}</dd>
                    </div>
                  )}
                </dl>
                <p className="ref-source">依据：{additive.sources.join('；')}</p>
              </div>
            )}
          </AppCard>
        )
      })}

      <RefInfoSheet open={guideOpen} title="阅读提示" onClose={() => setGuideOpen(false)}>
        <p className="ref-note__text">
          剂量决定风险，「允许使用」不等于可以无限吃。合法按标准使用的食品添加剂在日常饮食量下通常是安全的，但频繁叠加多种超加工食品仍应控制。
        </p>
      </RefInfoSheet>
    </main>
  )
}

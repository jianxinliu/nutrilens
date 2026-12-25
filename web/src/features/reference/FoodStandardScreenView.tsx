/**
 * [INPUT]: 依赖 React 状态/副作用、AppContext、局部 ReferenceApp、通用卡片/搜索/按钮组件、engine 的 FoodStandards 与 referenceUtils
 * [OUTPUT]: 导出零参数页面组件 FoodStandardScreenView，提供搜索、品类筛选、标准号预填展开、AI 补查触发与加载提示
 * [POS]: features/reference 的食品标准百科页，对应 Android FoodStandardScreen.kt
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useState } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EditorialSearchBar,
  SecondaryButton,
  StatusBadge,
} from '../../ui/components/Components'
import { FoodStandardLibrary, fullCode, type FoodStandard } from '../../core/engine/FoodStandards'
import type { ReferenceApp } from './ReferenceAppModel'
import { Chevron, FilterChips, LookupStatus, PageSection, RefInfoSheet, RefTopbarHelpButton, type FilterOption } from './ReferenceBits'
import {
  browseStandardSections,
  initialStandardExpanded,
  initialStandardQuery,
  isStandardSearching,
  relatedStandards,
  searchStandards,
  standardKindLabel,
  standardKindTone,
  standardNote,
} from './referenceUtils'
import './reference.css'

const CATEGORY_OPTIONS: FilterOption[] = FoodStandardLibrary.browseCategories.map((category) => ({
  key: category,
  label: category,
}))

/** 食品标准百科：按标准号、名称或品类查询；本地未知标准号由用户主动触发 AI 补查。 */
export function FoodStandardScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const [query, setQuery] = useState(() => initialStandardQuery(app.standardCode))
  const [category, setCategory] = useState(() => {
    const initial = app.standardCode == null ? null : FoodStandardLibrary.byCode(app.standardCode)
    return initial === null ? '全部' : FoodStandardLibrary.browseCategory(initial)
  })
  const [expandedCode, setExpandedCode] = useState<string | null>(() => initialStandardExpanded(app.standardCode))
  const [guideOpen, setGuideOpen] = useState(false)

  // 未知标准号由 AI 补查写入补充库后（extrasVersion 递增），自动填入规范标准号并展开该条。
  // standardExtrasVersion 仅作为触发依赖读取，不直接参与渲染。
  const extrasVersion = app.standardExtrasVersion
  useEffect(() => {
    void extrasVersion
    const raw = app.standardCode
    if (raw == null || raw.trim() === '') return
    const found = FoodStandardLibrary.byCode(raw)
    if (found) {
      setQuery(found.code)
      setExpandedCode(found.code)
    }
  }, [app.standardCode, extrasVersion])

  const searching = isStandardSearching(query, app.standardLookupLoading)
  const sections = useMemo(() => {
    void extrasVersion
    if (searching) {
      return query.trim() === '' ? [] : [{ category: '搜索结果', items: searchStandards(query, category) }]
    }
    return browseStandardSections(category)
  }, [searching, query, category, extrasVersion])
  const results = useMemo(() => sections.flatMap((section) => section.items), [sections])
  const lookupPendingEmpty = app.standardLookupLoading && results.length === 0
  const note = standardNote(app.standardCode)

  function openRelated(code: string): void {
    const found = FoodStandardLibrary.byCode(code)
    setQuery(code)
    // 相关标准可能属于另一个品类：重置品类筛选，确保跳转后的条目可见。
    setCategory('全部')
    setExpandedCode(found === null ? null : found.code)
  }

  return (
    <main className="ref-page">
      <AppTopBar
        title="食品标准百科"
        onBack={() => {
          app.back()
        }}
        actions={<RefTopbarHelpButton onClick={() => setGuideOpen(true)} label="食品标准阅读说明" />}
      />

      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder="搜标准号、名称或品类"
        ariaLabel="搜索食品标准"
      />

      {/* 搜索或补查时隐藏品类筛选，避免被理解为仍在浏览整库 */}
      {!searching && (
        <FilterChips
          options={CATEGORY_OPTIONS}
          selectedKey={category}
          onSelect={(key) => {
            setCategory(key)
            setExpandedCode(null)
          }}
          ariaLabel="按食品品类筛选"
          scrollable
        />
      )}

      {(app.standardLookupLoading || app.standardLookupHint !== null) && (
        <LookupStatus
          loading={app.standardLookupLoading}
          text={app.standardLookupHint}
          containerColor="color-mix(in srgb, var(--accent) 10%, var(--surface))"
        />
      )}

      {!app.standardLookupLoading && (
        <p className="ref-count" role="status" aria-live="polite">
          {searching ? `匹配 ${results.length} 条` : `共 ${results.length} 条`}
        </p>
      )}

      {!lookupPendingEmpty && results.length === 0 && query.trim() !== '' && (
        <AppCard>
          <div className="ref-empty-card">
            <p className="ref-empty-card__title">本地没有「{query.trim()}」。</p>
            <SecondaryButton
              text="用 AI 联网补充"
              enabled={!app.standardLookupLoading}
              onClick={() => app.lookupMissingStandard(query.trim())}
            />
            <p className="ref-hint">调用你配置的 AI 服务商，可能产生费用。</p>
          </div>
        </AppCard>
      )}

      {!app.standardLookupLoading && results.length === 0 && query.trim() === '' && (
        <p className="ref-hint">没有匹配的标准。</p>
      )}

      {!lookupPendingEmpty &&
        sections.map((section) => (
          <PageSection key={section.category}>
            {!searching && <h2 className="ref-subgroup-title">{section.category}</h2>}
            {section.items.map((std) => (
              <StandardRow
                key={std.code}
                std={std}
                expanded={expandedCode === std.code}
                onToggle={() => setExpandedCode(expandedCode === std.code ? null : std.code)}
                onOpenRelated={openRelated}
              />
            ))}
          </PageSection>
        ))}

      <RefInfoSheet open={guideOpen} title="食品标准说明" onClose={() => setGuideOpen(false)}>
        <p className="ref-note__text">{note}</p>
      </RefInfoSheet>
    </main>
  )
}

function StandardRow({
  std,
  expanded,
  onToggle,
  onOpenRelated,
}: {
  std: FoodStandard
  expanded: boolean
  onToggle: () => void
  onOpenRelated: (code: string) => void
}) {
  const detailId = `standard-detail-${std.code}`
  const related = relatedStandards(std)
  return (
    <AppCard className="ref-card" contentPadding="0">
      <button type="button" className="ref-toggle" aria-expanded={expanded} aria-controls={detailId} onClick={onToggle}>
        <span className="ref-toggle__main">
          <span className="ref-title-line">
            <span className="ref-code">{fullCode(std)}</span>
            <StatusBadge text={standardKindLabel(std.kind)} tone={standardKindTone(std.kind)} />
            {FoodStandardLibrary.isExtra(std.code) && <StatusBadge text="AI 补充" tone="NEUTRAL" />}
          </span>
          <span className={expanded ? 'ref-title-normal' : 'ref-title-normal ref-clamp-2'}>{std.title}</span>
          <span className={expanded ? 'ref-sub' : 'ref-sub ref-clamp-2'}>
            {FoodStandardLibrary.browseCategory(std)} · {std.scope}
          </span>
        </span>
        <Chevron open={expanded} />
      </button>

      {expanded && (
        <div className="ref-detail" id={detailId} role="region" aria-label={`${fullCode(std)} 详情`}>
          <AppDivider />
          {std.keyPoints.length > 0 && (
            <div className="ref-keypoints">
              <h3 className="ref-detail__heading">关键要求</h3>
              <ul className="ref-detail__list">
                {std.keyPoints.map((point) => (
                  <li key={point}>· {point}</li>
                ))}
              </ul>
            </div>
          )}
          {std.grades.trim() !== '' && (
            <div className="ref-std-line">
              <span className="ref-std-line__label">等级/分类</span>
              <span className="ref-std-line__value">{std.grades}</span>
            </div>
          )}
          {std.howToPick.trim() !== '' && (
            <div className="ref-std-line">
              <span className="ref-std-line__label">怎么挑</span>
              <span className="ref-std-line__value">{std.howToPick}</span>
            </div>
          )}
          {related.length > 0 && (
            <div className="ref-link-row">
              <span className="ref-meta">相关：</span>
              {related.map((item) =>
                item.exists ? (
                  <button
                    key={item.code}
                    type="button"
                    className="ref-link"
                    onClick={() => onOpenRelated(item.code)}
                  >
                    {item.code}
                  </button>
                ) : (
                  <span key={item.code} className="ref-link-muted">
                    {item.code}
                  </span>
                ),
              )}
            </div>
          )}
          {std.pending.trim() !== '' && <p className="ref-warn">待核对：{std.pending}</p>}
          {std.sources.length > 0 && <p className="ref-source">依据：{std.sources.join('；')}</p>}
        </div>
      )}
    </AppCard>
  )
}

/**
 * [INPUT]: 依赖 React 状态、AppContext、局部 ReferenceApp、通用卡片/搜索/按钮组件、AdvisorKnowledgeLibrary、GlycemicIndex/GlycemicAdvice 与 referenceUtils
 * [OUTPUT]: 导出零参数页面组件 GlycemicIndexScreenView，提供搜索、分级筛选、品类分组（标题吸顶）、可展开替换建议、常识卡、缺失补查、用法与来源说明
 * [POS]: features/reference 的食物升糖指数页，对应 Android GlycemicIndexScreen.kt
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { Fragment, useEffect, useMemo, useState } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EditorialSearchBar,
  SecondaryButton,
  StatusBadge,
} from '../../ui/components/Components'
import { AdvisorKnowledgeLibrary, type AdvisorKnowledgeEntry } from '../../core/engine/AdvisorKnowledge'
import {
  GlycemicIndex,
  GlycemicAdvice,
  type GlycemicFood,
  type GlycemicGrade,
} from '../../core/engine/GlycemicIndex'
import type { ReferenceApp } from './ReferenceAppModel'
import {
  Chevron,
  FilterChips,
  LookupStatus,
  PageSection,
  RefInfoSheet,
  RefTopbarHelpButton,
  type FilterOption,
} from './ReferenceBits'
import {
  GI_GRADE_ORDER,
  browseGlycemicSections,
  filterGlycemic,
  glycemicGradeTone,
  glycemicMatchLabel,
  isGlycemicGrouped,
  nextGlycemicGrade,
} from './referenceUtils'
import './reference.css'

const ALL_GRADE = 'all'

const GRADE_OPTIONS: FilterOption[] = [
  { key: ALL_GRADE, label: '全部' },
  ...GI_GRADE_ORDER.map((grade) => ({ key: grade.key, label: `${grade.label} ${grade.range}` })),
]

const GI_KNOWLEDGE_IDS = ['glycemic_index_basics', 'glycemic_load', 'blood_sugar_diet']

function knowledgeEntries(): AdvisorKnowledgeEntry[] {
  return GI_KNOWLEDGE_IDS.flatMap((id) => {
    const entry = AdvisorKnowledgeLibrary.byId(id)
    return entry === null ? [] : [entry]
  })
}

function initialGlycemicId(raw: string): string | null {
  const q = raw.trim()
  if (q === '') return null
  const lower = q.toLowerCase()
  const matched = filterGlycemic(q, null)
  if (matched.length === 0) return null
  const exactName = matched.find((f) => f.name.trim().toLowerCase() === lower)
  if (exactName) return exactName.id
  const exactAlias = matched.find((f) => f.aliases.some((a) => a.trim().toLowerCase() === lower))
  if (exactAlias) return exactAlias.id
  // 若搜的是品类词（如「蔬菜」），不强行展开单条，方便总览整个品类。
  if (GlycemicIndex.categories.some((c) => c === q)) return null
  return matched[0]!.id
}

/**
 * 常见食物升糖指数（GI）查询：只做同类替换与搭配参考，不把 GI 当作个人血糖预测。
 */
export function GlycemicIndexScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const incomingQuery = app.glycemicQuery?.trim() ?? ''
  const [query, setQuery] = useState(incomingQuery)
  const [grade, setGrade] = useState<GlycemicGrade | null>(null)
  const [expandedId, setExpandedId] = useState<string | null>(() => initialGlycemicId(incomingQuery))
  const [knowledgeOpen, setKnowledgeOpen] = useState(false)

  useEffect(() => {
    setQuery(incomingQuery)
    setGrade(null)
    setExpandedId(initialGlycemicId(incomingQuery))
  }, [incomingQuery])

  const extrasVersion = app.glycemicExtrasVersion
  const results = useMemo(() => {
    void extrasVersion
    return filterGlycemic(query, grade)
  }, [query, grade, extrasVersion])
  const grouped = isGlycemicGrouped(query, grade)
  const sections = useMemo(() => {
    void extrasVersion
    return grouped ? browseGlycemicSections() : []
  }, [grouped, extrasVersion])
  const lookupPendingEmpty = app.glycemicLookupLoading && results.length === 0
  const entries = useMemo(() => knowledgeEntries(), [])

  function selectGrade(key: string): void {
    if (key === ALL_GRADE) {
      setGrade(null)
      return
    }
    const picked = GI_GRADE_ORDER.find((item) => item.key === key) ?? null
    setGrade((current) => nextGlycemicGrade(current, picked))
  }

  function toggleFood(food: GlycemicFood): void {
    setExpandedId((current) => (current === food.id ? null : food.id))
  }

  return (
    <main className="ref-page">
      <AppTopBar
        title="食物升糖指数"
        subtitle="低 ≤55 · 中 55–70 · 高 >70"
        onBack={() => {
          app.back()
        }}
        actions={<RefTopbarHelpButton onClick={() => setKnowledgeOpen(true)} label="升糖与血糖常识" />}
      />

      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder="搜食物名，如 米饭、苹果、牛奶"
        ariaLabel="搜索食物升糖指数"
      />

      <FilterChips
        options={GRADE_OPTIONS}
        selectedKey={grade?.key ?? ALL_GRADE}
        onSelect={selectGrade}
        ariaLabel="按升糖指数分级筛选"
        scrollable
      />

      {!grouped && !lookupPendingEmpty && (
        <p className="ref-count" role="status" aria-live="polite">
          {glycemicMatchLabel(results.length)}
        </p>
      )}

      {(app.glycemicLookupLoading || app.glycemicLookupHint !== null) && (
        <LookupStatus
          loading={app.glycemicLookupLoading}
          text={app.glycemicLookupHint}
          containerColor="color-mix(in srgb, var(--surface-variant) 55%, var(--surface))"
        />
      )}

      {!lookupPendingEmpty && results.length === 0 && query.trim() !== '' && (
        <AppCard>
          <div className="ref-empty-card">
            <p className="ref-empty-card__title">本地没有「{query.trim()}」。</p>
            <SecondaryButton
              text="用 AI 联网补充"
              enabled={!app.glycemicLookupLoading}
              onClick={() => app.lookupMissingGlycemic(query.trim())}
            />
            <p className="ref-hint">
              调用你配置的 AI 服务商，可能产生费用。
            </p>
          </div>
        </AppCard>
      )}

      {!lookupPendingEmpty &&
        (grouped ? (
          sections.map((section) => (
            <PageSection key={section.category}>
              <h2 className="ref-group-title">{section.category}</h2>
              <div className="ref-group-list">
                {section.items.map((food) => (
                  <GlycemicRow
                    key={food.id}
                    food={food}
                    expanded={expandedId === food.id}
                    onToggle={() => toggleFood(food)}
                  />
                ))}
              </div>
            </PageSection>
          ))
        ) : (
          <div className="ref-group-list">
            {results.map((food) => (
              <GlycemicRow
                key={food.id}
                food={food}
                expanded={expandedId === food.id}
                onToggle={() => toggleFood(food)}
              />
            ))}
          </div>
        ))}

      <p className="ref-source">
        {GlycemicIndex.SOURCE_TABLE} · {GlycemicIndex.SOURCE_STANDARD}。{GlycemicIndex.DISCLAIMER}
      </p>

      <RefInfoSheet open={knowledgeOpen} title="升糖与血糖常识" onClose={() => setKnowledgeOpen(false)}>
        <p className="ref-note__text">
          低 ≤55 · 中 55–70 · 高 &gt;70（70 属中）。同类替换比记数字有用：白米饭换一部分糙米或杂豆，一餐里有蛋白质和蔬菜更稳。
        </p>
        {entries.map((entry) => (
          <Fragment key={entry.id}>
            <AppDivider />
            <div className="ref-knowledge__entry">
              <h3 className="ref-knowledge__title">{entry.title}</h3>
              <p className="ref-knowledge__summary">{entry.summary}</p>
              {entry.principles.length > 0 && (
                <ul className="ref-knowledge__list">
                  {entry.principles.slice(0, 3).map((line) => (
                    <li key={line}>· {line}</li>
                  ))}
                </ul>
              )}
            </div>
          </Fragment>
        ))}
        <p className="ref-source">以上为公开资料摘要，个体情况请遵医嘱。</p>
      </RefInfoSheet>
    </main>
  )
}

function GlycemicRow({
  food,
  expanded,
  onToggle,
}: {
  food: GlycemicFood
  expanded: boolean
  onToggle: () => void
}) {
  const detailId = `gi-detail-${food.id}`
  return (
    <AppCard className="ref-card" contentPadding="0">
      <button
        type="button"
        className="ref-toggle ref-gi-toggle"
        aria-expanded={expanded}
        aria-controls={detailId}
        onClick={onToggle}
      >
        <img
          src={GlycemicIndex.imageUrl(food)}
          alt=""
          width={46}
          height={46}
          loading="lazy"
          decoding="async"
          className="ref-gi-thumb"
        />
        <span className="ref-toggle__main">
          <span className="ref-row-title">{food.name}</span>
          {food.source.trim() !== '' && <span className="ref-ai-tag">AI 补充</span>}
        </span>
        <span className="ref-gi-value">
          <span className="ref-gi-number">GI {GlycemicIndex.formatGi(food.gi)}</span>
          <StatusBadge text={food.grade.label} tone={glycemicGradeTone(food.grade)} />
        </span>
        <Chevron open={expanded} />
      </button>

      {expanded && (
        <div className="ref-detail" id={detailId} role="region" aria-label={`${food.name}详情`}>
          <AppDivider />
          <p className="ref-gi-advice">怎么换：{GlycemicAdvice.swap(food)}</p>
          {food.note.trim() !== '' && <p className="ref-gi-note">{food.note}</p>}
          {food.source.trim() !== '' && <p className="ref-gi-source">来源：{food.source}</p>}
        </div>
      )}
    </AppCard>
  )
}

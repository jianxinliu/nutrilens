/**
 * [INPUT]: 依赖 React 状态、AppContext、局部 ReferenceApp、通用卡片/搜索/筛选/徽标组件、SeasonalVegetables、GlycemicIndex 与 referenceUtils
 * [OUTPUT]: 导出零参数页面组件 SeasonalVegetableScreenView，提供当季/反季筛选、搜索、品类筛选、营养价值、反季标注与关联升糖指数跳转
 * [POS]: features/reference 的当季蔬菜百科查询页，与添加剂百科、食品标准百科、食物升糖指数并列
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useState } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EditorialNoteCard,
  EditorialSearchBar,
  StatusBadge,
  StatusTone,
} from '../../ui/components/Components'
import { GlycemicIndex } from '../../core/engine/GlycemicIndex'
import {
  SeasonalVegetables,
  type SeasonKey,
  type SeasonStatus,
  type SeasonalVegetable,
  type VegetableCategory,
} from '../../core/engine/SeasonalVegetables'
import type { ReferenceApp } from './ReferenceAppModel'
import { Chevron, FilterChips, type FilterOption } from './ReferenceBits'
import { glycemicGradeTone } from './referenceUtils'
import './reference.css'

type SeasonFilterKey = 'now' | 'off_season' | 'all' | SeasonKey
type CategoryFilterKey = 'all' | VegetableCategory

function seasonBadge(status: SeasonStatus): { text: string; tone: StatusTone } {
  switch (status) {
    case 'peak':
      return { text: '正当时', tone: StatusTone.SUCCESS }
    case 'in_season':
      return { text: '应季', tone: StatusTone.INFO }
    case 'off_season':
      return { text: '反季', tone: StatusTone.WARNING }
  }
}

/**
 * 当季蔬菜百科：按当前月份展示应季与盛产蔬菜，明确标出反季菜，并提供每一种的营养价值与升糖指数关联。
 */
export function SeasonalVegetableScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const [now] = useState(() => Date.now())
  const month = SeasonalVegetables.currentMonth(now)
  const currentSeason = SeasonalVegetables.seasonOfMonth(month)

  const incomingQuery = app.seasonalVegQuery?.trim() ?? ''
  const [query, setQuery] = useState(incomingQuery)
  const [seasonFilter, setSeasonFilter] = useState<SeasonFilterKey>(() =>
    incomingQuery === '' ? 'now' : 'all',
  )
  const [categoryFilter, setCategoryFilter] = useState<CategoryFilterKey>('all')
  const [expandedId, setExpandedId] = useState<string | null>(() => {
    if (incomingQuery === '') return null
    const matched = SeasonalVegetables.search(incomingQuery, { season: 'all', month })
    return matched[0]?.id ?? null
  })
  const [guideOpen, setGuideOpen] = useState(false)

  useEffect(() => {
    setQuery(incomingQuery)
    setSeasonFilter(incomingQuery === '' ? 'now' : 'all')
    setCategoryFilter('all')
    if (incomingQuery === '') {
      setExpandedId(null)
    } else {
      const matched = SeasonalVegetables.search(incomingQuery, { season: 'all', month })
      setExpandedId(matched[0]?.id ?? null)
    }
  }, [incomingQuery, month])

  const seasonOptions = useMemo<FilterOption[]>(
    () => [
      { key: 'now', label: `${month}月当季` },
      { key: 'off_season', label: `${month}月反季` },
      { key: 'all', label: '全部' },
      ...SeasonalVegetables.SEASONS.map((s) => ({ key: s.key, label: s.shortLabel })),
    ],
    [month],
  )

  const categoryOptions = useMemo<FilterOption[]>(
    () => [
      { key: 'all', label: '全品类' },
      ...SeasonalVegetables.CATEGORIES.map((c) => ({ key: c, label: c })),
    ],
    [],
  )

  const results = useMemo(
    () =>
      SeasonalVegetables.search(query, {
        season: seasonFilter,
        category: categoryFilter,
        month,
      }),
    [query, seasonFilter, categoryFilter, month],
  )

  const inSeasonCount = useMemo(() => SeasonalVegetables.inSeasonForMonth(month).length, [month])
  const offSeasonInResults = useMemo(
    () => results.filter((v) => SeasonalVegetables.seasonStatus(v, month) === 'off_season').length,
    [results, month],
  )
  const crossSeasonSearch = seasonFilter === 'now' && query.trim() !== ''

  function toggleVeg(veg: SeasonalVegetable): void {
    setExpandedId((cur) => (cur === veg.id ? null : veg.id))
  }

  return (
    <main className="ref-page">
      <AppTopBar
        title="当季蔬菜"
        onBack={() => {
          app.back()
        }}
      />

      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder="搜菜名、营养或「反季」，如 菠菜、维C、西红柿"
        ariaLabel="搜索当季蔬菜"
      />

      <div className="ref-filter-stack">
        <FilterChips
          options={seasonOptions}
          selectedKey={seasonFilter}
          onSelect={(key) => setSeasonFilter(key as SeasonFilterKey)}
          ariaLabel="按季节筛选蔬菜"
          scrollable
        />

        <FilterChips
          options={categoryOptions}
          selectedKey={categoryFilter}
          onSelect={(key) => setCategoryFilter(key as CategoryFilterKey)}
          ariaLabel="按蔬菜品类筛选"
          scrollable
        />
      </div>

      <AppCard className="ref-card" contentPadding="0">
        <button
          type="button"
          className="ref-toggle"
          aria-expanded={guideOpen}
          aria-controls={guideOpen ? 'veg-guide-body' : undefined}
          onClick={() => setGuideOpen((open) => !open)}
        >
          <span className="ref-toggle__main">
            <span className="ref-row-title">为什么优先吃当季蔬菜？</span>
            <span className="ref-meta">
              {guideOpen
                ? '应季更鲜甜少不适，淀粉类蔬菜别忘了看 GI'
                : '反季菜为何易肠胃不适、淀粉类蔬菜怎么算主食'}
            </span>
          </span>
          <Chevron open={guideOpen} />
        </button>
        {guideOpen && (
          <div className="ref-detail" id="veg-guide-body">
            <AppDivider />
            <ul className="ref-knowledge__list">
              <li>· 自然光照与温差长成的应季菜风味足、水分甜度更均衡，虫害少也更耐放。</li>
              <li>· 反季大棚或冷库久存的菜常偏寒涩、纤维发老或提前采摘催熟，肠胃敏感人群更容易吃完不舒服。</li>
              <li>· 土豆、红薯、老南瓜、山药、芋头、莲藕、甜玉米含较多淀粉，吃它们时建议适当少吃两口米饭，并参考关联 GI 值。</li>
            </ul>
          </div>
        )}
      </AppCard>

      {query.trim() === '' && seasonFilter === 'now' && categoryFilter === 'all' ? (
        <EditorialNoteCard>
          <p className="ref-note__text">
            当前 {month} 月（{currentSeason.shortLabel}），共收录 {inSeasonCount} 种应季蔬菜。{currentSeason.summary}
            搜任意菜名也可快速判断是不是反季菜。
          </p>
        </EditorialNoteCard>
      ) : (
        <p className="ref-count" role="status" aria-live="polite">
          {crossSeasonSearch ? '已跨全库搜索 · ' : ''}找到 {results.length} 种蔬菜
          {offSeasonInResults > 0 ? `（含 ${offSeasonInResults} 种当前 ${month} 月反季菜）` : ''}
        </p>
      )}

      {results.length === 0 ? (
        <AppCard>
          <div className="ref-empty-card">
            <p className="ref-empty-card__title">
              没有找到匹配「{query.trim() || '当前筛选'}」的蔬菜。
            </p>
            <p className="ref-hint">可以清空筛选或切换「全部」再试。</p>
          </div>
        </AppCard>
      ) : (
        <div className="ref-group-list">
          {results.map((veg) => (
            <SeasonalVegRow
              key={veg.id}
              veg={veg}
              month={month}
              expanded={expandedId === veg.id}
              onToggle={() => toggleVeg(veg)}
              onOpenGlycemic={
                app.openGlycemicIndex
                  ? (giQuery) => app.openGlycemicIndex?.(giQuery)
                  : undefined
              }
            />
          ))}
        </div>
      )}

      <AppCard containerColor="var(--surface-high)" elevated={false}>
        <div className="ref-source-card">
          <p className="ref-source">{SeasonalVegetables.SOURCE_NOTE}</p>
        </div>
      </AppCard>
    </main>
  )
}

function SeasonalVegRow({
  veg,
  month,
  expanded,
  onToggle,
  onOpenGlycemic,
}: {
  veg: SeasonalVegetable
  month: number
  expanded: boolean
  onToggle: () => void
  onOpenGlycemic?: (query: string) => void
}) {
  const detailId = `veg-detail-${veg.id}`
  const status = SeasonalVegetables.seasonStatus(veg, month)
  const badge = seasonBadge(status)
  const isOffSeason = status === 'off_season'
  const gi = SeasonalVegetables.resolveGlycemic(veg)
  const monthsText = SeasonalVegetables.formatMonths(veg.months)
  const peakText = SeasonalVegetables.formatMonths(veg.peakMonths)
  const offSeasonMsg = SeasonalVegetables.offSeasonNotice(veg, month)

  return (
    <AppCard
      className={`ref-card${isOffSeason ? ' ref-veg-card--offseason' : ''}`}
      contentPadding="0"
    >
      <button
        type="button"
        className="ref-toggle ref-veg-toggle"
        aria-expanded={expanded}
        aria-controls={detailId}
        onClick={onToggle}
      >
        <img
          src={SeasonalVegetables.imageUrl(veg)}
          alt=""
          width={52}
          height={52}
          loading="lazy"
          decoding="async"
          className="ref-veg-thumb"
        />
        <span className="ref-toggle__main">
          <span className="ref-veg-title-row">
            <span className="ref-row-title">{veg.name}</span>
            <StatusBadge text={badge.text} tone={badge.tone} />
            {veg.isStarchy && <span className="ref-veg-starchy-tag">淀粉类</span>}
          </span>
          <span className={isOffSeason ? 'ref-veg-meta-warn' : 'ref-meta'}>
            {isOffSeason
              ? `当前 ${month} 月反季 · 应季 ${monthsText} · ${veg.category}`
              : `应季 ${monthsText} · ${veg.category}`}
          </span>
          <span className="ref-veg-summary-preview">{veg.nutritionSummary}</span>
        </span>
        <span className="ref-gi-value">
          <span className="ref-gi-number">GI {GlycemicIndex.formatGi(gi.gi)}</span>
          <StatusBadge text={gi.grade.label} tone={glycemicGradeTone(gi.grade)} />
        </span>
        <Chevron open={expanded} />
      </button>

      {expanded && (
        <div className="ref-detail" id={detailId} role="region" aria-label={`${veg.name}详情`}>
          <AppDivider />

          {offSeasonMsg !== null && (
            <div className="ref-veg-offseason-banner" role="note">
              <strong className="ref-veg-offseason-banner__title">反季节蔬菜提醒</strong>
              <p className="ref-veg-offseason-banner__body">{offSeasonMsg}</p>
            </div>
          )}

          <div className="ref-veg-nutrients" aria-label="核心营养亮点">
            {veg.keyNutrients.map((n) => (
              <span key={n} className="ref-veg-nutrient-pill">
                {n}
              </span>
            ))}
          </div>

          <p className="ref-veg-line">
            <strong>营养价值：</strong>
            {veg.nutritionSummary}
          </p>
          <p className="ref-veg-line">
            <strong>应季月份：</strong>
            {monthsText}（盛产巅峰：{peakText}）· {veg.seasonalNote}
          </p>
          <p className="ref-veg-line">
            <strong>挑选与做法：</strong>
            {veg.cookingTip}
          </p>
          {veg.caution && (
            <p className="ref-veg-caution">
              <strong>注意：</strong>
              {veg.caution}
            </p>
          )}

          <div className="ref-veg-gi-box">
            <div className="ref-veg-gi-box__head">
              <span className="ref-veg-gi-box__label">
                {gi.food === null
                  ? '参考升糖指数（非淀粉低负荷蔬菜）'
                  : gi.isDirectMatch
                    ? '关联升糖指数'
                    : `关联升糖指数（参考同类：${gi.matchedName}）`}
              </span>
              <span className="ref-veg-gi-box__score">
                GI {GlycemicIndex.formatGi(gi.gi)} · {gi.grade.label}
              </span>
            </div>
            <p className="ref-veg-gi-box__note">{gi.note}</p>
            {onOpenGlycemic && (
              <button
                type="button"
                className="ref-veg-gi-link nl-pressable"
                onClick={() => onOpenGlycemic(gi.queryText)}
              >
                {gi.food !== null ? '去升糖指数百科查看详情 ›' : '去升糖指数百科看蔬菜参考 ›'}
              </button>
            )}
          </div>
        </div>
      )}
    </AppCard>
  )
}

/**
 * [INPUT]: 依赖 useApp<MealApp>、共享组件、DietSchoolFit（说明/本地化注释）、DietPlate 的缺口行
 * [OUTPUT]: 导出零参数页面 DietSchoolScreenView（Screen.DIET_SCHOOL 的 root：饮食模式选择与一日样例）
 * [POS]: 饮食 tab 的二级页；列表点选即生效，展示当前模式说明、今日相对缺口，按常吃食物生成一日样例
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useRef, useState } from 'react'
import './meal.css'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppCard, PrimaryButton, SecondaryButton, SectionHeader } from '../../ui/components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppTopBar } from '../../ui/components/Components'
import { DietSchoolFit, type DietSchoolDayReport } from '../../core/engine/DietSchoolFit'
import type { AdvisorKnowledgeEntry } from '../../core/engine/AdvisorKnowledge'
import { DietGapRow } from './DietPlate'
import type { MealApp } from './MealApp'

function schoolRowId(id: string): string {
  return `meal-school-row-${id}`
}

/** 今日相对该流派的缺口；报告属于另一个流派时不展示，免得指错对象。 */
function SchoolFitCard({ fit }: { fit: DietSchoolDayReport }) {
  return (
    <AppCard className="meal-school-fit">
      <span className="meal-eyebrow">今日对照</span>
      <h2 className="meal-school-fit__title">相对「{fit.schoolTitle}」</h2>
      <p className="meal-school-fit__summary">{fit.summary}</p>
      {fit.gaps.length > 0 ? (
        <div className="meal-school-fit__gaps">
          {fit.gaps.map((gap) => (
            <DietGapRow key={gap.id} dimension={gap} />
          ))}
        </div>
      ) : (
        <p className="meal-school-fit__ok">今天的记录和这个模式挺合拍，继续保持。</p>
      )}
      {fit.notes.length > 0 && (
        <ul className="meal-school-fit__notes">
          {fit.notes.map((note) => (
            <li key={note}>{note}</li>
          ))}
        </ul>
      )}
    </AppCard>
  )
}

function SchoolRow({
  school,
  selected,
  focused,
  onPick,
}: {
  school: AdvisorKnowledgeEntry
  selected: boolean
  focused: boolean
  onPick: () => void
}) {
  return (
    <button
      type="button"
      id={schoolRowId(school.id)}
      role="radio"
      aria-checked={selected}
      className={`meal-school-row${focused ? ' is-focused' : ''}${selected ? ' is-selected' : ''}`}
      onClick={onPick}
    >
      <span className="meal-school-row__dot" aria-hidden="true">
        {selected && <span className="meal-school-row__dot-core" />}
      </span>
      <img
        src={DietSchoolFit.imageUrl(school.id)}
        alt=""
        width={48}
        height={48}
        loading="lazy"
        decoding="async"
        className="meal-school-row__thumb"
      />
      <span className="meal-school-row__body">
        <span className="meal-school-row__title-line">
          <span className="meal-school-row__title">{school.title}</span>
          <span className={`meal-school-row__tag meal-school-row__tag--${DietSchoolFit.groupOf(school.id)}`}>
            {DietSchoolFit.groupLabel(school.id)}
          </span>
        </span>
        <span className="meal-school-row__summary">{school.summary}</span>
      </span>
      {selected && (
        <span className="meal-school-row__check" aria-label="当前选择">
          <AppIcon name="check" size={18} />
        </span>
      )}
    </button>
  )
}

function BulletList({ title, items, tone }: { title: string; items: string[]; tone?: 'warn' }) {
  if (items.length === 0) return null
  return (
    <div className={`meal-school-section${tone === 'warn' ? ' meal-school-section--warn' : ''}`}>
      <h3 className="meal-school-section__title">{title}</h3>
      <ul className="meal-school-section__list">
        {items.map((item) => (
          <li key={item}>{item}</li>
        ))}
      </ul>
    </div>
  )
}

const SCHOOL_FILTER_TABS = [
  { id: 'all', label: '全部' },
  { id: 'chinese', label: '中式' },
  { id: 'classic_west', label: '西式' },
  { id: 'carb_rhythm', label: '控碳' },
  { id: 'focused', label: '专项' },
] as const

export function DietSchoolScreenView() {
  const app = useApp<MealApp>()
  useAppState(app)

  const schools = app.dietSchools ?? []
  const selectedId = app.dietSchoolId ?? ''
  const focusId = app.dietSchoolFocusId ?? selectedId
  const focus: AdvisorKnowledgeEntry =
    schools.find((s) => s.id === focusId) ??
    schools.find((s) => s.id === selectedId) ??
    DietSchoolFit.schoolOrDefault(focusId)
  const fit = app.dietSchoolFit ?? null
  const sample = app.dietSchoolSample ?? null
  const sampleForFocus = sample !== null && sample.schoolId === focus.id ? sample : null
  const sampleLoading = sample?.loading === true
  const [localError, setLocalError] = useState<string | null>(null)
  const [groupFilter, setGroupFilter] = useState<string>('all')
  const [detailOpen, setDetailOpen] = useState(false)

  const visibleSchools =
    groupFilter === 'all'
      ? schools
      : schools.filter((s) => DietSchoolFit.groupOf(s.id) === groupFilter)

  const listRef = useRef<HTMLDivElement | null>(null)
  useEffect(() => {
    if (app.dietSchoolFocusId === null || app.dietSchoolFocusId === '') return
    const node = document.getElementById(schoolRowId(app.dietSchoolFocusId))
    if (node !== null) node.scrollIntoView({ block: 'center', behavior: 'smooth' })
  }, [app.dietSchoolFocusId, schools])

  const pick = (school: AdvisorKnowledgeEntry): void => {
    if (school.id !== focus.id) app.focusDietSchool?.(school.id)
    if (school.id !== selectedId) app.setDietSchoolId(school.id)
    setLocalError(null)
  }

  const generate = (): void => {
    setLocalError(null)
    try {
      const result = app.generateDietSchoolSample(focus.id)
      if (result != null && typeof (result as Promise<void>).then === 'function') {
        void (result as Promise<void>).catch(() => {
          setLocalError('这次没有生成成功，请再试一次。')
        })
      }
    } catch {
      setLocalError('这次没有生成成功，请再试一次。')
    }
  }

  const shownError =
    localError ?? (sampleForFocus !== null && sampleForFocus.error !== null && sampleForFocus.error !== ''
      ? sampleForFocus.error
      : null)
  const sampleText =
    !sampleLoading && sampleForFocus !== null && sampleForFocus.text !== null && sampleForFocus.text.trim() !== ''
      ? sampleForFocus.text
      : null

  return (
    <div className="meal-page meal-page--sub meal-school">
      <AppTopBar title="饮食流派" onBack={() => app.back()} />

      <div className="meal-school__scroll">
        <div className="meal-school-filters" role="tablist" aria-label="按风格筛选流派">
          {SCHOOL_FILTER_TABS.map((tab) => (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={groupFilter === tab.id}
              className={`meal-school-filter-pill${groupFilter === tab.id ? ' is-active' : ''}`}
              onClick={() => setGroupFilter(tab.id)}
            >
              {tab.label}
            </button>
          ))}
        </div>
        <AppCard className="meal-school__list-card" contentPadding="0">
          <div className="meal-school__list" role="radiogroup" aria-label="饮食模式" ref={listRef}>
            {visibleSchools.map((school) => (
              <SchoolRow
                key={school.id}
                school={school}
                selected={school.id === selectedId}
                focused={school.id === focus.id}
                onPick={() => pick(school)}
              />
            ))}
          </div>
        </AppCard>

        <AppCard className="meal-school__intro">
          <div className="meal-school__hero">
            <img
              src={DietSchoolFit.imageUrl(focus.id)}
              alt={`${focus.title}典型一餐参考`}
              width={88}
              height={88}
              decoding="async"
              className="meal-school__hero-img"
            />
            <div className="meal-school__hero-text">
              <span className="meal-eyebrow">
                {focus.id === selectedId ? '当前模式' : '模式简介'}
              </span>
              <h2 className="meal-school__intro-title">{focus.title}</h2>
              <p className="meal-school__intro-summary">{focus.summary}</p>
            </div>
          </div>
          <p className="meal-school__localization">{DietSchoolFit.localizationNote(focus.id)}</p>
          <button
            type="button"
            className="meal-freq-guide-toggle"
            aria-expanded={detailOpen}
            onClick={() => setDetailOpen((v) => !v)}
          >
            <span>{detailOpen ? '收起原理与做法' : '展开原理、适合谁与做法'}</span>
            <AppIcon name={detailOpen ? 'chevron-down' : 'chevron-right'} size={15} />
          </button>
          {detailOpen && (
            <div className="meal-school__detail-body">
              <BulletList title="怎么做" items={focus.principles} />
              <BulletList title="更适合" items={focus.whoFits} />
              <BulletList title="需注意" items={focus.risks} tone="warn" />
              <BulletList title="落地建议" items={focus.howToPractice} />
              {focus.evidence.trim() !== '' && (
                <p className="meal-school__evidence">证据口径：{focus.evidence}</p>
              )}
              {focus.sources.length > 0 && (
                <p className="meal-school__sources">参考：{focus.sources.join('；')}</p>
              )}
            </div>
          )}
        </AppCard>

        {fit !== null && fit.gaps.length > 0 && (
          <SchoolFitCard fit={fit} />
        )}

        <SectionHeader title="按我常吃的生成一日样例" />
        <div className="meal-school__sample-actions">
          <PrimaryButton
            text={sampleLoading ? '生成中…' : '生成一日样例'}
            onClick={generate}
            enabled={!sampleLoading}
          />
        </div>
        {sampleLoading && (
          <p className="meal-school__sample-loading" role="status">
            <span className="meal-review__spinner" aria-hidden="true" />
            正在结合常吃食物生成一日样例…
          </p>
        )}
        {!sampleLoading && shownError !== null && shownError !== '' && (
          <p className="meal-school__sample-error" role="alert">
            <AppIcon name="warning" size={15} />
            {shownError}
          </p>
        )}
        {sampleText !== null && (
          <AppCard accentGradientBorder className="meal-school__sample">
            <p className="meal-school__sample-text">{sampleText}</p>
            <SecondaryButton text="清除样例" onClick={() => app.clearDietSchoolSample()} />
          </AppCard>
        )}

        <p className="meal-school__disclaimer">说明：模式对照与样例仅供日常参考，不是疾病诊断或医疗处方。</p>
      </div>
    </div>
  )
}

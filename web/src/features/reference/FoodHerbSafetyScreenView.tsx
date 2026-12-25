/**
 * [INPUT]: 依赖 useApp<ReferenceApp>/useAppState、FoodHerbSafety 引擎、共享组件与 reference.css
 * [OUTPUT]: 导出 FoodHerbSafetyScreenView（Screen.FOOD_HERB_SAFETY：药食同源与家庭餐桌食安百科）
 * [POS]: features/reference 的中式食养与餐桌食安参考页，默认折叠为两行快扫列表，点开再看吃法、营养与禁忌
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useState } from 'react'
import {
  FOOD_HERB_GROUPS,
  FoodHerbSafety,
  KITCHEN_SAFETY_CATEGORIES,
  type FoodHerbGroup,
  type KitchenSafetyCategory,
} from '../../core/engine/FoodHerbSafety'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppTopBar,
  EditorialSearchBar,
  EmptyState,
  SegmentedControl,
  StatusBadge,
  StatusTone,
} from '../../ui/components'
import { AppIcon } from '../../ui/components/BrandIcons'
import type { ReferenceApp } from './ReferenceAppModel'
import './reference.css'

type SafetyTab = 'herb' | 'safety'

const SHORT_HERB_LABEL: Record<FoodHerbGroup, string> = {
  健脾温和: '健脾',
  润燥清凉: '润燥',
  温润理气: '理气',
  滋养谷籽: '谷籽',
}

const SHORT_SAFETY_LABEL: Record<KitchenSafetyCategory, string> = {
  采购清洗: '清洗',
  储存保鲜: '保鲜',
  烹调毒素: '毒素',
  厨房用油: '用油',
}

export function FoodHerbSafetyScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const initialQuery = app.herbSafetyQuery ?? ''
  const [query, setQuery] = useState(initialQuery)
  const [tab, setTab] = useState<SafetyTab>(() => {
    if (initialQuery.trim() === '') return 'herb'
    const herbHits = FoodHerbSafety.searchHerbs(initialQuery)
    const safetyHits = FoodHerbSafety.searchSafety(initialQuery)
    return herbHits.length === 0 && safetyHits.length > 0 ? 'safety' : 'herb'
  })
  const [herbGroup, setHerbGroup] = useState<FoodHerbGroup | null>(null)
  const [safetyCat, setSafetyCat] = useState<KitchenSafetyCategory | null>(null)
  const [expandedId, setExpandedId] = useState<string | null>(null)

  useEffect(() => {
    const q = app.herbSafetyQuery ?? ''
    if (q.trim() === '') return
    setQuery(q)
    const herbHits = FoodHerbSafety.searchHerbs(q)
    const safetyHits = FoodHerbSafety.searchSafety(q)
    if (herbHits.length === 0 && safetyHits.length > 0) {
      setTab('safety')
      setExpandedId(safetyHits[0]?.id ?? null)
    } else if (herbHits.length > 0) {
      setTab('herb')
      setExpandedId(herbHits[0]?.id ?? null)
    }
  }, [app.herbSafetyQuery])

  const herbs = useMemo(() => FoodHerbSafety.searchHerbs(query, herbGroup), [query, herbGroup])
  const tips = useMemo(() => FoodHerbSafety.searchSafety(query, safetyCat), [query, safetyCat])

  const toggle = (id: string) => setExpandedId((cur) => (cur === id ? null : id))
  const askAdvisor = (question: string) => {
    if (app.startConsultWithQuestion) void app.startConsultWithQuestion(question)
  }

  return (
    <div className="ref-page">
      <AppTopBar title="食养与食安" onBack={() => app.back()} />

      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder={tab === 'herb' ? '搜山药、陈皮、枸杞、红枣…' : '搜隔夜菜、木耳、四季豆、食用油…'}
      />

      <div className="ref-filter-stack">
        <SegmentedControl
          options={[
            `药食同源 (${FoodHerbSafety.herbs().length})`,
            `食安与用油 (${FoodHerbSafety.safetyTips().length})`,
          ]}
          selectedIndex={tab === 'herb' ? 0 : 1}
          ariaLabel="食养与食安分类"
          onSelect={(idx) => {
            setTab(idx === 0 ? 'herb' : 'safety')
            setExpandedId(null)
          }}
        />

        {tab === 'herb' ? (
          <div className="ref-chips ref-chips--scroll" role="group" aria-label="食药物质分组">
            <button
              type="button"
              className={`ref-chip${herbGroup === null ? ' is-selected' : ''}`}
              onClick={() => setHerbGroup(null)}
            >
              全部
            </button>
            {FOOD_HERB_GROUPS.map((g) => (
              <button
                key={g}
                type="button"
                className={`ref-chip${herbGroup === g ? ' is-selected' : ''}`}
                onClick={() => setHerbGroup(herbGroup === g ? null : g)}
              >
                {SHORT_HERB_LABEL[g]}
              </button>
            ))}
          </div>
        ) : (
          <div className="ref-chips ref-chips--scroll" role="group" aria-label="食安主题">
            <button
              type="button"
              className={`ref-chip${safetyCat === null ? ' is-selected' : ''}`}
              onClick={() => setSafetyCat(null)}
            >
              全部
            </button>
            {KITCHEN_SAFETY_CATEGORIES.map((c) => (
              <button
                key={c}
                type="button"
                className={`ref-chip${safetyCat === c ? ' is-selected' : ''}`}
                onClick={() => setSafetyCat(safetyCat === c ? null : c)}
              >
                {SHORT_SAFETY_LABEL[c]}
              </button>
            ))}
          </div>
        )}
      </div>

      {tab === 'herb' ? (
        herbs.length === 0 ? (
          <EmptyState
            title="没有找到匹配的食药物质"
            subtitle="换个常见叫法，或切换到「食安与用油」查看。"
          />
        ) : (
          <div className="ref-section">
            <p className="ref-count">共 {herbs.length} 种 · 点开看吃法与禁忌</p>
            {herbs.map((item) => {
              const open = expandedId === item.id
              return (
                <AppCard key={item.id} className="ref-herb-card" contentPadding="0">
                  <button
                    type="button"
                    className="ref-herb-row"
                    aria-expanded={open}
                    onClick={() => toggle(item.id)}
                  >
                    <div className="ref-herb-row__main">
                      <div className="ref-herb-row__head">
                        <span className="ref-herb-card__title">{item.name}</span>
                        <StatusBadge text={SHORT_HERB_LABEL[item.group]} tone={StatusTone.SUCCESS} />
                      </div>
                      <p className="ref-herb-row__preview">{item.traditionalUse}</p>
                    </div>
                    <span className={`ref-herb-row__chev${open ? ' is-open' : ''}`} aria-hidden="true">
                      <AppIcon name="chevron-right" size={16} />
                    </span>
                  </button>
                  {open && (
                    <div className="ref-herb-detail">
                      {item.aliases.length > 0 && (
                        <p className="ref-herb-card__sub">别名：{item.aliases.join('、')}</p>
                      )}
                      <p className="ref-herb-card__line">
                        <strong>好吃吃法：</strong>
                        {item.tastyWays}
                      </p>
                      <p className="ref-herb-card__line">
                        <strong>现代营养：</strong>
                        {item.modernNutrition}
                      </p>
                      <p className="ref-herb-card__caution">
                        <strong>注意禁忌：</strong>
                        {item.caution}
                      </p>
                      <div className="ref-herb-card__foot">
                        <span className="ref-herb-card__source">{item.source}</span>
                        {app.startConsultWithQuestion && (
                          <button
                            type="button"
                            className="ref-herb-ask"
                            onClick={() =>
                              askAdvisor(`结合我的情况，「${item.name}」平时怎么入菜或搭配最合适？有没有需要注意的禁忌？`)
                            }
                          >
                            问顾问 ›
                          </button>
                        )}
                      </div>
                    </div>
                  )}
                </AppCard>
              )
            })}
          </div>
        )
      ) : tips.length === 0 ? (
        <EmptyState
          title="没有找到匹配的食安条目"
          subtitle="试试搜「剩菜」「洗菜」「木耳」「四季豆」「食用油」。"
        />
      ) : (
        <div className="ref-section">
          <p className="ref-count">共 {tips.length} 条 · 点开看做法与避坑</p>
          {tips.map((tip) => {
            const open = expandedId === tip.id
            return (
              <AppCard key={tip.id} className="ref-herb-card" contentPadding="0">
                <button
                  type="button"
                  className="ref-herb-row"
                  aria-expanded={open}
                  onClick={() => toggle(tip.id)}
                >
                  <div className="ref-herb-row__main">
                    <div className="ref-herb-row__head">
                      <span className="ref-herb-card__title">{tip.title}</span>
                      <StatusBadge
                        text={SHORT_SAFETY_LABEL[tip.category]}
                        tone={tip.category === '烹调毒素' ? StatusTone.WARNING : StatusTone.INFO}
                      />
                    </div>
                    <p className="ref-herb-row__preview">{tip.summary}</p>
                  </div>
                  <span className={`ref-herb-row__chev${open ? ' is-open' : ''}`} aria-hidden="true">
                    <AppIcon name="chevron-right" size={16} />
                  </span>
                </button>
                {open && (
                  <div className="ref-herb-detail">
                    <p className="ref-herb-card__line">
                      <strong>正确做法：</strong>
                      {tip.action}
                    </p>
                    <p className="ref-herb-card__caution">
                      <strong>避坑：</strong>
                      {tip.avoid}
                    </p>
                  </div>
                )}
              </AppCard>
            )
          })}
        </div>
      )}

      <p className="ref-note__text">
        依据国家卫健委食药物质目录与 WHO 食品安全五要点整理，仅作日常膳食参考。
      </p>
    </div>
  )
}

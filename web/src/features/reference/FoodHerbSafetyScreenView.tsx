/**
 * [INPUT]: 依赖 useApp<ReferenceApp>/useAppState、FoodHerbSafety 引擎、共享组件与 reference.css
 * [OUTPUT]: 导出 FoodHerbSafetyScreenView（Screen.FOOD_HERB_SAFETY：药食同源与家庭餐桌食安百科）
 * [POS]: features/reference 的中式食养与餐桌食安参考页，支持「药食同源」与「家庭食安与用油」双标签、单行横滑筛选与一键问顾问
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
  SecondaryButton,
  StatusBadge,
  StatusTone,
} from '../../ui/components'
import type { ReferenceApp } from './ReferenceAppModel'
import './reference.css'

type SafetyTab = 'herb' | 'safety'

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

  useEffect(() => {
    const q = app.herbSafetyQuery ?? ''
    if (q.trim() === '') return
    setQuery(q)
    const herbHits = FoodHerbSafety.searchHerbs(q)
    const safetyHits = FoodHerbSafety.searchSafety(q)
    if (herbHits.length === 0 && safetyHits.length > 0) setTab('safety')
    else if (herbHits.length > 0) setTab('herb')
  }, [app.herbSafetyQuery])

  const herbs = useMemo(() => FoodHerbSafety.searchHerbs(query, herbGroup), [query, herbGroup])
  const tips = useMemo(() => FoodHerbSafety.searchSafety(query, safetyCat), [query, safetyCat])

  const askAdvisor = (question: string) => {
    if (app.startConsultWithQuestion) void app.startConsultWithQuestion(question)
  }

  return (
    <div className="ref-page">
      <AppTopBar
        title="食养与家庭食安"
        subtitle="药食同源 · 厨台红线 · 用油减钠"
        onBack={() => app.back()}
      />

      <EditorialSearchBar
        value={query}
        onValueChange={setQuery}
        placeholder={tab === 'herb' ? '搜山药、陈皮、枸杞、红枣、甘草…' : '搜隔夜菜、木耳、四季豆、洗菜、食用油…'}
      />

      <div className="ref-filter-stack">
        <div className="ref-chips ref-chips--scroll" role="tablist" aria-label="食养与食安分类">
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'herb'}
            className={`ref-chip${tab === 'herb' ? ' is-selected' : ''}`}
            onClick={() => setTab('herb')}
          >
            药食同源（{FoodHerbSafety.herbs().length}）
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={tab === 'safety'}
            className={`ref-chip${tab === 'safety' ? ' is-selected' : ''}`}
            onClick={() => setTab('safety')}
          >
            家庭食安与用油（{FoodHerbSafety.safetyTips().length}）
          </button>
        </div>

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
                {g}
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
                {c}
              </button>
            ))}
          </div>
        )}
      </div>

      {tab === 'herb' ? (
        herbs.length === 0 ? (
          <EmptyState
            title="没有找到匹配的食药物质"
            subtitle="可以换个常见叫法，或切换到「家庭食安与用油」查看。"
          />
        ) : (
          <div className="ref-section">
            <p className="ref-count">共 {herbs.length} 种食药物质 · 讲清怎么吃好吃，也讲清适用边界</p>
            {herbs.map((item) => (
              <AppCard key={item.id} className="ref-herb-card">
                <div className="ref-herb-card__head">
                  <div>
                    <h3 className="ref-herb-card__title">{item.name}</h3>
                    {item.aliases.length > 0 && (
                      <p className="ref-herb-card__sub">别名：{item.aliases.join('、')}</p>
                    )}
                  </div>
                  <StatusBadge text={item.group} tone={StatusTone.SUCCESS} />
                </div>
                <p className="ref-herb-card__line">
                  <strong>传统定位：</strong>
                  {item.traditionalUse}
                </p>
                <p className="ref-herb-card__line">
                  <strong>现代营养：</strong>
                  {item.modernNutrition}
                </p>
                <p className="ref-herb-card__line">
                  <strong>好吃吃法：</strong>
                  {item.tastyWays}
                </p>
                <p className="ref-herb-card__caution">
                  <strong>注意与禁忌：</strong>
                  {item.caution}
                </p>
                <div className="ref-herb-card__foot">
                  <span className="ref-herb-card__source">{item.source}</span>
                  {app.startConsultWithQuestion && (
                    <SecondaryButton
                      text="问顾问怎么吃"
                      onClick={() =>
                        askAdvisor(`结合我的情况，「${item.name}」平时怎么入菜或搭配最合适？有没有需要注意的禁忌？`)
                      }
                    />
                  )}
                </div>
              </AppCard>
            ))}
          </div>
        )
      ) : tips.length === 0 ? (
        <EmptyState
          title="没有找到匹配的食安条目"
          subtitle="试试搜「剩菜」「洗菜」「木耳」「四季豆」「食用油」「酱油」。"
        />
      ) : (
        <div className="ref-section">
          <p className="ref-count">共 {tips.length} 条家庭餐桌食安与厨台实用红线</p>
          {tips.map((tip) => (
            <AppCard key={tip.id} className="ref-herb-card">
              <div className="ref-herb-card__head">
                <h3 className="ref-herb-card__title">{tip.title}</h3>
                <StatusBadge
                  text={tip.category}
                  tone={tip.category === '烹调毒素' ? StatusTone.WARNING : StatusTone.INFO}
                />
              </div>
              <p className="ref-herb-card__line">{tip.summary}</p>
              <p className="ref-herb-card__line">
                <strong>正确做法：</strong>
                {tip.action}
              </p>
              <p className="ref-herb-card__caution">
                <strong>常见避坑：</strong>
                {tip.avoid}
              </p>
            </AppCard>
          ))}
        </div>
      )}

      <p className="ref-note__text">
        依据国家卫健委食药物质目录、WHO 食品安全五要点与 CFSA 公众科普整理；食药物质仅作日常膳食参考，不能替代药物治疗。
      </p>
    </div>
  )
}

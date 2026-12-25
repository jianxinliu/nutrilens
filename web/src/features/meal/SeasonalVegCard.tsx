/**
 * [INPUT]: 依赖 SeasonalVegetables、GlycemicIndex、AppCard/StatusBadge、AppIcon 与 meal.css
 * [OUTPUT]: 导出 SeasonalVegCard（饮食页当季蔬菜推荐卡，含反季菜识别提醒、点击速览营养与关联 GI、跳转百科）
 * [POS]: features/meal 的时令推荐组件，帮用户快速知道本月吃什么菜更应季、哪些是反季菜，以及对应营养与升糖指数
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useMemo, useState } from 'react'
import { GlycemicGrade, GlycemicIndex } from '../../core/engine/GlycemicIndex'
import {
  SeasonalVegetables,
  type FoodNameSample,
  type SeasonalVegetable,
} from '../../core/engine/SeasonalVegetables'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppCard, StatusBadge, StatusTone } from '../../ui/components/Components'

function giTone(grade: GlycemicGrade): StatusTone {
  if (grade.key === GlycemicGrade.LOW.key) return StatusTone.SUCCESS
  if (grade.key === GlycemicGrade.MEDIUM.key) return StatusTone.WARNING
  return StatusTone.DANGER
}

export interface SeasonalVegCardProps {
  now: number
  eatenFoods: readonly FoodNameSample[]
  needDarkVeg: boolean
  isLowCarb: boolean
  onOpenLibrary: (query?: string | null) => void
  onOpenGlycemic?: (query: string) => void
  embedded?: boolean
}

export function SeasonalVegCard({
  now,
  eatenFoods,
  needDarkVeg,
  isLowCarb,
  onOpenLibrary,
  onOpenGlycemic,
  embedded = false,
}: SeasonalVegCardProps) {
  const month = SeasonalVegetables.currentMonth(now)
  const season = SeasonalVegetables.seasonOfMonth(month)

  const eatenNames = useMemo(() => eatenFoods.map((f) => f.name), [eatenFoods])

  const recommendations = useMemo(
    () =>
      SeasonalVegetables.recommendForMeal({
        month,
        eatenNames,
        needDarkVeg,
        isLowCarb,
        limit: 5,
      }),
    [month, eatenNames, needDarkVeg, isLowCarb],
  )

  const offSeasonToday = useMemo(
    () => SeasonalVegetables.detectOffSeasonInFoods(eatenFoods, month),
    [eatenFoods, month],
  )

  const [selectedId, setSelectedId] = useState<string | null>(null)

  useEffect(() => {
    if (selectedId !== null && !recommendations.some((v) => v.id === selectedId)) {
      setSelectedId(null)
    }
  }, [selectedId, recommendations])

  const selectedVeg: SeasonalVegetable | null = useMemo(
    () => recommendations.find((v) => v.id === selectedId) ?? null,
    [recommendations, selectedId],
  )

  const selectedGi = selectedVeg ? SeasonalVegetables.resolveGlycemic(selectedVeg) : null

  const inner = (
    <div className={embedded ? 'meal-seasonal-embedded' : undefined}>
      <div className="meal-seasonal-card__head">
        <div className="meal-seasonal-card__title-wrap">
          <span className="meal-seasonal-card__icon" aria-hidden="true">
            <AppIcon name="sprout" size={16} />
          </span>
          <span className="meal-seasonal-card__title">{month} 月当季蔬菜</span>
          <StatusBadge text={`${season.shortLabel}正当时`} tone={StatusTone.SUCCESS} />
        </div>
        <button
          type="button"
          className="meal-seasonal-card__more nl-pressable"
          onClick={() => onOpenLibrary()}
        >
          查全部 ›
        </button>
      </div>

      <p className="meal-seasonal-card__sub">
        {needDarkVeg
          ? '今天蔬果偏少，优先挑这几样当季菜，更鲜嫩也少反季肠胃不适：'
          : `${season.summary}`}
      </p>

      {offSeasonToday.length > 0 && (
        <div className="meal-seasonal-offseason" role="note">
          <span className="meal-seasonal-offseason__badge">反季提醒</span>
          <div className="meal-seasonal-offseason__text">
            今日记录中的{' '}
            {offSeasonToday.map((veg, idx) => (
              <span key={veg.id}>
                {idx > 0 ? '、' : ''}
                <button
                  type="button"
                  className="meal-seasonal-offseason__link"
                  onClick={() => onOpenLibrary(veg.name)}
                >
                  {veg.name}（应季 {SeasonalVegetables.formatMonths(veg.months)}）
                </button>
              </span>
            ))}{' '}
            在 {month} 月属反季菜，如吃着偏凉或不舒服可换下方当季菜。
          </div>
        </div>
      )}

      <div className="meal-seasonal-chips" role="group" aria-label={`${month}月推荐当季蔬菜`}>
        {recommendations.map((veg) => {
          const gi = SeasonalVegetables.resolveGlycemic(veg)
          const active = selectedId === veg.id
          return (
            <button
              key={veg.id}
              type="button"
              aria-pressed={active}
              className={`meal-seasonal-chip nl-pressable${active ? ' is-selected' : ''}`}
              onClick={() => setSelectedId((cur) => (cur === veg.id ? null : veg.id))}
            >
              <img
                src={SeasonalVegetables.imageUrl(veg)}
                alt=""
                width={40}
                height={40}
                loading="lazy"
                decoding="async"
                className="meal-seasonal-chip__thumb"
              />
              <span className="meal-seasonal-chip__info">
                <span className="meal-seasonal-chip__top">
                  <span className="meal-seasonal-chip__name">{veg.name}</span>
                  <span className={`meal-seasonal-chip__gi meal-seasonal-chip__gi--${gi.grade.key}`}>
                    GI {GlycemicIndex.formatGi(gi.gi)}
                  </span>
                </span>
                <span className="meal-seasonal-chip__meta">
                  {veg.keyNutrients.slice(0, 2).join(' · ')}
                </span>
              </span>
            </button>
          )
        })}
      </div>

      {selectedVeg !== null && selectedGi !== null && (
        <div className="meal-seasonal-preview" role="region" aria-label={`${selectedVeg.name}速览`}>
          <div className="meal-seasonal-preview__head">
            <span className="meal-seasonal-preview__lead">
              <img
                src={SeasonalVegetables.imageUrl(selectedVeg)}
                alt=""
                width={44}
                height={44}
                decoding="async"
                className="meal-seasonal-preview__thumb"
              />
              <span className="meal-seasonal-preview__name">
                {selectedVeg.name}
                <span className="meal-seasonal-preview__months">
                  应季 {SeasonalVegetables.formatMonths(selectedVeg.months)}
                </span>
              </span>
            </span>
            <StatusBadge
              text={`GI ${GlycemicIndex.formatGi(selectedGi.gi)} · ${selectedGi.grade.label}`}
              tone={giTone(selectedGi.grade)}
            />
          </div>
          <p className="meal-seasonal-preview__body">
            <strong>营养：</strong>
            {selectedVeg.nutritionSummary}
          </p>
          <p className="meal-seasonal-preview__body">
            <strong>吃法：</strong>
            {selectedVeg.cookingTip}
          </p>
          <p className="meal-seasonal-preview__gi">{selectedGi.note}</p>
          <div className="meal-seasonal-preview__actions">
            {onOpenGlycemic && (
              <button
                type="button"
                className="meal-seasonal-preview__btn nl-pressable"
                onClick={() => onOpenGlycemic(selectedGi.queryText)}
              >
                {selectedGi.food !== null ? '看升糖指数 ›' : '看蔬菜 GI 参考 ›'}
              </button>
            )}
            <button
              type="button"
              className="meal-seasonal-preview__btn nl-pressable"
              onClick={() => onOpenLibrary(selectedVeg.name)}
            >
              看完整百科 ›
            </button>
          </div>
        </div>
      )}
    </div>
  )

  if (embedded) return inner
  return <AppCard className="meal-seasonal-card">{inner}</AppCard>
}

/**
 * [INPUT]: 依赖 MealFoodEntry、DietDimension/DietSchoolGap 与 mealModel 文案函数
 * [OUTPUT]: 导出 DietPlateChart、DietDimensionLegend、DietGapRow、DietDimensionRow、DietStatusDot
 * [POS]: 饮食模块的膳食结构可视化：按分类种类数的环图、十维图例色点、缺口行与周报完整维度行
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import type { MealFoodEntry } from '../../core/app/Navigation'
import type { DietDimension, DietStatus } from '../../core/engine/DietQuality'
import type { DietSchoolGap } from '../../core/engine/DietSchoolFit'
import { dietStatusLabel, dimensionShortLabel, foodKindCount, plateSegments } from './mealModel'

const PLATE_RADIUS = 46
const PLATE_STROKE = 14
const PLATE_CIRCUMFERENCE = 2 * Math.PI * PLATE_RADIUS
const PLATE_GAP = 3

export interface DietPlateChartProps {
  foods: readonly MealFoodEntry[]
}

/** 餐盘环图：扇区大小 = 该分类的食物种类数，中心 = 食物种类总数。 */
export function DietPlateChart({ foods }: DietPlateChartProps) {
  const segments = plateSegments(foods)
  const kinds = foodKindCount(foods)
  return (
    <div className="meal-plate">
      <div className="meal-plate__chart">
        <svg
          viewBox="0 0 120 120"
          role="img"
          aria-label={`膳食餐盘：${kinds} 种食物，分为 ${segments.length} 个分类`}
        >
          <circle className="meal-plate__track" cx="60" cy="60" r={PLATE_RADIUS} />
          {segments.map((segment) => {
            const raw = (segment.end - segment.start) * PLATE_CIRCUMFERENCE
            const gap = segments.length > 1 ? Math.min(PLATE_GAP, raw / 3) : 0
            const length = Math.max(raw - gap, 0.5)
            return (
              <circle
                key={segment.category}
                className="meal-plate__segment"
                data-category={segment.category}
                cx="60"
                cy="60"
                r={PLATE_RADIUS}
                strokeWidth={PLATE_STROKE}
                strokeDasharray={`${length} ${PLATE_CIRCUMFERENCE - length}`}
                strokeDashoffset={-segment.start * PLATE_CIRCUMFERENCE}
                transform="rotate(-90 60 60)"
              />
            )
          })}
          <text className="meal-plate__count" x="60" y="58" textAnchor="middle">
            {kinds}
          </text>
          <text className="meal-plate__unit" x="60" y="76" textAnchor="middle">
            种食物
          </text>
        </svg>
      </div>
      {segments.length > 0 && (
        <ul className="meal-plate__legend" aria-label="餐盘分类图例">
          {segments.map((segment) => (
            <li key={segment.category} className="meal-plate__legend-item">
              <span
                className="meal-plate__swatch"
                data-category={segment.category}
                aria-hidden="true"
              />
              <span className="meal-plate__legend-name">{segment.category}</span>
              <span className="meal-plate__legend-count">{segment.count}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

export function DietStatusDot({ status }: { status: DietStatus }) {
  return (
    <span
      className={`meal-dot meal-dot--${status.toLowerCase()}`}
      role="img"
      aria-label={dietStatusLabel(status)}
    />
  )
}

export interface DietDimensionLegendProps {
  dimensions: readonly DietDimension[]
  className?: string
}

/** 十维图例：色点 + 短标签，完整状态由 aria-label 与 title 提供。 */
export function DietDimensionLegend({ dimensions, className = '' }: DietDimensionLegendProps) {
  return (
    <ul className={`meal-dim-legend ${className}`} aria-label="膳食结构十维">
      {dimensions.map((dimension) => (
        <li
          key={dimension.id}
          className={`meal-dim-legend__item meal-dim-legend__item--${dimension.status.toLowerCase()}`}
          title={`${dimension.title} · ${dietStatusLabel(dimension.status)}`}
        >
          <DietStatusDot status={dimension.status} />
          <span>{dimensionShortLabel(dimension.id, dimension.title)}</span>
        </li>
      ))}
    </ul>
  )
}

export interface DietGapRowProps {
  dimension: DietDimension | DietSchoolGap
  eyebrow?: string
}

/** 缺口行：只对需补的维度写标题 + 一句补法。 */
export function DietGapRow({ dimension, eyebrow }: DietGapRowProps) {
  return (
    <li className={`meal-gap-row meal-gap-row--${dimension.status.toLowerCase()}`}>
      <p className="meal-gap-row__title">
        {eyebrow != null && <span className="meal-gap-row__eyebrow">{eyebrow}</span>}
        {dimension.title}
      </p>
      {dimension.advice.trim() !== '' && <p className="meal-gap-row__advice">{dimension.advice}</p>}
    </li>
  )
}

export interface DietDimensionRowProps {
  dimension: DietDimension
  showAdvice?: boolean
}

/** 周报展开后的单个维度：状态、依据与建议。 */
export function DietDimensionRow({ dimension, showAdvice = true }: DietDimensionRowProps) {
  return (
    <li className={`meal-dim-row meal-dim-row--${dimension.status.toLowerCase()}`}>
      <div className="meal-dim-row__head">
        <DietStatusDot status={dimension.status} />
        <span className="meal-dim-row__title">{dimension.title}</span>
        <span className="meal-dim-row__status">{dietStatusLabel(dimension.status)}</span>
      </div>
      <p className="meal-dim-row__detail">{dimension.detail}</p>
      {showAdvice && dimension.advice.trim() !== '' && (
        <p className="meal-dim-row__advice">{dimension.advice}</p>
      )}
    </li>
  )
}

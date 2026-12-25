/**
 * [INPUT]: 依赖 React、FoodFrequencyGuard 引擎、共享卡片与图标组件
 * [OUTPUT]: 导出 FoodFrequencyCard（常吃与重复频次守护卡，展示高频习惯提醒、单一重复轮换、安心多吃区与「哪些多吃无妨」展开指南）
 * [POS]: 饮食日页与周报页共用的核心反馈卡片，把「什么都可以偶尝，别过量别养成高频习惯」落到每天可见的界面上
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useState } from 'react'
import { FoodFrequencyGuard, type FoodFrequencyReport } from '../../core/engine/FoodFrequencyGuard'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppCard, StatusBadge, StatusTone } from '../../ui/components/Components'

export interface FoodFrequencyCardProps {
  report: FoodFrequencyReport
  compact?: boolean
}

export function FoodFrequencyCard({ report, compact = false }: FoodFrequencyCardProps) {
  const [guideOpen, setGuideOpen] = useState(false)
  const [allOpen, setAllOpen] = useState(false)
  const guides = FoodFrequencyGuard.generousGuides()
  const hasAlerts = report.habitAlerts.length > 0 || report.varietyAlerts.length > 0
  const isStarter = report.totalMeals < 2

  const shownHabits = compact && !allOpen ? report.habitAlerts.slice(0, 1) : report.habitAlerts
  const shownVariety = compact && !allOpen ? report.varietyAlerts.slice(0, 1) : report.varietyAlerts
  const hiddenCount =
    compact && !allOpen
      ? Math.max(0, report.habitAlerts.length - shownHabits.length) +
        Math.max(0, report.varietyAlerts.length - shownVariety.length)
      : 0

  return (
    <AppCard className="meal-freq-card">
      <div className="meal-freq-card__head">
        <div className="meal-freq-card__title-wrap">
          <h2 className="meal-freq-card__title">
            {isStarter ? '常吃守护' : report.headline}
          </h2>
          <p className="meal-freq-card__sub">
            {isStarter
              ? '偶尝无妨，别过量成习惯；记几餐自动提醒'
              : hasAlerts
                ? `近 ${Math.max(1, report.analyzedDays)} 天 · 偶尝无妨，拉疏频次更稳`
                : report.summary}
          </p>
        </div>
        <StatusBadge
          text={
            isStarter
              ? '安心指南'
              : report.habitAlerts.length > 0
                ? '留意频次'
                : hasAlerts
                  ? '建议轮换'
                  : '节奏稳'
          }
          tone={
            isStarter
              ? StatusTone.SUCCESS
              : report.habitAlerts.length > 0
                ? StatusTone.WARNING
                : hasAlerts
                  ? StatusTone.INFO
                  : StatusTone.SUCCESS
          }
        />
      </div>

      {shownHabits.length > 0 && (
        <ul className="meal-freq-list meal-freq-list--warn">
          {shownHabits.map((alert) => (
            <li key={alert.id} className="meal-freq-item">
              <p className="meal-freq-item__head">
                <AppIcon name="warning" size={14} />
                <span>{alert.headline}</span>
              </p>
              <p className="meal-freq-item__swap">{alert.swapTip}</p>
            </li>
          ))}
        </ul>
      )}

      {shownVariety.length > 0 && (
        <ul className="meal-freq-list meal-freq-list--info">
          {shownVariety.map((alert) => (
            <li key={alert.id} className="meal-freq-item">
              <p className="meal-freq-item__head">
                <AppIcon name="info" size={14} />
                <span>{alert.headline}</span>
              </p>
              <p className="meal-freq-item__swap">{alert.swapTip}</p>
            </li>
          ))}
        </ul>
      )}

      {hiddenCount > 0 && (
        <button
          type="button"
          className="meal-freq-more"
          onClick={() => setAllOpen(true)}
        >
          查看其余 {hiddenCount} 条频次提醒 ›
        </button>
      )}

      {report.generousHits.length > 0 && (
        <div className="meal-freq-pills" aria-label="常吃里的安心食材">
          {report.generousHits.slice(0, 4).map((item) => (
            <span key={item.key} className="meal-freq-pill">
              {item.name} · {item.mealCount}次
            </span>
          ))}
        </div>
      )}

      <button
        type="button"
        className="meal-freq-guide-toggle"
        aria-expanded={guideOpen}
        onClick={() => setGuideOpen((v) => !v)}
      >
        <span>哪些多吃一点没问题</span>
        <AppIcon name={guideOpen ? 'chevron-down' : 'chevron-right'} size={15} />
      </button>

      {guideOpen && (
        <ul className="meal-freq-guide-list">
          {guides.map((g) => (
            <li key={g.id} className="meal-freq-guide-item">
              <strong>{g.title}</strong>
              <span>{g.examples}</span>
              <span className="meal-freq-guide-item__bound">{g.boundary}</span>
            </li>
          ))}
        </ul>
      )}
    </AppCard>
  )
}

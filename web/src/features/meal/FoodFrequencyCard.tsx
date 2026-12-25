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
  const guides = FoodFrequencyGuard.generousGuides()
  const hasAlerts = report.habitAlerts.length > 0 || report.varietyAlerts.length > 0
  const isStarter = report.totalMeals < 2

  return (
    <AppCard className="meal-freq-card">
      <div className="meal-freq-card__head">
        <div>
          <p className="meal-eyebrow">
            {isStarter ? '常吃与频次守护 · 饮食原则' : `常吃与频次守护 · 近 ${Math.max(1, report.analyzedDays)} 天`}
          </p>
          <h2 className="meal-freq-card__title">{report.headline}</h2>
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

      <p className="meal-freq-card__summary">{report.summary}</p>

      {report.habitAlerts.length > 0 && (
        <div className="meal-freq-block meal-freq-block--warn">
          <p className="meal-freq-block__label">
            <AppIcon name="warning" size={14} />
            偶尝无妨，但别养成高频习惯
          </p>
          <ul className="meal-freq-list">
            {(compact ? report.habitAlerts.slice(0, 2) : report.habitAlerts).map((alert) => (
              <li key={alert.id} className="meal-freq-item">
                <p className="meal-freq-item__head">{alert.headline}</p>
                <p className="meal-freq-item__reason">{alert.reason}</p>
                <p className="meal-freq-item__swap">换着吃：{alert.swapTip}</p>
              </li>
            ))}
          </ul>
        </div>
      )}

      {report.varietyAlerts.length > 0 && (
        <div className="meal-freq-block meal-freq-block--info">
          <p className="meal-freq-block__label">
            <AppIcon name="info" size={14} />
            最近吃得比较单一，顺手换换花样
          </p>
          <ul className="meal-freq-list">
            {(compact ? report.varietyAlerts.slice(0, 2) : report.varietyAlerts).map((alert) => (
              <li key={alert.id} className="meal-freq-item">
                <p className="meal-freq-item__head">{alert.headline}</p>
                <p className="meal-freq-item__swap">{alert.swapTip}</p>
              </li>
            ))}
          </ul>
        </div>
      )}

      {report.generousHits.length > 0 && (
        <div className="meal-freq-generous">
          <p className="meal-freq-block__label meal-freq-block__label--good">
            <AppIcon name="check-circle" size={14} />
            常吃里的安心好食材（多吃一点没问题）
          </p>
          <div className="meal-freq-pills">
            {report.generousHits.map((item) => (
              <span key={item.key} className="meal-freq-pill">
                {item.name} · {item.mealCount}次
              </span>
            ))}
          </div>
        </div>
      )}

      <button
        type="button"
        className="meal-freq-guide-toggle"
        aria-expanded={guideOpen}
        onClick={() => setGuideOpen((v) => !v)}
      >
        <span>哪些东西平时多吃一点没问题？</span>
        <AppIcon name={guideOpen ? 'chevron-down' : 'chevron-right'} size={15} />
      </button>

      {guideOpen && (
        <ul className="meal-freq-guide-list">
          {guides.map((g) => (
            <li key={g.id} className="meal-freq-guide-item">
              <strong>{g.title}</strong>
              <span className="meal-freq-guide-item__ex">常见：{g.examples}</span>
              <span className="meal-freq-guide-item__why">{g.whyOk}</span>
              <span className="meal-freq-guide-item__bound">小边界：{g.boundary}</span>
            </li>
          ))}
        </ul>
      )}
    </AppCard>
  )
}

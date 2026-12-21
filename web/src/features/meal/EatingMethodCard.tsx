/**
 * [INPUT]: 依赖 EatingMethod 引擎、AppCard/StatusBadge、MealModal 与 AppIcon
 * [OUTPUT]: 导出 EatingWindowCard（今日进食窗口进度卡）与 EatingMethodSheet（16+8/14+10/12+12/戒夜宵/进餐顺序选择面板）
 * [POS]: features/meal 的进食方法组件，与「饮食流派」正交叠加，基于已有餐食时间自动统计窗口与空腹进度
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useState } from 'react'
import {
  EATING_METHODS,
  EatingMethod,
  type EatingDayEvaluation,
  type EatingMethodId,
} from '../../core/engine/EatingMethod'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppCard, PrimaryButton, StatusBadge, StatusTone } from '../../ui/components/Components'
import { MealModal } from './MealModal'

const START_HOUR_PRESETS: Record<string, readonly number[]> = {
  tre_16_8: [9, 10, 11, 12],
  tre_14_10: [8, 9, 10],
  tre_12_12: [7, 8, 9],
}

function statusBadgeFor(ev: EatingDayEvaluation): { text: string; tone: StatusTone } {
  switch (ev.status) {
    case 'in_window':
      return { text: '窗口内', tone: StatusTone.INFO }
    case 'completed':
      return { text: '已达标', tone: StatusTone.SUCCESS }
    case 'over_window':
      return { text: '略超窗', tone: StatusTone.WARNING }
    case 'fasting':
      return { text: '空腹中', tone: StatusTone.NEUTRAL }
    default:
      return { text: ev.method.shortLabel, tone: StatusTone.NEUTRAL }
  }
}

export function EatingWindowCard({
  evaluation,
  onConfigure,
}: {
  evaluation: EatingDayEvaluation
  onConfigure: () => void
}) {
  if (evaluation.method.id === 'none') return null
  const badge = statusBadgeFor(evaluation)
  const pct = Math.round(Math.max(0, Math.min(1, evaluation.progress)) * 100)

  return (
    <AppCard className="meal-window-card" onClick={onConfigure} ariaLabel="今日进食窗口设置">
      <div className="meal-window-card__head">
        <div className="meal-window-card__title-wrap">
          <AppIcon name="clock" size={16} />
          <span className="meal-window-card__title">{evaluation.method.title}</span>
        </div>
        <StatusBadge text={badge.text} tone={badge.tone} />
      </div>
      <p className="meal-window-card__headline">{evaluation.headline}</p>
      <div className="meal-window-card__track" aria-hidden="true">
        <span
          className={`meal-window-card__fill meal-window-card__fill--${evaluation.status}`}
          style={{ width: `${pct}%` }}
        />
      </div>
      <p className="meal-window-card__detail">{evaluation.detail}</p>
    </AppCard>
  )
}

export function EatingMethodSheet({
  currentId,
  currentStartHour,
  hasRiskGroup,
  onSave,
  onClose,
}: {
  currentId: EatingMethodId
  currentStartHour: number
  hasRiskGroup: boolean
  onSave: (id: EatingMethodId, startHour: number) => void
  onClose: () => void
}) {
  const [selected, setSelected] = useState<EatingMethodId>(currentId)
  const [startHour, setStartHour] = useState<number>(currentStartHour)
  const spec = EatingMethod.spec(selected)
  const hourChoices = START_HOUR_PRESETS[selected] ?? []

  const selectMethod = (id: EatingMethodId) => {
    setSelected(id)
    const nextSpec = EatingMethod.spec(id)
    if (id !== currentId) setStartHour(nextSpec.defaultStartHour)
  }

  return (
    <MealModal title="进食方法与节律" variant="sheet" onClose={onClose}>
      <div className="meal-method-sheet">
        <div className="meal-method-sheet__scroll">
          <p className="meal-method-sheet__intro">
            「饮食流派」决定吃什么，「进食方法」决定什么时候吃，两者可自由叠加。
          </p>

          <div className="meal-method-list" role="radiogroup" aria-label="选择进食方法">
            {EATING_METHODS.map((item) => {
              const active = item.id === selected
              return (
                <button
                  key={item.id}
                  type="button"
                  role="radio"
                  aria-checked={active}
                  className={`meal-method-option${active ? ' is-selected' : ''}`}
                  onClick={() => selectMethod(item.id)}
                >
                  <span className="meal-method-option__top">
                    <span className="meal-method-option__title">{item.title}</span>
                    <span className="meal-method-option__tag">{item.shortLabel}</span>
                  </span>
                  <span className="meal-method-option__sub">{item.subtitle}</span>
                </button>
              )
            })}
          </div>

          {hourChoices.length > 0 && spec.windowHours !== null && (
            <div className="meal-method-hours">
              <span className="meal-method-hours__label">习惯进食窗口</span>
              <div className="meal-method-hours__chips">
                {hourChoices.map((h) => {
                  const label = EatingMethod.windowText(spec, h) ?? `${h}:00`
                  const active = startHour === h
                  return (
                    <button
                      key={h}
                      type="button"
                      className={`meal-method-chip${active ? ' is-selected' : ''}`}
                      aria-pressed={active}
                      onClick={() => setStartHour(h)}
                    >
                      {label}
                    </button>
                  )
                })}
              </div>
            </div>
          )}

          {spec.caution && (
            <p className={`meal-method-caution${hasRiskGroup && selected === 'tre_16_8' ? ' is-strong' : ''}`}>
              {hasRiskGroup && selected === 'tre_16_8'
                ? `根据你的健康记忆，建议谨慎尝试 16+8。${spec.caution}`
                : spec.caution}
            </p>
          )}
        </div>

        <div className="meal-method-sheet__footer">
          <PrimaryButton
            text="保存设置"
            onClick={() => {
              onSave(selected, startHour)
              onClose()
            }}
          />
        </div>
      </div>
    </MealModal>
  )
}

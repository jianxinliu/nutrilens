/**
 * [INPUT]: 依赖 EatingMethod 引擎、AppCard/StatusBadge、MealModal 与 AppIcon
 * [OUTPUT]: 导出 EatingWindowCard（今日进食窗口进度卡）与 EatingMethodSheet（16+8/14+10/12+12/戒夜宵/进餐顺序选择与自由时间配置面板）
 * [POS]: features/meal 的进食方法组件，与「饮食流派」正交叠加，基于已有餐食时间自动统计窗口与空腹进度
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useState } from 'react'
import {
  EATING_METHODS,
  EatingMethod,
  formatMinutes,
  parseTimeMinutes,
  type EatingDayEvaluation,
  type EatingMethodId,
} from '../../core/engine/EatingMethod'
import { AppIcon } from '../../ui/components/BrandIcons'
import { AppCard, PrimaryButton, StatusBadge, StatusTone } from '../../ui/components/Components'
import { MealModal } from './MealModal'

interface WindowPreset {
  startMinutes: number
  tag?: string
}

const WINDOW_PRESETS: Record<string, readonly WindowPreset[]> = {
  tre_16_8: [
    { startMinutes: 8 * 60, tag: '不吃晚餐' },
    { startMinutes: 9 * 60, tag: '早吃型' },
    { startMinutes: 10 * 60, tag: '均衡' },
    { startMinutes: 11 * 60, tag: '不吃早餐' },
    { startMinutes: 12 * 60, tag: '午晚两餐' },
  ],
  tre_14_10: [
    { startMinutes: 7 * 60 + 30, tag: '早收口' },
    { startMinutes: 8 * 60, tag: '早晚餐' },
    { startMinutes: 9 * 60, tag: '经典' },
    { startMinutes: 10 * 60, tag: '偏晚' },
  ],
  tre_12_12: [
    { startMinutes: 7 * 60 },
    { startMinutes: 8 * 60 },
    { startMinutes: 9 * 60 },
  ],
}

const CUTOFF_PRESETS: readonly number[] = [19 * 60, 20 * 60, 21 * 60, 21 * 60 + 30]
const DAY_MINUTES = 24 * 60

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
  currentStartMinutes,
  currentCutoffMinutes = 20 * 60,
  hasRiskGroup,
  onSave,
  onClose,
}: {
  currentId: EatingMethodId
  currentStartMinutes: number
  currentCutoffMinutes?: number
  hasRiskGroup: boolean
  onSave: (id: EatingMethodId, startMinutes: number, cutoffMinutes: number) => void
  onClose: () => void
}) {
  const [selected, setSelected] = useState<EatingMethodId>(currentId)
  const [startMinutes, setStartMinutes] = useState<number>(currentStartMinutes)
  const [cutoffMinutes, setCutoffMinutes] = useState<number>(currentCutoffMinutes)
  const spec = EatingMethod.spec(selected)
  const presets = WINDOW_PRESETS[selected] ?? []
  const previewPlan = EatingMethod.plan(
    { methodId: selected, startMinutes, cutoffMinutes },
    [],
    null,
  )

  const selectMethod = (id: EatingMethodId) => {
    setSelected(id)
    const nextSpec = EatingMethod.spec(id)
    if (id === currentId) {
      setStartMinutes(currentStartMinutes)
      setCutoffMinutes(currentCutoffMinutes)
    } else {
      setStartMinutes(nextSpec.defaultStartHour * 60)
      if (nextSpec.cutoffHour !== undefined) setCutoffMinutes(nextSpec.cutoffHour * 60)
    }
  }

  const shiftStart = (delta: number) => {
    setStartMinutes((prev) => ((prev + delta) % DAY_MINUTES + DAY_MINUTES) % DAY_MINUTES)
  }

  const onStartTimeChange = (raw: string) => {
    const parsed = parseTimeMinutes(raw)
    if (parsed !== null) setStartMinutes(parsed)
  }

  const onEndTimeChange = (raw: string) => {
    if (spec.windowHours === null) return
    const parsed = parseTimeMinutes(raw)
    if (parsed === null) return
    const nextStart = ((parsed - spec.windowHours * 60) % DAY_MINUTES + DAY_MINUTES) % DAY_MINUTES
    setStartMinutes(nextStart)
  }

  const shiftCutoff = (delta: number) => {
    setCutoffMinutes((prev) => EatingMethod.clampCutoffMinutes(prev + delta))
  }

  const onCutoffTimeChange = (raw: string) => {
    const parsed = parseTimeMinutes(raw)
    if (parsed !== null) setCutoffMinutes(EatingMethod.clampCutoffMinutes(parsed))
  }

  const endMinutes =
    spec.windowHours !== null ? (startMinutes + spec.windowHours * 60) % DAY_MINUTES : 0
  const crossesMidnight =
    spec.windowHours !== null && startMinutes + spec.windowHours * 60 >= DAY_MINUTES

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

          {spec.windowHours !== null && (
            <div className="meal-method-hours">
              <div className="meal-method-hours__head">
                <span className="meal-method-hours__label">自定义进食窗口（{spec.windowHours} 小时）</span>
                <div className="meal-method-steppers">
                  <button
                    type="button"
                    className="meal-method-step"
                    aria-label="窗口提前 30 分钟"
                    onClick={() => shiftStart(-30)}
                  >
                    −30分
                  </button>
                  <button
                    type="button"
                    className="meal-method-step"
                    aria-label="窗口推后 30 分钟"
                    onClick={() => shiftStart(30)}
                  >
                    +30分
                  </button>
                </div>
              </div>

              <div className="meal-method-custom-row">
                <label className="meal-picker meal-method-picker">
                  <span className="meal-picker__label">开始进食</span>
                  <span className="meal-picker__value">{formatMinutes(startMinutes)}</span>
                  <svg className="meal-picker__chevron" viewBox="0 0 12 8" aria-hidden="true">
                    <path d="M1.5 1.75 6 6.25l4.5-4.5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                  <input
                    type="time"
                    className="meal-picker__native"
                    aria-label="开始进食时间"
                    value={formatMinutes(startMinutes)}
                    onChange={(e) => onStartTimeChange(e.target.value)}
                  />
                </label>
                <span className="meal-method-time-arrow" aria-hidden="true">→</span>
                <label className="meal-picker meal-method-picker">
                  <span className="meal-picker__label">
                    结束关窗{crossesMidnight ? '（次日）' : ''}
                  </span>
                  <span className="meal-picker__value">{formatMinutes(endMinutes)}</span>
                  <svg className="meal-picker__chevron" viewBox="0 0 12 8" aria-hidden="true">
                    <path d="M1.5 1.75 6 6.25l4.5-4.5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                  <input
                    type="time"
                    className="meal-picker__native"
                    aria-label="结束关窗时间"
                    value={formatMinutes(endMinutes)}
                    onChange={(e) => onEndTimeChange(e.target.value)}
                  />
                </label>
              </div>

              {presets.length > 0 && (
                <>
                  <span className="meal-method-hours__sublabel">常用参考（点一下快速套用）</span>
                  <div className="meal-method-hours__chips">
                    {presets.map((preset) => {
                      const label = EatingMethod.windowTextMinutes(spec, preset.startMinutes) ?? formatMinutes(preset.startMinutes)
                      const active = startMinutes === preset.startMinutes
                      return (
                        <button
                          key={preset.startMinutes}
                          type="button"
                          className={`meal-method-chip${active ? ' is-selected' : ''}`}
                          aria-pressed={active}
                          onClick={() => setStartMinutes(preset.startMinutes)}
                        >
                          <span>{label}</span>
                          {preset.tag && <span className="meal-method-chip__tag">{preset.tag}</span>}
                        </button>
                      )
                    })}
                  </div>
                </>
              )}
            </div>
          )}

          {selected === 'no_late_snack' && (
            <div className="meal-method-hours">
              <div className="meal-method-hours__head">
                <span className="meal-method-hours__label">最晚进食时间</span>
                <div className="meal-method-steppers">
                  <button
                    type="button"
                    className="meal-method-step"
                    aria-label="提前 30 分钟"
                    onClick={() => shiftCutoff(-30)}
                  >
                    −30分
                  </button>
                  <button
                    type="button"
                    className="meal-method-step"
                    aria-label="推后 30 分钟"
                    onClick={() => shiftCutoff(30)}
                  >
                    +30分
                  </button>
                </div>
              </div>
              <label className="meal-picker meal-method-picker meal-method-picker--single">
                <span className="meal-picker__label">在此时间前结束进食</span>
                <span className="meal-picker__value">{formatMinutes(cutoffMinutes)}</span>
                <svg className="meal-picker__chevron" viewBox="0 0 12 8" aria-hidden="true">
                  <path d="M1.5 1.75 6 6.25l4.5-4.5" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" />
                </svg>
                <input
                  type="time"
                  className="meal-picker__native"
                  aria-label="最晚进食时间"
                  value={formatMinutes(cutoffMinutes)}
                  onChange={(e) => onCutoffTimeChange(e.target.value)}
                />
              </label>
              <div className="meal-method-hours__chips">
                {CUTOFF_PRESETS.map((min) => {
                  const active = cutoffMinutes === min
                  return (
                    <button
                      key={min}
                      type="button"
                      className={`meal-method-chip${active ? ' is-selected' : ''}`}
                      aria-pressed={active}
                      onClick={() => setCutoffMinutes(min)}
                    >
                      {formatMinutes(min)} 前
                    </button>
                  )
                })}
              </div>
            </div>
          )}

          {selected !== 'none' && (
            <div className="meal-method-preview" role="status">
              <p className="meal-method-preview__main">{previewPlan.scheduleSummary}</p>
              <p className="meal-method-preview__sub">
                AI 建议、下一餐提醒与规律评估会自动贴合此节奏，不再催促窗口外的餐次。
              </p>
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
              onSave(selected, startMinutes, cutoffMinutes)
              onClose()
            }}
          />
        </div>
      </div>
    </MealModal>
  )
}

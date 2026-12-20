/**
 * [INPUT]: 依赖 React 状态、AppContext、局部 ReferenceApp、通用卡片/按钮/顶栏组件、BodyMetrics 类型与 referenceUtils 的指标工具
 * [OUTPUT]: 导出零参数页面组件 BodyMetricScreenView，提供指标类型选择、数值录入与参考区间解读、历史记录与删除确认
 * [POS]: features/reference 的身体指标记录页，对应 Android BodyMetricScreen.kt；只负责展示与表单状态，读写全部经 AppModel
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useState } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppDivider,
  AppTopBar,
  EditorialNoteCard,
  PrimaryButton,
  SecondaryButton,
  SectionHeader,
} from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { BodyMetricKind } from '../../core/engine/BodyMetrics'
import type { ReferenceApp } from './ReferenceAppModel'
import { FilterChips, type FilterOption } from './ReferenceBits'
import {
  BODY_METRIC_KINDS,
  METRIC_NOTE_MAX,
  clampMetricNote,
  formatMetricAt,
  formatMetricReading,
  groupBodyMetrics,
  metricChange,
  metricHint,
  metricInputError,
  metricInterpretation,
  metricLabel,
  metricSecondFieldLabel,
  metricValueFieldLabel,
  parseDecimal,
  parseMetricInput,
  sanitizeDecimalInput,
} from './referenceUtils'
import './reference.css'

const KIND_OPTIONS: FilterOption[] = BODY_METRIC_KINDS.map((kind) => ({
  key: kind,
  label: metricLabel(kind),
}))

/**
 * 身体指标：记录体重、腰围、血压、血糖、尿酸并给出参考区间解读。
 * 解读只是常见成人参考，异常文案引导复测和咨询医生，不做诊断。
 */
export function BodyMetricScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const [kind, setKind] = useState<BodyMetricKind>(BodyMetricKind.WEIGHT)
  const [valueText, setValueText] = useState('')
  const [secondText, setSecondText] = useState('')
  const [note, setNote] = useState('')
  const [submitAttempted, setSubmitAttempted] = useState(false)
  const [confirmId, setConfirmId] = useState<number | null>(null)

  const isBloodPressure = kind === BodyMetricKind.BLOOD_PRESSURE
  const groups = groupBodyMetrics(app.bodyMetrics)

  const liveError = metricInputError(kind, valueText, secondText)
  const emptyValueError = submitAttempted && valueText.trim() === '' ? '请输入大于 0 的数值' : null
  const errorText = liveError ?? emptyValueError
  const valueInvalid =
    (valueText.trim() !== '' && parseDecimal(valueText) === null) ||
    (submitAttempted && valueText.trim() === '')
  const secondInvalid =
    isBloodPressure && secondText.trim() !== '' && parseDecimal(secondText) === null

  function selectKind(key: string): void {
    const picked = BODY_METRIC_KINDS.find((item) => item === key)
    if (!picked) return
    setKind(picked)
    // 不同指标的量和单位不同，换类型时清掉旧数值，避免把血压值当体重保存。
    setValueText('')
    setSecondText('')
    setSubmitAttempted(false)
  }

  function save(): void {
    const parsed = parseMetricInput(kind, valueText, secondText)
    if (parsed === null) {
      setSubmitAttempted(true)
      return
    }
    app.addBodyMetric(kind, parsed.value, parsed.second, Date.now(), clampMetricNote(note.trim()))
    setValueText('')
    setSecondText('')
    setNote('')
    setSubmitAttempted(false)
  }

  return (
    <main className="ref-page">
      <AppTopBar
        title="身体指标"
        subtitle="体重、腰围、血压、血糖、尿酸"
        onBack={() => {
          app.back()
        }}
      />

      <EditorialNoteCard>
        <p className="ref-note__text">
          只记录你自己测到的数：异常先安静休息后复测，持续异常再带着记录咨询医生。这里不做诊断。
        </p>
      </EditorialNoteCard>

      <AppCard className="ref-card">
        <div className="ref-form">
          <h2 className="ref-card-title">记一次</h2>

          <FilterChips
            options={KIND_OPTIONS}
            selectedKey={kind}
            onSelect={selectKind}
            ariaLabel="选择身体指标类型"
          />

          <div className={isBloodPressure ? 'ref-field-row' : 'ref-field-row ref-field-row--single'}>
            <div className="ref-field">
              <label className="ref-field__label" htmlFor="body-metric-value">
                {metricValueFieldLabel(kind)}
              </label>
              <input
                id="body-metric-value"
                className="ref-input"
                type="text"
                inputMode="decimal"
                autoComplete="off"
                value={valueText}
                placeholder={isBloodPressure ? '如 120' : '如 65.5'}
                aria-invalid={valueInvalid ? true : undefined}
                aria-describedby={errorText !== null ? 'body-metric-error' : undefined}
                onChange={(event) => {
                  setValueText(sanitizeDecimalInput(event.target.value))
                  setSubmitAttempted(false)
                }}
              />
            </div>

            {isBloodPressure && (
              <div className="ref-field">
                <label className="ref-field__label" htmlFor="body-metric-second">
                  {metricSecondFieldLabel(kind)}
                </label>
                <input
                  id="body-metric-second"
                  className="ref-input"
                  type="text"
                  inputMode="decimal"
                  autoComplete="off"
                  value={secondText}
                  placeholder="如 80"
                  aria-invalid={secondInvalid ? true : undefined}
                  aria-describedby={errorText !== null ? 'body-metric-error' : undefined}
                  onChange={(event) => {
                    setSecondText(sanitizeDecimalInput(event.target.value))
                    setSubmitAttempted(false)
                  }}
                />
              </div>
            )}
          </div>

          <div className="ref-field">
            <label className="ref-field__label" htmlFor="body-metric-note">
              备注（选填）
            </label>
            <input
              id="body-metric-note"
              className="ref-input"
              type="text"
              autoComplete="off"
              value={note}
              maxLength={METRIC_NOTE_MAX}
              placeholder="例如：晨起空腹"
              onChange={(event) => setNote(clampMetricNote(event.target.value))}
            />
          </div>

          <p className="ref-hint">{metricHint(kind)}</p>

          {errorText !== null && (
            <p className="ref-error" id="body-metric-error" role="alert">
              {errorText}
            </p>
          )}

          <PrimaryButton text="保存这一次" onClick={save} />
        </div>
      </AppCard>

      <SectionHeader title="最近的记录" />

      {groups.length === 0 ? (
        <p className="ref-empty-text">
          还没有记录。体重和腰围每周同一时间量一次就够；血压血糖按医生说的频次记。
        </p>
      ) : (
        groups.map((group) => {
          const latest = group.items[0]
          const previous = group.items[1] ?? null
          const change = metricChange(group.kind, latest, previous)
          return (
            <AppCard key={group.kind} className="ref-history-card">
              <div className="ref-history-head">
                <span className="ref-history-label">{metricLabel(group.kind)}</span>
                <span className="ref-history-value">
                  {formatMetricReading(group.kind, latest.value, latest.second)}
                </span>
              </div>
              <p className="ref-history-interpret">{metricInterpretation(group.kind, latest)}</p>
              {change !== null && <p className="ref-history-change">{change}</p>}

              <AppDivider />

              <ul className="ref-history-rows">
                {group.items.slice(0, 5).map((row) => {
                  const confirming = confirmId === row.id
                  return (
                    <li key={row.id} className="ref-history-item">
                      <div className="ref-history-row">
                        <div className="ref-history-row__main">
                          <div className="ref-history-row__top">
                            <span className="ref-history-time">{formatMetricAt(row.at)}</span>
                            <span className="ref-history-reading">
                              {formatMetricReading(group.kind, row.value, row.second)}
                            </span>
                          </div>
                          {row.note.trim() !== '' && <span className="ref-history-note">{row.note}</span>}
                        </div>
                        <button
                          type="button"
                          className="ref-icon-button"
                          aria-label={`删除 ${formatMetricAt(row.at)} 的${metricLabel(group.kind)}记录`}
                          aria-expanded={confirming}
                          onClick={() => setConfirmId((current) => (current === row.id ? null : row.id))}
                        >
                          <AppIcon name="trash" size={18} />
                        </button>
                      </div>

                      {confirming && (
                        <div className="ref-confirm" role="group" aria-label="确认删除记录">
                          <p className="ref-confirm__text">删除这条记录？删除后不可恢复。</p>
                          <div className="ref-confirm__actions">
                            <SecondaryButton text="取消" onClick={() => setConfirmId(null)} />
                            <SecondaryButton
                              text="确认删除"
                              className="ref-danger-button"
                              onClick={() => {
                                app.deleteBodyMetric(row.id)
                                setConfirmId(null)
                              }}
                            />
                          </div>
                        </div>
                      )}
                    </li>
                  )
                })}
              </ul>
            </AppCard>
          )
        })
      )}

      {groups.length > 0 && (
        <p className="ref-hint">参考范围只是常见成人标准，儿童、孕期、患病期间以医生给出的目标为准。</p>
      )}
    </main>
  )
}

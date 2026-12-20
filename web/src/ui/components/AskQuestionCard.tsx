/* [INPUT]: 依赖 core/ai/AskQuestion 的 AskRequest/AskQuestion，以及 ./Components、./VisualEffects 与 ./components.css */
/* [OUTPUT]: 导出 AskQuestionCard、AskQuestionCardProps；分步呈现结构化问题并回调答案 Map */
/* [POS]: ui/components 的问答卡片，对应 Android ui/AskQuestionCard.kt；承载单选、多选、滑块与自填输入 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { useState, type CSSProperties } from 'react'
import type { AskQuestion, AskRequest } from '../../core/ai/AskQuestion'
import { AppIcon } from './BrandIcons'
import { AppCard, PrimaryButton } from './Components'
import { AuroraThinkingOrb } from './VisualEffects'
import './components.css'

export interface AskQuestionCardProps {
  ask: AskRequest
  onSubmit: (answers: Map<string, string>) => void
  onSkip: () => void
  className?: string
}

interface AskState {
  toolCallId: string
  index: number
  answers: Map<string, string>
}

function freshState(toolCallId: string): AskState {
  return { toolCallId, index: 0, answers: new Map() }
}

interface QuestionBlockProps {
  question: AskQuestion
  value: string | undefined
  onChange: (value: string) => void
}

function textInput(
  value: string,
  onChange: (value: string) => void,
  placeholder: string,
  ariaLabel: string,
) {
  return (
    <input
      type="text"
      className="nl-ask__input"
      value={value}
      onChange={(event) => onChange(event.target.value)}
      placeholder={placeholder}
      aria-label={ariaLabel}
    />
  )
}

function QuestionBlock({ question, value, onChange }: QuestionBlockProps) {
  const hint = question.hint.trim()

  if (question.type === 'multi') {
    const selectedItems = (value ?? '').split('、').filter((item) => item !== '')
    return (
      <div className="nl-question">
        <p className="nl-question__title">{question.title}</p>
        {hint !== '' && <p className="nl-question__hint">{question.hint}</p>}
        <div className="nl-ask__chips" role="group" aria-label={question.title}>
          {question.options.map((option) => {
            const selected = selectedItems.includes(option)
            return (
              <button
                key={option}
                type="button"
                className={`nl-ask__chip nl-pressable${selected ? ' is-selected' : ''}`}
                aria-pressed={selected}
                onClick={() => {
                  const current = (value ?? '').split('、').filter((item) => item !== '')
                  const next = selected
                    ? current.filter((item) => item !== option)
                    : [...current, option]
                  onChange(next.join('、'))
                }}
              >
                {selected && (
                  <span className="nl-ask__chip-check" aria-hidden="true">
                    <AppIcon name="check" size={13} strokeWidth={2} />
                  </span>
                )}
                <span>{option}</span>
              </button>
            )
          })}
        </div>
      </div>
    )
  }

  if (question.type === 'text') {
    return (
      <div className="nl-question">
        <p className="nl-question__title">{question.title}</p>
        {hint !== '' && <p className="nl-question__hint">{question.hint}</p>}
        {textInput(
          value ?? '',
          onChange,
          hint !== '' ? question.hint : '写在这里，例如常吃什么、口味偏好',
          question.title,
        )}
      </div>
    )
  }

  if (question.type === 'scale') {
    const safeStep = question.step > 0 ? question.step : 1
    const raw = value == null || value.trim() === '' ? Number.NaN : Number(value)
    const current = Number.isFinite(raw) ? raw : (question.min + question.max) / 2
    const rangeMin = Math.min(question.min, question.max)
    const rangeMax = Math.max(question.min, question.max)
    const sliderValue = Math.min(Math.max(current, rangeMin), rangeMax)
    const steps = Math.max((question.max - question.min) / safeStep, 1)
    const unit = question.unit.trim() !== '' ? ` ${question.unit}` : ''
    const progress =
      rangeMax === rangeMin
        ? 0
        : ((sliderValue - rangeMin) / (rangeMax - rangeMin)) * 100

    return (
      <div className="nl-question nl-question--scale">
        <p className="nl-question__title">{question.title}</p>
        {hint !== '' && <p className="nl-question__hint">{question.hint}</p>}
        <div className="nl-ask__scale">
          <div className="nl-ask__scale-head">
            <span className="nl-ask__scale-value">
              {Math.round(current)}
              {unit}
            </span>
            <span className="nl-ask__scale-range-label">
              {question.min}–{question.max}
            </span>
          </div>
          <input
            type="range"
            className="nl-ask__scale-range"
            min={question.min}
            max={question.max}
            step={safeStep}
            value={sliderValue}
            aria-label={question.title}
            aria-valuetext={`${Math.round(current)}${unit}`}
            style={{ '--nl-range-progress': `${progress}%` } as CSSProperties}
            onChange={(event) => {
              const next = Number(event.target.value)
              if (!Number.isFinite(next)) return
              const snapped =
                question.min + Math.round((next - question.min) / safeStep) * safeStep
              const clamped = Math.min(Math.max(snapped, rangeMin), rangeMax)
              onChange(String(Number(clamped.toPrecision(12))))
            }}
          />
          <div className="nl-ask__scale-steps" aria-hidden="true">
            {Array.from({ length: Math.max(Math.floor(steps), 1) + 1 }, (_, index) => (
              <span key={index} />
            ))}
          </div>
        </div>
      </div>
    )
  }

  const customValue =
    value != null && !question.options.includes(value) ? value : ''
  return (
    <div className="nl-question">
      <p className="nl-question__title">{question.title}</p>
      {hint !== '' && <p className="nl-question__hint">{question.hint}</p>}
      <div className="nl-question__options" role="radiogroup" aria-label={question.title}>
        {question.options.map((option) => {
          const selected = value === option
          return (
            <button
              key={option}
              type="button"
              role="radio"
              aria-checked={selected}
              className={`nl-ask__option nl-pressable${selected ? ' is-selected' : ''}`}
              onClick={() => onChange(option)}
            >
              <span className="nl-ask__radio" aria-hidden="true">
                {selected && <AppIcon name="check" size={12} strokeWidth={2.4} />}
              </span>
              <span className="nl-ask__option-label">{option}</span>
            </button>
          )
        })}
        {textInput(customValue, onChange, '都不合适？自己写', '都不合适？自己写')}
      </div>
    </div>
  )
}

/**
 * 一次只展示一个问题，答案按 toolCallId 隔离；多题时提供进度与返回上一题。
 */
export function AskQuestionCard({
  ask,
  onSubmit,
  onSkip,
  className,
}: AskQuestionCardProps) {
  const [stored, setStored] = useState<AskState>(() => freshState(ask.toolCallId))
  const active = stored.toolCallId === ask.toolCallId ? stored : freshState(ask.toolCallId)
  const total = ask.questions.length
  if (total === 0) return null

  const current = Math.min(Math.max(active.index, 0), total - 1)
  const last = current === total - 1
  const question = ask.questions[current]
  const value = active.answers.get(question.id)

  const updateAnswers = (updater: (answers: Map<string, string>) => void) => {
    setStored((previous) => {
      const base = previous.toolCallId === ask.toolCallId ? previous : freshState(ask.toolCallId)
      const answers = new Map(base.answers)
      updater(answers)
      return { ...base, answers }
    })
  }

  const goBack = () => {
    setStored({ ...active, index: current - 1 })
  }

  const goNext = () => {
    if (last) {
      onSubmit(new Map(active.answers))
    } else {
      setStored({ ...active, index: current + 1 })
    }
  }

  return (
    <AppCard
      className={['nl-ask', className].filter(Boolean).join(' ')}
      containerColor="var(--brand-soft)"
      accentGradientBorder
      contentPadding="var(--space-md)"
    >
      <div className="nl-ask__header">
        <AuroraThinkingOrb size={18} />
        <h3 className="nl-ask__title">{total > 1 ? '想先确认几件事' : '想先确认一件事'}</h3>
        {total > 1 && (
          <span className="nl-ask__count" aria-live="polite">
            {current + 1} / {total}
          </span>
        )}
      </div>
      <p className="nl-ask__hint">点选即可，我按这个给建议</p>
      {total > 1 && (
        <div className="nl-ask__progress" aria-hidden="true">
          {ask.questions.map((item, index) => (
            <span key={item.id} className={index <= current ? 'is-active' : ''} />
          ))}
        </div>
      )}
      <div className="nl-ask__body">
        <QuestionBlock
          key={question.id}
          question={question}
          value={value}
          onChange={(next) => updateAnswers((answers) => answers.set(question.id, next))}
        />
      </div>
      <div className="nl-ask__footer">
        {total > 1 && current > 0 && (
          <button
            type="button"
            className="nl-text-button nl-ask__prev nl-pressable"
            onClick={goBack}
          >
            上一个
          </button>
        )}
        <PrimaryButton
          text={last ? '提交' : '下一个'}
          onClick={goNext}
          className="nl-ask__primary"
        />
        <button
          type="button"
          className="nl-text-button nl-ask__skip nl-pressable"
          onClick={onSkip}
        >
          跳过
        </button>
      </div>
    </AppCard>
  )
}

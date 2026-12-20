/**
 * [INPUT]: AskRequest（模型发起的 1–3 个结构化问题）与提交/跳过回调。
 * [OUTPUT]: 内联提问卡片：单选整行、多选标签、滑块、自由输入；多题一步一题（进度 N/M + 上一个/下一个）。
 * [POS]: web/src/features/consult/AskQuestionCard.tsx — 对齐 Android ui/AskQuestionCard.kt；main 合入 ui-kit 版本后替换。
 * [PROTOCOL]: 提交时把 {问题 id: 答案文本} 交给 app.submitAskAnswers；跳过调 app.skipAsk。
 */
import { useEffect, useState } from 'react'
import type { AskQuestion, AskRequest } from '../../core/ai/AskQuestion'
import { AppCard, PrimaryButton } from '../../ui/components/Components'

export interface AskQuestionCardProps {
  ask: AskRequest
  onSubmit: (answers: Record<string, string>) => void
  onSkip: () => void
}

function splitMulti(value: string | undefined): string[] {
  if (!value) return []
  return value.split('、').filter((v) => v.trim() !== '')
}

function ScaleQuestion({ q, value, onChange }: { q: AskQuestion; value: string | undefined; onChange: (v: string) => void }) {
  const step = q.step > 0 ? q.step : 1
  const raw = value !== undefined && value.trim() !== '' ? Number(value) : (q.min + q.max) / 2
  const current = Number.isFinite(raw) ? raw : (q.min + q.max) / 2
  const onChangeValue = (v: number) => {
    const snapped = q.min + Math.round((v - q.min) / step) * step
    const clamped = Math.min(q.max, Math.max(q.min, snapped))
    onChange(String(clamped))
  }
  return (
    <div className="ask-scale">
      <div className="ask-scale__head">
        <span className="ask-scale__value">
          {Math.round(current)}
          {q.unit.trim() !== '' ? ` ${q.unit}` : ''}
        </span>
        <span className="ask-scale__range">
          {q.min}–{q.max}
        </span>
      </div>
      <input
        className="ask-slider"
        type="range"
        aria-label={q.title}
        min={q.min}
        max={q.max}
        step={step}
        value={current}
        onChange={(e) => onChangeValue(Number(e.currentTarget.value))}
      />
    </div>
  )
}

function QuestionBlock({ q, value, onChange }: { q: AskQuestion; value: string | undefined; onChange: (v: string) => void }) {
  return (
    <div className="ask-question">
      <div className="ask-question__title">{q.title}</div>
      {q.hint.trim() !== '' && <div className="ask-question__hint">{q.hint}</div>}
      {q.type === 'multi' ? (
        <div className="ask-chips">
          {q.options.map((opt) => {
            const selected = splitMulti(value).includes(opt)
            return (
              <button
                key={opt}
                type="button"
                className={`ask-chip${selected ? ' is-selected' : ''}`}
                aria-pressed={selected}
                onClick={() => {
                  const cur = splitMulti(value)
                  const next = selected ? cur.filter((v) => v !== opt) : [...cur, opt]
                  onChange(next.join('、'))
                }}
              >
                {selected && (
                  <span className="ask-chip__check" aria-hidden="true">
                    ✓
                  </span>
                )}
                {opt}
              </button>
            )
          })}
        </div>
      ) : q.type === 'text' ? (
        <textarea
          className="ask-input"
          rows={2}
          aria-label={q.title}
          value={value ?? ''}
          placeholder={q.hint.trim() !== '' ? q.hint : '写在这里，例如常吃什么、口味偏好'}
          onChange={(e) => onChange(e.currentTarget.value)}
        />
      ) : q.type === 'scale' ? (
        <ScaleQuestion q={q} value={value} onChange={onChange} />
      ) : (
        <div className="ask-options">
          {q.options.map((opt) => {
            const selected = value === opt
            return (
              <button
                key={opt}
                type="button"
                role="radio"
                aria-checked={selected}
                className={`ask-option${selected ? ' is-selected' : ''}`}
                onClick={() => onChange(opt)}
              >
                <span className="ask-option__radio" aria-hidden="true">
                  {selected ? '✓' : ''}
                </span>
                <span className="ask-option__text">{opt}</span>
              </button>
            )
          })}
          <textarea
            className="ask-input"
            rows={2}
            aria-label={`其他：${q.title}`}
            value={value !== undefined && !q.options.includes(value) ? value : ''}
            placeholder="都不合适？自己写"
            onChange={(e) => onChange(e.currentTarget.value)}
          />
        </div>
      )}
    </div>
  )
}

export function AskQuestionCard({ ask, onSubmit, onSkip }: AskQuestionCardProps) {
  const [answers, setAnswers] = useState<Record<string, string>>({})
  const [index, setIndex] = useState(0)

  // 工具调用换了一轮就清空草稿与进度；key 也会变，这里是额外兜底。
  useEffect(() => {
    setAnswers({})
    setIndex(0)
  }, [ask.toolCallId])

  const total = ask.questions.length
  if (total === 0) return null
  const current = Math.min(Math.max(0, index), total - 1)
  const q = ask.questions[current]!
  const last = current === total - 1

  return (
    <AppCard containerColor="var(--brand-soft)" accentGradientBorder contentPadding="12px" className="ask-card">
      <div className="ask-card__head">
        <span className="consult-orb consult-orb--small" aria-hidden="true" />
        <span className="ask-card__title">{total > 1 ? '想先确认几件事' : '想先确认一件事'}</span>
        {total > 1 && (
          <span className="ask-card__progress-text">
            {current + 1} / {total}
          </span>
        )}
      </div>
      <div className="ask-card__sub">点选即可，我按这个给建议</div>
      {total > 1 && (
        <div className="ask-progress" aria-hidden="true">
          {ask.questions.map((_, i) => (
            <span key={i} className={`ask-progress__seg${i <= current ? ' is-active' : ''}`} />
          ))}
        </div>
      )}
      <QuestionBlock q={q} value={answers[q.id]} onChange={(v) => setAnswers((prev) => ({ ...prev, [q.id]: v }))} />
      <div className="ask-card__footer">
        {total > 1 && current > 0 && (
          <button type="button" className="consult-text-button" onClick={() => setIndex(current - 1)}>
            上一个
          </button>
        )}
        <PrimaryButton
          text={last ? '提交' : '下一个'}
          className="ask-card__next"
          onClick={() => {
            if (last) onSubmit(answers)
            else setIndex(current + 1)
          }}
        />
        <button type="button" className="consult-text-button" onClick={onSkip}>
          跳过
        </button>
      </div>
    </AppCard>
  )
}

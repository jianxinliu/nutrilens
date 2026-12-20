/**
 * [INPUT]: 保存与忽略回调（答案 key: age/sex/goal/diet/allergy，值为「、」分隔的选项）。
 * [OUTPUT]: 首次咨询的「先认识一下你？」卡片：5 个问题、可收起、可跳过；对齐 Android ui/ProfileIntroCard.kt。
 * [POS]: web/src/features/consult/ProfileIntroCard.tsx — 局部实现；main 合入 ui-kit 版本后替换。
 * [PROTOCOL]: 保存调 app.saveProfileIntro(answers)，忽略调 app.dismissProfileIntro()。
 */
import { useState } from 'react'
import { AppCard, PrimaryButton } from '../../ui/components/Components'

interface IntroQuestion {
  key: string
  title: string
  options: string[]
  multi?: boolean
}

export const INTRO_QUESTIONS: IntroQuestion[] = [
  { key: 'age', title: '年龄段', options: ['18 岁以下', '18–29', '30–44', '45–59', '60 岁以上'] },
  { key: 'sex', title: '性别', options: ['女性', '男性', '不便透露'] },
  { key: 'goal', title: '现在最想达成的', options: ['减脂', '维持体重', '增肌', '控糖控盐'] },
  { key: 'diet', title: '饮食上的习惯', options: ['素食', '不吃猪肉', '不吃海鲜', '不吃辣', '无忌口'], multi: true },
  { key: 'allergy', title: '需要避开的食物', options: ['无', '花生坚果', '牛奶', '鸡蛋', '海鲜', '含麸质'], multi: true },
]

const NONE_OPTIONS = new Set(['无忌口', '无'])

export interface ProfileIntroCardProps {
  onSave: (answers: Record<string, string>) => void
  onDismiss: () => void
}

export function ProfileIntroCard({ onSave, onDismiss }: ProfileIntroCardProps) {
  const [answers, setAnswers] = useState<Record<string, string[]>>({})
  const [expanded, setExpanded] = useState(true)

  const toggle = (q: IntroQuestion, opt: string) => {
    setAnswers((prev) => {
      const cur = prev[q.key] ?? []
      if (!q.multi) return { ...prev, [q.key]: [opt] }
      if (NONE_OPTIONS.has(opt)) return { ...prev, [q.key]: [opt] }
      const next = cur.filter((v) => !NONE_OPTIONS.has(v))
      return { ...prev, [q.key]: next.includes(opt) ? next.filter((v) => v !== opt) : [...next, opt] }
    })
  }

  return (
    <AppCard containerColor="var(--brand-soft)" accentGradientBorder contentPadding="14px" className="intro-card">
      <div className="intro-card__title">先认识一下你？</div>
      <p className="intro-card__body">
        告诉我几件小事，之后给建议就不用再问年龄、忌口这些啦。都可以跳过，答案只存在这台手机上。
      </p>
      <button
        type="button"
        className="intro-card__toggle"
        aria-expanded={expanded}
        onClick={() => setExpanded((v) => !v)}
      >
        {expanded ? '收起' : '展开填写（5 个问题）'}
      </button>
      {expanded ? (
        <>
          {INTRO_QUESTIONS.map((q) => {
            const selected = answers[q.key] ?? []
            return (
              <div className="intro-question" key={q.key}>
                <div className="intro-question__title">{q.title}</div>
                <div className="intro-question__options">
                  {q.options.map((opt) => {
                    const isOn = selected.includes(opt)
                    return (
                      <button
                        key={opt}
                        type="button"
                        className={`intro-chip${isOn ? ' is-selected' : ''}`}
                        aria-pressed={isOn}
                        onClick={() => toggle(q, opt)}
                      >
                        {opt}
                      </button>
                    )
                  })}
                </div>
              </div>
            )
          })}
          <div className="intro-card__footer">
            <PrimaryButton
              text="记下来"
              className="intro-card__save"
              onClick={() => {
                const out: Record<string, string> = {}
                for (const [key, values] of Object.entries(answers)) {
                  if (values.length > 0) out[key] = values.join('、')
                }
                onSave(out)
              }}
            />
            <button type="button" className="consult-text-button" onClick={onDismiss}>
              以后再说
            </button>
          </div>
        </>
      ) : (
        <button type="button" className="consult-text-button intro-card__dismiss" onClick={onDismiss}>
          以后再说
        </button>
      )}
    </AppCard>
  )
}

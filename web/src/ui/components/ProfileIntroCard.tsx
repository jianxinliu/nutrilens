/* [INPUT]: 依赖 React 状态与 ./Components 的 AppCard/PrimaryButton 及 ./components.css 的档案卡样式 */
/* [OUTPUT]: 导出 ProfileIntroCard、ProfileIntroCardProps；收集年龄段/性别/目标/饮食与忌口并回调答案 Map */
/* [POS]: ui/components 的咨询首次认识卡，对应 Android ui/ProfileIntroCard.kt；答案由调用方写入本地记忆 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { useState } from 'react'
import { AppCard, PrimaryButton } from './Components'
import './components.css'

interface IntroQuestion {
  key: string
  title: string
  options: string[]
  multi: boolean
}

const INTRO_QUESTIONS: IntroQuestion[] = [
  {
    key: 'age',
    title: '年龄段',
    options: ['18 岁以下', '18–29', '30–44', '45–59', '60 岁以上'],
    multi: false,
  },
  { key: 'sex', title: '性别', options: ['女性', '男性', '不便透露'], multi: false },
  {
    key: 'goal',
    title: '现在最想达成的',
    options: ['减脂', '维持体重', '增肌', '控糖控盐'],
    multi: false,
  },
  {
    key: 'diet',
    title: '饮食上的习惯',
    options: ['素食', '不吃猪肉', '不吃海鲜', '不吃辣', '无忌口'],
    multi: true,
  },
  {
    key: 'allergy',
    title: '需要避开的食物',
    options: ['无', '花生坚果', '牛奶', '鸡蛋', '海鲜', '含麸质'],
    multi: true,
  },
]

export interface ProfileIntroCardProps {
  initialNickname?: string
  onSave: (answers: Map<string, string>) => void
  onDismiss: () => void
  className?: string
}

function toggleOption(
  current: string[],
  option: string,
  multi: boolean,
): string[] {
  if (!multi) return [option]
  if (option === '无忌口' || option === '无') return [option]
  const withoutNone = current.filter((item) => item !== '无忌口' && item !== '无')
  return withoutNone.includes(option)
    ? withoutNone.filter((item) => item !== option)
    : [...withoutNone, option]
}

/**
 * 首次进入咨询时的一次性问答：先问怎么称呼，再收集基本画像；默认展开、随时可收起或跳过。
 */
export function ProfileIntroCard({
  initialNickname = '',
  onSave,
  onDismiss,
  className,
}: ProfileIntroCardProps) {
  const [nickname, setNickname] = useState(initialNickname)
  const [answers, setAnswers] = useState<Record<string, string[]>>({})
  const [expanded, setExpanded] = useState(true)

  const save = () => {
    const result = new Map<string, string>()
    const cleanNick = nickname.trim().replace(/\s+/g, ' ').slice(0, 24)
    if (cleanNick !== '') result.set('nickname', cleanNick)
    for (const question of INTRO_QUESTIONS) {
      const values = answers[question.key]
      if (values != null) result.set(question.key, values.join('、'))
    }
    onSave(result)
  }

  return (
    <AppCard
      className={['nl-profile', className].filter(Boolean).join(' ')}
      containerColor="var(--brand-soft)"
      accentGradientBorder
      contentPadding="calc(var(--space-md) - var(--space-xs) / 2)"
    >
      <h3 className="nl-profile__title">先认识一下你？</h3>
      <p className="nl-profile__desc">
        告诉我怎么称呼你和你的习惯，之后不再重复问；称呼也会用作多用户云备份空间名。
      </p>
      <button
        type="button"
        className="nl-text-button nl-profile__toggle nl-pressable"
        aria-expanded={expanded}
        onClick={() => setExpanded((value) => !value)}
      >
        {expanded ? '收起' : '展开填写（称呼 + 5 个小问题）'}
      </button>
      {expanded && (
        <>
          <div className="nl-profile__questions">
            <label className="nl-profile__question">
              <span className="nl-profile__question-title">怎么称呼你？</span>
              <input
                type="text"
                className="nl-profile__input"
                maxLength={24}
                value={nickname}
                placeholder="如：小明、妈妈、Alex（也用于云端多用户备份）"
                onChange={(e) => setNickname(e.target.value)}
              />
            </label>
            {INTRO_QUESTIONS.map((question) => (
              <div
                key={question.key}
                className="nl-profile__question"
                role="group"
                aria-label={question.title}
              >
                <p className="nl-profile__question-title">{question.title}</p>
                <div className="nl-profile__chips">
                  {question.options.map((option) => {
                    const selected = answers[question.key]?.includes(option) ?? false
                    return (
                      <button
                        key={option}
                        type="button"
                        className={`nl-profile__chip nl-pressable${selected ? ' is-selected' : ''}`}
                        aria-pressed={selected}
                        onClick={() =>
                          setAnswers((previous) => ({
                            ...previous,
                            [question.key]: toggleOption(
                              previous[question.key] ?? [],
                              option,
                              question.multi,
                            ),
                          }))
                        }
                      >
                        {option}
                      </button>
                    )
                  })}
                </div>
              </div>
            ))}
          </div>
          <div className="nl-profile__footer">
            <PrimaryButton text="记下来" onClick={save} className="nl-profile__save" />
            <button
              type="button"
              className="nl-text-button nl-profile__dismiss nl-pressable"
              onClick={onDismiss}
            >
              以后再说
            </button>
          </div>
        </>
      )}
      {!expanded && (
        <button
          type="button"
          className="nl-text-button nl-profile__dismiss nl-profile__dismiss--collapsed nl-pressable"
          onClick={onDismiss}
        >
          以后再说
        </button>
      )}
    </AppCard>
  )
}

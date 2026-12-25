/**
 * [INPUT]: 聊天条目（ConsultChatItem）、待确认记忆、追问卡片与图片路径。
 * [OUTPUT]: 用户气泡、助手答案卡（思考/工具步骤/正文/来源）、记忆候选卡、可多选追问卡片。
 * [POS]: web/src/features/consult/ConsultMessageViews.tsx — 对齐 Android AiAdvisorScreen 的消息区组件。
 * [PROTOCOL]: 只通过回调触发 AppModel 动作；图片路径统一走 app.imageUrl(path)。
 */
import { memo, useEffect, useMemo, useState } from 'react'
import type { AiMessage, AiSource } from '../../core/ai/AiModels'
import type { PendingMemory } from '../../core/app/Navigation'
import { MemoryCategory } from '../../core/engine/Memory'
import { AppIcon } from '../../ui/components/BrandIcons'
import { PrimaryButton, StatusBadge, StatusTone } from '../../ui/components/Components'
import type { ConsultApp } from './ConsultApp'
import { RichAnswer } from './ConsultRichText'
import { plainSourceText } from './richText'
import {
  formatElapsedSeconds,
  formatTokens,
  formatYuan,
  liveStatusText,
  stepLabel,
  stepsSummary,
  usageTotalTokens,
} from './consultLogic'
import type { ConsultAnswerItem, ConsultChatItem } from './consultLogic'

/* ---------- 图片（本地路径 → 可显示 URL） ---------- */

function UserImage({ app, path }: { app: ConsultApp; path: string }) {
  const [url, setUrl] = useState<string | null>(null)
  useEffect(() => {
    let alive = true
    setUrl(null)
    if (typeof app.imageUrl !== 'function') return
    app
      .imageUrl(path)
      .then((resolved) => {
        if (alive) setUrl(resolved)
      })
      .catch(() => {
        if (alive) setUrl(null)
      })
    return () => {
      alive = false
    }
  }, [app, path])
  if (!url) return null
  return <img className="consult-user__image" src={url} alt="用户发送的图片" loading="lazy" />
}

/* ---------- 用户气泡 ---------- */

export const ConsultUserBubble = memo(function ConsultUserBubble({
  text,
  imagePath,
  app,
}: {
  text: string
  imagePath: string | null
  app: ConsultApp
}) {
  return (
    <div className="consult-user">
      <div className="consult-user__bubble">
        {imagePath && <UserImage app={app} path={imagePath} />}
        {text.trim() !== '' && <div className="consult-user__text">{text}</div>}
      </div>
    </div>
  )
})

/* ---------- 思考块 ---------- */

function ThinkingBlock({ text, expandedWhileLive }: { text: string; expandedWhileLive: boolean }) {
  const [open, setOpen] = useState(false)
  const show = open || expandedWhileLive
  return (
    <div className="consult-thinking">
      <button
        type="button"
        className="consult-thinking__toggle"
        aria-expanded={show}
        onClick={() => setOpen((v) => !v)}
      >
        {(show ? '▾ ' : '▸ ') + `思考过程（${text.length} 字）`}
      </button>
      {show && (
        <p className="consult-thinking__text">{expandedWhileLive ? text.slice(-600) : text}</p>
      )}
    </div>
  )
}

/* ---------- 工具步骤 ---------- */

function StepRow({ step }: { step: AiMessage }) {
  const done = step.content !== ''
  const label = stepLabel(step)
  const local = step.toolName !== 'fetch_url' && step.toolName !== 'web_search'
  const suffix = done ? (step.sources.length > 0 ? ` · ${step.sources.length} 条结果` : '') : ' …'
  const lines = label.split('\n')
  return (
    <div className="consult-step">
      <span className="consult-step__icon" aria-hidden="true">
        {local ? (
          <AppIcon name="history" size={14} />
        ) : step.toolName === 'fetch_url' ? (
          <AppIcon name="book" size={14} />
        ) : (
          <AppIcon name="search" size={14} />
        )}
      </span>
      {lines.length > 1 ? (
        <span className="consult-step__lines">
          {lines.map((line, i) => (
            <span key={i}>{line}</span>
          ))}
        </span>
      ) : (
        <span className="consult-step__label">
          {label}
          {suffix}
        </span>
      )}
    </div>
  )
}

function StepsSummary({ steps, live }: { steps: AiMessage[]; live: boolean }) {
  const [open, setOpen] = useState(false)
  const label = stepsSummary(steps, live)
  return (
    <div className="consult-steps">
      <button
        type="button"
        className="consult-steps__toggle"
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        <AppIcon name="history" size={14} />
        <span>{label}</span>
        <span aria-hidden="true">{open ? ' ▴' : ' ▾'}</span>
      </button>
      {open && (
        <div className="consult-steps__list">
          {steps.map((step, i) => (
            <StepRow key={i} step={step} />
          ))}
        </div>
      )}
    </div>
  )
}

/* ---------- 来源 ---------- */

function sourceHost(s: AiSource): string {
  return plainSourceText(s.site).trim() || s.url.replace(/^.*?:\/\//, '').split('/')[0] || s.url
}

export function ConsultSourcesList({ sources }: { sources: AiSource[] }) {
  const [open, setOpen] = useState(false)
  const sorted = useMemo(() => [...sources].sort((a, b) => b.authority - a.authority), [sources])
  if (sources.length === 0) return null
  return (
    <div className="consult-sources">
      <button
        type="button"
        className="consult-sources__toggle"
        aria-expanded={open}
        onClick={() => setOpen((v) => !v)}
      >
        {(open ? '▾ ' : '▸ ') + `检索到的资料（${sources.length}）`}
      </button>
      {open && (
        <ul className="consult-sources__list">
          {sorted.map((s, i) => {
            const safeUrl = /^https?:\/\//i.test(s.url.trim()) ? s.url.trim() : null
            if (!safeUrl) return null
            const site = sourceHost(s)
            const title = plainSourceText(s.title)
            const meta = [s.date.trim(), s.authority >= 3 ? '权威来源' : ''].filter((v) => v !== '').join(' · ')
            return (
              <li key={`${safeUrl}-${i}`}>
                <a href={safeUrl} target="_blank" rel="noopener noreferrer">
                  <span className="consult-sources__site">{site}</span>
                  {title !== '' && title.toLowerCase() !== site.toLowerCase() && (
                    <span className="consult-sources__title">{title}</span>
                  )}
                  {meta !== '' && <span className="consult-sources__meta">{meta}</span>}
                </a>
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}

/* ---------- 助手答案卡 ---------- */

export const ConsultAnswerCard = memo(function ConsultAnswerCard({
  item,
  showThinking,
}: {
  item: ConsultAnswerItem
  showThinking: boolean
}) {
  const [metaExpanded, setMetaExpanded] = useState(false)
  const lastStep = item.steps.length > 0 ? item.steps[item.steps.length - 1]! : null
  const metaParts: string[] = []
  if (item.elapsedMs > 0) metaParts.push(`用时 ${formatElapsedSeconds(item.elapsedMs)} 秒`)
  const totalTokens = usageTotalTokens(item.usage)
  if (totalTokens > 0) metaParts.push(`${formatTokens(totalTokens)} tokens`)
  if (item.costYuan !== null) metaParts.push(`≈${formatYuan(item.costYuan)}`)
  const meta = metaParts.join(' · ')
  const showMetaText = showThinking || metaExpanded

  return (
    <article className={`consult-answer nl-card${item.live ? ' is-live' : ''}`}>
      <div className="consult-answer__head">
        <span className="consult-answer__who">顾问</span>
        {item.live ? (
          <span className="consult-answer__live">
            <span className="consult-orb consult-orb--tiny" aria-hidden="true" />
            <span>{liveStatusText(item.content, item.reasoning, lastStep)}</span>
          </span>
        ) : (
          meta !== '' &&
          (showMetaText ? (
            <button
              type="button"
              className="consult-answer__meta consult-answer__meta-btn"
              onClick={() => {
                if (!showThinking) setMetaExpanded(false)
              }}
              aria-label="隐藏本次耗时与用量"
            >
              {meta}
            </button>
          ) : (
            <button
              type="button"
              className="consult-answer__meta-toggle"
              aria-label="查看本次耗时与用量"
              onClick={() => setMetaExpanded(true)}
            >
              <AppIcon name="info" size={14} />
            </button>
          ))
        )}
      </div>
      {showThinking && item.reasoning.trim() !== '' && (
        <ThinkingBlock
          text={item.reasoning}
          expandedWhileLive={item.live && item.content.trim() === ''}
        />
      )}
      {item.steps.length > 0 && <StepsSummary steps={item.steps} live={item.live} />}
      {item.content.trim() !== '' && (
        <div className="consult-answer__body">
          <RichAnswer text={item.content} />
        </div>
      )}
      {item.sources.length > 0 && !item.live && <ConsultSourcesList sources={item.sources} />}
    </article>
  )
})

export function ConsultChatItemView({
  item,
  showThinking,
  app,
}: {
  item: ConsultChatItem
  showThinking: boolean
  app: ConsultApp
}) {
  if (item.kind === 'user') return <ConsultUserBubble text={item.text} imagePath={item.imagePath} app={app} />
  return <ConsultAnswerCard item={item} showThinking={showThinking} />
}

/* ---------- 记忆候选 ---------- */

export function MemoryCandidateCard({
  memory,
  onConfirm,
  onUndo,
}: {
  memory: PendingMemory
  onConfirm: () => void
  onUndo: () => void
}) {
  const label = MemoryCategory.label(memory.category)
  return (
    <div className="consult-memory nl-card">
      <div className="consult-memory__head">
        <span className="consult-orb consult-orb--tiny" aria-hidden="true" />
        <span className="consult-memory__title">记住这件事？</span>
        <StatusBadge text="仅本机" tone={StatusTone.SUCCESS} />
      </div>
      <p className="consult-memory__body">
        「{memory.content}」{label ? `（${label}）` : ''}
      </p>
      <p className="consult-memory__sub">
        {memory.remainingSec > 0
          ? `${memory.remainingSec} 秒后自动记住，只保存在本机`
          : '正在保存…'}
      </p>
      <div className="consult-memory__actions">
        <button type="button" className="consult-text-button consult-memory__confirm" onClick={onConfirm}>
          记住
        </button>
        <button type="button" className="consult-text-button" onClick={onUndo}>
          不要
        </button>
      </div>
    </div>
  )
}

/* ---------- 追问卡片 ---------- */

export function FollowUpCards({
  cards,
  onSendMany,
}: {
  cards: string[]
  onSendMany: (questions: string[]) => void
}) {
  const [selected, setSelected] = useState<string[]>([])
  const key = cards.join('\u0001')
  useEffect(() => {
    setSelected([])
  }, [key])

  if (cards.length === 0) return null
  const toggle = (q: string) => {
    setSelected((prev) => (prev.includes(q) ? prev.filter((v) => v !== q) : [...prev, q]))
  }
  return (
    <div className="consult-followups">
      <div className="consult-followups__label">
        {selected.length === 0 ? '可多选追问' : `已选 ${selected.length} 个问题`}
      </div>
      <div className="consult-followups__chips">
        {cards.map((q) => {
          const on = selected.includes(q)
          return (
            <button
              key={q}
              type="button"
              className={`consult-followup-chip${on ? ' is-selected' : ''}`}
              aria-pressed={on}
              onClick={() => toggle(q)}
            >
              {on ? `✓ ${q}` : q}
            </button>
          )
        })}
      </div>
      {selected.length > 0 && (
        <PrimaryButton
          text={selected.length === 1 ? '问这个' : `合并发送已选的 ${selected.length} 个问题`}
          onClick={() => {
            const questions = [...selected]
            setSelected([])
            onSendMany(questions)
          }}
        />
      )}
    </div>
  )
}

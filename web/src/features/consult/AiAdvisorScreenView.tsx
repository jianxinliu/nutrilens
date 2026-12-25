/**
 * [INPUT]: app.ui.screen（CONSULT/AI）、app.ai（消息/流式/加载/错误/待答提问）、app.aiTopic、aiSettings、
 *          consultImage、pendingMemories、showProfileIntro 等状态，以及 askAi/stopAi/retryAi 等动作。
 * [OUTPUT]: 咨询（tab 根页）与 AI 解读（二级页）共用的移动优先对话页：空态/引导、消息流、提问卡、输入栏、历史抽屉。
 * [POS]: web/src/features/consult/AiAdvisorScreenView.tsx — 对齐 Android ui/screens/AiAdvisorScreen.kt；shell 以 `<AiAdvisorScreenView />` 无参渲染。
 * [PROTOCOL]: 只读 useApp<ConsultApp>() + useAppState(app)，不直接访问 DB/AiClient；流式跟随滚动在用户上滚超过阈值后暂停，新用户轮次/切会话恢复。
 */
import { useEffect, useMemo, useRef, useState } from 'react'
import { AiTopic, Screen } from '../../core/app/Navigation'
import type { AiMessage } from '../../core/ai/AiModels'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppIcon } from '../../ui/components/BrandIcons'
import { ConsultWelcomeIllustration } from '../../ui/components/EditorialIllustrations'
import { AppCard, AppTopBar, AskQuestionCard, PrimaryButton, ProfileIntroCard } from '../../ui/components'
import type { ConsultApp } from './ConsultApp'
import { ConsultComposer } from './ConsultComposer'
import {
  ConsultAnswerCard,
  ConsultUserBubble,
  FollowUpCards,
  MemoryCandidateCard,
} from './ConsultMessageViews'
import { ConsultSessionsSheet } from './ConsultSessionsSheet'
import {
  buildChatItems,
  followingAfterScroll,
  isNearBottom,
  isNewTurnOrConversation,
  lastFollowUpCards,
  shouldScroll,
  visibleMessageCount,
} from './consultLogic'
import './consult.css'

const STREAM_THROTTLE_CHARS = 80
const FALLBACK_STARTERS = [
  '帮我看看今天吃得怎么样，最该补什么？',
  '减脂期晚餐怎么搭配更有饱腹感？',
  '配料表里的代糖和植脂末怎么看？',
  '控糖人群选主食和零食有哪些实用原则？',
] as const

function streamChars(streaming: readonly AiMessage[]): number {
  let n = 0
  for (const m of streaming) n += m.content.length + m.reasoning.length + m.toolCalls.length * 16
  return n
}

export function AiAdvisorScreenView() {
  const app = useApp<ConsultApp>()
  useAppState(app)

  const isConsult = app.ui.screen === Screen.CONSULT
  const configured = app.aiSettings.isConfigured
  const showThinking = app.aiSettings.showThinking
  const { messages, streaming, loading, error, pendingAsk, importantSkipped } = app.ai
  const conversationId = isConsult ? app.currentConsultId : null
  const title = isConsult
    ? '健康咨询'
    : app.aiTopic === AiTopic.INGREDIENTS
      ? 'AI 配料表解读'
      : 'AI 营养解读'
  const placeholder = isConsult ? '问问饮食与营养的问题…' : '继续追问…'

  const [draft, setDraft] = useState('')
  const [sheetOpen, setSheetOpen] = useState(false)

  const isEmpty = visibleMessageCount(messages) === 0 && !loading && error == null

  // 流式消息单独放在 ai.streaming；合成展示列表，加载中把最后一段回答标为 live。
  const items = useMemo(
    () => buildChatItems([...messages, ...streaming], loading, streaming.length > 0),
    [messages, streaming, loading],
  )
  const userTurns = useMemo(() => items.reduce((n, it) => n + (it.kind === 'user' ? 1 : 0), 0), [items])
  const streamStep = Math.floor(streamChars(streaming) / STREAM_THROTTLE_CHARS)
  const cards =
    !loading && error == null && pendingAsk == null ? lastFollowUpCards(messages) : []

  /* ---------- 跟随滚动 ---------- */

  const scrollRef = useRef<HTMLDivElement | null>(null)
  const followingRef = useRef(true)
  const lastUserTurnsRef = useRef(-1)
  const lastConversationIdRef = useRef<number | null>(null)

  useEffect(() => {
    const jump = isNewTurnOrConversation(
      userTurns,
      lastUserTurnsRef.current,
      conversationId,
      lastConversationIdRef.current,
    )
    lastUserTurnsRef.current = userTurns
    lastConversationIdRef.current = conversationId
    if (jump) followingRef.current = true
    if (!shouldScroll(jump, followingRef.current)) return
    const el = scrollRef.current
    if (!el) return
    el.scrollTop = el.scrollHeight
    // items.length 覆盖新增条目；streamStep 覆盖同一条目内的流式增量；loading 覆盖空占位出现。
  }, [items.length, loading, streamStep, userTurns, conversationId])

  const handleScroll = () => {
    const el = scrollRef.current
    if (!el) return
    const overflow = el.scrollHeight - el.scrollTop - el.clientHeight
    followingRef.current = followingAfterScroll(true, followingRef.current, isNearBottom(overflow))
  }

  /* ---------- 开场问题：进入 CONSULT 空态或新建会话时刷新 ---------- */

  useEffect(() => {
    if (isConsult && configured && isEmpty) {
      void app.refreshConsultStarters()
    }
    // 只在进入空态/切换会话时触发；不能依赖 app.consultStarters，否则刷新结果会再次触发请求。
  }, [isConsult, configured, isEmpty, app.currentConsultId])

  /* ---------- 动作 ---------- */

  const sendQuestion = (question: string) => {
    const q = question.trim()
    if (q === '' || loading) return
    void app.askAi(q)
  }

  const handleSendDraft = () => {
    const q = draft.trim()
    if (q === '' || loading) return
    setDraft('')
    void app.askAi(q)
  }

  const handleSendMany = (questions: string[]) => {
    if (questions.length === 0 || loading) return
    void app.askMany(questions)
  }

  const closeSheet = () => setSheetOpen(false)

  return (
    <div className={`consult-screen${isConsult ? ' consult-screen--tab' : ''}`}>
      {isConsult ? (
        <header className="consult-masthead">
          <div className="consult-masthead__text">
            <h1 className="consult-masthead__title">{title}</h1>
          </div>
          <div className="consult-masthead__actions">
            <button
              type="button"
              className="consult-masthead__new"
              aria-label="新会话"
              onClick={() => {
                setSheetOpen(false)
                void app.newConsult()
              }}
            >
              <AppIcon name="plus" size={15} />
              <span>新会话</span>
            </button>
            <button
              type="button"
              className="consult-masthead__history"
              aria-label="咨询记录"
              aria-haspopup="dialog"
              aria-expanded={sheetOpen}
              onClick={() => setSheetOpen(true)}
            >
              <AppIcon name="history" size={18} />
            </button>
          </div>
        </header>
      ) : (
        <AppTopBar
          title={title}
          onBack={() => {
            void app.back()
          }}
        />
      )}

      {!configured ? (
        <div className="consult-unconfigured">
          <h2 className="consult-unconfigured__title">开始营养咨询</h2>
          <p className="consult-unconfigured__lead">配置 AI 服务后即可开始对话。</p>
          <AppCard containerColor="var(--surface)" className="consult-unconfigured__card">
            <h3 className="consult-unconfigured__card-title">连接 AI 服务</h3>
            <PrimaryButton
              text="去配置 AI"
              onClick={() => {
                void app.navigate(Screen.AI_SETTINGS)
              }}
            />
          </AppCard>
          <p className="consult-unconfigured__note">对话内容由你选择的 AI 服务商处理；建议仅供参考，不替代专业诊疗。</p>
        </div>
      ) : isEmpty ? (
        <div className="consult-empty">
          <div className="consult-empty__inner">
            {!(isConsult && app.showProfileIntro) && (
              <div className="consult-empty__illus">
                <ConsultWelcomeIllustration />
              </div>
            )}
            <h2 className="consult-empty__title">
              {app.userNickname?.trim() ? `${app.userNickname.trim()}，随时聊聊怎么吃` : '随时聊聊怎么吃'}
            </h2>
            <p className="consult-empty__sub">结合你的记录、当季食材与记忆</p>
            {isConsult && app.showProfileIntro && (
              <div className="consult-empty__profile">
                <ProfileIntroCard
                  initialNickname={app.userNickname ?? ''}
                  onSave={(answers) => {
                    void app.saveProfileIntro(Object.fromEntries(answers))
                  }}
                  onDismiss={() => {
                    void app.dismissProfileIntro()
                  }}
                />
              </div>
            )}
            {isConsult && (
              <div className="consult-starters" aria-label="开场问题">
                <div className="consult-starters__head">
                  <span className="consult-starters__label">试试这样问</span>
                  <button
                    type="button"
                    className="consult-starters__shuffle"
                    onClick={() => {
                      if (app.shuffleConsultStarters) void app.shuffleConsultStarters()
                      else void app.refreshConsultStarters(true)
                    }}
                  >
                    换一批
                  </button>
                </div>
                {(app.consultStarters.length > 0 ? app.consultStarters : FALLBACK_STARTERS).map((q, i) => (
                  <button
                    key={`${i}-${q}`}
                    type="button"
                    className="consult-starter nl-card"
                    onClick={() => sendQuestion(q)}
                  >
                    <span className="consult-starter__dot" aria-hidden="true" />
                    <span className="consult-starter__text">{q}</span>
                    <AppIcon name="chevron-right" size={16} />
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
      ) : (
        <div className="consult-scroll" ref={scrollRef} onScroll={handleScroll}>
          <div className="consult-list" aria-live="polite">
            {items.map((item, index) =>
              item.kind === 'user' ? (
                <ConsultUserBubble
                  key={`user-${index}`}
                  text={item.text}
                  imagePath={item.imagePath}
                  app={app}
                />
              ) : (
                <ConsultAnswerCard key={`answer-${index}`} item={item} showThinking={showThinking} />
              ),
            )}

            {error != null && (
              <AppCard className="consult-error" containerColor="var(--danger-soft)" border={false}>
                <p className="consult-error__text">{error}</p>
                <button
                  type="button"
                  className="consult-text-button consult-text-button--danger"
                  disabled={loading}
                  onClick={() => {
                    void app.retryAi()
                  }}
                >
                  重试
                </button>
              </AppCard>
            )}

            {app.pendingMemories.map((memory) => (
              <MemoryCandidateCard
                key={memory.id}
                memory={memory}
                onConfirm={() => {
                  void app.confirmPendingMemory(memory.id)
                }}
                onUndo={() => {
                  void app.undoPendingMemory(memory.id)
                }}
              />
            ))}

            {importantSkipped.length > 0 && (
              <AppCard
                key={`important-${importantSkipped.join('|')}`}
                className="consult-important"
                containerColor="var(--warning-soft)"
                border={false}
              >
                <p className="consult-important__text">还有关键信息没填：{importantSkipped.join('、')}</p>
                <p className="consult-important__sub">
                  方便时告诉我，给的建议会更贴合你；也可以在「我的 → 我的记忆」里补充。
                </p>
              </AppCard>
            )}

            {pendingAsk != null && (
              <AskQuestionCard
                key={`ask-${pendingAsk.toolCallId}`}
                ask={pendingAsk}
                onSubmit={(answers) => {
                  void app.submitAskAnswers(Object.fromEntries(answers))
                }}
                onSkip={() => {
                  void app.skipAsk()
                }}
              />
            )}

            {cards.length > 0 && <FollowUpCards cards={cards} onSendMany={handleSendMany} />}
          </div>
        </div>
      )}

      {configured && (
        <>
          <ConsultComposer
            value={draft}
            onChange={setDraft}
            onSend={handleSendDraft}
            onStop={() => {
              void app.stopAi()
            }}
            loading={loading}
            image={app.consultImage}
            onAttachImage={(dataUrl) => {
              void app.attachConsultImage(dataUrl)
            }}
            onClearImage={() => {
              void app.clearConsultImage()
            }}
            placeholder={placeholder}
            answering={pendingAsk != null}
          />
          <p className="consult-disclaimer">AI 生成仅供参考，不替代专业诊疗</p>
        </>
      )}

      {isConsult && (
        <ConsultSessionsSheet
          open={sheetOpen}
          sessions={app.consultSessions}
          currentId={app.currentConsultId}
          onClose={closeSheet}
          onNew={() => {
            setSheetOpen(false)
            void app.newConsult()
          }}
          onOpen={(id) => {
            setSheetOpen(false)
            void app.openConsultSession(id)
          }}
          onDelete={(id) => {
            void app.deleteConsultSession(id)
          }}
          onRename={(id, newTitle) => {
            void app.renameConsultSession(id, newTitle)
          }}
          onTogglePin={(id) => {
            void app.togglePinConsultSession(id)
          }}
        />
      )}
    </div>
  )
}

export default AiAdvisorScreenView

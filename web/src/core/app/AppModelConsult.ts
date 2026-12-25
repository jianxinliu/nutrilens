/* [INPUT]: 依赖 ./AppModel 的 AppModel/localDayKey/isCancel、./AppModelTypes 的 SkippedAsk、./AiImagePayload 的 encodeImageToDataUrlForAi（会话历史图片发送前缩放）、../ai 的 AiModels/ChatContext/ConsultChatCodec/ConsultDigest/ConsultTitles/AdvisorCapabilities/AgentPrompt/HealthAdvisorPrompt/IngredientAdvisorPrompt、../data 的 AiSettings、../engine 的 AdvisorKnowledgeLibrary/DietSchoolFit/MealClock、../logic 的 MealDigest/DietSchoolNote、../AppModelMemory 的 flushBacklog
 * [OUTPUT]: 导出 consultRuntimeActions（launchAi/buildConsultPayload/persistConsult/autoTitleConsult/rememberSkipped/skippedNote）与 ConsultRuntimeActions 接口
 * [POS]: src/core/app 咨询流式执行与上下文注入，混入 AppModel.prototype；对应 Android MainViewModel 的 launchAi/persistConsult/autoTitleConsult/skippedNote/rememberSkipped
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { isCancel, localDayKey, topicOfPurpose } from './AppModel'
import { MAX_ASK_NUDGES, MAX_IMPORTANT_NUDGES } from './AppModelConstants'
import { flushBacklog } from './AppModelMemory'
import { AiTopic } from './Navigation'
import { encodeImageToDataUrlForAi } from './AiImagePayload'
import type { AiChatState as AiChatStateType } from '../ai/AiChatState'
import { AiPurpose, aiMessage } from '../ai/AiModels'
import type { AiMessage, ConverseResult } from '../ai/AiModels'
import { AiParams } from '../ai/AiParams'
import { AdvisorCapabilities } from '../ai/AdvisorCapabilities'
import { AgentPrompt } from '../ai/AgentPrompt'
import { AskRequest } from '../ai/AskQuestion'
import { ChatContext } from '../ai/ChatContext'
import { ConsultChatCodec } from '../ai/ConsultChatCodec'
import { ConsultDigest } from '../ai/ConsultDigest'
import { ConsultTitles } from '../ai/ConsultTitles'
import { HealthAdvisorPrompt } from '../ai/HealthAdvisorPrompt'
import { IngredientAdvisorPrompt } from '../ai/IngredientAdvisorPrompt'
import { aiSettingsFields, makeAiSettings } from '../data/AiSettings'
import type { AiSettings } from '../data/AiSettings'
import { AdvisorKnowledgeLibrary } from '../engine/AdvisorKnowledge'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import { EatingMethod } from '../engine/EatingMethod'
import { FoodFrequencyGuard } from '../engine/FoodFrequencyGuard'
import { HealthProfile } from '../engine/HealthProfile'
import { MealClock } from '../engine/MealClock'
import { DietSchoolNote } from '../logic/DietSchoolNote'
import { MealDigest } from '../logic/MealDigest'

export interface ConsultRuntimeActions {
  launchAi(topic: AiTopic, replayOverride?: AiMessage[]): Promise<void>
  persistConsult(): Promise<void>
  autoTitleConsult(id: number): Promise<void>
  rememberSkipped(topic: AiTopic, questions: AskRequest['questions'], answers: Record<string, string>): void
  skippedNote(topic: AiTopic): string
  buildConsultPayload(topic: AiTopic, requestCfg: AiSettings, history: AiMessage[]): AiMessage[]
}

function purposeOf(t: AiTopic): string {
  if (t === AiTopic.INGREDIENTS) return AiPurpose.CONSULT_INGREDIENTS
  if (t === AiTopic.NUTRITION) return AiPurpose.CONSULT_NUTRITION
  return AiPurpose.CONSULT_GENERAL
}

function consultTitle(messages: AiMessage[]): string {
  for (const m of messages) {
    if (m.role !== 'user' || m.hidden) continue
    const c = m.content
    if (c.trim() === '') continue
    const t = c.replace(/\s+/g, ' ').trim()
    if (t.length > 0) return t.slice(0, 24)
  }
  return '新对话'
}

const NETWORK_ERROR = /^(Failed to fetch|NetworkError when attempting to fetch resource\.?|Load failed|fetch failed|Network request failed)$/i

function errText(err: unknown, fallback: string): string {
  if (err instanceof Error && err.message.trim() !== '') {
    const message = err.message.trim()
    if (NETWORK_ERROR.test(message)) return 'AI 请求失败，请检查网络与 AI 设置'
    return message
  }
  return fallback
}

function nowText(now: number): string {
  const d = new Date(now)
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

function nowNote(now: number, plan: import('../engine/EatingMethod').EatingMealPlan | null): string {
  const activePlan = plan && plan.active ? plan : null
  const phase = MealClock.phaseOf(now, activePlan)
  const time = MealClock.timeLabel(now)
  const head = `现在是 ${time}（${phase.label}时段）。`
  if (activePlan && activePlan.eatingClosedToday) {
    return `${head}今日进食窗口已收口，不要再推荐今天吃晚餐或加餐；如需补齐营养，安排到${activePlan.tomorrowFirstMealLabel}。`
  }
  if (activePlan && activePlan.fastingBeforeOpen) {
    return `${head}目前处于开窗前空腹期（目标 ${activePlan.targetWindowText}），不要催促现在进食，可围绕今日开窗后的餐次给建议。`
  }
  if (phase.upcomingMainMeals.length === 0) return head
  return head + `${phase.upcomingMainMeals.join('、')}还没到时间，评价今天时不算漏餐，重点说接下来怎么补。`
}

export const consultRuntimeActions: ConsultRuntimeActions = {
  async launchAi(this: AppModel, t, replayOverride) {
    const chat = this.chatOf(t)
    this.aiJobs.get(t)?.abort()
    this.aiJobs.delete(t)
    this.aiGenerations[t] = (this.aiGenerations[t] ?? 0) + 1
    const generation = this.aiGenerations[t]
    if (t === AiTopic.GENERAL) void this.persistConsult()
    const cfg = this.readAiSettings()
    if (!cfg.isConfigured) {
      const current = this.chatOf(t)
      this.setChatState(t, { ...current, loading: false, error: '尚未配置 AI Provider，请到「设置」中配置后再试。' })
      this.emit()
      return
    }
    const history = [...chat.messages]
    const ctrl = new AbortController()
    this.aiJobs.set(t, ctrl)
    const resolver = async (path: string): Promise<string | null> => {
      const blob = await this.database.images.getBlob(path)
      return blob === null ? null : encodeImageToDataUrlForAi(blob)
    }
    const onProgress = (partial: AiMessage[]): void => {
      if (this.disposedFlag || generation !== this.aiGenerations[t]) return
      const current = this.chatOf(t)
      this.setChatState(t, { ...current, streaming: partial })
      this.emit()
    }
    try {
      const guarded = this.sessionCost.get(t)?.guard(cfg) ?? [cfg, null]
      const [guardedCfg, costNote] = guarded
      const requestCfg = makeAiSettings({
        ...aiSettingsFields(guardedCfg),
        temperature: AiParams.temperature(purposeOf(t), guardedCfg.temperature),
      })
      let out: ConverseResult
      if (replayOverride !== undefined) {
        const replayPayload =
          costNote !== null && costNote !== ''
            ? [...replayOverride, aiMessage({ role: 'system', content: costNote })]
            : replayOverride
        out = await this.aiDeps.converse(requestCfg, replayPayload, purposeOf(t), this.agentTools, onProgress, {
          signal: ctrl.signal,
          resolveImage: resolver,
        })
      } else {
        const payload = this.buildConsultPayload(t, requestCfg, history)
        if (costNote !== null && costNote !== '') {
          payload.push(aiMessage({ role: 'system', content: costNote }))
        }
        out = await this.aiDeps.converse(requestCfg, payload, purposeOf(t), this.agentTools, onProgress, {
          signal: ctrl.signal,
          resolveImage: resolver,
        })
      }
      if (this.disposedFlag || generation !== this.aiGenerations[t]) return
      this.pendingReplays.delete(t)
      this.sessionStatus.get(t)?.ingest(out.messages)
      if (out.costYuan !== null) this.sessionCost.get(t)?.addCost(out.costYuan)
      const current = this.chatOf(t)
      this.setChatState(t, {
        ...current,
        loading: false,
        error: null,
        streaming: [],
        messages: [...current.messages, ...out.messages],
        pendingAsk: out.ask,
      })
      this.emit()
      if (t === AiTopic.GENERAL) void this.persistConsult()
      if (out.ask === null) flushBacklog(this)
      if (out.truncated) {
        this.showMessage('回答达到长度上限，已截断；可在 AI 设置里调大 Max tokens 后重试。', 'WARNING')
      }
    } catch (err) {
      if (isCancel(err) || this.disposedFlag || generation !== this.aiGenerations[t]) return
      if (replayOverride !== undefined) {
        this.pendingReplays.set(t, replayOverride)
      }
      const current = this.chatOf(t)
      // 移动端切后台或网络中断时，若已经收到部分正文，保留在 streaming 中供用户查看，
      // 不混入正式 messages 历史，避免点「重试」把半截助手回答发给模型或落盘。
      const partialAnswers = current.streaming
        .filter((m) => m.role === 'assistant' && m.content.trim() !== '')
        .map((m) => ({ ...m, content: `${m.content.trimEnd()}\n\n（连接中断，回答未完成）` }))
      this.setChatState(t, {
        ...current,
        loading: false,
        streaming: partialAnswers,
        error: errText(err, 'AI 请求失败，请检查网络与 AI 设置'),
      })
      this.emit()
      flushBacklog(this)
    } finally {
      if (this.aiJobs.get(t) === ctrl) this.aiJobs.delete(t)
    }
  },

  buildConsultPayload(this: AppModel, t, requestCfg, history) {
    const now = this.now()
    const locale = typeof navigator !== 'undefined' && navigator.language ? navigator.language : 'zh-CN'
    const systemLang = locale.toLowerCase().startsWith('en') ? 'en' : 'zh'
    const payload: AiMessage[] = []
    payload.push(aiMessage({
      role: 'system',
      content: AgentPrompt.effective(requestCfg.customPrompt, requestCfg.language, systemLang, requestCfg.answerStyle, t === AiTopic.GENERAL),
    }))
    const hasImage = requestCfg.supportsVision && history.some((m) => m.imagePath !== null && m.imagePath !== undefined)
    const todayMeals = this.mealsToday
    const todayWaterMl = this.waterToday.reduce((s, w) => s + (Number.isFinite(w.ml) ? w.ml : 0), 0)
    const systemParts: Array<string | null> = []
    systemParts.push(AdvisorCapabilities.note(requestCfg, hasImage).trim())
    systemParts.push(
      `【本地顾问知识库】\n${AdvisorKnowledgeLibrary.catalogDigest()}\n（目录仅作索引；具体内容必须用 lookup_advisor_knowledge 拉取后再写进回答。）`,
    )
    let memoryDigest = ''
    if (this.memoryEnabled) {
      try {
        memoryDigest = this.memoryRepository.digest()
      } catch {
        memoryDigest = ''
      }
    }
    const nickname = this.userNickname.trim()
    if (nickname !== '') {
      systemParts.push(`【用户称呼】对方希望你称呼其为「${nickname}」。对话时可自然、亲切地用这个称呼，不必每句重复。`)
    }
    if (memoryDigest.trim() !== '') {
      systemParts.push(`【用户记忆】\n${memoryDigest}\n（这些是用户此前提供的长期信息，回答时按其约束；不要重复追问。）`)
    }
    try {
      const profileDigest = HealthProfile.digest(this.healthProfile, this.bodyMetrics, this.dailyNutritionTarget)
      if (profileDigest.trim() !== '') {
        systemParts.push(
          `【个人与家庭档案】\n${profileDigest}\n（结构化档案与最新身体指标，回答个性化建议、每日份量与家庭菜单时优先参考，无需逐条复述。）`,
        )
      }
    } catch {
      // 档案摘要生成失败不阻断咨询。
    }
    try {
      const freqDigest = FoodFrequencyGuard.digest(this.foodFrequencyReport)
      if (freqDigest.trim() !== '') {
        systemParts.push(
          `【近期常吃与重复提醒】\n${freqDigest}\n（遵循「什么都可以偶尔吃，别过量、别养成高频习惯；安心好食材多吃一点没问题」的原则，仅在与当前问题相关时自然结合。）`,
        )
      }
    } catch {
      // 频次摘要生成失败不阻断咨询。
    }
    const schedule = this.eatingSchedule()
    let mealDigest = ''
    try {
      mealDigest = MealDigest.digest(todayMeals, todayWaterMl, this.dietGroups, now, schedule)
    } catch {
      mealDigest = ''
    }
    if (mealDigest.trim() !== '') {
      systemParts.push(
        `【今日饮食】${mealDigest}\n（这是用户今天在 App 里记录的餐食与结构摘要。回答与饮食相关的问题时据此给具体建议，不要逐项复述；与问题无关时不必提。摘要若写明「今天还没过完」，评价今天时只算已经到时间的餐次，未到时间的餐次不算漏餐；若写明「今日进食窗口已收口」，今天不要再推荐加餐或晚餐。）`,
      )
    }
    try {
      const school = DietSchoolFit.schoolOrDefault(this.dietSchoolId)
      const fit = DietSchoolNote.fit(school.id, todayMeals, todayWaterMl)
      const gapLine = DietSchoolNote.gapLine(todayMeals, fit)
      systemParts.push(
        `【饮食流派偏好】当前倾向「${school.title}」（id=${school.id}）。\n本土化：${DietSchoolFit.localizationNote(school.id)}\n相对该模式今日提醒：${gapLine}\n给食谱/搭配时优先用用户常吃与国内常见食材；橄榄油可用菜籽油/茶油等替代，不要硬推进口小众货。与问题无关时不必展开流派百科。`,
      )
      const staticEatingNote = EatingMethod.staticDigestNote(schedule)
      if (staticEatingNote !== null) {
        systemParts.push(
          `【进食方法/节律】${staticEatingNote}\n（饮食流派与进食方法同时生效：在用户的进食窗口内落实流派营养目标，不要把主动跳过的餐次当漏餐，也不要在窗口外推荐进食。）`,
        )
      }
    } catch {
      // 流派提醒生成失败不阻断咨询。
    }
    let consultDigest = ''
    try {
      consultDigest = ConsultDigest.list(this.consultSessions)
    } catch {
      consultDigest = ''
    }
    if (consultDigest.trim() !== '') {
      systemParts.push(
        `【历史咨询】\n${consultDigest}\n（用户过去在「健康咨询」里问过的对话列表。回答与过往相关时可用 get_consult 工具拉取某段问答要点；不要编造列表之外的内容。）`,
      )
    }
    const skipped = this.skippedNote(t)
    if (skipped !== '') systemParts.push(skipped)
    if (t === AiTopic.INGREDIENTS) {
      if (this.ingredientResult !== null && this.ingredientResult.ok) {
        const ctx = IngredientAdvisorPrompt.contextMessage(this.ingredientResult, this.ingredientRawText) +
          (this.ingredientProductName !== null && this.ingredientProductName.trim() !== '' ? `\n产品名称：${this.ingredientProductName.trim()}` : '')
        systemParts.push(`【当前话题：用户刚扫描的配料表】\n${ctx}`)
      }
    } else if (t === AiTopic.NUTRITION) {
      if (this.result !== null && this.result.ok) {
        const ctx = HealthAdvisorPrompt.contextMessage(this.result, this.currentRawText) +
          (this.currentProductName !== null && this.currentProductName.trim() !== '' ? `\n产品名称：${this.currentProductName.trim()}` : '')
        systemParts.push(`【当前话题：用户刚扫描的营养成分表】\n${ctx}`)
      }
    } else {
      systemParts.push('【当前话题：独立健康咨询】用户没有指定某次扫描。包装扫描用 list_scans / get_scan；餐食与近几天饮食用 list_meals / get_day_diet（系统里的【今日饮食】只覆盖今天）。')
    }
    systemParts.push(`今天是 ${nowText(now)}。`)
    const second = systemParts.filter((p): p is string => p !== null && p.trim() !== '').join('\n\n')
    if (second !== '') payload.push(aiMessage({ role: 'system', content: second }))
    const compacted = ChatContext.compact(history)
    for (const m of compacted) payload.push(m)
    const eatingPlan = EatingMethod.plan(schedule, this.mealsToday, now)
    const liveEatingNote = EatingMethod.liveDigestNote(
      EatingMethod.evaluateDay(
        this.mealsToday,
        this.lastMealBeforeTodayAt,
        this.eatingMethodId,
        schedule,
        now,
      ),
      eatingPlan,
    )
    const trailing: string[] = [nowNote(now, eatingPlan), liveEatingNote ?? '', this.sessionStatus.get(t)?.note() ?? '']
    const trailingText = trailing.filter((s) => s.trim() !== '').join('\n\n')
    if (trailingText !== '') payload.push(aiMessage({ role: 'system', content: trailingText }))
    return payload
  },

  rememberSkipped(this: AppModel, t, questions, answers) {
    const list = this.skippedAsks.get(t) ?? []
    for (const q of questions) {
      const ans = answers[q.id]
      const unanswered = ans === undefined || String(ans).trim() === ''
      const idx = list.findIndex((e) => e.title === q.title)
      if (unanswered) {
        if (idx < 0) list.push({ title: q.title, nudges: 0, important: q.important === true })
      } else if (idx >= 0) {
        list.splice(idx, 1)
      }
    }
    this.skippedAsks.set(t, list)
  },

  skippedNote(this: AppModel, t) {
    const all = this.skippedAsks.get(t) ?? []
    const active = all.filter((e) => e.nudges < (e.important ? MAX_IMPORTANT_NUDGES : MAX_ASK_NUDGES))
    if (active.length === 0) return ''
    for (const e of active) e.nudges += 1
    const important = active.filter((e) => e.important)
    const normal = active.filter((e) => !e.important)
    this.skippedAsks.set(t, active.filter((e) => e.nudges < (e.important ? MAX_IMPORTANT_NUDGES : MAX_ASK_NUDGES)))
    const chat = this.chatOf(t)
    this.setChatState(t, { ...chat, importantSkipped: important.map((e) => e.title) })
    const parts: string[] = []
    if (important.length > 0) {
      const maxNudge = Math.min(MAX_IMPORTANT_NUDGES, Math.max(...important.map((e) => e.nudges)))
      parts.push(
        `【重要信息待补充】用户跳过了这些关键问题：${important.map((e) => e.title).join('、')}。请在本次回答的最前面、正文之前单独一行，明确提醒用户补充（例如「先补一个关键信息：你多大年龄？我按年龄给更准的建议」），语气可以坚定一些但不要责备；不要重复弹同样的选择题。这是第 ${maxNudge} 次提醒，最多 ${MAX_IMPORTANT_NUDGES} 次。`,
      )
    }
    if (normal.length > 0) {
      const maxNudge = Math.min(MAX_ASK_NUDGES, Math.max(...normal.map((e) => e.nudges)))
      parts.push(
        `【待补充信息】用户跳过了这些提问：${normal.map((e) => e.title).join('、')}。请在本次回答最后单独一行用一句话提醒用户方便时补充（例如「方便的话告诉我你的活动量，我可以算得更准」），不要重复弹同样的选择题。这是第 ${maxNudge} 次提醒，最多 ${MAX_ASK_NUDGES} 次，之后不再提。`,
      )
    }
    return parts.join('\n')
  },

  async persistConsult(this: AppModel) {
    const messages = [...this.chatOf(AiTopic.GENERAL).messages]
    if (messages.length === 0) return
    let json = ''
    try {
      json = ConsultChatCodec.encode(messages)
    } catch {
      return
    }
    const now = this.now()
    const sessionId = this.consultSessionId
    const epoch = this.consultEpoch
    const run = async (): Promise<void> => {
      await this.writeOrNotify('这段对话没存进历史', () => {
        if (sessionId === null) {
          const newId = this.database.consultSession.insert({
            title: consultTitle(messages),
            messagesJson: json,
            createdAt: now,
            updatedAt: now,
          })
          if (epoch === this.consultEpoch) {
            this.consultSessionId = newId
            this.currentConsultId = newId
          }
        } else {
          const cur = this.database.consultSession.findById(sessionId)
          if (cur === null) return
          this.database.consultSession.update({ ...cur, messagesJson: json, updatedAt: now })
        }
        this.refreshDerived()
        this.emit()
      })
      const id = this.consultSessionId ?? sessionId
      if (id !== null) await this.autoTitleConsult(id)
    }
    this.persistChain = this.persistChain.then(run, run)
    await this.persistChain
  },

  async autoTitleConsult(this: AppModel, id) {
    const session = this.database.consultSession.findById(id)
    if (session === null) return
    let msgs: AiMessage[] = []
    try {
      msgs = ConsultChatCodec.decode(session.messagesJson)
    } catch {
      return
    }
    const hasAnswer = msgs.some((m) => m.role === 'assistant' && m.content.trim() !== '' && m.toolCalls.length === 0)
    if (!hasAnswer) return
    if (session.title !== consultTitle(msgs)) return
    const cfg = this.readAiSettings()
    if (!cfg.isConfigured) return
    try {
      const text = await this.aiDeps.completeText(
        makeAiSettings({ ...aiSettingsFields(cfg), temperature: 0.3 }),
        ConsultTitles.SYSTEM_PROMPT,
        ConsultTitles.userText(msgs),
        ConsultTitles.MAX_TOKENS,
        ConsultTitles.TIMEOUT_MS,
        AiPurpose.CONSULT_TITLE,
        'off',
      )
      const title = ConsultTitles.parse(text)
      if (title === null || title.trim() === '') return
      await this.writeOrNotify('标题没自动改上，可手动重命名', () => {
        this.database.consultSession.rename(id, title)
        this.refreshDerived()
        this.emit()
      })
    } catch {
      // 自动标题失败保留首问标题。
    }
  },
}

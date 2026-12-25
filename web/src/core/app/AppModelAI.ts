/* [INPUT]: 依赖 ./AppModel 的 AppModel/localDayKey/errorMessage/isCancel 与 topicOfPurpose、./AppModelTypes 的 SkippedAsk/AiDeps、./Navigation 的 AiTopic/Screen、./AppModelMemory 的 flushBacklog、./AppModelConstants 的常量、../ai 的 AiModels/AgentPrompt/AdvisorCapabilities/AskQuestion/ConsultChatCodec/ConsultDigest/ConsultTitles/ConsultStarterAi/DietSchoolSample/HealthAdvisorPrompt/IngredientAdvisorPrompt/MealReview/MealDigest、../data 的 AiSettings/ImagePaths/MemoryRepository、../engine 的 AdvisorKnowledgeLibrary/DietSchoolFit/MealClock/DietGroupRules
 * [OUTPUT]: 导出 aiActions（工具确认、会话流式、结构化提问、咨询历史、开场问题、流派样例）与 AiActions 接口
 * [POS]: src/core/app 的 AI 咨询与会话动作，混入 AppModel.prototype；对应 Android MainViewModel 的 launchAi/askAi/提问续跑/咨询持久化/开场问题/流派样例
 * [PROTOCOL]: 变更时更新头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AppModel } from './AppModel'
import { MAX_ASK_NUDGES, MAX_IMPORTANT_NUDGES, TOOL_CONFIRM_TIMEOUT_MS } from './AppModelConstants'
import { aiSettingsFields, makeAiSettings } from '../data/AiSettings'
import { AiPurpose, aiMessage } from '../ai/AiModels'
import { isCancel, localDayKey, topicOfPurpose } from './AppModel'
import { flushBacklog } from './AppModelMemory'
import { AiTopic, Screen } from './Navigation'
import { AiChatState } from '../ai/AiChatState'
import type { AiChatState as AiChatStateType } from '../ai/AiChatState'
import { AiParams } from '../ai/AiParams'
import type { AiMessage, ConverseResult } from '../ai/AiModels'
import { AdvisorCapabilities } from '../ai/AdvisorCapabilities'
import { AgentPrompt } from '../ai/AgentPrompt'
import { AskQuestions } from '../ai/AskQuestion'
import type { AskRequest } from '../ai/AskQuestion'
import { ChatContext } from '../ai/ChatContext'
import { ConsultChatCodec } from '../ai/ConsultChatCodec'
import { ConsultDigest } from '../ai/ConsultDigest'
import { ConsultStarterAi } from '../ai/ConsultStarterAi'
import { ConsultTitles } from '../ai/ConsultTitles'
import { MealItemsCodec } from '../logic/MealItemsCodec'
import { DietSchoolSample } from '../ai/DietSchoolSample'
import { HealthAdvisorPrompt } from '../ai/HealthAdvisorPrompt'
import { IngredientAdvisorPrompt } from '../ai/IngredientAdvisorPrompt'
import { MealReview } from '../ai/MealReview'
import type { AiSettings } from '../data/AiSettings'
import type { ConsultSessionEntity } from '../data/Entities'
import { ImagePaths } from '../data/ImagePaths'
import { AdvisorKnowledgeLibrary } from '../engine/AdvisorKnowledge'
import { DietSchoolFit } from '../engine/DietSchoolFit'
import { EatingMethod } from '../engine/EatingMethod'
import { MealClock } from '../engine/MealClock'
import { MealDigest } from '../logic/MealDigest'
import { ConsultStarters } from '../logic/ConsultStarters'
import { SeasonalVegetables } from '../engine/SeasonalVegetables'
import { MealWeekStats } from '../logic/MealWeekStats'
import { ScanSessions } from '../data/ScanSessions'
import { DietSchoolNote } from '../logic/DietSchoolNote'

import type { ConsultRuntimeActions } from './AppModelConsult'
import { consultRuntimeActions } from './AppModelConsult'
export interface AiActions extends ConsultRuntimeActions {
  awaitToolConfirm(title: string, detail: string): Promise<boolean>
  resolveToolConfirm(ok: boolean): void
  resetSessionAgentState(topic: AiTopic): void
  refreshConsultStarters(force?: boolean): Promise<void>
  shuffleConsultStarters(): Promise<void>
  generateDietSchoolSample(schoolId?: string | null): Promise<void>
  clearDietSchoolSample(): void
  generateAiInterpretation(): Promise<void>
  askAi(question: string): Promise<void>
  askMany(questions: string[]): Promise<void>
  askAboutSession(items: import('../data/Entities').HistoryEntity[]): Promise<void>
  askAboutDayDiet(kind: string): Promise<void>
  retryAi(): Promise<void>
  stopAi(): void
  clearAiChat(): void
  newConsult(): Promise<void>
  openConsultSession(id: number): Promise<void>
  deleteConsultSession(id: number): Promise<void>
  renameConsultSession(id: number, title: string): Promise<void>
  togglePinConsultSession(id: number): Promise<void>
  attachConsultImage(dataUrl: string): void
  clearConsultImage(): void
  submitAskAnswers(answers: Record<string, string>): Promise<void>
  skipAsk(): Promise<void>
  openProductConsult(): Promise<void>
  openNutritionConsult(): Promise<void>
  startConsultWithQuestion(question: string): Promise<void>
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

export const aiActions: AiActions = {
  awaitToolConfirm(this: AppModel, title, detail): Promise<boolean> {
    this.toolConfirmPending?.resolve(false)
    if (this.toolConfirmPending?.timer) clearTimeout(this.toolConfirmPending.timer)
    return new Promise<boolean>((resolve) => {
      let settled = false
      const settle = (ok: boolean): void => {
        if (settled) return
        settled = true
        if (pending.timer !== null) clearTimeout(pending.timer)
        if (this.toolConfirmPending === pending) this.toolConfirmPending = null
        this.toolConfirm = null
        this.emit()
        resolve(ok)
      }
      const pending = {
        resolve: settle,
        timer: setTimeout(() => settle(false), TOOL_CONFIRM_TIMEOUT_MS) as ReturnType<typeof setTimeout> | null,
      }
      this.toolConfirmPending = pending
      this.toolConfirm = { title, detail }
      this.emit()
    })
  },

  resolveToolConfirm(this: AppModel, ok) {
    this.toolConfirmPending?.resolve(ok)
  },

  resetSessionAgentState(this: AppModel, topic) {
    this.sessionStatus.get(topic)?.clear()
    this.sessionCost.get(topic)?.clear()
    this.pendingReplays.delete(topic)
  },

  async shuffleConsultStarters(this: AppModel) {
    this.startersVariant += 1
    await this.refreshConsultStarters(true)
  },

  async refreshConsultStarters(this: AppModel, force = false) {
    this.startersJob?.abort()
    this.startersJob = null
    if (force && this.startersTimer !== null) {
      clearTimeout(this.startersTimer)
      this.startersTimer = null
    }
    const run = async (): Promise<void> => {
      this.startersTimer = null
      if (this.disposedFlag) return
      try {
        const titles = this.historyForDisplay.map((h) => h.title)
        const scanTitles = titles.filter((t) => ConsultStarters.isFoodTitle(t)).slice(0, 5)
        const mealCount = this.mealsToday.length
        const memoryTexts = this.memories.filter((m) => m.status === 'active').map((m) => m.content).slice(0, 4)
        const recentTitle = this.consultSessions[0]?.title ?? null
        const now = this.now()
        const slot = ConsultStarters.slotOf(now)
        const month = SeasonalVegetables.currentMonth(now)
        const seasonalVegNames = SeasonalVegetables.inSeasonForMonth(month).slice(0, 4).map((v) => v.name)
        const schedule = this.eatingSchedule()
        const eatingPlan = EatingMethod.plan(schedule, this.mealsToday, now)
        const eatingEval = EatingMethod.evaluateDay(
          this.mealsToday,
          this.lastMealBeforeTodayAt,
          this.eatingMethodId,
          schedule,
          now,
        )
        const schoolTitle = DietSchoolFit.schoolOrDefault(this.dietSchoolId).title
        const eatingNote = [
          EatingMethod.staticDigestNote(schedule),
          EatingMethod.liveDigestNote(eatingEval, eatingPlan),
        ]
          .filter((s): s is string => s !== null && s.trim() !== '')
          .join('；')
        const fingerprint = [
          scanTitles.join(','),
          mealCount,
          memoryTexts.join(','),
          recentTitle ?? '',
          slot,
          month,
          this.dietSchoolId,
          eatingPlan.method.id,
          eatingPlan.targetWindowText ?? '',
          eatingPlan.windowPhase,
          this.startersVariant,
        ].join('|')
        if (!force && fingerprint === this.startersFingerprint && this.consultStarters !== ConsultStarters.DEFAULT) return
        const fallback = ConsultStarters.build(
          scanTitles,
          mealCount,
          memoryTexts,
          recentTitle,
          now,
          eatingPlan,
          this.startersVariant,
        )
        const isDefault = this.consultStarters === ConsultStarters.DEFAULT || this.consultStarters.join('|') === ConsultStarters.DEFAULT.join('|')
        if (isDefault || force) {
          this.consultStarters = fallback
          this.emit()
        }
        this.startersFingerprint = fingerprint
        const cfg = this.readAiSettings()
        if (!cfg.isConfigured) {
          this.consultStarters = fallback
          this.emit()
          return
        }
        const ctrl = new AbortController()
        this.startersJob = ctrl
        const text = await this.aiDeps.completeText(
          makeAiSettings({ ...aiSettingsFields(cfg), temperature: 0.78 }),
          ConsultStarterAi.SYSTEM_PROMPT,
          ConsultStarterAi.userText(
            scanTitles,
            mealCount,
            memoryTexts,
            recentTitle,
            slot,
            eatingNote,
            schoolTitle,
            seasonalVegNames,
            this.startersVariant,
          ),
          ConsultStarterAi.MAX_TOKENS,
          ConsultStarterAi.TIMEOUT_MS,
          AiPurpose.CONSULT_STARTERS,
          'off',
          { signal: ctrl.signal },
        )
        if (this.disposedFlag || this.startersJob !== ctrl) return
        const generated = ConsultStarterAi.parse(text)
        if (this.startersFingerprint !== fingerprint) return
        this.consultStarters = generated.length >= 3 ? generated : fallback
        this.emit()
      } catch (err) {
        if (isCancel(err)) return
        const fallback = this.consultStarters
        if (fallback.length === 0) {
          this.consultStarters = [...ConsultStarters.DEFAULT]
          this.emit()
        }
      } finally {
        if (this.startersJob !== null && this.startersJob.signal.aborted) this.startersJob = null
      }
    }
    if (force) {
      await run()
      return
    }
    await new Promise<void>((resolve) => {
      this.startersTimer = setTimeout(() => {
        void run().finally(resolve)
      }, 400)
    })
  },

  async generateDietSchoolSample(this: AppModel, schoolId = null) {
    this.dietSchoolSampleJob?.abort()
    const ctrl = new AbortController()
    this.dietSchoolSampleJob = ctrl
    const id = schoolId ?? this.dietSchoolId
    const school = DietSchoolFit.schoolOrDefault(id)
    const cfg = this.readAiSettings()
    if (!cfg.isConfigured) {
      this.dietSchoolSample = { loading: false, text: '', error: '请先在 AI 设置里配置模型', schoolId: school.id }
      this.emit()
      return
    }
    this.dietSchoolSample = { loading: true, text: '', error: null, schoolId: school.id }
    this.emit()
    try {
      const frequent: [string, string][] = this.frequentFoods.map((f) => [f.name, f.category])
      const frequentNames = new Set<string>(this.frequentFoods.map((f) => f.name))
      const seen = new Set<string>()
      const recent: string[] = []
      for (const meal of this.mealsLast14Days) {
        let foods: Array<{ name: string }> = []
        try {
          foods = MealItemsCodec.decode(meal.itemsJson).foods
        } catch {
          foods = []
        }
        for (const f of foods) {
          const n = f.name.trim()
          if (n === '' || frequentNames.has(n) || seen.has(n)) continue
          seen.add(n)
          recent.push(n)
        }
      }
      const text = await this.aiDeps.completeText(
        cfg,
        DietSchoolSample.systemPrompt(),
        DietSchoolSample.userText(school, frequent, recent, this.eatingSchedule()),
        DietSchoolSample.MAX_TOKENS,
        DietSchoolSample.TIMEOUT_MS,
        AiPurpose.DIET_SCHOOL_SAMPLE,
        'off',
        { signal: ctrl.signal },
      )
      if (this.dietSchoolSampleJob !== ctrl || this.disposedFlag) return
      this.dietSchoolSample = { loading: false, text: text.trim(), error: null, schoolId: school.id }
      this.emit()
    } catch (err) {
      if (isCancel(err) || this.dietSchoolSampleJob !== ctrl) return
      this.dietSchoolSample = { loading: false, text: '', error: errText(err, '生成失败'), schoolId: school.id }
      this.emit()
    } finally {
      if (this.dietSchoolSampleJob === ctrl) this.dietSchoolSampleJob = null
    }
  },

  clearDietSchoolSample(this: AppModel) {
    this.dietSchoolSampleJob?.abort()
    this.dietSchoolSampleJob = null
    const schoolId = this.dietSchoolSample.schoolId || this.dietSchoolId
    this.dietSchoolSample = { loading: false, text: '', error: null, schoolId }
    this.emit()
  },

  async generateAiInterpretation(this: AppModel) {
    const t = this.aiTopic
    const chat = this.chatOf(t)
    if (t === AiTopic.GENERAL) {
      this.setChatState(t, { ...chat, error: null })
      this.emit()
      return
    }
    let first: AiMessage
    if (t === AiTopic.INGREDIENTS) {
      const a = this.ingredientResult
      if (a === null || !a.ok) {
        this.setChatState(t, { ...chat, error: '没有可解读的配料表，请先扫描配料表。' })
        this.emit()
        return
      }
      first = aiMessage({
        role: 'user',
        content: AgentPrompt.INGREDIENT_REQUEST,
        imagePath: ImagePaths.primary(this.ingredientImage),
        hidden: true,
      })
    } else {
      const r = this.result
      if (r === null || !r.ok) {
        this.setChatState(t, { ...chat, error: '没有可解读的分析结果，请先扫描营养成分表。' })
        this.emit()
        return
      }
      first = aiMessage({
        role: 'user',
        content: AgentPrompt.NUTRITION_REQUEST,
        imagePath: ImagePaths.primary(this.resultImage),
        hidden: true,
      })
    }
    this.pendingReplays.delete(t)
    this.setChatState(t, AiChatState({ messages: [first], loading: true }))
    this.emit()
    await this.launchAi(t)
  },

  async askAi(this: AppModel, question) {
    const q = question.trim()
    if (q === '') return
    const t = this.aiTopic
    const chat = this.chatOf(t)
    if (chat.loading) return
    const ask = chat.pendingAsk
    if (ask !== null) {
      const toolMsg = aiMessage({
        role: 'tool',
        content: AskQuestions.freeAnswerText(ask.questions, q),
        toolCallId: ask.toolCallId,
        toolName: AskQuestions.TOOL_NAME,
        toolQuery: AskQuestions.typedSummary(ask.questions, q),
      })
      this.skippedAsks.get(t)?.splice(0)
      const cleared = this.skippedAsks.get(t) ?? []
      cleared.length = 0
      const userMsg = aiMessage({ role: 'user', content: q, imagePath: this.consultImage })
      this.setChatState(t, {
        ...chat,
        messages: [...chat.messages, toolMsg, userMsg],
        streaming: [],
        pendingAsk: null,
        loading: true,
        error: null,
      })
      this.emit()
      this.consultImage = null
      await this.launchAi(t, [...ask.replay, toolMsg, userMsg])
      return
    }
    const userMsg = aiMessage({ role: 'user', content: q, imagePath: this.consultImage })
    this.pendingReplays.delete(t)
    this.setChatState(t, {
      ...chat,
      messages: [...chat.messages, userMsg],
      streaming: [],
      loading: true,
      error: null,
    })
    this.emit()
    this.consultImage = null
    await this.launchAi(t)
  },

  async askMany(this: AppModel, questions) {
    const qs = [...new Set(questions.map((q) => q.trim()).filter((q) => q !== ''))]
    if (qs.length === 0) return
    await this.askAi(AgentPrompt.multiQuestion(qs))
  },

  async askAboutSession(this: AppModel, items) {
    if (items.length === 0) return
    await this.openConsult()
    await this.askAi(ScanSessions.dayReviewQuestion(items))
  },

  async askAboutDayDiet(this: AppModel, kind) {
    const meals = this.mealsToday
    const water = this.waterToday.reduce((s, w) => s + (Number.isFinite(w.ml) ? w.ml : 0), 0)
    if (meals.length === 0 && water <= 0) {
      this.showMessage('先记录一餐，再来问更准')
      return
    }
    const now = this.now()
    const schedule = this.eatingSchedule()
    const plan = EatingMethod.plan(schedule, meals, now)
    let digest = ''
    try {
      digest = MealDigest.digest(meals, water, this.dietGroups, now, schedule)
    } catch {
      digest = ''
    }
    let weekText = ''
    if (this.dietWeekReport.hasContent) {
      weekText = this.dietWeekReport.summary
      if (this.dietWeekReport.concerns.length > 0) weekText += ` 需注意：${this.dietWeekReport.concerns.join('；')}`
      if (this.dietWeekReport.tips.length > 0) weekText += ` 建议：${this.dietWeekReport.tips.join('；')}`
    } else {
      weekText = MealWeekStats.insights(this.mealWeekDays).map((i) => i.text).join('；')
    }
    const rhythmPrefix =
      plan.active && plan.targetWindowText
        ? `我当前采用「${plan.method.title}」（${plan.targetWindowText}，${plan.scheduleSummary}）。`
        : ''
    let question: string
    if (kind === 'plan') {
      if (plan.active && plan.eatingClosedToday) {
        question = `${rhythmPrefix}今日进食窗口已收口，请按今天的膳食短板，帮我配一下${plan.tomorrowFirstMealLabel}，说清楚吃什么、大概多少量（今天不再安排进食）。\n【今日饮食】${digest}`
      } else {
        question = `${rhythmPrefix}帮我按今天的膳食结构，在我的进食节奏内配下一餐能补上短板的搭配，说清楚吃什么、大概多少量。\n【今日饮食】${digest}`
      }
    } else if (kind === 'trend') {
      question = `${rhythmPrefix}结合我最近几天的记录，说说我膳食结构上的趋势，以及最值得改的一点。\n【近 7 天周报】${weekText}\n【今日饮食】${digest}`
    } else {
      question = `${rhythmPrefix}看看我今天的膳食结构，按我当前的进食节律最该补什么、什么时候怎么补？\n【今日饮食】${digest}`
    }
    await this.openConsult()
    await this.askAi(question)
  },

  async retryAi(this: AppModel) {
    const t = this.aiTopic
    const chat = this.chatOf(t)
    const replay = this.pendingReplays.get(t)
    if (chat.messages.length === 0 && !replay) {
      await this.generateAiInterpretation()
      return
    }
    this.setChatState(t, { ...chat, loading: true, error: null, streaming: [] })
    this.emit()
    await this.launchAi(t, replay)
  },

  stopAi(this: AppModel) {
    const t = this.aiTopic
    this.aiJobs.get(t)?.abort()
    this.aiJobs.delete(t)
    this.aiGenerations[t] = (this.aiGenerations[t] ?? 0) + 1
    const chat = this.chatOf(t)
    this.setChatState(t, { ...chat, loading: false, streaming: [], error: '已停止生成' })
    this.emit()
    flushBacklog(this)
  },

  clearAiChat(this: AppModel) {
    const t = this.aiTopic
    this.aiJobs.get(t)?.abort()
    this.aiJobs.delete(t)
    this.aiGenerations[t] = (this.aiGenerations[t] ?? 0) + 1
    this.setChatState(t, AiChatState())
    this.pendingReplays.delete(t)
    this.resetSessionAgentState(t)
    if (t === AiTopic.GENERAL) this.consultEpoch += 1
    this.consultSessionId = null
    this.currentConsultId = null
    this.emit()
  },

  async newConsult(this: AppModel) {
    this.aiJobs.get(AiTopic.GENERAL)?.abort()
    this.aiJobs.delete(AiTopic.GENERAL)
    this.aiGenerations[AiTopic.GENERAL] = (this.aiGenerations[AiTopic.GENERAL] ?? 0) + 1
    this.consultEpoch += 1
    this.aiTopic = AiTopic.GENERAL
    this.setChatState(AiTopic.GENERAL, AiChatState())
    this.pendingReplays.delete(AiTopic.GENERAL)
    this.resetSessionAgentState(AiTopic.GENERAL)
    this.consultSessionId = null
    this.currentConsultId = null
    this.goTo(Screen.CONSULT, false, { error: null })
    this.emit()
    await this.refreshConsultStarters(true)
  },

  async openConsultSession(this: AppModel, id) {
    this.aiJobs.get(AiTopic.GENERAL)?.abort()
    this.aiJobs.delete(AiTopic.GENERAL)
    this.aiGenerations[AiTopic.GENERAL] = (this.aiGenerations[AiTopic.GENERAL] ?? 0) + 1
    this.consultEpoch += 1
    const s = this.database.consultSession.findById(id)
    if (s === null) return
    this.aiTopic = AiTopic.GENERAL
    this.pendingReplays.delete(AiTopic.GENERAL)
    this.resetSessionAgentState(AiTopic.GENERAL)
    let messages: AiMessage[] = []
    try {
      messages = ConsultChatCodec.decode(s.messagesJson)
    } catch {
      messages = []
    }
    this.setChatState(AiTopic.GENERAL, AiChatState({ messages }))
    this.consultSessionId = s.id
    this.currentConsultId = s.id
    this.goTo(Screen.CONSULT, false, { error: null })
    this.emit()
  },

  async deleteConsultSession(this: AppModel, id) {
    const deleted = await this.writeOrNotify('对话没删掉，请再试一次', () => {
      this.database.consultSession.deleteById(id)
      this.refreshDerived()
      this.emit()
    })
    if (deleted && this.consultSessionId === id) {
      this.consultEpoch += 1
      this.consultSessionId = null
      this.currentConsultId = null
      this.setChatState(AiTopic.GENERAL, AiChatState())
      this.pendingReplays.delete(AiTopic.GENERAL)
      this.resetSessionAgentState(AiTopic.GENERAL)
      this.emit()
    }
  },

  async renameConsultSession(this: AppModel, id, title) {
    const t = title.trim().slice(0, 30)
    if (t === '') return
    await this.writeOrNotify('标题没改成，请再试一次', () => {
      this.database.consultSession.rename(id, t)
      this.refreshDerived()
      this.emit()
    })
  },

  async togglePinConsultSession(this: AppModel, id) {
    await this.writeOrNotify('置顶没改成，请再试一次', () => {
      const s = this.database.consultSession.findById(id)
      if (s === null) return
      this.database.consultSession.setPinned(id, !s.pinned)
      this.refreshDerived()
      this.emit()
    })
  },

  attachConsultImage(this: AppModel, dataUrl) {
    this.consultImage = dataUrl
    this.emit()
  },

  clearConsultImage(this: AppModel) {
    if (this.consultImage === null) return
    this.consultImage = null
    this.emit()
  },

  async submitAskAnswers(this: AppModel, answers) {
    const t = this.aiTopic
    const chat = this.chatOf(t)
    const ask = chat.pendingAsk
    if (ask === null) return
    if (chat.loading) return
    const toolMsg = aiMessage({
      role: 'tool',
      content: AskQuestions.answerText(ask.questions, answers),
      toolCallId: ask.toolCallId,
      toolName: AskQuestions.TOOL_NAME,
      toolQuery: AskQuestions.summary(ask.questions, answers),
    })
    this.rememberSkipped(t, ask.questions, answers)
    this.setChatState(t, {
      ...chat,
      messages: [...chat.messages, toolMsg],
      streaming: [],
      pendingAsk: null,
      loading: true,
      error: null,
    })
    this.emit()
    await this.launchAi(t, [...ask.replay, toolMsg])
  },

  async skipAsk(this: AppModel) {
    await this.submitAskAnswers({})
  },

  async openProductConsult(this: AppModel) {
    const info = this.productInfo
    const nutrition = this.productNutrition
    const ingredients = this.productIngredients
    let q = '请帮我解读刚扫描的这款食品'
    if (info.name.trim() !== '') q += `「${info.name.trim()}」`
    q += '：综合营养成分、配料与添加剂，说说值不值得买、有哪些需要注意的地方。'
    const facts: string[] = []
    if (info.manufacturer.trim() !== '') facts.push(`生产厂家：${info.manufacturer.trim()}`)
    if (info.standardCode.trim() !== '') facts.push(`执行标准：${info.standardCode.trim()}`)
    if (info.netContent.trim() !== '') facts.push(`净含量：${info.netContent.trim()}`)
    if (nutrition !== null && nutrition.ok) {
      const p = nutrition.per100
      let line = `营养结论：${nutrition.verdict.title}`
      const energy = p['energy']
      if (energy !== undefined && Number.isFinite(energy)) line += `；能量约 ${Math.trunc(energy * 0.239)} 千卡/100g`
      const sodium = p['sodium']
      if (sodium !== undefined && Number.isFinite(sodium)) line += `；钠 ${Math.trunc(sodium)}mg/100g`
      const sugar = p['sugar']
      if (sugar !== undefined && Number.isFinite(sugar)) line += `；糖 ${sugar}g/100g`
      facts.push(line)
    }
    if (ingredients !== null) {
      let line = `配料 ${ingredients.items.length} 项，添加剂 ${ingredients.additives.length} 种`
      const allergens = Object.keys(ingredients.insights.allergens)
      if (allergens.length > 0) line += `，致敏物质：${allergens.join('、')}`
      facts.push(line)
    }
    if (facts.length > 0) q += `\n已知信息：\n${facts.join('\n')}`
    await this.startConsultWithQuestion(q)
  },

  async openNutritionConsult(this: AppModel) {
    const title = this.resultTitle
    const result = this.result
    let q = '请帮我解读刚扫描的'
    q += title !== null && title.trim() !== '' ? `「${title.trim()}」` : '这份营养成分表'
    q += '：这些数据说明了什么，有哪些需要注意的地方。'
    const facts: string[] = []
    if (result !== null && result.ok) {
      facts.push(`本地结论：${result.verdict.title}。${result.verdict.summary.trim()}`)
      const p = result.per100
      const nums: string[] = []
      const energy = p['energy']
      if (energy !== undefined && Number.isFinite(energy)) nums.push(`能量 ${Math.trunc(energy * 0.239)} 千卡/100g`)
      const protein = p['protein']
      if (protein !== undefined && Number.isFinite(protein)) nums.push(`蛋白质 ${protein}g/100g`)
      const fat = p['fat']
      if (fat !== undefined && Number.isFinite(fat)) nums.push(`脂肪 ${fat}g/100g`)
      const carb = p['carb']
      if (carb !== undefined && Number.isFinite(carb)) nums.push(`碳水 ${carb}g/100g`)
      const sodium = p['sodium']
      if (sodium !== undefined && Number.isFinite(sodium)) nums.push(`钠 ${Math.trunc(sodium)}mg/100g`)
      const sugar = p['sugar']
      if (sugar !== undefined && Number.isFinite(sugar)) nums.push(`糖 ${sugar}g/100g`)
      if (nums.length > 0) facts.push(nums.join('，'))
      const warnings = result.warnings.map((w) => w.msg).filter((s) => s.trim() !== '')
      if (warnings.length > 0) facts.push(`偏高项：${warnings.join('、')}`)
      if (result.verdict.missingCore.length > 0) facts.push(`标签未读到的强制标示项：${result.verdict.missingCore.join('、')}`)
    }
    if (facts.length > 0) q += `\n已知信息：\n${facts.join('\n')}`
    await this.startConsultWithQuestion(q)
  },

  async startConsultWithQuestion(this: AppModel, question) {
    this.aiTopic = AiTopic.GENERAL
    this.setChatState(AiTopic.GENERAL, AiChatState())
    this.pendingReplays.delete(AiTopic.GENERAL)
    this.resetSessionAgentState(AiTopic.GENERAL)
    this.aiJobs.get(AiTopic.GENERAL)?.abort()
    this.aiJobs.delete(AiTopic.GENERAL)
    this.aiGenerations[AiTopic.GENERAL] = (this.aiGenerations[AiTopic.GENERAL] ?? 0) + 1
    this.consultSessionId = null
    this.currentConsultId = null
    this.goTo(Screen.CONSULT, false, { error: null })
    this.emit()
    await this.askAi(question)
  },

  ...consultRuntimeActions,
}

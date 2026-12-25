/**
 * [INPUT]: 咨询页依赖的 AppModel 状态与动作。
 * [OUTPUT]: ConsultApp 局部类型接口（AppModel 尚在并行开发，页面不直接导入 AppModel 类）。
 * [POS]: web/src/features/consult/ConsultApp.ts — 仅供咨询页组件与 useApp<ConsultApp>() 使用。
 * [PROTOCOL]: AppModel 定稿后按 docs/APP_MODEL_CONTRACT.md 核对字段；多出/缺失的成员写进交付报告。
 */
import type { AiChatState } from '../../core/ai/AiChatState'
import type { AiSettings } from '../../core/data/AiSettings'
import type { ConsultSessionEntity } from '../../core/data/Entities'
import type { AiTopic, PendingMemory, Screen } from '../../core/app/Navigation'
import type { AppStore } from '../../ui/app/AppContext'

export type MaybePromise<T = void> = T | Promise<T>

export interface ConsultApp extends AppStore {
  ui: { screen: Screen }
  ai: AiChatState
  aiTopic: AiTopic
  aiSettings: AiSettings
  currentConsultId: number | null
  consultSessions: ConsultSessionEntity[]
  consultStarters: string[]
  consultImage: string | null
  pendingMemories: PendingMemory[]
  showProfileIntro: boolean
  userNickname?: string

  navigate(screen: Screen): MaybePromise
  back(): MaybePromise<boolean>

  askAi(question: string): MaybePromise
  stopAi(): MaybePromise
  retryAi(): MaybePromise
  askMany(questions: string[]): MaybePromise
  submitAskAnswers(answers: Record<string, string>): MaybePromise
  skipAsk(): MaybePromise
  confirmPendingMemory(id: string): MaybePromise
  undoPendingMemory(id: string): MaybePromise
  saveProfileIntro(answers: Record<string, string>): MaybePromise
  dismissProfileIntro(): MaybePromise
  attachConsultImage(dataUrl: string): MaybePromise
  clearConsultImage(): MaybePromise

  newConsult(): MaybePromise
  openConsultSession(id: number): MaybePromise
  deleteConsultSession(id: number): MaybePromise
  renameConsultSession(id: number, title: string): MaybePromise
  togglePinConsultSession(id: number): MaybePromise
  refreshConsultStarters(force?: boolean): MaybePromise
  shuffleConsultStarters?(): MaybePromise

  /** 把消息里的本地图片路径换成可显示的地址（blob/data URL）；没有图时返回 null。 */
  imageUrl(path: string): Promise<string | null>
}

/* [INPUT]: 依赖 ./AiModels 的 AiMessage 类型与 ./AskQuestion 的 AskQuestions.TOOL_NAME */
/* [OUTPUT]: 导出 SessionStatus 类（record、ingest、clear、note）：本会话已做过的工具动作摘要 */
/* [POS]: core/ai 的本会话工具/资料动作状态栏，对应 Android app/ai/SessionStatus.kt；注入第 2 条 system 消息 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import type { AiMessage } from './AiModels'
import { AskQuestions } from './AskQuestion'

/**
 * 本会话内已做过的工具/资料动作摘要，注入第 2 条 system 消息，减少重复检索。
 * 不进产品 UI；只给模型看。文本必须确定性，避免拖垮前缀缓存。
 *
 * Kotlin 的 @Synchronized 在单线程 JS 中不需要；集合用 Set 保持插入顺序。
 */
export class SessionStatus {
  private readonly searches = new Set<string>()
  private readonly fetches = new Set<string>()
  private readonly scans = new Set<string>()
  private readonly additives = new Set<string>()
  private readonly standards = new Set<string>()
  private readonly advisorKnowledge = new Set<string>()
  private readonly memories = new Set<string>()
  private readonly consults = new Set<string>()
  private readonly meals = new Set<string>()
  private readonly other = new Set<string>()

  record(toolName: string, query: string | null): void {
    const q = query?.trim() ?? ''
    if (q.trim() === '') return
    switch (toolName) {
      case 'web_search':
        this.searches.add(clip(q, 48))
        break
      case 'fetch_url':
        this.fetches.add(clip(q, 64))
        break
      case 'get_scan':
        this.scans.add(clip(q, 40))
        break
      case 'list_scans':
        this.scans.add('已列扫描')
        break
      case 'list_meals':
      case 'get_day_diet':
        this.meals.add(clip(q, 40))
        break
      case 'lookup_additive':
        this.additives.add(clip(q, 24))
        break
      case 'lookup_standard':
      case 'save_standard':
        this.standards.add(clip(q, 32))
        break
      case 'lookup_advisor_knowledge':
        this.advisorKnowledge.add(clip(q, 32))
        break
      case 'list_memories':
      case 'save_memory':
      case 'update_memory':
      case 'delete_memory':
        this.memories.add(clip(`${toolName} ${q}`, 40))
        break
      case 'list_consults':
      case 'get_consult':
        this.consults.add(clip(q, 40))
        break
      default:
        if (toolName === AskQuestions.TOOL_NAME) {
          this.other.add('已提问用户')
        } else {
          this.other.add(clip(`${toolName}:${q}`, 40))
        }
        break
    }
  }

  /** 从本轮已产生的 tool 消息里补记（含本地工具与远程工具）。 */
  ingest(messages: AiMessage[]): void {
    for (const m of messages) {
      if (m.role !== 'tool') continue
      const name = m.toolName
      if (name === null) continue
      const tq = m.toolQuery
      const q = tq !== null && tq.trim() !== '' ? tq : m.content.slice(0, 40)
      this.record(name, q)
    }
  }

  clear(): void {
    this.searches.clear()
    this.fetches.clear()
    this.scans.clear()
    this.additives.clear()
    this.standards.clear()
    this.advisorKnowledge.clear()
    this.memories.clear()
    this.consults.clear()
    this.meals.clear()
    this.other.clear()
  }

  /** 给模型看的短状态栏；空则返回空串。 */
  note(): string {
    const parts: string[] = []
    const add = (value: string | null): void => {
      if (value !== null) parts.push(value)
    }
    add(line('已检索', this.searches))
    add(line('已抓取', this.fetches))
    add(line('已读扫描', this.scans))
    add(line('已读饮食', this.meals))
    add(line('已查添加剂', this.additives))
    add(line('已查标准', this.standards))
    add(line('已查顾问知识', this.advisorKnowledge))
    add(line('已用记忆工具', this.memories))
    add(line('已读咨询', this.consults))
    add(line('其它工具', this.other))
    if (parts.length === 0) return ''
    let out = '【本会话已获取】\n'
    for (const part of parts) out += `- ${part}\n`
    out += '（以上资料本会话已拿到；同一事实不要重复 web_search / get_scan / list_meals，除非用户要更新或换来源。）'
    return out
  }
}

function line(label: string, items: ReadonlySet<string>): string | null {
  if (items.size === 0) return null
  const all = Array.from(items)
  const shown = all.slice(0, 4).join('；')
  const more = all.length > 4 ? `…共${all.length}条` : ''
  return `${label}：${shown}${more}`
}

function clip(s: string, max: number): string {
  if (s.length <= max) return s
  return s.slice(0, max - 1).trimEnd() + '…'
}

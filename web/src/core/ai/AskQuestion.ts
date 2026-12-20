/* [INPUT]: 依赖 ./MiniJson 解析工具参数；类型引用 ./AiModels 的 AiMessage（type-only，避免运行期循环） */
/* [OUTPUT]: 导出 AskQuestion/AskRequest 类型、同名工厂与 AskQuestions（TOOL_NAME、SPEC、parse、answerJson、answerText、freeAnswerText、summary、typedSummary、quoteJsonString） */
/* [POS]: core/ai 的结构化提问协议，对应 Android app/ai/AskQuestion.kt；供 AgentTools、AiClient、AppModel 与 UI 共用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { MiniJson } from './MiniJson'
import type { AiMessage } from './AiModels'

/** 模型向用户发起的结构化提问（单选 / 多选 / 滑块 / 自由填写）。 */
export interface AskQuestion {
  id: string
  title: string
  /** single = 单选；multi = 多选；scale = 滑块；text = 自由填写 */
  type: string
  options: string[]
  min: number
  max: number
  step: number
  unit: string
  hint: string
  /** 重要问题：用户跳过后，后续每次回答都要提醒，直到回答或提醒满 5 次。 */
  important: boolean
}

/** 补全 Kotlin data class 默认值的同名工厂。 */
export function AskQuestion(init: Pick<AskQuestion, 'id' | 'title' | 'type'> & Partial<AskQuestion>): AskQuestion {
  return {
    id: init.id,
    title: init.title,
    type: init.type,
    options: init.options ?? [],
    min: init.min ?? 1,
    max: init.max ?? 10,
    step: init.step ?? 1,
    unit: init.unit ?? '',
    hint: init.hint ?? '',
    important: init.important ?? false
  }
}

/** 一次提问请求：toolCallId 用于回传工具结果；replay 是继续对话所需的历史。 */
export interface AskRequest {
  toolCallId: string
  questions: AskQuestion[]
  replay: AiMessage[]
}

export function AskRequest(init: AskRequest): AskRequest {
  return init
}

/** 答案来源：Map 或普通对象（缺失项视为未答）。 */
export type AskAnswers = ReadonlyMap<string, string> | Readonly<Record<string, string | undefined>>

function lookup(answers: AskAnswers, id: string): string {
  if (answers instanceof Map) return answers.get(id) ?? ''
  return (answers as Readonly<Record<string, string | undefined>>)[id] ?? ''
}

function isRecord(v: unknown): v is Record<string, unknown> {
  return typeof v === 'object' && v !== null && !Array.isArray(v)
}

function quote(s: string): string {
  let out = '"'
  for (let i = 0; i < s.length; i++) {
    const c = s[i]
    const code = s.charCodeAt(i)
    if (c === '"') out += '\\"'
    else if (c === '\\') out += '\\\\'
    else if (c === '\n') out += '\\n'
    else if (c === '\r') out += '\\r'
    else if (c === '\t') out += '\\t'
    else if (code < 0x20) out += '\\u' + code.toString(16).padStart(4, '0')
    else out += c
  }
  return out + '"'
}

const TOOL_NAME = 'ask_user_question'

const SPEC = `{
  "type": "function",
  "function": {
    "name": "ask_user_question",
    "description": "向用户提出 1-3 个结构化问题。能枚举的用单选/多选/滑块（用户在界面上点选）；开放性的（口味偏好、忌口的具体食物、常吃的菜、作息等）用 text 让用户自己写，不要硬凑选项。需要了解用户情况才能给出准确建议时使用。",
    "parameters": {
      "type": "object",
      "properties": {
        "questions": {
          "type": "array",
          "minItems": 1,
          "maxItems": 3,
          "items": {
            "type": "object",
            "properties": {
              "id": {"type": "string", "description": "英文短 id，如 age, goal"},
              "title": {"type": "string", "description": "问题，12 字以内"},
              "type": {"type": "string", "enum": ["single", "multi", "scale", "text"]},
              "options": {"type": "array", "items": {"type": "string"}, "description": "single/multi 的选项，2-6 个，每个 8 字以内；text 类型留空"},
              "min": {"type": "integer", "description": "scale 最小值，默认 1"},
              "max": {"type": "integer", "description": "scale 最大值，默认 10"},
              "step": {"type": "integer", "description": "scale 步长，默认 1"},
              "unit": {"type": "string", "description": "scale 单位，如 次/天、碗"},
              "hint": {"type": "string", "description": "补充说明，20 字以内"},
              "important": {"type": "boolean", "description": "是否关键信息（年龄/性别/过敏/疾病等）。为 true 时用户跳过会被多次提醒"}
            },
            "required": ["id", "title", "type"]
          }
        }
      },
      "required": ["questions"]
    }
  }
}`

export const AskQuestions = {
  TOOL_NAME,

  /** 给模型看的工具定义（JSON 文本，直接放进 tools 数组）。 */
  SPEC,

  /** 将字符串转成 JSON 字面量，供工具结果和其它模块复用。 */
  quoteJsonString(value: string): string {
    return quote(value)
  },

  /** 解析模型给的参数；格式有问题时返回空列表，让上层退化成普通文本回复。 */
  parse(argsJson: string): AskQuestion[] {
    let parsed: unknown
    try {
      parsed = MiniJson.parse(argsJson)
    } catch {
      return []
    }
    if (!isRecord(parsed)) return []
    const arr = parsed['questions']
    if (!Array.isArray(arr)) return []
    const out: AskQuestion[] = []
    for (const item of arr.slice(0, 3)) {
      if (!isRecord(item)) continue
      const title = (typeof item['title'] === 'string' ? item['title'] : '').trim()
      if (title.trim().length === 0) continue
      const rawType = typeof item['type'] === 'string' ? item['type'] : 'single'
      const type = ['single', 'multi', 'scale', 'text'].includes(rawType) ? rawType : 'single'
      const rawOptions = Array.isArray(item['options']) ? item['options'] : []
      const options = rawOptions
        .filter((o): o is string => typeof o === 'string')
        .map((o) => o.trim())
        .filter((o) => o.trim().length > 0)
        .slice(0, 6)
      if ((type === 'single' || type === 'multi') && options.length === 0) continue
      const min = typeof item['min'] === 'number' ? Math.trunc(item['min']) : 1
      const rawMax = typeof item['max'] === 'number' ? Math.trunc(item['max']) : 10
      const max = Math.max(rawMax, min + 1)
      const rawId = typeof item['id'] === 'string' ? item['id'] : ''
      const rawImportant = item['important']
      const important =
        typeof rawImportant === 'boolean'
          ? rawImportant
          : typeof rawImportant === 'string'
            ? rawImportant.toLowerCase() === 'true'
            : false
      out.push({
        id: rawId.trim().length > 0 ? rawId : `q${out.length}`,
        title: title.slice(0, 24),
        type,
        options,
        min,
        max,
        step: Math.max(typeof item['step'] === 'number' ? Math.trunc(item['step']) : 1, 1),
        unit: typeof item['unit'] === 'string' ? item['unit'] : '',
        hint: typeof item['hint'] === 'string' ? item['hint'] : '',
        important
      })
    }
    return out
  },

  /** 把用户的选择整理成模型易读的工具结果。 */
  answerJson(questions: AskQuestion[], answers: AskAnswers): string {
    const parts: string[] = []
    for (const q of questions) {
      const v = lookup(answers, q.id).trim()
      if (v.length === 0) continue
      const shown = q.type === 'scale' && q.unit.trim().length > 0 ? `${v} ${q.unit}` : v
      parts.push(`{"question":${quote(q.title)},"answer":${quote(shown)}}`)
    }
    if (parts.length === 0) return '用户跳过了这次提问，没有回答。请直接按已有信息给出建议，不要重复追问。'
    return `{"answers":[${parts.join(',')}]}`
  },

  /** 工具结果的文字形态：一问一答，模型读到和不读 UI 组件完全一样。 */
  answerText(questions: AskQuestion[], answers: AskAnswers): string {
    const lines: string[] = []
    for (const q of questions) {
      const v = lookup(answers, q.id).trim()
      if (v.length === 0) continue
      const shown = q.type === 'scale' && q.unit.trim().length > 0 ? `${v} ${q.unit}` : v
      lines.push(`问：${q.title}\n答：${shown}`)
    }
    if (lines.length === 0) return '用户没有回答这个提问，请按已有信息继续，不要重复追问。'
    return lines.join('\n')
  },

  /** 用户直接打字作答时，把这句话作为整组问题的回答。 */
  freeAnswerText(questions: AskQuestion[], text: string): string {
    return '问：' + questions.map((q) => q.title).join('；') + '\n答：' + text.trim()
  },

  /** 会话里展示的记录：一行一个问题，便于快速扫读。 */
  summary(questions: AskQuestion[], answers: AskAnswers): string {
    if (questions.length === 0) return '问答：已跳过'
    const lines = questions.map((q) => {
      const v = lookup(answers, q.id).trim()
      return q.title + ' = ' + (v.length === 0 ? '未答' : v)
    })
    return '问答：\n' + lines.join('\n')
  },

  /** 用户直接打字作答时的记录摘要，同样一行一个问题。 */
  typedSummary(questions: AskQuestion[], text: string): string {
    const t = text.trim().slice(0, 24)
    if (questions.length <= 1) return '问答：\n' + (questions[0]?.title ?? '提问') + ' = ' + t
    return '问答：\n' + questions.map((q) => q.title + ' = ' + t).join('\n')
  }
}

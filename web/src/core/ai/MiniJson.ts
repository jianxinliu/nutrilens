/* [INPUT]: 仅 JavaScript 语言本身 */
/* [OUTPUT]: MiniJson.parse(text) 解析 JSON 兼容值（对象/数组/字符串/数字/布尔/null），失败抛 Error */
/* [POS]: core/ai 的极简 JSON 解析器，供 AskQuestion 参数与 AI 参数解析使用；数值与错误语义对齐 Android app/ai/AskQuestion.kt 的 MiniJson */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

function isWhitespace(ch: string, code: number): boolean {
  if (code === 0x20 || (code >= 0x09 && code <= 0x0d) || (code >= 0x1c && code <= 0x1f)) return true
  if (code === 0x00a0 || code === 0x2007 || code === 0x202f) return false
  return /[\p{Zs}\p{Zl}\p{Zp}]/u.test(ch)
}

class Parser {
  private i = 0

  constructor(private readonly s: string) {}

  skipWs(): void {
    while (this.i < this.s.length && isWhitespace(this.s[this.i], this.s.charCodeAt(this.i))) this.i++
  }

  parseDocument(): unknown {
    const v = this.value()
    this.skipWs()
    if (this.i < this.s.length) throw new Error('JSON 尾部有多余内容')
    return v
  }

  value(): unknown {
    this.skipWs()
    if (this.i >= this.s.length) throw new Error('JSON 意外结束')
    const c = this.s[this.i]
    if (c === '{') return this.obj()
    if (c === '[') return this.arr()
    if (c === '"') return this.str()
    if (c === 't') return this.lit('true', true)
    if (c === 'f') return this.lit('false', false)
    if (c === 'n') return this.lit('null', null)
    return this.num()
  }

  private lit<T>(word: string, v: T): T {
    if (!this.s.startsWith(word, this.i)) throw new Error('非法字面量')
    this.i += word.length
    return v
  }

  private obj(): Record<string, unknown> {
    const m: Record<string, unknown> = {}
    this.i++
    this.skipWs()
    if (this.i < this.s.length && this.s[this.i] === '}') {
      this.i++
      return m
    }
    for (;;) {
      this.skipWs()
      const k = this.str()
      this.skipWs()
      if (!(this.i < this.s.length && this.s[this.i] === ':')) throw new Error('缺少冒号')
      this.i++
      m[k] = this.value()
      this.skipWs()
      if (this.i < this.s.length && this.s[this.i] === ',') {
        this.i++
        continue
      }
      if (!(this.i < this.s.length && this.s[this.i] === '}')) throw new Error('对象未闭合')
      this.i++
      return m
    }
  }

  private arr(): unknown[] {
    const l: unknown[] = []
    this.i++
    this.skipWs()
    if (this.i < this.s.length && this.s[this.i] === ']') {
      this.i++
      return l
    }
    for (;;) {
      l.push(this.value())
      this.skipWs()
      if (this.i < this.s.length && this.s[this.i] === ',') {
        this.i++
        continue
      }
      if (!(this.i < this.s.length && this.s[this.i] === ']')) throw new Error('数组未闭合')
      this.i++
      return l
    }
  }

  private str(): string {
    if (!(this.i < this.s.length && this.s[this.i] === '"')) throw new Error('应为字符串')
    this.i++
    let out = ''
    while (this.i < this.s.length) {
      const c = this.s[this.i++]
      if (c === '"') return out
      if (c === '\\') {
        if (this.i >= this.s.length) throw new Error('转义不完整')
        const e = this.s[this.i++]
        if (e === '"') out += '"'
        else if (e === '\\') out += '\\'
        else if (e === '/') out += '/'
        else if (e === 'b') out += '\b'
        else if (e === 'f') out += '\f'
        else if (e === 'n') out += '\n'
        else if (e === 'r') out += '\r'
        else if (e === 't') out += '\t'
        else if (e === 'u') {
          if (this.i + 4 > this.s.length) throw new Error('\\u 不完整')
          const hex = this.s.substring(this.i, this.i + 4)
          const code = Number.parseInt(hex, 16)
          if (Number.isNaN(code)) throw new Error('非法数字 ' + hex)
          out += String.fromCharCode(code)
          this.i += 4
        } else throw new Error('非法转义 \\' + e)
      } else out += c
    }
    throw new Error('字符串未闭合')
  }

  private num(): number {
    const start = this.i
    while (this.i < this.s.length && /[0-9.+\-eE]/.test(this.s[this.i])) this.i++
    const t = this.s.substring(start, this.i)
    if (t.length === 0) throw new Error('非法字符 ' + (this.s[start] ?? 'undefined'))
    const n = Number(t)
    if (Number.isNaN(n)) throw new Error('非法数字 ' + t)
    return n
  }
}

export const MiniJson = {
  parse(text: string): unknown {
    return new Parser(text.trim()).parseDocument()
  }
}

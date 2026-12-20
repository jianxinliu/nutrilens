/* [INPUT]: 无外部依赖 */
/* [OUTPUT]: 导出 ToolText（clipWithNotice/cleanText/cleanSite/isUsableUrl/displayTitle） */
/* [POS]: core/ai 的工具结果文本清洗，对应 Android app/ai/ToolText.kt；供 AI 工具循环、来源展示与提示词拼接复用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ./CLAUDE.md */

/**
 * 搜索结果/抓取页面的文本清洗、标题整理与链接校验。
 * 单独成对象是为了能在纯测试里直接测，不依赖运行时。
 */
const SCRIPT = /<(script|style)[^>]*>.*?<\/\1>/gis
const BLOCK_TAG = /<\/?(br|p|div|li|tr|td|th|h[1-6]|table)\s*\/?>/gi
const ANY_TAG = /<[^>]+>/gs
const CONTROL = /[\u0000-\u001f]+/g
const SPACES = /\s+/g

const NAMED_ENTITIES: ReadonlyArray<readonly [string, string]> = [
  ['&amp;', '&'],
  ['&lt;', '<'],
  ['&gt;', '>'],
  ['&quot;', '"'],
  ['&#39;', "'"],
  ['&apos;', "'"],
  ['&nbsp;', ' '],
  ['&mdash;', '—'],
  ['&ndash;', '–'],
  ['&hellip;', '…'],
  ['&middot;', '·'],
]
const DEC_ENTITY = /&#(\d{1,5});/g
const HEX_ENTITY = /&#x([0-9a-fA-F]{1,4});/g

/**
 * 把超长工具结果截到 maxChars，并追加显式截断说明，避免模型误以为看到了全文。
 * 未超长时原样返回。截断说明本身不计入 maxChars，宁可略超也不静默裁切。
 */
function clipWithNotice(text: string, maxChars: number): string {
  if (text.length <= maxChars) return text
  return (
    text.slice(0, maxChars).trimEnd() +
    `\n（已截断，共 ${text.length} 字，当前展示前 ${maxChars} 字；后续内容未提供）`
  )
}

/** 去掉搜索/抓取结果里夹带的 HTML 标签与常见实体，避免把 <em>、<table> 之类原样显示到界面。 */
function cleanText(raw: string): string {
  if (raw.trim().length === 0) return ''
  let t = raw.replace(SCRIPT, ' ').replace(BLOCK_TAG, ' ').replace(ANY_TAG, '')
  for (const [k, v] of NAMED_ENTITIES) {
    t = t.replace(new RegExp(k.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'gi'), v)
  }
  t = t.replace(DEC_ENTITY, (m, group: string) => {
    const code = Number.parseInt(group, 10)
    return Number.isFinite(code) && code >= 32 && code <= 0xffff ? String.fromCharCode(code) : ' '
  })
  t = t.replace(HEX_ENTITY, (m, group: string) => {
    const code = Number.parseInt(group, 16)
    return Number.isFinite(code) && code >= 32 && code <= 0xffff ? String.fromCharCode(code) : ' '
  })
  return t.replace(CONTROL, ' ').replace(SPACES, ' ').trim()
}

const SITE_TAIL = /\s*[|｜].*$/

/** 站名常带「| (.gov)」这类尾巴或重复括号，清掉后更好读。 */
function cleanSite(raw: string): string {
  return cleanText(raw).replace(SITE_TAIL, '').trim().slice(0, 60)
}

/** 链接必须是可直接打开的绝对 http(s) 地址，否则点开只会是错误页。 */
function isUsableUrl(raw: string): boolean {
  const u = raw.trim()
  if (!(u.startsWith('http://') || u.startsWith('https://'))) return false
  const host = u.replace(/^https?:\/\//, '').split('/')[0]
  return host.includes('.') && !host.includes(' ') && host.length <= 253
}

const LATEX_PAREN = /\\\([^)]*\\\)/g
const LATEX_BRACKET = /\\\[[^\]]*\\\]/g
const LATEX_TEXT = /\\text\{([^}]*)\}/g
const LATEX_CMD = /\\[a-zA-Z]+/g
const MATH_CHARS = /[{}^_$]+/g
const LEAD_NUMBER = /^\s*\d+[.、)]\s*/
const DATE_ONLY = /^\d{1,2}\s+[a-z]{3,9}\s+\d{4}$/i
const NUMBER_ONLY = /^[\d\s.,%-]+$/
const HOST_LIKE = /^(https?:\/\/)?([a-z0-9-]+\.)+[a-z]{2,}(\/.*)?$/i
const ALL_CAPS_WORDS = /^[A-Z0-9 &|·.,'’()\-–]+$/

/**
 * PDF/网页抓来的标题常是日期、编号行或 LaTeX 残片，换成能读的展示标题；实在没有可读内容就用站点名。
 * 参考资料是给用户点开看的，宁可只显示站点名，也不要显示 "26 November 2026" 这类噪声。
 */
function displayTitle(rawTitle: string, site: string): string {
  let t = cleanText(rawTitle)
    .replace(LATEX_PAREN, ' ')
    .replace(LATEX_BRACKET, ' ')
    .replace(LATEX_TEXT, '$1')
    .replace(LATEX_CMD, ' ')
    .replace(MATH_CHARS, ' ')
    .replace(LEAD_NUMBER, '')
  t = t.replace(SPACES, ' ').trim()
  const useless =
    t.length < 6 ||
    DATE_ONLY.test(t) ||
    HOST_LIKE.test(t) ||
    (ALL_CAPS_WORDS.test(t) && t.length <= 24) ||
    NUMBER_ONLY.test(t) ||
    t.startsWith('–') ||
    t.startsWith('-') ||
    /Working Group Members/i.test(t) ||
    /Declarations of Interest/i.test(t)
  if (useless) return site.trim()
  return t.length > 90 ? t.slice(0, 88).trimEnd() + '…' : t
}

export const ToolText = {
  clipWithNotice,
  cleanText,
  cleanSite,
  isUsableUrl,
  displayTitle,
}

export { cleanText, cleanSite, clipWithNotice, displayTitle, isUsableUrl }

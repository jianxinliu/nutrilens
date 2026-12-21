/* [INPUT]: 依赖 ./UrlPolicy 的 isPrivateHost */
/* [OUTPUT]: 导出 BaseUrlPolicy.validate(baseUrl) */
/* [POS]: core/ai 的 AI 服务地址明文传输策略，对应 Android app/ai/BaseUrlPolicy.kt；被设置与客户端共用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { UrlPolicy } from './UrlPolicy'

/**
 * AI 服务地址的明文传输策略。
 *
 * 本机与局域网内的自建服务（Ollama、OpenAI 兼容网关）通常只有 http，
 * 公网服务必须走 https：明文会把 API Key 与对话内容暴露给同网络的人。
 */
export const BaseUrlPolicy = {
  validate(baseUrl: string): string | null {
    const raw = baseUrl.trim()
    if (raw === '') return 'Base URL 不能为空'
    const declaredMatch = /^([a-zA-Z][a-zA-Z0-9+.-]*):\/\//.exec(raw)
    const declared = declaredMatch ? declaredMatch[1].toLowerCase() : null
    if (declared !== null && declared !== 'http' && declared !== 'https') return 'Base URL 只支持 http/https'
    const withScheme = declared === null ? `https://${raw}` : raw
    let parsed: URL
    try {
      parsed = new URL(withScheme)
    } catch {
      return 'Base URL 格式无效'
    }
    const scheme = parsed.protocol.replace(/:$/, '')
    if (scheme !== 'http' && scheme !== 'https') return 'Base URL 只支持 http/https'
    const host = parsed.hostname.toLowerCase()
    if (host === '') return 'Base URL 缺少主机名'
    if (scheme === 'https') return null
    const isLoopback =
      host === 'localhost' || host.endsWith('.localhost') || host === '127.0.0.1' || host === '[::1]' || host === '::1'
    if (isLoopback) return null
    if (UrlPolicy.isPrivateHost(host)) {
      const pageProtocol = (globalThis as { location?: { protocol?: string } }).location?.protocol
      if (pageProtocol === 'https:') {
        return '当前为 HTTPS 页面，浏览器会拦截局域网 http 地址（混合内容）；请启用 https 或使用本机 localhost。'
      }
      return null
    }
    return 'http 只允许本机或局域网地址；公网地址请改用 https。'
  }
}

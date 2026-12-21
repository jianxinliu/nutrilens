/* [INPUT]: 仅 JavaScript 语言本身（URL 解析） */
/* [OUTPUT]: 导出 UrlPolicy（validate、isPrivateHost） */
/* [POS]: core/ai 的 fetch_url 公网地址校验，对应 Android app/ai/UrlPolicy.kt；也被 BaseUrlPolicy 复用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * fetch_url 只接受公网 http(s) 地址。
 *
 * 抓取请求由服务商代为执行，本机做同样的校验是为了避免让服务商去访问内网或本机地址，
 * 也避免把带用户名密码的 URL 发给第三方。
 */
export const UrlPolicy = {
  validate(raw: string): string | null {
    const url = raw.trim()
    if (url === '') return 'url 不能为空'
    if (!url.startsWith('http://') && !url.startsWith('https://')) return '只支持 http/https 地址'
    let parsed: URL
    try {
      parsed = new URL(url)
    } catch {
      return 'url 格式无效'
    }
    const host = parsed.hostname.toLowerCase()
    if (host === '') return 'url 缺少主机名'
    if (parsed.username !== '' || parsed.password !== '') return 'url 不能包含用户名或密码'
    if (host === 'localhost' || host.endsWith('.localhost')) return '不能抓取本机地址'
    if (host.endsWith('.local') || host.endsWith('.internal')) return '不能抓取内网地址'
    if (UrlPolicy.isPrivateHost(host)) return '不能抓取内网地址'
    return null
  },

  isPrivateHost(host: string): boolean {
    const h = host.trim().replace(/^\[/, '').replace(/\]$/, '').toLowerCase()
    // 只有含冒号才按 IPv6 判断：否则 fda.gov、fcc.gov 这类域名会被前缀误伤
    if (h.includes(':')) {
      return (
        h === '::' ||
        h === '::1' ||
        h.startsWith('::ffff:') ||
        h.startsWith('fe80:') ||
        h.startsWith('fc') ||
        h.startsWith('fd')
      )
    }
    const parts = h.split('.')
    if (parts.length !== 4) return false
    const nums: number[] = []
    for (const part of parts) {
      if (!/^[+-]?\d+$/.test(part)) return false
      const n = Number(part)
      if (!Number.isInteger(n)) return false
      nums.push(n)
    }
    if (nums.some((n) => n < 0 || n > 255)) return false
    if (nums[0] === 0 || nums[0] === 10 || nums[0] === 127) return true
    if (nums[0] === 169 && nums[1] === 254) return true
    if (nums[0] === 172 && nums[1] >= 16 && nums[1] <= 31) return true
    if (nums[0] === 192 && nums[1] === 168) return true
    if (nums[0] === 100 && nums[1] >= 64 && nums[1] <= 127) return true
    return false
  }
}

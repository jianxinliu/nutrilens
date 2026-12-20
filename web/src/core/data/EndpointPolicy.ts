/**
 * 备份恢复时的服务端配置合并规则。
 *
 * 备份文件可能被转发或存进云盘，因此不能把备份里的服务地址和本机已有的 API Key 拼在一起：
 * 地址不同时只保留本机配置；地址相同时才采用备份里的 provider/model；
 * Key 优先用备份里的，备份没带 Key 时保留本机的。
 */
export interface EndpointDestination {
  provider: string
  baseUrl: string
  model: string
  apiKey: string
}

function normalize(url: string): string {
  return url.trim().replace(/\/+$/, '').toLowerCase()
}

export const EndpointPolicy = {
  /** 忽略首尾空白、末尾斜杠与大小写后比较。 */
  sameEndpoint(imported: string, current: string): boolean {
    return normalize(imported) === normalize(current)
  },

  merge(current: EndpointDestination, imported: EndpointDestination): EndpointDestination {
    // 本机还没配过地址（全新安装、换机后第一次恢复）：没有本地配置需要保护，
    // 直接采用备份里的端点；否则换机后 AI 配置永远恢复不回来。
    if (current.baseUrl.trim().length === 0) {
      return {
        provider: imported.provider.trim().length > 0 ? imported.provider : current.provider,
        baseUrl: imported.baseUrl,
        model: imported.model.trim().length > 0 ? imported.model : current.model,
        apiKey: imported.apiKey.trim().length > 0 ? imported.apiKey : current.apiKey
      }
    }
    if (!EndpointPolicy.sameEndpoint(imported.baseUrl, current.baseUrl)) return { ...current }
    return {
      provider: imported.provider.trim().length > 0 ? imported.provider : current.provider,
      baseUrl: imported.baseUrl,
      model: imported.model.trim().length > 0 ? imported.model : current.model,
      apiKey: imported.apiKey.trim().length > 0 ? imported.apiKey : current.apiKey
    }
  }
}

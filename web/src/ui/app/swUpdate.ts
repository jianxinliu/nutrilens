/**
 * [INPUT]: 依赖浏览器的 navigator.serviceWorker 与 document 的 visibilitychange 事件
 * [OUTPUT]: 导出 subscribeServiceWorkerUpdate(listener): () => void；模块加载即监听 controllerchange，页面回到前台时主动检查更新
 * [POS]: ui/app 的 Service Worker 更新监听；AppShell 订阅后用全局轻提示给出「新版本已就绪 / 刷新」；无浏览器环境时为空实现
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/ui/CLAUDE.md
 */

type UpdateListener = () => void

const container: ServiceWorkerContainer | null =
  typeof navigator !== 'undefined' && 'serviceWorker' in navigator ? navigator.serviceWorker : null

// 首次访问时 controller 为空，SW 首次接管不代表有新版本；先静默记下已受控，之后的接管才算新版本。
let controlled = container?.controller != null
let updateReady = false
const listeners = new Set<UpdateListener>()

function notifyReady(): void {
  if (!controlled) {
    controlled = true
    return
  }
  if (updateReady) return
  updateReady = true
  for (const listener of [...listeners]) listener()
}

if (container !== null && typeof document !== 'undefined') {
  container.addEventListener('controllerchange', notifyReady)
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState !== 'visible') return
    void container
      .getRegistration()
      .then((registration) => registration?.update())
      .catch(() => undefined)
  })
}

/**
 * 订阅更新就绪事件；已就绪时立即回调一次，多个订阅者各自独立解绑。
 * vite-plugin-pwa 的 autoUpdate 会让新 SW 直接接管，旧页面仍在运行旧资源，需要刷新才生效。
 */
export function subscribeServiceWorkerUpdate(listener: UpdateListener): () => void {
  listeners.add(listener)
  if (updateReady) listener()
  return () => {
    listeners.delete(listener)
  }
}

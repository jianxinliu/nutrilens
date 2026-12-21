/* [INPUT]: 依赖 React 的 useEffect/useState、AppModel.open、AppProvider/AppShell、基础样式与 ui/app/lastTab 的上次 tab 读取 */
/* [OUTPUT]: 导出默认 App 组件：打开本地数据库与 AppModel 并恢复上次 tab，渲染启动态/错误态/应用外壳 */
/* [POS]: 浏览器入口组件；main.tsx 渲染它；负责异步启动资源与 AppProvider 注入，不承担页面与导航逻辑 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md */
import { useEffect, useState } from 'react'
import { AppModel } from './core/app/AppModel'
import { AppProvider } from './ui/app/AppContext'
import { AppShell } from './ui/app/AppShell'
import { readLastTab } from './ui/app/lastTab'
import { BrandLeafLensIcon } from './ui/components/BrandIcons'
import './ui/app/AppShell.css'
import './styles/theme.css'
import './styles/base.css'

/** 同一页面里 StrictMode 会重复执行副作用；复用一个打开结果，避免重复初始化 IndexedDB。 */
let opening: Promise<AppModel> | null = null
function openModel(): Promise<AppModel> {
  if (!opening) {
    opening = AppModel.open().then((model) => {
      // 刷新或 PWA 被系统回收后重载：首帧前回到上次停留的 tab，页面挂载后自行刷新数据。
      const last = readLastTab()
      if (last !== model.ui.screen) model.applyScreen(last)
      return model
    })
  }
  return opening
}

export default function App() {
  const [model, setModel] = useState<AppModel | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    setError(null)
    if (attempt > 0) opening = null
    openModel().then(
      (opened) => {
        if (!cancelled) setModel(opened)
      },
      (reason) => {
        if (!cancelled) setError(reason instanceof Error ? reason.message : String(reason))
      },
    )
    return () => {
      cancelled = true
    }
  }, [attempt])

  if (error) {
    return (
      <div className="nl-boot">
        <BrandLeafLensIcon size={44} selected={false} tint="var(--brand)" />
        <h1 className="nl-boot-title">食鉴打不开本地数据</h1>
        <p className="nl-boot-text">{error}</p>
        <p className="nl-boot-hint">如果浏览器禁用了本地存储或处于无痕模式，数据无法保存。换普通窗口后重试。</p>
        <button type="button" className="nl-modal-primary" onClick={() => setAttempt((n) => n + 1)}>
          重试
        </button>
      </div>
    )
  }

  if (!model) {
    return (
      <div className="nl-boot" role="status" aria-live="polite">
        <BrandLeafLensIcon size={44} selected={false} tint="var(--brand)" />
        <h1 className="nl-boot-title">食鉴</h1>
        <p className="nl-boot-text">正在打开你的饮食手账…</p>
      </div>
    )
  }

  return (
    <AppProvider value={model}>
      <AppShell />
    </AppProvider>
  )
}

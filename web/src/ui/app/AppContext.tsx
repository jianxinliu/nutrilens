/**
 * [INPUT]: 依赖 react 的 createContext/useContext/useCallback/useSyncExternalStore 与 ReactNode
 * [OUTPUT]: 导出 AppStore、AppProvider、useApp、useAppState
 * [POS]: 页面与 AppModel 之间的唯一连接点；页面用 useApp 读取状态并调用动作，useAppState 订阅整体状态版本触发重渲染
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/ui/CLAUDE.md
 */
import { createContext, useCallback, useContext, useRef, useSyncExternalStore, type ReactNode } from 'react'

/** AppModel 必须实现的最小存储契约：订阅变更并暴露一个会变化的版本快照。 */
export interface AppStore {
  subscribe(listener: () => void): () => void
  getStateVersion(): unknown
}

const AppContext = createContext<AppStore | null>(null)

export function AppProvider({ value, children }: { value: AppStore; children: ReactNode }) {
  return <AppContext.Provider value={value}>{children}</AppContext.Provider>
}

/**
 * 读取 AppModel。页面按自己用到的成员声明局部接口，例如 `useApp<HomeApp>()`；
 * 真实 AppModel 只需在结构上满足该局部接口。
 */
export function useApp<T extends AppStore>(): T {
  const value = useContext(AppContext)
  if (!value) throw new Error('useApp 必须在 AppProvider 内使用')
  return value as T
}

/** 订阅 AppModel 的整体状态版本；任意状态写入后触发当前组件重渲染。 */
export function useAppState(app: AppStore): void {
  // 方法引用脱离实例会丢失 this；用箭头函数绑定到具体 app，并在 app 变化时换订阅。
  const subscribe = useCallback((onChange: () => void) => app.subscribe(onChange), [app])
  const getSnapshot = useCallback(() => app.getStateVersion(), [app])
  useSyncExternalStore(subscribe, getSnapshot, getSnapshot)
}

/** 细粒度订阅：仅当 selector 返回值发生变化（Object.is）时重渲染，避免流式输出等高频更新牵连外壳。 */
export function useAppSelector<T extends AppStore, S>(app: T, selector: (store: T) => S): S {
  const selectorRef = useRef(selector)
  selectorRef.current = selector
  const subscribe = useCallback((onChange: () => void) => app.subscribe(onChange), [app])
  const getSnapshot = useCallback(() => selectorRef.current(app), [app])
  return useSyncExternalStore(subscribe, getSnapshot, getSnapshot)
}

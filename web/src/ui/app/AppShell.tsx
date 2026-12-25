/* [INPUT]: 依赖 React hooks、Navigation 的页面枚举与 UiState、AppMessage、AppContext、keyboardViewport、lastTab、BrandIcons 与全部功能页组件、AppShell.css */
/* [OUTPUT]: 导出 AppShell：按 app.ui.screen 渲染页面，提供五 tab 底栏、主题同步、浏览器返回、上次 tab 记录、键盘可视视口变量、SW 新版本刷新提示、轻提示、错误/调试/工具确认/处理中浮层与前台恢复 */
/* [POS]: 浏览器端根外壳，对齐 Android AppRoot；页面组件不自行持有导航与全局浮层；App.tsx 提供 AppProvider */
/* [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md */
import { Component, Suspense, lazy, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { Screen, TAB_ROOTS, type UiState } from '../../core/app/Navigation'
import type { AppMessage } from '../../core/logic/AppMessage'
import { useApp, useAppSelector, type AppStore } from './AppContext'
import { resolveKeyboardViewport } from './keyboardViewport'
import { writeLastTab } from './lastTab'
import { isScrollLocked } from './scrollLock'
import { subscribeServiceWorkerUpdate } from './swUpdate'
import { AppIcon, BrandLeafLensIcon, type IconName } from '../components/BrandIcons'
import { AppMessageHost } from '../components/AppMessageHost'
import { HomeScreenView } from '../../features/home/HomeScreenView'

// 非首屏页面按需懒加载，显著降低首屏 JS 体积与解析开销。
const HistoryScreenView = lazy(() => import('../../features/home/HistoryScreenView').then((m) => ({ default: m.HistoryScreenView })))
const ResultScreenView = lazy(() => import('../../features/results/ResultScreenView').then((m) => ({ default: m.ResultScreenView })))
const IngredientResultScreenView = lazy(() => import('../../features/results/IngredientResultScreenView').then((m) => ({ default: m.IngredientResultScreenView })))
const ProductResultScreenView = lazy(() => import('../../features/results/ProductResultScreenView').then((m) => ({ default: m.ProductResultScreenView })))
const MealDayScreenView = lazy(() => import('../../features/meal/MealDayScreenView').then((m) => ({ default: m.MealDayScreenView })))
const MealConfirmScreenView = lazy(() => import('../../features/meal/MealConfirmScreenView').then((m) => ({ default: m.MealConfirmScreenView })))
const MealWeekScreenView = lazy(() => import('../../features/meal/MealWeekScreenView').then((m) => ({ default: m.MealWeekScreenView })))
const DietSchoolScreenView = lazy(() => import('../../features/meal/DietSchoolScreenView').then((m) => ({ default: m.DietSchoolScreenView })))
const MealScanScreenView = lazy(() => import('../../features/scan/MealScanScreenView').then((m) => ({ default: m.MealScanScreenView })))
const ScanScreenView = lazy(() => import('../../features/scan/ScanScreenView').then((m) => ({ default: m.ScanScreenView })))
const AiAdvisorScreenView = lazy(() => import('../../features/consult/AiAdvisorScreenView').then((m) => ({ default: m.AiAdvisorScreenView })))
const ProfileScreenView = lazy(() => import('../../features/settings/ProfileScreenView').then((m) => ({ default: m.ProfileScreenView })))
const AppearanceScreenView = lazy(() => import('../../features/settings/AppearanceScreenView').then((m) => ({ default: m.AppearanceScreenView })))
const AiSettingsScreenView = lazy(() => import('../../features/settings/AiSettingsScreenView').then((m) => ({ default: m.AiSettingsScreenView })))
const MemoryScreenView = lazy(() => import('../../features/settings/MemoryScreenView').then((m) => ({ default: m.MemoryScreenView })))
const AboutScreenView = lazy(() => import('../../features/settings/AboutScreenView').then((m) => ({ default: m.AboutScreenView })))
const UsageScreenView = lazy(() => import('../../features/settings/UsageScreenView').then((m) => ({ default: m.UsageScreenView })))
const AdditiveLibraryScreenView = lazy(() => import('../../features/reference/AdditiveLibraryScreenView').then((m) => ({ default: m.AdditiveLibraryScreenView })))
const BodyMetricScreenView = lazy(() => import('../../features/reference/BodyMetricScreenView').then((m) => ({ default: m.BodyMetricScreenView })))
const FoodStandardScreenView = lazy(() => import('../../features/reference/FoodStandardScreenView').then((m) => ({ default: m.FoodStandardScreenView })))
const GlycemicIndexScreenView = lazy(() => import('../../features/reference/GlycemicIndexScreenView').then((m) => ({ default: m.GlycemicIndexScreenView })))
const SeasonalVegetableScreenView = lazy(() => import('../../features/reference/SeasonalVegetableScreenView').then((m) => ({ default: m.SeasonalVegetableScreenView })))
const FoodHerbSafetyScreenView = lazy(() => import('../../features/reference/FoodHerbSafetyScreenView').then((m) => ({ default: m.FoodHerbSafetyScreenView })))
const ManualEntryScreenView = lazy(() => import('../../features/reference/ManualEntryScreenView').then((m) => ({ default: m.ManualEntryScreenView })))

interface ToolConfirmLike {
  id: number
  title: string
  detail: string
}

/** shell 实际用到的 AppModel 成员；页面各自声明更窄的局部接口。 */
interface ShellApp extends AppStore {
  ui: UiState
  appMessage: AppMessage | null
  toolConfirm: ToolConfirmLike | null
  screenStack: { readonly size: number }
  themeMode: string
  fontSize: string
  visualStyle: string
  navigate(screen: Screen): void
  back(): boolean
  dismissMessage(): void
  showMessage(text: string, tone?: 'INFO' | 'SUCCESS' | 'WARNING' | 'ERROR', durationMs?: number, actionLabel?: string | null, onAction?: (() => void) | null): void
  dismissError(): void
  dismissDebug(): void
  cancelProcessing?(): void
  resolveToolConfirm(ok: boolean): void
  maybeTidyMemories?(): void
  maybePromptBackup?(): void
  maybeRefreshWeekReportBadge?(): void
  refreshDayReviewIfVisible?(): void
}

const TABS: ReadonlyArray<Readonly<{ screen: Screen; label: string; icon: IconName }>> = [
  { screen: Screen.HOME, label: '首页', icon: 'home' },
  { screen: Screen.HISTORY, label: '记录', icon: 'history' },
  { screen: Screen.MEAL, label: '饮食', icon: 'utensils' },
  { screen: Screen.CONSULT, label: '咨询', icon: 'chat' },
  { screen: Screen.SETTINGS, label: '我的', icon: 'person' },
]

const FONT_SCALES: Record<string, number> = { small: 0.9, default: 1, large: 1.12, xlarge: 1.24 }

function DelayedFallback() {
  const [visible, setVisible] = useState(false)
  useEffect(() => {
    const timer = window.setTimeout(() => setVisible(true), 150)
    return () => window.clearTimeout(timer)
  }, [])
  if (!visible) return null
  return (
    <div className="nl-lazy-fallback" role="status" aria-live="polite">
      <BrandLeafLensIcon size={28} selected={false} tint="var(--brand)" />
      <span>正在打开…</span>
    </div>
  )
}

function useOnlineStatus(): boolean {
  const [online, setOnline] = useState(() => (typeof navigator === 'undefined' ? true : navigator.onLine !== false))
  useEffect(() => {
    const onOnline = () => setOnline(true)
    const onOffline = () => setOnline(false)
    window.addEventListener('online', onOnline)
    window.addEventListener('offline', onOffline)
    return () => {
      window.removeEventListener('online', onOnline)
      window.removeEventListener('offline', onOffline)
    }
  }, [])
  return online
}

class ChunkErrorBoundary extends Component<
  { resetKey: Screen; children: ReactNode },
  { hasError: boolean }
> {
  state = { hasError: false }

  static getDerivedStateFromError(): { hasError: boolean } {
    return { hasError: true }
  }

  componentDidUpdate(prevProps: { resetKey: Screen }) {
    if (prevProps.resetKey !== this.props.resetKey && this.state.hasError) {
      this.setState({ hasError: false })
    }
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="nl-boot">
          <BrandLeafLensIcon size={40} selected={false} tint="var(--brand)" />
          <h1 className="nl-boot-title">页面加载失败</h1>
          <p className="nl-boot-text">可能网络暂时中断或应用刚刚更新了版本，刷新一下即可恢复。</p>
          <button type="button" className="nl-modal-primary" onClick={() => window.location.reload()}>
            刷新页面
          </button>
        </div>
      )
    }
    return this.props.children
  }
}

function ScreenBody({ screen }: { screen: Screen }): ReactNode {
  switch (screen) {
    case Screen.HOME:
      return <HomeScreenView />
    case Screen.HISTORY:
      return <HistoryScreenView />
    case Screen.MEAL:
      return <MealDayScreenView />
    case Screen.CONSULT:
    case Screen.AI:
      return <AiAdvisorScreenView />
    case Screen.SETTINGS:
      return <ProfileScreenView />
    case Screen.SCAN:
      return <ScanScreenView />
    case Screen.MEAL_SCAN:
      return <MealScanScreenView />
    case Screen.MEAL_CONFIRM:
      return <MealConfirmScreenView />
    case Screen.RESULT:
      return <ResultScreenView />
    case Screen.MANUAL:
      return <ManualEntryScreenView />
    case Screen.ABOUT:
      return <AboutScreenView />
    case Screen.INGREDIENT_RESULT:
      return <IngredientResultScreenView />
    case Screen.ADDITIVES:
      return <AdditiveLibraryScreenView />
    case Screen.USAGE:
      return <UsageScreenView />
    case Screen.MEMORY:
      return <MemoryScreenView />
    case Screen.AI_SETTINGS:
      return <AiSettingsScreenView />
    case Screen.APPEARANCE:
      return <AppearanceScreenView />
    case Screen.PRODUCT_RESULT:
      return <ProductResultScreenView />
    case Screen.FOOD_STANDARDS:
      return <FoodStandardScreenView />
    case Screen.GLYCEMIC:
      return <GlycemicIndexScreenView />
    case Screen.SEASONAL_VEGETABLES:
      return <SeasonalVegetableScreenView />
    case Screen.FOOD_HERB_SAFETY:
      return <FoodHerbSafetyScreenView />
    case Screen.MEAL_WEEK:
      return <MealWeekScreenView />
    case Screen.DIET_SCHOOL:
      return <DietSchoolScreenView />
    case Screen.BODY_METRIC:
      return <BodyMetricScreenView />
    default:
      return null
  }
}

export function AppShell() {
  const app = useApp<ShellApp>()
  // 外壳仅订阅导航/外观/全局浮层变化，避免 AI 流式输出等高频更新带动整棵外壳重渲染。
  useAppSelector(app, (s) =>
    [
      s.ui.screen,
      s.screenStack?.size ?? 0,
      s.themeMode,
      s.fontSize,
      s.visualStyle,
      s.appMessage?.id ?? '',
      s.toolConfirm?.id ?? '',
      s.ui.processing ? '1' : '0',
      s.ui.statusText ?? '',
      s.ui.error ?? '',
      s.ui.debugText === null ? 'N' : `S:${s.ui.debugText}`,
    ].join('\u0001'),
  )
  const screen = app.ui.screen
  const showTabs = TAB_ROOTS.has(screen)
  const toast = app.appMessage
  const depth = app.screenStack?.size ?? 0

  // 切页方向：子页进栈从右推入，返回出栈从左进入，tab 切换保持淡入。
  const previousNav = useRef({ screen, depth })
  let enterClass = 'screen-enter'
  if (previousNav.current.screen !== screen) {
    if (depth < previousNav.current.depth) enterClass = 'screen-enter screen-enter--pop'
    else if (depth > previousNav.current.depth) enterClass = 'screen-enter screen-enter--push'
  }
  useLayoutEffect(() => {
    previousNav.current = { screen, depth }
  }, [screen, depth])

  // 原生式滚动：五个 tab 各自记住滚动位置，进入子页从顶部开始；点当前 tab 回到顶部。
  const scrollPositions = useRef(new Map<Screen, number>())
  const previousScreen = useRef<Screen>(screen)
  const activeScreen = useRef<Screen>(screen)
  useLayoutEffect(() => {
    activeScreen.current = screen
    const previous = previousScreen.current
    if (previous === screen) return
    previousScreen.current = screen
    const saved = TAB_ROOTS.has(screen) ? scrollPositions.current.get(screen) : undefined
    window.scrollTo(0, saved ?? 0)
  }, [screen])
  useEffect(() => {
    const onScroll = () => {
      if (isScrollLocked()) return
      if (activeScreen.current === screen) scrollPositions.current.set(screen, window.scrollY)
    }
    onScroll()
    window.addEventListener('scroll', onScroll, { passive: true })
    return () => window.removeEventListener('scroll', onScroll)
  }, [screen])

  // 记住停留的 tab：iOS 主屏 Web App 被系统回收后重载时，App 在首帧前恢复到这一页。
  useEffect(() => {
    writeLastTab(screen)
  }, [screen])

  // 新版本 Service Worker 接管后提示刷新：当前页面仍在运行旧资源，刷新才会切到新版本。
  useEffect(() => {
    return subscribeServiceWorkerUpdate(() => {
      app.showMessage('新版本已就绪', 'SUCCESS', 0, '刷新', () => window.location.reload())
    })
  }, [app])

  // iOS 开键盘时布局视口不变：按可视视口高度与偏移写 CSS 变量，把咨询页和遮罩层钉在键盘上方。
  useEffect(() => {
    const viewport = window.visualViewport
    if (!viewport) return
    let frame = 0
    const root = document.documentElement
    const apply = () => {
      frame = 0
      const next = resolveKeyboardViewport({
        innerHeight: window.innerHeight,
        height: viewport.height,
        offsetTop: viewport.offsetTop,
        scale: viewport.scale,
      })
      if (next.open) {
        root.style.setProperty('--nl-vv-height', `${next.height}px`)
        root.style.setProperty('--nl-vv-top', `${next.top}px`)
      } else {
        root.style.removeProperty('--nl-vv-height')
        root.style.removeProperty('--nl-vv-top')
      }
      root.classList.toggle('nl-keyboard-open', next.open)
    }
    const schedule = () => {
      if (frame === 0) frame = requestAnimationFrame(apply)
    }
    apply()
    viewport.addEventListener('resize', schedule)
    viewport.addEventListener('scroll', schedule)
    window.addEventListener('resize', schedule)
    return () => {
      viewport.removeEventListener('resize', schedule)
      viewport.removeEventListener('scroll', schedule)
      window.removeEventListener('resize', schedule)
      if (frame !== 0) cancelAnimationFrame(frame)
      root.classList.remove('nl-keyboard-open')
      root.style.removeProperty('--nl-vv-height')
      root.style.removeProperty('--nl-vv-top')
    }
  }, [])

  // iOS 主屏 Web App 没有 Safari 的边缘返回手势：左侧 16px 起手右滑返回上一页。
  const subpageRef = useRef(!showTabs)
  subpageRef.current = !showTabs
  useEffect(() => {
    const standalone =
      window.matchMedia('(display-mode: standalone)').matches ||
      (navigator as Navigator & { standalone?: boolean }).standalone === true
    if (!standalone) return
    let tracking = false
    let startX = 0
    let startY = 0
    const blockedTarget = (target: EventTarget | null): boolean => {
      if (!(target instanceof Element)) return false
      if (target.closest('input, textarea, select, [contenteditable="true"]')) return true
      if (
        target.closest(
          'dialog[open], .meal-modal-root, .nl-overlay, .home-modal-root, .st-overlay, .consult-sheet-layer, .consult-dialog-layer',
        )
      ) {
        return true
      }
      for (let node: Element | null = target; node; node = node.parentElement) {
        const style = getComputedStyle(node)
        if ((style.overflowX === 'auto' || style.overflowX === 'scroll') && node.scrollWidth > node.clientWidth + 8) {
          return true
        }
      }
      return false
    }
    const onStart = (event: TouchEvent) => {
      tracking = false
      if (!subpageRef.current || event.touches.length !== 1 || blockedTarget(event.target)) return
      const touch = event.touches[0]
      tracking = touch.clientX <= 16 && touch.clientY > 50
      startX = touch.clientX
      startY = touch.clientY
    }
    const onEnd = (event: TouchEvent) => {
      if (!tracking) return
      tracking = false
      const touch = event.changedTouches[0]
      if (!touch) return
      const dx = touch.clientX - startX
      const dy = Math.abs(touch.clientY - startY)
      if (dx >= 72 && dy <= 48 && dx > dy * 1.5) app.back()
    }
    const onCancel = () => {
      tracking = false
    }
    window.addEventListener('touchstart', onStart, { passive: true })
    window.addEventListener('touchend', onEnd, { passive: true })
    window.addEventListener('touchcancel', onCancel, { passive: true })
    return () => {
      window.removeEventListener('touchstart', onStart)
      window.removeEventListener('touchend', onEnd)
      window.removeEventListener('touchcancel', onCancel)
    }
  }, [])

  // 外观：把设置写入根元素，页面 CSS 通过变量跟随。
  useEffect(() => {
    const root = document.documentElement
    const media = window.matchMedia('(prefers-color-scheme: dark)')
    const apply = () => {
      const resolved = app.themeMode === 'dark' || (app.themeMode !== 'light' && media.matches) ? 'dark' : 'light'
      const style = app.visualStyle || 'bento'
      root.dataset.theme = resolved
      root.dataset.style = style
      root.style.setProperty('--font-scale', String(FONT_SCALES[app.fontSize] ?? 1))
      const meta = document.querySelector('meta[name="theme-color"]')
      if (meta) {
        const themeColor =
          resolved === 'dark'
            ? style === 'aurora'
              ? '#11100F'
              : style === 'neo'
                ? '#171512'
                : '#141210'
            : style === 'aurora'
              ? '#F2F7F5'
              : style === 'neo'
                ? '#F8F3E6'
                : '#FBF9F6'
        meta.setAttribute('content', themeColor)
      }
    }
    apply()
    media.addEventListener('change', apply)
    return () => media.removeEventListener('change', apply)
  }, [app, app.themeMode, app.fontSize, app.visualStyle])

  // 浏览器历史与 Hash 严格 1:1 对齐：
  // - 5 个主 Tab 深度恒为 0，任意子页深度 >= 1；
  // - 入栈 pushState、同深 replaceState、应用内返回通过 history.go(-delta) 真正消费浏览器历史，
  //   避免应用内返回与系统返回键/右滑混用时历史栈错位跳变。
  const effectiveDepth = TAB_ROOTS.has(screen) ? 0 : Math.max(1, depth)
  const fromPopRef = useRef(false)
  const ignorePopRef = useRef(0)
  const lastScreenRef = useRef<Screen | null>(null)
  const historyDepthRef = useRef(0)
  const appRef = useRef(app)
  appRef.current = app

  useEffect(() => {
    const hashOf = (s: Screen) => `#/${s.toLowerCase()}`
    const onPop = (event: PopStateEvent) => {
      const currentApp = appRef.current
      if (ignorePopRef.current > 0) {
        ignorePopRef.current -= 1
        // 自触发的 history.go(-delta) 完成后，确保地址栏 Hash 与当前真实页面一致。
        const curScreen = currentApp.ui.screen
        const curDepth = TAB_ROOTS.has(curScreen) ? 0 : Math.max(1, currentApp.screenStack?.size ?? 0)
        historyDepthRef.current = curDepth
        window.history.replaceState({ nl: true, depth: curDepth, screen: curScreen }, '', hashOf(curScreen))
        return
      }
      const state = event.state as { nl?: boolean; screen?: Screen; depth?: number } | null
      const targetDepth = typeof state?.depth === 'number' ? state.depth : 0
      if (targetDepth > historyDepthRef.current) {
        // 阻止浏览器「前进」导致地址栏与内存状态分裂，拉回当前深度。
        ignorePopRef.current += 1
        window.history.go(historyDepthRef.current - targetDepth)
        return
      }
      historyDepthRef.current = targetDepth
      fromPopRef.current = true
      if (!currentApp.back()) {
        // 已在首页根页：不再强行 pushState 死锁浏览器返回键。
        fromPopRef.current = false
        lastScreenRef.current = currentApp.ui.screen
      }
    }
    window.addEventListener('popstate', onPop)
    if (lastScreenRef.current === null) {
      const initScreen = appRef.current.ui.screen
      const initDepth = TAB_ROOTS.has(initScreen) ? 0 : Math.max(1, appRef.current.screenStack?.size ?? 0)
      lastScreenRef.current = initScreen
      historyDepthRef.current = initDepth
      window.history.replaceState({ nl: true, depth: initDepth, screen: initScreen }, '', hashOf(initScreen))
    }
    return () => window.removeEventListener('popstate', onPop)
  }, [])

  useEffect(() => {
    const hashOf = (s: Screen) => `#/${s.toLowerCase()}`
    if (fromPopRef.current) {
      fromPopRef.current = false
      lastScreenRef.current = screen
      historyDepthRef.current = effectiveDepth
      window.history.replaceState({ nl: true, depth: effectiveDepth, screen }, '', hashOf(screen))
      return
    }
    if (lastScreenRef.current === screen && historyDepthRef.current === effectiveDepth) return
    lastScreenRef.current = screen
    if (effectiveDepth > historyDepthRef.current) {
      historyDepthRef.current = effectiveDepth
      window.history.pushState({ nl: true, depth: effectiveDepth, screen }, '', hashOf(screen))
    } else if (effectiveDepth < historyDepthRef.current) {
      const delta = effectiveDepth - historyDepthRef.current
      historyDepthRef.current = effectiveDepth
      ignorePopRef.current += 1
      window.history.go(delta)
    } else {
      window.history.replaceState({ nl: true, depth: effectiveDepth, screen }, '', hashOf(screen))
    }
  }, [screen, effectiveDepth])

  // 回到前台时执行幂等检查（整理记忆、备份提醒、周报标记、当日点评刷新）。
  useEffect(() => {
    const run = () => {
      if (document.visibilityState !== 'visible') return
      app.maybeTidyMemories?.()
      app.maybePromptBackup?.()
      app.maybeRefreshWeekReportBadge?.()
      app.refreshDayReviewIfVisible?.()
    }
    run()
    document.addEventListener('visibilitychange', run)
    return () => document.removeEventListener('visibilitychange', run)
  }, [app])

  const error = app.ui.error
  const debug = app.ui.debugText
  const confirm = app.toolConfirm
  const online = useOnlineStatus()

  return (
    <div
      className={[
        'app-shell',
        showTabs ? 'app-shell--tabs' : '',
        !online ? 'app-shell--offline' : '',
      ]
        .filter(Boolean)
        .join(' ')}
    >
      {!online && (
        <div className="nl-offline-bar" role="status" aria-live="polite">
          当前离线：可查看历史、查百科与手动记录，AI 识别联网后可用
        </div>
      )}
      <main className="app-main">
        <div className={enterClass} key={screen === Screen.AI ? Screen.CONSULT : screen}>
          <ChunkErrorBoundary resetKey={screen}>
            <Suspense fallback={<DelayedFallback />}>
              <ScreenBody screen={screen} />
            </Suspense>
          </ChunkErrorBoundary>
        </div>
      </main>

      {showTabs && (
        <nav className="tabbar" aria-label="主导航">
          {TABS.map((tab) => {
            const active = tab.screen === screen
            return (
              <button
                key={tab.screen}
                type="button"
                className={active ? 'tab tab-active' : 'tab'}
                aria-current={active ? 'page' : undefined}
                onClick={() => {
                  if (active) {
                    window.scrollTo({ top: 0, behavior: 'smooth' })
                    return
                  }
                  app.navigate(tab.screen)
                }}
              >
                <AppIcon name={tab.icon} size={20} className="tab-icon" />
                <span>{tab.label}</span>
              </button>
            )
          })}
        </nav>
      )}

      <AppMessageHost message={toast} onDismiss={() => app.dismissMessage()} />

      {app.ui.processing && (
        <div className="nl-overlay" role="alert" aria-live="assertive">
          <div className="nl-processing">
            <BrandLeafLensIcon size={38} selected={false} />
            <p>{app.ui.statusText || '处理中…'}</p>
            {app.cancelProcessing && (
              <button
                type="button"
                className="nl-processing__cancel"
                onClick={() => app.cancelProcessing?.()}
              >
                取消
              </button>
            )}
          </div>
        </div>
      )}

      {error && (
        <div className="nl-overlay" role="dialog" aria-modal="true" aria-label="出错提示">
          <div className="nl-modal">
            <h2>出了点问题</h2>
            <p className="nl-modal-text">{error}</p>
            <div className="nl-modal-actions">
              <button type="button" className="nl-modal-primary" onClick={() => app.dismissError()}>
                知道了
              </button>
            </div>
          </div>
        </div>
      )}

      {debug !== null && (
        <div className="nl-overlay" role="dialog" aria-modal="true" aria-label="识别文字">
          <div className="nl-modal nl-modal-wide">
            <h2>未能解析，识别到的文字如下</h2>
            <pre className="nl-debug-text">{debug.trim() || '（没有识别到任何文字）'}</pre>
            <div className="nl-modal-actions">
              <button type="button" className="nl-modal-primary" onClick={() => app.dismissDebug()}>
                关闭
              </button>
            </div>
          </div>
        </div>
      )}

      {confirm && (
        <div className="nl-overlay" role="dialog" aria-modal="true" aria-label={confirm.title}>
          <div className="nl-modal">
            <h2>{confirm.title}</h2>
            <p className="nl-modal-text">{confirm.detail}</p>
            <div className="nl-modal-actions">
              <button type="button" className="nl-modal-ghost" onClick={() => app.resolveToolConfirm(false)}>
                取消
              </button>
              <button type="button" className="nl-modal-primary" onClick={() => app.resolveToolConfirm(true)}>
                允许
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

/* [INPUT]: 依赖 React hooks、Navigation 的页面枚举与 UiState、AppMessage、AppContext、keyboardViewport、lastTab、BrandIcons 与全部功能页组件、AppShell.css */
/* [OUTPUT]: 导出 AppShell：按 app.ui.screen 渲染页面，提供五 tab 底栏、主题同步、浏览器返回、上次 tab 记录、键盘可视视口变量、SW 新版本刷新提示、轻提示、错误/调试/工具确认/处理中浮层与前台恢复 */
/* [POS]: 浏览器端根外壳，对齐 Android AppRoot；页面组件不自行持有导航与全局浮层；App.tsx 提供 AppProvider */
/* [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md */
import { useEffect, useLayoutEffect, useRef, type ReactNode } from 'react'
import { Screen, TAB_ROOTS, type UiState } from '../../core/app/Navigation'
import type { AppMessage } from '../../core/logic/AppMessage'
import { useApp, useAppState, type AppStore } from './AppContext'
import { resolveKeyboardViewport } from './keyboardViewport'
import { writeLastTab } from './lastTab'
import { subscribeServiceWorkerUpdate } from './swUpdate'
import { AppIcon, BrandLeafLensIcon, type IconName } from '../components/BrandIcons'
import { AppMessageHost } from '../components/AppMessageHost'
import { HomeScreenView } from '../../features/home/HomeScreenView'
import { HistoryScreenView } from '../../features/home/HistoryScreenView'
import { ResultScreenView } from '../../features/results/ResultScreenView'
import { IngredientResultScreenView } from '../../features/results/IngredientResultScreenView'
import { ProductResultScreenView } from '../../features/results/ProductResultScreenView'
import { MealDayScreenView } from '../../features/meal/MealDayScreenView'
import { MealConfirmScreenView } from '../../features/meal/MealConfirmScreenView'
import { MealWeekScreenView } from '../../features/meal/MealWeekScreenView'
import { DietSchoolScreenView } from '../../features/meal/DietSchoolScreenView'
import { MealScanScreenView } from '../../features/scan/MealScanScreenView'
import { ScanScreenView } from '../../features/scan/ScanScreenView'
import { AiAdvisorScreenView } from '../../features/consult/AiAdvisorScreenView'
import { ProfileScreenView } from '../../features/settings/ProfileScreenView'
import { AppearanceScreenView } from '../../features/settings/AppearanceScreenView'
import { AiSettingsScreenView } from '../../features/settings/AiSettingsScreenView'
import { MemoryScreenView } from '../../features/settings/MemoryScreenView'
import { AboutScreenView } from '../../features/settings/AboutScreenView'
import { UsageScreenView } from '../../features/settings/UsageScreenView'
import { AdditiveLibraryScreenView } from '../../features/reference/AdditiveLibraryScreenView'
import { BodyMetricScreenView } from '../../features/reference/BodyMetricScreenView'
import { FoodStandardScreenView } from '../../features/reference/FoodStandardScreenView'
import { GlycemicIndexScreenView } from '../../features/reference/GlycemicIndexScreenView'
import { ManualEntryScreenView } from '../../features/reference/ManualEntryScreenView'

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
  useAppState(app)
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
      if (target.closest('dialog[open], .meal-modal-root, .nl-overlay')) return true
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
      if (dx >= 72 && dy <= 48 && dx > dy * 1.5) window.history.back()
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
      root.dataset.theme = resolved
      root.dataset.style = app.visualStyle || 'bento'
      root.style.setProperty('--font-scale', String(FONT_SCALES[app.fontSize] ?? 1))
      const meta = document.querySelector('meta[name="theme-color"]')
      if (meta) meta.setAttribute('content', resolved === 'dark' ? '#141210' : '#FAF7F2')
    }
    apply()
    media.addEventListener('change', apply)
    return () => media.removeEventListener('change', apply)
  }, [app, app.themeMode, app.fontSize, app.visualStyle])

  // 浏览器返回键：交给 AppModel.back 决定回到上一页还是无动作。
  const pendingPop = useRef(false)
  const lastPushed = useRef<Screen | null>(null)
  useEffect(() => {
    const onPop = () => {
      pendingPop.current = true
      if (!app.back()) {
        pendingPop.current = false
        window.history.pushState({ screen: app.ui.screen }, '')
        lastPushed.current = app.ui.screen
      }
    }
    window.addEventListener('popstate', onPop)
    return () => window.removeEventListener('popstate', onPop)
  }, [app])
  useEffect(() => {
    if (pendingPop.current) {
      pendingPop.current = false
      lastPushed.current = screen
      return
    }
    if (lastPushed.current !== screen) {
      lastPushed.current = screen
      window.history.pushState({ screen }, '')
    }
  }, [screen])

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

  return (
    <div className={showTabs ? 'app-shell app-shell--tabs' : 'app-shell'}>
      <main className="app-main">
        <div className={enterClass} key={screen === Screen.AI ? Screen.CONSULT : screen}>
          <ScreenBody screen={screen} />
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

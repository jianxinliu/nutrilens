/* [INPUT]: 依赖 ../../core/app/Navigation 的 Screen 与 TAB_ROOTS */
/* [OUTPUT]: 导出 LAST_TAB_KEY、TabStorage、parseLastTab、readLastTab、writeLastTab */
/* [POS]: src/ui/app 的 tab 记忆层：刷新或 PWA 被系统重载后回到上次停留的 tab；只接受 tab 根页，其余读作 HOME */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import { Screen, TAB_ROOTS } from '../../core/app/Navigation'

/** `nl_` 前缀的界面状态键，与设置键（theme_mode 等）分开。 */
export const LAST_TAB_KEY = 'nl_last_tab'

export interface TabStorage {
  getItem(key: string): string | null
  setItem(key: string, value: string): void
}

/** 只把五个 tab 根页当作可恢复值；未知值与二级页一律回到 HOME。 */
export function parseLastTab(raw: string | null): Screen {
  if (raw === null) return Screen.HOME
  for (const screen of TAB_ROOTS) {
    if (screen === raw) return screen
  }
  return Screen.HOME
}

/** localStorage 被禁用或读取抛错时返回 HOME，不影响启动。 */
export function readLastTab(storage?: Pick<TabStorage, 'getItem'>): Screen {
  try {
    return parseLastTab((storage ?? window.localStorage).getItem(LAST_TAB_KEY))
  } catch {
    // 隐私模式或本地存储不可用：按默认首页启动。
    return Screen.HOME
  }
}

/** 只有停在 tab 根页时记录；写入失败不阻塞当前导航。 */
export function writeLastTab(screen: Screen, storage?: Pick<TabStorage, 'setItem'>): void {
  if (!TAB_ROOTS.has(screen)) return
  try {
    ;(storage ?? window.localStorage).setItem(LAST_TAB_KEY, screen)
  } catch {
    // 存储配额不足或被禁用：放弃记忆，当前导航继续。
  }
}

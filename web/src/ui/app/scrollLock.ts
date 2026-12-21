/* [INPUT]: 依赖浏览器 DOM（document.body / window.scrollY / window.scrollTo） */
/* [OUTPUT]: 导出 acquireScrollLock(): () => void，引用计数锁滚动并在 iOS Safari 防止背景穿透 */
/* [POS]: ui/app 的共享滚动锁工具，供各类弹层/抽屉复用，避免嵌套弹层提前解锁或 iOS 滚动穿透 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 web/src/ui/CLAUDE.md */

let lockCount = 0
let savedScrollY = 0
let savedStyles: {
  overflow: string
  position: string
  top: string
  left: string
  right: string
  width: string
} | null = null

/** 当前是否处于弹层滚动锁定中。 */
export function isScrollLocked(): boolean {
  return lockCount > 0
}

/** 锁定底层页面滚动（支持嵌套引用计数 + iOS 固定定位防穿透），返回释放函数。 */
export function acquireScrollLock(): () => void {
  if (typeof document === 'undefined' || typeof window === 'undefined') return () => undefined
  if (lockCount === 0) {
    const style = document.body.style
    savedScrollY = window.scrollY
    savedStyles = {
      overflow: style.overflow,
      position: style.position,
      top: style.top,
      left: style.left,
      right: style.right,
      width: style.width,
    }
    style.overflow = 'hidden'
    style.position = 'fixed'
    style.top = `-${savedScrollY}px`
    style.left = '0'
    style.right = '0'
    style.width = '100%'
  }
  lockCount += 1
  let released = false
  return () => {
    if (released) return
    released = true
    lockCount = Math.max(0, lockCount - 1)
    if (lockCount === 0 && savedStyles) {
      const style = document.body.style
      style.overflow = savedStyles.overflow
      style.position = savedStyles.position
      style.top = savedStyles.top
      style.left = savedStyles.left
      style.right = savedStyles.right
      style.width = savedStyles.width
      savedStyles = null
      window.scrollTo(0, savedScrollY)
    }
  }
}

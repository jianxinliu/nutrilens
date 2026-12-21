/* [INPUT]: 依赖 DOM 的 document 与 addEventListener/removeEventListener，无框架依赖 */
/* [OUTPUT]: 导出 installZoomLock(doc?)：拦截 iOS 双指缩放手势并返回卸载函数 */
/* [POS]: 浏览器入口挂载前调用的缩放锁；配合 index.html viewport 与 base.css 的 touch-action 阻止页面缩放 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../CLAUDE.md */

type ZoomDocument = Pick<Document, 'addEventListener' | 'removeEventListener'>

/**
 * 阻止页面缩放：iOS Safari 忽略 viewport 的 user-scalable=no，
 * 需要拦截专有的 gesture 事件与多指 touch 才能锁住界面。
 */
export function installZoomLock(doc: ZoomDocument = document): () => void {
  const stopGesture = (event: Event) => {
    event.preventDefault()
  }
  const stopMultiTouch = (event: Event) => {
    const touches = (event as TouchEvent).touches
    if (touches != null && touches.length > 1) event.preventDefault()
  }
  const options: AddEventListenerOptions = { passive: false }
  doc.addEventListener('gesturestart', stopGesture, options)
  doc.addEventListener('gesturechange', stopGesture, options)
  doc.addEventListener('touchstart', stopMultiTouch, options)
  doc.addEventListener('touchmove', stopMultiTouch, options)
  return () => {
    doc.removeEventListener('gesturestart', stopGesture, options)
    doc.removeEventListener('gesturechange', stopGesture, options)
    doc.removeEventListener('touchstart', stopMultiTouch, options)
    doc.removeEventListener('touchmove', stopMultiTouch, options)
  }
}

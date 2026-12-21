/* [INPUT]: 无外部依赖；消费 window.innerHeight 与 visualViewport 的 height/offsetTop/scale
 * [OUTPUT]: 导出 KeyboardViewport 与 resolveKeyboardViewport 纯函数
 * [POS]: src/ui/app 的键盘可视区换算；AppShell 用它写入 --nl-vv-height/--nl-vv-top 与 nl-keyboard-open
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/ui/app/CLAUDE.md
 */

export interface KeyboardViewportInput {
  /** 布局视口高度（未扣除键盘）；iOS Safari 开键盘时不变，Android resizes-content 时会变小。 */
  innerHeight: number
  /** window.visualViewport.height；键盘遮挡后的可视高度。 */
  height: number
  /** window.visualViewport.offsetTop；可视视口相对布局视口的竖向偏移。 */
  offsetTop: number
  /** window.visualViewport.scale；双指缩放时不为 1。 */
  scale: number
}

export interface KeyboardViewport {
  /** 可视视口是否处于键盘遮挡状态。 */
  open: boolean
  /** 键盘打开时的可视高度，写入 --nl-vv-height；未打开时为 0，CSS 不采用。 */
  height: number
  /** 键盘打开时的可视顶部偏移，写入 --nl-vv-top；未打开时为 0。 */
  top: number
}

/** iOS 键盘高度普遍 ≥ 216pt；用 120px 落差判定，过滤地址栏伸缩与双指缩放。 */
const KEYBOARD_GAP_PX = 120

export function resolveKeyboardViewport(input: KeyboardViewportInput): KeyboardViewport {
  if (input.scale > 1.01) {
    return { open: false, height: 0, top: 0 }
  }
  const open = input.innerHeight - input.height > KEYBOARD_GAP_PX
  if (!open) {
    return { open: false, height: 0, top: 0 }
  }
  return { open: true, height: Math.max(0, input.height), top: Math.max(0, input.offsetTop) }
}

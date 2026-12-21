/* [INPUT]: 依赖 Vitest 与 ./keyboardViewport 的 resolveKeyboardViewport */
/* [OUTPUT]: 覆盖键盘落差判定、Android 已缩放、平移偏移、双指缩放与阈值边界 */
/* [POS]: src/ui/app 的纯函数单测，不依赖真实浏览器视口 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

import { describe, expect, test } from 'vitest'
import { resolveKeyboardViewport } from './keyboardViewport'

const base = { innerHeight: 844, height: 844, offsetTop: 0, scale: 1 }

describe('resolveKeyboardViewport', () => {
  test('无键盘时保持关闭且不写高度', () => {
    expect(resolveKeyboardViewport(base)).toEqual({ open: false, height: 0, top: 0 })
  })

  test('iOS 键盘遮挡布局视口时按可视高度打开', () => {
    expect(resolveKeyboardViewport({ ...base, height: 520 })).toEqual({ open: true, height: 520, top: 0 })
  })

  test('Android resizes-content 下布局与可视等高，视为未开键盘', () => {
    expect(resolveKeyboardViewport({ ...base, innerHeight: 520, height: 520 })).toEqual({ open: false, height: 0, top: 0 })
  })

  test('可视视口被平移时带出顶部偏移', () => {
    expect(resolveKeyboardViewport({ ...base, height: 520, offsetTop: 64 })).toEqual({
      open: true,
      height: 520,
      top: 64,
    })
  })

  test('双指缩放不当作键盘', () => {
    expect(resolveKeyboardViewport({ ...base, height: 560, scale: 1.5 })).toEqual({
      open: false,
      height: 0,
      top: 0,
    })
  })

  test('地址栏伸缩的小落差不算键盘', () => {
    expect(resolveKeyboardViewport({ ...base, height: 760 })).toEqual({ open: false, height: 0, top: 0 })
  })

  test('落差超过 120px 才打开，偏移不为负', () => {
    expect(resolveKeyboardViewport({ ...base, height: 724 })).toEqual({ open: false, height: 0, top: 0 })
    expect(resolveKeyboardViewport({ ...base, height: 723, offsetTop: -12 })).toEqual({
      open: true,
      height: 723,
      top: 0,
    })
  })
})

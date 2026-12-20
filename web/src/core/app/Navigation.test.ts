/**
 * [INPUT]: 依赖 ./Navigation 的 Screen、ScreenBackStack
 * [OUTPUT]: 验证返回栈语义 8 个用例（对应 Android vm/ScreenBackStackTest）
 * [POS]: 导航纯逻辑的单元测试
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { Screen, ScreenBackStack } from './Navigation'

describe('ScreenBackStack', () => {
  test('逐级返回按进入顺序回退', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.SCAN)
    stack.record(Screen.SCAN, Screen.RESULT)

    expect(stack.pop()).toBe(Screen.SCAN)
    expect(stack.pop()).toBe(Screen.HOME)
    expect(stack.pop()).toBeNull()
  })

  test('结果页进 AI 设置后返回到结果页', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.SCAN)
    stack.record(Screen.SCAN, Screen.RESULT)
    stack.record(Screen.RESULT, Screen.AI_SETTINGS)

    expect(stack.pop()).toBe(Screen.RESULT)
  })

  test('记录页打开历史结果后返回到记录页', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HISTORY, Screen.PRODUCT_RESULT)

    expect(stack.pop()).toBe(Screen.HISTORY)
  })

  test('结果页打开添加剂百科后返回到结果页', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.SCAN)
    stack.record(Screen.SCAN, Screen.INGREDIENT_RESULT)
    stack.record(Screen.INGREDIENT_RESULT, Screen.ADDITIVES)

    expect(stack.pop()).toBe(Screen.INGREDIENT_RESULT)
  })

  test('切到底部 tab 根页面时清空返回栈', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.SCAN)
    stack.record(Screen.SCAN, Screen.RESULT)
    stack.record(Screen.RESULT, Screen.MEAL)

    expect(stack.pop()).toBeNull()
  })

  test('回到栈顶页时弹栈而不是压入重复项', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.SCAN)
    stack.record(Screen.SCAN, Screen.RESULT)
    // 结果页「重新拍照」：目标页正是栈顶的扫描页
    stack.record(Screen.RESULT, Screen.SCAN)

    expect(stack.pop()).toBe(Screen.HOME)
    expect(stack.pop()).toBeNull()
  })

  test('替换当前页不留返回记录', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.SCAN)
    stack.record(Screen.SCAN, Screen.RESULT, true)

    expect(stack.pop()).toBeNull()
  })

  test('同一页面之间不记录', () => {
    const stack = new ScreenBackStack()
    stack.record(Screen.HOME, Screen.HOME)

    expect(stack.pop()).toBeNull()
  })
})

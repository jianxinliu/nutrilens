/* [INPUT]: 依赖 Vitest 与 ./lastTab 的 LAST_TAB_KEY、parseLastTab、readLastTab、writeLastTab */
/* [OUTPUT]: 覆盖 tab 根页解析、二级页拒绝、存储读写与异常回落 */
/* [POS]: src/ui/app 的 tab 记忆单测，用内存存储代替 localStorage */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import { describe, expect, test } from 'vitest'
import { Screen } from '../../core/app/Navigation'
import { LAST_TAB_KEY, parseLastTab, readLastTab, writeLastTab } from './lastTab'

function memoryStorage(initial: Record<string, string> = {}) {
  const data = new Map(Object.entries(initial))
  return {
    getItem: (key: string) => data.get(key) ?? null,
    setItem: (key: string, value: string) => {
      data.set(key, value)
    },
    snapshot: () => Object.fromEntries(data),
  }
}

describe('parseLastTab', () => {
  test('缺失时回到首页', () => {
    expect(parseLastTab(null)).toBe(Screen.HOME)
  })

  test('五个 tab 根页原样恢复', () => {
    expect(parseLastTab('HOME')).toBe(Screen.HOME)
    expect(parseLastTab('HISTORY')).toBe(Screen.HISTORY)
    expect(parseLastTab('MEAL')).toBe(Screen.MEAL)
    expect(parseLastTab('CONSULT')).toBe(Screen.CONSULT)
    expect(parseLastTab('SETTINGS')).toBe(Screen.SETTINGS)
  })

  test('二级页即使枚举值合法也回到首页', () => {
    expect(parseLastTab(Screen.ABOUT)).toBe(Screen.HOME)
    expect(parseLastTab(Screen.SCAN)).toBe(Screen.HOME)
    expect(parseLastTab(Screen.AI)).toBe(Screen.HOME)
  })

  test('未知文本回到首页', () => {
    expect(parseLastTab('')).toBe(Screen.HOME)
    expect(parseLastTab('meal')).toBe(Screen.HOME)
    expect(parseLastTab('__proto__')).toBe(Screen.HOME)
  })
})

describe('readLastTab', () => {
  test('按存储键读取并解析', () => {
    const storage = memoryStorage({ [LAST_TAB_KEY]: 'MEAL' })
    expect(readLastTab(storage)).toBe(Screen.MEAL)
  })

  test('没有记录时回到首页', () => {
    expect(readLastTab(memoryStorage())).toBe(Screen.HOME)
  })

  test('读取抛错时回到首页', () => {
    const storage = {
      getItem: () => {
        throw new Error('storage disabled')
      },
    }
    expect(readLastTab(storage)).toBe(Screen.HOME)
  })
})

describe('writeLastTab', () => {
  test('记录 tab 根页', () => {
    const storage = memoryStorage()
    writeLastTab(Screen.CONSULT, storage)
    expect(storage.snapshot()).toEqual({ [LAST_TAB_KEY]: 'CONSULT' })
  })

  test('忽略二级页，不覆盖上次的 tab', () => {
    const storage = memoryStorage({ [LAST_TAB_KEY]: 'MEAL' })
    writeLastTab(Screen.ABOUT, storage)
    writeLastTab(Screen.MEAL_WEEK, storage)
    expect(storage.snapshot()).toEqual({ [LAST_TAB_KEY]: 'MEAL' })
  })

  test('写入抛错不向外抛出', () => {
    const storage = {
      setItem: () => {
        throw new Error('quota exceeded')
      },
    }
    expect(() => writeLastTab(Screen.HISTORY, storage)).not.toThrow()
  })
})

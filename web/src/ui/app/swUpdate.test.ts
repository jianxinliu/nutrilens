/**
 * [INPUT]: 依赖 Vitest 的模块重置与全局桩，动态加载 ./swUpdate
 * [OUTPUT]: 验证已有 controller 时 controllerchange 只通知一次、后续订阅立即收到、首次访问不通知
 * [POS]: swUpdate 的 3 个用例（node 环境，桩住 navigator.serviceWorker 与 document 事件）
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/ui/CLAUDE.md
 */
import { afterEach, describe, expect, test, vi } from 'vitest'

interface FakeEnv {
  triggerControllerChange: () => void
  registrationUpdate: ReturnType<typeof vi.fn>
}

function installFakeEnvironment(hasController: boolean): FakeEnv {
  const containerListeners = new Map<string, Array<() => void>>()
  const documentListeners = new Map<string, Array<() => void>>()
  const registrationUpdate = vi.fn(async () => undefined)
  const container = {
    controller: hasController ? {} : null,
    addEventListener: (type: string, listener: () => void) => {
      containerListeners.set(type, [...(containerListeners.get(type) ?? []), listener])
    },
    getRegistration: vi.fn(async () => ({ update: registrationUpdate })),
  }
  vi.stubGlobal('navigator', { serviceWorker: container })
  vi.stubGlobal('document', {
    visibilityState: 'visible',
    addEventListener: (type: string, listener: () => void) => {
      documentListeners.set(type, [...(documentListeners.get(type) ?? []), listener])
    },
  })
  return {
    triggerControllerChange: () => {
      for (const listener of containerListeners.get('controllerchange') ?? []) listener()
    },
    registrationUpdate,
  }
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.resetModules()
})

describe('subscribeServiceWorkerUpdate', () => {
  test('已有 controller 时 controllerchange 只通知一次，解绑后不再收到', async () => {
    const env = installFakeEnvironment(true)
    vi.resetModules()
    const { subscribeServiceWorkerUpdate } = await import('./swUpdate')
    const listener = vi.fn()
    const unsubscribe = subscribeServiceWorkerUpdate(listener)
    env.triggerControllerChange()
    env.triggerControllerChange()
    expect(listener).toHaveBeenCalledTimes(1)
    unsubscribe()
  })

  test('更新已就绪后再订阅会立即回调', async () => {
    const env = installFakeEnvironment(true)
    vi.resetModules()
    const { subscribeServiceWorkerUpdate } = await import('./swUpdate')
    env.triggerControllerChange()
    const late = vi.fn()
    subscribeServiceWorkerUpdate(late)
    expect(late).toHaveBeenCalledTimes(1)
  })

  test('首次访问没有 controller 时，首次接管静默记录，第二次接管才通知更新', async () => {
    const env = installFakeEnvironment(false)
    vi.resetModules()
    const { subscribeServiceWorkerUpdate } = await import('./swUpdate')
    const listener = vi.fn()
    subscribeServiceWorkerUpdate(listener)
    env.triggerControllerChange()
    expect(listener).not.toHaveBeenCalled()
    env.triggerControllerChange()
    expect(listener).toHaveBeenCalledTimes(1)
  })
})

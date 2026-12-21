import { describe, expect, it } from 'vitest'
import { installZoomLock } from './lockZoom'

function fakeDocument() {
  const listeners = new Map<string, (event: Event) => void>()
  const registered: Array<{ type: string; options: unknown }> = []
  const removed: string[] = []
  const doc = {
    addEventListener: (type: string, listener: (event: Event) => void, options?: unknown) => {
      listeners.set(type, listener)
      registered.push({ type, options })
    },
    removeEventListener: (type: string) => {
      removed.push(type)
      listeners.delete(type)
    },
  } as unknown as Pick<Document, 'addEventListener' | 'removeEventListener'>
  return { doc, listeners, registered, removed }
}

function touchEvent(type: string, touches: number): { event: Event; defaultPrevented: boolean } {
  const event = new Event(type)
  Object.defineProperty(event, 'touches', { value: Array.from({ length: touches }, () => ({})) })
  return { event, get defaultPrevented() { return event.defaultPrevented } }
}

describe('installZoomLock', () => {
  it('registers non-passive gesture and touch listeners', () => {
    const fake = fakeDocument()
    installZoomLock(fake.doc)
    expect(fake.registered.map((item) => item.type).sort()).toEqual([
      'gesturechange',
      'gesturestart',
      'touchmove',
      'touchstart',
    ])
    expect(fake.registered.every((item) => (item.options as AddEventListenerOptions).passive === false)).toBe(true)
  })

  it('blocks gesture events and only multi-finger touch events', () => {
    const fake = fakeDocument()
    installZoomLock(fake.doc)
    const gesture = new Event('gesturestart', { cancelable: true })
    fake.listeners.get('gesturestart')!(gesture)
    expect(gesture.defaultPrevented).toBe(true)

    const single = touchEvent('touchstart', 1)
    single.event.preventDefault = () => {}
    let singlePrevented = false
    single.event.preventDefault = () => { singlePrevented = true }
    fake.listeners.get('touchstart')!(single.event)
    expect(singlePrevented).toBe(false)

    const double = new Event('touchmove', { cancelable: true })
    Object.defineProperty(double, 'touches', { value: [{}, {}] })
    fake.listeners.get('touchmove')!(double)
    expect(double.defaultPrevented).toBe(true)
  })

  it('removes all listeners on uninstall', () => {
    const fake = fakeDocument()
    const uninstall = installZoomLock(fake.doc)
    uninstall()
    expect(fake.removed.sort()).toEqual(['gesturechange', 'gesturestart', 'touchmove', 'touchstart'])
    expect(fake.listeners.size).toBe(0)
  })
})

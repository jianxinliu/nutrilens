/**
 * [INPUT]: 依赖 ./InstallGuidance 的平台判定与文案函数
 * [OUTPUT]: 验证 iOS/Android/桌面 UA、iPad 触摸点、standalone 优先级与安装弹窗分支
 * [POS]: InstallGuidance 的 8 个用例，node 环境
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */
import { describe, expect, test } from 'vitest'
import { detectInstallPlatform, installGuidance } from './InstallGuidance'

const IPHONE_SAFARI =
  'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1'
const IPHONE_CHROME =
  'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/130.0.0.0 Mobile/15E148 Safari/604.1'
const ANDROID_CHROME =
  'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36'
const ANDROID_FIREFOX = 'Mozilla/5.0 (Android 14; Mobile; rv:131.0) Gecko/131.0 Firefox/131.0'
const DESKTOP_MAC = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15'

describe('detectInstallPlatform', () => {
  test('standalone 优先于任何 UA', () => {
    expect(detectInstallPlatform(IPHONE_CHROME, true)).toBe('standalone')
    expect(detectInstallPlatform(DESKTOP_MAC, true)).toBe('standalone')
  })

  test('iPhone Safari 识别为 ios-safari', () => {
    expect(detectInstallPlatform(IPHONE_SAFARI, false)).toBe('ios-safari')
  })

  test('iPhone 第三方浏览器识别为 ios-other', () => {
    expect(detectInstallPlatform(IPHONE_CHROME, false)).toBe('ios-other')
  })

  test('iPadOS 桌面 UA 依触摸点数区分 iOS 与 Mac', () => {
    expect(detectInstallPlatform(DESKTOP_MAC, false, 5)).toBe('ios-safari')
    expect(detectInstallPlatform(DESKTOP_MAC, false, 0)).toBe('other')
  })

  test('Android Chrome 识别为 android-chrome，Firefox 归入 other', () => {
    expect(detectInstallPlatform(ANDROID_CHROME, false)).toBe('android-chrome')
    expect(detectInstallPlatform(ANDROID_FIREFOX, false)).toBe('other')
  })
})

describe('installGuidance', () => {
  test('standalone 无步骤且不提供弹窗', () => {
    const guide = installGuidance('standalone')
    expect(guide.steps).toEqual([])
    expect(guide.canPrompt).toBe(false)
    expect(guide.title.length).toBeGreaterThan(0)
  })

  test('iOS Safari 引导指向分享按钮与「添加到主屏幕」', () => {
    const guide = installGuidance('ios-safari')
    expect(guide.steps[0]).toContain('分享')
    expect(guide.steps[1]).toContain('添加到主屏幕')
    expect(guide.canPrompt).toBe(false)
  })

  test('Android Chrome 有安装事件时出按钮并标记 canPrompt，无事件时退回菜单步骤', () => {
    const withPrompt = installGuidance('android-chrome', true)
    expect(withPrompt.canPrompt).toBe(true)
    expect(withPrompt.steps.join('')).toContain('按钮')
    const manual = installGuidance('android-chrome', false)
    expect(manual.canPrompt).toBe(false)
    expect(manual.steps.join('')).toContain('菜单')
  })
})

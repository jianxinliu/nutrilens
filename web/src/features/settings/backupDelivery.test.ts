import { describe, expect, it, vi } from 'vitest'
import { deliverBackupFile, prefersShare, type BackupDeliveryEnvironment } from './backupDelivery'
import type { BackupFile } from './app-types'

function zip(): BackupFile {
  return { fileName: 'nutrilens-全量-20261221.zip', blob: new Blob(['zip-bytes'], { type: 'application/zip' }) }
}

function env(patch: Partial<BackupDeliveryEnvironment> = {}): BackupDeliveryEnvironment {
  return { platform: 'other', canShareFiles: null, shareFiles: null, download: vi.fn(), ...patch }
}

describe('prefersShare', () => {
  it('iOS 各种浏览器与独立主屏应用优先分享', () => {
    expect(prefersShare('ios-safari')).toBe(true)
    expect(prefersShare('ios-other')).toBe(true)
    expect(prefersShare('standalone')).toBe(true)
  })

  it('Android Chrome 与桌面浏览器走下载', () => {
    expect(prefersShare('android-chrome')).toBe(false)
    expect(prefersShare('other')).toBe(false)
  })
})

describe('deliverBackupFile', () => {
  it('iOS 可分享时把 zip 作为文件交给系统分享面板', async () => {
    const shareFiles = vi.fn(async () => {})
    const download = vi.fn()
    const file = zip()
    const outcome = await deliverBackupFile(
      file,
      env({ platform: 'ios-safari', canShareFiles: () => true, shareFiles, download })
    )
    expect(outcome).toBe('shared')
    expect(download).not.toHaveBeenCalled()
    const [files, title] = shareFiles.mock.calls[0] as unknown as [File[], string]
    expect(title).toBe(file.fileName)
    expect(files[0].name).toBe(file.fileName)
    expect(files[0].type).toBe('application/zip')
  })

  it('浏览器不支持分享文件时退回下载', async () => {
    const shareFiles = vi.fn(async () => {})
    const download = vi.fn()
    const outcome = await deliverBackupFile(
      zip(),
      env({ platform: 'standalone', canShareFiles: () => false, shareFiles, download })
    )
    expect(outcome).toBe('downloaded')
    expect(shareFiles).not.toHaveBeenCalled()
    expect(download).toHaveBeenCalledTimes(1)
  })

  it('用户取消分享面板后不再下载', async () => {
    const download = vi.fn()
    const abort = Object.assign(new Error('cancelled'), { name: 'AbortError' })
    const outcome = await deliverBackupFile(
      zip(),
      env({ platform: 'ios-safari', canShareFiles: () => true, shareFiles: async () => Promise.reject(abort), download })
    )
    expect(outcome).toBe('cancelled')
    expect(download).not.toHaveBeenCalled()
  })

  it('分享失败时记录原因并退回下载', async () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => {})
    const download = vi.fn()
    const outcome = await deliverBackupFile(
      zip(),
      env({ platform: 'ios-safari', canShareFiles: () => true, shareFiles: async () => Promise.reject(new Error('NotAllowedError')), download })
    )
    expect(outcome).toBe('downloaded')
    expect(download).toHaveBeenCalledTimes(1)
    expect(error).toHaveBeenCalled()
    error.mockRestore()
  })

  it('桌面平台即使接口存在也不唤起分享', async () => {
    const shareFiles = vi.fn(async () => {})
    const canShareFiles = vi.fn(() => true)
    const download = vi.fn()
    const outcome = await deliverBackupFile(zip(), env({ platform: 'other', canShareFiles, shareFiles, download }))
    expect(outcome).toBe('downloaded')
    expect(canShareFiles).not.toHaveBeenCalled()
    expect(shareFiles).not.toHaveBeenCalled()
    expect(download).toHaveBeenCalledTimes(1)
  })

  it('canShare 抛错时退回下载', async () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => {})
    const download = vi.fn()
    const outcome = await deliverBackupFile(
      zip(),
      env({
        platform: 'ios-safari',
        canShareFiles: () => {
          throw new Error('unsupported')
        },
        shareFiles: async () => {},
        download
      })
    )
    expect(outcome).toBe('downloaded')
    expect(download).toHaveBeenCalledTimes(1)
    error.mockRestore()
  })
})

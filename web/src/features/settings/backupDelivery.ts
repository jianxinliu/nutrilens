/* [INPUT]: 依赖 ../../core/logic/InstallGuidance 的 detectInstallPlatform 与 InstallPlatform；依赖浏览器 navigator.share/canShare、File、URL 与 <a download>
 * [OUTPUT]: 导出 BackupDeliveryOutcome、BackupDeliveryEnvironment、prefersShare(platform)、backupDeliveryEnvironment()、deliverBackupFile(file, env)、downloadBackupFile(file)
 * [POS]: 备份 zip 交付到系统的设备出口：iOS 与独立主屏应用优先用系统分享面板（可存储到文件或隔空投送），其余平台与分享失败时退回 <a download>
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { detectInstallPlatform, type InstallPlatform } from '../../core/logic/InstallGuidance'
import type { BackupFile } from './app-types'

export type BackupDeliveryOutcome = 'shared' | 'downloaded' | 'cancelled'

export interface BackupDeliveryEnvironment {
  platform: InstallPlatform
  canShareFiles: ((files: File[]) => boolean) | null
  shareFiles: ((files: File[], title: string) => Promise<void>) | null
  download: (file: BackupFile) => void
}

/**
 * iOS（Safari、第三方浏览器、主屏 Web App）与独立主屏应用上，系统分享面板
 * 比 <a download> 可靠，还提供「存储到文件」与隔空投送。
 */
export function prefersShare(platform: InstallPlatform): boolean {
  return platform !== 'other' && platform !== 'android-chrome'
}

function isAbortError(error: unknown): boolean {
  return typeof error === 'object' && error !== null && (error as { name?: unknown }).name === 'AbortError'
}

/**
 * 交付一份备份 zip。环境参数显式传入，页面用 backupDeliveryEnvironment() 取浏览器值。
 * 分享面板被取消时返回 cancelled（不再下载）；分享失败或平台不支持时退回下载。
 */
export async function deliverBackupFile(file: BackupFile, env: BackupDeliveryEnvironment): Promise<BackupDeliveryOutcome> {
  if (prefersShare(env.platform) && env.shareFiles && env.canShareFiles) {
    const files = [new File([file.blob], file.fileName, { type: file.blob.type || 'application/zip' })]
    let canShare = false
    try {
      canShare = env.canShareFiles(files)
    } catch (error) {
      console.error('检查备份分享能力失败，改用下载', error)
    }
    if (canShare) {
      try {
        await env.shareFiles(files, file.fileName)
        return 'shared'
      } catch (error) {
        if (isAbortError(error)) return 'cancelled'
        console.error('分享备份失败，改用下载', error)
      }
    }
  }
  env.download(file)
  return 'downloaded'
}

/** 读取当前浏览器环境并绑定系统分享 API；不支持的 API 留空，由 deliverBackupFile 决定退回方式。 */
export function backupDeliveryEnvironment(): BackupDeliveryEnvironment {
  const nav = typeof navigator === 'undefined' ? undefined : navigator
  const standalone =
    typeof window !== 'undefined' &&
    (window.matchMedia?.('(display-mode: standalone)').matches === true ||
      (nav as { standalone?: boolean } | undefined)?.standalone === true)
  const platform = detectInstallPlatform(nav?.userAgent ?? '', standalone, nav?.maxTouchPoints ?? 0)
  return {
    platform,
    canShareFiles: typeof nav?.canShare === 'function' ? (files) => nav.canShare({ files }) : null,
    shareFiles: typeof nav?.share === 'function' ? (files, title) => nav.share({ files, title }) : null,
    download: downloadBackupFile,
  }
}

/** 用隐藏的 `<a download>` 触发浏览器下载导出的备份 zip。 */
export function downloadBackupFile(file: BackupFile): void {
  const url = URL.createObjectURL(file.blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = file.fileName
  anchor.rel = 'noopener'
  anchor.style.display = 'none'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  // 延迟回收，给移动端浏览器留出开始下载的时间
  window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
}

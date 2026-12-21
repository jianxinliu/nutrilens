/**
 * [INPUT]: 仅接收 userAgent 字符串、standalone 标记与触摸点数，不依赖 DOM 或浏览器 API
 * [OUTPUT]: 导出 InstallPlatform、InstallGuidance（title/steps/note/canPrompt）、detectInstallPlatform(userAgent, standalone, touchPoints)、installGuidance(platform, promptAvailable)
 * [POS]: 主屏安装引导的纯判定与文案；features/settings/InstallGuideCard 消费，Web 专属无 Android 对照
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/logic/CLAUDE.md
 */

export type InstallPlatform = 'standalone' | 'ios-safari' | 'ios-other' | 'android-chrome' | 'other'

export interface InstallGuidance {
  title: string
  steps: string[]
  note: string
  /** 是否存在可调用的浏览器安装弹窗（beforeinstallprompt） */
  canPrompt: boolean
}

/**
 * iOS 上只有 Safari 能添加到主屏幕；iPadOS 13+ 的 Safari 默认发送 Macintosh UA，
 * 因此用触摸点数把它与真正的 Mac 区分开。
 */
export function detectInstallPlatform(userAgent: string, standalone: boolean, touchPoints = 0): InstallPlatform {
  if (standalone) return 'standalone'
  const isIOS = /iPhone|iPad|iPod/.test(userAgent) || (/Macintosh/.test(userAgent) && touchPoints > 1)
  if (isIOS) {
    const otherBrowser = /CriOS|FxiOS|EdgiOS|OPiOS|DuckDuckGo/.test(userAgent)
    return /Safari\//.test(userAgent) && !otherBrowser ? 'ios-safari' : 'ios-other'
  }
  const isAndroid = /Android/.test(userAgent)
  if (isAndroid && /Chrome\//.test(userAgent) && !/Firefox|SamsungBrowser|OPR\//.test(userAgent)) return 'android-chrome'
  return 'other'
}

export function installGuidance(platform: InstallPlatform, promptAvailable = false): InstallGuidance {
  switch (platform) {
    case 'standalone':
      return { title: '已安装到主屏幕', steps: [], note: '当前正以主屏 Web App 方式运行，全屏显示。', canPrompt: false }
    case 'ios-safari':
      return {
        title: '添加到主屏幕',
        steps: ['点 Safari 底部的分享按钮（方框带向上箭头）', '在菜单里选「添加到主屏幕」', '点右上角「添加」'],
        note: '添加后从主屏图标打开，全屏显示，和原生 App 一样。',
        canPrompt: false,
      }
    case 'ios-other':
      return {
        title: '请用 Safari 打开后添加',
        steps: ['复制本页链接', '在 Safari 打开并点底部分享按钮', '选「添加到主屏幕」→「添加」'],
        note: 'iOS 上只有 Safari 能把网页添加到主屏幕。',
        canPrompt: false,
      }
    case 'android-chrome':
      if (promptAvailable) {
        return {
          title: '安装到主屏幕',
          steps: ['点下方「安装到主屏幕」按钮', '在浏览器弹窗里确认「安装」'],
          note: '安装后从主屏图标打开，和原生 App 一样。',
          canPrompt: true,
        }
      }
      return {
        title: '安装到主屏幕',
        steps: ['点浏览器右上角菜单（⋮）', '选「安装应用」或「添加到主屏幕」'],
        note: '安装后从主屏图标打开，和原生 App 一样。',
        canPrompt: false,
      }
    default:
      return {
        title: '在手机浏览器里添加',
        steps: ['用手机浏览器打开本页', '浏览器菜单里选「添加到主屏幕」或「安装应用」'],
        note: 'iPhone 请用 Safari；安卓 Chrome 支持从菜单安装。',
        canPrompt: false,
      }
  }
}

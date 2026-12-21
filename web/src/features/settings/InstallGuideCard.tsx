/**
 * [INPUT]: 依赖 React 的 useEffect/useState、ui/components 的 AppCard/SectionHeader/PrimaryButton 与 core/logic/InstallGuidance
 * [OUTPUT]: 导出 InstallGuideCard：按平台显示「添加到主屏幕」步骤，Android Chrome 有 beforeinstallprompt 时提供安装按钮
 * [POS]: 关于食鉴页的安装引导卡片；只读浏览器环境，不改 AppModel 状态
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/features/settings/CLAUDE.md
 */
import { useEffect, useState } from 'react'
import { detectInstallPlatform, installGuidance } from '../../core/logic/InstallGuidance'
import { AppCard, PrimaryButton, SectionHeader } from '../../ui/components/Components'

type InstallPromptEvent = Event & {
  prompt: () => Promise<void>
  userChoice?: Promise<{ outcome: 'accepted' | 'dismissed' }>
}

/** beforeinstallprompt 只在可安装时派发一次，必须同步 preventDefault 并保存事件对象。 */
function useInstallPrompt(): InstallPromptEvent | null {
  const [promptEvent, setPromptEvent] = useState<InstallPromptEvent | null>(null)
  useEffect(() => {
    const onPrompt = (event: Event) => {
      event.preventDefault()
      setPromptEvent(event as InstallPromptEvent)
    }
    window.addEventListener('beforeinstallprompt', onPrompt)
    return () => window.removeEventListener('beforeinstallprompt', onPrompt)
  }, [])
  return promptEvent
}

function isStandaloneDisplay(): boolean {
  return (
    window.matchMedia('(display-mode: standalone)').matches ||
    (navigator as Navigator & { standalone?: boolean }).standalone === true
  )
}

export function InstallGuideCard() {
  const promptEvent = useInstallPrompt()
  const [installing, setInstalling] = useState(false)
  const platform = detectInstallPlatform(navigator.userAgent, isStandaloneDisplay(), navigator.maxTouchPoints)
  const guide = installGuidance(platform, promptEvent !== null)

  async function handleInstall() {
    if (promptEvent === null || installing) return
    setInstalling(true)
    try {
      await promptEvent.prompt()
      await promptEvent.userChoice
    } catch {
      // 浏览器拒绝弹窗时保留手动菜单步骤，不做额外提示。
    } finally {
      setInstalling(false)
    }
  }

  return (
    <section className="st-group">
      <SectionHeader title={guide.title} />
      <AppCard>
        {guide.steps.length > 0 && (
          <ol className="st-install__steps">
            {guide.steps.map((step) => (
              <li key={step}>{step}</li>
            ))}
          </ol>
        )}
        <p className="st-about__small">{guide.note}</p>
        {guide.canPrompt && promptEvent !== null && (
          <div className="st-install__action">
            <PrimaryButton text={installing ? '正在打开…' : '安装到主屏幕'} enabled={!installing} onClick={() => void handleInstall()} />
          </div>
        )}
      </AppCard>
    </section>
  )
}

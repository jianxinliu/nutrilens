import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppCard, SectionHeader } from '../../ui/components/Components'
import type { SettingsApp } from './app-types'
import { APP_VERSION, PRIVACY_FOOTNOTE } from './settingsLogic'
import { SettingsPage, goBack } from './SettingsSupport'
import { InstallGuideCard } from './InstallGuideCard'

export function AboutScreenView() {
  const app = useApp<SettingsApp>()
  useAppState(app)

  return (
    <SettingsPage title="关于食鉴" onBack={() => goBack(app)}>
      <div className="st-about__stack">
        <p className="st-eyebrow">食鉴 · NUTRILENS</p>
        <h2 className="st-about__title">食鉴 NutriLens</h2>
        <p className="st-about__version">版本 {APP_VERSION}</p>
      </div>

      <AppCard>
        <p className="st-about__text">拍包装看营养与配料，记日常餐食，做饮食参考。</p>
      </AppCard>

      <InstallGuideCard />

      <section className="st-group">
        <SectionHeader title="隐私" />
        <AppCard>
          <p className="st-about__text">{PRIVACY_FOOTNOTE}</p>
        </AppCard>
      </section>

      <section className="st-group">
        <SectionHeader title="免责声明" />
        <AppCard>
          <p className="st-about__small">结果仅供参考，不能替代医生或注册营养师建议。</p>
        </AppCard>
      </section>
    </SettingsPage>
  )
}

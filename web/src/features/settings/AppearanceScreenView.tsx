import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppIcon } from '../../ui/components/BrandIcons'
import {
  AppCard,
  EditorialNoteCard,
  SectionHeader,
  SegmentedControl,
  SettingRow,
  StatusBadge,
  StatusTone
} from '../../ui/components/Components'
import type { SettingsApp } from './app-types'
import {
  FONT_SIZES,
  THEME_MODES,
  VISUAL_STYLES,
  visualStyleLabel
} from './settingsLogic'
import { SettingsPage, SettingsSwitch, goBack } from './SettingsSupport'

export function AppearanceScreenView() {
  const app = useApp<SettingsApp>()
  useAppState(app)

  const selectedStyle = VISUAL_STYLES.some((item) => item.key === app.visualStyle)
    ? app.visualStyle
    : 'bento'
  const resolvedTheme = THEME_MODES.some((item) => item.key === app.themeMode)
    ? app.themeMode
    : 'system'
  const resolvedFont = FONT_SIZES.some((item) => item.key === app.fontSize)
    ? app.fontSize
    : 'default'
  const themeIndex = THEME_MODES.findIndex((item) => item.key === resolvedTheme)
  const fontIndex = FONT_SIZES.findIndex((item) => item.key === resolvedFont)

  return (
    <SettingsPage title="外观" subtitle="风格、主题与字体" onBack={() => goBack(app)}>
      <section className="st-group">
        <SectionHeader title="界面风格" subtitle="可与浅色 / 深色模式自由搭配" />
        <div className="st-style-list" role="group" aria-label="界面风格">
          {VISUAL_STYLES.map((style) => {
            const selected = style.key === selectedStyle
            return (
              <AppCard
                key={style.key}
                className="st-style-card"
                contentPadding="var(--space-md)"
                containerColor={selected ? 'var(--brand-soft)' : undefined}
                border={selected}
                elevated={!selected}
                onClick={() => app.setVisualStyle(style.key)}
                ariaLabel={`${style.label}${selected ? '，已选中' : ''}`}
              >
                <span className={`st-swatch st-swatch--${style.key}`} aria-hidden="true" />
                <span className="st-style-card__body">
                  <span className="st-style-card__title-row">
                    <span className="st-style-card__title">{style.label}</span>
                    {style.key === 'bento' && <span className="st-recommend-badge">推荐</span>}
                  </span>
                  <span className="st-style-card__subtitle">{style.subtitle}</span>
                </span>
                <span
                  className={`st-style-card__check${selected ? ' is-selected' : ''}`}
                  aria-hidden="true"
                >
                  {selected && <AppIcon name="check" size={15} strokeWidth={2.2} />}
                </span>
              </AppCard>
            )
          })}
        </div>

        <AppCard contentPadding="0" className="st-list-card">
          <SettingRow
            title="桌面图标跟随风格"
            subtitle={
              app.syncLauncherIcon
                ? '切换风格时同步更换桌面图标（桌面端支持时生效）'
                : '固定使用默认温润便当图标'
            }
            icon={<AppIcon name="image" size={20} />}
            iconContainer="var(--brand-soft)"
            iconTint="var(--brand)"
            showChevron={false}
            onClick={() => app.setSyncLauncherIcon(!app.syncLauncherIcon)}
            trailing={
              <SettingsSwitch
                checked={app.syncLauncherIcon}
                onChange={(next) => app.setSyncLauncherIcon(next)}
                label="桌面图标跟随风格"
              />
            }
          />
        </AppCard>
        <EditorialNoteCard>
          <p className="st-privacy-note">
            Web 版通过浏览器访问或安装，桌面图标由浏览器管理，暂不支持随界面风格切换；这个偏好会保留并随备份导出，便于之后同步到支持的客户端。
          </p>
        </EditorialNoteCard>
      </section>

      <section className="st-group">
        <SectionHeader title="主题模式" />
        <SegmentedControl
          options={THEME_MODES.map((item) => item.label)}
          selectedIndex={themeIndex}
          onSelect={(index) => {
            const mode = THEME_MODES[index]
            if (mode) app.setThemeMode(mode.key)
          }}
          ariaLabel="主题模式"
        />
      </section>

      <section className="st-group">
        <SectionHeader title="字体大小" subtitle="影响全应用文字" />
        <SegmentedControl
          options={FONT_SIZES.map((item) => item.label)}
          selectedIndex={fontIndex}
          onSelect={(index) => {
            const size = FONT_SIZES[index]
            if (size) app.setFontSize(size.key)
          }}
          ariaLabel="字体大小"
        />
      </section>

      <section className="st-group">
        <SectionHeader title="实时预览" />
        <AppCard accentGradientBorder>
          <div className="st-preview__stack">
            <div className="st-preview__row">
              <span className="st-preview__title">今日分析</span>
              <StatusBadge text="大体可以" tone={StatusTone.SUCCESS} />
            </div>
            <p className="st-preview__text">
              每 100 毫升含糖 8.6 克，属于中等偏高水平，建议控制饮用频次。
            </p>
            <p className="st-preview__meta">
              健康建议仅供参考 · 当前：{visualStyleLabel(selectedStyle)}
            </p>
          </div>
        </AppCard>
      </section>
    </SettingsPage>
  )
}

import { useState, type ChangeEvent } from 'react'
import {
  AI_PROVIDERS,
  AiProviders,
  isAiConfigured,
  canRecognize,
  canUseWebSearch,
  capabilityLabel,
  supportsVision,
  type AiSettings
} from '../../core/data/AiSettings'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppIcon } from '../../ui/components/BrandIcons'
import {
  AppCard,
  AppDivider,
  PrimaryButton,
  SecondaryButton,
  SegmentedControl,
  SettingRow
} from '../../ui/components/Components'
import type { SettingsApp } from './app-types'
import {
  AI_LANGUAGE_OPTIONS,
  AI_STYLE_OPTIONS,
  AI_THINKING_OPTIONS,
  aiFormFromSettings,
  aiSettingsFromForm,
  aiSetupHint,
  canTestAiForm,
  isAiFormDirty,
  isAiTestSuccess,
  modelKeyOf,
  selectAiProvider,
  type AiFormState
} from './settingsLogic'
import { SettingsPage, SettingsSwitch, goBack } from './SettingsSupport'

const PROVIDER_ORDER = [
  AI_PROVIDERS.OFF,
  AI_PROVIDERS.DEEPSEEK,
  AI_PROVIDERS.OPENAI,
  AI_PROVIDERS.QWEN,
  AI_PROVIDERS.MOONSHOT,
  AI_PROVIDERS.CUSTOM
] as const

export function AiSettingsScreenView() {
  const app = useApp<SettingsApp>()
  useAppState(app)

  const [form, setForm] = useState<AiFormState>(() => aiFormFromSettings(app.aiSettings))
  const [showKey, setShowKey] = useState(false)
  const [saved, setSaved] = useState(false)
  const isCustomProvider = form.provider === AI_PROVIDERS.CUSTOM

  const draft = aiSettingsFromForm(app.aiSettings, form)
  const hasProvider = form.provider !== AI_PROVIDERS.OFF
  const dirty = isAiFormDirty(app.aiSettings, form)
  const testMessage = app.ui.aiTestMessage?.trim() ?? ''
  const aiTesting = app.ui.aiTesting

  const preset = AiProviders.preset(form.provider)
  const currentModelKey = modelKeyOf({ provider: form.provider, baseUrl: form.baseUrl })
  const sameModelKey = app.modelList.key === currentModelKey
  const models = sameModelKey ? app.modelList.models : []
  const modelsLoading = sameModelKey && app.modelList.loading
  const modelsError = sameModelKey ? app.modelList.error : null

  const thinkingIndex = Math.max(
    0,
    AI_THINKING_OPTIONS.findIndex((option) => option.key === form.thinking)
  )
  const styleIndex = Math.max(
    0,
    AI_STYLE_OPTIONS.findIndex((option) => option.key === form.answerStyle)
  )
  const languageIndex = Math.max(
    0,
    AI_LANGUAGE_OPTIONS.findIndex((option) => option.key === form.language)
  )
  const canSave = !hasProvider || (form.baseUrl.trim() !== '' && form.model.trim() !== '')
  const webSearchSupported = canUseWebSearch(draft)
  const visionSupported = supportsVision(draft)

  function clearTestFeedback() {
    if (app.ui.aiTestMessage) app.dismissAiTest()
    setSaved(false)
  }

  function patchForm(partial: Partial<AiFormState>) {
    setForm((previous) => ({ ...previous, ...partial }))
    clearTestFeedback()
  }

  /** 思考深度、风格、开关等偏好项在连接配置合法时立即生效保存，减少手动点保存的负担。 */
  function patchPreference(partial: Partial<AiFormState>) {
    const next: AiFormState = { ...form, ...partial }
    setForm(next)
    if (app.ui.aiTestMessage) app.dismissAiTest()
    const nextHasProvider = next.provider !== AI_PROVIDERS.OFF
    const nextCanSave = !nextHasProvider || (next.baseUrl.trim() !== '' && next.model.trim() !== '')
    const safeToAutoSave =
      !aiTesting &&
      nextCanSave &&
      !(app.aiSettings.apiKey.trim() !== '' && next.apiKey.trim() === '' && nextHasProvider) &&
      (!nextHasProvider || /^https?:\/\//i.test(next.baseUrl.trim()))
    if (safeToAutoSave) {
      const built: AiSettings = aiSettingsFromForm(app.aiSettings, {
        ...next,
        baseUrl: next.baseUrl.trim(),
        model: next.model.trim(),
        apiKey: next.apiKey.trim(),
      })
      if (built.customPrompt !== app.aiSettings.customPrompt) {
        app.saveCustomPrompt(built.customPrompt)
      }
      app.saveAiSettings(built)
      setSaved(true)
    } else {
      setSaved(false)
    }
  }

  function handleProviderChange(event: ChangeEvent<HTMLSelectElement>) {
    const next = selectAiProvider(form, event.target.value)
    setForm(next)
    clearTestFeedback()
    app.resetModels(aiSettingsFromForm(app.aiSettings, next))
  }

  function handleSave() {
    const built: AiSettings = aiSettingsFromForm(app.aiSettings, {
      ...form,
      baseUrl: form.baseUrl.trim(),
      model: form.model.trim(),
      apiKey: form.apiKey.trim()
    })
    if (built.customPrompt !== app.aiSettings.customPrompt) {
      app.saveCustomPrompt(built.customPrompt)
    }
    app.saveAiSettings(built)
    setForm(aiFormFromSettings(built))
    setSaved(true)
  }

  function handleSaveAndTest() {
    handleSave()
    if (canTestAiForm(form)) app.testAiSettings(draft)
  }

  function canAutoSaveOnBack(): boolean {
    if (!dirty || !canSave || aiTesting) return false
    // 防止用户误清空已有 Key 或填了非法 URL 时点返回被静默覆写。
    if (app.aiSettings.apiKey.trim() !== '' && form.apiKey.trim() === '' && hasProvider) return false
    if (hasProvider && !/^https?:\/\//i.test(form.baseUrl.trim())) return false
    return true
  }

  return (
    <SettingsPage
      title="AI 设置"
      subtitle="服务商、模型与回答方式"
      onBack={() => {
        if (canAutoSaveOnBack()) handleSave()
        goBack(app)
      }}
    >
      <AppCard
        className="st-status-card"
        containerColor="var(--surface-high)"
        elevated={false}
      >
        <div className="st-status-card__head">
          <AppIcon name="info" size={18} />
          <p className="st-status-card__title">{capabilityLabel(draft)}</p>
        </div>
        <p className="st-status-card__hint">{aiSetupHint(isAiConfigured(draft))}</p>
      </AppCard>

      <AppCard className="st-form-card">
        <label className="st-field">
          <span className="st-field__label">服务商</span>
          <select
            className="st-select"
            value={form.provider}
            onChange={handleProviderChange}
          >
            {PROVIDER_ORDER.map((id) => (
              <option key={id} value={id}>
                {AiProviders.label(id)}
              </option>
            ))}
          </select>
        </label>

        <div className="st-field">
          <label className="st-field__label" htmlFor="st-ai-key">
            API Key
          </label>
          <div className="st-input-row">
            <input
              id="st-ai-key"
              className="st-input"
              type={showKey ? 'text' : 'password'}
              autoComplete="off"
              spellCheck={false}
              value={form.apiKey}
              disabled={!hasProvider}
              placeholder="输入服务商控制台创建的 API Key"
              onChange={(event) => patchForm({ apiKey: event.target.value })}
            />
            <button
              type="button"
              className="st-input-attach"
              aria-label={showKey ? '隐藏 API Key' : '显示 API Key'}
              aria-pressed={showKey}
              disabled={!hasProvider}
              onClick={() => setShowKey((value) => !value)}
            >
              {showKey ? '隐藏' : '显示'}
            </button>
          </div>
          <span className="st-field__hint">
            只保存在当前浏览器。{!isCustomProvider && hasProvider && form.model ? `当前默认模型：${form.model}` : ''}
          </span>
        </div>

        {isCustomProvider && (
          <>
            <label className="st-field">
              <span className="st-field__label">Base URL</span>
              <input
                className="st-input"
                type="url"
                inputMode="url"
                autoComplete="off"
                spellCheck={false}
                value={form.baseUrl}
                disabled={!hasProvider}
                placeholder={preset?.baseUrl || 'https://api.example.com/v1'}
                onChange={(event) => patchForm({ baseUrl: event.target.value })}
              />
            </label>

            <div className="st-field">
              <label className="st-field__label" htmlFor="st-ai-model">
                模型
              </label>
              <input
                id="st-ai-model"
                className="st-input"
                type="text"
                autoComplete="off"
                spellCheck={false}
                value={form.model}
                disabled={!hasProvider}
                placeholder={preset?.model || '如 deepseek-chat'}
                onChange={(event) => patchForm({ model: event.target.value })}
              />
              {modelsLoading && <span className="st-field__hint">正在获取模型列表…</span>}
              {modelsError && (
                <span className="st-field__error" role="alert">
                  {modelsError}
                </span>
              )}
              {models.length > 0 && (
                <div className="st-model-chips" role="group" aria-label="可用模型">
                  {models.map((model) => (
                    <button
                      key={model}
                      type="button"
                      className={`st-model-chip${model === form.model ? ' is-selected' : ''}`}
                      aria-pressed={model === form.model}
                      onClick={() => patchForm({ model })}
                    >
                      {model}
                    </button>
                  ))}
                </div>
              )}
              <div className="st-button-row">
                <SecondaryButton
                  text={modelsLoading ? '正在刷新…' : '刷新模型列表'}
                  enabled={hasProvider && !modelsLoading && form.baseUrl.trim() !== ''}
                  onClick={() => app.loadModels(draft, true)}
                />
              </div>
            </div>
          </>
        )}
      </AppCard>

      <AppCard className="st-choice-card">
        <div className="st-choice-block">
          <span className="st-choice-title">思考深度</span>
          <SegmentedControl
            options={AI_THINKING_OPTIONS.map((option) => option.label)}
            selectedIndex={thinkingIndex}
            onSelect={(index) => {
              const option = AI_THINKING_OPTIONS[index]
              if (option) patchPreference({ thinking: option.key })
            }}
            ariaLabel="思考深度"
          />
        </div>

        <div className="st-choice-block">
          <span className="st-choice-title">回答风格</span>
          <SegmentedControl
            options={AI_STYLE_OPTIONS.map((option) => option.label)}
            selectedIndex={styleIndex}
            onSelect={(index) => {
              const option = AI_STYLE_OPTIONS[index]
              if (option) patchPreference({ answerStyle: option.key })
            }}
            ariaLabel="回答风格"
          />
        </div>

        <div className="st-choice-block">
          <span className="st-choice-title">回答语言</span>
          <SegmentedControl
            options={AI_LANGUAGE_OPTIONS.map((option) => option.label)}
            selectedIndex={languageIndex}
            onSelect={(index) => {
              const option = AI_LANGUAGE_OPTIONS[index]
              if (option) patchPreference({ language: option.key })
            }}
            ariaLabel="回答语言"
          />
        </div>
      </AppCard>

      <AppCard contentPadding="0" className="st-list-card">
        <SettingRow
          title="显示思考过程"
          subtitle={form.showThinking ? '回答顶部展示推理步骤与耗时用量' : '仅展示结论，保持阅读清爽'}
          icon={<AppIcon name="sparkles" size={20} />}
          iconContainer="var(--accent-soft)"
          iconTint="var(--accent)"
          showChevron={false}
          onClick={() => patchPreference({ showThinking: !form.showThinking })}
          trailing={
            <SettingsSwitch
              checked={form.showThinking}
              onChange={(next) => patchPreference({ showThinking: next })}
              label="显示思考过程"
            />
          }
        />
        <AppDivider />
        <SettingRow
          title="联网搜索"
          subtitle={
            webSearchSupported
              ? '可按需联网核对资料'
              : '当前服务商未开放联网检索'
          }
          icon={<AppIcon name="search" size={20} />}
          iconContainer="var(--info-soft)"
          iconTint="var(--info)"
          showChevron={false}
          onClick={hasProvider ? () => patchPreference({ webSearch: !form.webSearch }) : undefined}
          trailing={
            <SettingsSwitch
              checked={form.webSearch}
              disabled={!hasProvider}
              onChange={(next) => patchPreference({ webSearch: next })}
              label="联网搜索"
            />
          }
        />
        <AppDivider />
        <SettingRow
          title="AI 看图识别"
          subtitle={
            visionSupported
              ? '由模型直接读标签并估算'
              : '当前模型不支持看图'
          }
          icon={<AppIcon name="camera" size={20} />}
          iconContainer="var(--brand-soft)"
          iconTint="var(--brand)"
          showChevron={false}
          onClick={
            hasProvider ? () => patchPreference({ aiRecognition: !form.aiRecognition }) : undefined
          }
          trailing={
            <SettingsSwitch
              checked={form.aiRecognition}
              disabled={!hasProvider}
              onChange={(next) => patchPreference({ aiRecognition: next })}
              label="AI 看图识别"
            />
          }
        />
      </AppCard>
      {hasProvider && !canRecognize(draft) && (
        <p className="st-foot-hint">当前组合下 AI 看图识别不会生效。</p>
      )}

      <AppCard contentPadding="0" className="st-advanced-card">
        <details className="st-advanced">
          <summary className="st-advanced__summary">
            <span className="st-advanced__summary-text">
              <span className="st-advanced__summary-title">高级参数</span>
            </span>
            <span className="st-advanced__chevron" aria-hidden="true">
              <AppIcon name="chevron-down" size={20} />
            </span>
          </summary>
          <div className="st-advanced__body">
            {!isCustomProvider && (
              <>
                <label className="st-field">
                  <span className="st-field__label">Base URL</span>
                  <input
                    className="st-input"
                    type="url"
                    inputMode="url"
                    autoComplete="off"
                    spellCheck={false}
                    value={form.baseUrl}
                    disabled={!hasProvider}
                    placeholder={preset?.baseUrl || 'https://api.example.com/v1'}
                    onChange={(event) => patchForm({ baseUrl: event.target.value })}
                  />
                </label>
                <div className="st-field">
                  <label className="st-field__label" htmlFor="st-ai-model-adv">
                    模型
                  </label>
                  <input
                    id="st-ai-model-adv"
                    className="st-input"
                    type="text"
                    autoComplete="off"
                    spellCheck={false}
                    value={form.model}
                    disabled={!hasProvider}
                    placeholder={preset?.model || '如 deepseek-chat'}
                    onChange={(event) => patchForm({ model: event.target.value })}
                  />
                  {modelsLoading && <span className="st-field__hint">正在获取模型列表…</span>}
                  {modelsError && (
                    <span className="st-field__error" role="alert">
                      {modelsError}
                    </span>
                  )}
                  {models.length > 0 && (
                    <div className="st-model-chips" role="group" aria-label="可用模型">
                      {models.map((model) => (
                        <button
                          key={model}
                          type="button"
                          className={`st-model-chip${model === form.model ? ' is-selected' : ''}`}
                          aria-pressed={model === form.model}
                          onClick={() => patchForm({ model })}
                        >
                          {model}
                        </button>
                      ))}
                    </div>
                  )}
                  <div className="st-button-row">
                    <SecondaryButton
                      text={modelsLoading ? '正在刷新…' : '刷新模型列表'}
                      enabled={hasProvider && !modelsLoading && form.baseUrl.trim() !== ''}
                      onClick={() => app.loadModels(draft, true)}
                    />
                  </div>
                </div>
              </>
            )}
            <label className="st-field">
              <span className="st-field__label">自定义指令</span>
              <textarea
                className="st-textarea"
                rows={3}
                value={form.customPrompt}
                disabled={!hasProvider}
                placeholder="例如：回答尽量简短，先给结论，再给可执行的饮食建议"
                onChange={(event) => patchForm({ customPrompt: event.target.value })}
              />
            </label>
            <div className="st-field-grid">
              <label className="st-field">
                <span className="st-field__label">Temperature</span>
                <input
                  className="st-input st-input--mono"
                  type="text"
                  inputMode="decimal"
                  value={form.temperatureText}
                  disabled={!hasProvider}
                  placeholder="0.2"
                  onChange={(event) => patchForm({ temperatureText: event.target.value })}
                />
              </label>
              <label className="st-field">
                <span className="st-field__label">最大输出 Tokens</span>
                <input
                  className="st-input st-input--mono"
                  type="text"
                  inputMode="numeric"
                  value={form.maxTokensText}
                  disabled={!hasProvider}
                  placeholder="8000"
                  onChange={(event) => patchForm({ maxTokensText: event.target.value })}
                />
              </label>
            </div>
          </div>
        </details>
      </AppCard>

      {(aiTesting || testMessage !== '') && (
        <div
          className={`st-test-banner${
            !aiTesting && isAiTestSuccess(testMessage)
              ? ' st-test-banner--success'
              : aiTesting
                ? ''
                : ' st-test-banner--error'
          }`}
          role="status"
        >
          <p className="st-test-banner__text">
            {aiTesting ? '正在测试连接，请稍候…' : testMessage}
          </p>
          {!aiTesting && (
            <button type="button" className="st-text-button" onClick={() => app.dismissAiTest()}>
              关闭
            </button>
          )}
        </div>
      )}

      <div className="st-bottom-actions">
        <div className="st-button-row">
          <PrimaryButton
            text={aiTesting ? '正在测试…' : canTestAiForm(form) ? '保存并测试' : '保存'}
            enabled={!aiTesting && canSave}
            onClick={canTestAiForm(form) ? handleSaveAndTest : handleSave}
          />
          {canTestAiForm(form) && (
            <SecondaryButton
              text="仅保存"
              enabled={!aiTesting && canSave}
              onClick={handleSave}
            />
          )}
        </div>
        <p className="st-foot-hint">
          {saved ? '已保存。' : dirty ? '有未保存的修改（返回时会自动保存）。' : ''}
        </p>
      </div>
    </SettingsPage>
  )
}

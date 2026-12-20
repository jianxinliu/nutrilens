/* [INPUT]: 依赖 React、AppContext、AppTopBar/PrimaryButton/SecondaryButton/AppCard/IconTile、LabelSamples 与 scan 本地组件 */
/* [OUTPUT]: 导出 ScanScreenView：包装识别入口页（拍照/相册多选、示例图片与文字解析、多图预览、普通/精细识别、AI 未配置提示） */
/* [POS]: features/scan 的包装识别运行页，对应 Android ScanScreen：以文件选择替代原生相机，识别结果由 AppModel 写入并跳转 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../CLAUDE.md */

import { useCallback, useRef, useState } from 'react'
import type { ChangeEvent } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import {
  AppCard,
  AppTopBar,
  IconTile,
  PrimaryButton,
  SecondaryButton,
} from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { Screen } from '../../core/app/Navigation'
import { AppMessageTone } from '../../core/logic/AppMessage'
import { LABEL_SAMPLES } from '../../core/logic/LabelSamples'
import type { LabelSample } from '../../core/logic/LabelSamples'
import type { ScanApp } from './types'
import { ImageDraftGrid, ImageLightbox } from './ScanComponents'
import { useImageDraft } from './useImageDraft'
import { MAX_LABEL_IMAGES, sampleAssetUrl } from './imageUtils'
import './scan.css'

export function ScanScreenView() {
  const app = useApp<ScanApp>()
  useAppState(app)
  const notify = useCallback(
    (text: string, tone: AppMessageTone) => app.showMessage(text, tone),
    [app],
  )
  const draft = useImageDraft(MAX_LABEL_IMAGES, notify)
  const cameraRef = useRef<HTMLInputElement>(null)
  const galleryRef = useRef<HTMLInputElement>(null)
  const [previewIndex, setPreviewIndex] = useState<number | null>(null)
  const [sampleBusy, setSampleBusy] = useState<string | null>(null)

  const recognizing = Boolean(app.ui.processing)
  const busy = recognizing || draft.reading || sampleBusy != null
  const needsSetup = Boolean(app.scanNeedsAiSetup)
  const canSubmit = draft.images.length > 0 && !busy && !needsSetup

  const onFilesChange = (event: ChangeEvent<HTMLInputElement>) => {
    const files = event.target.files
    event.target.value = ''
    if (files != null && files.length > 0) void draft.addFiles(files)
  }

  const openPicker = (ref: typeof cameraRef) => {
    if (busy) return
    ref.current?.click()
  }

  const submit = (fine: boolean) => {
    if (!canSubmit) return
    const dataUrls = draft.images.map((image) => image.dataUrl)
    void Promise.resolve()
      .then(() => app.processLabelImages(dataUrls, fine))
      .catch((error: unknown) => {
        notify(error instanceof Error ? error.message : '识别没有完成，请稍后重试', AppMessageTone.ERROR)
      })
  }

  const applySample = (sample: LabelSample) => {
    if (busy) return
    if (!needsSetup) {
      void draft.addUrl(sampleAssetUrl(sample.asset))
      return
    }
    // 未配置 AI 时，示例文字仍可走本地解析，先让新用户看到一份结果
    setSampleBusy(sample.id)
    void Promise.resolve()
      .then(() => (sample.ingredient ? app.processIngredientText(sample.text) : app.processText(sample.text)))
      .catch((error: unknown) => {
        notify(error instanceof Error ? error.message : '示例解析没有完成，请稍后重试', AppMessageTone.ERROR)
      })
      .finally(() => setSampleBusy(null))
  }

  const draftUrls = draft.images.map((image) => image.dataUrl)
  const submitLabel = draft.reading
    ? '正在读取图片…'
    : sampleBusy != null
      ? '正在解析示例…'
      : recognizing
        ? '正在识别…'
        : draft.images.length > 0
          ? `开始识别（${draft.images.length} 张）`
          : '开始识别'

  return (
    <div className="nl-scan" aria-busy={busy}>
      <AppTopBar
        title="识别包装"
        subtitle="营养成分表 · 配料表 · 产品信息"
        onBack={() => {
          app.back()
        }}
      />

      <main className="nl-scan__body">
        {needsSetup && (
          <AppCard className="nl-scan__setup" containerColor="var(--warning-soft)" border={false}>
            <div className="nl-scan__setup-head">
              <IconTile
                icon={<AppIcon name="warning" size={20} />}
                tint="var(--warning)"
                container="var(--surface)"
                size={36}
              />
              <div>
                <h2 className="nl-scan__setup-title">拍照识别需要 AI 看图</h2>
                <p className="nl-scan__setup-text">
                  先在 AI 设置里配置一个支持看图的模型，再回来识别包装。也可以直接输入标签文字，本地就能分析。
                </p>
              </div>
            </div>
            <SecondaryButton
              text="去配置 AI"
              onClick={() => app.navigate(Screen.AI_SETTINGS)}
              icon={<AppIcon name="edit" size={18} />}
            />
          </AppCard>
        )}

        <AppCard className="nl-scan__capture">
          <div className="nl-scan__section-head">
            <h2 className="nl-scan__title">拍下营养成分表或配料表</h2>
            <p className="nl-scan__hint">
              一次识别会同时读取营养表、配料与产品信息；支持多角度连续添加，字小的地方可以靠近拍。
            </p>
          </div>

          <input
            ref={cameraRef}
            className="nl-scan__file"
            type="file"
            accept="image/*"
            capture="environment"
            multiple
            tabIndex={-1}
            aria-hidden="true"
            aria-label="拍照选择图片"
            onChange={onFilesChange}
          />
          <input
            ref={galleryRef}
            className="nl-scan__file"
            type="file"
            accept="image/*"
            multiple
            tabIndex={-1}
            aria-hidden="true"
            aria-label="从相册选择图片"
            onChange={onFilesChange}
          />

          <div className="nl-scan__pick">
            <PrimaryButton
              text="拍照"
              onClick={() => openPicker(cameraRef)}
              enabled={!busy}
              icon={<AppIcon name="camera" size={20} />}
            />
            <SecondaryButton
              text="从相册选择"
              onClick={() => openPicker(galleryRef)}
              enabled={!busy}
              icon={<AppIcon name="image" size={20} />}
            />
          </div>
          <p className="nl-scan__meta">
            网页端没有原生相机：拍照会打开系统相机或文件选择，一次最多识别 {MAX_LABEL_IMAGES} 张。
          </p>

          <ImageDraftGrid
            images={draft.images}
            onRemove={draft.remove}
            onPreview={setPreviewIndex}
            caption={`已选 ${draft.images.length} 张 · 点图片可预览，点右上角移除`}
          />

          {draft.images.length > 0 && (
            <div className="nl-scan__actions">
              <PrimaryButton
                text={submitLabel}
                onClick={() => submit(false)}
                enabled={canSubmit}
                icon={<AppIcon name="scan" size={20} />}
              />
              <SecondaryButton
                text="精细识别"
                onClick={() => submit(true)}
                enabled={canSubmit}
                ariaLabel="精细识别（把图片分成重叠局部再读一遍）"
              />
              <p className="nl-scan__note">
                小字看不清时可试「精细识别」：会把图片裁成有重叠的局部再读一遍，耗时更长。
              </p>
              <button
                type="button"
                className="nl-scan__link"
                onClick={draft.clear}
                disabled={busy}
              >
                清空已选图片
              </button>
            </div>
          )}
          {draft.images.length > 0 && needsSetup && (
            <p className="nl-scan__note nl-scan__note--warn">配置 AI 后才能识别，已选好的图片会保留。</p>
          )}
        </AppCard>

        <AppCard className="nl-scan__samples">
          <div className="nl-scan__section-head">
            <h2 className="nl-scan__title">手边没有包装？</h2>
            <p className="nl-scan__hint">
              {needsSetup
                ? '未配置 AI 时，可以直接用示例文字走本地解析，看看结果页长什么样。'
                : '用示例图片走一遍完整识别流程。'}
            </p>
          </div>
          <ul className="nl-scan__sample-list">
            {LABEL_SAMPLES.map((sample) => (
              <li key={sample.id} className="nl-scan__sample">
                <img
                  className="nl-scan__sample-img"
                  src={sampleAssetUrl(sample.asset)}
                  alt={`${sample.title}示例图`}
                  loading="lazy"
                />
                <div className="nl-scan__sample-text">
                  <p className="nl-scan__sample-title">{sample.title}</p>
                  <p className="nl-scan__sample-meta">
                    {sample.ingredient ? '配料表示例' : '营养成分表示例'}
                  </p>
                </div>
                <div className="nl-scan__sample-action">
                  <SecondaryButton
                    text={
                      sampleBusy === sample.id
                        ? '正在解析…'
                        : needsSetup
                          ? sample.ingredient
                            ? '解析示例配料'
                            : '解析示例标签'
                          : '选入示例图'
                    }
                    onClick={() => applySample(sample)}
                    enabled={!busy}
                    ariaLabel={`${sample.title}：${needsSetup ? '用示例文字解析' : '选入示例图'}`}
                  />
                </div>
              </li>
            ))}
          </ul>
        </AppCard>

        <button
          type="button"
          className="nl-scan__manual"
          onClick={() => app.openManual()}
          disabled={busy}
        >
          <AppIcon name="edit" size={20} />
          <span>
            <span className="nl-scan__manual-title">手动输入标签文字</span>
            <span className="nl-scan__manual-sub">没有清晰照片时，直接粘贴或输入标签上的文字</span>
          </span>
          <AppIcon name="chevron-right" size={18} />
        </button>
      </main>

      <ImageLightbox
        open={previewIndex != null}
        images={draftUrls}
        index={previewIndex ?? 0}
        onIndexChange={setPreviewIndex}
        onClose={() => setPreviewIndex(null)}
        label="预览已选图片"
      />
    </div>
  )
}

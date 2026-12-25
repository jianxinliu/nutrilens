/* [INPUT]: 依赖 React、AppContext、AppCard/AppTopBar/按钮/IconTile、Navigation.Screen、MealScanApp 与 scan 本地组件 */
/* [OUTPUT]: 导出 MealScanScreenView：拍餐页（拍照/相册多选、示例描述、补充说明、完成识别与文字记餐弹窗） */
/* [POS]: features/scan 的拍餐运行页，对应 Android MealScanScreen；识别由 AppModel.captureMeal / recognizeMealText 完成 */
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
import type { MealScanApp } from './types'
import { ImageDraftGrid, ImageLightbox, ModalDialog } from './ScanComponents'
import { useImageDraft } from './useImageDraft'
import { MAX_MEAL_IMAGES, takeSelectedFiles } from './imageUtils'
import './scan.css'

/** 文字记餐的示例描述，点一下填入输入框；与 Android 输入框占位示例一致。 */
const MEAL_TEXT_EXAMPLES = [
  '一碗米饭、番茄炒蛋、一杯牛奶',
  '早餐：豆浆一杯、鸡蛋两个、全麦面包一片',
  '半碗米饭、清炒西兰花、一份鸡胸肉',
] as const

export function MealScanScreenView() {
  const app = useApp<MealScanApp>()
  useAppState(app)
  const notify = useCallback(
    (text: string, tone: AppMessageTone) => app.showMessage(text, tone),
    [app],
  )
  const draft = useImageDraft(MAX_MEAL_IMAGES, notify)
  const cameraRef = useRef<HTMLInputElement>(null)
  const galleryRef = useRef<HTMLInputElement>(null)
  const [supplement, setSupplement] = useState('')
  const [previewIndex, setPreviewIndex] = useState<number | null>(null)
  const [textOpen, setTextOpen] = useState(false)
  const [manualText, setManualText] = useState('')

  const recognizing = Boolean(app.mealRecognizing || app.ui.processing)
  const busy = recognizing || draft.reading
  const needsSetup = Boolean(app.scanNeedsAiSetup)
  const canCapture = draft.images.length > 0 && !busy && !needsSetup
  const textError = app.mealTextError?.trim() ?? ''

  const onFilesChange = (event: ChangeEvent<HTMLInputElement>) => {
    const files = takeSelectedFiles(event.target)
    if (files.length > 0) void draft.addFiles(files)
  }

  const openPicker = (ref: typeof cameraRef) => {
    if (busy) return
    ref.current?.click()
  }

  const submitCapture = () => {
    if (!canCapture) return
    const images = draft.images.map((image) => image.dataUrl)
    void Promise.resolve()
      .then(() => app.captureMeal(images, supplement.trim()))
      .catch((error: unknown) => {
        notify(error instanceof Error ? error.message : '这一餐没有识别完成，请稍后重试', AppMessageTone.ERROR)
      })
  }

  const closeTextDialog = () => {
    if (recognizing) return
    setTextOpen(false)
  }

  const submitText = () => {
    const text = manualText.trim()
    if (text.length === 0 || recognizing) return
    void Promise.resolve()
      .then(() => app.recognizeMealText(text))
      .catch((error: unknown) => {
        notify(error instanceof Error ? error.message : '文字记餐没有完成，请稍后重试', AppMessageTone.ERROR)
      })
  }

  const draftUrls = draft.images.map((image) => image.dataUrl)
  const captureLabel = draft.reading
    ? '正在读取图片…'
    : recognizing
      ? '正在识别…'
      : draft.images.length > 0
        ? `完成识别（${draft.images.length} 张）`
        : '完成识别'

  return (
    <div className="nl-scan nl-scan--meal" aria-busy={busy}>
      <AppTopBar
        title="拍餐记录"
        onBack={() => {
          app.back()
        }}
      />

      <main className="nl-scan__body">
        <input
          ref={cameraRef}
          className="nl-scan__file"
          type="file"
          accept="image/*"
          capture="environment"
          multiple
          tabIndex={-1}
          aria-hidden="true"
          aria-label="拍照选择这一餐"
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
          aria-label="从相册选择这一餐"
          onChange={onFilesChange}
        />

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
                <h2 className="nl-scan__setup-title">拍餐识别需要 AI 看图</h2>
                <p className="nl-scan__setup-text">配置支持看图的模型后才能拍照记餐。</p>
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
          {draft.images.length === 0 ? (
            <>
              <div className="nl-scan__section-head">
                <h2 className="nl-scan__title">拍下这一餐</h2>
                <p className="nl-scan__hint">
                  最多 {MAX_MEAL_IMAGES} 张，不同菜品或角度可分张拍。用底部按钮拍照或从相册选图。
                </p>
              </div>

              <div className="nl-scan__meal-stage" aria-label="拍摄小贴士">
                <div className="nl-scan__stage-frame" aria-hidden="true">
                  <img
                    src="/meals/home_cook.jpg"
                    alt=""
                    width={84}
                    height={84}
                    className="nl-scan__stage-img"
                  />
                  <span className="nl-scan__stage-corners" />
                </div>
                <ul className="nl-scan__stage-tips">
                  <li>
                    <span className="nl-scan__stage-dot" aria-hidden="true" />
                    自然光俯拍整盘，尽量看清主食和配菜
                  </li>
                  <li>
                    <span className="nl-scan__stage-dot" aria-hidden="true" />
                    菜品多可分张连拍，自动合并去重
                  </li>
                  <li>
                    <span className="nl-scan__stage-dot" aria-hidden="true" />
                    选图后可补充「少油 / 两人份」等说明
                  </li>
                </ul>
              </div>
            </>
          ) : (
            <>
              <div className="nl-scan__draft-head">
                <span className="nl-scan__draft-count">
                  已选 {draft.images.length} / {MAX_MEAL_IMAGES} 张
                </span>
                <button
                  type="button"
                  className="nl-scan__draft-clear"
                  onClick={draft.clear}
                  disabled={busy}
                >
                  清空
                </button>
              </div>

              <ImageDraftGrid
                images={draft.images}
                onRemove={draft.remove}
                onPreview={setPreviewIndex}
              />

              <label className="nl-scan__field">
                <span className="nl-scan__field-label">补充说明（可选）</span>
                <textarea
                  className="nl-scan__textarea"
                  value={supplement}
                  onChange={(event) => setSupplement(event.target.value)}
                  placeholder="比如：这碗少油、两人份"
                  rows={2}
                  disabled={recognizing}
                />
              </label>

              {needsSetup && (
                <p className="nl-scan__note nl-scan__note--warn">配置 AI 后才能识别，已选好的图片会保留。</p>
              )}
            </>
          )}
        </AppCard>

        <AppCard className="nl-scan__examples">
          <div className="nl-scan__inline-head">
            <div className="nl-scan__inline-head-text">
              <h2 className="nl-scan__title">文字记餐</h2>
              <p className="nl-scan__meta">没拍照片时，点示例或直接输入这顿吃了什么</p>
            </div>
            <button
              type="button"
              className="nl-scan__inline-cta nl-pressable"
              onClick={() => setTextOpen(true)}
              disabled={recognizing}
            >
              <AppIcon name="edit" size={16} />
              <span>直接输入</span>
            </button>
          </div>
          <ul className="nl-scan__example-list">
            {MEAL_TEXT_EXAMPLES.map((example) => (
              <li key={example}>
                <button
                  type="button"
                  className="nl-scan__example"
                  onClick={() => {
                    setManualText(example)
                    setTextOpen(true)
                  }}
                  disabled={busy}
                >
                  {example}
                </button>
              </li>
            ))}
          </ul>
        </AppCard>
      </main>

      <ImageLightbox
        open={previewIndex != null}
        images={draftUrls}
        index={previewIndex ?? 0}
        onIndexChange={setPreviewIndex}
        onClose={() => setPreviewIndex(null)}
        label="预览已选餐食图片"
      />

      <ModalDialog
        open={textOpen}
        onClose={closeTextDialog}
        label="只用文字记录这一餐"
        className="nl-lightbox nl-scan-dialog"
      >
        <div className="nl-scan-dialog__body">
          <h2 className="nl-scan-dialog__title">只用文字记录这一餐</h2>
          <p className="nl-scan-dialog__hint">例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。</p>
          <textarea
            className="nl-scan__textarea nl-scan-dialog__textarea"
            value={manualText}
            onChange={(event) => setManualText(event.target.value)}
            placeholder="例如：一碗米饭、番茄炒蛋、一杯牛奶"
            rows={4}
            disabled={recognizing}
            autoFocus
            aria-label="这一餐吃了什么"
          />
          <div className="nl-scan-dialog__examples" aria-label="示例描述">
            {MEAL_TEXT_EXAMPLES.map((example) => (
              <button
                key={example}
                type="button"
                className="nl-scan-dialog__chip"
                onClick={() => setManualText(example)}
                disabled={recognizing}
              >
                {example}
              </button>
            ))}
          </div>
          {textError && (
            <p className="nl-scan-dialog__error" role="alert">
              {textError}
            </p>
          )}
          <div className="nl-scan-dialog__actions">
            <SecondaryButton text="取消" onClick={closeTextDialog} enabled={!recognizing} />
            <PrimaryButton
              text={recognizing ? '识别中…' : '开始识别'}
              onClick={submitText}
              enabled={manualText.trim().length > 0 && !recognizing}
            />
          </div>
        </div>
      </ModalDialog>

      <div className="nl-scan__sticky-bar" aria-label="拍餐底部操作栏">
        {draft.images.length === 0 ? (
          <div className="nl-scan__sticky-row nl-scan__sticky-row--empty">
            <SecondaryButton
              text="相册"
              onClick={() => openPicker(galleryRef)}
              enabled={!busy}
              icon={<AppIcon name="image" size={18} />}
            />
            <PrimaryButton
              text="拍下这一餐"
              onClick={() => openPicker(cameraRef)}
              enabled={!busy}
              icon={<AppIcon name="camera" size={20} />}
            />
          </div>
        ) : (
          <div className="nl-scan__sticky-row nl-scan__sticky-row--multi">
            <button
              type="button"
              className="nl-scan__sticky-icon"
              onClick={() => openPicker(galleryRef)}
              disabled={busy || draft.images.length >= MAX_MEAL_IMAGES}
              aria-label="从相册补选图片"
            >
              <AppIcon name="image" size={20} />
            </button>
            <SecondaryButton
              text="再拍一张"
              onClick={() => openPicker(cameraRef)}
              enabled={!busy && draft.images.length < MAX_MEAL_IMAGES}
              icon={<AppIcon name="camera" size={18} />}
            />
            <PrimaryButton
              text={captureLabel}
              onClick={submitCapture}
              enabled={canCapture}
              icon={<AppIcon name="check" size={20} />}
            />
          </div>
        )}
      </div>
    </div>
  )
}

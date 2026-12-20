/**
 * [INPUT]: 依赖 useApp<MealApp>、MealModal、共享按钮与图标
 * [OUTPUT]: 导出 MealTextDialog（饮食页空态的文字记餐弹窗）
 * [POS]: 饮食页空态的可选文字入口；提交 recognizeMealText 后等待本轮识别结束，成功交给 AppModel 换页或自行关闭，失败留在弹窗
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useId, useRef, useState } from 'react'
import { useApp } from '../../ui/app/AppContext'
import { PrimaryButton, SecondaryButton } from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import type { MealApp } from './MealApp'
import { MealModal } from './MealModal'

export interface MealTextDialogProps {
  onClose: () => void
}

/**
 * 文字记餐。成功时：有食物 → AppModel 切到确认页（本弹窗随宿主卸载）；
 * 只有饮水 → 留在饮食页，由本组件观察到「识别已结束且没有错误」后关闭。
 */
export function MealTextDialog({ onClose }: MealTextDialogProps) {
  const app = useApp<MealApp>()
  const [text, setText] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [localError, setLocalError] = useState('')
  const sawRecognizing = useRef(false)
  const fieldId = useId()
  const hintId = useId()
  const errorId = useId()

  const recognizing = app.mealRecognizing === true
  const appError = (app.mealTextError ?? '').trim()

  useEffect(() => {
    if (!submitted) return
    if (recognizing) {
      sawRecognizing.current = true
      return
    }
    if (!sawRecognizing.current) return
    sawRecognizing.current = false
    if (appError === '') onClose()
  }, [submitted, recognizing, appError, onClose])

  const submit = (): void => {
    const trimmed = text.trim()
    if (trimmed === '' || recognizing) return
    setSubmitted(true)
    setLocalError('')
    try {
      const result = app.recognizeMealText(trimmed)
      if (result != null && typeof (result as Promise<void>).then === 'function') {
        void (result as Promise<void>).catch(() => {
          setLocalError('这次没有识别完成，请再试一次。')
        })
      }
    } catch {
      setLocalError('这次没有识别完成，请再试一次。')
    }
  }

  const shownError = localError !== '' ? localError : submitted && !recognizing ? appError : ''
  const busy = recognizing

  return (
    <MealModal
      title="文字记录这一餐"
      variant="dialog"
      onClose={onClose}
      dismissible={!busy}
      className="meal-text-dialog"
    >
      <p className="meal-text-dialog__helper" id={hintId}>
        例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。
      </p>
      <label className="meal-field" htmlFor={fieldId}>
        <span className="meal-field__label">吃了什么、大概多少</span>
        <textarea
          id={fieldId}
          className="meal-textarea meal-text-dialog__textarea"
          value={text}
          rows={4}
          maxLength={500}
          disabled={busy}
          placeholder="说说这一餐吃了什么…"
          aria-describedby={`${hintId}${shownError !== '' ? ` ${errorId}` : ''}`}
          aria-invalid={shownError !== ''}
          onChange={(event) => setText(event.target.value)}
        />
      </label>

      {busy && (
        <p className="meal-text-dialog__status" role="status">
          <span className="meal-review__spinner" aria-hidden="true" />
          正在识别你吃的内容…
        </p>
      )}
      {!busy && shownError !== '' && (
        <p className="meal-text-dialog__error" id={errorId} role="alert">
          <AppIcon name="warning" size={15} />
          {shownError}
        </p>
      )}

      <div className="meal-text-dialog__actions">
        <SecondaryButton text="取消" onClick={onClose} enabled={!busy} />
        <PrimaryButton
          text={busy ? '识别中…' : '识别这一餐'}
          icon={<AppIcon name="scan" size={16} />}
          onClick={submit}
          enabled={!busy && text.trim() !== ''}
        />
      </div>
    </MealModal>
  )
}

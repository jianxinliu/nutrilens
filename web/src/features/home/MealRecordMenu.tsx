/**
 * [INPUT]: 依赖 Modal/SheetRow/WaterCupDialog、AppIcon、实体类型与 HomeApp 局部契约
 * [OUTPUT]: 导出 MealRecordMenu、TextRecordDialog 与 ScanPickerSheet
 * [POS]: 首页「记录一餐」菜单及二级弹层；拍照/文字/从识别记录加入/喝一杯与改杯量的唯一入口
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useEffect, useRef, useState } from 'react'
import { AppIcon } from '../../ui/components/BrandIcons'
import { PrimaryButton, SecondaryButton } from '../../ui/components/Components'
import type { HistoryEntity } from '../../core/data/Entities'
import { Modal, SheetRow } from './HomeSheets'
import { mealRecordPickableScans } from './homeModel'
import type { HomeApp } from './types'

export interface MealRecordMenuProps {
  waterCupMl: number
  onPhoto: () => void
  onText: () => void
  onPickScans: () => void
  onWater: () => void
  onChangeCup: () => void
  onClose: () => void
}

export function MealRecordMenu({
  waterCupMl,
  onPhoto,
  onText,
  onPickScans,
  onWater,
  onChangeCup,
  onClose,
}: MealRecordMenuProps) {
  const act = (action: () => void) => {
    onClose()
    action()
  }
  return (
    <Modal title="记录一餐" variant="dialog" onClose={onClose} className="home-meal-menu">
      <div className="home-sheet-list">
        <SheetRow
          icon={<AppIcon name="camera" size={19} />}
          title="拍照记录"
          subtitle="拍下餐盘，估算营养与膳食结构"
          tint="var(--accent)"
          container="var(--accent-soft)"
          onClick={() => act(onPhoto)}
        />
        <SheetRow
          icon={<AppIcon name="edit" size={19} />}
          title="文字记录"
          subtitle="直接说吃了什么，自动识别"
          tint="var(--brand)"
          container="var(--brand-soft)"
          onClick={() => act(onText)}
        />
        <SheetRow
          icon={<AppIcon name="book" size={19} />}
          title="从识别记录加入"
          subtitle="把刚看过的包装记进这一餐"
          tint="var(--info)"
          container="var(--info-soft)"
          onClick={() => act(onPickScans)}
        />
        <SheetRow
          icon={<AppIcon name="water" size={19} />}
          title="喝一杯"
          subtitle={`按常用杯量 ${waterCupMl} ml 记一杯水`}
          tint="var(--info)"
          container="var(--info-soft)"
          onClick={() => act(onWater)}
          trailing={
            <button type="button" className="home-link-button nl-pressable" onClick={() => act(onChangeCup)}>
              改杯量
            </button>
          }
        />
      </div>
      <div className="home-modal__actions">
        <SecondaryButton text="取消" onClick={onClose} />
      </div>
    </Modal>
  )
}

export interface TextRecordDialogProps {
  app: HomeApp
  onClose: () => void
}

/** 文字记餐：提交后等本轮识别结束；成功交给上层/AppModel 收尾，失败则留在弹窗显示错误。 */
export function TextRecordDialog({ app, onClose }: TextRecordDialogProps) {
  const [text, setText] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const sawRecognizing = useRef(false)
  const recognizing = app.mealRecognizing
  const error = app.mealTextError

  useEffect(() => {
    if (!submitted) return
    if (recognizing) {
      sawRecognizing.current = true
      return
    }
    if (!sawRecognizing.current) return
    sawRecognizing.current = false
    if (!(error ?? '').trim()) onClose()
  }, [submitted, recognizing, error, onClose])

  const submit = () => {
    const trimmed = text.trim()
    if (!trimmed || recognizing) return
    setSubmitted(true)
    app.recognizeMealText(trimmed)
  }

  const shownError = submitted && !recognizing ? (error ?? '').trim() : ''

  return (
    <Modal title="文字记录这一餐" variant="dialog" onClose={onClose} dismissible={!recognizing}>
      <p className="home-text-helper">例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。</p>
      <label className="home-field-label" htmlFor="home-meal-text">
        描述食物与大致份量
      </label>
      <textarea
        id="home-meal-text"
        className="home-textarea"
        value={text}
        rows={3}
        placeholder="描述食物与大致份量"
        disabled={recognizing}
        onChange={(event) => setText(event.target.value)}
      />
      <p className="home-text-note">AI 会按描述估算份量与营养，结果仅供参考，可在确认页调整。</p>
      {shownError !== '' && (
        <p className="home-text-error" role="alert">
          {shownError}
        </p>
      )}
      <div className="home-modal__actions">
        <SecondaryButton text="取消" onClick={onClose} enabled={!recognizing} />
        <PrimaryButton
          text={recognizing ? '识别中…' : '开始识别'}
          onClick={submit}
          enabled={text.trim().length > 0 && !recognizing}
        />
      </div>
    </Modal>
  )
}

export interface ScanPickerSheetProps {
  history: HistoryEntity[]
  onPick: (item: HistoryEntity) => void
  onClose: () => void
}

export function ScanPickerSheet({ history, onPick, onClose }: ScanPickerSheetProps) {
  const scans = mealRecordPickableScans(history)
  return (
    <Modal title="加入已识别的食品" variant="sheet" onClose={onClose}>
      {scans.length === 0 ? (
        <p className="home-sheet-empty__text">还没有识别记录</p>
      ) : (
        <div className="home-sheet-list">
          {scans.map((item) => (
            <SheetRow
              key={item.id}
              icon={<AppIcon name="image" size={18} />}
              title={item.title.trim() || '未命名食品'}
              subtitle={item.verdictTitle.trim() ? item.verdictTitle : undefined}
              tint="var(--brand)"
              container="var(--brand-soft)"
              onClick={() => {
                onClose()
                onPick(item)
              }}
            />
          ))}
        </div>
      )}
    </Modal>
  )
}

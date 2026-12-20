/**
 * [INPUT]: 依赖 React 的输入状态、AppContext、局部 ReferenceApp、通用顶栏/按钮组件与 referenceUtils 的手动输入文案分派
 * [OUTPUT]: 导出零参数页面组件 ManualEntryScreenView，按当前扫描模式展示说明与示例，通过 AppModel 提交文字或配料文本
 * [POS]: features/reference 的手动/文字输入页，对应 Android ManualEntryScreen.kt；不直接访问数据库或 AI 客户端
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import { useState } from 'react'
import { useApp, useAppState } from '../../ui/app/AppContext'
import { AppTopBar, PrimaryButton, SecondaryButton } from '../../ui/components/Components'
import type { ReferenceApp } from './ReferenceAppModel'
import { manualCopy, manualSubmitKind } from './referenceUtils'
import './reference.css'

/**
 * 手动输入：配料表模式交给配料解析，其余模式按营养文本解析。
 * 文案、示例与提交入口都随当前扫描模式切换。
 */
export function ManualEntryScreenView() {
  const app = useApp<ReferenceApp>()
  useAppState(app)

  const [text, setText] = useState('')

  const copy = manualCopy(app.ui.scanMode)
  const submitKind = manualSubmitKind(app.ui.scanMode, text)
  const processing = app.ui.processing
  const errorText = app.ui.error !== null && app.ui.error.trim() !== '' ? app.ui.error : null

  function submit(): void {
    if (submitKind === null || processing) return
    if (submitKind === 'ingredients') {
      app.processIngredientText(text)
    } else {
      app.processText(text)
    }
  }

  return (
    <main className="ref-page">
      <AppTopBar
        title={copy.title}
        onBack={() => {
          app.back()
        }}
      />

      <p className="ref-hint">{copy.description}</p>

      <textarea
        className="ref-textarea"
        aria-label={copy.title}
        placeholder={copy.placeholder}
        value={text}
        spellCheck={false}
        onChange={(event) => setText(event.target.value)}
      />

      {errorText !== null && (
        <p className="ref-error" role="alert">
          {errorText}
        </p>
      )}

      <div className="ref-actions">
        <SecondaryButton text="填充示例" onClick={() => setText(copy.sample)} />
        <PrimaryButton
          text={processing ? '正在分析…' : '开始分析'}
          enabled={!processing && submitKind !== null}
          onClick={submit}
        />
      </div>
    </main>
  )
}

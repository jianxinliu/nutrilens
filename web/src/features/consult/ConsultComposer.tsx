/**
 * [INPUT]: 本地草稿、加载状态、已选图片（dataURL）与发送/停止/附件回调；../../core/app/AiImagePayload 的 encodeDataUrlForAi（长边 1600 JPEG 88 重编码）。
 * [OUTPUT]: 移动优先的输入栏：多行自适应、发送/停止、图片选择+缩放编码+预览+清除；桌面 Enter 发送、Shift+Enter 换行。
 * [POS]: web/src/features/consult/ConsultComposer.tsx — 对齐 Android AiAdvisorScreen 底部输入区。
 * [PROTOCOL]: 草稿只存在本组件外层的本地 state；发送成功后由页面清空。附件读完 dataURL、缩放编码后交给 app.attachConsultImage。
 */
import { useEffect, useRef, useState } from 'react'
import type { ChangeEvent, KeyboardEvent } from 'react'
import { encodeImageToDataUrlForAi } from '../../core/app/AiImagePayload'
import { AppIcon } from '../../ui/components/BrandIcons'

export interface ConsultComposerProps {
  value: string
  onChange: (value: string) => void
  onSend: () => void
  onStop: () => void
  loading: boolean
  image: string | null
  onAttachImage: (dataUrl: string) => void
  onClearImage: () => void
  placeholder: string
  answering: boolean
}

const MAX_TEXTAREA_HEIGHT = 116

function isCoarsePointer(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return false
  return window.matchMedia('(pointer: coarse)').matches
}

function readFileAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => {
      if (typeof reader.result === 'string') resolve(reader.result)
      else reject(new Error('图片读取结果不是 dataURL'))
    }
    reader.onerror = () => reject(reader.error ?? new Error('图片读取失败'))
    reader.readAsDataURL(file)
  })
}

function SendGlyph() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <path d="M12 19V5M5.5 11.5 12 5l6.5 6.5" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

function StopGlyph() {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden="true">
      <rect x="5" y="5" width="14" height="14" rx="3" fill="currentColor" />
    </svg>
  )
}

export function ConsultComposer({
  value,
  onChange,
  onSend,
  onStop,
  loading,
  image,
  onAttachImage,
  onClearImage,
  placeholder,
  answering,
}: ConsultComposerProps) {
  const textareaRef = useRef<HTMLTextAreaElement | null>(null)
  const fileRef = useRef<HTMLInputElement | null>(null)
  const [readError, setReadError] = useState<string | null>(null)

  // 多行自适应：先缩回 auto 再按 scrollHeight 长高，最多 4 行左右。
  useEffect(() => {
    const el = textareaRef.current
    if (!el) return
    el.style.height = 'auto'
    el.style.height = `${Math.min(el.scrollHeight, MAX_TEXTAREA_HEIGHT)}px`
  }, [value])

  const pickImage = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.currentTarget.files?.[0]
    // 允许连续选择同一张图
    event.currentTarget.value = ''
    if (!file) return
    setReadError(null)
    if (!file.type.startsWith('image/') && !(file.type === '' && /\.(jpe?g|png|webp|gif|heic|heif|avif|bmp)$/i.test(file.name))) {
      setReadError('请选择图片文件')
      return
    }
    encodeImageToDataUrlForAi(file)
      .then((dataUrl) => {
        if (dataUrl === null) throw new Error('图片编码失败')
        onAttachImage(dataUrl)
      })
      .catch(() => {
        setReadError('图片读取失败，请换一张试试')
      })
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key !== 'Enter') return
    // 输入法组字期间的回车不能当发送
    if (event.nativeEvent.isComposing || event.keyCode === 229) return
    if (event.shiftKey) return
    if (isCoarsePointer()) return
    event.preventDefault()
    if (!loading && value.trim() !== '') onSend()
  }

  const canSend = !loading && value.trim() !== ''
  const shownPlaceholder = answering ? '也可以直接打字回答…' : placeholder

  return (
    <div className="consult-composer-wrap">
      {image && (
        <div className="consult-attach nl-card">
          <img className="consult-attach__thumb" src={image} alt="待发送的图片" />
          <span className="consult-attach__text">已添加图片，会一起发给模型</span>
          <button type="button" className="consult-attach__remove" aria-label="移除图片" onClick={onClearImage}>
            <AppIcon name="close" size={16} />
          </button>
        </div>
      )}
      {readError && (
        <div className="consult-attach__error" role="alert">
          {readError}
        </div>
      )}
      <div className="consult-composer">
        <button
          type="button"
          className="consult-composer__attach"
          aria-label="添加图片"
          onClick={() => fileRef.current?.click()}
        >
          <AppIcon name="image" size={20} />
        </button>
        <input
          ref={fileRef}
          className="consult-composer__file"
          type="file"
          accept="image/*"
          aria-label="选择图片"
          tabIndex={-1}
          onChange={pickImage}
        />
        <textarea
          ref={textareaRef}
          className="consult-composer__input"
          rows={1}
          value={value}
          placeholder={shownPlaceholder}
          aria-label="输入咨询内容"
          onChange={(event) => onChange(event.currentTarget.value)}
          onKeyDown={handleKeyDown}
        />
        {loading ? (
          <button type="button" className="consult-composer__stop" aria-label="停止" onClick={onStop}>
            <StopGlyph />
          </button>
        ) : (
          <button
            type="button"
            className="consult-composer__send"
            aria-label="发送"
            disabled={!canSend}
            onClick={onSend}
          >
            <SendGlyph />
          </button>
        )}
      </div>
    </div>
  )
}

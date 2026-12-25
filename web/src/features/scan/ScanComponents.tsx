/* [INPUT]: 依赖 React、AppContext、ui/components 的 AppCard/IconTile/StatusBadge/severityTone、TrustOrigin 与 ImagePaths */
/* [OUTPUT]: 导出 TrustBadge、TrustNote、MemoryAlertCard、ModalDialog、ImageLightbox、ScanImagePreview、ImageDraftGrid */
/* [POS]: 扫描与结果页共用的本地展示组件（信任徽章、记忆提醒、原图预览/缩放、已选图片网格） */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../CLAUDE.md */

import { useEffect, useMemo, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { AppCard, IconTile, StatusBadge, StatusTone, severityTone } from '../../ui/components/Components'
import { AppIcon } from '../../ui/components/BrandIcons'
import { useApp, useAppState } from '../../ui/app/AppContext'
import type { AppStore } from '../../ui/app/AppContext'
import type { MemoryAlert } from '../../core/app/Navigation'
import { ImagePaths } from '../../core/data/ImagePaths'
import {
  TrustOrigin,
  trustOriginBadgeText,
  trustOriginLabel,
} from '../../core/logic/TrustOrigin'
import type { DraftImage } from './useImageDraft'

/** 结论旁的信任标注，对应 Android TrustBadge：固定 info 徽标 + 「来源 · 仅供参考」。 */
export function TrustBadge({ origin }: { origin: TrustOrigin | null | undefined }) {
  if (!origin) return null
  return <StatusBadge text={trustOriginBadgeText(origin)} tone={StatusTone.INFO} />
}

/** 卡片内联的来源说明，对应 Android TrustNote/SourceNote。 */
export function TrustNote({
  origin,
  note,
}: {
  origin: TrustOrigin | null | undefined
  note?: string | null
}) {
  if (!origin) return null
  const trimmed = note?.trim()
  const text = trimmed ? `${trustOriginLabel(origin)} · ${trimmed} · 仅供参考` : trustOriginBadgeText(origin)
  return <p className="nl-trust-note">{text}</p>
}

/** 根据本地记忆规则给出的用餐提醒；没有提醒时不占位。 */
export function MemoryAlertCard({ alerts }: { alerts: readonly MemoryAlert[] }) {
  if (alerts.length === 0) return null
  return (
    <AppCard className="nl-memory-alert">
      <div className="nl-memory-alert__head">
        <IconTile
          icon={<AppIcon name="heart" size={20} />}
          tint="var(--brand)"
          container="var(--brand-soft)"
          size={36}
        />
        <h2 className="nl-memory-alert__title">根据你的记忆</h2>
      </div>
      <ul className="nl-memory-alert__list">
        {alerts.map((alert, index) => (
          <li key={`${alert.title}-${index}`} className={`nl-memory-alert__row nl-tone--${severityTone(alert.level).toLowerCase()}`}>
            <span className="nl-tone-dot" aria-hidden="true" />
            <div className="nl-memory-alert__text">
              <p className="nl-memory-alert__row-title">{alert.title}</p>
              <p className="nl-memory-alert__detail">{alert.detail}</p>
            </div>
          </li>
        ))}
      </ul>
    </AppCard>
  )
}

/** 原生 dialog 封装：打开时 showModal，Esc 或点击遮罩关闭。 */
export function ModalDialog({
  open,
  onClose,
  label,
  className,
  children,
}: {
  open: boolean
  onClose: () => void
  label: string
  className?: string
  children: ReactNode
}) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const onCloseRef = useRef(onClose)
  onCloseRef.current = onClose

  useEffect(() => {
    const dialog = dialogRef.current
    if (!dialog) return
    if (open) {
      if (!dialog.open) dialog.showModal()
    } else if (dialog.open) {
      dialog.close()
    }
  }, [open])

  return (
    <dialog
      ref={dialogRef}
      className={className}
      aria-label={label}
      onCancel={(event) => {
        event.preventDefault()
        onCloseRef.current()
      }}
      onClick={(event) => {
        if (event.target === dialogRef.current) onCloseRef.current()
      }}
      onClose={() => {
        if (open) onCloseRef.current()
      }}
    >
      {children}
    </dialog>
  )
}

export interface ImageLightboxProps {
  open: boolean
  images: readonly string[]
  index: number
  onIndexChange: (index: number) => void
  onClose: () => void
  label?: string
}

/** 原图浮层：适配屏幕查看，可放大到 2 倍并滚动，多张时可前后切换。 */
export function ImageLightbox({
  open,
  images,
  index,
  onIndexChange,
  onClose,
  label = '查看原图',
}: ImageLightboxProps) {
  const [zoomed, setZoomed] = useState(false)
  const safeIndex = images.length === 0 ? 0 : Math.min(Math.max(index, 0), images.length - 1)
  const current = images[safeIndex]

  useEffect(() => {
    setZoomed(false)
  }, [open, safeIndex])

  return (
    <ModalDialog open={open} onClose={onClose} label={label} className="nl-lightbox">
      {current && (
        <>
          <div className="nl-lightbox__bar">
            <span className="nl-lightbox__count">
              {safeIndex + 1}/{images.length}
            </span>
            <div className="nl-lightbox__actions">
              <button
                type="button"
                className="nl-lightbox__btn"
                onClick={() => setZoomed((value) => !value)}
                aria-pressed={zoomed}
              >
                {zoomed ? '适应屏幕' : '放大查看'}
              </button>
              <button type="button" className="nl-lightbox__btn" onClick={onClose}>
                关闭
              </button>
            </div>
          </div>
          <div className={`nl-lightbox__stage${zoomed ? ' is-zoomed' : ''}`}>
            <img
              className="nl-lightbox__img"
              src={current}
              alt={`原图 ${safeIndex + 1}/${images.length}`}
              onClick={() => setZoomed((value) => !value)}
            />
          </div>
          {images.length > 1 && (
            <div className="nl-lightbox__nav">
              <button
                type="button"
                className="nl-lightbox__btn"
                disabled={safeIndex <= 0}
                onClick={() => onIndexChange(safeIndex - 1)}
                aria-label="上一张原图"
              >
                <AppIcon name="chevron-left" size={18} />
                上一张
              </button>
              <button
                type="button"
                className="nl-lightbox__btn"
                disabled={safeIndex >= images.length - 1}
                onClick={() => onIndexChange(safeIndex + 1)}
                aria-label="下一张原图"
              >
                下一张
                <AppIcon name="chevron-right" size={18} />
              </button>
            </div>
          )}
        </>
      )}
    </ModalDialog>
  )
}

interface ImageReaderApp extends AppStore {
  imageUrl: (path: string) => Promise<string | null>
}

/** 识别原图：读取一张或多张存储路径，横滑切换，点击放大。 */
export function ScanImagePreview({ path, className }: { path: string | null; className?: string }) {
  const app = useApp<ImageReaderApp>()
  useAppState(app)
  const paths = useMemo(() => ImagePaths.parse(path), [path])
  const [urls, setUrls] = useState<string[]>([])
  const [index, setIndex] = useState(0)
  const [open, setOpen] = useState(false)
  const trackRef = useRef<HTMLDivElement>(null)
  const pathKey = paths.join('\n')

  useEffect(() => {
    let cancelled = false
    setIndex(0)
    setOpen(false)
    if (paths.length === 0) {
      setUrls([])
      return
    }
    void Promise.all(
      paths.map((item) =>
        Promise.resolve()
          .then(() => app.imageUrl(item))
          .catch(() => null),
      ),
    ).then((resolved) => {
      if (cancelled) return
      setUrls(resolved.filter((url): url is string => typeof url === 'string' && url.length > 0))
    })
    return () => {
      cancelled = true
    }
    // paths 由 pathKey 唯一决定，避免数组引用变化导致重复读取
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [app, pathKey])

  if (urls.length === 0) return null

  return (
    <div className={`nl-scan-image ${className ?? ''}`.trim()}>
      <div
        ref={trackRef}
        className="nl-scan-image__track"
        role="group"
        aria-label="识别原图"
        onScroll={(event) => {
          const target = event.currentTarget
          if (target.clientWidth === 0) return
          const next = Math.round(target.scrollLeft / target.clientWidth)
          setIndex(Math.min(Math.max(next, 0), urls.length - 1))
        }}
      >
        {urls.map((url, i) => (
          <button
            key={`${url.slice(0, 32)}-${i}`}
            type="button"
            className="nl-scan-image__slide"
            onClick={() => {
              setIndex(i)
              setOpen(true)
            }}
            aria-label={`放大查看第 ${i + 1} 张原图`}
          >
            <img className="nl-scan-image__img" src={url} alt={`识别原图 ${i + 1}`} />
          </button>
        ))}
      </div>
      {urls.length > 1 && (
        <>
          <span className="nl-scan-image__count" aria-hidden="true">
            {index + 1}/{urls.length}
          </span>
          <div className="nl-scan-image__dots" aria-hidden="true">
            {urls.map((_, i) => (
              <span key={i} className={`nl-scan-image__dot${i === index ? ' is-active' : ''}`} />
            ))}
          </div>
        </>
      )}
      <ImageLightbox
        open={open}
        images={urls}
        index={index}
        onIndexChange={setIndex}
        onClose={() => setOpen(false)}
        label="查看识别原图"
      />
    </div>
  )
}

/** 待识别图片网格：可预览、逐张移除，并支持在末尾直接点击「再拍一张」补拍。 */
export function ImageDraftGrid({
  images,
  onRemove,
  onPreview,
  onAddMore,
  max,
  addMoreLabel = '再拍一张',
  disabled = false,
  caption,
}: {
  images: readonly DraftImage[]
  onRemove: (id: string) => void
  onPreview: (index: number) => void
  onAddMore?: () => void
  max?: number
  addMoreLabel?: string
  disabled?: boolean
  caption?: string
}) {
  if (images.length === 0) return null
  const canAddMore = Boolean(onAddMore) && (max == null || images.length < max)
  return (
    <div className="nl-draft">
      {caption != null && <p className="nl-draft__caption">{caption}</p>}
      <ul className="nl-draft__grid">
        {images.map((image, index) => (
          <li key={image.id} className="nl-draft__item">
            <button
              type="button"
              className="nl-draft__thumb"
              onClick={() => onPreview(index)}
              aria-label={`预览第 ${index + 1} 张已选图片`}
            >
              <img src={image.dataUrl} alt={`已选图片 ${index + 1}`} />
            </button>
            <button
              type="button"
              className="nl-draft__remove"
              onClick={() => onRemove(image.id)}
              aria-label={`移除第 ${index + 1} 张图片`}
            >
              <AppIcon name="close" size={16} />
            </button>
          </li>
        ))}
        {canAddMore && (
          <li className="nl-draft__item">
            <button
              type="button"
              className="nl-draft__add"
              onClick={onAddMore}
              disabled={disabled}
              aria-label={addMoreLabel}
            >
              <AppIcon name="camera" size={20} />
              <span>{addMoreLabel}</span>
            </button>
          </li>
        )}
      </ul>
    </div>
  )
}

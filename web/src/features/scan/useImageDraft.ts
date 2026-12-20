/* [INPUT]: 依赖 React 状态钩子、AppMessageTone 与 ./imageUtils 的读取与上限函数 */
/* [OUTPUT]: 导出 DraftImage、useImageDraft：管理已选图片的读取中状态、增删、上限与提示 */
/* [POS]: features/scan 的图片草稿状态钩子，供包装识别/拍餐页共用；文件读取中的并发由 pending 计数约束 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../CLAUDE.md */

import { useCallback, useRef, useState } from 'react'
import { AppMessageTone } from '../../core/logic/AppMessage'
import {
  formatSelectionNotice,
  readBlobAsDataUrl,
  readUrlAsDataUrl,
  selectImages,
} from './imageUtils'

export interface DraftImage {
  id: string
  dataUrl: string
}

type Notify = (text: string, tone: AppMessageTone) => void

export function useImageDraft(max: number, notify: Notify) {
  const [images, setImages] = useState<DraftImage[]>([])
  const [reading, setReading] = useState(false)
  const imagesRef = useRef<DraftImage[]>(images)
  imagesRef.current = images
  /** 正在转 data URL 的图片数量，避免并发选择时突破上限。 */
  const pendingRef = useRef(0)
  const seqRef = useRef(0)
  const notifyRef = useRef(notify)
  notifyRef.current = notify

  const nextId = useCallback(() => {
    seqRef.current += 1
    return `img-${Date.now()}-${seqRef.current}`
  }, [])

  const addFiles = useCallback(
    async (files: FileList | readonly File[] | null) => {
      const list = files == null ? [] : Array.from(files)
      if (list.length === 0) return
      const used = imagesRef.current.length + pendingRef.current
      const selection = selectImages(list, used, max)
      const notice = formatSelectionNotice(selection, max)
      if (notice) notifyRef.current(notice, AppMessageTone.WARNING)
      if (selection.accepted.length === 0) return
      pendingRef.current += selection.accepted.length
      setReading(true)
      let failed = 0
      try {
        const results = await Promise.all(
          selection.accepted.map(async (file) => {
            try {
              return { ok: true as const, dataUrl: await readBlobAsDataUrl(file) }
            } catch {
              return { ok: false as const }
            }
          }),
        )
        const added: DraftImage[] = []
        for (const result of results) {
          if (result.ok) added.push({ id: nextId(), dataUrl: result.dataUrl })
          else failed += 1
        }
        if (added.length > 0) {
          setImages((current) => [...current, ...added].slice(0, max))
        }
      } finally {
        pendingRef.current = Math.max(0, pendingRef.current - selection.accepted.length)
        setReading(false)
      }
      if (failed > 0) {
        notifyRef.current(`有 ${failed} 张图片无法读取，已跳过`, AppMessageTone.ERROR)
      }
    },
    [max, nextId],
  )

  const addUrl = useCallback(
    async (url: string) => {
      if (imagesRef.current.length + pendingRef.current >= max) {
        notifyRef.current(`一次最多识别 ${max} 张，已忽略多余的照片`, AppMessageTone.WARNING)
        return
      }
      pendingRef.current += 1
      setReading(true)
      try {
        const dataUrl = await readUrlAsDataUrl(url)
        setImages((current) => (current.length >= max ? current : [...current, { id: nextId(), dataUrl }]))
      } catch (error) {
        const message = error instanceof Error ? error.message : '无法读取示例图片'
        notifyRef.current(message, AppMessageTone.ERROR)
      } finally {
        pendingRef.current = Math.max(0, pendingRef.current - 1)
        setReading(false)
      }
    },
    [max, nextId],
  )

  const remove = useCallback((id: string) => {
    setImages((current) => current.filter((image) => image.id !== id))
  }, [])

  const clear = useCallback(() => setImages([]), [])

  return { images, reading, addFiles, addUrl, remove, clear }
}

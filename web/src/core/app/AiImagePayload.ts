/* [INPUT]: 不依赖框架；使用浏览器 createImageBitmap/OffscreenCanvas 或 document canvas，Node 环境自动退回原图字节
 * [OUTPUT]: 导出 AI_IMAGE_MAX_SIDE、AI_IMAGE_JPEG_QUALITY、fitImageWithin、encodeImageForAi、encodeImageToDataUrlForAi、encodeDataUrlForAi
 * [POS]: web/src/core/app 的 AI 图片发送前编码，对齐 Android AiClient.encodeBitmap（长边 1600、JPEG 88）；被 AppModelScanning/AppModelConsult 与咨询附图选择器调用
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import type { AiImageInput } from '../ai/AiClient'
import { dataUrlToBlob } from '../data/ScanImageStore'

/** 与 Android `AiClient.CHAT_IMAGE_SIDE` / `RECOGNIZE_IMAGE_SIDE` 一致。 */
export const AI_IMAGE_MAX_SIDE = 1600
/** 与 Android `encodeBitmap` 的 JPEG 质量一致。 */
export const AI_IMAGE_JPEG_QUALITY = 0.88

/** 等比缩放到长边不超过 maxSide；不放大、不返回 0 边。纯函数，供单测与画布编码共用。 */
export function fitImageWithin(
  width: number,
  height: number,
  maxSide: number = AI_IMAGE_MAX_SIDE
): { width: number; height: number } {
  const longSide = Math.max(width, height)
  const safeWidth = Math.max(0, width)
  const safeHeight = Math.max(0, height)
  if (longSide <= maxSide || longSide <= 0) {
    return { width: Math.max(1, Math.round(safeWidth)), height: Math.max(1, Math.round(safeHeight)) }
  }
  const scale = maxSide / longSide
  return { width: Math.max(1, Math.round(safeWidth * scale)), height: Math.max(1, Math.round(safeHeight * scale)) }
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = ''
  const chunk = 0x8000
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk))
  }
  return btoa(binary)
}

async function blobToBase64(blob: Blob): Promise<string> {
  return bytesToBase64(new Uint8Array(await blob.arrayBuffer()))
}

type CreateBitmap = (source: Blob, options?: ImageBitmapOptions) => Promise<ImageBitmap>

function createBitmapOf(): CreateBitmap | null {
  const fn = (globalThis as { createImageBitmap?: CreateBitmap }).createImageBitmap
  return typeof fn === 'function' ? fn : null
}

async function decodeBitmap(blob: Blob, createBitmap: CreateBitmap): Promise<ImageBitmap | null> {
  try {
    return await createBitmap(blob, { imageOrientation: 'from-image' })
  } catch {
    try {
      return await createBitmap(blob)
    } catch {
      return null
    }
  }
}

async function drawToJpeg(bitmap: ImageBitmap, width: number, height: number, quality: number): Promise<Blob | null> {
  if (typeof OffscreenCanvas !== 'undefined') {
    const canvas = new OffscreenCanvas(width, height)
    const ctx = canvas.getContext('2d')
    if (ctx === null) return null
    ctx.drawImage(bitmap, 0, 0, width, height)
    const out = await canvas.convertToBlob({ type: 'image/jpeg', quality })
    return out.size > 0 ? out : null
  }
  if (typeof document !== 'undefined') {
    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    const ctx = canvas.getContext('2d')
    if (ctx === null) return null
    ctx.drawImage(bitmap, 0, 0, width, height)
    const out = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', quality))
    return out !== null && out.size > 0 ? out : null
  }
  return null
}

/**
 * 把图片 Blob 缩到长边 1600 并转成 JPEG 0.88。
 * 解码或画布不可用（如 Node 单测）时返回 null，由调用方决定回退原图；不会吞掉空图判断。
 */
async function downscaleBlob(blob: Blob, maxSide: number, quality: number): Promise<Blob | null> {
  const createBitmap = createBitmapOf()
  if (createBitmap === null) return null
  const bitmap = await decodeBitmap(blob, createBitmap)
  if (bitmap === null) return null
  try {
    const size = fitImageWithin(bitmap.width, bitmap.height, maxSide)
    return await drawToJpeg(bitmap, size.width, size.height, quality)
  } catch {
    return null
  } finally {
    if (typeof bitmap.close === 'function') bitmap.close()
  }
}

/**
 * 生成发往模型的图片载荷：优先缩放后的 JPEG，浏览器无法编码时退回原图字节；空图返回 null。
 * 返回的 mimeType 始终对应实际发送的字节，避免把 PNG 字节标成 JPEG。
 */
export async function encodeImageForAi(
  blob: Blob,
  maxSide: number = AI_IMAGE_MAX_SIDE,
  quality: number = AI_IMAGE_JPEG_QUALITY
): Promise<AiImageInput | null> {
  const encoded = await downscaleBlob(blob, maxSide, quality)
  const source = encoded ?? blob
  const base64 = await blobToBase64(source)
  if (base64 === '') return null
  return { base64, mimeType: source.type || 'image/jpeg' }
}

/** 供 `resolveImage(path)` 使用：读历史/餐食/咨询图片并编码成 data URL；空图返回 null。 */
export async function encodeImageToDataUrlForAi(
  blob: Blob,
  maxSide: number = AI_IMAGE_MAX_SIDE,
  quality: number = AI_IMAGE_JPEG_QUALITY
): Promise<string | null> {
  const encoded = await encodeImageForAi(blob, maxSide, quality)
  if (encoded === null) return null
  return `data:${encoded.mimeType};base64,${encoded.base64}`
}

/** 咨询附图由 FileReader 得到 data URL 后再缩放；输入非法或空图返回 null。 */
export async function encodeDataUrlForAi(
  dataUrl: string,
  maxSide: number = AI_IMAGE_MAX_SIDE,
  quality: number = AI_IMAGE_JPEG_QUALITY
): Promise<string | null> {
  const blob = dataUrlToBlob(dataUrl)
  if (blob === null) return null
  return encodeImageToDataUrlForAi(blob, maxSide, quality)
}

/* [INPUT]: 无外部依赖；浏览器 FileReader / fetch 仅在选取文件时使用 */
/* [OUTPUT]: 导出 MAX_LABEL_IMAGES、MAX_MEAL_IMAGES、selectImages、formatSelectionNotice、takeSelectedFiles、readBlobAsDataUrl、readUrlAsDataUrl、sampleAssetUrl */
/* [POS]: features/scan 的图片输入工具，对应 Android 相机/相册取图后的数量上限与 data URL 归一化 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../CLAUDE.md */

/** 与 Android ScanScreen 的单次多图上限一致。 */
export const MAX_LABEL_IMAGES = 6
/** 与 Android MealScanScreen.MAX_MEAL_SHOTS 一致。 */
export const MAX_MEAL_IMAGES = 4

export interface ImageCandidate {
  name?: string
  type: string
}

export interface ImageSelection<T extends ImageCandidate> {
  accepted: T[]
  ignoredType: number
  overLimit: number
}

const IMAGE_EXT_RE = /\.(jpe?g|png|webp|gif|heic|heif|avif|bmp)$/i

function isImageCandidate(candidate: ImageCandidate): boolean {
  if (candidate.type.startsWith('image/')) return true
  // 部分移动端文件管理器 / 相机返回的 File.type 为空字符串，按扩展名兜底。
  if (candidate.type === '' && typeof candidate.name === 'string') {
    return IMAGE_EXT_RE.test(candidate.name.trim())
  }
  return false
}

/**
 * 在已有照片数量之上筛选新选的文件：只收图片，超出上限的忽略并计数。
 * 纯函数，便于测试；真正的 data URL 读取在 readBlobAsDataUrl 中。
 */
export function selectImages<T extends ImageCandidate>(
  candidates: readonly T[],
  existingCount: number,
  max: number,
): ImageSelection<T> {
  const accepted: T[] = []
  let remaining = Math.max(0, max - Math.max(0, existingCount))
  let ignoredType = 0
  let overLimit = 0
  for (const candidate of candidates) {
    if (!isImageCandidate(candidate)) {
      ignoredType += 1
      continue
    }
    if (remaining <= 0) {
      overLimit += 1
      continue
    }
    accepted.push(candidate)
    remaining -= 1
  }
  return { accepted, ignoredType, overLimit }
}

/** 选出图片后的统一提示文案；没有需要告知的情况返回 null。 */
export function formatSelectionNotice(
  selection: Pick<ImageSelection<ImageCandidate>, 'ignoredType' | 'overLimit'>,
  max: number,
): string | null {
  if (selection.overLimit > 0) {
    return `一次最多识别 ${max} 张，已忽略多余的 ${selection.overLimit} 张照片`
  }
  if (selection.ignoredType > 0) {
    return `已跳过 ${selection.ignoredType} 个非图片文件`
  }
  return null
}

/**
 * 取出选中的文件后再清空 input：FileList 是实时集合，直接清空 value 会把已选文件一起丢光；
 * 先拷贝成 File[] 才能保留选图，并让同一张图片可以再次被选中。
 */
export function takeSelectedFiles(input: Pick<HTMLInputElement, 'files' | 'value'>): File[] {
  const picked = input.files == null ? [] : Array.from(input.files)
  input.value = ''
  return picked
}

const DRAFT_MAX_EDGE = 1600
const DRAFT_JPEG_QUALITY = 0.86

async function compressImageBlob(blob: Blob): Promise<Blob> {
  if (blob.size <= 0) return blob
  const createBitmap = (
    globalThis as {
      createImageBitmap?: (b: Blob, opts?: { imageOrientation?: 'from-image' | 'none' }) => Promise<ImageBitmap>
    }
  ).createImageBitmap
  if (typeof createBitmap !== 'function') return blob
  let bitmap: ImageBitmap | null = null
  try {
    bitmap = await createBitmap(blob, { imageOrientation: 'from-image' })
    const longEdge = Math.max(bitmap.width, bitmap.height)
    if (longEdge <= 0) return blob
    const scale = longEdge > DRAFT_MAX_EDGE ? DRAFT_MAX_EDGE / longEdge : 1
    const w = Math.max(1, Math.round(bitmap.width * scale))
    const h = Math.max(1, Math.round(bitmap.height * scale))
    if (typeof OffscreenCanvas !== 'undefined') {
      const canvas = new OffscreenCanvas(w, h)
      const ctx = canvas.getContext('2d')
      if (!ctx) return blob
      // JPEG 无 Alpha 通道，先铺白底避免透明 PNG 截图变纯黑。
      ctx.fillStyle = '#ffffff'
      ctx.fillRect(0, 0, w, h)
      ctx.drawImage(bitmap, 0, 0, w, h)
      const out = await canvas.convertToBlob({ type: 'image/jpeg', quality: DRAFT_JPEG_QUALITY })
      return out.size > 0 && (out.size < blob.size || scale < 1) ? out : blob
    }
    if (typeof document !== 'undefined') {
      const canvas = document.createElement('canvas')
      canvas.width = w
      canvas.height = h
      const ctx = canvas.getContext('2d')
      if (!ctx) return blob
      ctx.fillStyle = '#ffffff'
      ctx.fillRect(0, 0, w, h)
      ctx.drawImage(bitmap, 0, 0, w, h)
      const out = await new Promise<Blob | null>((resolve) =>
        canvas.toBlob((b) => resolve(b), 'image/jpeg', DRAFT_JPEG_QUALITY),
      )
      return out && out.size > 0 && (out.size < blob.size || scale < 1) ? out : blob
    }
    return blob
  } catch {
    return blob
  } finally {
    if (bitmap && typeof bitmap.close === 'function') bitmap.close()
  }
}

/** 文件先压缩归一化为 JPEG（修正 EXIF、限制长边）再转 data URL，降低移动端内存与存储占用。 */
export async function readBlobAsDataUrl(blob: Blob): Promise<string> {
  const normalized = await compressImageBlob(blob)
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onerror = () => reject(new Error('无法读取该图片'))
    reader.onload = () => {
      if (typeof reader.result === 'string' && reader.result.startsWith('data:image/')) {
        resolve(reader.result)
      } else {
        reject(new Error('无法读取该图片'))
      }
    }
    reader.readAsDataURL(normalized)
  })
}

/** 读取 public 下的示例图并转成 data URL；HTTP 失败时抛出带状态码的错误。 */
export async function readUrlAsDataUrl(url: string): Promise<string> {
  const response = await fetch(url)
  if (!response.ok) throw new Error(`无法读取示例图片（HTTP ${response.status}）`)
  return readBlobAsDataUrl(await response.blob())
}

/** public/samples 下静态资源的 URL，跟随 Vite 的 base 配置。 */
export function sampleAssetUrl(asset: string): string {
  const base = import.meta.env.BASE_URL.endsWith('/') ? import.meta.env.BASE_URL : `${import.meta.env.BASE_URL}/`
  return `${base}samples/${asset}`
}

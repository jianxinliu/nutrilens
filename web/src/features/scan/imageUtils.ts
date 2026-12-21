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
    if (!candidate.type.startsWith('image/')) {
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

/** 文件转 data URL，供 AppModel 以统一格式接收图片。 */
export function readBlobAsDataUrl(blob: Blob): Promise<string> {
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
    reader.readAsDataURL(blob)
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

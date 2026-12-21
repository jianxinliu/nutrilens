import type { IDBPDatabase } from 'idb'
import type { NutriLensDB } from './DatabaseSchema'
import { ImagePaths } from './ImagePaths'

/**
 * 识别/餐食/咨询用图的本地存储（Android `ScanImageStore` 的 Web 对应实现）。
 *
 * Android 把 JPEG 写到 filesDir/scans、filesDir/meals 与 cacheDir；Web 端无法持有
 * 文件系统路径，于是把同样命名的稳定「路径标识」作为 `images` store 的 key，
 * 值保存原始图片 Blob。路径标识仍可被 `ImagePaths` 解析/拼接，业务代码继续把
 * 多图路径用换行拼在一个字符串里。
 */
export const IMAGE_DIR = {
  scans: 'scans',
  meals: 'meals',
  cache: 'cache'
} as const

export const IMAGE_NAME_PREFIX = {
  scans: 'scan_',
  meals: 'meal_',
  cache: 'ingredient_'
} as const

export type ImageInput = Blob | Uint8Array | ArrayBuffer | string

export interface ScanImageStoreOptions {
  /** 便于测试控制时间戳；默认 Date.now。 */
  now?: () => number
}

export function imagePathFor(dir: keyof typeof IMAGE_DIR, at: number, ext = 'jpg'): string {
  return `${IMAGE_DIR[dir]}/${IMAGE_NAME_PREFIX[dir]}${at}.${ext}`
}

export function basenameOfPath(path: string): string {
  const slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'))
  return slash >= 0 ? path.slice(slash + 1) : path
}

/** 解析 data URL；不是 data URL 或 base64 解码失败时返回 null。 */
export function dataUrlToBlob(dataUrl: string): Blob | null {
  const match = /^data:([^;,]*)(;base64)?,(.*)$/s.exec(dataUrl)
  if (!match) return null
  const mime = match[1] || 'application/octet-stream'
  const isBase64 = Boolean(match[2])
  try {
    let bytes: Uint8Array<ArrayBuffer>
    if (isBase64) {
      const binary = atob(match[3])
      bytes = new Uint8Array(binary.length)
      for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
    } else {
      const decoded = decodeURIComponent(match[3])
      const encoded = new TextEncoder().encode(decoded)
      bytes = new Uint8Array(encoded.length)
      bytes.set(encoded)
    }
    return new Blob([bytes], { type: mime })
  } catch {
    return null
  }
}

async function toBlob(input: ImageInput): Promise<Blob | null> {
  if (typeof input === 'string') return dataUrlToBlob(input)
  if (input instanceof Uint8Array) return new Blob([input as BlobPart], { type: 'image/jpeg' })
  if (input instanceof ArrayBuffer) return new Blob([input], { type: 'image/jpeg' })
  if (typeof Blob !== 'undefined' && input instanceof Blob) return input
  return null
}

function bytesToBase64(bytes: Uint8Array): string {
  let binary = ''
  const chunk = 0x8000
  for (let i = 0; i < bytes.length; i += chunk) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunk))
  }
  return btoa(binary)
}

const MAX_DISPLAY_URLS = 80

export class ScanImageStore {
  private readonly displayUrls = new Map<string, string>()
  private readonly pendingDisplayUrls = new Map<string, Promise<string | null>>()
  private readonly now: () => number
  private lastIssuedAt = 0

  /** 通常由 `AppDatabase.open()` 创建并通过 `db.images` 暴露。 */
  constructor(
    private readonly idb: IDBPDatabase<NutriLensDB>,
    options: ScanImageStoreOptions = {}
  ) {
    this.now = options.now ?? Date.now
  }

  /** 保存一张历史扫描原图；失败（如配额不足）返回 null，与 Android 一致。 */
  async saveForHistory(bitmap: ImageInput): Promise<string | null> {
    return this.writeAt(await this.uniquePath('scans'), bitmap)
  }

  /** 保存一张餐食原图；与扫描历史分开目录，避免共享文件。 */
  async saveForMeal(bitmap: ImageInput): Promise<string | null> {
    return this.writeAt(await this.uniquePath('meals'), bitmap)
  }

  /**
   * 保存最近一次配料表识别图：每次用新文件名并清掉旧 cache/ingredient_*，
   * 避免界面仍按旧路径缓存图片。
   */
  async saveLatestIngredient(bitmap: ImageInput): Promise<string | null> {
    const old = await this.listIngredientImages()
    for (const path of old) await this.removeBlob(path)
    return this.saveForHistoryLikeCache(bitmap)
  }

  private async saveForHistoryLikeCache(bitmap: ImageInput): Promise<string | null> {
    const path = await this.uniquePath('cache')
    return this.writeAt(path, bitmap)
  }

  private async writeAt(path: string, bitmap: ImageInput): Promise<string | null> {
    try {
      const blob = await toBlob(bitmap)
      if (blob === null) return null
      await this.idb.put('images', blob, path)
      this.revokeDisplayUrl(path)
      return path
    } catch {
      return null
    }
  }

  /** 删除一个路径标识或换行拼接的多图路径；不存在的路径静默忽略（同 Android runCatching）。 */
  async delete(path: string | null | undefined): Promise<void> {
    for (const p of ImagePaths.parse(path)) await this.removeBlob(p)
  }

  /** 批量删除一组路径标识。 */
  async deleteAll(paths: Iterable<string>): Promise<void> {
    for (const p of paths) await this.removeBlob(p)
  }

  /**
   * 复制到餐食目录，避免餐食记录和扫描历史共用同一份图。
   * 任一路径读取失败时清理已复制项并返回 null；空路径返回 null。
   */
  async copyToMeal(path: string | null | undefined): Promise<string | null> {
    const sources = ImagePaths.parse(path)
    if (sources.length === 0) return null
    const copied: string[] = []
    try {
      for (const source of sources) {
        const blob = await this.idb.get('images', source)
        if (!blob) {
          await this.deleteAll(copied)
          return null
        }
        const dest = await this.uniqueMealPath()
        await this.idb.put('images', blob, dest)
        copied.push(dest)
      }
    } catch {
      await this.deleteAll(copied)
      return null
    }
    return ImagePaths.join(copied)
  }

  /** 依次保存一组图片，失败项跳过（Android `mapNotNull`）。 */
  async saveAllForHistory(bitmaps: Iterable<ImageInput>): Promise<string[]> {
    const out: string[] = []
    for (const bitmap of bitmaps) {
      const path = await this.saveForHistory(bitmap)
      if (path) out.push(path)
    }
    return out
  }

  async saveAllForMeal(bitmaps: Iterable<ImageInput>): Promise<string[]> {
    const out: string[] = []
    for (const bitmap of bitmaps) {
      const path = await this.saveForMeal(bitmap)
      if (path) out.push(path)
    }
    return out
  }

  async clearHistoryImages(): Promise<void> {
    const paths = await this.listHistoryImages()
    await this.deleteAll(paths)
  }

  async getBlob(path: string): Promise<Blob | null> {
    try {
      return (await this.idb.get('images', path)) ?? null
    } catch {
      return null
    }
  }

  async exists(path: string): Promise<boolean> {
    return (await this.getBlob(path)) !== null
  }

  /** 读成 data URL（缩略图落 DOM 或导出预览用）；不存在/失败返回 null。 */
  async getDataUrl(path: string): Promise<string | null> {
    const blob = await this.getBlob(path)
    if (!blob) return null
    try {
      const bytes = new Uint8Array(await blob.arrayBuffer())
      const mime = blob.type || 'application/octet-stream'
      return `data:${mime};base64,${bytesToBase64(bytes)}`
    } catch {
      return null
    }
  }

  /**
   * 返回可直接用于 `<img src>` 的显示 URL，按路径缓存 object URL（带并发去重与 LRU 上限）。
   * 没有 URL.createObjectURL 的非浏览器环境退化为 data URL。
   */
  async getDisplayUrl(path: string): Promise<string | null> {
    const cached = this.displayUrls.get(path)
    if (cached) {
      // 刷新 LRU 顺序
      this.displayUrls.delete(path)
      this.displayUrls.set(path, cached)
      return cached
    }
    const inflight = this.pendingDisplayUrls.get(path)
    if (inflight) return inflight
    const task = (async (): Promise<string | null> => {
      const blob = await this.getBlob(path)
      if (!blob) return null
      let url: string | null = null
      if (typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function') {
        url = URL.createObjectURL(blob)
      } else {
        url = await this.getDataUrl(path)
      }
      if (url) {
        this.displayUrls.set(path, url)
        this.evictOldDisplayUrls()
      }
      return url
    })().finally(() => {
      this.pendingDisplayUrls.delete(path)
    })
    this.pendingDisplayUrls.set(path, task)
    return task
  }

  private evictOldDisplayUrls(): void {
    while (this.displayUrls.size > MAX_DISPLAY_URLS) {
      const oldestKey = this.displayUrls.keys().next().value
      if (oldestKey === undefined) break
      this.revokeDisplayUrl(oldestKey)
    }
  }

  revokeDisplayUrl(path: string): void {
    const url = this.displayUrls.get(path)
    if (!url) return
    this.displayUrls.delete(path)
    if (typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
      URL.revokeObjectURL(url)
    }
  }

  revokeAllDisplayUrls(): void {
    for (const url of this.displayUrls.values()) {
      if (typeof URL !== 'undefined' && typeof URL.revokeObjectURL === 'function') {
        URL.revokeObjectURL(url)
      }
    }
    this.displayUrls.clear()
  }

  /** 所有图片路径标识（备份遍历/调试用）。 */
  async listAllPaths(): Promise<string[]> {
    const keys = (await this.idb.getAllKeys('images')) as string[]
    return [...keys].sort()
  }

  async listHistoryImages(): Promise<string[]> {
    const keys = await this.listAllPaths()
    return keys.filter((k) => k.startsWith(`${IMAGE_DIR.scans}/`))
  }

  async listMealImages(): Promise<string[]> {
    const keys = await this.listAllPaths()
    return keys.filter((k) => k.startsWith(`${IMAGE_DIR.meals}/`))
  }

  async listIngredientImages(): Promise<string[]> {
    const keys = await this.listAllPaths()
    return keys.filter((k) => k.startsWith(`${IMAGE_DIR.cache}/ingredient_`))
  }

  /** 最近一张配料表缓存图（文件名带毫秒时间戳）。 */
  async latestIngredientPath(): Promise<string | null> {
    const keys = await this.listIngredientImages()
    if (keys.length === 0) return null
    keys.sort()
    return keys[keys.length - 1]
  }

  /** 清空全部图片（测试/彻底重置用；业务删除走 delete / clearHistoryImages）。 */
  async clearAllImages(): Promise<void> {
    const paths = await this.listAllPaths()
    await this.deleteAll(paths)
    this.revokeAllDisplayUrls()
  }

  private async removeBlob(path: string): Promise<void> {
    try {
      await this.idb.delete('images', path)
    } catch {
      // 删除不存在的 key 是 no-op；IndexedDB 失败也不阻塞业务删除，和 Android 的 runCatching 对齐。
    }
    this.revokeDisplayUrl(path)
  }

  /**
   * 备份导入：把归档里名为 `originalName` 的图片写入 `scans/` 或 `meals/`，
   * 返回 `restored_<ts>_<basename>` 路径标识（等价 Android `restored_<ms>_<name>`）。
   * 同一毫秒内多张时推进时间戳，保证每个路径独立。写入失败向上抛。
   */
  async saveRestoredImage(originalName: string, subdirectory: 'scans' | 'meals', blob: Blob): Promise<string> {
    const base = basenameOfPath(originalName) || 'image'
    let at = Math.max(this.now(), this.lastIssuedAt + 1)
    let path = `${subdirectory}/restored_${at}_${base}`
    while (await this.exists(path)) {
      at += 1
      path = `${subdirectory}/restored_${at}_${base}`
    }
    this.lastIssuedAt = at
    await this.idb.put('images', blob, path)
    return path
  }

  private async uniqueMealPath(): Promise<string> {
    return this.uniquePath('meals')
  }

  private async uniquePath(dir: 'scans' | 'meals' | 'cache'): Promise<string> {
    // Date.now 只有毫秒；同一毫秒内保存/复制多张时逐步推进，保证每张一份文件。
    let at = Math.max(this.now(), this.lastIssuedAt + 1)
    let path = imagePathFor(dir, at)
    while (await this.exists(path)) {
      at += 1
      path = imagePathFor(dir, at)
    }
    this.lastIssuedAt = at
    return path
  }
}

export { ScanImageStore as ImageStore }

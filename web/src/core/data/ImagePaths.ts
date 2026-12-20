/**
 * 把多张本地图片路径塞进现有的单个 TEXT 字段（history/meal.imagePath），
 * 避免再做一次表迁移。旧数据仍是单行绝对路径，也能读。
 *
 * Web 端的「路径」是 images store 的 key（如 `scans/scan_1720000000000.jpg`），
 * 分隔符与 Android 一致：换行。
 */
export const IMAGE_PATH_SEPARATOR = '\n'

export const ImagePaths = {
  /** 拆成有序路径列表；空白、空行忽略。null/blank → 空列表。 */
  parse(stored: string | null | undefined): string[] {
    if (!stored) return []
    return stored
      .split(/\r?\n/)
      .map((s) => s.trim())
      .filter((s) => s.length > 0)
  },

  /** 多路径用换行拼接；空列表 → null（与旧「无图」语义一致）。 */
  join(paths: Iterable<string>): string | null {
    const cleaned = [...paths].map((s) => s.trim()).filter((s) => s.length > 0)
    return cleaned.length > 0 ? cleaned.join(IMAGE_PATH_SEPARATOR) : null
  },

  /** 列表第一张，兼容只认单图的调用方。 */
  primary(stored: string | null | undefined): string | null {
    const list = ImagePaths.parse(stored)
    return list.length > 0 ? list[0] : null
  }
}

/**
 * 最小 ZIP 读写（不引入第三方依赖）。
 *
 * - 写：只用 STORE（不压缩）。备份内容主要是 JPEG（已压缩）和小 JSON，不压缩也不吃亏；
 *   结构为标准 PKZIP 2.0，Android 端 `ZipInputStream` 可直接读。
 * - 读：支持 STORE 与 DEFLATE。DEFLATE 用浏览器/Node 18+ 自带的
 *   `DecompressionStream('deflate-raw')`（Chrome 103+ / Safari 16.4+ / Firefox 113+ / Node 24）。
 *   不依赖 `node:zlib`，同一份代码可直接跑在浏览器与 Vitest。
 * - 不支持：加密 ZIP、ZIP64、多卷、ZIP 注释之外的数据描述符（读取时以中央目录的
 *   大小为准确认，能兼容流式写出的 ZIP）。备份条数上限 10001，远低于 ZIP64 门槛。
 * - 整包在内存中处理（Android 为流式）；受备份体积上限约束（解压总量 ≤ 4 GB）。
 */

export interface ZipInputEntry {
  name: string
  data: Uint8Array
}

export interface ZipEntry {
  name: string
  data: Uint8Array
}

const LOCAL_SIG = 0x04034b50
const CENTRAL_SIG = 0x02014b50
const EOCD_SIG = 0x06054b50
const UTF8_FLAG = 0x0800

const encoder = new TextEncoder()
const decoder = new TextDecoder('utf-8')

// ---- CRC-32 (IEEE 802.3, 与标准 ZIP 一致) ----

const CRC_TABLE = (() => {
  const table = new Uint32Array(256)
  for (let i = 0; i < 256; i++) {
    let c = i
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1
    table[i] = c >>> 0
  }
  return table
})()

export function crc32(data: Uint8Array): number {
  let c = 0xffffffff
  for (let i = 0; i < data.length; i++) c = CRC_TABLE[(c ^ data[i]) & 0xff] ^ (c >>> 8)
  return (c ^ 0xffffffff) >>> 0
}

function dosDateTime(date: Date): { time: number; day: number } {
  const year = Math.max(1980, date.getFullYear())
  return {
    time: (date.getHours() << 11) | (date.getMinutes() << 5) | Math.floor(date.getSeconds() / 2),
    day: ((year - 1980) << 9) | ((date.getMonth() + 1) << 5) | date.getDate()
  }
}

/** 写一个 STORE 模式的 ZIP；返回完整字节。同名条目后写覆盖（调用方保证唯一）。 */
export function writeZip(entries: readonly ZipInputEntry[], date: Date = new Date()): Uint8Array {
  if (entries.length > 0xffff) throw new Error('ZIP 条目过多（超过 65535），不支持')
  const { time, day } = dosDateTime(date)
  const prepared = entries.map((e) => {
    if (e.name.length === 0) throw new Error('ZIP 条目名不能为空')
    const name = encoder.encode(e.name)
    if (name.length > 0xffff) throw new Error(`ZIP 条目名过长：${e.name}`)
    if (e.data.length > 0xffffffff) throw new Error(`ZIP 条目过大：${e.name}`)
    return { name, data: e.data, crc: crc32(e.data) }
  })

  let localSize = 0
  let centralSize = 0
  for (const p of prepared) {
    localSize += 30 + p.name.length + p.data.length
    centralSize += 46 + p.name.length
  }
  const out = new Uint8Array(localSize + centralSize + 22)
  const view = new DataView(out.buffer)
  let off = 0

  const offsets: number[] = []
  for (const p of prepared) {
    offsets.push(off)
    view.setUint32(off, LOCAL_SIG, true)
    view.setUint16(off + 4, 20, true) // version needed
    view.setUint16(off + 6, UTF8_FLAG, true)
    view.setUint16(off + 8, 0, true) // method: store
    view.setUint16(off + 10, time, true)
    view.setUint16(off + 12, day, true)
    view.setUint32(off + 14, p.crc, true)
    view.setUint32(off + 18, p.data.length, true) // compressed
    view.setUint32(off + 22, p.data.length, true) // uncompressed
    view.setUint16(off + 26, p.name.length, true)
    view.setUint16(off + 28, 0, true) // extra len
    out.set(p.name, off + 30)
    out.set(p.data, off + 30 + p.name.length)
    off += 30 + p.name.length + p.data.length
  }

  const centralStart = off
  for (let i = 0; i < prepared.length; i++) {
    const p = prepared[i]
    view.setUint32(off, CENTRAL_SIG, true)
    view.setUint16(off + 4, 20, true) // version made by
    view.setUint16(off + 6, 20, true) // version needed
    view.setUint16(off + 8, UTF8_FLAG, true)
    view.setUint16(off + 10, 0, true)
    view.setUint16(off + 12, time, true)
    view.setUint16(off + 14, day, true)
    view.setUint32(off + 16, p.crc, true)
    view.setUint32(off + 20, p.data.length, true)
    view.setUint32(off + 24, p.data.length, true)
    view.setUint16(off + 28, p.name.length, true)
    // extra len, comment len, disk start, internal attrs, external attrs = 0
    view.setUint32(off + 42, offsets[i], true)
    out.set(p.name, off + 46)
    off += 46 + p.name.length
  }

  view.setUint32(off, EOCD_SIG, true)
  view.setUint16(off + 4, 0, true) // disk
  view.setUint16(off + 6, 0, true) // cd start disk
  view.setUint16(off + 8, prepared.length, true)
  view.setUint16(off + 10, prepared.length, true)
  view.setUint32(off + 12, off - centralStart, true)
  view.setUint32(off + 16, centralStart, true)
  view.setUint16(off + 20, 0, true) // comment len
  return out
}

/** 写一个 STORE 模式的 ZIP 并分片拼成 Blob，避免为大图备份分配整块连续内存。 */
export function writeZipBlob(entries: readonly ZipInputEntry[], date: Date = new Date()): Blob {
  if (entries.length > 0xffff) throw new Error('ZIP 条目过多（超过 65535），不支持')
  const { time, day } = dosDateTime(date)
  const prepared = entries.map((e) => {
    if (e.name.length === 0) throw new Error('ZIP 条目名不能为空')
    const name = encoder.encode(e.name)
    if (name.length > 0xffff) throw new Error(`ZIP 条目名过长：${e.name}`)
    if (e.data.length > 0xffffffff) throw new Error(`ZIP 条目过大：${e.name}`)
    return { name, data: e.data, crc: crc32(e.data) }
  })

  const parts: BlobPart[] = []
  const offsets: number[] = []
  let off = 0
  let centralSize = 0

  for (const p of prepared) {
    offsets.push(off)
    const header = new Uint8Array(30 + p.name.length)
    const view = new DataView(header.buffer)
    view.setUint32(0, LOCAL_SIG, true)
    view.setUint16(4, 20, true)
    view.setUint16(6, UTF8_FLAG, true)
    view.setUint16(8, 0, true)
    view.setUint16(10, time, true)
    view.setUint16(12, day, true)
    view.setUint32(14, p.crc, true)
    view.setUint32(18, p.data.length, true)
    view.setUint32(22, p.data.length, true)
    view.setUint16(26, p.name.length, true)
    view.setUint16(28, 0, true)
    header.set(p.name, 30)
    parts.push(header as BlobPart, p.data as BlobPart)
    off += header.length + p.data.length
    if (off > 0xffffffff) throw new Error('ZIP 总大小超过 4 GB，不支持')
    centralSize += 46 + p.name.length
  }

  const centralStart = off
  const tail = new Uint8Array(centralSize + 22)
  const tailView = new DataView(tail.buffer)
  let tailOff = 0
  for (let i = 0; i < prepared.length; i++) {
    const p = prepared[i]
    tailView.setUint32(tailOff, CENTRAL_SIG, true)
    tailView.setUint16(tailOff + 4, 20, true)
    tailView.setUint16(tailOff + 6, 20, true)
    tailView.setUint16(tailOff + 8, UTF8_FLAG, true)
    tailView.setUint16(tailOff + 10, 0, true)
    tailView.setUint16(tailOff + 12, time, true)
    tailView.setUint16(tailOff + 14, day, true)
    tailView.setUint32(tailOff + 16, p.crc, true)
    tailView.setUint32(tailOff + 20, p.data.length, true)
    tailView.setUint32(tailOff + 24, p.data.length, true)
    tailView.setUint16(tailOff + 28, p.name.length, true)
    tailView.setUint32(tailOff + 42, offsets[i], true)
    tail.set(p.name, tailOff + 46)
    tailOff += 46 + p.name.length
  }
  tailView.setUint32(tailOff, EOCD_SIG, true)
  tailView.setUint16(tailOff + 4, 0, true)
  tailView.setUint16(tailOff + 6, 0, true)
  tailView.setUint16(tailOff + 8, prepared.length, true)
  tailView.setUint16(tailOff + 10, prepared.length, true)
  tailView.setUint32(tailOff + 12, centralSize, true)
  tailView.setUint32(tailOff + 16, centralStart, true)
  tailView.setUint16(tailOff + 20, 0, true)
  parts.push(tail as BlobPart)
  return new Blob(parts, { type: 'application/zip' })
}

export interface ZipReadLimits {
  maxEntries?: number
  maxEntryBytes?: (name: string) => number
  maxExpandedBytes?: number
}

async function inflateRaw(data: Uint8Array, maxBytes?: number): Promise<Uint8Array> {
  if (typeof DecompressionStream === 'undefined') {
    throw new Error('当前浏览器版本不支持解压该压缩格式（需 Safari 16.4+ 或现代浏览器）')
  }
  const stream = new Blob([data as BlobPart]).stream().pipeThrough(new DecompressionStream('deflate-raw') as never)
  const reader = (stream as ReadableStream<Uint8Array>).getReader()
  const chunks: Uint8Array[] = []
  let total = 0
  try {
    for (;;) {
      const { done, value } = await reader.read()
      if (done) break
      if (!value) continue
      total += value.byteLength
      if (maxBytes !== undefined && total > maxBytes) {
        await reader.cancel().catch(() => undefined)
        throw new Error('备份解压后超过安全限制')
      }
      chunks.push(value)
    }
  } finally {
    reader.releaseLock()
  }
  const out = new Uint8Array(total)
  let offset = 0
  for (const c of chunks) {
    out.set(c, offset)
    offset += c.byteLength
  }
  return out
}

/** 解出 ZIP 的全部文件条目（不含目录）。目录条目以 `/` 结尾，直接跳过。 */
export async function readZip(bytes: Uint8Array, limits?: ZipReadLimits): Promise<ZipEntry[]> {
  const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength)
  // 从尾部向前找 EOCD（最多 22 + 65535 注释字节）。
  const minStart = Math.max(0, bytes.length - 22 - 0xffff)
  let eocd = -1
  for (let i = bytes.length - 22; i >= minStart; i--) {
    if (view.getUint32(i, true) === EOCD_SIG && i + 22 + view.getUint16(i + 20, true) === bytes.length) {
      eocd = i
      break
    }
  }
  if (eocd < 0) throw new Error('不是有效的 ZIP 文件（找不到中央目录尾部记录）')

  const count = view.getUint16(eocd + 10, true)
  const cdSize = view.getUint32(eocd + 12, true)
  const cdOffset = view.getUint32(eocd + 16, true)
  if (count === 0xffff || cdOffset === 0xffffffff || cdSize === 0xffffffff) {
    throw new Error('不支持 ZIP64 格式的压缩包')
  }
  if (limits?.maxEntries !== undefined && count > limits.maxEntries) {
    throw new Error(`备份文件条目过多（最多 ${limits.maxEntries} 个）`)
  }
  if (cdOffset + cdSize > bytes.length) throw new Error('ZIP 中央目录越界，文件可能已损坏')

  const entries: ZipEntry[] = []
  let expandedTotal = 0
  let off = cdOffset
  for (let i = 0; i < count; i++) {
    if (off + 46 > bytes.length) throw new Error('ZIP 中央目录损坏（条目头越界）')
    if (view.getUint32(off, true) !== CENTRAL_SIG) throw new Error('ZIP 中央目录损坏（签名不匹配）')
    const flags = view.getUint16(off + 8, true)
    const method = view.getUint16(off + 10, true)
    const crc = view.getUint32(off + 16, true)
    const compressedSize = view.getUint32(off + 20, true)
    const uncompressedSize = view.getUint32(off + 24, true)
    const nameLen = view.getUint16(off + 28, true)
    const extraLen = view.getUint16(off + 30, true)
    const commentLen = view.getUint16(off + 32, true)
    const localOffset = view.getUint32(off + 42, true)
    const nameBytes = bytes.subarray(off + 46, off + 46 + nameLen)
    const name = decoder.decode(nameBytes)
    off += 46 + nameLen + extraLen + commentLen

    if ((flags & 0x1) !== 0) throw new Error(`不支持加密的 ZIP 条目：${name}`)
    if (localOffset + 30 > bytes.length) throw new Error(`ZIP 条目头越界：${name}`)
    if (view.getUint32(localOffset, true) !== LOCAL_SIG) throw new Error(`ZIP 条目头签名不匹配：${name}`)
    const localNameLen = view.getUint16(localOffset + 26, true)
    const localExtraLen = view.getUint16(localOffset + 28, true)
    const dataStart = localOffset + 30 + localNameLen + localExtraLen
    if (dataStart + compressedSize > bytes.length) throw new Error(`ZIP 条目数据越界：${name}`)

    if (name.endsWith('/')) continue

    const entryLimit = limits?.maxEntryBytes?.(name)
    if (entryLimit !== undefined && uncompressedSize > entryLimit) {
      throw new Error(`备份内容超过 ${Math.round(entryLimit / (1024 * 1024))} MB 限制`)
    }
    if (limits?.maxExpandedBytes !== undefined && expandedTotal + uncompressedSize > limits.maxExpandedBytes) {
      throw new Error('备份解压后超过限制')
    }

    const raw = bytes.subarray(dataStart, dataStart + compressedSize)
    let data: Uint8Array
    if (method === 0) {
      data = raw
    } else if (method === 8) {
      const remaining =
        limits?.maxExpandedBytes !== undefined ? limits.maxExpandedBytes - expandedTotal : undefined
      const maxAllowed =
        entryLimit !== undefined && remaining !== undefined
          ? Math.min(entryLimit, remaining)
          : entryLimit ?? remaining
      try {
        data = await inflateRaw(raw, maxAllowed)
      } catch (err) {
        throw new Error(`ZIP 条目解压失败：${name}（${err instanceof Error ? err.message : String(err)}）`)
      }
    } else {
      throw new Error(`不支持的 ZIP 压缩方式 ${method}：${name}`)
    }
    if (data.length !== uncompressedSize) {
      throw new Error(`ZIP 条目大小不符：${name}（期望 ${uncompressedSize}，实际 ${data.length}）`)
    }
    if (crc32(data) !== crc) throw new Error(`ZIP 条目 CRC 校验失败：${name}`)
    expandedTotal += data.length
    entries.push({ name, data })
  }
  return entries
}

/** 把 Uint8Array 包成 Blob（导出用；mime 固定 zip）。 */
export function zipBlob(bytes: Uint8Array): Blob {
  return new Blob([bytes as BlobPart], { type: 'application/zip' })
}

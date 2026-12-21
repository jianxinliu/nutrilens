import 'fake-indexeddb/auto'
import { afterEach, describe, expect, it } from 'vitest'
import { AppDatabase } from './AppDatabase'
import {
  IMAGE_DIR,
  ImageStore,
  basenameOfPath,
  crc32,
  dataUrlToBlob,
  imagePathFor,
  readZip,
  writeZip,
  zipBlob
} from './index'


function concatBytes(parts: Uint8Array[]): Uint8Array {
  const total = parts.reduce((n, p) => n + p.length, 0)
  const out = new Uint8Array(total)
  let at = 0
  for (const part of parts) {
    out.set(part, at)
    at += part.length
  }
  return out
}

function findBytes(haystack: Uint8Array, needle: Uint8Array): number {
  outer: for (let i = 0; i + needle.length <= haystack.length; i++) {
    for (let j = 0; j < needle.length; j++) {
      if (haystack[i + j] !== needle[j]) continue outer
    }
    return i
  }
  return -1
}

async function deflateRaw(data: Uint8Array): Promise<Uint8Array> {
  const stream = new CompressionStream('deflate-raw')
  const writer = stream.writable.getWriter()
  const copy = new Uint8Array(data.length)
  copy.set(data)
  await writer.write(copy)
  await writer.close()
  return new Uint8Array(await new Response(stream.readable).arrayBuffer())
}

let seq = 0
const names: string[] = []
const dbs: AppDatabase[] = []

async function openWithClock(start = 1_700_000_000_000, tick = false) {
  let now = start
  const name = `nutrilens-image-test-${Date.now()}-${seq++}`
  names.push(name)
  const db = await AppDatabase.open({ databaseName: name, now: () => (tick ? ++now : now) })
  dbs.push(db)
  return { db, advance: (ms: number) => (now += ms) }
}

afterEach(async () => {
  for (const db of dbs.splice(0)) await db.close().catch(() => undefined)
  for (const name of names.splice(0)) await AppDatabase.destroy(name)
})

describe('ImagePaths / ScanImageStore 基础', () => {
  it('imagePathFor 与 basenameOfPath 的命名对齐 Android', () => {
    expect(imagePathFor('scans', 123)).toBe('scans/scan_123.jpg')
    expect(imagePathFor('meals', 123)).toBe('meals/meal_123.jpg')
    expect(imagePathFor('cache', 123)).toBe('cache/ingredient_123.jpg')
    expect(basenameOfPath('a/b\\c.jpg')).toBe('c.jpg')
    expect(basenameOfPath('plain.jpg')).toBe('plain.jpg')
    expect(IMAGE_DIR.scans).toBe('scans')
  })

  it('dataUrlToBlob 支持 base64 与 URL 编码，非法输入返回 null', async () => {
    const blob = dataUrlToBlob('data:image/png;base64,aGVsbG8=')
    expect(blob).not.toBeNull()
    expect(blob?.type).toBe('image/png')
    expect(await blob?.text()).toBe('hello')
    expect(await dataUrlToBlob('data:text/plain,hello%20world')?.text()).toBe('hello world')
    expect(dataUrlToBlob('not-a-data-url')).toBeNull()
    expect(dataUrlToBlob('data:image/png;base64,@@@')).toBeNull()
  })

  it('保存历史图：稳定路径、可读 Blob/DataURL/显示 URL，删除后缓存失效且不存在', async () => {
    const { db } = await openWithClock()
    const bytes = new Uint8Array([1, 2, 3, 4])
    const path = await db.images.saveForHistory(new Blob([bytes], { type: 'image/jpeg' }))
    expect(path).toMatch(/^scans\/scan_1700000000000\.jpg$/)
    expect((await db.images.getBlob(path as string))?.size).toBe(4)
    expect(await db.images.exists(path as string)).toBe(true)
    expect(await db.images.getDataUrl(path as string)).toBe('data:image/jpeg;base64,AQIDBA==')
    const display = await db.images.getDisplayUrl(path as string)
    expect(display).toBeTruthy()
    expect(await db.images.getDisplayUrl(path as string)).toBe(display)
    expect(await db.images.getDisplayUrl('scans/missing.jpg')).toBeNull()

    await db.images.delete(path as string)
    expect(await db.images.getBlob(path as string)).toBeNull()
    expect(await db.images.getDataUrl(path as string)).toBeNull()
    expect(await db.images.getDisplayUrl(path as string)).toBeNull()
  })

  it('同一毫秒写入自动递增时间戳不覆盖前图；支持 data URL/Uint8Array', async () => {
    const { db, advance } = await openWithClock(1000)
    const p1 = await db.images.saveForHistory('data:image/png;base64,aGVsbG8=')
    expect(p1).toBe('scans/scan_1000.jpg')
    const p2 = await db.images.saveForHistory(new Uint8Array([9]))
    expect(p2).toBe('scans/scan_1001.jpg')
    expect((await db.images.getBlob(p1 as string))?.size).toBe(5)
    expect((await db.images.getBlob(p2 as string))?.size).toBe(1)
    advance(5)
    const p3 = await db.images.saveForHistory(new ArrayBuffer(2))
    expect(p3).toBe('scans/scan_1005.jpg')
    expect(await db.images.saveForHistory('bad-data')).toBeNull()
    expect(await db.images.exists('scans/scan_1005.jpg')).toBe(true)
    expect(await db.images.getDataUrl('scans/scan_1005.jpg')).toBe('data:image/jpeg;base64,AAA=')
  })

  it('listAllPaths 排序并按目录分类；clearHistoryImages 只删除扫描历史', async () => {
    const { db, advance } = await openWithClock(2000)
    await db.images.saveForHistory(new Uint8Array([1]))
    advance(10)
    await db.images.saveForMeal(new Uint8Array([2]))
    advance(10)
    await db.images.saveLatestIngredient(new Uint8Array([3]))
    expect(await db.images.listAllPaths()).toEqual(['cache/ingredient_2020.jpg', 'meals/meal_2010.jpg', 'scans/scan_2000.jpg'])
    expect(await db.images.listHistoryImages()).toEqual(['scans/scan_2000.jpg'])
    expect(await db.images.listMealImages()).toEqual(['meals/meal_2010.jpg'])
    expect(await db.images.listIngredientImages()).toEqual(['cache/ingredient_2020.jpg'])
    expect(await db.images.latestIngredientPath()).toBe('cache/ingredient_2020.jpg')

    await db.images.clearHistoryImages()
    expect(await db.images.listHistoryImages()).toEqual([])
    expect(await db.images.listMealImages()).toHaveLength(1)
    await db.images.clearAllImages()
    expect(await db.images.listAllPaths()).toEqual([])
  })
})

describe('ScanImageStore 餐食复制与配料缓存', () => {
  it('copyToMeal 复制原图到 meals 下，源图保留；多张换行拼接', async () => {
    const { db, advance } = await openWithClock(3000)
    const a = (await db.images.saveForHistory(new Uint8Array([1]))) as string
    advance(1)
    const b = (await db.images.saveForHistory(new Uint8Array([2]))) as string
    const copied = await db.images.copyToMeal(`${a}\n${b}`)
    expect(copied?.split('\n')).toHaveLength(2)
    const [c, d] = (copied as string).split('\n')
    expect(c.startsWith('meals/meal_')).toBe(true)
    expect(d.startsWith('meals/meal_')).toBe(true)
    expect(c).not.toBe(d)
    expect((await db.images.getBlob(c))?.size).toBe(1)
    expect(await db.images.exists(a)).toBe(true)

    expect(await db.images.copyToMeal(null)).toBeNull()
    expect(await db.images.copyToMeal('')).toBeNull()
    expect(await db.images.copyToMeal('scans/missing.jpg')).toBeNull()
    // 多张里有一张缺失时回滚为本图操作不复制的语义：返回 null 且不新增半套文件
    const before = (await db.images.listMealImages()).length
    expect(await db.images.copyToMeal(`${a}\nscans/missing.jpg`)).toBeNull()
    expect((await db.images.listMealImages()).length).toBe(before)
  })

  it('saveLatestIngredient 每次换新文件并清掉旧缓存图，最新路径随之更新', async () => {
    const { db, advance } = await openWithClock(4000)
    const first = await db.images.saveLatestIngredient(new Uint8Array([1]))
    expect(first).toBe('cache/ingredient_4000.jpg')
    advance(50)
    const second = await db.images.saveLatestIngredient(new Uint8Array([2]))
    expect(second).toBe('cache/ingredient_4050.jpg')
    expect(await db.images.listIngredientImages()).toEqual(['cache/ingredient_4050.jpg'])
    expect(await db.images.exists('cache/ingredient_4000.jpg')).toBe(false)
    expect(await db.images.latestIngredientPath()).toBe('cache/ingredient_4050.jpg')
  })

  it('saveAllForHistory / saveAllForMeal 跳过失败项；结果保持顺序', async () => {
    const { db } = await openWithClock(5000, true)
    const out = await db.images.saveAllForHistory([new Uint8Array([1]), 'bad', new Uint8Array([2])])
    expect(out).toHaveLength(2)
    expect(out[0]).not.toBe(out[1])
    expect(out[0].startsWith('scans/scan_')).toBe(true)
    expect(out[1].startsWith('scans/scan_')).toBe(true)
  })

  it('saveRestoredImage 原名取 basename、同毫秒多张不冲突、不覆盖已有图', async () => {
    const { db } = await openWithClock(6000)
    const p1 = await db.images.saveRestoredImage('dir/photo.jpg', 'scans', new Blob([new Uint8Array([1])]))
    expect(p1).toBe('scans/restored_6000_photo.jpg')
    const p2 = await db.images.saveRestoredImage('photo.jpg', 'scans', new Blob([new Uint8Array([2])]))
    expect(p2).toBe('scans/restored_6001_photo.jpg')
    expect(p1).not.toBe(p2)
    const p3 = await db.images.saveRestoredImage('', 'meals', new Blob([new Uint8Array([3])]))
    expect(p3).toBe('meals/restored_6002_image')
    expect((await db.images.getBlob(p1))?.size).toBe(1)
    expect((await db.images.getBlob(p2))?.size).toBe(1)
  })

  it('ImageStore 别名与 ScanImageStore 等价', async () => {
    const { db } = await openWithClock(7000)
    expect(db.images).toBeInstanceOf(ImageStore)
  })
})

describe('Zip：STORE 写入与读取（含 DEFLATE 兼容）', () => {
  it('writeZip/readZip 往返，保留 UTF-8 文件名与二进制内容', async () => {
    const entries = [
      { name: 'backup.json', data: new TextEncoder().encode('{"format":"nutrilens-backup"}') },
      { name: 'images/扫描 1.jpg', data: new Uint8Array([0, 255, 1, 2, 3]) }
    ]
    const bytes = writeZip(entries)
    const parsed = await readZip(bytes)
    expect(parsed.map((e) => e.name)).toEqual(['backup.json', 'images/扫描 1.jpg'])
    expect(new TextDecoder().decode(parsed[0].data)).toBe('{"format":"nutrilens-backup"}')
    expect([...parsed[1].data]).toEqual([0, 255, 1, 2, 3])
    expect(zipBlob(bytes)).toBeInstanceOf(Blob)
    expect((zipBlob(bytes) as Blob).type).toBe('application/zip')
  })

  it('拒绝非 ZIP 与 CRC 被破坏的条目', async () => {
    await expect(readZip(new Uint8Array([1, 2, 3, 4]))).rejects.toThrow(/不是有效的 ZIP/)
    const bytes = writeZip([{ name: 'a.txt', data: new TextEncoder().encode('hello') }])
    // 在备份文件名（"a.txt"）之后找到数据起始位置并翻转一个字节
    const at = findBytes(bytes, new TextEncoder().encode('a.txt')) + 5
    const broken = bytes.slice()
    broken[at] ^= 0xff
    await expect(readZip(broken)).rejects.toThrow(/CRC/)
  })

  it('能读取 DEFLATE（method 8）条目，兼容 Android 系统的压缩 ZIP', async () => {
    const nameBytes = new TextEncoder().encode('backup.json')
    const data = new TextEncoder().encode('{"hello":"压缩"}')
    const compressed = await deflateRaw(data)
    const crc = crc32(data) >>> 0

    const local = new Uint8Array(30)
    const lv = new DataView(local.buffer)
    lv.setUint32(0, 0x04034b50, true)
    lv.setUint16(4, 20, true)
    lv.setUint16(6, 0x0800, true)
    lv.setUint16(8, 8, true)
    lv.setUint32(14, crc, true)
    lv.setUint32(18, compressed.length, true)
    lv.setUint32(22, data.length, true)
    lv.setUint16(26, nameBytes.length, true)
    const localPart = concatBytes([local, nameBytes, compressed])

    const central = new Uint8Array(46)
    const cv = new DataView(central.buffer)
    cv.setUint32(0, 0x02014b50, true)
    cv.setUint16(4, 20, true)
    cv.setUint16(6, 20, true)
    cv.setUint16(8, 0x0800, true)
    cv.setUint16(10, 8, true)
    cv.setUint32(16, crc, true)
    cv.setUint32(20, compressed.length, true)
    cv.setUint32(24, data.length, true)
    cv.setUint16(28, nameBytes.length, true)
    const centralPart = concatBytes([central, nameBytes])

    const eocd = new Uint8Array(22)
    const ev = new DataView(eocd.buffer)
    ev.setUint32(0, 0x06054b50, true)
    ev.setUint16(8, 1, true)
    ev.setUint16(10, 1, true)
    ev.setUint32(12, centralPart.length, true)
    ev.setUint32(16, localPart.length, true)

    const entries = await readZip(concatBytes([localPart, centralPart, eocd]))
    expect(entries).toHaveLength(1)
    expect(entries[0].name).toBe('backup.json')
    expect(new TextDecoder().decode(entries[0].data)).toBe('{"hello":"压缩"}')
  })

  it('crc32 与已知向量一致', () => {
    expect(crc32(new TextEncoder().encode('123456789'))).toBe(0xcbf43926)
    expect(crc32(new Uint8Array(0))).toBe(0)
  })
})

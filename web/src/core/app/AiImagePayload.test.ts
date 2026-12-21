/* [INPUT]: 被测 ./AiImagePayload；vitest 断言
 * [OUTPUT]: AI 图片发送前编码 6 个用例：尺寸拟合、浏览器不可用时的原图回退、空图/invalid data URL、data URL 往返
 * [POS]: web/src/core/app/AiImagePayload.test.ts 的纯逻辑单测；真实画布缩放由浏览器验证
 * [PROTOCOL]: 变更时更新此头部，然后检查 web/src/core/app/CLAUDE.md
 */
import { describe, expect, it } from 'vitest'
import {
  AI_IMAGE_JPEG_QUALITY,
  AI_IMAGE_MAX_SIDE,
  encodeDataUrlForAi,
  encodeImageForAi,
  encodeImageToDataUrlForAi,
  fitImageWithin
} from './AiImagePayload'

const PNG_1X1 = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/p9sAAAAASUVORK5CYII='

function blobOfBytes(bytes: number[], type: string): Blob {
  return new Blob([new Uint8Array(bytes)], { type })
}

describe('AI 图片发送前编码', () => {
  it('长边超过 1600 时等比缩到 1600，不放大', () => {
    expect(fitImageWithin(4032, 3024)).toEqual({ width: 1600, height: 1200 })
    expect(fitImageWithin(3024, 4032)).toEqual({ width: 1200, height: 1600 })
    expect(fitImageWithin(800, 600)).toEqual({ width: 800, height: 600 })
    expect(fitImageWithin(1600, 900)).toEqual({ width: 1600, height: 900 })
    expect(fitImageWithin(0, 0)).toEqual({ width: 1, height: 1 })
    expect(AI_IMAGE_MAX_SIDE).toBe(1600)
    expect(AI_IMAGE_JPEG_QUALITY).toBe(0.88)
  })

  it('无画布环境（Node）退回原图字节并保留 mime', async () => {
    const encoded = await encodeImageForAi(blobOfBytes([1, 2, 3], 'image/png'))
    expect(encoded).toEqual({ base64: 'AQID', mimeType: 'image/png' })
  })

  it('空图返回 null，不产生空载荷', async () => {
    expect(await encodeImageForAi(new Blob([], { type: 'image/jpeg' }))).toBeNull()
  })

  it('data URL 经编码后保持同样字节与图片 mime', async () => {
    const blob = blobOfBytes([255, 216, 255], 'image/jpeg')
    const dataUrl = await encodeImageToDataUrlForAi(blob)
    expect(dataUrl).toBe('data:image/jpeg;base64,/9j/')
    expect(await encodeDataUrlForAi(PNG_1X1)).toBe(PNG_1X1)
  })

  it('非法或空 data URL 返回 null', async () => {
    expect(await encodeDataUrlForAi('not-a-data-url')).toBeNull()
    expect(await encodeDataUrlForAi('data:image/png;base64,')).toBeNull()
  })

  it('mime 缺省时按 jpeg 处理，避免把未知字节标成图片类型前先兜底', async () => {
    const encoded = await encodeImageForAi(blobOfBytes([9], ''))
    expect(encoded).toEqual({ base64: 'CQ==', mimeType: 'image/jpeg' })
  })
})

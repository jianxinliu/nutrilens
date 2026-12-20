/* [INPUT]: 无外部依赖 */
/* [OUTPUT]: 导出 FineCrop、FINE_RECOGNITION_OVERLAP、planFineCrops 与 FineRecognition 对象 */
/* [POS]: core/logic 的精细识别裁剪几何，对应 Android app/vm/FineRecognition.kt 的 plan；图片裁剪由 Web 端图片适配层实现 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 「精细识别」的分块策略：沿长边把一张照片切成两块重叠区域。
 * 视觉模型会把整图缩到有限像素，小字会被压糊；把局部放大后单独发送，等价于提高有效分辨率。
 * 这里只做几何切分（不识别内容），整图仍会一起发送，由模型合并去重。
 */

/** 重叠比例，避免把表格行/文字从中间切断。 */
export const FINE_RECOGNITION_OVERLAP = 0.15

export interface FineCrop {
  left: number
  top: number
  right: number
  bottom: number
}

/** 返回归一化裁剪区域；宽图左右切，高图上下切。 */
export function planFineCrops(width: number, height: number): FineCrop[] {
  if (width <= 0 || height <= 0) return []
  const half = FINE_RECOGNITION_OVERLAP / 2
  if (width >= height) {
    return [
      { left: 0, top: 0, right: Math.min(0.5 + half, 1), bottom: 1 },
      { left: Math.max(0.5 - half, 0), top: 0, right: 1, bottom: 1 },
    ]
  }
  return [
    { left: 0, top: 0, right: 1, bottom: Math.min(0.5 + half, 1) },
    { left: 0, top: Math.max(0.5 - half, 0), right: 1, bottom: 1 },
  ]
}

export const FineRecognition = {
  OVERLAP: FINE_RECOGNITION_OVERLAP,
  plan: planFineCrops,
}

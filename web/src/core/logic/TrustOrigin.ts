/* [INPUT]: 无外部依赖 */
/* [OUTPUT]: 导出 TrustOrigin 常量与类型（label/badgeText/fromStoredSource/toStoredSource） */
/* [POS]: core/logic 的结论来源模型，对应 Android app/vm/TrustOrigin.kt；结果页、餐食卡片与历史详情据此标注来源 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/**
 * 结论的来源方式。结果页、餐食卡片与历史详情据此标注「这份结论是谁给的」，
 * 避免把文字描述、常吃组合或历史回看说成看图识别。
 *
 * 来源判断不出来时用 null 表示，界面上不给标注，也不作任何来源声明。
 */
export const TrustOrigin = {
  /** AI 看照片或相册图片得出。 */
  AI_VISION: 'AI_VISION',
  /** 用户用文字描述，由 AI 解析。 */
  AI_TEXT: 'AI_TEXT',
  /** 直接套用用户自己的常吃组合，没有经过识别。 */
  COMBO: 'COMBO',
  /** 用户自己填写，没有经过 AI。 */
  MANUAL: 'MANUAL',
  /** 从商品库按条码取到的数值，不是识别得出的。 */
  BARCODE: 'BARCODE',
  /** 从历史记录回看，原始识别方式未随记录保存。 */
  HISTORY: 'HISTORY',
} as const

export type TrustOrigin = (typeof TrustOrigin)[keyof typeof TrustOrigin]

const LABELS: Record<TrustOrigin, string> = {
  [TrustOrigin.AI_VISION]: '由 AI 看图识别',
  [TrustOrigin.AI_TEXT]: '由 AI 文字识别',
  [TrustOrigin.COMBO]: '来自常吃组合',
  [TrustOrigin.MANUAL]: '手动记录',
  [TrustOrigin.BARCODE]: '来自条码库',
  [TrustOrigin.HISTORY]: '来自历史记录',
}

/** 全部来源，顺序与 Kotlin 枚举一致。 */
export const TRUST_ORIGINS: TrustOrigin[] = [
  TrustOrigin.AI_VISION,
  TrustOrigin.AI_TEXT,
  TrustOrigin.COMBO,
  TrustOrigin.MANUAL,
  TrustOrigin.BARCODE,
  TrustOrigin.HISTORY,
]

/** 来源的简短标注（不带免责声明）。 */
export function trustOriginLabel(origin: TrustOrigin): string {
  return LABELS[origin]
}

/** 结论旁的标准标注，统一带上「仅供参考」。 */
export function trustOriginBadgeText(origin: TrustOrigin): string {
  return `${LABELS[origin]} · 仅供参考`
}

/**
 * 从历史记录或餐食记录里保存的来源代码还原来源。
 * 早期版本一律写入 `ai_review`，无法区分看图还是文字，按未知处理（返回 null）。
 */
export function trustOriginFromStoredSource(source: string | null | undefined): TrustOrigin | null {
  switch (source) {
    case 'photo':
      return TrustOrigin.AI_VISION
    case 'text':
      return TrustOrigin.AI_TEXT
    case 'combo':
      return TrustOrigin.COMBO
    case 'manual':
      return TrustOrigin.MANUAL
    case 'barcode':
      return TrustOrigin.BARCODE
    default:
      return null
  }
}

/** 写进餐食/历史记录的来源代码。 */
export function trustOriginToStoredSource(origin: TrustOrigin | null | undefined): string {
  switch (origin) {
    case TrustOrigin.AI_VISION:
      return 'photo'
    case TrustOrigin.AI_TEXT:
      return 'text'
    case TrustOrigin.COMBO:
      return 'combo'
    case TrustOrigin.MANUAL:
      return 'manual'
    case TrustOrigin.BARCODE:
      return 'barcode'
    default:
      return 'unknown'
  }
}

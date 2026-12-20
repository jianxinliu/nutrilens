/* [INPUT]: 仅 JavaScript 语言本身 */
/* [OUTPUT]: 导出 ProductInfo 接口、默认值工厂与 productInfoIsEmpty(product) */
/* [POS]: core/ai 的包装产品信息模型，对应 Android app/ai/ProductInfo.kt；供产品识别、记录与综合解读使用 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../../CLAUDE.md */

/** 包装上除营养成分与配料之外的产品信息，用于展示与综合解读。 */
export interface ProductInfo {
  name: string
  manufacturer: string
  standardCode: string
  netContent: string
  shelfLife: string
  storage: string
}

/** Kotlin data class 的默认值在 TS 里用同名工厂补齐。 */
export function ProductInfo(init: Partial<ProductInfo> = {}): ProductInfo {
  return {
    name: init.name ?? '',
    manufacturer: init.manufacturer ?? '',
    standardCode: init.standardCode ?? '',
    netContent: init.netContent ?? '',
    shelfLife: init.shelfLife ?? '',
    storage: init.storage ?? ''
  }
}

/** Kotlin `ProductInfo.isEmpty()`：六项全为空白时视为没有产品信息。 */
export function productInfoIsEmpty(info: ProductInfo): boolean {
  return (
    info.name.trim() === '' &&
    info.manufacturer.trim() === '' &&
    info.standardCode.trim() === '' &&
    info.netContent.trim() === '' &&
    info.shelfLife.trim() === '' &&
    info.storage.trim() === ''
  )
}

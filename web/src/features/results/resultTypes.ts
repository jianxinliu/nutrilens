/* [INPUT]: 依赖 AppContext 的 AppStore、Navigation 类型、Models、IngredientParser、ProductInfo、AppMessage */
/* [OUTPUT]: 导出 ResultBaseApp 及营养/配料/商品结果页的局部 AppModel 接口 */
/* [POS]: features/results 的 App 类型声明，仅声明本目录用到的契约成员（不导入 AppModel 实现） */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../CLAUDE.md */

import type { AppMessageTone } from '../../core/logic/AppMessage'
import type { MemoryAlert, RecognitionSource, ScanMode, Screen } from '../../core/app/Navigation'
import type { AnalysisResult } from '../../core/engine/Models'
import type { IngredientAnalysis } from '../../core/engine/IngredientParser'
import type { ProductInfo } from '../../core/ai/ProductInfo'
import type { AppStore } from '../../ui/app/AppContext'

/** 结果页共用的 AppModel 成员。 */
export interface ResultBaseApp extends AppStore {
  scanNeedsAiSetup: boolean
  aiSettings: { provider: string }
  memoryAlerts: MemoryAlert[]
  back: () => boolean
  navigate: (screen: Screen) => void
  showMessage: (text: string, tone?: AppMessageTone) => void
  imageUrl: (path: string) => Promise<string | null>
  retakeScan: () => void
  openManual: (mode?: ScanMode) => void
  openAdditiveLibrary: (name?: string) => void
  openFoodStandards: (code?: string) => void
  openIngredientAi: () => void
  openProductConsult: () => void
  openNutritionConsult: () => void
  openAiAdvisor: () => void
  logScannedProductAsMeal: () => Promise<unknown> | unknown
  reviewProduct: () => Promise<unknown> | unknown
}

/** 营养成分结果页（app.result / app.resultImage / app.resultSource ...）。 */
export interface ResultApp extends ResultBaseApp {
  result: AnalysisResult | null
  resultImage: string | null
  resultTitle: string | null
  resultSource: RecognitionSource | null
}

/** 配料表结果页。 */
export interface IngredientResultApp extends ResultBaseApp {
  ingredientResult: IngredientAnalysis | null
  ingredientImage: string | null
  ingredientTitle: string | null
  ingredientSource: RecognitionSource | null
}

/** 商品结果页。 */
export interface ProductResultApp extends ResultBaseApp {
  productInfo: ProductInfo
  productNutrition: AnalysisResult | null
  productIngredients: IngredientAnalysis | null
  productImage: string | null
  productReview: string | null
  productReviewLoading: boolean
  productReviewError: string | null
  productSourceLabel: string
}

/* [INPUT]: 依赖 core/app/Navigation 的 Screen、ScanMode、UiState 与 core/logic/AppMessage 的 tone */
/* [OUTPUT]: 导出 ScanApp：扫描、拍餐页使用的 AppModel 局部接口（不导入 AppModel 实现） */
/* [POS]: features/scan 的 App 类型声明，仅声明本目录用到的契约成员 */
/* [PROTOCOL]: 变更时更新此头部，然后检查 ../../CLAUDE.md */

import type { Screen, ScanMode, UiState } from '../../core/app/Navigation'
import type { AppMessageTone } from '../../core/logic/AppMessage'
import type { AppStore } from '../../ui/app/AppContext'

export interface ScanApp extends AppStore {
  ui: UiState
  scanNeedsAiSetup: boolean
  back: () => boolean
  navigate: (screen: Screen) => void
  showMessage: (text: string, tone?: AppMessageTone) => void
  openManual: (mode?: ScanMode) => void
  processLabelImages: (dataUrls: string[], fine?: boolean) => Promise<unknown> | unknown
  processText: (text: string) => Promise<unknown> | unknown
  processIngredientText: (text: string) => Promise<unknown> | unknown
}

export interface MealScanApp extends ScanApp {
  mealRecognizing: boolean
  mealTextError: string | null
  captureMeal: (images: string[], extraText?: string) => Promise<unknown> | unknown
  recognizeMealText: (text: string) => Promise<unknown> | unknown
}

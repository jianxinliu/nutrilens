/**
 * [INPUT]: 依赖 react 无关的 AppStore 契约类型、Navigation 的 ScanMode 与数据层 BodyMetricEntity
 * [OUTPUT]: 导出参考/工具页共享的局部 App 接口 ReferenceApp
 * [POS]: features/reference 与 AppModel 的局部结构契约；按页面用到的成员声明，不导入 AppModel 类
 * [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
 */
import type { AppStore } from '../../ui/app/AppContext'
import type { ScanMode } from '../../core/app/Navigation'
import type { BodyMetricEntity } from '../../core/data/Entities'

/** 五个参考/工具页面共同用到的 AppModel 子集，真实 AppModel 在结构上满足即可。 */
export interface ReferenceApp extends AppStore {
  additiveQuery: string | null
  standardCode: string | null
  glycemicQuery?: string | null
  seasonalVegQuery?: string | null
  herbSafetyQuery?: string | null
  standardLookupLoading: boolean
  standardLookupHint: string | null
  standardExtrasVersion: number
  glycemicLookupLoading: boolean
  glycemicLookupHint: string | null
  glycemicExtrasVersion: number
  bodyMetrics: BodyMetricEntity[]
  ui: {
    scanMode: ScanMode
    processing: boolean
    error: string | null
  }
  back(): boolean
  openGlycemicIndex?(query?: string | null): void
  openSeasonalVegetables?(query?: string | null): void
  openFoodHerbSafety?(query?: string | null): void
  startConsultWithQuestion?(question: string): Promise<void> | void
  lookupMissingStandard(query: string): void
  lookupMissingGlycemic(query: string): void
  addBodyMetric(kind: string, value: number, second: number | null, at: number, note?: string): void
  deleteBodyMetric(id: number): void
  processText(text: string): void
  processIngredientText(text: string): void
}

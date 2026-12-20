# Web AppModel 契约（页面与 AppModel 的共同约定）

来源：Android `vm/MainViewModel.kt` 的公开成员（`val` / `fun`）。TS 里保留相同成员名（lowerCamel），
`StateFlow<T>` 变为 AppModel 上的普通可读属性（当前值），写入后递增状态版本并通知订阅者。
页面读取当前值即可，不需要 React state；订阅统一用 `src/ui/app/AppContext.tsx` 的
`useApp<T>()` + `useAppState(app)`。

## 1. 存储与装配

- `web/src/core/app/AppModel.ts`：`export class AppModel implements AppStore`，全部公开成员见下。
- `subscribe(listener: () => void): () => void`，`getStateVersion(): number`（每次写入递增）。
  状态变更后同步调用监听者；异步动作完成时同样如此。
- 构造：`new AppModel(deps)`，`deps = { database: AppDatabase, settings: SettingsStore, memoryRepository: MemoryRepository }`；
  `AppDatabase.open()` 已含 `images`（ScanImageStore）、`reviewStore` 与各 DAO。可加静态异步工厂
  `AppModel.open(): Promise<AppModel>`（`new AppModel` 同步即可，供 shell 在 DB 打开后创建）。
- 所有本地写入完成后更新内存属性并持久化；**失败不抛到界面**，用 `showMessage(text, tone)` 报错（与 Android 一致），
  返回值/`Promise` 成功与否由 AppModel 自己决定，页面不依赖抛错。
- 备份文件：`exportBackupDefault(includeApiKey = true, incremental = false): Promise<BackupFile | null>`、
  `exportBackup(includeApiKey = true, incremental = false): Promise<BackupFile | null>`，
  `export type BackupFile = { fileName: string; blob: Blob }`；
  `importBackup(file: Blob): Promise<void>`；`prepareExport(incremental, onProceed)` 保持同步判断后回调。

## 2. 状态属性（类型来自 core）

| 属性 | 类型 | 说明（Android 同名 StateFlow） |
|---|---|---|
| `ui` | `UiState` | 当前页、processing/error/debug、aiTesting/aiTestMessage、scanMode |
| `ai` | `AiChatState` | 当前 topic 的会话状态（messages/loading/error/...），每次变化替换对象 |
| `aiTopic` | `AiTopic` | 当前咨询主题 |
| `currentConsultId` | `number \| null` | 当前咨询会话 |
| `consultSessions` | `ConsultSessionEntity[]` | 会话列表（置顶、更新时间排序） |
| `history` / `historyForDisplay` | `HistoryEntity[]` | 全部记录 / 去掉示例后的展示列表 |
| `result` / `resultImage` / `resultTitle` / `resultSource` | `AnalysisResult \| null` / `string \| null` / ... | 营养标签结果页状态；image 为图片存储路径 |
| `ingredientResult` / `ingredientImage` / `ingredientTitle` / `ingredientSource` | `IngredientAnalysis \| null` / ... | 配料表结果页 |
| `productInfo` | `ProductInfo` | 商品信息；`productNutrition`、`productIngredients`、`productImage`、`productReview`、`productReviewLoading`、`productReviewError`、`productSourceLabel` 同上 |
| `mealDraft` | `MealDraft \| null` | 确认页草稿；`mealRecognizing`、`mealTextError` |
| `appMessage` | `AppMessage \| null` | 全局轻提示；`dismissMessage()` |
| `mealsToday`, `waterToday`, `waterCupMl` | `MealEntity[]`, `WaterEntity[]`, `number` | 今日饮食/饮水 |
| `mealWeekDays`, `mealsLast14Days`, `dietWeekReport`, `personalPatterns`, `mealStreakDays`, `weekReportIsFresh`, `mealCombos`, `frequentFoods`, `dietSchoolFit`, `dietSchools`, `dietSchoolId`, `dietSchoolFocusId`, `dietSchoolSample` | 对应 logic 类型 | 饮食页/周报/流派 |
| `dailyNutritionTarget`, `dietGroups`, `avoidMemos`, `dietGroups` | 对应 logic 类型 | 来自记忆的目标与人群 |
| `dayReview`, `dayReviewLoading`, `dayReviewError` | `StoredReview \| null`, boolean, `string \| null` | 当日 AI 点评 |
| `aiSettings` | `AiSettings` | AI 配置（provider/baseUrl/model/key/...） |
| `aiUsage` | `AiUsageEntity[]` | 用量记录 |
| `modelList` | `ModelListState` | 模型下拉状态（key/models/loading/error） |
| `toolConfirm` | `ToolConfirm \| null` | 工具写入/确认弹窗 |
| `themeMode`, `fontSize`, `visualStyle`, `syncLauncherIcon` | string/boolean | 外观设置 |
| `scanNeedsAiSetup` | `boolean` | 扫描待配置提示；`additiveQuery`、`standardCode`、`consultImage`（`string \| null`，dataURL） |
| `consultStarters` | `string[]` | 咨询空态开场问题 |
| `standardLookupLoading`, `standardLookupHint`, `standardExtrasVersion`, `glycemicLookupLoading`, `glycemicLookupHint`, `glycemicExtrasVersion`, `bodyMetrics` | ... | 参考页 |
| `memoryEnabled`, `memoryConsentAsked`, `showProfileIntro`, `memories`, `pendingMemories`, `memoryAlerts`, `memoryTidySummary`, `lastBackupAt` | ... | 记忆与备份 |

约束：`ui`、`ai` 等对象每次变更都换成新对象（不可变风格），页面直接读当前值；不要暴露可变的内部集合（返回拷贝或只读视图）。

## 3. 动作方法（名称与 Android 相同，异步的返回 Promise）

- 导航：`navigate(screen)`, `back(): boolean`, `openScan()`, `retakeScan()`, `openMealScan()`, `openAdditiveLibrary(name?)`,
  `openFoodStandards(code?)`, `openGlycemicIndex()`, `openBodyMetrics()`, `openDietSchool(id?)`, `focusDietSchool(id)`,
  `openAiAdvisor()`, `openIngredientAi()`, `openProductConsult()`, `openNutritionConsult()`, `openConsult()`,
  `openManual(mode?)`, `closeAi()`, `openHistory(item)`, `setScanMode(mode)`, `dismissError()`, `dismissDebug()`, `dismissAiTest()`.
- 相机/图片（**dataURL 字符串**，JPEG/PNG 均可；AppModel 内部转 base64 给 AI 并写图片存储）：
  `processLabelImages(dataUrls: string[], fine = false)`, `processLabelImage(dataUrl)`, `processNutritionImage(dataUrl)`（旧 processBitmap）,
  `processIngredientImage(dataUrl)`, `processIngredientText(text)`, `processText(text)`, `lookupBarcode(code)`,
  `captureMeal(images: string[], extraText = '')`, `recognizeMealText(text)`, `attachConsultImage(dataUrl)`.
- 餐食：`addWaterCup()`, `undoLastWater()`, `setWaterCupMl(ml)`, `deleteWater(water)`, `setMealTimeMillis(ms)`,
  `setMealTime(h, m)`, `setMealDateDaysAgo(days)`, `setMealFoodName/Category/Grams`, `setMealType`, `removeMealFood(index)`,
  `addMealFood(name, category)`, `setMealJournalContext/Satiety/Note`, `toggleMealJournalFeeling`, `updateMealJournal(meal, journal)`,
  `saveMeal()`, `deleteMeal(meal)`, `editMeal(meal)`, `applyMealCombo(combo)`, `logHistoryAsMeal(item)`, `logScannedProductAsMeal()`,
  `setDietSchoolId(id)`, `generateDietSchoolSample(schoolId?)`, `clearDietSchoolSample()`, `tidyMemoriesNow()`.
- 设置/记忆：`setThemeMode`, `setFontSize`, `setVisualStyle`, `setSyncLauncherIcon`, `saveAiSettings(cfg)`, `saveCustomPrompt(text)`,
  `testAiSettings(cfg)`, `loadModels(cfg, force?)`, `resetModels(cfg)`, `clearAiUsage()`, `setMemoryEnabled(enabled)`,
  `markMemoryConsentAsked()`, `updateMemory(id, content)`, `deleteMemory(id)`, `clearMemories()`, `confirmPendingMemory(id)`,
  `undoPendingMemory(id)`, `maybeTidyMemories()`, `saveProfileIntro(answers: Record<string,string>)`, `dismissProfileIntro()`,
  `markWeekReportSeen()`, `maybePromptBackup()`, `maybePurgeDuplicateRecords()`，备份三方法见 §1。
- 咨询：`refreshConsultStarters(force?)`, `generateAiInterpretation()`, `askAi(question)`, `askMany(questions)`, `askAboutSession(items)`,
  `askAboutDayDiet(kind)`, `retryAi()`, `stopAi()`, `clearAiChat()`, `newConsult()`, `openConsultSession(id)`, `deleteConsultSession(id)`,
  `renameConsultSession(id, title)`, `togglePinConsultSession(id)`, `clearConsultImage()`, `submitAskAnswers(answers: Record<string,string>)`,
  `skipAsk()`, `resolveToolConfirm(ok)`.
- 参考/健康：`lookupMissingStandard(query)`, `lookupMissingGlycemic(query)`, `addBodyMetric(kind, value, second, at, note?)`,
  `deleteBodyMetric(id)`, `reviewProduct()`, `deleteHistory(item)`, `clearHistory()`.
- 启动：`maybeTidyMemories()` 等幂等检查由 AppModel 在合适时机调用；UI 不需要额外调用。

## 4. 页面接入示例

```tsx
import { useApp, useAppState } from '../../ui/app/AppContext'
import type { Screen } from '../../core/app/Navigation'

interface HomeApp extends AppStore {
  ui: { screen: Screen }
  history: HistoryEntity[]
  openScan(): void
}

export function HomeScreenView() {
  const app = useApp<HomeApp>()
  useAppState(app)
  return <button onClick={() => app.openScan()}>拍照识别</button>
}
```

页面**不要**自己创建 AppModel、不要直接使用 IndexedDB/AiClient；全部通过 `app`。页面不持有全局导航逻辑；
除相机全屏页外不自行画底部导航（shell 提供）。图片路径用 `app.resultImage` 等配合
`database.images.getDisplayUrl(path)` — 页面不直接访问 database：由 AppModel 暴露 `imageUrl(path): Promise<string | null>`。

## 5. shell 负责的事

`web/src/App.tsx`（shell）负责：打开 AppDatabase/Settings/AppModel、`AppProvider`、按 `app.ui.screen` 路由渲染 24 个页面、
底部 5 tab、`AppMessageHost`（`app.appMessage`）、错误弹窗、`ToolConfirm` 确认、主题（`data-theme`/`data-style`/字号）与
浏览器返回键（`popstate` → `app.back()`）。页面组件必须无入参（除 `AiAdvisorScreenView` 可接收 `screen: Screen` 以区分 AI/CONSULT）或在
feature 内部自行接收子组件参数。

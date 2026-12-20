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


## 6. 实现差异与补充（web-port-appmodel）

- **可注入依赖**：`new AppModel({ database, settings, memoryRepository, aiDeps? })` 与 `AppModel.open(options?)` 支持可选 `aiDeps`（测试钩子，默认实现使用 AiClient/OpenFoodFacts/样例图片 fetch）；`OpenAppModelOptions` 另接受 `now?`、`seedExamples?`。
- **订阅与版本**：`subscribe(listener)` 返回取消函数；`getStateVersion()` 为同步数字，每次状态变化（含异步流式增量与消息）递增并同步通知。`ui`、`ai`（按当前 `aiTopic`）以及 `aiNutrition`/`aiIngredients`/`aiGeneral` 均为只读 getter，每次变更替换新对象。
- **额外公开状态/动作**（Android 有而契约表未列）：`aiSettings`、`settings` 持久化字段（`themeMode`/`fontSize`/`visualStyle`/`syncLauncherIcon`/`waterCupMl`/`dietSchoolId`/`memoryEnabled`/`memoryConsentAsked`/`memoryTidySummary`/`lastBackupAt`/`weekReportIsFresh`）、`currentProductRecord`/`currentProductHistoryId`/`productReviewLoading`/`productReviewError`、`dietSchoolSample`、`consultSessions`/`currentConsultId`/`consultImage`、`aiUsage`/`bodyMetrics`、`standardLookupHint`/`standardLookupLoading`、`glycemicLookupHint`/`glycemicLookupLoading`、`sessionCost`/`standardExtrasVersion`/`glycemicExtrasVersion`、`toolConfirm`，以及动作 `openScan`/`retakeScan`/`openMealScan`/`dismissError`/`dismissDebug`/`dismissAiTest`/`openAiAdvisor`/`openIngredientAi`/`openAi(topic)`/`openBodyMetrics`/`addBodyMetric`/`deleteBodyMetric`/`setScanMode`/`openManual`/`openFoodStandards`/`openGlycemicIndex`/`lookupMissingStandard`/`lookupMissingGlycemic`/`addWaterCup`/`undoLastWater`/`deleteWater`/`deleteHistory`/`clearHistory` 等（名称对齐 Android MainViewModel）。
- **图片**：页面传入 data URL；内部 `dataUrlToAiInput` 解码为 `{ base64, mimeType }`。`resultImage`/`ingredientImage`/`productImage`/`mealDraft.imagePath`/`water` 等保存 `database.images` 的路径标识（存 key 非绝对路径），`imageUrl(path)` 异步返回 `getDisplayUrl(path)`。`attachConsultImage(dataUrl)` 直接把 data URL 保存在内存中的 `consultImage`（不做 Android 的 cacheDir 文件复制，刷新页面后丢弃）；`clearConsultImage()` 清空。
- **备份**：`exportBackupDefault(includeApiKey=true, incremental=false)` 与 `exportBackup(...)` 返回 `{ fileName, blob } | null`（由 Backup.exportBackup 的 `filename` 映射为 `fileName`），没有新增时返回 null 并 `showMessage`；成功更新 `settings.setLastBackupAt(now)`。`importBackup(file: Blob | ArrayBuffer | Uint8Array)` 解析/合并失败不抛到界面，而是 `showMessage("导入失败：…", ERROR)`；成功合并后执行去重清理、`setLastBackupDedupeVersion(CURRENT_BACKUP_DEDUPE_VERSION)`、恢复设置/标准/GI 并刷新派生数据。`prepareExport(incremental, onProceed)` 保持 Android「无新增则提示且不调用」语义（有新增才调 `onProceed`）。示例播入标记写入 `localStorage` 键 `nutrilens_sample_records_seeded`。
- **AI 用量**：`open()`/构造时挂 `AiClient.usageListener` 写 `aiUsage` 并刷新派生、`failedConverseSpendListener` 仅对 `consult_nutrition/consult_ingredients/consult_general` 对应 topic 的 `SessionCostGuard.addCost`；`dispose()` 恢复旧监听并取消进行中 job、清理工具确认与记忆定时器。会话流式 `onProgress` 把本轮增量消息写入当前 topic 的 `ai.streaming`，结束后追加 `out.messages` 并更新 `pendingAsk`；取消/代际校验避免旧任务覆盖。通用咨询完成后异步 `persistConsult()`（串行链）与自动标题；`ask_user_question` 答案以 tool 消息回传并带 `AskRequest.replay` 续跑。
- **语义差异**：`historyForDisplay` 在库中只有示例记录时返回示例（与 Android 一致：`real.length > 0 ? real : history`）；`setWaterCupMl` 成功时不额外提示（与 Android 一致），写失败提示「杯量没存上，请再试一次」；`saveAiSettings`/`saveCustomPrompt` 存储失败写入 `ui.error`（「保存失败：…」），成功 `showMessage` 并刷新 `aiSettings`；`openDietSchool` 直接替换 `ui.screen` 不登记返回栈（与 Android 的 `_ui.update` 一致），`back()` 兜底回 MEAL；`setThemeMode`/`setFontSize`/`setVisualStyle` 仅持久化并更新属性（Web 无桌面图标/桌面管理器副作用）；`exportBackup` 中文文件名 `nutrilens-增量-<时间>.zip` 由数据层生成。
- **本地工具**：`AgentTools` 实现 `AiLocalToolProvider`（`specsFor`/`handles`/`run`），工具白名单与 Android `AgentTools.namesFor` 一致（15 个工具 + `ask_user_question` 由 AiClient 处理），结果文本格式对齐 Android（扫描批次、NRV、添加剂/标准/顾问知识库摘要、记忆与标准写入确认）。

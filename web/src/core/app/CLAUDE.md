module: src/core/app/
level: L2
parent: ../../CLAUDE.md
members:
  Navigation.ts: Screen 枚举、TAB_ROOTS、ScreenBackStack（返回栈记录/弹栈/替换/根页清空）、ScanMode、AiTopic、MealDraft/MealFoodEntry/UiState 等视图状态类型与工厂（对应 Android vm/MainViewModel.kt 的导航类型与 ScreenBackStack）
  Navigation.test.ts: 返回栈语义 8 个用例（对应 Android ScreenBackStackTest）
  AppModel.ts: class AppModel implements AppStore：构造依赖、open()/initialize()/handleAppResume()/dispose()、subscribe/getStateVersion/emit、只读状态属性、showMessage、writeOrNotify、imageUrl、用量监听、派生数据刷新（对应 MainViewModel 的 StateFlow 与 init/refresh）
  AppModelTypes.ts: 构造依赖、AiDeps 可注入依赖、ModelListState/ToolConfirm/DietSchoolSampleState/SkippedAsk/StoredReview 等状态类型与默认依赖
  AppModelConstants.ts: 提示文案、记忆与备份周期、文本上限等常量
  AppModelNavigation.ts: goTo/applyScreen/navigate/back/discardUnsavedMealDraft 与各类页面入口（openScan/retakeScan/openMealScan/openManual/openConsult/openAi 等）
  AppModelSettings.ts: AI 设置与测试、自定义提示词、主题/字号/外观、杯量、饮食流派、模型列表加载（loadModels/resetModels）
  AppModelMeal.ts: 拍照/文字识别入餐（captureMeal/recognizeMealText）、餐食草稿编辑、体感手账、保存/更新/删除、常吃组合、包装直通入餐、饮水快捷动作
  AppModelScanning.ts: 图片/文字标签与配料识别、条码查询、产品点评（reviewProduct）、AI 依赖调用与历史持久化
  AppModelHistory.ts: openHistory/deleteHistory/clearHistory、示例记录播入与旧示例标记
  AppModelReview.ts: 日点评（refreshDayReview/retryDayReview/dayReviewInput）与个性化画像提示、周报角标
  AppModelAI.ts: AI 咨询动作（题干、流式对话、停止/重试/清空、会话历史增删改置顶、结构化提问答案提交/跳过、工具确认流）
  AppModelConsult.ts: 咨询流式执行 launchAi、上下文注入 buildConsultPayload、会话持久化 persistConsult 与自动标题、跳过提问提醒
  AiImagePayload.ts: AI 发送前图片编码（长边 1600、JPEG 0.88，对齐 Android encodeBitmap），decode 或画布不可用时回退原图字节，空图返回 null
  AiImagePayload.test.ts: 尺寸拟合、无画布回退、空图与 data URL 编码 6 个用例
  AppModelMemory.ts: 记忆确认队列与倒计时写入、撤销、编辑/删除/清空、整理（maybeTidyMemories）、画像引导、记忆提醒（MemoryRules/DrugFoodRules）
  AppModelBackup.ts: 备份导出（完整/增量）、prepareExport、导入与去重清理、lastBackupAt、备份提醒、示例去重版本
  AppModelHealth.ts: 身体指标增删、食品标准与升糖指数 AI 补查（标准库/GI 本地补充）
  AppModel.test.ts: AppModel 非网络行为 60 个用例（fake-indexeddb + MemorySettingsStorage；导航/设置/记忆/餐食饮水/备份/AI 流式与取消/用量/餐食图片与文字识别入餐）
protocol: 变更时更新此头部，然后检查 web/CLAUDE.md

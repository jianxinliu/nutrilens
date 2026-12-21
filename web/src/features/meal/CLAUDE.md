module: src/features/meal/
level: L2
parent: ../CLAUDE.md
members:
  MealDayScreenView.tsx: 饮食 tab 根页（空态、今日摘要、膳食结构、常吃组合、时间线、AI 点评、周报入口、饮食模式入口）
  MealConfirmScreenView.tsx: 确认/编辑一餐（餐次与时间、食物卡、常吃、添加食物、手账、保存）
  MealWeekScreenView.tsx: 近 7 天周报（概览、个人规律、按天折叠、删除餐食）
  DietSchoolScreenView.tsx: 饮食流派单选、说明、今日对照、一日样例
  MealCards.tsx: 日页各卡片、时间线、AI 点评、周报摘要
  MealDetailSheet.tsx: 单餐详情、图片横滑、体感编辑、删除
  DietPlate.tsx: 十维图例、缺口行、维度行、常吃分组与纯 SVG 餐盘图
  MealModal.tsx: 本地移动端底部弹层与确认框（基于 `<dialog>`）
  MealTextDialog.tsx: 文字记餐弹窗（PhotoGallery 上传后识别）
  mealModel.ts: 纯函数（时间格式化、草稿校验、营养合计、点评快捷入口、周报文案）
  MealApp.ts: 局部 `MealApp` 接口（只声明饮食页用到的 AppModel 成员，不导入 AppModel 类）
  meal.css: 饮食页样式块（全部前缀 `meal-`，颜色只用 CSS 变量）
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md

# 饮食页面（Android MealDay/Confirm/Week/DietSchool 的 Web 移植）

- 入口：四页均为零参数导出，内部 `useApp<MealApp>()` + `useAppState(app)`。路由与屏幕切换由 shell 负责，页面不直接持有 AppModel。
- 日页：`app.mealsToday` + `app.waterToday` 都为空才是空态（引导「记录第一餐」→ `app.openMealScan()`，另有「文字记一餐」弹窗，成功后 `app.navigate(Screen.MEAL)`，失败保留弹窗并展示 `app.mealTextError`）。有记录后不再显示主记录 CTA。
- 当天点评：`loadDayReview()` 在挂载、`mealsToday/waterToday` 变化、页面重新可见（`visibilitychange` + `focus`）时调用 `app.refreshDayReviewIfVisible?.()`；没有 `app.dayReview` 时卡片给「生成今日点评」。只重新请求点评，不再调 `openMealScan`。AI 点评三个快捷入口调 `app.askAboutDayDiet('fill' | 'meal' | 'trend')`。
- 周报：`app.weekReportIsFresh` 为真时标题带「新」；点开先 `app.markWeekReportSeen()` 再 `app.navigate(Screen.MEAL_WEEK)`。
- `app.imageUrl(path)` 是异步的，统一走 `useMealImageUrl`（按 path 缓存、卸载后忽略回包）；不要直接 `URL.createObjectURL`。
- 营养估算来源文案在 `MealCards.tsx` 的 `sourceLabel`；热量只展示区间（`kcalMin–kcalMax`），不显示进度条，周报日均也仅对完整记录日计算。
- 确认页：`app.mealDraft` 是唯一数据源，输入受控（改名 `setMealFoodName`、克数 `setMealFoodGrams`、删 `removeMealFood` 等）。`saving` 只是本地按钮锁，`app.saveMeal()` 成功后 AppModel 切页；`mealDraft` 变化或卸载时复位。
- 确认页「餐次与时间」：快捷日期为三等分轮廓胶囊 `.meal-daychip`（选中走品牌浅底）；日期与时间用自定义展示行 `.meal-picker`（标签 + 大号值 + 下箭头），原生 `input[type=date|time]` 透明覆盖整行，避免 iOS 原生控件的固定宽度把两列挤在一起；跨年日期由 `formatDateTitle` 带年份。卡片间距落在 AppCard 内层 `.nl-card__content`（`gap: 10px`），快捷日期再上留 8px，与上方餐次分段选择分出层次。
- 忌口/过敏命中：`allergyHitReason`（`core/logic/AllergyAdvisor`） + `app.avoidMemos` 匹配食物名和分类，命中显示标注。只做提醒，不阻止保存。
- 餐后手账常数来自 `Navigation`（`MEAL_JOURNAL_CONTEXTS` / `SATIETY_OPTIONS` / `FEELING_OPTIONS`）；`journal` 是草稿的一部分，用 `app.setMealJournal*` / `toggleMealJournalFeeling` 更新。
- 流派页：列表来自 `app.dietSchools`（稳定顺序），点选即 `app.setDietSchoolId(id)`（不设「保存」）；`app.dietSchoolFocusId` 变化时滚动到对应行；样例由 `app.generateDietSchoolSample()` 生成，`app.clearDietSchoolSample()` 清除。
- 样式：页面根节点 `.meal-page` / `.meal-page--sub`，各自处理安全区与留白（根页顶部 `--safe-top + 4px`、底部 `--tabbar-height + --safe-bottom + 16px`，子页底部 `--safe-bottom + 24px`），外壳 `.app-main` 不加 padding。`.nl-button` 默认 `width: 100%`，在 flex 行里要单独覆盖宽度。
- 弹层用 `<dialog>` + `showModal()`，`cancel`/关闭时同步本地 state；删除全部走基于 `ConfirmDialog` 的本地确认框。
- 测试：`mealModel.test.ts` 只用纯函数（node 环境，不引入 jsdom）；日期格式化与天数差用本地时区，避免 UTC 跨日。跑 `cd web && pnpm typecheck && pnpm test`。

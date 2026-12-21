module: src/features/home/
level: L2
parent: ../CLAUDE.md
members:
  HomeScreenView.tsx: 首页容器与弹层状态机（记录一餐菜单、文字记餐、饮水杯量、从识别记录加入、速查、空态引导），零参数导出 HomeScreenView
  HistoryScreenView.tsx: 记录页容器（搜索、结论筛选、按天折叠、左滑「记一餐 / 删除」、长按/更多菜单、删除与清空确认），零参数导出 HistoryScreenView
  HomeCards.tsx: 首页展示卡片（问候页眉、未配置 AI 提示、Bento 主行动区、今日膳食结构、百科速查三卡、营养顾问、最近记录左滑）
  HomeSheets.tsx: 局部弹层基础件（Modal、ConfirmDialog、SheetRow、QuickSearchSheet、WaterCupDialog）
  MealRecordMenu.tsx: 记录一餐菜单、文字记餐弹窗、从识别记录选择器、饮水杯量弹窗
  Photos.tsx: 图片缩略图与图片占位组件，统一经 useImageUrl 解析路径
  homeModel.ts: 纯逻辑层（问候、膳食汇总、食物解码、小贴士、维度排序、饮水比例、速查命中、记录筛选与分天折叠、时间格式、识别记录候选）
  homeModel.test.ts: 纯逻辑 vitest（node 环境）20 个用例
  types.ts: 局部 AppModel 契约 HomeApp / HistoryApp（不导入 AppModel 实现）
  useImageUrl.ts: 把本地图片路径解析为可渲染 URL 的 hook，含卸载标记与错误兜底
  home.css: 首页、记录页与弹层的移动优先样式（390–430px，令牌来自 theme.css）
protocol: 变更时更新此头部，然后检查 ../CLAUDE.md
---

# 首页与记录页

Android `HomeScreen.kt`、`HistoryScreen.kt` 与 `MealRecordMenu` 的 React 移植。页面只通过 `useApp<HomeApp>()` / `useAppState(app)` 读取状态与动作，不直接访问数据库、AI 客户端或图片存储。

## 页面入口

- `HomeScreenView()`、`HistoryScreenView()` 均为零参数组件，路由由外壳负责；记录页页眉返回调用 `app.back()`。
- 页面根容器自留安全区与留白：顶部 `--safe-top + 4px`，左右 `--screen-h`（16px），底部 `--tabbar-height + --safe-bottom + 16px`；外壳 `.app-main` 不再叠加 padding，底栏贴屏幕底边。
- 颜色、圆角、阴影与字号全部引用 `theme.css` 变量；暗色随变量自动切换。

## 首页行为

- 页眉按 `MealClock` 的 7 个时段文案问候；连续记录满 2 天显示天数。
- 无 AI 配置时由 `app.scanNeedsAiSetup` 控制提示条，展示「去配置」并跳转 `Screen.AI_SETTINGS`；不依赖页面自行判断模型能力。
- Bento 主行动：拍照识别 → `app.openScan()`；记录一餐 → 菜单；饮水 → `app.addWaterCup()`（提示由 AppModel 的全局轻提示承载，可撤销与改杯量由 `WaterCupDialog` 调 `app.setWaterCupMl`）。
- 「记录一餐」菜单：拍照记录 → `app.openMealScan()`；文字记录 → 弹窗输入后 `app.recognizeMealText(text)`；从识别记录加入 → 过滤示例记录的最近 8 条后 `app.logHistoryAsMeal(item)`；喝一杯 → `app.addWaterCup()`；改杯量 → 杯量弹窗。
- 顶部「速查」打开快捷搜索面板：在添加剂、食品标准、升糖指数三库中搜索，点击分别调用 `openAdditiveLibrary(name)` / `openFoodStandards(code)` / `openGlycemicIndex()`。
- 今日膳食结构卡使用 `buildHomeDaySummary` 汇总热量、蛋白质结构、饮水与食物照片；点击进入 `Screen.MEAL`。
- 最近记录展示 `historyForDisplay` 前 3 条，左滑露出「记一餐」「删除」；查看更多进入 `Screen.HISTORY`。

## 记录页行为

- 搜索按展示名（空标题显示「配料表」）匹配；结论筛选分「全部 / 较均衡 / 需留意」（较均衡统计 `verdictLevel` 为 good，需留意统计 warn / bad，示例标签不计入需留意）。
- 首次加载记录时默认收起第 3 天及更早的日期，之后保留用户手动展开/收起；搜索或非「全部」筛选时强制展开并锁定折叠切换。
- 记录卡展示缩略图、名称、时间、结论徽标、摘要与示例标记；点击调用 `app.openHistory(item)`。
- 长按 520ms、右键、更多按钮打开操作菜单：查看详情、问 AI 顾问（`app.askAboutSession([item])`）、删除记录。长按后自动解除点击抑制；触摸长按抬手产生的合成 click 不关闭菜单。
- 左滑（横向指针拖动超过 6px 后识别，纵向仍滚动页面）露出「记一餐」（`app.logHistoryAsMeal(item)`）与「删除」（弹单条删除确认）；滑开状态下点击行只收回操作区，不打开详情；键盘空格/Enter 同点击逻辑。行上必须用 `.history-row[role='button']` 覆盖 base.css 的 `touch-action: manipulation` 为 `pan-y`，否则触摸拖动会被浏览器滚动取消。
- 删除单条、清空全部都需要 `ConfirmDialog` 二次确认，分别调用 `app.deleteHistory(item)` / `app.clearHistory()`。

## 弹层与局部基础件

- `HomeSheets.tsx` 中的 `Modal` 是局部临时实现（遮罩 + 对话框/底部面板 + Esc 关闭 + 打开时锁定页面滚动 + 卸载恢复），因为共享组件层尚无对应弹层。遮罩 click 只在按下发生在遮罩上（1.2 秒内）或 `event.detail === 0`（键盘/辅助技术）时关闭，避免长按打开菜单后抬手生成在遮罩上的 click 立即把菜单关掉。
- 全部弹层与操作项使用共享 `PrimaryButton` / `SecondaryButton` / `EditorialSearchBar` / `AppIcon`；不引入图标库。「更多」的三点为局部 CSS 形状。
- 图片缩略图通过 `app.imageUrl(path)` 与 `useImageUrl` 解析；未就绪或失败时显示 `AppIcon` 占位，不直接读图片存储。

## 与 Android 的已知差异

- Android 记录页左滑只露出删除；Web 左滑露出「记一餐 / 删除」，同时提供长按/更多菜单与键盘（空格打开菜单、Esc 关闭）。
- Android 的饮水撤销、文字记餐 busy 状态由 ViewModel + 全局 Snackbar 承担；Web 同样消费 AppModel 的 `mealRecognizing` / `mealTextError` / 全局消息，页面不自行启动识别。
- Android 使用 Material 图标与 Compose 组件；Web 复用现有共享组件与 `AppIcon`，缺失的角标、弹层用局部实现补齐。
- 未实现摇一摇、返回键拦截等平台特性；Esc/遮罩点击关闭弹层由页面内处理。

## 测试

`pnpm typecheck`、`pnpm test`（全量 64 个文件，其中 `homeModel.test.ts` 20 例）、`pnpm build`。单测覆盖问候 7 时段、食物解码容错、汇总与空态、小贴士、10 维短标签与排序、饮水波浪、速查三库命中与上限、记录筛选/分档/折叠/时间格式、识别记录候选过滤。

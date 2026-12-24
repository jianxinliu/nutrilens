module: src/features/reference/
level: L2
parent: ../../../CLAUDE.md
members:
  ReferenceAppModel.ts: 五个参考/工具页共用的局部 AppModel 结构契约（extends AppStore），不导入 AppModel 类
  ReferenceBits.tsx: 本目录局部小组件 FilterChips、LookupStatus、Chevron、PageSection（通用组件未提供筛选芯片与补查提示）
  referenceUtils.ts: 纯函数：添加剂筛选与展开、标准检索/预填/分组、升糖分级筛选与分组、身体指标输入解析/历史分组/解读、手动输入文案与提交选择
  referenceUtils.test.ts: 上述纯函数与 engine 结合行为的 vitest 单测（node 环境，无 DOM）
  reference.css: 本目录全部样式，只引用 theme/base/components 已有 CSS 变量与工具类，随页面导入
  AdditiveLibraryScreenView.tsx: 食品添加剂参考页（搜索、风险筛选、展开详解）
  FoodStandardScreenView.tsx: 食品标准百科页（搜索、品类筛选、标准号预填展开、AI 补查）
  GlycemicIndexScreenView.tsx: 升糖指数参考页（搜索/预填展开、分级筛选、品类分组、替换建议、常识卡、AI 补查）
  SeasonalVegetableScreenView.tsx: 当季蔬菜百科页（当季/反季显式标注、季节与品类筛选、营养价值、挑选做法与关联升糖指数跳转）
  BodyMetricScreenView.tsx: 身体指标记录页（类型选择、数值/舒张压/备注录入、按类型历史、删除确认）
  ManualEntryScreenView.tsx: 手动输入页（按 scanMode 切换营养成分表/配料表文案与提交动作）
protocol: 变更时更新此头部，然后检查 ../../../CLAUDE.md
---

## 模块职责

把 Android 的 5 个参考/工具页面移植为移动优先（390–430px）的 React + TypeScript 纯静态页面，对应源文件：

| 页面组件（零参数导出） | Android 来源 |
| --- | --- |
| `AdditiveLibraryScreenView` | `ui/screens/AdditiveLibraryScreen.kt` |
| `FoodStandardScreenView` | `ui/screens/FoodStandardScreen.kt` |
| `GlycemicIndexScreenView` | `ui/screens/GlycemicIndexScreen.kt` |
| `BodyMetricScreenView` | `ui/screens/BodyMetricScreen.kt` |
| `ManualEntryScreenView` | `ui/screens/ManualEntryScreen.kt` |

路由、底部 tab 栏与全局提示由外壳负责；本目录不导入 AppModel 类、不访问数据库或 AiClient，只通过 `useApp<ReferenceApp>()` 与 `useAppState(app)` 读写。

## AppModel 契约

`ReferenceAppModel.ts` 声明的成员（宿主 AppModel 需在结构上满足；契约缺失的成员：无）：

- 字段：`additiveQuery`、`standardCode`、`standardLookupLoading`、`standardLookupHint`、`standardExtrasVersion`、`glycemicLookupLoading`、`glycemicLookupHint`、`bodyMetrics`、`ui.scanMode`、`ui.processing`、`ui.error`
- 方法：`back()`、`lookupMissingStandard(query)`、`lookupMissingGlycemic(query)`、`addBodyMetric(kind, value, second, at, note?)`、`deleteBodyMetric(id)`、`processText(text)`、`processIngredientText(text)`，另有 `AppStore` 的 `subscribe`/`getStateVersion`

宿主接入约定：

- 非 tab 页顶部已内置返回按钮，调用 `app.back()`；`ManualEntryScreenView` 也带返回按钮。
- 进入添加剂页前由外壳写入 `additiveQuery`（可空）；进入标准页前写入 `standardCode`（可空）。本目录只在首次挂载时读取它们作为初值，不负责清空或改写；若外壳在同一路由存活期间改写这两个字段，需要换 `key` 重新挂载。
- `standardExtrasVersion` 变化时，若 `standardCode` 已能查到，标准页会回填标准号并展开该项（对齐 Android `LaunchedEffect(extrasVersion, initialCode)`）。
- 两个补查方法只在用户点「用 AI 联网补充」时调用，输入过程不自动触发，避免产生未预期费用。
- `ui.processing` 期间手动输入页禁用「开始分析」并显示「正在分析…」；`ui.error` 非空时在按钮上方以 `role="alert"` 展示，本页不负责清除错误。
- `BodyMetricScreenView` 保存成功仅调用 `addBodyMetric` 并清空表单；不假定外壳自动跳转。

## 数据与状态

- 添加剂、食品标准、升糖指数都直接读 engine 静态库：`FoodAdditiveLibrary`（搜索、`byRisk`、`byCategory`）、`FoodStandardLibrary`（`search`、`byCategory`、`byCode`、`enterpriseNote`、`fullCode`）、`GlycemicIndex`（`search`、`byGrade`、`byCategory`、`genericAdvice`）与 `GlycemicAdvice.swap`、`AdvisorKnowledgeLibrary` 的升糖常识条目。页面自身只保留输入、筛选、展开与确认删除等 UI 状态；数据刷新由 `useAppState(app)` 驱动。
- 身体指标解读全部走 `BodyMetrics.interpret` / `BodyMetrics.change`；`groupBodyMetrics` 按 `at` 倒序、`id` 倒序稳定分组，修改 `metricChange` 时保留类型一致性校验，避免把其他类型的结果当作「较上次」对照。
- 手动输入提交的原始文本未经裁剪：`ui.scanMode === 'ingredients'` 调 `processIngredientText`，其余调 `processText`；空白文本或无有效输入不会提交。

## 样式与可访问性

- 仅用 `AppTopBar`、`EditorialSearchBar`、`FilterChips`、`AppCard`、`EditorialNoteCard`、`StatusBadge`、`AppDivider`、`PrimaryButton`、`SecondaryButton`、`AppIcon` 等现有组件与 `theme.css` 变量；`reference.css` 内无硬编码颜色，暗色随变量自动适配。
- 可点区域最小 44px；所有表单控件有可访问名称，错误与计数通过 `role="alert"` / `role="status"` 播报，展开按钮带 `aria-expanded` 与 `aria-controls`。
- `.ref-page` 自留安全区与留白：`padding: calc(var(--safe-top) + 4px) var(--screen-h) calc(var(--safe-bottom) + 24px)`；长内容整页滚动，标准号与长文本通过 `overflow-wrap: anywhere` 防横向溢出。

## 与 Android 的已知差异

- 身体指标：切换类型时同时清空主数值与舒张压（Android 只清舒张压）；保存前校验大于 0 与舒张压格式并展示错误，非法舒张压不会静默存成 `null`；历史删除改为二段确认（Android 点垃圾桶立即删除）；历史行带分隔线、备注独立一行；排序保证最新在前；无记录时显示纯文本空态，参考范围脚注仅在有记录时显示。
- 升糖指数：补查加载期间保留「匹配 N 条」计数，并在空结果时隐藏空态；空态补充按钮禁用与补查加载联动；未输入关键词且无结果的极端情况不展示「本地没有「」。」卡片；页面为整页滚动、分组标题吸顶，Android 为顶部固定筛选区加列表内部限高滚动。
- 食品标准：未知标准号查询前做 `trim`；点击「相关标准」额外重置品类为「全部」并立即展开目标；补查进行中隐藏品类栏与计数。
- 手动输入：按钮不带 Android 的 AutoFixHigh / PlayArrow 图标（当前 `AppIcon` 无对应图标），处理中显示「正在分析…」禁用主按钮，页内展示 `ui.error`（Android 走全局提示）。
- 所有页面不依赖 Compose 的 `imePadding`，靠整页滚动与外壳安全区适配键盘。

## 测试与验证

- `cd web && pnpm typecheck`：通过（0 错误）。
- `cd web && pnpm test`：包含 `referenceUtils.test.ts`（纯函数与 engine 交互、解析错误路径、排序稳定性），全量 432 项通过。
- 未在浏览器或真实外壳中运行，390–430px 视觉、键盘避让、底部 tab 栏实际高度与 `app.back()` 路由行为需集成后验证。

# 界面与交互评估及改造目标（2026-11-08）

- 范围：`android/app/src/main/java/com/nutrilens/app/ui/` 全部界面代码 + `MainActivity`、`AndroidManifest.xml`；另用真机（M2102K1C，1440×3200，560dpi，MIUI）实机跑过首页 / 记录 / 饮食 / 咨询 / 我的 / 近 7 天页。
- 方法：先按屏幕与导航盘点，再逐屏看首屏结构、状态处理、平台惯例与可访问性；文档里每条都回到代码行确认过，标注「实机」的是截图或 uiautomator 里直接看到的。
- 与代码审查的关系：[CODE_REVIEW_FULL_2026-11-08.md](CODE_REVIEW_FULL_2026-11-08.md) 管正确性缺陷，本文只谈界面与交互体验；两边重叠的（如删除无确认）以本文为准重新分级。
- 修复进度（2026-11-08）：阶段一已完成 —— 导航返回栈（P1-2、P1-10 的根因）、删除二次确认与 48dp 触控区（P1 与 P2 相关项）、键盘遮挡与周报底部留白、记录页时间竖排（P1-7）、识别失败与 AI 未配置的空态（P1-8、P1-9）。真机验证：记录 → 详情 → 返回回到记录页（返回按钮与系统返回键都验过）、周视图与记录页删除都只弹一次确认。P1-1（咨询 tab 与底栏）与 P1-3/6/11 未动。

## 一、目标

对标当前主流安卓 App 的界面与操作习惯，把 NutriLens 做到「不需要学就会用」。具体到可验收的标准：

1. **导航一致**：任何页面按返回，回到用户来的地方；底部 5 个 tab 在任何时刻要么都在、要么都不在，不存在「点了 tab 进去底栏消失」。
2. **首屏只讲一件事**：每个页面第一屏能回答「我现在在哪、能做什么、下一步点哪里」，主操作唯一且可见，不重复出现两个相同入口。
3. **状态齐全**：加载 / 空 / 失败 / 无权限 / AI 未配置，五种状态每种都有说明文字 + 一个可点的下一步，不留「只有一句话，没有按钮」的死胡同。
4. **不遮不挡**：键盘、系统手势条、状态栏、底部导航都不覆盖可交互内容；输入框和保存按钮永远可见。
5. **破坏性操作可退**：删除、清空、覆盖一律「二次确认」或「可撤销」，二者必居其一，全 App 一套规范。
6. **触控与无障碍达标**：所有可点元素命中区 ≥48dp；图表有文字替代，TalkBack 能读出结论。
7. **视觉收口**：颜色、字号、间距、圆角全部走 token，深色模式下没有例外；状态色只表示状态，不与品牌色混用。

## 二、现状盘点

导航是单值状态机：`MainActivity.kt:16-33` 只挂 `AppRoot`，`ui/AppRoot.kt:217-464` 用 `when (ui.screen)` 分发 22 个 `Screen`（定义在 `vm/MainViewModel.kt:68-74`），没有 NavHost、没有返回栈；返回统一进 `vm/MainViewModel.kt:1635-1659` 的手写映射表。

| 层级 | 页面 |
|---|---|
| 底部 tab（5） | 首页 / 记录 / 饮食 / 咨询 / 我的（`ui/AppRoot.kt:190-196`） |
| 主流程 | HOME → SCAN → RESULT 或 PRODUCT_RESULT；HOME 或 MEAL → MEAL_SCAN → MEAL_CONFIRM → MEAL |
| 二级页 | HISTORY → 三种结果页 → ADDITIVES / FOOD_STANDARDS；饮食 → MEAL_WEEK / DIET_SCHOOL；我的 → MEMORY / AI_SETTINGS / APPEARANCE / USAGE / ABOUT |
| 孤立 | `Screen.MANUAL` 只在分发处出现（`ui/AppRoot.kt:342`），全仓库没有赋值点，页面不可达 |

## 三、问题清单

### P1（直接影响主流程或明显违反平台惯例）

| # | 位置 | 现状 | 建议 |
|---|---|---|---|
| 1 | `ui/AppRoot.kt:178-179` | 「咨询」是底部第 4 个 tab，却不在 `showBar` 白名单里，点进去底栏整条消失，还显示返回箭头（`ui/screens/AiAdvisorScreen.kt:285`） | 咨询保留底栏；若坚持全屏对话，则把它从 tab 降为二级页，别两边都占 |
| 2 | `vm/MainViewModel.kt:1635-1659` | `back()` 是硬编码映射而不是返回栈：结果页进 AI 设置后返回落到「我的」（`:1654`），咨询返回固定回首页 | 接入 Navigation Compose；过渡期至少记一份来源栈 |
| 3 | `ui/AppRoot.kt:331` + `vm/MainViewModel.kt:1820-1865` | 营养表结果页的「AI 解读」调的是 `openProductConsult`，它只读 `_productNutrition`，而营养表扫描流程只写 `_result`（`:2650-2665`，`_productNutrition` 仅在 `:2435/2487/2789` 的产品扫描写入）→ 咨询拿到空上下文或上一款产品 | 按结果类型传当前分析结果；配料页已有对应的 `openIngredientAi` 可参照 |
| 4 | 实机：`ui/screens/MealDayScreen.kt:163-555` | 饮食页首屏被「今天还没有记录」空态卡 + 「记录第一餐」大卡占满，两块都在讲同一件事；有记录时又在一页堆了 7 块内容（结构卡、CTA、常吃组合、时间线、AI 点评、周报、饮食模式） | 空态只留一个入口；有记录时把 AI 点评提到时间线之上，周报折到二级页 |
| 5 | 实机：`ui/screens/MealDayScreen.kt` 周报卡底部 | 周报卡片最后一行「点开看每天吃了什么与各维度详情」被底部导航压住，滚动到底也露不全 | 滚动容器补 `navigationBarsPadding` 与底部间距 |
| 6 | 实机：`ui/components/ChartBlock.kt` 周报柱图 | 7 天柱图只有飘着的数字与日期，没有基线与刻度，读不出高低 | 换成带基线的最小柱图，或改成「记录 2 天 / 未记录」的色块条 |
| 7 | 实机：`ui/screens/HistoryScreen.kt:234-236` | 第一条记录的时间「11月6日 23:33」被挤成四行竖排（列宽不足，右侧还有垃圾桶） | 时间改单行省略或移到标题下方，给状态 chip 让位 |
| 8 | `vm/MainViewModel.kt:1340-1346` | AI 未配置时，首页最大的 CTA「拍照识别」只弹 5 秒提示，不进页面、没有「去配置」按钮 | 进 SCAN 后展示内联空态：「去配置 AI / 手动输入」 |
| 9 | `ui/screens/ResultScreen.kt:76-88`、`ui/screens/IngredientResultScreen.kt:103-116` | 识别失败空态只有一句「请重拍」，没有按钮，唯一出路是返回重走一遍 | 空态内直接给「重新拍照 / 从相册选」 |
| 10 | `ui/AppRoot.kt:260` | 周视图 `onOpenMeal = {}`，而整行可点（`ui/screens/MealWeekScreen.kt:167-171`），点了没反应 | 接上查看餐食，或去掉点击暗示 |
| 11 | `ui/screens/AiAdvisorScreen.kt:273-276` | 每 200 字强制滚到底，用户上滑回看会被拽回去 | 仅在接近底部时跟随 |

### P2（影响体验但有替代路径）

- **键盘遮挡**：全仓库只有 `ui/screens/AiAdvisorScreen.kt:279` 一处 `imePadding()`；`ui/screens/AiSettingsScreen.kt:139-144`、`MealConfirmScreen.kt:65`、`AdditiveLibraryScreen.kt:84-107`、`FoodStandardScreen.kt:114-160` 的输入框、搜索框、保存按钮会被键盘盖住。
- **触控区偏小**：`ui/screens/MealDayScreen.kt:579`（饮水删除 28dp）、`:609`（餐食删除 30dp）、`ui/screens/HistoryScreen.kt` 缩略图「×」、相机页补光/增强 44dp、会话「更多」32dp；`ui/theme/Dimens.kt:51` 的 `Sizes.touch = 44.dp` 本身就低于平台基线。
- **删除策略不一致**：`MealWeekScreen`、记忆、清空记录有确认框；`MealDayScreen` 的餐食/饮水（`vm/MainViewModel.kt:1332-1337`、`1596-1606`）、`HistoryScreen` 单条（`vm/MainViewModel.kt:2840-2845`）、AI 会话删除都是直接生效且无撤销。
- **遮罩不拦触摸**：`ui/AppRoot.kt:518-535` 的 `ProcessingOverlay` 只画 scrim，事件穿透到下层，识别中仍能点底栏。
- **成功与失败共用一条 Snackbar**：成功消息（「已保存餐食记录」「AI 设置已保存」）也写进 `ui.error`（`vm/MainViewModel.kt:1589/1772/1782`），与报错长得一样、同样 4 秒消失。
- **设置页静默丢改动**：`ui/screens/AiSettingsScreen.kt:95-109` 全部编辑放在 `remember` 本地状态，返回即丢；模型列表的加载/失败只渲染在下拉菜单内部（`:625-643`）。
- **搜索自动花钱**：`ui/screens/FoodStandardScreen.kt:100-108` 输入停顿 600ms 无结果就自动调 `onLookupMissing`（付费联网），用户打字中可能连续触发。
- **确认页 CTA 在列表末尾**：`ui/screens/MealConfirmScreen.kt:65`，食物多时要滚到底才看到保存；返回则直接丢弃 AI 草稿无提示。
- **相机页没真全屏**：`ui/AppRoot.kt:216` 的 `padding(inner)` 把黑底相机页限制在内容区内，工具栏固定 `top = 30.dp`（`ui/screens/ScanScreen.kt:196-201`），刘海屏/手势条上会露出主题色条。
- **深色模式下状态栏图标可能看不清**：`MainActivity.kt:22` 用 `enableEdgeToEdge()` 默认跟随系统深浅色，但 App 支持强制深色；`res/values/themes.xml:6` 还硬编码 `windowLightStatusBar=true`。
- **大字号挤压**：`ui/theme/Theme.kt:174-180` 把用户字号档位乘在系统 `fontScale` 上（1.24 × 1.3 ≈ 1.6×），而多处是固定高度（`ui/components/GradientCta.kt:42-49` 150dp、`Dimens.kt:47-58`）。
- **硬编码颜色**：`ui/ProfileIntroCard.kt:70/71/93` 直接写浅色值，深色模式下是一块亮卡；`ui/components/AppMessageHost.kt:87-89`、`ui/components/DietViews.kt:183-190` 也绕过主题。
- **无障碍为零**：`ui/` 下 0 处 `semantics`，图表（`ui/components/DietViews.kt:208-225`、`ChartBlock.kt:197-210`、`ui/screens/UsageScreen.kt:305-330`）没有文字替代，TalkBack 读不出任何数据。
- **记录页没有搜索/筛选**：`ui/screens/HistoryScreen.kt:69-73` 折叠状态还是 `remember`（非 saveable），切 tab 后回到「只展开前 2 个」。
- **咨询空态不可滚动**：`ui/screens/AiAdvisorScreen.kt:340-368` 用 `weight(1f)` 装可展开卡片，小屏或大字号下够不到底部。

### P3（打磨项）

- `ManualEntryScreen` 不可达（`ui/AppRoot.kt:342`）：本地文本解析、不依赖 AI，是 AI 不可用时唯一的兜底，现在没有入口。
- 没有触觉反馈（`ui/` 无 `performHapticFeedback`）、没有骨架屏（加载是纯文字）、没有下拉刷新、没开预测性返回（`enableOnBackInvokedCallback`）、Activity 锁竖屏。

## 四、系统性问题

1. **导航层缺失**：单值 `Screen` + 手写 `back()` 表，导致 tab 与二级页返回行为无法一致，新增页面必须改表。这是 P1-1、P1-2、P1-10 的共同根因。
2. **状态呈现没有统一组件**：只有「Snackbar + 页面里手写 Text」两种反馈，缺 Loading / Empty / Error / Success 组件，各页空态文案与重试入口形态各异。
3. **破坏性操作没有统一策略**：缺 `ConfirmDialog` / `UndoSnackbar` 两个组件和一条「删除必须可撤销或二次确认」的规范。
4. **窗口处理只在个别页面落地**：缺统一页面骨架（Scaffold + insets + imePadding + 顶栏），相机页也没真正 edge-to-edge。
5. **无障碍与触控基线缺失**：`Sizes.touch = 44.dp` 是 token 层面的定义错误，加缺图表语义组件。
6. **主题 token 收口不彻底**：品牌色同时被当作「良好」状态色（`ui/components/DietViews.kt:37-41`），状态色与品牌色混用，削弱状态语义。

## 五、改造计划

### 阶段一：修「用不下去」的（约 2–3 天）

| 项 | 内容 | 验收 |
|---|---|---|
| 导航一致 | 咨询保留底栏；`back()` 改成显式来源栈（或接 Navigation Compose） | 从结果页进 AI 设置再返回，回到原结果页；5 个 tab 各自返回一次都回到对应 tab |
| 状态兜底 | 统一 `StateView`（加载/空/失败/未配置）；AI 未配置时给「去配置 / 手动输入」；识别失败空态给重拍按钮 | 断网、未配置、识别失败三种情况下，每个页面都能一步走下去 |
| 上下文正确 | 营养结果页的 AI 解读传当前分析结果 | 扫码后点「AI 解读」，咨询正文能引用本次数值 |
| 遮挡与布局 | 页面骨架补 `imePadding` + `navigationBarsPadding`；周报卡底部留白；记录页时间单行 | 键盘弹出时保存按钮可见；周报最后一行完整可见 |
| 破坏性操作 | 抽出 `ConfirmDialog` 与 `UndoSnackbar`，餐食/饮水/单条记录/会话删除统一；`Sizes.touch` 改 48dp 并全量替换小按钮 | 每个删除入口都能撤销或需确认；可点元素命中区实测 ≥48dp |

### 阶段二：让主流程更顺（约 3–5 天）

- 饮食页重排：空态只留一个入口；有记录时 AI 点评上移，周报折进 `MEAL_WEEK` 二级页，常吃组合改成底部抽屉。
- 记录页：加结论筛选与关键词搜索；折叠状态改 `rememberSaveable`。
- 咨询页：流式滚动改为「接近底部才跟随」；空态可滚动。
- 相机页真全屏 + 按 `WindowInsets` 留白；`ProcessingOverlay` 吃掉触摸。
- 成功/失败分通道（`AppMessage` 带 tone，失败可重试）。

### 阶段三：打磨与可达（约 2–3 天）

- 统一视觉 token：`ProfileIntroCard`、分类色、语义色全部走 `extraColors`；品牌色不再当状态色。
- 大字号：叠加倍率封顶 1.3×，固定高度改 `heightIn`。
- 无障碍：图表加合并语义 + 文字摘要；所有图标按钮补 `contentDescription`。
- 平台打磨：放开旋屏、开预测性返回、关键操作加触觉反馈。
- `ManualEntryScreen` 接到「AI 不可用 / 识别失败」的空态里。

## 六、暂不做

- 不引入完整设计系统重写（现有 `Spacing / Radius / AppCard` 底子够用）。
- 不做大屏/折叠屏适配（当前锁竖屏，等主流程稳定后再评估）。
- 不改视觉风格方向（绿色系、圆角卡片保持不变），本方案只改层级、导航与状态。

## 七、验证方式

- 每个阶段结束在真机跑一遍：首页 → 拍照识别 → 结果 → AI 解读 → 返回；饮食 → 记录一餐 → 周报 → 近 7 天；记录 → 展开 → 删除；我的 → 各设置项返回。
- 深色模式、字体「特大」、系统字体 1.3× 三种设置各跑一次主流程。
- 触控区用 `uiautomator dump` 读节点 bounds 核对，不靠肉眼。

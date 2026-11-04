# AGENTS.md — NutriLens 项目知识库

给后续接手的人 / agent 看的工作手册。记录「为什么这样做」和踩过的坑，不是 API 文档。
产品说明见 `README.md`，版本与迭代记录见 `CHANGELOG.md`，历史设计文档见 `docs/`。

## 1. 项目概况

- 产品名 NutriLens（早期文档里叫 NutriScan），Android 应用，包名 `com.nutrilens.app`，`versionName 1.3.28`（versionCode 34）。
- 功能主线：拍食品包装 → 识别「营养成分表」和「配料表」→ 本地规则分析给结论 → 可选调用大模型做 AI 解读 / 健康咨询。
- 两个模块：
  - `android/engine`：纯 Kotlin JVM 库，放解析、分析、判断、定价等可单测的业务逻辑（`com.nutrilens.engine`）。
  - `android/app`：Android + Jetpack Compose 壳（`com.nutrilens.app`），相机、Room、DataStore、UI、AI 客户端。
- 仓库根目录还有 `web/`、`tests/`、`package.json`（早期 tesseract.js 原型的残留），不是当前主流程，不要照着改。

## 2. 构建与测试

```bash
cd android
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew :engine:test                      # 引擎单测（JUnit5）
./gradlew :app:testDebugUnitTest             # app 单测（JUnit4）
./gradlew :app:assembleDebug                 # 编译
./gradlew :app:assembleRelease                # 发布包
```

- **必须用 JDK 17**。系统里的 JBR 21 会失败：`engine` 模块写死 `jvmToolchain(17)`。
- 腾讯云 maven 镜像已在 `settings.gradle.kts` 配好；`local.properties` 里的 `sdk.dir` 是本机路径，已被 gitignore。
- 测试数量基线：engine 约 61+ 个（`EngineTest` / `AdditiveTest` / `RealOcrFixtureTest` / `AiLabelTextTest` / `AiPricingTest` / `LabelCheckTest`）。
- 包名区分（2026-11-03）：debug 测试包 `applicationIdSuffix = ".debug"`，包名 `com.nutrilens.app.debug`、桌面名「食鉴测试版」、versionName 带 `-debug`；release 正式包仍为 `com.nutrilens.app`（日常使用）。两者可同时安装，数据互不影响。
- **更新用户日常使用的 release 包前，必须先备份再恢复**（用户明确要求）：①在 release App 内「我的 → 备份与恢复 → 导出备份 → 全量导出」保存 zip；②安装新 release（若签名变化需先卸载）；③打开后「从备份恢复」。未备份前不要卸载或覆盖 release 包。
- **不要每次改完就打包**。用户明确要求：他说打包才打包（2026-11-02）。编译 + 单测够用就停。
- release 包需要 `keystore.properties`（不进仓库）；没有时 release 不签名。
- **发版签名必须与设备上已装 release 包一致**（2026-11-03 踩过）：日常包当前用 `~/.android/debug.keystore`（证书 SHA-256 `c39da480…`）签名；若 `android/keystore.properties` 指向别的 keystore（如 `keystore/nutrilens-release.jks`），直接 `assembleRelease` 出的 APK 会因签名不一致无法覆盖安装（只能卸载→丢数据）。发版前先用 `apksigner verify --print-certs` 对比设备包与新包指纹，不一致就用调试证书重签（`zipalign` 后再 `apksigner sign --ks ~/.android/debug.keystore`）再 `adb install -r`；同证书可增量覆盖、保留数据。

## 3. 真机调试

- 设备：Samsung SM-G975U，Android 12，分辨率 1080x2280，adb 序列号见会话里的占位符（`adb devices` 里还会出现一个离线的网络设备和一个 adb-tls 设备）。
- **一律带 `-s <序列号>`**，否则命令会打到错误设备。
- USB 连接不稳定，会中途掉线；长脚本要能续跑。装新 debug 包若签名不一致，需先卸载旧包。
- 常用坐标（1080x2280）：底部 tab 扫描 (70,2013)、咨询、添加剂、记录、设置 (759,2013)；从相册 (912,239)；扫描页快门 (540,1590)；模式按钮在快门下方「营养成分表」~(400,1805)、「配料表」~(680,1805)；结果页返回箭头 (75,187)。
- 相册选择器里的图片位置随"最新在前"变化，用前先截图确认。
- 调试日志 tag：`NutriLensLabel`、`NutriLensIngredient`、`NutriLensAI`。

## 4. 识别流水线

- **一次拍照、一次 AI 识别**：不再让用户选「营养成分表 / 配料表」，模型自行判断照片里有什么，一次返回营养表、配料表、产品名、生产厂家、执行标准、净含量、保质期、贮存条件；本地再分别跑营养规则与配料/添加剂规则，并生成「值不值得买」的综合解读（`ai/ProductRecord.kt`、`ai/ProductReview.kt`、`ui/screens/ProductResultScreen.kt`，历史记录 kind=`product`）。
- **支持多张照片**：拍摄页可连续拍多张（或从相册多次选择），缩略图可删除，点「完成，开始识别（N 张）」后一次性提交；`AiClient.recognize` 有 `List<Bitmap>` 重载，同一次请求携带多张图，提示词要求把同一包装的不同角度/面合并成一份结果，不重复列营养素或配料。餐食记录同样支持多图合并去重。
- **只有 AI 看图识别，不再内置本地 OCR**（2026-11-02 按用户要求移除，APK 从约 30MB 降到约 10MB）。拍照后把整张标签交给支持看图的模型（`LabelVision`，输出 JSON：产品名、营养行、配料原文、疑似错字），解析与校验仍在本地 `:engine` 里做。
- 未配置模型、或所选模型不支持看图时，识别入口直接提示去设置配置，不做任何降级识别。
- 数值自洽校验（`LabelCheck`）：能量 vs 宏量、子项 ≤ 母项、NRV%。出现严重矛盾时用低思考强度让 AI 复核一次，取严重问题更少的结果。
- 识别结果与重拍建议：文字太小/模糊导致读不出时，提示用户靠近、对焦、变焦或换角度重拍；拍照端提供取景框、1x/2x/3x 变焦、点按对焦、补光灯。

## 5. AI / Agent 层

- 全部提示词的索引（谁负责、在哪、输出 schema、修改约定）见 `docs/PROMPTS.md`。

- 只用一家默认：DeepSeek `deepseek-flash`（= DeepSeek-V4.1-Flash，支持看图、思考、1M 上下文），`baseUrl` `https://api.deepseek.com/v1`，OpenAI 兼容协议。其它 provider 只是预设，没有专门适配。
- `AiClient`：
  - `converse()` SSE 流式对话 + 工具循环（`web_search`、`fetch_url` + 本地工具）。
  - `recognize()` 非流式、关思考、JSON 输出，用于读标签。
  - `listModels()` 拉 `<baseUrl>/models`。
  - 用量与费用在每次调用后通过 `usageListener` 记录到 Room 表 `ai_usage`（`AiPricing` 按 DeepSeek 峰谷价估算，高峰=北京时间工作日 9–12、14–18，其余半价）。
- **提示词分层（为了命中前缀缓存，顺序不能乱）**：
  1. 静态系统提示词（`AgentPrompt.SYSTEM_PROMPT`，三类对话共用同一段，保证缓存前缀一致）。
  2. 第二条系统消息：本次能力说明 + 当前话题上下文 + 今天日期。
  3. 历史消息（`ChatContext.compact()` 已去掉思考过程、工具消息，超过 8 轮做滑动窗口）。
  - 不要在静态提示词里放日期、用户信息等每次都变的内容。
  - 思考深度（`reasoning_effort`）同一会话里保持稳定，切换会导致缓存失效。
  - 看图的图片只在首轮用户消息里带，后续轮次不要重复传。
- 回答风格（用户明确要求）：先结论，2–5 句、150 字以内；可展开的内容不要写进正文，做成追问卡片；每次回答末尾一行 `<cards>["…"]</cards>`，3–5 张，至少 1 张是对正文要点的展开；用户可多选卡片一起问。
- 本地工具（`AgentTools`）：`list_scans`（按扫描批次分组）、`get_scan`、`lookup_additive`（本地添加剂库约 75 条）、`lookup_standard`（本地食品标准库）、`save_standard`（把 AI 核对后的标准写入本地库）、`nutrient_reference`（NRV）、`save_memory`/`list_memories`/`update_memory`/`delete_memory`、`list_consults`/`get_consult`。记忆以条目 id 为准，模型可先 `list_memories` 再改/删，不必新建重复条目。
- **按用途区分温度**（2026-11-04）：`ai/AiParams.kt` 给定各用途的 temperature——识别/查证 0.0、点评与标题 0.2、标签解读在 0.2–0.4 之间夹取、通用咨询 0.5–1.0，其余沿用设置值。新增用途时先在此决定温度，不要在调用处写死。
- **按用途裁剪工具（2026-11-04）**：`AgentTools.namesFor(purpose)` 决定该用途可用的工具，`AiClient.converse` 用 `specsFor(purpose)` 只把需要的工具定义放进请求，减少无关工具占用的输入 token；`handles(purpose, name)` 才执行。映射：营养咨询=nutrient_reference/list_scans/get_scan/save_memory/list_memories；配料咨询=lookup_additive/lookup_standard/save_standard/get_scan/save_memory/list_memories；通用咨询=咨询历史+扫描+添加剂+食品标准+save_standard+营养素+记忆；`ask_user_question` 仅咨询类用途附加。未列出的用途回退全量，保证不退化。
- 资料只认权威：提示词要求引用梅奥诊所、默沙东诊疗手册、WHO、NHS、CDC、FDA、EFSA 及国内卫健委/中国营养学会，搜索时用 `site:` 限定，不采信自媒体/电商/论坛；渲染层 `stripHtml()` 会清掉模型偶尔带出的 `<table>` 等 HTML。
- 回答表达：平实中立、少堆单位，必要时用日常类比（两块方糖、一碗米饭）帮助理解；不要 Markdown 表格。语气不是写死的，设置里可选「回答风格/人格」：平实中立（默认）/亲切耐心/严谨专业/简洁直接，由 `AgentPrompt.styleRule()` 注入。
- 思考过程默认**不展示**（`AiSettings.showThinking = false`），思考本身照常进行（`thinking` 默认 low）；用户可在设置里打开「显示思考过程」。
- 咨询支持附图：输入框左侧图片按钮走系统相册，VM 复制到 `cacheDir/consult/` 后随下一条消息作为 `imagePath` 发送。
- 咨询历史（2026-11-03 新增）：GENERAL 话题下的对话按会话持久化到 Room 表 `consult_session`（`ai/ConsultChatCodec.kt` 只存 role/content/图片路径/cards/sources，hidden 消息不落盘；`persistConsult()` 用 Mutex 串行，标题取首问前 24 字，新会话在第一次发问时创建）。咨询页右上角菜单打开侧边栏 `ConsultHistorySheet`，按 今天/昨天/近7天/更早 分组，可新建/切换/删除会话。
- 咨询摘要给模型引用：`ai/ConsultDigest.kt` 把会话压成一行摘要（编号/时间/标题），`launchAi` 首次注入 system 消息（≤8 条）；模型可用工具 `list_consults` 看列表、`get_consult` 拉某段问答要点（`AgentTools`，读 `ConsultDigest.detail` 的问答对），全程本地计算。
- 营养判定只看**绝对含量 + 食材性质**，不拿供能比当好坏依据（供能比只作结构参考，永远不给 WARN/BAD）：
  - 天然食材识别（`Analyzer.naturalFoods()`，从配料原文匹配坚果籽类/乳制品/可可制品/蛋类/肉蛋水产/豆类/谷物薯类/果蔬）：这类食物能量、脂肪、饱和脂肪偏高属正常，降级为 info 并说明原因（坚果、黑巧、全脂奶不该被冤枉）。
  - 加工油脂（配料含植脂末/代可可脂/起酥油/人造奶油/氢化）才给 warn。
  - 钠 ≥1000mg bad、≥600mg warn；糖 ≥22.5g warn、10–22.5g info；反式脂肪 >0.3g bad；能量 ≥2000kJ 只作 info。
  - 结论分档：bad「有需要特别注意的地方」/ ≥2 项 warn「适量就好」/ 1 项 warn「大体可以」/ 无「比较均衡」。
- `AiSettingsScreen` 的 API Key 输入框带「小眼睛」可切换明文/掩码（`showApiKey` 本地状态，不落盘）。
- 安全与合规：API Key 只存本机（DataStore），只发往所配置的服务商；绝不写进代码或日志。不做疾病诊断，不给药物/剂量。

## 6. 数据与存储

- 不再使用 `fallbackToDestructiveMigration()`：迁移漏写会直接抛异常而不是静默清库（2026-11-02 按用户要求移除）。
- Room `AppDatabase` 当前 **version 12**，迁移链：1→2 加 `imagePath`；2→3 加 `kind`/`subtitle`；3→4 建 `ai_usage` 表；4→5 建 `memory` 表（`id/category/content/source/firstSeenAt/lastSeenAt/mentions/status`）；5→6 建 `meal` 表（餐次、时间、图片路径、食物项 JSON、本地营养估算、来源、创建时间）；6→7 建 `consult_session` 表（`id/title/messagesJson/createdAt/updatedAt`）；7→8 建 `water_log` 表（`id/at/ml`，饮水轻量记录）；8→9 给 `history` 加 `isSample`（区分新用户预置示例与真实记录）；9→10 建 `custom_food` 表（AI 查证补充的食物，字段含 `normalizedName` 唯一索引与每 100g 营养）；10→11 给 `consult_session` 加 `pinned`（置顶）；11→12 建 `custom_standard` 表（AI 补充的食品标准）。改表必须补迁移，别再退回 `fallbackToDestructiveMigration` 依赖。
- 表：`history`（每次标签识别：标题、原文、结论、关键数值、图片路径、kind、subtitle）、`ai_usage`（每次 AI 调用：用途、模型、tokens、费用、耗时、成功与否）、`meal`（餐食记录及确认后的估算）。
- 图片：`filesDir/scans/scan_<ts>.jpg`（标签历史 JPEG 92）；`filesDir/meals/meal_<ts>.jpg`（餐食记录）。删除餐食记录时同步删餐食图片。
- 设置：DataStore Preferences（`SettingsRepository`），键包括 provider/baseUrl/apiKey/model/temperature/maxTokens/thinking/webSearch/aiRecognition/customPrompt。
- 扫描批次分组：`ScanSessions`，45 分钟间隔或跨天即分新组，用于历史页折叠和「AI 点评这组」。

## 6.1 备份与恢复（2026-11-02 新增）

- 入口：「我的 → 备份与恢复」。`data/Backup.kt` 把标签记录、餐食记录、咨询会话、饮水记录、记忆、标签/餐食照片、AI/外观设置打包成 zip（`backup.json` + `images/`）。**默认直接保存到系统「下载/NutriLens」**（Android 10+ 用 MediaStore，无需存储权限；更早版本退回应用专属外部目录），不弹位置选择；需要自选位置时点「另存为…」（系统文件选择器）。导入为「追加」语义，不删除现有数据，重复导入会产生重复记录。
- **API Key 默认不写入备份**（备份文件可能被转发或存云盘）；导入时若备份里没有 Key，保留本机已配置的 Key。为防止本机凭证被发送到备份指定的服务端，导入不会更改当前 `baseUrl`，备份内的 API Key 也只在服务地址一致时恢复。
- 增量备份：`Backup.export(..., since)` 打包 `since` 之后新增的标签/餐食记录，咨询会话（按 `updatedAt` 判断）、饮水记录（按 `at` 判断）并包含自上次备份以来新建或更新的活动记忆（按 `max(firstSeenAt,lastSeenAt)` 判断）；界面「仅导出新增」按钮生成 `nutrilens-增量-yyyyMMdd-HHmm.zip`；打开保存位置前先用 `prepareExport()` 判断有无新增，没有就提示并跳过，避免系统文件选择器建出空文件。上次备份时间存 `last_backup_at`。
- 导入限制：归档文件最多 50 MB、单个图片条目最多 48 MB、其他解压条目最多 20 MB、最多 2000 个条目、解压总量最多 64 MB；超限时拒绝导入并提示原因。
- 每周提醒：`maybePromptBackup()` 在应用回到前台时检查标签、餐食和活动记忆；距上次备份（或最近一条记录）超过 7 天且 7 天内没提醒过（`backup_prompted_at`）就 Toast 提示去导出增量备份。
- 卸载提醒：Android 无法拦截或监听自身被卸载（卸载前应用收不到任何回调），因此做不到「卸载前弹窗」。替代做法是在「我的」页固定提示「卸载或换机前请先导出备份」，并提供一键导出入口。

## 7. UI

- Compose + Material3，`AppRoot` 管 `Screen` 枚举导航（HOME/HISTORY/CONSULT/SETTINGS/SCAN/RESULT/MANUAL/ABOUT/AI/INGREDIENT_RESULT/ADDITIVES/USAGE/MEMORY/AI_SETTINGS/APPEARANCE），`MainViewModel.back()` 统一处理系统返回键（`BackHandler`）。
- 信息架构（2026-11-02 重构，餐食记录后）：底部 5 tab = 首页 / 记录 / 饮食 / 咨询 / 我的。首页 `HomeScreen` 聚合包装食品拍照识别大按钮、健康咨询/添加剂百科快捷入口、「今日饮食」摘要卡（能量进度 + 餐数 + 本地规则提示，点击进「饮食」tab）、最近记录；「饮食」`MealDayScreen` 提供当日餐食拍照、确认、时间线；设置收进「我的」`ProfileScreen` 枢纽，拆成 AI 设置 `AiSettingsScreen`、外观 `AppearanceScreen`、我的记忆、AI 用量、关于等子页；添加剂库不再占 tab，从首页工具与配料结果进入。
- 拍照入口为首页「拍照识别」按钮，进入扫描页后自动开启相机（`ScanScreen` 内 `LaunchedEffect` 自动开/申请权限），无需再点一次开启按钮。
- 设计系统（`ui/theme/`）：`Color.kt` 令牌色板（主色 BrandGreen700=#0E7C6B，语义色 success/warning/danger/info + 深色暗色面板）、`Type.kt` 自定义完整字阶、`Dimens.kt` 间距 Spacing / 圆角 Radius / 尺寸 Sizes、`Theme.kt` `NutriLensTheme(themeMode, fontSize)` 支持跟随系统/浅色/深色与四档字号。共享组件在 `ui/components/Components.kt`（AppCard / StatusBadge / SegmentedControl / AppTopBar / SettingRow / EmptyState 等）。新页面一律用这些令牌与组件，不再直接写死颜色/圆角/间距；禁止再用旧色常量（Teal700/Muted/BgColor/Surf/CardBorder 等，已作废弃别名保留）。设计规范见 `docs/UI_REDESIGN.md`。
- 全局轻提示统一走 `vm/AppMessage.kt`（`AppMessageTone` 四级：信息/成功/警告/错误）+ `ui/components/AppMessageHost.kt`（浮层，不参与布局，出现/消失不推动内容），由 `AppRoot` 的 `Scaffold.snackbarHost` 渲染；页面内不要再内嵌顶端提示条，也不要用 `Toast`。
- 中文界面；文案简洁、有主次（小字 eyebrow + 主标题 + 副文案，避免长段落堆砌）。
- 结果页必须显示原始图片（用户要求），并标注来源「由 AI 看图识别」。

## 8. 工程约定

- 注释、文档、提交信息用**中性技术表述**，不出现对抗性词汇。
- 提交前必须跑 `:engine:test` 和 `:app:testDebugUnitTest`；提交信息写清「为什么改」。
- `git push`、装包、打包等对外动作先征得用户同意。
- 密钥（API Key、keystore 密码）不进仓库；查询密钥时不要把值打印出来。
- 多 agent 并行时按文件划分职责，避免同时改同一文件；子 agent 完成后由 lead 检查 diff、跑测试再提交。

## 9. 已知问题 / 待办

- 设置页只改 Base URL 不换 provider 时，模型下拉列表不会自动刷新，要手动点「刷新列表」。
- `/models` 返回的 `input_modalities` 能更准判断是否支持看图，目前仍按模型名规则判断。
- 思考深度默认「高」，首次解读约 30–45 秒；可考虑默认「低」减半耗时（待用户决定）。
- 记忆功能已实现（2026-11-02）：引擎侧 `engine/Memory.kt`（`MemoryCategory`/`MemoryEntry`/`MemoryRules`/`MemoryDigest`），数据侧 `data/MemoryEntity`+`MemoryDao`+`MemoryRepository`（房间表 `memory`），界面 `ui/screens/MemoryScreen.kt`，入口在「我的 → 我的记忆」。模型通过工具 `save_memory`/`list_memories` 写入与查询，界面弹 5 秒可撤销的确认卡片；扫描结果页用 `MemoryRules` 在本地生成提醒（`ui/MemoryAlertCard.kt`）。详见第 10 节。

## 10. 记忆功能（已实现，2026-11-02）

用户诉求：作为健康 agent 要了解用户、有记忆，能定时整理更新，用户可查看修改，每条记忆带时间。

记忆分类：**个人信息**（年龄、性别、身高体重、职业、地区、家庭构成，2026-11-02 新增）、健康状况（疾病/忌口）、饮食目标（减脂/备孕/增肌）、反复问过的知识、过敏与不耐受、身体阶段（孕期/哺乳期）、饮食限制与口味、饮食记录（按周汇总）、家人信息。

个人信息（`MemoryCategory.PROFILE`）的约定：模型只在用户明确说出时记录，一条一个事实（「35 岁」「男性」「身高 175cm，体重 78kg」），有新值以新值为准；描述必须中性客观，不写评价、不贴标签、不做外貌评判、不含歧视性表述；已记录过的年龄/性别不要再问；该分类与健康状况、过敏、身体阶段一样**永不自动归档**。

已确认的规则：
- 数据**全部存本地**（新增本地记忆表，字段：分类、内容、来源、首次时间、最近提及时间、次数、状态）。
- 不做疾病诊断。
- 首次使用弹窗询问并说明，文案简洁易懂。
- 新增记忆要询问用户确认后写入；若 5 秒无操作则默认记住（小定时）。
- 提供「我的记忆」页面，可按分类/时间查看、编辑、删除。
- 隐私说明要写清楚：记忆只存本机；咨询内容会发给所配置的 AI 服务商，App 本地不另存对话内容。
- 模型在对话中可调用工具写入记忆，界面显示「已记住：…」小卡片，可撤销。
- 自动整理（2026-11-02 已实现）：引擎 `engine/MemoryConsolidator.kt` 为纯函数，输入 `MemoryRecord` 列表与当前时间，输出 `Plan{merges, archiveIds, conflictNotes}`。规则：同分类完全重复或包含关系合并（mentions 相加、内容取最长）、`mentions<=1` 且超过 90 天未再提的归档（健康状况/过敏/身体阶段三类永不归档）、同分类内「吃素 / 不吃素」这类肯定-否定短语标注「与记忆…说法相反，请确认」。应用侧 `MemoryRepository.consolidate(now)` 落库，`MainViewModel.maybeTidyMemories()` 在应用回到前台时触发、最多每 6 小时一次（`TIDY_MIN_INTERVAL_MS`），「我的记忆」页有「立即整理」手动入口，页顶显示上次整理结果。整理全程本地完成、不联网。

## 11. 相机与功耗（2026-11-02）

- 扫描页相机**默认自动开启**：拍照入口是首页「拍照识别」按钮，进入即申请权限并开启相机（`ScanScreen` 内 `LaunchedEffect(Unit)`）。权限被拒时显示「相机未开启」面板与「开启相机拍照」按钮兜底。界面按原生相机排布：顶部左侧关闭(X)、右侧相册，底部变焦(1x/2x/3x)+补光、居中大快门；「扫条码」模式 UI 已实现但默认隐藏（`SHOW_BARCODE_TAB=false`）。
- **30 秒无操作自动关相机**（`ScanScreen` 里 `idleTick` + `LaunchedEffect(cameraOn, idleTick)`），命中后 Toast 提示并回到「相机未开启」面板。
- `CameraCaptureController.release()` 必须 `provider.unbindAll()`：只把 `camera` 置空不会停止预览取流，用例绑在 Activity 生命周期上，离开页面会继续出帧（实测相机 HAL 28% CPU + 传感器 16%，手机发烫）。

## 12. 结构化提问工具 ask_user_question（已实现，2026-11-02）

模型需要了解用户情况（年龄阶段、活动量、饮食目标、忌口程度、一顿吃多少）才能给出准确建议时，调用工具 `ask_user_question` 一次提出 1–3 个问题，界面在对话流里内联渲染成卡片，不弹窗：

- 单选：整行选项（圆形勾选）；多选：可换行标签；滑块：带单位与刻度吸附。
- 问题多时一步一题（进度 1/3、上一个/下一个、末步提交），不要一次平铺；单问题直接平铺。
- 用户点「提交」后，答案以文字工具结果回传（`ask_user_question` 的 content 为「问：…\n答：…」），模型继续本轮回答；点「跳过」回传「用户没有回答这个提问，请按已有信息继续」。
- 实现：`ai/AskQuestion.kt`（`AskQuestion`/`AskRequest`/`AskQuestions.parse|answerJson|SPEC`，内置 `MiniJson` 极简解析，单测不依赖 org.json）、`AiClient.converse` 返回 `ConverseResult(messages, ask)` 并在遇到该工具时中断等待、`vm/MainViewModel.submitAskAnswers/skipAsk`（用 `launchAi(t, replayOverride)` 续跑）、`ui/AskQuestionCard.kt`、`ui/screens/AiAdvisorScreen.kt` 渲染 `ai.pendingAsk`。
- 输入框始终保留：用户可以直接打字作答。组件只是输入方式，最终都转成文字给模型：选项答案走 `answerText`（「问：…\n答：…」），打字答案走 `freeAnswerText`，两者对模型没有区别，不做额外说明。
- 作答后会话里留一行工具记录，**问题与答案都要有**（`AskQuestions.summary`/`typedSummary`，如「问答：减脂节奏=温和减脂 · 活动量=久坐为主」「问答：目标、活动量 → 已跳过」），与读取记忆等工具一致。
- 咨询页开场问题（空态三张卡片，1.3.27）：优先由 `ai/ConsultStarterAi.kt` 根据最近扫描（过滤「营养成分表」等非食品标题）、当天餐食、记忆、最近咨询与当前时段总结生成；失败或未配置 AI 时回落 `vm/ConsultStarters.kt` 本地模板。打开咨询空态 / 新建会话时触发 `refreshConsultStarters`。
- 回答语言：设置里可选「跟随系统（默认）/中文/English」(`AiSettings.language`、`KEY_AI_LANGUAGE`)，由 `AgentPrompt.languageRule()` 注入；回答正文与追问卡片用同一种语言。
- 注意：模型同一轮可能同时调用其他工具，必须先执行其余工具，再为提问工具保留未回传状态，否则 DeepSeek 返回 HTTP 400（assistant tool_calls 必须被每条 tool_call_id 的 tool 消息应答）。
- 分步作答：一个问题时平铺，多个问题改成一步一题（进度 N/M + 上一个/下一个，末步提交）。
- 跳过提醒：普通问题跳过最多提醒 3 次（`MAX_ASK_NUDGES`），回答末尾一句话带过；`important=true` 的问题（年龄、性别、过敏、疾病等关键信息）最多提醒 5 次（`MAX_IMPORTANT_NUDGES`），要求放在正文之前单独一行、语气可以坚定。提醒由 `skippedNote()` 注入 system 消息实现。

## 12.1 新用户预置示例（2026-11-03）

- 首次打开且 `history` 为空时，`MainViewModel.seedSampleRecordsIfNeeded()` 用 assets 里 3 张自绘标签图（`android/app/src/main/assets/samples/label_nuts.jpg`、`label_milk.jpg`、`ingredient_chips.jpg`，由 `vm/LabelSamples.kt` 描述文本）播入 3 条 `HistoryEntity`：每日坚果（营养成分表）、全脂纯牛奶（营养成分表）、香辣味薯片（配料表）。
- 结论随包固化：`LabelSamples` 里直接写好结论级别/标题/摘要与列表数值（不每次现算），`seedSampleRecordsIfNeeded()` 依样落库；有单测断言固化结论与当前引擎一致，防止引擎更新后过期。图片用 `scanImages.saveForHistory` 存到 `filesDir/scans`。
- 只播一次：标记文件 `filesDir/sample_records_seeded`；若已有历史记录也会写标记并跳过。因此老用户不会被打扰，用户清空记录后也不会再补。
- 示例记录带 `isSample=1` 标记：首页「最近记录」与「记录」页在存在真实记录时不展示示例（`MainViewModel.historyForDisplay`）；旧版本已播入、未打标记的示例会按「标题+原文完全一致」在启动时补标记（`markLegacySamples`），避免示例挤占最近记录。
- 咨询页开场问题（`AppRoot.CONSULT_STARTERS`）同步为 3 条更具体的提问。
- 设备验证提示：读设备库必须同时拉 `databases/nutrilens.db` + `-wal` + `-shm`，否则 WAL 未 checkpoint 会读到 0 条。

## 13. 拍照记餐（2026-11-03 已实现核心闭环）

- 咨询回答支持简单图表：模型可在正文用 `<chart>{json}</chart>` 输出柱状/进度/占比环，界面 `ui/components/ChartBlock.kt` 解析并用 Compose 绘制（`bars`/`progress`/`donut`/`line` 折线趋势/`stacked` 堆叠构成，可带 title/unit/color）；解析失败显示「图表暂时无法显示」。格式说明在 `AgentPrompt` 的「简单图表（可选）」段，数据须来自已知记录或工具结果，一次最多 1 个图表。`RichAnswer` 统一分词渲染 `<chart>/<table>/<sources>/<badge>`：小对比表（≤4 列 ≤8 行）、可折叠的参考来源（点击系统浏览器打开，只收 http(s)）、结论徽章（success/info/warn/danger），解析与限额见 `ui/components/RichBlocks.kt`（有单测）。
- 首页「今日饮食」摘要卡读取当天 `mealsToday` 与 `mealTarget`，用 `MealDayStats` 生成提示（钠偏高/蔬菜偏少/蛋白质偏少），点击跳到饮食 tab。

- 底部「饮食」页完成当天闭环：相机/相册 → `MealVision` 只识别食物名称、标准名候选、份量档位、置信度、配料与依据（提示词明确禁止生成营养数值）→ 用户确认/移除/搜索本地库 → `MealLog` 按份量计算 → Room `meal` 表保存 → 当日时间线与总能量显示。
- 本地食物库为手工整理的 332 条食材/菜品（13 个分类：家常菜、主食面点、早餐、汤羹、肉蛋水产、蔬菜菌菇、水果、豆制品乳品、坚果零食、饮品、快餐外卖等），每 100g 估算值与中份参考量仅用于粗略记录；数值为估算，未逐条核对《中国食物成分表》等权威来源。照片无法精确推算克数，低置信或库外项需用户确认。页面注明个人资料不完整时使用通用成人参考目标，结果仅供参考、不构成医疗或营养建议。
- 已保存的一餐可再编辑：时间线打开详情 →「编辑这一餐」复用确认页（`MainViewModel.editMeal` 解析 `itemsJson` 回填 `MealDraft.editingMealId`，改份量/增删后 `MealDao.update` 覆盖原记录并触发点评重算）。
- 餐食记录及照片纳入完整/增量备份与追加式恢复；默认不导出 API Key。备份 ZIP 的图片仍放在 `images/` 目录，餐食记录引用其文件名。
- AI 点评：保存餐食后自动生成单餐点评，饮食页根据当日记录生成总结；只向所配置的 AI 服务商发送已确认食物名称/份量与本地估算营养，不发送照片。点评以签名缓存到本机 `filesDir/meal_reviews/`（纯文本缓存文件），输入变化则重算；点评可再生成，不进入备份。文本点评使用非流式 `AiClient.completeText()`，关闭思考且不启用工具调用。模型提示词要求温和简短、不诊断、不提供药物/剂量，并明确数值是估算。未配置 AI 时显示配置提示；网络失败可重试。
- 饮食页结构（自上而下）：今日概览卡（能量进度 + 蛋白质/蔬菜/钠三指标，当天有饮水时在卡内显示一行「饮水约 X ml」）→「拍照记录一餐」→「常吃组合」（同餐次同组食物出现 ≥2 次才显示，点「再记一次」开草稿进确认页）→「今天吃了什么」时间线 →「AI 今日点评」→「近 7 天趋势」（可点进周视图，按天展开当天餐食，可编辑/删除）；整页 `verticalScroll`。
- 饮水记录（2026-11-03）：**不设单独入口，走拍照识别**——拍照记录一餐时若识别出是水（矿泉水/纯净水/饮用水/天然水/苏打水/气泡水/凉白开等，`vm/WaterIntake.kt` 判定），直接写 `water_log` 表（`id/at/ml`）而不进食物确认页；瓶装水若瓶身容量可读（如 500ml/1.5L，`MealVision` 的 `volume_ml` 字段）按该容量记，读不到就用记住的杯子容量 `water_cup_ml`（默认 250ml），不打断用户询问。饮水不参与热量统计；当天毫升并入 `MealDigest` 供咨询 AI 复核；饮食页概览卡只显示当天饮水一行。
- 用餐时间可改：确认页「用餐时间（拍照时间未必是实际用餐时间）」可弹时间选择器（`MainViewModel.setMealTime`）；AI 点评会留意用餐时间，明显不规律时温和提醒，用户改过的时间不做质疑。
- 餐食摘要注入咨询：`vm/MealDigest.kt` 把当天餐食与饮水汇总成一段文字（餐数、总热量/目标、蛋白/脂肪/碳水/钠、主要食物名、饮水毫升），在咨询对话的第二条 system 消息里以「【今日饮食】」注入；只做本地汇总，不发送照片。
- 营养达成与供能比：饮食页显示蛋白质/蔬菜/钠三条达成进度（蔬菜参考 300g、钠上限 2000mg，超标标红），每餐详情显示蛋白/脂肪/碳水供能比（4/9/4 换算）。计算集中在 `vm/MealDayStats.kt`（纯函数，有单测）。
- 忌口/过敏提醒：确认页与详情读取用户记忆中的「过敏与不耐受 / 饮食限制与口味」条目，命中食物名（或素食记忆命中肉蛋水产类）时标红提示，纯本地规则不联网；实现见 `vm/AllergyAdvisor.kt`（有单测，宁可少报避免误报）。
- 常吃快选与份量语义：确认页「常吃」区按历史记录出现频次给出可一键添加的食物（`vm/MealFrequentFoods.kt` 纯函数，有单测）；份量档位对主食面点显示「半碗/一碗/一碗半」，其他食物显示「少/适中/多」，并在档位下标注约多少克。
- 明确重量与碗量估算（2026-11-04）：手动/拍照记录时，描述里出现「5g / 200ml / 一小包 25 克」等数字+单位，`MealVision` 会换算成克填进 `grams`；只说「小半碗 / 一个鸡蛋」时按常识估算克数。`MealFoodEntry.grams` 优先于份量档位（`MealLog.nutritionFor(food, portion, grams)`），确认页显示实际克数；用户改档位即清空克数覆盖。`itemsJson` 同时写 `grams`（有效克数）与 `gramsOverride`（仅覆盖时非空），旧记录兼容。
- 周视图与本地洞察：饮食页「近 7 天」展示每日能量柱状与本地规则提示（记录天数、平均能量/蛋白质是否偏离目标、钠偏高天数），点开进入 `MealWeekScreen` 按天展开当天餐食；常吃组合由 `vm/MealCombos.kt` 按「餐次+食物集合」聚合（≥2 次才显示）；均纯本地计算不联网（有单测）。
- 本地库没有的食物（2026-11-04）：识别结果里未匹配到内置/补充库的食物，确认页会自动让模型查证（`ai/FoodLookup.kt`，用途 `AiPurpose.LOOKUP_FOOD`，该用途只挂联网检索工具，不挂本地工具），把每 100g 营养估算写入 `custom_food` 表并自动加入当前草稿（份额取中份，用户可改），随后从「未匹配」列表移除。写入前按规范化名称去重；补充食物直接并入本地库参与搜索与匹配（不单列管理入口），全部存于 `custom_food` 表。查证失败或未配置 AI 时保留在未匹配列表，可手动搜索添加。运行期总目录用 `vm/MealCatalog.kt`（内置 + custom_food 内存并集），让统计/解码等纯函数也能解析补充食物。
- 条码扫描（1.3.26 实现，1.3.27 起入口默认隐藏）：底层仍是拍照识别页切「扫条码」→ CameraX ImageAnalysis + ML Kit（EAN-13/8、UPC-A/E、Code128）→ `OpenFoodFacts.lookup` → 同一 `PRODUCT_RESULT` 页；`ScanScreen.SHOW_BARCODE_TAB=false` 暂不展示入口（国内商品在公开库覆盖不足），有国内数据源后再放开。依赖 `com.google.mlkit:barcode-scanning:17.3.0`。
- 暂未实现：参照物提示、餐食摘要写入记忆。多图已支持（见 §4）；周视图与常吃组合已实现（1.3.25）。研究与方案仍见 `docs/MEAL_LOG_RESEARCH.md`。

## 14. 食品标准百科（2026-11-04）

- 数据在 engine：`FoodStandards.kt`（`data class FoodStandard` + `object FoodStandardLibrary`：`normalize`/`extractCodes`/`byCode`/`matchLabel`/`search`/`enterpriseNote`）与 `FoodStandardsData.kt` 汇总四个分组文件（General/Condiment/Staple/Drink），去重后共 52 条（分组间有交叉引用，`FoodStandardsData.all` 按标准号去重）。
- `CODE_REGEX` 必须声明在 `entries` 之前：数据去重会调用 `normalize()`，顺序反了会在类初始化时空指针（2026-11-04 踩过）。
- 内容口径：讲区别和怎么挑，不打分、不评价品牌；年份或条款没核实的写进 `pending`，界面显示「待核对」。版本号按公开目录核对过（截至 2026-09 的食品伙伴网目录）；标准全文（条款与限值）目前拿不到。页面顶部说明已精简为「对照包装上的标准号查看要求。GB 强制，GB/T 推荐；条款以标准原文为准。」（1.3.28）。`keyPoints` 要写具体限值或条件（如「蛋白质 ≥2.9 g/100g」「亚硝酸盐残留 ≤30 mg/kg」），不要只写「应符合标准要求」这类空话。
- AI 自动补充（1.3.27）：`custom_standard` 表存 AI 联网核对后的细分标准（如 GB/T 19266 五常大米），启动时并入 `FoodStandardLibrary.setExtras`，`standardExtrasVersion` 递增驱动百科页刷新，界面标「AI 补充」。入口：①百科空搜自动触发 `lookupMissingStandard`（`ai/StandardLookup.kt`，用途 `LOOKUP_STANDARD`）；②结果页点未知标准号进百科时自动查；③咨询里模型用工具 `save_standard` 写入（校验标准号，同号覆盖）。限值不确定写 `pending`，不编造。搜索/补库过程中只显示匹配项与 Loading，不铺整库无关条目（1.3.28）。
- 识别核对：产品标注执行标准时，`ProductReview` 会要求模型对照【标准要点】判断类型与指标是否相符；明显不符时只提示「可能不符，建议核实」，不断言违法或造假。
- **待办（2026-11-04 暂缓）标准条款与限值逐条核对**：52 条的版本号、现行状态已对照公开目录核对；条款数值尚未核对。阻塞原因：①`openstd.samr.gov.cn` 不收录食品安全国家标准；②食品伙伴网只有元数据，正文需登录/下载，预览页请求超时；③联网搜索工具 `web_search` 返回 HTTP 401（endpoint `https://api.deepseek.com/anthropic/v1/messages`），无法换源检索。后续可选路径：走标准出版社或伙伴网会员拿到全文后逐条替换 `keyPoints` 里的限值并清掉 `pending`；在此之前页面保留「条款以标准原文为准」的说明，不要把未核实数值表述为已核实。
- 入口：首页「食品标准百科」；扫描结果页执行标准号可点击（`MainViewModel.openFoodStandards(code)`，返回到来源页）；AI 工具 `lookup_standard`；`ProductReview.userText` 注入匹配到的【标准要点】。

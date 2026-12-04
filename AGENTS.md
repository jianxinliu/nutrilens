# AGENTS.md — NutriLens 项目知识库

给后续接手的人 / agent 看的工作手册。记录「为什么这样做」和踩过的坑，不是 API 文档。
产品说明见 `README.md`，版本与迭代记录见 `CHANGELOG.md`，历史设计文档见 `docs/`。

## 1. 项目概况

- 产品名 NutriLens（早期文档里叫 NutriScan），Android 应用，包名 `com.nutrilens.app`，`versionName 1.3.36`（versionCode 42）。
- 功能主线：拍食品包装 → 识别「营养成分表」和「配料表」→ 本地规则分析给结论 → 可选调用大模型做 AI 解读 / 健康咨询。
- 两个模块：
  - `android/engine`：纯 Kotlin JVM 库，放解析、分析、判断、定价等可单测的业务逻辑（`com.nutrilens.engine`）。
  - `android/app`：Android + Jetpack Compose 壳（`com.nutrilens.app`），相机、Room、DataStore、UI、AI 客户端。
- 仓库只保留 Android 工程与文档。早期 tesseract.js 网页原型（`web/`、`tests/`、根 `package.json`、`eng.traineddata`）已于 2026-11-09 删除，需要时从 git 历史取，不要恢复成主流程。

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
- **私用 AI Key（编译期注入）**：在 `android/dev.properties`（已 gitignore）分别写 `devAiKey=...`（debug 测试包）与 `prodJxKey=...`（本机小米日常 release）。`app/build.gradle.kts` 按 buildType 打进 `BuildConfig.DEV_AI_KEY`。启动时 `NutriLensApp.seedBakedAiKey()` **仅当未配置或 Key 为空** 才写入 DeepSeek + `deepseek-flash`；已有有效配置不覆盖。Key 会嵌入 APK，只适合私用分发，勿公开上传带 Key 的包。缺对应键时行为与「未配置 AI」相同。
- **更新用户日常使用的 release 包前，必须先备份再恢复**（用户明确要求）：①在 release App 内「我的 → 备份与恢复 → 导出备份 → 全量导出」保存 zip；②安装新 release（若签名变化需先卸载）；③打开后「从备份恢复」。未备份前不要卸载或覆盖 release 包。
- **不要每次改完就打包**。用户明确要求：他说打包才打包（2026-11-02）。编译 + 单测够用就停。
- release 包需要 `keystore.properties`（不进仓库）；没有时 release 不签名。
- **发版签名必须与设备上已装 release 包一致**（2026-11-03 踩过）：日常包当前用 `~/.android/debug.keystore`（证书 SHA-256 `c39da480…`）签名；若 `android/keystore.properties` 指向别的 keystore（如 `keystore/nutrilens-release.jks`），直接 `assembleRelease` 出的 APK 会因签名不一致无法覆盖安装（只能卸载→丢数据）。发版前先用 `apksigner verify --print-certs` 对比设备包与新包指纹，不一致就用调试证书重签（`zipalign` 后再 `apksigner sign --ks ~/.android/debug.keystore`）再 `adb install -r`；同证书可增量覆盖、保留数据。
- 2026-12-04 核对（发 1.3.42 时）：设备上的正式包与按 `android/keystore.properties` 签出的 `assembleRelease` 产物证书相同（CN=NutriLens，SHA-256 `e187aad4…`），不需要重签，`adb install -r` 直接覆盖并保留了数据。上一条里「日常包当前用调试证书」已不是现状，仍以发版前比对指纹为准。

## 3. 真机调试

- 设备：Samsung SM-G975U，Android 12，分辨率 1080x2280，adb 序列号见会话里的占位符（`adb devices` 里还会出现一个离线的网络设备和一个 adb-tls 设备）。
- **一律带 `-s <序列号>`**，否则命令会打到错误设备。
- USB 连接不稳定，会中途掉线；长脚本要能续跑。装新 debug 包若签名不一致，需先卸载旧包。
- 常用坐标（1080x2280）：底部 tab 扫描 (70,2013)、咨询、添加剂、记录、设置 (759,2013)；从相册 (912,239)；扫描页快门 (540,1590)；模式按钮在快门下方「营养成分表」~(400,1805)、「配料表」~(680,1805)；结果页返回箭头 (75,187)。
- 相册选择器里的图片位置随"最新在前"变化，用前先截图确认。
- 调试日志 tag：`NutriLensLabel`、`NutriLensIngredient`、`NutriLensAI`。

## 4. 识别流水线

- **一次拍照、一次 AI 识别**：不再让用户选「营养成分表 / 配料表」，模型自行判断照片里有什么，一次返回营养表、配料表、产品名、生产厂家、执行标准、净含量、保质期、贮存条件；本地再分别跑营养规则与配料/添加剂规则，并生成「值不值得买」的综合解读（`ai/ProductRecord.kt`、`ai/ProductReview.kt`、`ui/screens/ProductResultScreen.kt`，历史记录 kind=`product`）。解读写进 `ProductRecord.review` 并回写 `history.rawText`；从记录再次打开时直接显示，不重复请求（旧记录无该字段时仍会补生成一次）。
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
  2. 动态系统消息（相对稳定）：能力说明 + MemoryDigest / MealDigest / ConsultDigest + 话题上下文 + 今天日期。
  3. 历史消息（`ChatContext.compact()`：去掉思考/工具消息；超过 8 轮保留首轮+最近 5 轮，其余压成确定性「问→答」摘要；强事实词 `PRIORITY_KEYWORDS` 优先且从新到旧填充）。
  4. 每轮会变的尾注（单独一条 system，**必须放在 compact(history) 之后**）：`SessionStatus.note()` + `SessionCostGuard` 降级说明——放在历史前会打坏前缀缓存。
  - 不要在静态提示词里放日期、用户信息等每次都变的内容。
  - 思考深度（`reasoning_effort`）同一会话里保持稳定，切换会导致缓存失效。
  - 看图的图片只在首轮用户消息里带，后续轮次不要重复传。
- **上下文管理补充（2026-11-06，agent 层、无产品 UI）**：
  - **硬约束文档**：`docs/AGENT_CONTEXT.md`（顺序、截断、reset、关键词、成本计入；改上下文相关代码前必读）。
  - 工具结果显式截断：`ToolText.clipWithNotice`（文案「后续内容未提供」，不暗示有 offset/limit）。
  - 会话状态栏 / 成本软上限见上；识别重开、产品咨询、清空/切换/删除咨询时都要 `resetSessionAgentState`。
  - 费用计入：成功与 ask 暂停走 `ConverseResult.costYuan`；失败/停止走 `AiClient.failedConverseSpendListener`。
  - 对照笔记见 `docs/agent-book-notes.md`。
- 回答风格（2026-11-08）：身份是全能营养健康顾问（饮食流派 + 健康生活方式 + 个性化）。先结论；深度自适应——简单题 2–4 句，结合个人情况 4–8 句，流派/原理/生活方式约 300–450 字；细枝末节做成追问卡片；每次回答末尾一行 `<cards>["…"]</cards>`，3–5 张，至少 1 张是对正文要点的展开；用户可多选卡片一起问。不要再写回「≤150 字」硬限。
- 时间感知（2026-11-09）：`engine/MealClock` 把「现在几点」翻译成时段与「已过用餐时间的正餐」（10/14/21 点）。`DietQuality.analyzeDay(..., now=)` 在今天还没过完时只按已到点的正餐判断规律，未到时间的餐次不算漏餐；`MealReview` 注入当前时刻并把时段纳入缓存签名；`MealDigest` 在稳定前缀里只写时段、精确 HH:mm 放在 `compact(history)` 之后的尾注，避免破坏前缀缓存。所有「今天」的调用点（首页、饮食页、`list_meals`/`get_day_diet`、周报里的今天）都要传 `now`；历史日期传 null。
- 本地工具（`AgentTools`）：`list_scans`（按扫描批次分组）、`get_scan`、`list_meals` / `get_day_diet`（餐食与膳食结构，支持 `date` / `from+to` / `days`，默认今天；系统注入的【今日饮食】只覆盖今天）、`lookup_additive`（本地添加剂库约 75 条）、`lookup_standard`（本地食品标准库）、`save_standard`（把 AI 核对后的标准写入本地库）、`lookup_advisor_knowledge`（本地顾问知识库：饮食流派/生活方式/膳食指南要点）、`nutrient_reference`（NRV）、`save_memory`/`list_memories`/`update_memory`/`delete_memory`、`list_consults`/`get_consult`。记忆以条目 id 为准，模型可先 `list_memories` 再改/删，不必新建重复条目。
- **顾问知识库（2026-11-08）**：引擎 `AdvisorKnowledge.kt` + `AdvisorKnowledgeData.kt`（约 38 条：14 流派、10 生活方式、6 指南、8 FAQ；升糖/血糖三条见 §13；含原理/适合谁/风险/怎么做/证据口径/出处）。咨询动态 system 注入 `catalogDigest()`；谈这些话题时提示词要求先 `lookup_advisor_knowledge`，本地没有再 `web_search`。扩容只改 Data + 单测。向量嵌入方案与数据来源见 `docs/CONSULT_ADVISOR_RESEARCH.md` §6（条目未到漏检痛点前不做）。
- **按用途区分温度**（2026-11-04）：`ai/AiParams.kt` 给定各用途的 temperature——识别/查证 0.0、点评与标题 0.2、标签解读在 0.2–0.4 之间夹取、通用咨询 0.5–1.0，其余沿用设置值。新增用途时先在此决定温度，不要在调用处写死。
- **按用途裁剪工具（2026-11-04）**：`AgentTools.namesFor(purpose)` 决定该用途可用的工具，`AiClient.converse` 用 `specsFor(purpose)` 只把需要的工具定义放进请求，减少无关工具占用的输入 token；`handles(purpose, name)` 才执行。映射：营养咨询=nutrient_reference/list_scans/get_scan/list_meals/get_day_diet/save_memory/list_memories；配料咨询=lookup_additive/lookup_standard/save_standard/get_scan/save_memory/list_memories；通用咨询=咨询历史+扫描+餐食+添加剂+食品标准+save_standard+营养素+记忆；`ask_user_question` 仅咨询类用途附加。未列出的用途回退全量，保证不退化。
- 资料只认权威：提示词要求引用梅奥诊所、默沙东诊疗手册、WHO、NHS、CDC、FDA、EFSA、JECFA 及国内卫健委/中国营养学会，以及《柳叶刀》（thelancet.com）可核验的综述或指南性文章；搜索时用 `site:` 限定，不采信自媒体/电商/论坛；渲染层 `stripHtml()` 会清掉模型偶尔带出的 `<table>` 等 HTML。
- 回答表达：平实中立、少堆单位，必要时用日常类比（两块方糖、一碗米饭）帮助理解；不要 Markdown 表格。语气不是写死的，设置里可选「回答风格/人格」：平实中立（默认）/亲切耐心/严谨专业/简洁直接，由 `AgentPrompt.styleRule()` 注入。
- 思考过程默认**不展示**（`AiSettings.showThinking = false`），思考本身照常进行（`thinking` 默认 low）；用户可在设置里打开「显示思考过程」。
- 咨询支持附图：输入框左侧图片按钮走系统相册，VM 复制到 `cacheDir/consult/` 后随下一条消息作为 `imagePath` 发送。
- 咨询历史（2026-11-03 新增）：GENERAL 话题下的对话按会话持久化到 Room 表 `consult_session`（`ai/ConsultChatCodec.kt` 只存 role/content/图片路径/cards/sources，hidden 消息不落盘；`persistConsult()` 用 Mutex 串行，标题取首问前 24 字，新会话在第一次发问时创建）。咨询页右上角菜单打开侧边栏 `ConsultHistorySheet`，按 今天/昨天/近7天/更早 分组，可新建/切换/删除会话；列表行上下内边距保持紧凑（约 2dp），避免历史会话显得疏松。
- 咨询摘要给模型引用：`ai/ConsultDigest.kt` 把会话压成一行摘要（编号/时间/标题），`launchAi` 首次注入 system 消息（≤8 条）；模型可用工具 `list_consults` 看列表、`get_consult` 拉某段问答要点（`AgentTools`，读 `ConsultDigest.detail` 的问答对），全程本地计算。
- 营养判定只看**绝对含量 + 食材性质**，不拿供能比当好坏依据（供能比只作结构参考，永远不给 WARN/BAD）：
  - 天然食材识别（`Analyzer.naturalFoods()`，从配料原文匹配坚果籽类/乳制品/可可制品/蛋类/肉蛋水产/豆类/谷物薯类/果蔬）：这类食物能量、脂肪、饱和脂肪偏高属正常，降级为 info 并说明原因（坚果、黑巧、全脂奶不该被冤枉）。
  - 加工油脂（配料含植脂末/代可可脂/起酥油/人造奶油/氢化）才给 warn。
  - 钠 ≥1000mg bad、≥600mg warn；糖 ≥22.5g warn、10–22.5g info；反式脂肪 >0.3g bad；能量 ≥2000kJ 只作 info。
  - 结论分档：bad「有需要特别注意的地方」/ ≥2 项 warn「适量就好」/ 1 项 warn「大体可以」/ 无「比较均衡」。
- `AiSettingsScreen` 只保留思考深度 / 显示思考过程 / 回答风格，改动即时保存（对齐外观页）；连接信息由编译期内置 Key 负责，设置页不再贴 Key。
- 安全与合规：API Key 只存本机（DataStore），只发往所配置的服务商；绝不写进代码仓库或日志。私用包可通过 `dev.properties` 编译注入，嵌入 APK 后勿公开分发。不做疾病诊断，不给药物/剂量。

## 6. 数据与存储

- 不再使用 `fallbackToDestructiveMigration()`：迁移漏写会直接抛异常而不是静默清库（2026-11-02 按用户要求移除）。
- Room `AppDatabase` 当前 **version 16**，迁移链：1→2 加 `imagePath`；2→3 加 `kind`/`subtitle`；3→4 建 `ai_usage` 表；4→5 建 `memory` 表（`id/category/content/source/firstSeenAt/lastSeenAt/mentions/status`）；5→6 建 `meal` 表（餐次、时间、图片路径、食物项 JSON、本地营养估算、来源、创建时间）；6→7 建 `consult_session` 表（`id/title/messagesJson/createdAt/updatedAt`）；7→8 建 `water_log` 表（`id/at/ml`，饮水轻量记录）；8→9 给 `history` 加 `isSample`（区分新用户预置示例与真实记录）；9→10 建 `custom_food` 表（AI 查证补充的食物，字段含 `normalizedName` 唯一索引与每 100g 营养）；10→11 给 `consult_session` 加 `pinned`（置顶）；11→12 建 `custom_standard` 表（AI 补充的食品标准）；12→13 给 `history` 加 `source`（这份结果来自看图/文字/手填/条码库，旧记录留空表示未知）；13→14 给 `meal` 加 `updatedAt`（默认 0，迁移时回填为 `createdAt`，之后编辑与餐后体感都会刷新，增量备份按它判断有没有改过）；14→15 建 `custom_gi` 表（AI 联网补查的升糖指数条目：`id/name/category/gi/note/source/createdAt`）；15→16 建 `body_metric` 表（`id/kind/value/second/at/note`，血压的舒张压存 `second`，`at` 与 `kind` 各建索引）。改表必须补迁移，别再退回 `fallbackToDestructiveMigration` 依赖。
- 表：`history`（每次标签识别：标题、原文、结论、关键数值、图片路径、kind、subtitle、source）、`body_metric`（体重/腰围/血压/血糖/尿酸的手动记录）、`ai_usage`（每次 AI 调用：用途、模型、tokens、费用、耗时、成功与否）、`meal`（餐食记录：`itemsJson` 存食物名、分类、克数、估算营养与餐后体感；`kcalMid` 等合计列同步写入，零热量但含钠的饮品也保留；`updatedAt` 记录内容或体感的最后修改时间）。
- 图片：`filesDir/scans/scan_<ts>.jpg`（标签历史 JPEG 92）；`filesDir/meals/meal_<ts>.jpg`（餐食记录）。`history.imagePath` / `meal.imagePath` 可存多张（换行拼接绝对路径，`ImagePaths` 编解码）；删除记录时逐条删文件。
- 设置：DataStore Preferences（`SettingsRepository`），键包括 provider/baseUrl/apiKey/model/temperature/maxTokens/thinking/webSearch/aiRecognition/customPrompt。
- 扫描批次分组：`ScanSessions`，45 分钟间隔或跨天即分新组，用于历史页折叠和「AI 点评这组」。

## 6.1 备份与恢复（2026-11-02 新增）

- **备份覆盖面口径（1.3.36 起）**：用户数据有三类载体——Room 表、DataStore 键、`filesDir` 下的文件。新增任何一类内容时，必须同步 `Backup.collect` / `Backup.import` 两侧，否则换机恢复就会丢。当前覆盖：Room 的 history / meal / consult_session / water_log / memory / ai_usage / custom_standard / custom_gi / body_metric（`custom_food` 为旧版营养估算遗留表，无界面读取，不备份）；`filesDir/scans`、`filesDir/meals` 照片随记录；`filesDir/meal_reviews` 的按天 AI 点评（重新生成要花调用费用，导入时本地没有或备份更新才写回）；DataStore 的 AI 设置、外观、记忆开关与授权/引导状态、饮水杯量、饮食模式、记忆整理时间与摘要、上次备份与提醒时间点。备份去重/清理版本号与示例已播入标记属于本机内部状态，不备份。
- 入口：「我的 → 备份与恢复」。`data/Backup.kt` 把标签记录、餐食记录、咨询会话、饮水记录、记忆、AI 用量、AI 点评、标签/餐食照片、设置与本地偏好打包成 zip（`backup.json` + `images/`）。**默认直接保存到系统「下载/NutriLens」**（Android 10+ 用 MediaStore，无需存储权限；更早版本退回应用专属外部目录），不弹位置选择；需要自选位置时点「另存为…」（系统文件选择器）。导入为「追加」语义，不删除现有数据；按内容键去重——history=`createdAt+kind+title+rawText`，meal=`eatenAt+mealType+itemsJson`，memory=`category+trim(content)`，consult=`createdAt+title+messagesJson`，water=`at+ml`——已存在则跳过；导入后与升级后按 `backup_dedupe_version` 清理库内重复（保留 id 更小的一条；1.3.31 起版本=2 覆盖记忆/咨询/饮水，1.3.36 起版本=3 增加示例记录按内容去重——新设备首启会自己播入同样的示例，不这么做恢复后会看到两份）。
- **API Key 默认写入备份**（导出对话框里有开关，可自行取消；界面提示文件请勿外传）。导入时若备份里没有 Key 或为空，保留本机已配置的 Key。服务地址的合并规则见 `EndpointPolicy.merge`：本机 `baseUrl` 为空（全新安装、换机后第一次恢复）时直接采用备份端点，否则只在两边地址一致时采纳备份里的 Key，避免本机凭证被发到陌生服务端（1.3.36 起）。
- 增量备份：`Backup.collect(..., since)` 收集 `since` 之后新增的标签/餐食记录，再由 `Backup.writeZip(...)` 流式写出 zip，咨询会话（按 `updatedAt` 判断）、饮水记录（按 `at` 判断）并包含自上次备份以来新建或更新的活动记忆（按 `max(firstSeenAt,lastSeenAt)` 判断）；界面「仅导出新增」按钮生成 `nutrilens-增量-yyyyMMdd-HHmm.zip`；打开保存位置前先用 `prepareExport()` 判断有无新增，没有就提示并跳过，避免系统文件选择器建出空文件。上次备份时间存 `last_backup_at`。
- 导入限制：单个图片条目最多 48 MB、其他解压条目最多 20 MB、最多 10000 个条目、解压总量兜底 4 GB；不再限制归档文件本身大小（完整备份随照片增长是正常的）。导出与导入都为流式：导出直接写目标 `OutputStream`（`Backup.collect` + `writeZip`），导入把图片解压到 `cacheDir` 临时目录、结束后整目录删除，不再整包驻留内存。
- 系统备份已关闭（`AndroidManifest.xml` 的 `allowBackup="false"`）：Android 11 及以下不参与云备份与设备迁移；Android 12 起 `allowBackup=false` 只关闭云备份，设备直传仍由系统执行，因此另用 `res/xml/data_extraction_rules.xml` 在 cloud-backup 与 device-transfer 两条通道都排除 `datastore/`（内含 API Key 与服务商设置），记录、照片与数据库不排除。代价是卸载即丢数据，换机与升级前一律先用应用内「导出备份」。
- 每周提醒：`maybePromptBackup()` 在应用回到前台时检查标签、餐食和活动记忆；距上次备份（或最近一条记录）超过 7 天且 7 天内没提醒过（`backup_prompted_at`）就 Toast 提示去导出增量备份。
- 卸载提醒：Android 无法拦截或监听自身被卸载（卸载前应用收不到任何回调），因此做不到「卸载前弹窗」。替代做法是在「我的」页固定提示「卸载或换机前请先导出备份」，并提供一键导出入口。

## 7. UI

- Compose + Material3，`AppRoot` 管 `Screen` 枚举导航（HOME/HISTORY/CONSULT/SETTINGS/SCAN/RESULT/MANUAL/ABOUT/AI/INGREDIENT_RESULT/ADDITIVES/USAGE/MEMORY/AI_SETTINGS/APPEARANCE），`MainViewModel.back()` 统一处理系统返回键（`BackHandler`）。
- 信息架构：底部 5 tab = 首页 / 记录 / 饮食（`Restaurant` 图标，用回普通图标，不再用 `+`）/ 咨询 / 我的。中心「饮食」tab 点按进入饮食页（看今日结构/时间线/点评）。记一餐走首页并排小卡「记录一餐」，点开是三选项菜单：拍照记录（进扫描页）/ 文字记录（直接弹框输入，不跳扫描页）/ 喝一杯（按记住的杯量加一杯水，菜单内附「改杯量」）；文字识别失败回到发起页（首页发起就回首页）。饮食页不再放主记录 CTA，也不放喝水快捷行。咨询顶栏并排放「新会话」与「历史」（历史仍按今天/昨天/近7天/更早分组）。
- 拍照入口为首页「拍照识别」按钮，进入扫描页后自动开启相机（`ScanScreen` 内 `LaunchedEffect` 自动开/申请权限），无需再点一次开启按钮。
- 设计系统（`ui/theme/`，2026-11-24 温暖杂志风改版）：`Color.kt` 令牌色板（暖亚麻底 Canvas `#FAF7F2`、象牙纸面 `#FFFFFDF9`、主色鼠尾草绿 `BrandGreen700=#2F6B4F`、陶土暖强调 `Terracotta700=#C85D32`、暖炭灰文字 `#231F1C` + 深色暖炭黑面板 `#141210`）、`Type.kt` 衬线大标题（`EditorialSerif`）+ 无衬线正文、`Dimens.kt` 大圆角（12/16/20/24/30dp）与呼吸间距、`Theme.kt` `NutriLensTheme(themeMode, fontSize)` 新增 `extraColors`（`warmAccent`/`warmContainer`/`editorialSurface`）。共享组件在 `ui/components/Components.kt`（`AppCard` 默认轻投影无硬描边、`EditorialNoteCard`、`GradientCta` 含 `BOTANICAL`/`WARM` 双气质等）。新页面一律用这些令牌与组件，不再直接写死颜色/圆角/间距。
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

## 13. 饮食记录（2026-11-24 升级：四层精准估算 + 照片体感手账 + 陪伴闭环）

设计原则：在保留《中国居民膳食指南(2022)》10 维结构评估与零负担记录体验的基础上，把餐食记录升级为 A+B+C 三位一体（2026-11-24 按用户需求调整）：
- **A. 四层精准营养估算（`engine/MealNutritionEstimator.kt`）**：①包装扫描精确直通（`PACKAGED_EXACT`，按净含量与每 100g 标签直算，±5% 区间）；②本地食物库 `MealLog.matchFoods` 交叉校验 + `CookingMethod` 烹调油盐修正（清蒸/快炒/红烧/油炸）与 AI 融合校准（`LOCAL_TABLE_CALIBRATED`，±12–18%）；③AI 视觉/文字估算经 4/9/4 宏量能量自洽校验（`AI_ESTIMATED`，±18%）；④兜底分类估算（`LOCAL_DEFAULT`）。确认页支持一键微调克数（`-25g`/`+25g`/`×0.5`/`×1.5`），按比例重算，用户不改也能直接保存；写入 `meal` 表既有的 `kcalMid/proteinG/fatG/carbG/fiberG/sodiumMg` 列与 `itemsJson`。
- **B. 照片时间轴 + 可选体感手账（`vm/MealItemsCodec.kt` 的 `MealJournalMeta`）**：首页与饮食页时间轴直接展示餐食缩略图、餐间隔时长、估算热量/蛋白与情境/体感标签；确认页与详情弹窗支持 1 键选填用餐情境（自制/外卖/堂食/聚餐）、饱腹感与餐后体感（精力好/犯困/胀气等），全部选填、零门槛。
- **C. 动态目标 + 下一餐建议 + 个人规律 + 包装直通（`engine/MealCompanion.kt`）**：根据「我的记忆」画像用 `DailyNutritionTargets` 自动换算每日热量与宏量预算；结合 `MealClock`、今日结构缺口、所选饮食流派与剩余热量生成「下一餐行动建议」；近 7 天周报用 `MealCompanion.analyzePatterns` 挖掘个人体感/外食/热量蛋白趋势并计算连续打卡天数；包装扫描结果页 `ProductResultScreen` 新增「吃了这个？一键记入今日饮食」（`MainViewModel.logScannedProductAsMeal()`），直接带入精确标签数据进入确认页。

旧有能力全部向下兼容保留：
- **一次调用同时给「识别结果 + 估重/做法 + 评价」**：`ai/MealVision.kt` 返回 `items[{name,category,confidence,evidence,volume_ml,tags,grams,cooking,kcal,protein_g,fat_g,carb_g,fiber_g,sodium_mg}]` + `review` + `notes`，`parse` 仍严格校验白名单键并丢弃未知键，再交由 `MealHydration.splitRecognition` 调 `MealNutritionEstimator` 做四层校准。
- **确认页 `ui/screens/MealConfirmScreen.kt`（轻量核对）**：顶部 AI 评价卡 → 餐次 `SegmentedControl` + 用餐时间选择 → 每个食物卡可改名（`OutlinedTextField`）、改分类（`CategoryPicker` 七个 `FilterChip`）、删除 → 「常吃」折叠区按名称一键添加 → `AddFoodCard` 自由文本名称+分类，**可添加任何食物**（不再依赖本地食物库，彻底解决「库里没有无法添加」）。保存时 `MealItemsCodec.encode` 写入食物名、分类、克数、单项营养和餐后体感，同时把合计写入 `kcalMid` 等列（零热量但含钠的饮品也写）。`updatedAt` 在新建、编辑和点选体感时刷新，增量备份靠它带上改过的餐。
- **饮水**：判定见 `vm/WaterIntake` + 分流 `vm/MealHydration`。`isWaterName` 认纯水——识别后立刻写 `water_log`、从餐食剔除、不进确认页。`countsAsHydration` 认纯水 + 蜂蜜水/淡茶/柠檬水等清水基质（AI `tags` 含 `hydrating`，本地常见名兜底；奶茶/咖啡/果汁等硬排除优先；汤/粥/羹与「绿茶饼干」等固态名只挡本地兜底，不压过 AI 标签）。蜂蜜水等非纯水**双记**：留在确认页，**保存成功后**才写 `water_log`（放弃/删掉该项不计水；编辑已有餐不再重复加算）。能读到 `volume_ml` 按容量记，否则按记住的 `water_cup_ml`（默认 250ml）。饮水不参与热量统计。
- **饮食页 `ui/screens/MealDayScreen.kt`**：空态提示去首页「记录一餐」→ **膳食结构卡**（`DietPlateChart` 膳食餐盘环形图：按食物种类数划分主色扇区 + 图例，中心显示种类数；下方 `DietDimensionLegend` 色点+短标签展示 10 维状态，只对 WARN/缺项用 `DietGapRow` 写标题+一句补法；命中特定人群时先显示「特别关注」且同样只列缺项；`dietSchoolFit` 的「相对「流派名」」标题本身可点，带箭头进 `DietSchoolScreen`，不再单独占一行按钮）→ 常吃组合折叠 → **按时间一条线**（餐食+饮水按 `eatenAt`/`at` 排序；卡片副文案带餐次标签+分类，不按早/午/晚分组；点开详情看名称/分类/AI 评价/忌口命中/可横滑多图，可编辑删除）→ AI 今日点评（`ai/MealReview.kt` 当天定性总结；`DayReviewInput.structureSummary` 注入规则结果、`profile` 注入人群/饮食目标/忌口等本地记忆，要求结合「对你意味着什么」并给 1–2 条具体补法）→ **近 7 天周报**（`engine/DietWeek.analyze` + `MealWeekStats.weekReport`：亮点/需注意/下周补法；满 7 天静默标「新」，不推送系统通知；点开进周视图）。页内不再放主记录 CTA，也不放喝水快捷行（饮水统一从首页「记录一餐 → 喝一杯」进入）。整页 `verticalScroll`。AI 点评卡下有三个快捷入口「怎么补 / 配一餐 / 看趋势」，点一下由 `MainViewModel.askAboutDayDiet(kind)` 把当天膳食结构（`MealDigest` + `MealWeekStats.insights`）带入「咨询」并自动发问。**规律进餐**仍看记录上的 `mealType`（早/午/晚是否齐），与时间线排序无关。
- **首页 `HomeStatusCard`（`ui/screens/HomeScreen.kt`）定性**：显示今日餐数、食物名、分类、「食物种类 X / 12 种」与命中特定人群的「特别关注」；`mealHint` 依据 `report` 中 WARN 维度标题给结构建议；不再有能量进度条或 kcal。**周视图 `ui/screens/MealWeekScreen.kt`** 按天列食物名+分类+维度圆点（需注意项数），展开看当天 10 维依据/建议与各餐。
- **膳食结构评估引擎（核心专业能力，`android/engine/.../DietQuality.kt`）**：纯 Kotlin 规则引擎，把当天已记录的食物（名称+分类）映射为属性标签并给出 10 个维度评估。`FoodTagger.tags(name,category)` 用关键词表判 `FoodTag`（并与识别模型给出的 `DietFood.tagHints` 合并，做法标签比纯菜名猜更准）（18 项：全谷/精制/薯类/深色蔬菜/蔬菜/水果/奶/大豆/坚果/蛋/鱼/禽/红肉/加工肉/油炸/腌制/含糖饮料/甜点，先判加工烹饪再食材，名称判不出用分类兜底）；`DietQuality.analyzeDay(meals,waterMl,groups)` 返回 `DietDayReport(foodKinds,foodKindTarget=12,dimensions,special)`，10 维：食物多样性(每日≥12 种)、蔬菜与水果(含深色蔬菜/水果)、奶类·大豆·坚果、全谷与薯类、鱼禽蛋瘦肉(来源是否多样/加工肉)、油盐倾向(油炸/腌制/红烧：每个食物只计 1 次，单次 INFO、≥2 WARN；`DietFood.cooking` 为油炸或红烧也计入，关键词不含单独的「煎」「咸」)、添加糖(含糖饮料/甜点)、升糖倾向、规律进餐(三餐是否齐/时间跨度)、饮水；每维给 `DietStatus{GOOD,INFO,WARN}` + `detail`(依据) + `advice`(指南建议)。
- **升糖倾向与 GI 参考表（2026-11-30）**：`engine/GlycemicIndex.kt` 是本地静态表（76 条、10 个品类），数值取自中国疾控中心营养与健康所《中国食物成分表（标准版）》GI 附表（259 种食物），分级按中国营养学会 T/CNSS 018—2023（低 ≤55、中 55–70、高 >70，70 属中）；保留原表名称与做法、对同种食物的差异写 `note`，不合并成精确单数。`find(name)` 先完整名称/别名、再长词包含（「米饭+鱼」优先于「米饭」），对不上返回 null 不猜数值。`engine/GlycemicRules.kt` 把对上的 GI 转成维度结论：高 GI 计 2 分、中 GI 1 分，含糖饮料（或非高 GI 甜点）再加 1 分，≥4 WARN、≥1 INFO；同餐有蛋白质/蔬菜时 detail 说明「通常比单吃主食稳一些」，但不据此降分。`DietFood` 新增 `cooking` 字段，app 侧 `MealDayStats.toDietMeal`/`toCompanionRecord`/`MainViewModel.dietSchoolFit` 三处从 `MealFoodEntry.cooking` 传入。UI：首页并排入口「食物升糖指数」（与「食品标准百科」同一行）→ `Screen.GLYCEMIC` → `ui/screens/GlycemicIndexScreen.kt`（搜索/分级筛选/按品类分组且标题吸顶/点开单条看 `GlycemicAdvice.swap` 的替换建议/来源与免责声明）；`GlycemicIndex.sortForDisplay` 让常用食物（米饭、粥、馒头、面条等）排在前面，同层再按 GI 升序，入口方法与分支见 `MainViewModel.openGlycemicIndex()`、`AppRoot.kt`。页面结构：筛选条下方固定的可折叠「升糖与血糖常识」卡（读 `AdvisorKnowledgeLibrary` 的 `glycemic_index_basics`/`glycemic_load`/`blood_sugar_diet` 三条），食物列表 `Modifier.weight(1f)` 限高滚动。本地查不到时按钮触发 `MainViewModel.lookupMissingGlycemic` → `ai/GlycemicLookup.kt`（`AiPurpose.LOOKUP_GI`，温度 0，开联网）：只认公开权威来源，解析要求 `name/gi/source` 齐全，品类不在内置列表落「其他」；成功后写 `custom_gi`（Room v15），VM 通过 `observeAll` 调 `GlycemicIndex.setExtras` 合并（与内置同名/同别名以内置为准），行内显示「AI 补充 · 来源」，并随备份导入导出。AI 点评与 `MealDigest` 会把非 GOOD 的升糖维度 detail（具体食物+GI）注入提示词。不做 AI 现场编造数值，也不把 GI 用于扫描结果页结论。
- **特定人群指导**：`DietGroupRules.detect(memoryEntries)` 从「个人信息/身体阶段/饮食限制」记忆本地识别 `SpecialGroup{PREGNANCY,LACTATION,ELDERLY,CHILD,TEEN,VEGETARIAN}`（年龄 65+ 老年、12–17 青少年、1–11 儿童，18–64 不命中；孕/哺乳/素食关键词；不看家人信息防误判），命中后 `analyzeDay` 追加对应 `special` 维度（孕期营养+安全、哺乳、老年蛋白、儿童、青少年、素食）。`MainViewModel.dietGroups` 作为 StateFlow 供饮食页/首页使用。均纯本地、不联网。
- **统计/聚合全为定性纯函数**：`vm/MealDayStats`（mealCount/foods/categories + `report:DietDayReport`，`hasVegetable/hasProtein` 兼容字段）、`vm/MealWeekStats`（`DayDetail.report` + `statusOf(dimId)`；byDay / insights 按 report 维度统计，Tone INFO/WARN/GOOD）、`vm/MealDigest`（当天食物名+分类+饮水+「食物种类约 X 种/需注意维度/特定人群关注」，作为咨询上下文注入，不带热量）、`vm/MealCombos`（按餐次+食物名集合分组，≥2 次成组）、`vm/MealFrequentFoods`（按名称计频，返回 `FrequentFood`）。均有单测。
- **UI 复用 `ui/components/DietViews.kt`**：`DietStatusDot`/`DietDimensionLegend`（色点+短标签）/`DietGapRow`（只写缺项标题+补法）/`DietDimensionRow(dimension,showAdvice)`（周视图等完整行）/`DietPlateChart`（平头扇区+间隙，避免收尾叠段）/`dietStatusColor`（GOOD=主色/WARN=错误色/INFO=次要色）、`dietStatusLabel`（良好/注意/留意）、`dietDimensionShortLabel`。
- **咨询开场问题同步定性**：`vm/ConsultStarters.build` 与 `ai/ConsultStarterAi.userText` 不再用 mealKcal，改为按「今天已记 N 餐」生成。
- **已移除**：`ai/FoodLookup.kt`、`vm/MealCatalog.kt`、`vm/CustomFoods.kt`、餐食单餐点评（不再调用 `REVIEW_MEAL`，常量保留用于历史用量标签）。`custom_food` 表与 `CustomFoodDao` 保留（历史数据与房迁移不动，`NutriLensApp.customFoodDao` 仍在但不参与餐食）。引擎 `engine/MealLog.kt`、`MealFoodsData.kt` 保留但其单测不受影响，餐食流程不再使用。
- **忌口/过敏提醒**：确认页与详情用 `vm/AllergyAdvisor`（纯本地规则，宁可少报）按食物名+分类命中「过敏与不耐受 / 饮食限制与口味」记忆做标红提示，不联网。
- **备份**：餐食记录与照片仍纳入完整/增量备份与追加式恢复；`itemsJson` 形状变化对备份透明（存原始字符串）。
- 咨询回答仍支持简单图表：`<chart>` 由 `ui/components/ChartBlock.kt` 解析绘制（bars/progress/donut/line/stacked），`RichAnswer` 统一渲染 `<chart>/<table>/<sources>/<badge>`，解析与限额见 `ui/components/RichBlocks.kt`（有单测）。此项与餐食无关，保留原说明。
- **饮食流派偏好（2026-11-08）**：用户通过饮食页底部一行入口（`SettingRow`「饮食模式 · 当前名 ›」）进入 `DietSchoolScreen` 用列表单选，**点选即生效**（默认 `mediterranean`，DataStore 键 `diet_school_id`）；不在饮食页顶部平铺芯片。可选列表来自 `DietSchoolFit.schools()` 白名单（11 个：地中海 / DASH / 控碳 / 生酮 / 轻断食 / 弹性素 / 高蛋白 / 抗炎 / MIND / 北欧 / 低 FODMAP）；孕期膳食、GLP-1 用药期间饮食、弹性素食怎么吃够营养属说明类条目，只可按 id 解析展示，不进入列表，持久化值由 `resolveId` 归一为默认。引擎 `DietSchoolFit.analyzeDay` 对照当日餐食给「相对该模式」缺口（本地规则，不估热量）；UI 在结构卡旁展示 WARN 项。列表页展示 `AdvisorKnowledge` 条目 + `localizationNote`，可「按我常吃的生成一日样例」（`DietSchoolSample` + `AiPurpose.DIET_SCHOOL_SAMPLE`）：优先常吃食物，橄榄油等用菜籽油/茶油等国内常见替换。咨询 `launchAi` 通过 `vm/DietSchoolNote` 注入【饮食流派偏好】与当日缺口——用本轮查到的餐食计算，不读 UI 层 StateFlow（冷启动会是占位报告）。加新流派：白名单 + `when` 分支 + 知识库条目 + 单测；没有专属规则的条目走中性 `generic()` 兜底并注明，不会套用其他流派标准。

## 14. 食品标准百科（2026-11-04）

- 数据在 engine：`FoodStandards.kt`（`data class FoodStandard` + `object FoodStandardLibrary`：`normalize`/`extractCodes`/`byCode`/`matchLabel`/`search`/`enterpriseNote`）与 `FoodStandardsData.kt` 汇总四个分组文件（General/Condiment/Staple/Drink），去重后共 52 条（分组间有交叉引用，`FoodStandardsData.all` 按标准号去重）。
- `CODE_REGEX` 必须声明在 `entries` 之前：数据去重会调用 `normalize()`，顺序反了会在类初始化时空指针（2026-11-04 踩过）。
- 内容口径：讲区别和怎么挑，不打分、不评价品牌；年份或条款没核实的写进 `pending`，界面显示「待核对」。版本号按公开目录核对过（截至 2026-09 的食品伙伴网目录）；标准全文（条款与限值）目前拿不到。页面顶部说明已精简为「对照包装上的标准号查看要求。GB 强制，GB/T 推荐；条款以标准原文为准。」（1.3.28）。`keyPoints` 要写具体限值或条件（如「蛋白质 ≥2.9 g/100g」「亚硝酸盐残留 ≤30 mg/kg」），不要只写「应符合标准要求」这类空话。
- AI 自动补充（1.3.27）：`custom_standard` 表存 AI 联网核对后的细分标准（如 GB/T 19266 五常大米），启动时并入 `FoodStandardLibrary.setExtras`，`standardExtrasVersion` 递增驱动百科页刷新，界面标「AI 补充」。入口：①百科空搜自动触发 `lookupMissingStandard`（`ai/StandardLookup.kt`，用途 `LOOKUP_STANDARD`）；②结果页点未知标准号进百科时自动查；③咨询里模型用工具 `save_standard` 写入（校验标准号，同号覆盖）。限值不确定写 `pending`，不编造。搜索/补库过程中只显示匹配项与 Loading，不铺整库无关条目（1.3.28）。
- 识别核对：产品标注执行标准时，`ProductReview` 会要求模型对照【标准要点】判断类型与指标是否相符；明显不符时只提示「可能不符，建议核实」，不断言违法或造假。
- **待办（2026-11-04 暂缓）标准条款与限值逐条核对**：52 条的版本号、现行状态已对照公开目录核对；条款数值尚未核对。阻塞原因：①`openstd.samr.gov.cn` 不收录食品安全国家标准；②食品伙伴网只有元数据，正文需登录/下载，预览页请求超时；③联网搜索工具 `web_search` 返回 HTTP 401（endpoint `https://api.deepseek.com/anthropic/v1/messages`），无法换源检索。后续可选路径：走标准出版社或伙伴网会员拿到全文后逐条替换 `keyPoints` 里的限值并清掉 `pending`；在此之前页面保留「条款以标准原文为准」的说明，不要把未核实数值表述为已核实。
- 入口：首页「食品标准百科」；扫描结果页执行标准号可点击（`MainViewModel.openFoodStandards(code)`，返回到来源页）；AI 工具 `lookup_standard`；`ProductReview.userText` 注入匹配到的【标准要点】。

## 15. 品类选购要点与结果页层次（2026-11-06）

- 引擎：`BuyGuide.kt`（`BuyGuide` + `BuyGuideLibrary.match(productName, standardCode)`）。四维并行：目的 / 健康 / 效果 / 经济。**效果**核对「包装宣传或期望结果是否被含量/配料撑住」（如宣称高姜黄素但含量过低），不是药效评价。覆盖日常有标签包装食品约 36 类（乳品/粮油米面/调味/饮料咖啡/休闲零食/蜜饯肉脯/速食冷冻/肉蛋豆罐头/干货冲调茶叶/蜂蜜果酱等；对照盒马食品部与超市常温货架）；生鲜散装、酒、保健品不做。匹配优先标准号提示，再按关键词长短。只讲怎么挑，不评价品牌。加新品类：只改 `BuyGuideLibrary.all` + `BuyGuideTest`，UI 自动展示。
- 产品结果页 `ProductResultScreen`：结论 → 关键点（营养关注 + 可点添加剂）→ 匹配到的品类选购卡 → AI 解读 → 折叠详情（营养表 / 配料 / 产品信息 / 原图）。
- 添加剂深链：`MainViewModel.openAdditiveLibrary(name?)` 写入 `additiveQuery` 并记 `additiveReturn`；`AdditiveLibraryScreen(initialQuery)` 预填并尽量展开命中项；`back()` 从 `ADDITIVES` 回到来源页。产品结果与配料结果（`IngredientResultScreen`）的添加剂条目均可点。

## 16. 升糖与健康能力扩展（2026-11-30）

- **GI 参考表**：`engine/GlycemicIndex.kt` 内置 76 条常见食物（10 品类），每条保留原表名称、GI 与做法备注；分级按中国营养学会 T/CNSS 018—2023（低 ≤55、中 55–70、高 >70）；数据来自中国疾控中心营养与健康所《中国食物成分表（标准版）》GI 附表。查询页 `ui/screens/GlycemicIndexScreen.kt`：分类吸顶、常用食物优先（`GlycemicIndex.sortForDisplay`）、点开看 `GlycemicAdvice.swap` 的替换建议、可展开常识卡。**不要**让 AI 现场编 GI 数值，缺项走 `GlycemicLookup` 联网核对后写入 `custom_gi` 并标「AI 补充」；`setExtras` 会过滤与内置条目同名/同别名的补充项。
- **升糖倾向维度**：`DietQuality.ID_GLYCEMIC`（第 10 维，位于添加糖与规律进餐之间），由 `engine/GlycemicRules.assess(meals)` 打分（高 GI 2 分、中 1 分、含糖饮料/甜点 +1，≥4 WARN）；做法（`DietFood.cooking`）参与油盐维度（油炸/红烧同样算重油）。单餐负担用 `GlycemicRules.mealBurden(foods, carbs)`（GI × 碳水 ÷ 100 的量级，分低/中/高，不显示精确数字）。
- **糖与饱和脂肪**：`engine/NutritionLabelFocus.kt` 单独看这两项的标示情况与分档（低/中/高），只在结果页作为补充说明，不改变结论口径；缺项表述为「看不到不代表不合格」，不引用具体标准号与实施日期。
- **加工程度（NOVA）**：`engine/ProcessingLevel.kt`，看配料与添加剂命中的 11 类标志物，≥3 类或（≥2 类且配料 ≥8 项）判为超加工；文案必须带「分类只代表加工程度，不等于有害」。
- **药物—食物提醒**：`engine/DrugFoodRules.kt`，10 条常见相互影响（华法林-维 K、他汀-葡萄柚、左甲状腺素-钙铁咖啡、MAOI-酪胺、二甲双胍-酒精、头孢-酒精、ACEI/ARB-钾盐、铁剂-茶咖啡、地高辛-甘草、别嘌醇-酒/内脏海鲜）。由 `computeMemoryAlerts(foodName=...)` 读记忆里的药名匹配后并入 `memoryAlerts`，只提示咨询医生/药师，不给剂量与停药建议；结果页用 `MemoryAlertCard` 展示。用户明确要求**不做主动通知**。
- **身体指标**：`engine/BodyMetrics.kt`（`BodyMetricKind` + `interpret`/`change`）+ Room `body_metric` 表 + `ui/screens/BodyMetricScreen.kt`，入口在「我的」。只记录与给参考区间，异常文案引导复测与就医，不诊断。
- 备份：`custom_gi` 与 `body_metric` 都进完整/增量备份与追加式恢复（`Backup.collect/import`），新增数据表时两边都要补。

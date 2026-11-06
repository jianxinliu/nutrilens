# Android 代码审查（2026-11-06）

- 基线：`main` @ `41808ea`，versionName 1.3.31。
- 方法：跑 `:engine:test`、`:app:testDebugUnitTest`、`:app:lintDebug`，再按模块做只读代码审查（AI 层 / 数据与备份 / ViewModel / 相机、UI、引擎）。
- 状态：**第一批、第二批已修复**；**第三批（M8–M18、H10）已修复**（代码 `f2c8b6a`、`a724fc7`、`3a16829`、`4b2c0ab`）。第二批方案与实现见第六节。路径相对 `android/`；`app/` 指 `app/src/main/java/com/nutrilens/app/`，`engine/` 指 `engine/src/main/kotlin/com/nutrilens/engine/`。
- 核实标注：「已核实」为读代码确认；「推测」为竞态或需真机复现，修之前先写复现用例。

## 基线结果

| 项 | 结果 |
|---|---|
| engine 单测 | 通过 |
| app 单测 | 通过 |
| lint | 1 错误、45 警告，`lintDebug` 失败（警告主要是依赖版本旧 19 条、未使用资源 17 条） |

修复第一批后（分支 `fix/code-review-2026-11-06`）：engine 单测、app 单测均通过，`lintDebug` 通过（那个错误即 H9，警告仍为存量）。

---

## 一、高风险

### H1 千分位逗号被当成小数点（已核实）

- 位置：`engine/AiLabelText.kt:53-54`（AI 识别主链路）、`engine/LabelParser.kt:55`。
- 问题：`AiLabelText.cleanNumber` 把所有 `,` 替换成 `.`；`LabelParser.cleanNumber` 用 `^\d{1,2},\d{1,3}$` 判小数。「钠 1,200mg」→ 1.2mg，「能量 2,150kJ」→ 2.15kJ。
- 影响：高钠、高能量食品被判成「比较均衡」，给出错误健康结论。
- 修法：逗号后**恰好 3 位数字**按千分位去掉逗号；1–2 位才按小数逗号处理。两处共用同一个函数，避免口径不一致。
- 测试：`1,200`→1200、`2,150`→2150、`0,5`→0.5、`12,5`→12.5、`1,234.5`→1234.5。
- 状态：**已修复（af202a5）**。新增 `engine/NumericText.kt` 的 `NumericText.normalize`，`AiLabelText` 与 `LabelParser` 两处 `cleanNumber` 共用；`NumericTextTest` 与 `AiLabelTextTest.thousandsSeparators_areNotReadAsDecimals` 覆盖上述用例。

### H2 成年人被判成青少年（已核实）

- 位置：`engine/DietQuality.kt:214-219`。
- 问题：`age >= 65 → ELDERLY；age >= 12 → TEEN；age >= 1 → CHILD`，没有成年档，35 岁命中 TEEN。
- 影响：饮食页、首页「特别关注」与 AI 点评都给出青少年饮食建议。
- 修法：`65+ → ELDERLY`、`12..17 → TEEN`、`1..11 → CHILD`，`18..64` 不命中。
- 测试：分别断言 11、12、17、18、35、64、65 岁的分组。
- 状态：**已修复（af202a5）**。`DietQualityTest` 已按 11/12/17/18/35/64/65 断言分组。

### H3 记忆整理把相反说法合并（已核实）

- 位置：`engine/MemoryConsolidator.kt:112-116`（合并），`:167`（冲突检测排除已合并项）。
- 问题：先按「包含关系」合并，后做冲突检测。「不吃牛肉」包含「吃牛肉」（≥3 字），被当成重复合并，保留较长内容；冲突提示不再触发。
- 影响：用户的忌口被静默改写。
- 修法：`union` 前先判 `isOpposite(na, nb)`，相反则跳过合并，交给冲突检测。
- 测试：「吃牛肉」+「不吃牛肉」→ 不合并，产生一条 conflictNote。
- 状态：**已修复（af202a5）**。合并循环先判 `isOpposite` 再跳过；`MemoryConsolidatorTest.conflict_oppositeContainment_isNotMergedAsDuplicate` 断言不合并、两条相反说法都出现在 conflictNotes。

### H4 完整导出套用导入上限，数据多时必定失败（已核实）

- 位置：`app/data/Backup.kt:196-207`（整包写入 `ByteArrayOutputStream`）、`:212`（`peekCounts` 检查 50MB / 64MB / 2000 条目）；调用方 `app/vm/MainViewModel.kt:611-660`。
- 问题：导出后用 `peekCounts(bytes)` 统计条数，而 `peekCounts` 内含导入的大小与条目上限。标签原图约 0.5–1.5MB/张，几十张后完整备份报「备份文件超过 50 MB 限制」。整包在内存中还有 OOM 风险。
- 影响：用户数据越多越导不出来；备份是换机/升级前的必要步骤（见 AGENTS.md 第 2 节）。
- 修法：
  1. 条数在 `Backup.export` 生成 JSON 时直接返回（例如返回 `ExportResult(count, …)`），不再从 zip 回读；
  2. 导出改为流式：`ZipOutputStream` 直接写 MediaStore / SAF 的 `OutputStream`；增量导出先查条数，为 0 时不建文件；
  3. 导入上限按实际数据量重新评估（或改为流式解压到临时目录后再放宽上限）。
- 测试：构造超过 50MB 的图片集合，断言完整导出成功、导入能读回。
- 状态：**已修复（dc626fd）**。导出改为 `collect`（返回 `ExportData(rootJson, images, counts)`，条数随生成返回）+ `writeZip` 直接写 `OutputStream`，`writeToDownloads` 接受写入回调；导入改 `import(context, InputStream, …)`，`readArchive` 单遍解压图片到 `cacheDir` 临时目录、结束后删除；去掉导出侧的归档体积检查，保留下单条 20MB / 图片 48MB / 10000 条目 / 解压总量 4GB 兜底。`BackupInputTest` 用 40 张 1.3MB 图（约 52MB）验证超过旧上限仍可导出并读回。

### H5 系统备份会带走明文 API Key（已核实）

- 位置：`app/src/main/AndroidManifest.xml:17` `android:allowBackup="true"`，无 `dataExtractionRules` / `fullBackupContent`。
- 问题：DataStore（`SettingsRepository` 的 `KEY_AI_API_KEY`）随 Google 云备份 / 设备迁移一起导出，与「Key 只存本机、默认不进备份」的约定冲突。
- 修法（二选一）：
  - `allowBackup="false"`，完全交给应用内备份；
  - 保留系统备份，但用 `data_extraction_rules.xml`（API 31+）与 `full_backup_content.xml`（API 30-）排除 `datastore/nutrilens_settings.preferences_pb`。
- 需要决定：是否希望 Room 数据随系统备份迁移（影响选哪种）。
- 状态：**已修复（dc626fd、e8bec7b）**。按用户决定取 `allowBackup="false"`，系统云备份整体关闭，Room 数据不再随系统备份迁移，备份只走应用内导出。评审补充：Android 12+ 设备到设备直传不受 `allowBackup` 控制，已加 `data_extraction_rules.xml` 在 `cloud-backup` 与 `device-transfer` 中排除 `datastore/`，API Key 不随换机迁移；Android 11 及以下仍由 `allowBackup=false` 覆盖。

### H6 停止生成后网络连接不断开（两位审查员独立报出）

- 位置：`app/ai/AiClient.kt:390-466`（`streamChat` 中阻塞 `readLine` 循环）、`:617-628`（`postWithRetry` 的 `Thread.sleep`）；`app/vm/MainViewModel.kt:2001`、`:2067`（`onProgress` 回调）。
- 问题：Job 取消不会打断阻塞 IO，连接一直读到流结束或 120s 超时；`onProgress` 继续写 `chat.streaming`，本轮本地工具（如 `save_memory`）照常执行。
- 影响：停止后仍计费；旧回答的文字出现在新会话里，新旧两个 Job 交替写界面。
- 修法：
  1. 进入 `streamChat` 时注册 `currentCoroutineContext()[Job]?.invokeOnCompletion { conn.disconnect() }`；
  2. 读每一行前 `ensureActive()`；`Thread.sleep` 换成 `delay`；
  3. ViewModel 的回调里校验「本轮 Job/会话代号仍是当前的」再写状态。
- 测试：用假 `HttpURLConnection`/本地 MockWebServer 慢速输出，取消后断言连接被断开、回调不再触发。
- 状态：**已修复（e8bec7b）**。`streamChat` 在 `invokeOnCompletion` 中断开连接并 `dispose` 回调，读前 `ensureActive()`，读 IO 异常在取消态下继续向上抛；`postWithRetry` 改 `suspend` + `delay`；ViewModel 的 `onProgress`/成功/失败回调写状态前比对话题代号。未引入 MockWebServer，取消/截断的纯逻辑由 `StreamTruncatedTest` 覆盖，连接层行为需真机回归。

### H7 persistConsult 写入错的会话（已核实）

- 位置：`app/vm/MainViewModel.kt:1853-1873`。
- 问题：`messages` 在调用时取快照，`consultSessionId` 要进了 `consultMutex` 才读。回答刚结束就切到历史会话 B → A 的内容覆盖 B；切到「新建会话」→ 插入一条重复的 A，并把新会话绑定到这条记录上。
- 修法：调用时同时捕获 `val sid = consultSessionId` 和一个会话代号（每次新建/切换自增）；锁内按 `sid` 写；只有代号未变时才回写 `consultSessionId` / `_currentConsultId`。
- 关联：`:1894`、`:2075` 的 `autoTitleConsult` 在 persist 完成前就读库，单轮会话拿不到标题——改为在 persist 完成后调用（中风险 M5）。
- 状态：**已修复（e8bec7b）**。发起前捕获 `sessionId` 与 `consultEpoch`，锁内按 `sessionId` 写；只有代号未变才回写 `consultSessionId` / `_currentConsultId`；`autoTitleConsult` 改到落库之后调用。

### H8 产品解读结果覆盖到另一个产品（未核实，需复现）

- 位置：`app/vm/MainViewModel.kt:2240-2266` `reviewProduct`。
- 问题：未保存 Job，也不校验结果属于哪条记录。扫完 A 马上扫 B，A 的解读晚到会覆盖 B 的 `_productReview`，loading 也被提前置 false。
- 修法：保存 `productReviewJob`，新请求先 `cancel()`；写结果前比对 record id。
- 状态：**已修复（e8bec7b）**。用记录对象身份比较（`currentProductRecord !== record`）判断结果是否仍属于当前记录，不一致直接丢弃；未做真机复现，逻辑由代码走查覆盖。

### H9 minSdk 24 直接使用 java.time（已核实，lint 错误）

- 位置：`app/vm/MainViewModel.kt:2019` `java.time.LocalDate.now()`；`app/build.gradle.kts:28` `minSdk = 24`，未开 core library desugaring。
- 影响：Android 7.x 上 `NoClassDefFoundError`；`lintDebug` 失败。
- 修法：改用 `SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)`（与同文件其他日期写法一致）；或开启 `isCoreLibraryDesugaringEnabled`（需新增依赖，要征得同意）。
- 状态：**已修复（dc626fd）**。取前一种改法，`SimpleDateFormat` 与同文件其他日期写法一致，未引入 desugaring 依赖；修复后 `lintDebug` 通过。

### H10 增强预览旧帧在后台线程回收（推测，竞态）

- 位置：`app/camera/CameraScanner.kt:65-69` `publishLiveFrame`，主线程绘制在 `:411`。
- 问题：在 `liveExecutor` 线程 `recycle()` 旧帧时，主线程可能正在画这张图，报 `Canvas: trying to use a recycled bitmap`。
- 修法：不手动 recycle，交给 GC；或在主线程替换引用后再回收。
- 状态：**已修复（3a16829）**：`publishLiveFrame` 不再 recycle 旧帧，直接换引用交给 GC。

---

## 二、中风险

| # | 问题 | 位置 | 修法 |
|---|---|---|---|
| M1 | 工具循环没有硬上限：round ≥ `MAX_TOOL_ROUNDS` 后只发 `tool_choice=none`，服务端不遵守就无限循环、持续计费（已核实） | `app/ai/AiClient.kt:118-192` | 加绝对上限（如 `MAX_TOOL_ROUNDS + 1`），超过后下一轮不带 `tools`，再超就抛错 —— **已修复（b4e7d3f）**：`ToolPolicy.access` 在第 4 轮发 `tool_choice=none`，第 5 轮起不再带 tools，仍返回 tool_calls 就抛错 |
| M2 | 关掉联网后，模型凭空调用 `web_search`/`fetch_url` 仍会执行 | `app/ai/AiClient.kt:169-173` | `runTool` 前判断 `call.name` 是否在本次 `toolSpecs` 中，不在则回「工具不可用」 —— **已修复（b4e7d3f）**：`ToolPolicy.decide` 用实际发送的 specs 得到 allowedNames，不在其中回提示且不计用量 |
| M3 | 流被截断（无 `[DONE]`、`finish_reason=length`）当作正常完成；工具参数 JSON 解析失败时退回 `JSONObject()` 用默认参数执行 | `app/ai/AiClient.kt:429-463`、`app/ai/AgentTools.kt:98` | 记录 `finish_reason` 与是否收到 `[DONE]`，截断时提示；参数非法时回传「参数无效」 | —— **已修复（e8bec7b）**：`StreamGuard.isTruncated` 判断 `finish_reason=length` 或缺少 `[DONE]`，`ConverseResult.truncated` 交给界面提示；参数不是合法 JSON 时回「参数无效」且不执行
| M4 | `offerMemory` 在 IO 线程修改 `ArrayDeque`/`HashMap`，与主线程 `flushMemoryBacklog` 竞争 | `app/vm/MainViewModel.kt:839-860`、`app/ai/AgentTools.kt:124` | hook 内 `viewModelScope.launch(Dispatchers.Main)` 再处理 | —— **已修复（e8bec7b）**：`offerMemory` 经 `viewModelScope.launch` 回主线程入队
| M5 | `autoTitleConsult` 在 persist 完成前读库，单轮会话永远没有自动标题 | `app/vm/MainViewModel.kt:1894`、`:2075` | 放到 persist 完成之后 | —— **已修复（e8bec7b）**：`persistConsult` 落库后再调用 `autoTitleConsult`
| M6 | 识别入口无防重入、无 Job：连点识别两次、写两条历史；用户已返回，结果出来仍强制跳结果页 | `app/vm/MainViewModel.kt:2092`、`:2302`、`:2359`（跳转 `:2154`、`:2348`） | 用 processing 标志或 Job 守卫；返回时取消 | —— **已修复（e8bec7b）**：识别入口在 `processing` 为真时直接返回；离开页面时取消仍未做
| M7 | `saveMeal` 无防重入，连点保存插两条餐食 | `app/vm/MainViewModel.kt:1361-1388` | 保存前置 saving 标志或先清空草稿 | —— **已修复（e8bec7b）**：`mealSaving` 单飞标志，`finally` 复位
| M8 | 恢复备份时 provider/model 无条件覆盖，baseUrl 只在地址一致时恢复 → 配置失效；新设备 baseUrl 为空时 Key 永远恢复不了 | `app/data/Backup.kt:424-443` | 地址不一致时 provider/model 也保留本机值，并提示「服务地址未恢复，请确认」 —— **已修复（f2c8b6a）**：抽 `EndpointPolicy.merge` 统一处理 provider/model/baseUrl/Key，地址不一致时全部保留本机值 |
| M9 | `setAiSettings` 不写 `KEY_AI_PROMPT`，恢复的 customPrompt 被丢弃；`showThinking`/`answerStyle` 不导出不恢复 | `app/data/SettingsRepository.kt:45-59`、`app/data/Backup.kt:440` | 导入后单独 `setCustomPrompt`，补齐两个字段的导出与恢复 —— **已修复（f2c8b6a）**：`setAiSettings` 写入/清理自定义提示词，导出与恢复补齐 `showThinking`、`answerStyle` |
| M10 | history 导出不带 `isSample`，换机恢复后示例记录以真实记录显示并挤掉最近记录 | `app/data/Backup.kt:111-123`、`:308-322` | 导出跳过 `isSample=1`，或带上字段并恢复 —— **已修复（f2c8b6a）**：导出并恢复 `isSample` 字段 |
| M11 | 导入峰值内存可能 >150MB（归档字节 + 图片 HashMap + 拷贝） | `app/data/Backup.kt:252-275` | 图片先流式解压到 `cacheDir` 临时文件，按需移动（与 H4 一起做） —— **已修复（dc626fd）**：H4 流式导入 + `renameTo` 优先，峰值内存不再随图片总量增长 |
| M12 | 从没备份过（`last==0`）时以最近一条记录为基准，每天记录的用户永远收不到每周提醒；未计入咨询与饮水 | `app/vm/MainViewModel.kt:681` | `last==0` 时用最早一条记录或安装时间 —— **已修复（f2c8b6a）**：以最早一条记录为基准 |
| M13 | 相机权限永久拒绝后按钮无反应，无「去设置」入口；`hasPermission` 不在 `ON_RESUME` 刷新 | `app/ui/screens/ScanScreen.kt:101-113`、`:182`；`MealScanScreen.kt:90-97` | 用 `shouldShowRequestPermissionRationale` 区分，提供跳系统设置按钮，resume 时重查 —— **已修复（3a16829）**：抽 `rememberCameraPermissionState`（SharedPreferences 记录是否问过、`ON_RESUME` 重查），两个拍照页均提供「去系统设置」。已知限制（PR #9 评审）：用户先授权、后在系统设置里关闭权限时，也会被判成永久拒绝，界面只给「去系统设置」；此时直接重新申请系统仍会弹窗，后续可放宽判定 |
| M14 | 多图无张数上限，每张最长边 3200px（ARGB 约 30MB），五六张易 OOM；拍照峰值约 96MB | `ScanScreen.kt:116`、`:323`；`MealScanScreen.kt:88`、`:260`；`app/camera/CameraScanner.kt:216-217` | 张数上限（如 6）；缩略图另存小图 —— **部分修复（3a16829）**：标签最多 6 张、餐食最多 4 张，超限提示并忽略；「缩略图另存小图」未做（其余张数已受限），后续如仍见 OOM 再做落盘缩略图 |
| M15 | 饮食拍照页没有 30 秒空闲关相机，与 AGENTS.md 第 11 节功耗约定不一致 | `app/ui/screens/MealScanScreen.kt` | 复用 `ScanScreen` 的 `idleTick` 逻辑 —— **已修复（3a16829）**：30 秒无操作自动关相机并提示 |
| M16 | 每进一次扫描页泄漏 2 个线程，executor 从不 shutdown | `app/camera/CameraScanner.kt:61-62` | `release()` 中 `shutdown()`，或改共享 executor —— **已修复（3a16829）**：`release()` 关闭两个线程池，再次开启相机时 `ensureExecutors()` 重建 |
| M17 | provider 异步回调与 `release()` 竞态：页面退出后回调仍 `bindToLifecycle`，相机无人解绑（推测） | `app/camera/CameraScanner.kt:324-404` | controller 加 `released` 标志，绑定前检查 —— **已修复（3a16829）**：`released` 置位后异步回调直接解绑返回，重新进入扫描页时复位 |
| M18 | `usesCleartextTraffic="true"` 全局开启，http baseUrl 下 API Key 明文传输且无提示 | `AndroidManifest.xml:19` | 去掉，或用 `networkSecurityConfig` 只放行 localhost/局域网；设置页对 http 给警告 —— **已修复（4b2c0ab）**：运行时 `BaseUrlPolicy` 校验，http 只放行本机/局域网地址，公网强制 https；设置页对不合规 http 地址提示；Manifest 保留 cleartext 供局域网自建服务（局域网地址无法在 `networkSecurityConfig` 中按网段通配，改在请求前判断） |
| M19 | `fetch_url` / 非 SSE 响应整段读入内存再截断，大响应有 OOM 风险；URL 校验 `startsWith("http")` 偏宽 | `app/ai/AiClient.kt:414`、`:673` | 边读边限长（如 256KB）；解析 URL 校验 scheme —— **已修复（a724fc7）**：非流式响应超过 4MB 报错；`UrlPolicy` 只放行公网 `http/https`，拒绝本机/内网/带凭据地址 |

---

## 三、低风险

| # | 问题 | 位置 | 修法 |
|---|---|---|---|
| L1 | 返回确认页时不清 `_mealDraft`，也不删已存的餐食图片，留下孤儿文件 | `app/vm/MainViewModel.kt:1435`、`:1187` | 返回时删图并清空草稿 |
| L2 | `refreshDayReview` 从 IO 线程调用，读写普通变量 `dayReviewRequestId` | `app/vm/MainViewModel.kt:1386`、`:1397` | 切到 Main 再调 |
| L3 | 裁剪位图与示例图解码后从不 recycle | `app/vm/FineRecognition.kt:34`、`MainViewModel.kt:943` | finally 中 recycle |
| L4 | `skippedNote` 每次 `launchAi` 都 +1，请求失败或取消也消耗提醒额度 | `app/vm/MainViewModel.kt:1951` | 成功完成后再计数 |
| L5 | persistConsult、记忆整理、记忆写入的 `runCatching` 静默吞异常 | `app/vm/MainViewModel.kt:1860`、`:788`、`:865` | 至少 `Log.w` 带上下文 |
| L6 | 首轮咨询未按用途设温度，只有续跑路径用了 `AiParams.temperature` | `app/vm/MainViewModel.kt:2067` vs `:2001` | 首轮同样套用 `AiParams` |
| L7 | 来源去重是空操作（`msg.sources` 从不被填，来源挂在 tool 消息上），界面无去重与条数上限 | `app/ai/AiClient.kt:142-146`、`app/ui/screens/AiAdvisorScreen.kt:144` | 在界面收集来源处统一去重 + `take(5)` |
| L8 | 流在 usage 分片前异常/取消时 token 漏记，费用偏低 | `app/ai/AiClient.kt:121`、`:134` | 标注「用量未知」或按已收内容估算 |
| L9 | 兼容服务流式分片不带 tool_call id 时回传空 id（推测会 400） | `app/ai/AiClient.kt:449` | 为空时生成本地 id |
| L10 | 会话 JSON 解析失败静默返回空列表，再次 persist 可能覆盖原数据（覆盖为推测） | `app/ai/ConsultChatCodec.kt:38` | 记日志；解析失败的会话不写回 |
| L11 | 导入不在事务里；meal decode 失败时已恢复的图片不删除 | `app/data/Backup.kt:240-447`、`:333-334` | `withTransaction` 包住插入；失败时删图 |
| L12 | `lastBackupAt` 取导出后的 now()，导出期间新增的记录会被下次增量漏掉 | `app/vm/MainViewModel.kt:615/627`、`:643/655` | 导出前记 t0，用 t0 作上限并写回 |
| L13 | `ConsultSessionEntity.pinned` 缺 `@ColumnInfo(defaultValue="0")`，与迁移不一致；`exportSchema=false`，迁移链 1→12 无 MigrationTestHelper 测试 | `app/data/AppDatabase.kt:10`、`:92-95` | 补 defaultValue；开 exportSchema 并补迁移测试 |
| L14 | 勾选「包含 API Key」时明文写入公共「下载/NutriLens」 | `app/data/Backup.kt:44-70`、`:178` | 界面强提示，或只允许走「另存为」 |
| L15 | `keystore.properties` 缺 `storeFile` 时配置期 NPE（推测）；debug 的 `DEV_AI_KEY` 未转义拼进 BuildConfig | `app/build.gradle.kts:35-42`、`:59-60` | 判空给出明确错误；转义字符串 |
| L16 | 消息列表 `items(items)` 无 key，重试/删除后卡片内部状态错位 | `app/ui/screens/AiAdvisorScreen.kt:376` | 用消息 id 作 key |
| L17 | 图表未过滤负值：donut 负值扇区、bars 负值显示 3dp | `app/ui/components/ChartBlock.kt:129-143`、`:193-204` | 解析时丢弃 progress 以外的负值 |
| L18 | 每次重组对每张餐卡解码两次 `itemsJson` | `app/ui/screens/MealDayScreen.kt:556-558`、`:571` | `remember(meal.itemsJson)` |
| L19 | 增强预览每 110ms 产生一张新图，输入图未回收，GC 压力大 | `app/camera/CameraScanner.kt:220`、`:376-382` | 复用缓冲或回收输入图 |

---

## 四、已确认没问题的点

- ImageProxy 在 analyzer / capture 的 finally 中都已 close；相册解码在 IO 线程且限尺寸。
- 备份导入的大小限制按实际读取字节计数（`readBounded`），确实生效；zip 路径穿越安全（`restoreImage` 只取文件名并加前缀）。
- baseUrl 不一致时不会把本机 Key 发往备份里的地址。
- Manifest 只有 Launcher Activity 导出；release 已开 minify/shrink。
- 分片 tool_call 按 index 拼接参数正确；提问工具与其他工具同轮时，tool_call_id 应答完整。
- API Key 只放在 Authorization 头，日志不含 Key；正则无嵌套量词，没有灾难性回溯；`LabelCheck` 除零有兜底。

## 五、建议修复顺序

1. **第一批（小改动，各配单测）**：H1、H2、H3、H9、H4、H5、M1、M2 —— **已完成**（`af202a5`、`b4e7d3f`、`dc626fd`）。
2. **第二批（并发与取消，涉及 `MainViewModel` / `AiClient` 结构）**：H6、H7、H8、M3–M7 —— **已实现**（`e8bec7b`），方案与实现差异见第六节。
3. **第三批（备份恢复细节与相机）**：M8–M17、H10 —— **已完成**（`f2c8b6a`、`a724fc7`、`3a16829`）；M18 按「只放行本机/局域网 http」实现（`4b2c0ab`）。
4. 低风险项随相关改动顺带处理。

---

## 六、第二批修复方案与实现（H6、H7、H8、M3–M7，已实现：e8bec7b）

共同根因：并发任务的「归属」和「生命周期」没有显式建模。`AiClient` 的阻塞 IO 不响应协程取消；`MainViewModel` 里多个异步结果没有代号，谁后到谁覆盖；持久化、自动命名与用户切换会话之间的时序也未约束。方案分三块，建议按 6.2 → 6.1 → 6.3 的顺序做（先局部后主流程）。

### 6.1 给异步结果加「代号」，替代隐式的先后顺序（H6、H7、H8、M5、M6、M7）

在 `MainViewModel` 增加两代计数值：`aiGeneration`（每次 `launchAi` / 识别 / 点评自增）与 `consultEpoch`（每次新建/切换会话自增），并把可被顶掉的异步任务收敛成 `AiRun(job, generation, kind)`。

- `launchAi`：新请求先 `cancel()` 上一个 `currentAiRun`；`onProgress` / 增量文本 / 完成/失败回调写 `chat` 状态前校验 `run.generation == aiGeneration`，不匹配就丢弃（H6 的第二半：旧回答不再写进新会话）。
- `reviewProduct`：保存 `productReviewJob`，新请求先 cancel；写 `_productReview` 前比对 record id，不一致丢弃（H8）。
- `recognize` / `saveMeal`：分别加 `recognizing` / `saving` 原子标志（或在协程内先置位），重复入口直接返回；用户离开扫描页/结果页时 cancel 并清标志（M6、M7）。
- `persistConsult`：调用时同时捕获 `val sid = consultSessionId` 与 `val epoch = consultEpoch`；锁内按 `sid` 写，只有 `epoch` 未变时才回写 `consultSessionId` / `_currentConsultId`（H7）。
- `autoTitleConsult`：挪到 persist 完成之后触发，单轮会话也能拿到标题（M5）。

### 6.2 AiClient 的取消、截断与参数校验（H6、M3）

- `streamChat`：拿到连接后 `currentCoroutineContext()[Job]?.invokeOnCompletion { conn.disconnect() }`；读每一行前 `ensureActive()`；`postWithRetry` 的 `Thread.sleep` 换成 `delay`。三处一起改才能让「停止」真正断开连接并停止计费。
- 记录 `finish_reason` 与是否收到 `[DONE]`：`finish_reason=length` 或流没有终止标记时向上返回 `truncated=true`，由 ViewModel 提示「回答被截断」，不再当正常完成（M3 前半）。
- 工具参数 JSON 解析失败时回一条带错误说明的 tool 消息（`参数无效，请重新给出合法 JSON`），不要用空 `JSONObject()` 以默认参数执行（M3 后半）。

### 6.3 记忆写入 hook 切回主线程（M4）

`AgentTools` 的记忆 hook 改为 `viewModelScope.launch(Dispatchers.Main)` 后再处理，`ArrayDeque` / `HashMap` 只在主线程访问，消除与 `flushMemoryBacklog` 的竞争。

### 6.4 验证与风险

- 每条先写复现测试：H6 用本地 `ServerSocket`/MockWebServer 慢速 SSE，取消后断言连接断开、回调不再触发；H8 用可控延迟的两个 `reviewProduct`，断言晚到的 A 结果不覆盖 B；M6/M7 用并发调用入口断言只写一条。
- 6.1 会改动 `MainViewModel` 主流程，需要真机回归：连续追问、中途停止、切换/新建会话、连续识别、连续保存。
- 预计改动集中在 `app/vm/MainViewModel.kt`、`app/ai/AiClient.kt`、`app/ai/AgentTools.kt`，不涉及表结构与备份格式。

### 6.5 实现结果与偏差（e8bec7b）

- 6.1：`MainViewModel` 增加按话题的 `aiGeneration`（`ConcurrentHashMap`）与会话代号 `consultEpoch`；`stopAi` 也自增代号，停止后在途结果不再写状态。`reviewProduct` 保存 Job 并按记录身份校验。识别与保存分别用 `_ui.processing`、`mealSaving` 单飞标志；`mealSaving` 用 `@Volatile` + `finally` 复位。`consultSessionId` 补 `@Volatile`（IO 协程写入、主线程读取）。
- 6.2：`streamChat` 改 `suspend`，注册取消回调、读前 `ensureActive()`；`finish_reason` 与 `[DONE]` 交给纯函数 `StreamGuard.isTruncated`（单测 `StreamTruncatedTest`），结果经 `ConverseResult.truncated` 传回，界面用 `showMessage` 提示。工具参数非法时回 `INVALID_ARGS_RESULT` 且不计检索用量。
- 6.3：`offerMemory` 改为 `viewModelScope.launch`，队列只在主线程改动。
- 未做/待验证：① 未引入 MockWebServer，H6 的连接断开、H8 的晚到结果覆盖、M6/M7 的并发入口目前只有代码走查与纯函数单测，需要真机回归（停止生成、切换/新建会话、连续识别、连续保存）；② M6 的「离开扫描页/结果页时 cancel」未实现，当前依赖 `processing` 标志阻止重入，离开页面后请求仍会跑完并跳转结果页。

module: src/core/data/
level: L2
parent: ../../../CLAUDE.md
members:
  Entities.ts: Room 实体对应的 TS 类型与默认值（history/meal/memory/consult_session/water_log/ai_usage/custom_food/custom_standard/custom_gi/body_metric）
  DatabaseSchema.ts: 快照结构、各表自增序号、主键与唯一键校验、旧快照字段归一
  AppDatabase.ts: open/flush/close 与十个同步 DAO（内存读写 + IndexedDB 快照防抖落盘）
  EndpointPolicy.ts: 备份端点与服务地址合并规则（对应 EndpointPolicy.kt）
  ImagePaths.ts: 多图路径的换行编解码（对应 ImagePaths.kt）
  ScanImageStore.ts: images store 的原图/缩略图保存、显示 URL 缓存、按目录遍历与恢复
  MealReviewStore.ts: 按餐/按天 AI 点评的签名缓存与持久化（对应 MealReviewStore.kt）
  MealBackupCodec.ts: 餐食备份条目的手写 JSON 编解码与字符串转义（对应 MealBackupCodec.kt）
  MealMigrations.ts: 旧快照的列回填（meal.updatedAt、history.isSample/source、consult_session.pinned）
  BackupDedupe.ts: 五类记录的内容键与库内去重（对应 BackupDedupe.kt）
  ScanSessions.ts: 扫描会话 45 分钟/跨天分组、按天分组、标题与提问/展示辅助（对应 ScanSessions.kt）
  MemoryRepository.ts: 记忆写入规范化、同类合并、整理与摘要（对应 MemoryRepository.kt 与 MemoryDao 组合）
  AiSettings.ts: AI Provider 预设、思考/风格/语言枚举与能力判定（对应 AiSettings.kt）
  SettingsStore.ts: localStorage 设置读写、默认值与备份设置导出（对应 SettingsRepository.kt，键名与 Android 一致）
  Zip.ts: 最小 ZIP 读写（写出 STORE；读取 STORE + DEFLATE，使用 CompressionStream/DecompressionStream）
  Backup.ts: 完整/增量收集、打包、解析、导入合并与去重清理（对应 Backup.kt）
  index.ts: 数据层公开入口（后续 ViewModel/AI 层只从这里导入）
  AppDatabase.test.ts: 各 DAO 的排序/自增 id/更新删除/唯一键、快照持久化与重开 13 个用例
  Backup.test.ts: 导出结构、往返导入、去重、设置与 Key 合并、增量、错误路径 12 个用例
  MemoryRepository.test.ts: 记忆写入、恢复、合并、归档、冲突 8 个用例
  Migrations.test.ts: ImagePaths、MealBackupCodec、旧快照回填 12 个用例
  ScanImageStore.test.ts: 原图/缩略图命名、覆盖、多图、复制、显示 URL 与清理 14 个用例
  ScanSessions.test.ts: 日期分组、会话分组、标题与提问文本 11 个用例
  SettingsStore.test.ts: 默认值、AI 配置判定、备份合并规则与自定义存储 15 个用例
protocol: 变更时更新此头部，然后检查 web/CLAUDE.md
---

# 数据层说明

Android `app/data` 的 TypeScript 对照移植。上层（ViewModel / AI 客户端）只从 `./index.ts` 导入，不要直接依赖实现文件名。

## 架构：内存同步数据库 + IndexedDB 异步持久化

- `AppDatabase.open()` 从 IndexedDB 库 `nutrilens` 的 `snapshots` store（key `main`）读取整份快照到内存；没有快照时初始化空库。
- 十个 DAO（`history`、`meal`、`memory`、`consultSession`、`water`、`aiUsage`、`customFood`、`customStandard`、`customGlycemic`、`bodyMetric`）以及 `reviewStore`、`images` 都挂在 `AppDatabase` 实例上。DAO 方法**同步**读写内存并返回数组/对象（不是 Promise），方法名与 Kotlin DAO 对齐：`all()`、`observeAll()`（Web 返回数组，不是 Flow）、`insert`（返回自增 id，`custom_food`/`custom_standard`/`custom_gi` 的 id 是字符串，`insert` 返回 void）、`update`、`deleteById`、`clearAll` 等。
- 每次写操作调用 `markDirty()`，在微任务里把整份快照 `put` 回 `snapshots/main`（多次写合并为一次）。`await db.flush()` 等待所有已调度的写落盘，并把最近一次写错误抛出；`await db.close()` 先 flush 再关库；`AppDatabase.destroy(name)` 删除整个库（测试/清空数据用）。
- 快照包含各表记录、每表自增序号（`nextIds`）、扫描会话等派生状态、`meal reviews`（按餐/按天点评）与 `savedAt`。`snapshotCopy()` 返回可安全修改的副本。
- 快照里的旧数据由 `DatabaseSchema.normalizeSnapshot` 与 `MealMigrations.backfillSnapshotTables` 归一（等价 Room 迁移 1→16 中需要数据变换的部分）；其余只是「加表/加列」，缺省值在读取/插入时补齐。Web 端不维护 SQL schema 版本号。

## 设置（localStorage）

- `SettingsStore` 用 `localStorage` 存设置，键名与 Android DataStore 偏好键一致（`ai_provider`、`ai_base_url`、`ai_api_key`、`ai_model`、`ai_temperature`、`ai_max_tokens`、`ai_thinking`、`ai_web_search`、`ai_recognition`、`ai_custom_prompt`、`memory_enabled`、`ai_style`、`ai_language` 等，完整清单见 `SETTINGS_KEYS`）。
- 传入 `SettingsStorage`（默认 `localStorage`）即可在测试或任意存储后端复用；`MemorySettingsStorage` 是测试用实现。
- **安全边界**：`ai_api_key` 以明文存浏览器本地存储，同源下任何脚本都可读，无法防 XSS 或设备被他人使用。Web 端不做加密或系统级保护；用户应使用受限 Key、定期更换，勿在公用设备上保存。密钥不会上传到本应用自己的服务器（项目无后端），请求只发往用户配置的服务商端点；备份默认包含 API Key（`includeApiKey` 可关，导出界面应提示文件不要外传）。
- 备份里的设置项由 `exportSettings(includeApiKey)` 导出，与 Android 的备份键集合对齐；`EndpointPolicy.merge` 保证「本机 baseUrl 为空时采用备份端点，否则只有地址一致才采纳备份里的 Key」。

## 图片（IndexedDB `images` store）

- 图片用 `images` store 保存：key 是稳定路径标识（`scans/scan_<ts>.jpg`、`meals/meal_<ts>.jpg`、`ingredients/latest_ingredient.jpg`、`ingredients/…` 等），value 是图片 Blob/File；`ScanImageStore` 同时提供 `getBlob`、`getDataUrl`、`getDisplayUrl`（缓存 object URL，`revokeDisplayUrl`/`revokeAllDisplayUrls` 释放）、`exists`、`delete`、`deleteAll`、`clearHistoryImages`、`listAllPaths`/`listHistoryImages`/`listMealImages`/`listIngredientImages`、`latestIngredientPath`、`saveAllForHistory`/`saveAllForMeal`、`copyToMeal`、`saveRestoredImage`。`ImageStore` 是 `ScanImageStore` 的别名。
- 与 Android 的差异：Android 的 `File`/`filesDir` 绝对路径换成 store key；同一张图只存一份 Blob，对象 URL 只在运行时存在。备份导入时把图片以新路径写入（不覆盖本机已有文件），记录里的路径由 `Backup.importArchive` 重写。
- 多图仍用换行拼接的单个 TEXT 字段存储（`ImagePaths.parse/join/primary`）。
- 写入时对 JPEG 原图/缩略图不做压缩转码（`saveForHistory`/`saveForMeal` 按扩展名保存传入的 Blob；`saveAllForMeal` 等生成缩略图标记供展示/备份遍历）。需要显示用 `getDisplayUrl` 或 `getDataUrl`。

## 备份（Backup.ts）

- 格式与 Android 兼容：`backup.json` 根结构 `{ format: 'nutrilens-backup', version: 1, ... }`、`images/<basename>` 图片、`meal_reviews/*.json` 点评。导出 zip 条目用 STORE（不压缩）；读取支持 STORE 与 DEFLATE。ZIP 读写不依赖第三方库，使用 `CompressionStream('deflate-raw')`/`DecompressionStream('deflate-raw')`（Node 测试环境同样可用）。
- 限额与 Android 一致：单图片条目 48 MB（`MAX_IMAGE_BYTES`）、其它条目 20 MB（`MAX_ENTRY_BYTES`）、最多 10000 条（`MAX_ENTRIES`）、解压总量 4 GB（`MAX_EXPANDED_BYTES`）。
- 公开 API：
  - `collectBackup(db, settings, { includeApiKey?, since?, now? }): Promise<ExportData>`
  - `packBackup(data, now?): Uint8Array`
  - `exportBackup(db, settings, options?): Promise<{ filename, blob, counts }>`（增量文件名 `nutrilens-增量-….zip`）
  - `readArchive(input: Uint8Array | Blob): Promise<ParsedArchive>`
  - `importArchive(db, settings, archive, now?): Promise<BackupStats>`
  - `importBackup(db, settings, input: Uint8Array | Blob, now?): Promise<BackupStats>`
  - `purgeDuplicateRecords(db): PurgeResult`（去重并返回被删记录关联的图片路径）
- 导入是追加语义：按内容键去重（history=`createdAt+kind+title+rawText`，meal=`eatenAt+mealType+itemsJson`，memory=`category+trim(content)`，consult=`createdAt+title+messagesJson`，water=`at+ml`），已有则跳过并计入 `skipped*`；导入后与升级后按 `backup_dedupe_version` 清理库内重复（保留 id 更小的一条）；示例/旧示例按内容去重。
- 与 Android 的差异：没有 MediaStore / 文件选择器，导出返回 `Blob` 与文件名，由 UI 负责触发下载或 `showSaveFilePicker`；导入由调用方把 `File`/`ArrayBuffer` 转成 `Uint8Array | Blob` 传入。解析在内存中完成（Android 流式解压到 cacheDir），大备份会占用相应内存；受上述限额保护。备份不包含 `custom_food`（与 Android 一致，旧版遗留表）。
- 增量备份：`collectBackup(..., { since })` 收集 `since` 之后新增的 history（`createdAt`）与 meal（`updatedAt`），按 `updatedAt` 收集 consult、按 `at` 收集 water、按 `max(firstSeenAt,lastSeenAt)` 收集活动 memory；`last_backup_at`、`backup_prompted_at` 在 `SettingsStore`；提醒逻辑留给上层 ViewModel（Android 的 `maybePromptBackup` 不在此层移植）。
- 设置项合并：`EndpointPolicy.merge` + `SettingsStore` 中导出/导入逻辑；本机 baseUrl 为空时采用备份端点，否则只在地址一致时采纳备份 Key。`importArchive` 对备份里没有或为空的 API Key 保留本机值。

## 扫描会话与点评

- `ScanSessions.group(items, gapMs=45min)` 按 createdAt 倒序，45 分钟内且同一天相邻记录合并为一次会话；`groupByDay(items, timeZone?)` 按自然日倒序分组；`dayTitle`/`title`/`daySummary`/`cardSummary`/`displayVerdictTitle`/`displayName`/`filterByName`/`dayReviewQuestion` 为展示与提问辅助（时间默认按系统本地时区，dayTitle/groupByDay 可传 IANA 时区）。
- `MealReviewStore` 保存按餐（`meal:<id>`）与按天（`day:<date>`）的 AI 点评，带签名缓存（签名变化视为失效）；`loadMeal/loadDay` 返回 `StoredReview | null`；`bindPersistence` 在 AppDatabase 里把改动写回快照。
- `MemoryRepository` 组合 `MemoryDao` 与引擎 `MemoryConsolidator`（`plan(records, now, staleDays?)`）和 `MemoryDigest`：`remember(category, content, source, now?)` 做规范化（trim、合并空白、去尾部句号、截断 80 字），同分类完全相同内容才合并并累加 mentions；`consolidate(now?)` 应用合并/归档/冲突标注；`digest()` 生成注入模型的摘要。
- `MealMigrations` 只做旧快照字段回填；`MealBackupCodec` 与 `MealBackupCodec.decode` 负责餐食备份条目 JSON 往返。

## 未移植 / 留给上层

- Android 中依赖 `Context`/`File`/`MediaStore`/`NotificationManager` 的部分：下载到「下载/NutriLens」目录、文件选择器、备份提醒通知、DataStore 加密等。Web 端由 UI 层使用 `<a download>`、`File`/`showOpenFilePicker` 或 IndexedDB 等价实现，本层只返回 Blob/文件名/设置状态。
- Android 的 `Backup.collect` 流式写 `OutputStream` 等价替换为 `collectBackup` → `packBackup` → `Blob`，大数据量时的峰值内存高于 Android。
- 不做跨标签页同步：每个标签页各自持有内存快照，写入 IndexedDB 采用最后写入覆盖整份快照的方式；多标签页同时编辑时后写者覆盖先写者（上层若支持多标签页需自行提示刷新或限制单标签页编辑）。
- `observeAll()` 等像 Flow 一样的观察接口改为普通数组读取，上层 ViewModel 如需响应式可自行包一层订阅（数据层每次写后都会更新内存）。

## 测试

`pnpm test` / `pnpm typecheck`，数据层共 85 个用例（7 个测试文件），使用 `fake-indexeddb` 与独立库名隔离；测试后 `db.close()` + `AppDatabase.destroy(name)` 清理。测试环境不依赖 Node 专有 API（ZIP 读取也走 Web Streams），`typecheck` 使用 DOM 类型。

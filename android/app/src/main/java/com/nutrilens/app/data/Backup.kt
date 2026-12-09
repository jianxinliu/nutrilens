package com.nutrilens.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first

/**
 * 本地数据备份 / 恢复。
 *
 * 打包成一个 zip：`backup.json`（历史、餐食、咨询、饮水、记忆、AI 用量、AI 点评、设置与偏好）
 * + `images/` 下的原始标签照片。
 * 全部在设备内完成，不上传任何数据。导入采用「新增」语义：不会删除现有数据；
 * 识别/餐食/记忆/咨询/饮水若内容键已存在则跳过，避免覆盖安装后再导入翻倍。
 */
object Backup {

    const val FORMAT = "nutrilens-backup"
    const val VERSION = 1
    const val DEFAULT_FILE_NAME = "nutrilens-backup.zip"

    /** 单个非图片条目（backup.json 等）解压上限。 */
    private const val MAX_ENTRY_BYTES = 20L * 1024 * 1024
    /** 单个图片条目解压上限；照片是原图，留出较大余量。 */
    private const val MAX_IMAGE_BYTES = 48L * 1024 * 1024
    /**
     * 解压总量兜底。备份体积由用户自己的数据量决定，早期按 64 MB 一刀切会把数据多的用户
     * 挡在恢复流程之外，这里只作为防止异常归档写满磁盘的上限。
     */
    private const val MAX_EXPANDED_BYTES = 4L * 1024 * 1024 * 1024
    private const val MAX_ENTRIES = 10_000

    /** 一次导出要写出的内容。先收集文件引用，写 zip 时再流式读取，避免整包进内存。 */
    internal data class ExportData(
        val rootJson: String,
        val images: List<ExportImage>,
        val counts: ExportCounts
    )

    internal data class ExportImage(val name: String, val file: File)

    /** 本次导出包含的记录条数，用于增量备份的空包判断与提示。 */
    data class ExportCounts(
        val history: Int = 0,
        val meals: Int = 0,
        val consults: Int = 0,
        val water: Int = 0,
        val memories: Int = 0,
        val usage: Int = 0,
        val customGi: Int = 0,
        val bodyMetrics: Int = 0
    ) {
        val total: Int get() = history + meals + consults + water + memories + usage + customGi + bodyMetrics
    }

    /** 读取归档的结果：backup.json 原文 + 已解压到临时目录的图片。 */
    internal class ParsedArchive(
        val rootJson: String,
        val images: Map<String, File>,
        val expandedBytes: Long
    )

    /**
     * 写入系统「下载」目录下的 NutriLens 子目录，返回给用户看的相对路径。
     * Android 10 及以上用 MediaStore，无需存储权限；更早版本退回应用专属外部目录（同样无需权限）。
     */
    fun writeToDownloads(context: Context, fileName: String, write: (java.io.OutputStream) -> Unit): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/NutriLens")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法在下载目录创建备份文件")
            try {
                resolver.openOutputStream(uri)?.use { write(it) }
                    ?: throw IllegalStateException("无法写入下载目录的备份文件")
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "下载/NutriLens/$fileName"
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "NutriLens").apply { mkdirs() }
        val file = File(dir, fileName)
        java.io.FileOutputStream(file).use(write)
        return file.absolutePath
    }

    data class Stats(
        val history: Int = 0,
        val memories: Int = 0,
        val meals: Int = 0,
        val images: Int = 0,
        val consults: Int = 0,
        val water: Int = 0,
        /** 恢复的自定义食品标准条数。 */
        val customStandards: Int = 0,
        /** 恢复的 AI 补充升糖指数条数。 */
        val customGi: Int = 0,
        /** 恢复的身体指标记录条数。 */
        val bodyMetrics: Int = 0,
        /** 因内容已存在而跳过的识别记录条数。 */
        val skippedHistory: Int = 0,
        /** 因内容已存在而跳过的餐食条数。 */
        val skippedMeals: Int = 0,
        val skippedMemories: Int = 0,
        val skippedConsults: Int = 0,
        val skippedWater: Int = 0,
        /** 恢复的 AI 用量记录条数。 */
        val usage: Int = 0,
        val skippedUsage: Int = 0
    )

    /** 收集要导出的数据（不写文件）。增量备份若 counts.total == 0，调用方可直接跳过写文件。 */
    internal suspend fun collect(
        historyDao: HistoryDao,
        memoryDao: MemoryDao,
        mealDao: MealDao,
        consultDao: ConsultSessionDao,
        waterDao: WaterDao,
        settings: SettingsRepository,
        customStandardDao: CustomStandardDao,
        customGlycemicDao: CustomGlycemicDao,
        bodyMetricDao: BodyMetricDao,
        aiUsageDao: AiUsageDao,
        reviewStore: MealReviewStore,
        includeApiKey: Boolean,
        since: Long = 0L
    ): ExportData {
        // since > 0 时只导出该时间点之后新增的记录、餐食、咨询与记忆（增量备份）
        val history = historyDao.observeAll().first().filter { it.createdAt > since }
        val memories = memoryDao.allActive().filter { maxOf(it.firstSeenAt, it.lastSeenAt) > since }
        val meals = mealDao.observeAll().first().filter { maxOf(it.createdAt, it.updatedAt) > since }
        val consults = consultDao.observeAll().first().filter { it.updatedAt > since }
        val water = waterDao.observeAll().first().filter { it.at > since }
        val usage = aiUsageDao.observeAll().first().filter { it.createdAt > since }
        val cfg = settings.aiSettingsFlow.first()

        val historyArr = JSONArray()
        val mealArr = JSONArray()
        val imageEntries = LinkedHashMap<String, File>()
        history.forEach { h ->
            historyArr.put(JSONObject().apply {
                put("createdAt", h.createdAt)
                put("title", h.title)
                put("rawText", h.rawText)
                put("verdictLevel", h.verdictLevel)
                put("verdictTitle", h.verdictTitle)
                put("verdictSummary", h.verdictSummary)
                put("energyKJ", h.energyKJ)
                put("sodiumMg", h.sodiumMg)
                put("sugarG", h.sugarG)
                put("kind", h.kind)
                put("subtitle", h.subtitle)
                put("isSample", h.isSample)
                put("source", h.source)
                val names = ImagePaths.parse(h.imagePath).mapNotNull { path ->
                    val file = File(path)
                    if (!file.isFile) return@mapNotNull null
                    val name = file.name
                    imageEntries[name] = file
                    name
                }
                if (names.isNotEmpty()) {
                    put("image", names.first())
                    if (names.size > 1) put("images", JSONArray(names))
                }
            })
        }
        val memoryArr = JSONArray()
        memories.forEach { m ->
            memoryArr.put(JSONObject().apply {
                put("category", m.category)
                put("content", m.content)
                put("source", m.source)
                put("firstSeenAt", m.firstSeenAt)
                put("lastSeenAt", m.lastSeenAt)
                put("mentions", m.mentions)
            })
        }
        meals.forEach { meal ->
            val names = ImagePaths.parse(meal.imagePath).mapNotNull { path ->
                val file = File(path)
                if (!file.isFile) return@mapNotNull null
                val name = file.name
                imageEntries[name] = file
                name
            }
            mealArr.put(JSONObject(MealBackupCodec.encode(meal, names)))
        }
        val consultArr = JSONArray()
        consults.forEach { c ->
            consultArr.put(JSONObject().apply {
                put("title", c.title)
                put("messagesJson", c.messagesJson)
                put("createdAt", c.createdAt)
                put("updatedAt", c.updatedAt)
            })
        }
        val waterArr = JSONArray()
        water.forEach { w ->
            waterArr.put(JSONObject().apply {
                put("at", w.at)
                put("ml", w.ml)
            })
        }
        val usageArr = JSONArray()
        usage.forEach { u ->
            usageArr.put(JSONObject().apply {
                put("createdAt", u.createdAt)
                put("purpose", u.purpose)
                put("provider", u.provider)
                put("model", u.model)
                put("requests", u.requests)
                put("promptTokens", u.promptTokens)
                put("cacheHitTokens", u.cacheHitTokens)
                put("cacheMissTokens", u.cacheMissTokens)
                put("completionTokens", u.completionTokens)
                put("reasoningTokens", u.reasoningTokens)
                put("searchCalls", u.searchCalls)
                put("fetchCalls", u.fetchCalls)
                put("costYuan", u.costYuan ?: JSONObject.NULL)
                put("elapsedMs", u.elapsedMs)
                put("ok", u.ok)
                put("note", u.note)
            })
        }
        val settingsObj = JSONObject().apply {
            put("provider", cfg.provider)
            put("baseUrl", cfg.baseUrl)
            put("model", cfg.model)
            put("temperature", cfg.temperature)
            put("maxTokens", cfg.maxTokens)
            put("thinking", cfg.thinking)
            put("showThinking", cfg.showThinking)
            put("answerStyle", cfg.answerStyle)
            put("webSearch", cfg.webSearch)
            put("aiRecognition", cfg.aiRecognition)
            put("language", cfg.language)
            put("customPrompt", cfg.customPrompt)
            // 是否写入 API Key 由导出界面决定（默认写入，便于换机后直接使用）；
            // 备份文件可能被转发或存进云盘，界面上要提示用户自行保管
            if (includeApiKey) put("apiKey", cfg.apiKey)
            put("themeMode", settings.themeModeFlow.first())
            put("fontSize", settings.fontSizeFlow.first())
            put("visualStyle", settings.visualStyleFlow.first())
            put("syncLauncherIcon", settings.syncLauncherIconFlow.first())
            // 本地偏好：不带上这些，换机恢复后会出现「记忆回来了但记忆开关还是关的」
            put("memoryEnabled", settings.memoryEnabledFlow.first())
            put("waterCupMl", settings.waterCupMlFlow.first())
            put("dietSchoolId", settings.dietSchoolIdFlow.first())
            // 「认识你」和记忆授权只问一次的引导状态，恢复后不该重弹
            put("profileIntroDone", settings.profileIntroDoneFlow.first())
            put("memoryConsentAsked", settings.memoryConsentAskedFlow.first())
            // 记忆整理的时间与摘要：界面上会显示「上次整理…」，换机后应保留
            put("memoryTidyAt", settings.memoryLastTidyAt())
            put("memoryTidySummary", settings.memoryTidySummaryFlow.first())
            // 提醒节流用的时间点，跟着用户走，换机后不会立刻又被提醒一遍
            put("lastBackupAt", settings.lastBackupAtFlow.first())
            put("backupPromptedAt", settings.backupPromptedAt())
            put("weekReportShownAt", settings.lastWeekReportShownAt())
        }
        val standardArr = JSONArray()
        customStandardDao.all().forEach { c ->
            standardArr.put(JSONObject().apply {
                put("code", c.code)
                put("year", c.year)
                put("title", c.title)
                put("category", c.category)
                put("kind", c.kind)
                put("scope", c.scope)
                put("keyPointsJson", c.keyPointsJson)
                put("grades", c.grades)
                put("howToPick", c.howToPick)
                put("relatedJson", c.relatedJson)
                put("sourcesJson", c.sourcesJson)
                put("createdAt", c.createdAt)
            })
        }
        // 按天点评：AI 生成过的内容，重新生成要再花一次调用费用，备份时一并带走
        val reviewArr = JSONArray()
        reviewStore.allDays()
            .filterValues { it.createdAt > since }
            .forEach { (dateKey, r) ->
                reviewArr.put(JSONObject().apply {
                    put("dateKey", dateKey)
                    put("signature", r.signature)
                    put("createdAt", r.createdAt)
                    put("text", r.text)
                })
            }
        val giArr = JSONArray()
        customGlycemicDao.all().filter { it.createdAt > since }.forEach { g ->
            giArr.put(JSONObject().apply {
                put("id", g.id)
                put("name", g.name)
                put("category", g.category)
                put("gi", g.gi)
                put("note", g.note)
                put("source", g.source)
                put("createdAt", g.createdAt)
            })
        }
        // 身体指标按 at 判断增量；血压的第二项存在 second。
        val bodyArr = JSONArray()
        bodyMetricDao.all().filter { it.at > since }.forEach { b ->
            bodyArr.put(JSONObject().apply {
                put("kind", b.kind)
                put("value", b.value)
                b.second?.let { put("second", it) }
                put("at", b.at)
                put("note", b.note)
            })
        }
        val root = JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("incremental", since > 0)
            put("since", since)
            put("history", historyArr)
            put("meals", mealArr)
            put("consults", consultArr)
            put("water", waterArr)
            put("memories", memoryArr)
            put("usage", usageArr)
            put("reviews", reviewArr)
            put("settings", settingsObj)
            put("customStandards", standardArr)
            put("customGi", giArr)
            put("bodyMetrics", bodyArr)
        }

        return ExportData(
            rootJson = root.toString(),
            images = imageEntries.map { (name, file) -> ExportImage(name, file) },
            counts = ExportCounts(
                history = history.size,
                meals = meals.size,
                consults = consults.size,
                water = water.size,
                memories = memories.size,
                usage = usage.size,
                customGi = giArr.length(),
                bodyMetrics = bodyArr.length()
            )
        )
    }

    /** 流式写出 zip。不设归档体积上限：备份大小只应受本机数据量限制。 */
    internal fun writeZip(data: ExportData, out: java.io.OutputStream) {
        val zip = ZipOutputStream(out)
        zip.putNextEntry(ZipEntry("backup.json"))
        zip.write(data.rootJson.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
        data.images.forEach { image ->
            zip.putNextEntry(ZipEntry("images/${image.name}"))
            image.file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        // 不 close：底层流由调用方管理（MediaStore / 文件选择器 / 临时文件）
        zip.finish()
        zip.flush()
    }

    /**
     * 单遍读取归档：backup.json 读进内存，图片直接解压到 [tempDir]，避免把整包图片同时放进内存。
     * 调用方负责在导入结束后删除 [tempDir]。
     */
    internal fun readArchive(input: InputStream, tempDir: File): ParsedArchive {
        require(tempDir.isDirectory || tempDir.mkdirs()) { "无法创建备份临时目录：${tempDir.absolutePath}" }
        var rootJson: String? = null
        val images = LinkedHashMap<String, File>()
        var expanded = 0L

        fun account(bytes: Int) {
            expanded += bytes
            require(expanded <= MAX_EXPANDED_BYTES) { "备份解压后超过限制" }
        }

        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            var count = 0
            while (entry != null) {
                count++
                require(count <= MAX_ENTRIES) { "备份文件条目过多（最多 $MAX_ENTRIES 个）" }
                val name = entry.name
                if (!entry.isDirectory) {
                    when {
                        name == "backup.json" -> {
                            rootJson = String(zip.readBounded(MAX_ENTRY_BYTES, ::account), Charsets.UTF_8)
                        }
                        name.startsWith("images/") -> {
                            val imageName = name.removePrefix("images/").takeIf { it.isNotBlank() }
                            if (imageName != null) {
                                // 图片直接落到临时目录，导入时再拷到 filesDir
                                val file = File(tempDir, File(imageName).name)
                                file.outputStream().use { out -> zip.copyBoundedTo(out, MAX_IMAGE_BYTES, ::account) }
                                images[imageName] = file
                            } else {
                                zip.copyBoundedTo(null, MAX_ENTRY_BYTES, ::account)
                            }
                        }
                        else -> zip.copyBoundedTo(null, MAX_ENTRY_BYTES, ::account)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val json = rootJson ?: throw IllegalArgumentException("不是有效的备份文件：缺少 backup.json")
        return ParsedArchive(json, images, expanded)
    }

    /** 从流里恢复（新增语义；内容键去重）。图片先落到缓存临时目录，结束后删除。 */
    suspend fun import(
        context: Context,
        input: InputStream,
        historyDao: HistoryDao,
        memoryDao: MemoryDao,
        mealDao: MealDao,
        consultDao: ConsultSessionDao,
        waterDao: WaterDao,
        settings: SettingsRepository,
        customStandardDao: CustomStandardDao,
        customGlycemicDao: CustomGlycemicDao,
        bodyMetricDao: BodyMetricDao,
        aiUsageDao: AiUsageDao,
        reviewStore: MealReviewStore
    ): Stats {
        val tempDir = File(context.cacheDir, "backup-import-${System.currentTimeMillis()}")
        return try {
            importArchive(
                context = context,
                archive = readArchive(input, tempDir),
                historyDao = historyDao,
                memoryDao = memoryDao,
                mealDao = mealDao,
                consultDao = consultDao,
                waterDao = waterDao,
                settings = settings,
                customStandardDao = customStandardDao,
                customGlycemicDao = customGlycemicDao,
                bodyMetricDao = bodyMetricDao,
                aiUsageDao = aiUsageDao,
                reviewStore = reviewStore
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private suspend fun importArchive(
        context: Context,
        archive: ParsedArchive,
        historyDao: HistoryDao,
        memoryDao: MemoryDao,
        mealDao: MealDao,
        consultDao: ConsultSessionDao,
        waterDao: WaterDao,
        settings: SettingsRepository,
        customStandardDao: CustomStandardDao,
        customGlycemicDao: CustomGlycemicDao,
        bodyMetricDao: BodyMetricDao,
        aiUsageDao: AiUsageDao,
        reviewStore: MealReviewStore
    ): Stats {
        val obj = JSONObject(archive.rootJson)
        require(obj.optString("format") == FORMAT) { "不是本应用的备份文件" }
        require(obj.optInt("version", 0) <= VERSION) { "备份文件版本过新，请先升级应用" }

        // 同一条记录可能重复引用同一张图片，这里按「子目录 + 文件名」复用已恢复的路径
        val restoredImages = HashMap<String, String>()

        fun restoreImage(name: String?, subdirectory: String): String? {
            if (name.isNullOrBlank()) return null
            val cacheKey = "$subdirectory/$name"
            restoredImages[cacheKey]?.let { return it }
            val source = archive.images[name] ?: return null
            val dir = File(context.filesDir, subdirectory).apply { mkdirs() }
            val f = File(dir, "restored_${System.currentTimeMillis()}_${File(name).name}")
            // 临时目录与 filesDir 在同一分区，优先移动而不是复制，避免导入时图片占两份磁盘
            val moved = runCatching { source.renameTo(f) }.getOrDefault(false)
            if (!moved) {
                source.inputStream().use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            }
            return f.absolutePath.also { restoredImages[cacheKey] = it }
        }

        var historyCount = 0
        var skippedHistory = 0
        var imageCount = 0
        var standardCount = 0
        val existingHistoryKeys = historyDao.all().mapTo(mutableSetOf()) { h ->
            if (h.isSample) BackupDedupe.sampleHistoryKey(h.kind, h.title, h.rawText)
            else BackupDedupe.historyKey(h)
        }
        obj.optJSONArray("history")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val createdAt = o.optLong("createdAt")
                val title = o.optString("title")
                val rawText = o.optString("rawText")
                val kind = o.optString("kind", HistoryEntity.KIND_NUTRITION)
                val isSample = isSampleFlag(o.opt("isSample"))
                // 示例记录按内容去重：新设备启动时自动播入的示例与本机生成时间不同，内容一致
                val key = if (isSample) BackupDedupe.sampleHistoryKey(kind, title, rawText)
                else BackupDedupe.historyKey(createdAt, kind, title, rawText)
                if (!existingHistoryKeys.add(key)) {
                    skippedHistory++
                    continue
                }
                val names = backupImageNames(o)
                val restoredPaths = names.mapNotNull { restoreImage(it, "scans") }
                imageCount += restoredPaths.size
                historyDao.insert(
                    HistoryEntity(
                        createdAt = createdAt,
                        title = title,
                        rawText = rawText,
                        verdictLevel = o.optString("verdictLevel", "unknown"),
                        verdictTitle = o.optString("verdictTitle"),
                        verdictSummary = o.optString("verdictSummary"),
                        energyKJ = o.optInt("energyKJ"),
                        sodiumMg = o.optInt("sodiumMg"),
                        sugarG = o.optDouble("sugarG", 0.0),
                        imagePath = ImagePaths.join(restoredPaths),
                        kind = kind,
                        subtitle = o.optString("subtitle"),
                        isSample = isSample,
                        source = o.optString("source")
                    )
                )
                historyCount++
            }
        }
        var mealCount = 0
        var skippedMeals = 0
        val existingMeals = mealDao.all()
        val existingMealKeys = existingMeals.mapTo(mutableSetOf(), BackupDedupe::mealKey)
        val existingByIdentity = existingMeals.associateBy(BackupDedupe::mealIdentityKey).toMutableMap()
        obj.optJSONArray("meals")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                // 先在内存中解码并判断去重/更新，不提前落盘图片，防止跳过时误删复用图片或留下孤立文件
                val parsed = runCatching {
                    MealBackupCodec.decode(o.toString(), imagePath = null)
                }.getOrNull() ?: continue
                val exactKey = BackupDedupe.mealKey(parsed)
                if (exactKey in existingMealKeys) {
                    skippedMeals++
                    continue
                }
                val identityKey = BackupDedupe.mealIdentityKey(parsed)
                val matchedExisting = existingByIdentity[identityKey]
                if (matchedExisting != null) {
                    // 同餐不同内容：仅当备份中的版本更新更晚时，原地更新该餐（保留本地已有图片）
                    val existingRev = maxOf(matchedExisting.createdAt, matchedExisting.updatedAt)
                    val importedRev = maxOf(parsed.createdAt, parsed.updatedAt)
                    if (importedRev > existingRev) {
                        val updated = parsed.copy(
                            id = matchedExisting.id,
                            imagePath = matchedExisting.imagePath ?: run {
                                val paths = backupImageNames(o).mapNotNull { restoreImage(it, "meals") }
                                imageCount += paths.size
                                ImagePaths.join(paths)
                            }
                        )
                        mealDao.update(updated)
                        existingMealKeys.add(exactKey)
                        existingByIdentity[identityKey] = updated
                        mealCount++
                    } else {
                        skippedMeals++
                    }
                    continue
                }
                val names = backupImageNames(o)
                val restoredPaths = names.mapNotNull { restoreImage(it, "meals") }
                imageCount += restoredPaths.size
                val inserted = parsed.copy(imagePath = ImagePaths.join(restoredPaths))
                val newId = mealDao.insert(inserted)
                existingMealKeys.add(exactKey)
                existingByIdentity[identityKey] = inserted.copy(id = newId)
                mealCount++
            }
        }
        var consultCount = 0
        var skippedConsults = 0
        val existingConsultKeys = consultDao.all().mapTo(mutableSetOf(), BackupDedupe::consultKey)
        obj.optJSONArray("consults")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val json = o.optString("messagesJson")
                if (json.isBlank()) continue
                val title = o.optString("title").ifBlank { "历史对话" }
                val createdAt = o.optLong("createdAt", System.currentTimeMillis())
                val key = BackupDedupe.consultKey(createdAt, title, json)
                if (!existingConsultKeys.add(key)) {
                    skippedConsults++
                    continue
                }
                runCatching {
                    consultDao.insert(
                        ConsultSessionEntity(
                            title = title,
                            messagesJson = json,
                            createdAt = createdAt,
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                    consultCount++
                }
            }
        }
        var waterCount = 0
        var skippedWater = 0
        val existingWaterKeys = waterDao.all().mapTo(mutableSetOf(), BackupDedupe::waterKey)
        obj.optJSONArray("water")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ml = o.optInt("ml", 0)
                if (ml <= 0) continue
                val at = o.optLong("at", System.currentTimeMillis())
                val key = BackupDedupe.waterKey(at, ml)
                if (!existingWaterKeys.add(key)) {
                    skippedWater++
                    continue
                }
                runCatching {
                    waterDao.insert(WaterEntity(at = at, ml = ml))
                    waterCount++
                }
            }
        }
        var memoryCount = 0
        var skippedMemories = 0
        val existingMemoryKeys = memoryDao.all().mapTo(mutableSetOf(), BackupDedupe::memoryKey)
        obj.optJSONArray("memories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val content = o.optString("content").trim()
                if (content.isEmpty()) continue
                val category = o.optString("category", "knowledge")
                val key = BackupDedupe.memoryKey(category, content)
                if (!existingMemoryKeys.add(key)) {
                    skippedMemories++
                    continue
                }
                runCatching {
                    memoryDao.insert(
                        MemoryEntity(
                            category = category,
                            content = content,
                            source = o.optString("source", "backup"),
                            firstSeenAt = o.optLong("firstSeenAt", System.currentTimeMillis()),
                            lastSeenAt = o.optLong("lastSeenAt", System.currentTimeMillis()),
                            mentions = o.optInt("mentions", 1)
                        )
                    )
                    memoryCount++
                }
            }
        }
        // AI 用量与费用历史：属于用户数据，换机后应一起带过去
        var usageCount = 0
        var skippedUsage = 0
        obj.optJSONArray("usage")?.let { arr ->
            val existingUsageKeys = aiUsageDao.observeAll().first()
                .mapTo(mutableSetOf(), BackupDedupe::usageKey)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val createdAt = o.optLong("createdAt", 0L)
                if (createdAt <= 0L) continue
                val purpose = o.optString("purpose")
                val requests = o.optInt("requests", 1)
                val key = BackupDedupe.usageKey(createdAt, purpose, requests)
                if (!existingUsageKeys.add(key)) {
                    skippedUsage++
                    continue
                }
                runCatching {
                    aiUsageDao.insert(
                        AiUsageEntity(
                            createdAt = createdAt,
                            purpose = purpose,
                            provider = o.optString("provider"),
                            model = o.optString("model"),
                            requests = requests,
                            promptTokens = o.optLong("promptTokens"),
                            cacheHitTokens = o.optLong("cacheHitTokens"),
                            cacheMissTokens = o.optLong("cacheMissTokens"),
                            completionTokens = o.optLong("completionTokens"),
                            reasoningTokens = o.optLong("reasoningTokens"),
                            searchCalls = o.optInt("searchCalls"),
                            fetchCalls = o.optInt("fetchCalls"),
                            costYuan = if (o.isNull("costYuan")) null else o.optDouble("costYuan"),
                            elapsedMs = o.optLong("elapsedMs"),
                            ok = o.optBoolean("ok", true),
                            note = o.optString("note")
                        )
                    )
                    usageCount++
                }
            }
        }
        obj.optJSONObject("settings")?.let { s ->
            val current = settings.aiSettingsFlow.first()
            val importedBaseUrl = s.optString("baseUrl", current.baseUrl)
            val destination = EndpointPolicy.merge(
                current = EndpointPolicy.Destination(
                    provider = current.provider,
                    baseUrl = current.baseUrl,
                    model = current.model,
                    apiKey = current.apiKey
                ),
                imported = EndpointPolicy.Destination(
                    provider = s.optString("provider", current.provider),
                    baseUrl = importedBaseUrl,
                    model = s.optString("model", current.model),
                    apiKey = s.optString("apiKey")
                )
            )
            settings.setAiSettings(
                current.copy(
                    provider = destination.provider,
                    baseUrl = destination.baseUrl,
                    model = destination.model,
                    apiKey = destination.apiKey,
                    temperature = s.optDouble("temperature", current.temperature),
                    maxTokens = s.optInt("maxTokens", current.maxTokens),
                    thinking = s.optString("thinking", current.thinking),
                    showThinking = s.optBoolean("showThinking", current.showThinking),
                    answerStyle = s.optString("answerStyle", current.answerStyle),
                    webSearch = s.optBoolean("webSearch", current.webSearch),
                    aiRecognition = s.optBoolean("aiRecognition", current.aiRecognition),
                    language = s.optString("language", current.language),
                    customPrompt = s.optString("customPrompt", current.customPrompt)
                )
            )
            s.optString("themeMode").takeIf { it.isNotBlank() }?.let { settings.setThemeMode(it) }
            s.optString("fontSize").takeIf { it.isNotBlank() }?.let { settings.setFontSize(it) }
            s.optString("visualStyle").takeIf { it.isNotBlank() }?.let { settings.setVisualStyle(it) }
            if (s.has("syncLauncherIcon")) settings.setSyncLauncherIcon(s.optBoolean("syncLauncherIcon"))
            // 旧备份没有这几项，缺失时保留本机设置，不要覆盖成默认值
            if (s.has("memoryEnabled")) settings.setMemoryEnabled(s.optBoolean("memoryEnabled"))
            if (s.has("waterCupMl")) s.optInt("waterCupMl").takeIf { it > 0 }?.let { settings.setWaterCupMl(it) }
            s.optString("dietSchoolId").takeIf { it.isNotBlank() }?.let { settings.setDietSchoolId(it) }
            // 引导状态：恢复后不该再弹一次「认识你」或记忆授权说明
            if (s.has("profileIntroDone")) settings.setProfileIntroDone(s.optBoolean("profileIntroDone"))
            if (s.has("memoryConsentAsked")) settings.setMemoryConsentAsked(s.optBoolean("memoryConsentAsked"))
            // 记忆整理记录只有备份里带了才写回，避免把本机的整理摘要清空
            if (s.has("memoryTidySummary") || s.has("memoryTidyAt")) {
                settings.setMemoryTidy(
                    at = s.optLong("memoryTidyAt", 0L),
                    summary = s.optString("memoryTidySummary")
                )
            }
            // 提醒节流时间点：取两边更晚的一个，避免恢复旧备份把本机已有的记录往回拨
            val localLastBackup = settings.lastBackupAtFlow.first()
            val importedLastBackup = s.optLong("lastBackupAt", 0L)
            if (importedLastBackup > localLastBackup) settings.setLastBackupAt(importedLastBackup)
            settings.setBackupPromptedAt(maxOf(settings.backupPromptedAt(), s.optLong("backupPromptedAt", 0L)))
            settings.setLastWeekReportShownAt(maxOf(settings.lastWeekReportShownAt(), s.optLong("weekReportShownAt", 0L)))
        }
        // 按天点评：本地没有或备份里的更新时才写回，避免覆盖新生成的内容
        obj.optJSONArray("reviews")?.let { arr ->
            val imported = (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                ImportedReview(
                    dateKey = o.optString("dateKey"),
                    signature = o.optString("signature"),
                    createdAt = o.optLong("createdAt", 0L),
                    text = o.optString("text")
                )
            }
            mergeReviews(imported, reviewStore.allDays()).forEach { r ->
                runCatching { reviewStore.saveDay(r.dateKey, StoredReview(r.text, r.signature, r.createdAt)) }
            }
        }
        obj.optJSONArray("customStandards")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val code = o.optString("code").takeIf { it.isNotBlank() } ?: continue
                val title = o.optString("title")
                if (title.isBlank()) continue
                customStandardDao.insert(
                    CustomStandardEntity(
                        code = code,
                        year = o.optString("year"),
                        title = title,
                        category = o.optString("category"),
                        kind = o.optString("kind", "国家标准"),
                        scope = o.optString("scope"),
                        keyPointsJson = o.optString("keyPointsJson", "[]"),
                        grades = o.optString("grades"),
                        howToPick = o.optString("howToPick"),
                        relatedJson = o.optString("relatedJson", "[]"),
                        sourcesJson = o.optString("sourcesJson", "[]"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                standardCount++
            }
        }
        var giCount = 0
        obj.optJSONArray("customGi")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
                val gi = o.optDouble("gi", 0.0)
                if (gi <= 0.0 || gi > 110.0) continue
                customGlycemicDao.insert(
                    CustomGlycemicEntity(
                        id = id,
                        name = name,
                        category = o.optString("category", "其他"),
                        gi = gi,
                        note = o.optString("note"),
                        source = o.optString("source"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                giCount++
            }
        }
        var bodyCount = 0
        obj.optJSONArray("bodyMetrics")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kind = com.nutrilens.engine.BodyMetricKind.fromKey(o.optString("kind")) ?: continue
                val value = o.optDouble("value", 0.0)
                if (!value.isFinite() || value <= 0.0) continue
                val second = if (o.has("second")) o.optDouble("second", 0.0).takeIf { it.isFinite() && it > 0.0 } else null
                if (kind == com.nutrilens.engine.BodyMetricKind.BLOOD_PRESSURE && second == null) continue
                bodyMetricDao.insert(
                    BodyMetricEntity(
                        kind = kind.key,
                        value = value,
                        second = second,
                        at = o.optLong("at", System.currentTimeMillis()),
                        note = o.optString("note")
                    )
                )
                bodyCount++
            }
        }
        return Stats(
            history = historyCount,
            memories = memoryCount,
            meals = mealCount,
            images = imageCount,
            consults = consultCount,
            water = waterCount,
            customStandards = standardCount,
            customGi = giCount,
            bodyMetrics = bodyCount,
            usage = usageCount,
            skippedHistory = skippedHistory,
            skippedMeals = skippedMeals,
            skippedMemories = skippedMemories,
            skippedConsults = skippedConsults,
            skippedWater = skippedWater,
            skippedUsage = skippedUsage
        )
    }

    /** 备份文件里的一条按天点评。 */
    internal data class ImportedReview(
        val dateKey: String,
        val signature: String,
        val createdAt: Long,
        val text: String
    )

    /**
     * 决定哪些按天点评要写回本地：本地没有、或备份里的更新时间更晚。
     * 备份文件来自外部，日期键只接受字母、数字、下划线与连字符，避免被拼成路径写到别处。
     */
    internal fun mergeReviews(
        imported: List<ImportedReview>,
        existing: Map<String, StoredReview>
    ): List<ImportedReview> =
        imported.filter { it.dateKey.matches(REVIEW_KEY_PATTERN) && it.text.isNotBlank() }
            .filter { (existing[it.dateKey]?.createdAt ?: -1L) < it.createdAt }

    private val REVIEW_KEY_PATTERN = Regex("[0-9A-Za-z_-]{1,32}")

    data class PurgeResult(
        val historyRemoved: Int,
        val mealsRemoved: Int,
        val memoriesRemoved: Int = 0,
        val consultsRemoved: Int = 0,
        val waterRemoved: Int = 0,
        val imagePaths: List<String> = emptyList()
    ) {
        val totalRemoved: Int
            get() = historyRemoved + mealsRemoved + memoriesRemoved + consultsRemoved + waterRemoved
    }

    /**
     * 清理库里内容键重复的识别/餐食/记忆/咨询/饮水，保留 id 更小的一条。
     * 返回删除条数与可删的本地图片路径（由调用方删文件）。
     */
    suspend fun purgeDuplicateRecords(
        historyDao: HistoryDao,
        mealDao: MealDao,
        memoryDao: MemoryDao,
        consultDao: ConsultSessionDao,
        waterDao: WaterDao
    ): PurgeResult {
        val histories = historyDao.all()
        val historyDupes = BackupDedupe.duplicateHistoryIds(histories).toSet()
        val historyPaths = histories.filter { it.id in historyDupes }.flatMap { ImagePaths.parse(it.imagePath) }
        historyDupes.forEach { historyDao.deleteById(it) }

        val meals = mealDao.all()
        val mealDupes = BackupDedupe.duplicateMealIds(meals).toSet()
        val mealPaths = meals.filter { it.id in mealDupes }.flatMap { ImagePaths.parse(it.imagePath) }
        mealDupes.forEach { mealDao.deleteById(it) }

        val memoryDupes = BackupDedupe.duplicateMemoryIds(memoryDao.all())
        memoryDupes.forEach { memoryDao.deleteById(it) }

        val consultDupes = BackupDedupe.duplicateConsultIds(consultDao.all())
        consultDupes.forEach { consultDao.deleteById(it) }

        val waterDupes = BackupDedupe.duplicateWaterIds(waterDao.all())
        waterDupes.forEach { waterDao.deleteById(it) }

        return PurgeResult(
            historyRemoved = historyDupes.size,
            mealsRemoved = mealDupes.size,
            memoriesRemoved = memoryDupes.size,
            consultsRemoved = consultDupes.size,
            waterRemoved = waterDupes.size,
            imagePaths = (historyPaths + mealPaths).filter { it.isNotBlank() }
        )
    }
}

/** 备份里单图用 image，多图用 images 数组；二者并存时合并去重，保留顺序。 */
private fun backupImageNames(o: JSONObject): List<String> {
    val out = LinkedHashSet<String>()
    o.optString("image").takeIf { it.isNotBlank() }?.let { out += it }
    o.optJSONArray("images")?.let { arr ->
        for (i in 0 until arr.length()) {
            arr.optString(i).takeIf { it.isNotBlank() }?.let { out += it }
        }
    }
    return out.toList()
}

/** 导出写的是布尔值，旧备份可能没有该字段；兼容布尔与数字两种写法。 */
internal fun isSampleFlag(raw: Any?): Boolean = when (raw) {
    is Boolean -> raw
    is Number -> raw.toInt() != 0
    else -> false
}

private fun JSONObject.optNullableDouble(name: String): Double? =
    if (!has(name) || isNull(name)) null else optDouble(name).takeIf(Double::isFinite)

/** 有上限地读取一个 zip 条目，可同时累计整体解压量。 */
private fun InputStream.readBounded(limit: Long, onBytes: (Int) -> Unit = {}): ByteArray {
    val out = ByteArrayOutputStream()
    copyBoundedTo(out, limit, onBytes)
    return out.toByteArray()
}

/** 有上限地复制/丢弃一个 zip 条目；[out] 为 null 时只读取并计数。 */
private fun InputStream.copyBoundedTo(out: java.io.OutputStream?, limit: Long, onBytes: (Int) -> Unit = {}) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var count = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        count += read
        require(count <= limit) { "备份内容超过 ${limit / 1024 / 1024} MB 限制" }
        onBytes(read)
        out?.write(buffer, 0, read)
    }
}

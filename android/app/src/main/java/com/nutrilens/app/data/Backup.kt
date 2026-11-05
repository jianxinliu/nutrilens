package com.nutrilens.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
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
 * 打包成一个 zip：`backup.json`（历史、记忆、AI 设置、外观设置）+ `images/` 下的原始标签照片。
 * 全部在设备内完成，不上传任何数据。导入采用「新增」语义：不会删除现有数据；
 * 识别/餐食/记忆/咨询/饮水若内容键已存在则跳过，避免覆盖安装后再导入翻倍。
 */
object Backup {

    const val FORMAT = "nutrilens-backup"
    const val VERSION = 1
    const val DEFAULT_FILE_NAME = "nutrilens-backup.zip"
    private const val MAX_ARCHIVE_BYTES = 50L * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 20L * 1024 * 1024
    private const val MAX_EXPANDED_BYTES = 64L * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 48L * 1024 * 1024
    private const val MAX_ENTRIES = 2_000

    internal fun readArchiveBytes(input: InputStream, limit: Long = MAX_ARCHIVE_BYTES): ByteArray = input.readBounded(limit)

    /**
     * 写入系统「下载」目录下的 NutriLens 子目录，返回给用户看的相对路径。
     * Android 10 及以上用 MediaStore，无需存储权限；更早版本退回应用专属外部目录（同样无需权限）。
     */
    fun writeToDownloads(context: Context, bytes: ByteArray, fileName: String): String {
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
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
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
        file.writeBytes(bytes)
        return file.absolutePath
    }

    data class Stats(
        val history: Int = 0,
        val memories: Int = 0,
        val meals: Int = 0,
        val images: Int = 0,
        val consults: Int = 0,
        val water: Int = 0,
        /** 因内容已存在而跳过的识别记录条数。 */
        val skippedHistory: Int = 0,
        /** 因内容已存在而跳过的餐食条数。 */
        val skippedMeals: Int = 0,
        val skippedMemories: Int = 0,
        val skippedConsults: Int = 0,
        val skippedWater: Int = 0
    )

    suspend fun export(
        context: Context,
        historyDao: HistoryDao,
        memoryDao: MemoryDao,
        mealDao: MealDao,
        consultDao: ConsultSessionDao,
        waterDao: WaterDao,
        settings: SettingsRepository,
        includeApiKey: Boolean,
        since: Long = 0L
    ): ByteArray {
        // since > 0 时只导出该时间点之后新增的记录、餐食、咨询与记忆（增量备份）
        val history = historyDao.observeAll().first().filter { it.createdAt > since }
        val memories = memoryDao.allActive().filter { maxOf(it.firstSeenAt, it.lastSeenAt) > since }
        val meals = mealDao.observeAll().first().filter { it.createdAt > since }
        val consults = consultDao.observeAll().first().filter { it.updatedAt > since }
        val water = waterDao.observeAll().first().filter { it.at > since }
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
                val path = h.imagePath
                if (path != null && File(path).isFile) {
                    val name = File(path).name
                    put("image", name)
                    imageEntries[name] = File(path)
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
            val path = meal.imagePath
            val imageName = if (path != null && File(path).isFile) {
                File(path).name.also { imageEntries[it] = File(path) }
            } else null
            mealArr.put(JSONObject(MealBackupCodec.encode(meal, imageName)))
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
        val settingsObj = JSONObject().apply {
            put("provider", cfg.provider)
            put("baseUrl", cfg.baseUrl)
            put("model", cfg.model)
            put("temperature", cfg.temperature)
            put("maxTokens", cfg.maxTokens)
            put("thinking", cfg.thinking)
            put("webSearch", cfg.webSearch)
            put("aiRecognition", cfg.aiRecognition)
            put("language", cfg.language)
            put("customPrompt", cfg.customPrompt)
            // API Key 默认不写进备份文件：备份可能被转发或存到云盘
            if (includeApiKey) put("apiKey", cfg.apiKey)
            put("themeMode", settings.themeModeFlow.first())
            put("fontSize", settings.fontSizeFlow.first())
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
            put("settings", settingsObj)
        }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(root.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            imageEntries.forEach { (name, file) ->
                zip.putNextEntry(ZipEntry("images/$name"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** 预读 zip 里的记录+记忆条数，用于「没有新增内容」的判断。 */
    fun peekCounts(bytes: ByteArray): Int {
        require(bytes.size <= MAX_ARCHIVE_BYTES) { "备份文件超过 ${MAX_ARCHIVE_BYTES / 1024 / 1024} MB 限制" }
        var n = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var count = 0
            var total = 0L
            var e = zip.nextEntry
            while (e != null) {
                count++
                require(count <= MAX_ENTRIES) { "备份文件条目过多（最多 $MAX_ENTRIES 个）" }
                if (e.name == "backup.json") {
                    val data = zip.readBounded(MAX_ENTRY_BYTES) { total += it; require(total <= MAX_EXPANDED_BYTES) { "备份解压后超过限制" } }
                    val o = JSONObject(String(data, Charsets.UTF_8))
                    n = (o.optJSONArray("history")?.length() ?: 0) +
                        (o.optJSONArray("meals")?.length() ?: 0) +
                        (o.optJSONArray("consults")?.length() ?: 0) +
                        (o.optJSONArray("water")?.length() ?: 0) +
                        (o.optJSONArray("memories")?.length() ?: 0)
                } else if (!e.isDirectory) {
                    val limit = if (e.name.startsWith("images/")) MAX_IMAGE_BYTES else MAX_ENTRY_BYTES
                    zip.readBounded(limit) { total += it; require(total <= MAX_EXPANDED_BYTES) { "备份解压后超过限制" } }
                }
                zip.closeEntry()
                e = zip.nextEntry
            }
        }
        return n
    }

    suspend fun import(
        context: Context,
        bytes: ByteArray,
        historyDao: HistoryDao,
        memoryDao: MemoryDao,
        mealDao: MealDao,
        consultDao: ConsultSessionDao,
        waterDao: WaterDao,
        settings: SettingsRepository
    ): Stats {
        require(bytes.size <= MAX_ARCHIVE_BYTES) { "备份文件超过 ${MAX_ARCHIVE_BYTES / 1024 / 1024} MB 限制" }
        var root: JSONObject? = null
        val images = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            var count = 0
            var total = 0L
            while (entry != null) {
                count++
                require(count <= MAX_ENTRIES) { "备份文件条目过多（最多 $MAX_ENTRIES 个）" }
                val name = entry.name
                if (!entry.isDirectory) {
                    val limit = if (name.startsWith("images/")) MAX_IMAGE_BYTES else MAX_ENTRY_BYTES
                    val data = zip.readBounded(limit) {
                        total += it
                        require(total <= MAX_EXPANDED_BYTES) { "备份解压后超过限制" }
                    }
                    when {
                        name == "backup.json" -> root = JSONObject(String(data, Charsets.UTF_8))
                        name.startsWith("images/") -> images[name.removePrefix("images/")] = data
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val obj = root ?: throw IllegalArgumentException("不是有效的备份文件：缺少 backup.json")
        require(obj.optString("format") == FORMAT) { "不是本应用的备份文件" }
        require(obj.optInt("version", 0) <= VERSION) { "备份文件版本过新，请先升级应用" }

        fun restoreImage(name: String?, subdirectory: String): String? {
            if (name.isNullOrBlank()) return null
            val data = images[name] ?: return null
            val dir = File(context.filesDir, subdirectory).apply { mkdirs() }
            val f = File(dir, "restored_${System.currentTimeMillis()}_${File(name).name}")
            f.writeBytes(data)
            return f.absolutePath
        }

        var historyCount = 0
        var skippedHistory = 0
        var imageCount = 0
        val existingHistoryKeys = historyDao.all().mapTo(mutableSetOf(), BackupDedupe::historyKey)
        obj.optJSONArray("history")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val createdAt = o.optLong("createdAt")
                val title = o.optString("title")
                val rawText = o.optString("rawText")
                val kind = o.optString("kind", HistoryEntity.KIND_NUTRITION)
                val key = BackupDedupe.historyKey(createdAt, kind, title, rawText)
                if (!existingHistoryKeys.add(key)) {
                    skippedHistory++
                    continue
                }
                val imgName = o.optString("image").takeIf { it.isNotBlank() }
                val restored = restoreImage(imgName, "scans")
                if (restored != null) imageCount++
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
                        imagePath = restored,
                        kind = kind,
                        subtitle = o.optString("subtitle")
                    )
                )
                historyCount++
            }
        }
        var mealCount = 0
        var skippedMeals = 0
        val existingMealKeys = mealDao.all().mapTo(mutableSetOf(), BackupDedupe::mealKey)
        obj.optJSONArray("meals")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val restored = restoreImage(o.optString("image").takeIf { it.isNotBlank() }, "meals")
                val meal = runCatching { MealBackupCodec.decode(o.toString(), restored) }.getOrNull() ?: continue
                val key = BackupDedupe.mealKey(meal)
                if (!existingMealKeys.add(key)) {
                    skippedMeals++
                    // 跳过时不要留下刚写出的孤立图片
                    if (restored != null) runCatching { File(restored).delete() }
                    continue
                }
                if (restored != null) imageCount++
                mealDao.insert(meal)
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
        obj.optJSONObject("settings")?.let { s ->
            val current = settings.aiSettingsFlow.first()
            val importedBaseUrl = s.optString("baseUrl", current.baseUrl)
            val sameEndpoint = importedBaseUrl.trimEnd('/') == current.baseUrl.trimEnd('/')
            settings.setAiSettings(
                current.copy(
                    provider = s.optString("provider", current.provider),
                    // Never pair this device's credential with a destination from an imported archive.
                    baseUrl = if (sameEndpoint) importedBaseUrl else current.baseUrl,
                    model = s.optString("model", current.model),
                    temperature = s.optDouble("temperature", current.temperature),
                    maxTokens = s.optInt("maxTokens", current.maxTokens),
                    thinking = s.optString("thinking", current.thinking),
                    webSearch = s.optBoolean("webSearch", current.webSearch),
                    aiRecognition = s.optBoolean("aiRecognition", current.aiRecognition),
                    language = s.optString("language", current.language),
                    customPrompt = s.optString("customPrompt", current.customPrompt),
                    // 备份里没有 Key 时保留当前设备上已配置的 Key
                    apiKey = if (sameEndpoint) s.optString("apiKey").takeIf { it.isNotBlank() } ?: current.apiKey else current.apiKey
                )
            )
            s.optString("themeMode").takeIf { it.isNotBlank() }?.let { settings.setThemeMode(it) }
            s.optString("fontSize").takeIf { it.isNotBlank() }?.let { settings.setFontSize(it) }
        }
        return Stats(
            history = historyCount,
            memories = memoryCount,
            meals = mealCount,
            images = imageCount,
            consults = consultCount,
            water = waterCount,
            skippedHistory = skippedHistory,
            skippedMeals = skippedMeals,
            skippedMemories = skippedMemories,
            skippedConsults = skippedConsults,
            skippedWater = skippedWater
        )
    }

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
        val historyPaths = histories.mapNotNull { if (it.id in historyDupes) it.imagePath else null }
        historyDupes.forEach { historyDao.deleteById(it) }

        val meals = mealDao.all()
        val mealDupes = BackupDedupe.duplicateMealIds(meals).toSet()
        val mealPaths = meals.mapNotNull { if (it.id in mealDupes) it.imagePath else null }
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

private fun JSONObject.optNullableDouble(name: String): Double? =
    if (!has(name) || isNull(name)) null else optDouble(name).takeIf(Double::isFinite)

private fun InputStream.readBounded(limit: Long, onBytes: (Int) -> Unit = {}): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var count = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) break
        count += read
        require(count <= limit) { "备份内容超过 ${limit / 1024 / 1024} MB 限制" }
        onBytes(read)
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

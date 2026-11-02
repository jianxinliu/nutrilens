package com.nutrilens.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first

/**
 * 本地数据备份 / 恢复。
 *
 * 打包成一个 zip：`backup.json`（历史、记忆、AI 设置、外观设置）+ `images/` 下的原始标签照片。
 * 全部在设备内完成，不上传任何数据。导入采用「新增」语义：不会删除现有数据，重复导入会产生重复记录。
 */
object Backup {

    const val FORMAT = "nutrilens-backup"
    const val VERSION = 1
    const val DEFAULT_FILE_NAME = "nutrilens-backup.zip"

    data class Stats(val history: Int = 0, val memories: Int = 0, val images: Int = 0)

    suspend fun export(
        context: Context,
        historyDao: HistoryDao,
        memoryDao: MemoryDao,
        settings: SettingsRepository,
        includeApiKey: Boolean,
        since: Long = 0L
    ): ByteArray {
        // since > 0 时只导出该时间点之后新增的记录与记忆（增量备份）
        val history = historyDao.observeAll().first().filter { it.createdAt > since }
        val memories = memoryDao.allActive().filter { it.firstSeenAt > since }
        val cfg = settings.aiSettingsFlow.first()

        val historyArr = JSONArray()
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
        var n = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (e.name == "backup.json") {
                    val o = JSONObject(String(zip.readBytes(), Charsets.UTF_8))
                    n = (o.optJSONArray("history")?.length() ?: 0) +
                        (o.optJSONArray("memories")?.length() ?: 0)
                } else if (!e.isDirectory) {
                    zip.skip(Long.MAX_VALUE)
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
        settings: SettingsRepository
    ): Stats {
        var root: JSONObject? = null
        val images = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    val data = zip.readBytes()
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

        val scanDir = File(context.filesDir, "scans").apply { mkdirs() }
        fun restoreImage(name: String?): String? {
            if (name.isNullOrBlank()) return null
            val data = images[name] ?: return null
            val f = File(scanDir, "restored_${System.currentTimeMillis()}_$name")
            f.writeBytes(data)
            return f.absolutePath
        }

        var historyCount = 0
        var imageCount = 0
        obj.optJSONArray("history")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val imgName = o.optString("image").takeIf { it.isNotBlank() }
                val restored = restoreImage(imgName)
                if (restored != null) imageCount++
                historyDao.insert(
                    HistoryEntity(
                        createdAt = o.optLong("createdAt"),
                        title = o.optString("title"),
                        rawText = o.optString("rawText"),
                        verdictLevel = o.optString("verdictLevel", "unknown"),
                        verdictTitle = o.optString("verdictTitle"),
                        verdictSummary = o.optString("verdictSummary"),
                        energyKJ = o.optInt("energyKJ"),
                        sodiumMg = o.optInt("sodiumMg"),
                        sugarG = o.optDouble("sugarG", 0.0),
                        imagePath = restored,
                        kind = o.optString("kind", HistoryEntity.KIND_NUTRITION),
                        subtitle = o.optString("subtitle")
                    )
                )
                historyCount++
            }
        }
        var memoryCount = 0
        obj.optJSONArray("memories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val content = o.optString("content").trim()
                if (content.isEmpty()) continue
                runCatching {
                    memoryDao.insert(
                        MemoryEntity(
                            category = o.optString("category", "knowledge"),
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
            settings.setAiSettings(
                current.copy(
                    provider = s.optString("provider", current.provider),
                    baseUrl = s.optString("baseUrl", current.baseUrl),
                    model = s.optString("model", current.model),
                    temperature = s.optDouble("temperature", current.temperature),
                    maxTokens = s.optInt("maxTokens", current.maxTokens),
                    thinking = s.optString("thinking", current.thinking),
                    webSearch = s.optBoolean("webSearch", current.webSearch),
                    aiRecognition = s.optBoolean("aiRecognition", current.aiRecognition),
                    language = s.optString("language", current.language),
                    customPrompt = s.optString("customPrompt", current.customPrompt),
                    // 备份里没有 Key 时保留当前设备上已配置的 Key
                    apiKey = s.optString("apiKey").takeIf { it.isNotBlank() } ?: current.apiKey
                )
            )
            s.optString("themeMode").takeIf { it.isNotBlank() }?.let { settings.setThemeMode(it) }
            s.optString("fontSize").takeIf { it.isNotBlank() }?.let { settings.setFontSize(it) }
        }
        return Stats(historyCount, memoryCount, imageCount)
    }
}

package com.nutrilens.app.vm

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nutrilens.app.NutriLensApp
import com.nutrilens.app.ai.AdvisorCapabilities
import com.nutrilens.app.ai.AgentPrompt
import com.nutrilens.app.ai.AiChatState
import com.nutrilens.app.ai.AiClient
import com.nutrilens.app.ai.AiMessage
import com.nutrilens.app.ai.HealthAdvisorPrompt
import com.nutrilens.app.ai.IngredientAdvisorPrompt
import com.nutrilens.app.ai.LabelVision
import com.nutrilens.app.ai.VisionLabel
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.MemoryEntity
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.Analyzer
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.IngredientParser
import com.nutrilens.engine.LabelParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen {
    // 底部导航主页面
    HOME, HISTORY, CONSULT, SETTINGS,
    // 二级 / 全屏页面
    SCAN, RESULT, MANUAL, ABOUT, AI, INGREDIENT_RESULT, ADDITIVES, USAGE, MEMORY,
    AI_SETTINGS, APPEARANCE
}

enum class ScanMode { NUTRITION, INGREDIENTS }

enum class AiTopic { NUTRITION, INGREDIENTS, GENERAL }

/** 识别来源：byAi=AI 看图；note=疑似错印、回退原因等备注。 */
data class RecognitionSource(val note: String = "")

/** 结果页上按记忆给出的提醒（由本地规则产生，不经过模型）。 */
data class MemoryAlert(val level: String, val title: String, val detail: String)

/** 模型想记住的一条信息，等用户确认；5 秒无操作自动保存。 */
data class PendingMemory(val id: String, val category: String, val content: String, val remainingSec: Int)

data class UiState(
    val screen: Screen = Screen.HOME,
    val processing: Boolean = false,
    val statusText: String = "",
    val error: String? = null,
    val debugText: String? = null,
    val aiTesting: Boolean = false,
    val aiTestMessage: String? = null,
    val scanMode: ScanMode = ScanMode.NUTRITION
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val application = app as NutriLensApp
    private val historyDao = application.historyDao
    private val aiUsageDao = application.aiUsageDao

    /** AI 用量记录（新的在前）。 */
    val aiUsage: StateFlow<List<com.nutrilens.app.data.AiUsageEntity>> =
        aiUsageDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clearAiUsage() {
        viewModelScope.launch(Dispatchers.IO) { aiUsageDao.clearAll() }
    }

    /** 设置页模型下拉的列表状态；key = provider|baseUrl，换提供商或地址后旧列表不再有效。 */
    data class ModelListState(
        val key: String = "",
        val models: List<String> = emptyList(),
        val loading: Boolean = false,
        val error: String? = null
    )

    private val _modelList = MutableStateFlow(ModelListState())
    val modelList: StateFlow<ModelListState> = _modelList.asStateFlow()
    private val modelCache = mutableMapOf<String, List<String>>()
    private var modelJob: Job? = null

    private fun modelKey(cfg: AiSettings) = "${cfg.provider}|${cfg.baseUrl.trim().trimEnd('/')}"

    /** 拉取模型列表；同一 provider+baseUrl 成功过就直接用缓存，force=true 时重新拉。 */
    fun loadModels(cfg: AiSettings, force: Boolean = false) {
        val key = modelKey(cfg)
        if (!force) {
            modelCache[key]?.let { _modelList.value = ModelListState(key, it); return }
            if (_modelList.value.key == key && _modelList.value.loading) return
        }
        if (cfg.baseUrl.isBlank()) {
            _modelList.value = ModelListState(key, error = "请先填写 Base URL")
            return
        }
        modelJob?.cancel()
        _modelList.value = ModelListState(key, loading = true)
        modelJob = viewModelScope.launch {
            val result = AiClient.listModels(cfg)
            if (_modelList.value.key != key) return@launch
            result.onSuccess {
                modelCache[key] = it
                _modelList.value = ModelListState(key, it)
            }.onFailure {
                _modelList.value = ModelListState(key, error = it.message ?: it.javaClass.simpleName)
            }
        }
    }

    /** 切换 provider / baseUrl 时清掉不匹配的列表（缓存保留，切回来时可直接复用）。 */
    fun resetModels(cfg: AiSettings) {
        val key = modelKey(cfg)
        if (_modelList.value.key == key) return
        modelJob?.cancel()
        _modelList.value = modelCache[key]?.let { ModelListState(key, it) } ?: ModelListState(key)
    }
    private val settings = application.settings
    private val scanImages = application.scanImages

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _result = MutableStateFlow<AnalysisResult?>(null)
    val result: StateFlow<AnalysisResult?> = _result.asStateFlow()

    /** 配料表识别结果（与营养成分分析分开保存）。 */
    private val _ingredientResult = MutableStateFlow<IngredientAnalysis?>(null)
    val ingredientResult: StateFlow<IngredientAnalysis?> = _ingredientResult.asStateFlow()

    /** 当前营养成分结果对应的原图路径（手动输入时为 null）。 */
    private val _resultImage = MutableStateFlow<String?>(null)
    val resultImage: StateFlow<String?> = _resultImage.asStateFlow()
    /** 结果页标题：识别出的产品名，没有就用默认标题。 */
    private val _resultTitle = MutableStateFlow<String?>(null)
    val resultTitle: StateFlow<String?> = _resultTitle.asStateFlow()
    private val _ingredientTitle = MutableStateFlow<String?>(null)
    val ingredientTitle: StateFlow<String?> = _ingredientTitle.asStateFlow()

    /** 当前配料表结果对应的原图路径。 */
    private val _ingredientImage = MutableStateFlow<String?>(null)
    val ingredientImage: StateFlow<String?> = _ingredientImage.asStateFlow()

    /** 当前结果的识别来源备注（AI 看图，含疑似错印提示）。 */
    private val _resultSource = MutableStateFlow<RecognitionSource?>(null)
    val resultSource: StateFlow<RecognitionSource?> = _resultSource.asStateFlow()
    private val _ingredientSource = MutableStateFlow<RecognitionSource?>(null)
    val ingredientSource: StateFlow<RecognitionSource?> = _ingredientSource.asStateFlow()

    /** 最近一次 AI 识别耗时（仅在识别协程内读写）。 */
    @Volatile private var aiLastMs: Long = 0

    /**
     * AI 看图识别。超时、请求失败或输出无法解析时返回 null，由调用方提示重拍。
     */
    private suspend fun aiRecognize(
        bitmap: Bitmap,
        purpose: String,
        recheckIssues: List<String> = emptyList()
    ): VisionLabel? {
        val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrNull() ?: return null
        if (!cfg.canRecognize) return null
        val recheck = recheckIssues.isNotEmpty()
        _ui.update { it.copy(statusText = if (recheck) "数值对不上，AI 正在复核…" else "AI 正在读取标签…") }
        val t0 = System.currentTimeMillis()
        val res = if (recheck) {
            // 复核时开低强度思考，让模型逐行比对；失败不影响第一次的结果
            AiClient.recognize(cfg, bitmap, LabelVision.SYSTEM_PROMPT, LabelVision.recheckText(recheckIssues),
                LabelVision.RECHECK_TIMEOUT_MS, purpose,
                thinking = if (cfg.isDeepSeek) AiSettings.THINKING_LOW else AiSettings.THINKING_OFF)
        } else {
            AiClient.recognize(cfg, bitmap, LabelVision.SYSTEM_PROMPT, LabelVision.USER_TEXT, LabelVision.TIMEOUT_MS, purpose)
        }
        aiLastMs = System.currentTimeMillis() - t0
        val label = res.getOrNull()?.let { LabelVision.parse(it) }
        android.util.Log.i("NutriLensAI", "recognize ${aiLastMs}ms ok=${label != null} err=${res.exceptionOrNull()?.message}\n${res.getOrNull()?.take(3000)}")
        if (label == null) {
            aiLastError = res.exceptionOrNull()?.message?.take(80) ?: "输出无法解析"
        }
        return label
    }

    /** 最近一次 AI 识别失败的原因（用于错误提示）。 */
    @Volatile private var aiLastError: String = ""

    /** 当前分析对应的标签原文（供 AI 上下文使用）。 */
    private var currentRawText: String = ""

    /** AI 看图识别出的产品名（历史标题、AI 上下文用）。 */
    private var currentProductName: String? = null

    /** 营养解读与配料表解读各自一份对话，互不覆盖。 */
    private val _ai = MutableStateFlow(AiChatState())
    private val _ingredientAi = MutableStateFlow(AiChatState())
    /** 独立入口的健康咨询会话。 */
    private val _generalAi = MutableStateFlow(AiChatState())
    private val _aiTopic = MutableStateFlow(AiTopic.NUTRITION)
    val aiTopic: StateFlow<AiTopic> = _aiTopic.asStateFlow()
    val ai: StateFlow<AiChatState> = combine(_aiTopic, _ai, _ingredientAi, _generalAi) { t, n, i, g ->
        when (t) {
            AiTopic.INGREDIENTS -> i
            AiTopic.GENERAL -> g
            AiTopic.NUTRITION -> n
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AiChatState())

    /** App 提供给模型的本地工具（扫描记录、添加剂库、营养素参考值、记忆）。 */
    private val agentTools by lazy {
        com.nutrilens.app.ai.AgentTools(historyDao, memoryRepo) { category, content -> offerMemory(category, content) }
    }

    /** 配料表原文（与营养标签原文分开，避免两种 AI 上下文串台）。 */
    private var ingredientRawText: String = ""

    /** 配料表识别出的产品名。 */
    private var ingredientProductName: String? = null

    private fun chatFlow(t: AiTopic): MutableStateFlow<AiChatState> = when (t) {
        AiTopic.INGREDIENTS -> _ingredientAi
        AiTopic.GENERAL -> _generalAi
        AiTopic.NUTRITION -> _ai
    }

    val aiSettings: StateFlow<AiSettings> =
        settings.aiSettingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, AiSettings())

    val history: StateFlow<List<HistoryEntity>> =
        historyDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---------------- 外观（主题 / 字体） ----------------

    /** 主题模式：system / light / dark */
    val themeMode: StateFlow<String> =
        settings.themeModeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "system")

    /** 字体大小档位：small / default / large / xlarge */
    val fontSize: StateFlow<String> =
        settings.fontSizeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "default")

    fun setThemeMode(mode: String) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setFontSize(size: String) {
        viewModelScope.launch { settings.setFontSize(size) }
    }

    // ---------------- 用户记忆 ----------------

    private val memoryRepo = application.memoryRepository
    private val memoryDao = application.memoryDao

    /** 当前有效记忆（我的记忆页用）。 */
    val memories: StateFlow<List<MemoryEntity>> =
        memoryRepo.memories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memoryEnabled: StateFlow<Boolean> =
        settings.memoryEnabledFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * 「认识你」卡片是否展示：没有填写过、且记忆里还没有个人信息时才展示。
     * 记忆开关打开后才有意义，否则写了也存不进去。
     */
    val showProfileIntro: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        memories, memoryEnabled,
        settings.profileIntroDoneFlow
    ) { list, enabled, done ->
        enabled && !done && list.none { it.category == com.nutrilens.engine.MemoryCategory.PROFILE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** 保存「认识你」卡片里的答案：逐个分类写入本地记忆。 */
    fun saveProfileIntro(answers: Map<String, String>) {
        viewModelScope.launch(Dispatchers.IO) {
            val pairs = listOf(
                com.nutrilens.engine.MemoryCategory.PROFILE to answers["age"]?.takeIf { it.isNotBlank() }?.let { "年龄段 $it" },
                com.nutrilens.engine.MemoryCategory.PROFILE to answers["sex"]?.takeIf { it.isNotBlank() && it != "不便透露" }?.let { "性别 $it" },
                com.nutrilens.engine.MemoryCategory.GOAL to answers["goal"]?.takeIf { it.isNotBlank() }?.let { "目标：$it" },
                com.nutrilens.engine.MemoryCategory.DIET to answers["diet"]?.takeIf { it.isNotBlank() && !it.contains("无忌口") }?.let { "饮食：$it" },
                com.nutrilens.engine.MemoryCategory.ALLERGY to answers["allergy"]?.takeIf { it.isNotBlank() && it != "无" }?.let { "避开：$it" }
            )
            pairs.forEach { (cat, text) ->
                if (text != null) runCatching { memoryRepo.remember(cat, text, source = "profile_intro") }
            }
            runCatching { settings.setProfileIntroDone(true) }
        }
    }

    /** 上次成功备份的时间；用于「每周提醒」和增量导出。 */
    val lastBackupAt: StateFlow<Long> =
        settings.lastBackupAtFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /**
     * 打开保存位置之前先判断增量备份是否有新增内容，避免系统文件选择器先建出空文件。
     * 没有新增时直接提示并跳过，不弹选择器。
     */
    fun prepareExport(incremental: Boolean, onProceed: () -> Unit) {
        if (!incremental) { onProceed(); return }
        viewModelScope.launch {
            val since = settings.lastBackupAtFlow.first()
            val hasNew = runCatching {
                historyDao.observeAll().first().any { it.createdAt > since } ||
                    memoryDao.allActive().any { it.firstSeenAt > since }
            }.getOrDefault(true)
            withContext(Dispatchers.Main) {
                if (hasNew) onProceed()
                else android.widget.Toast.makeText(
                    application, "没有新增的记录或记忆，无需备份", android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /** 导出备份到用户选定的文件（zip）。incremental=true 时只打包上次备份之后新增的内容。 */
    fun exportBackup(uri: android.net.Uri, includeApiKey: Boolean, incremental: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val since = if (incremental) settings.lastBackupAtFlow.first() else 0L
                val bytes = com.nutrilens.app.data.Backup.export(
                    application, historyDao, memoryDao, settings, includeApiKey, since
                )
                val root = com.nutrilens.app.data.Backup.peekCounts(bytes)
                if (incremental && root == 0) {
                    // 系统文件选择器已经建了一个空文件，这里删掉，避免留下空备份
                    runCatching { application.contentResolver.delete(uri, null, null) }
                    return@runCatching "没有新增的记录或记忆，无需备份"
                }
                application.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("无法写入所选文件")
                settings.setLastBackupAt(System.currentTimeMillis())
                if (incremental) "已导出增量备份（$root 条新增）" else "已导出完整备份"
            }.getOrElse { "导出失败：${it.message}" }
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(application, msg, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    /** 回到前台时检查：距上次备份超过 7 天则提醒一次（每周最多一次）。 */
    fun maybePromptBackup() {
        viewModelScope.launch {
            runCatching {
                val last = settings.lastBackupAtFlow.first()
                val prompted = settings.backupPromptedAt()
                val now = System.currentTimeMillis()
                val week = 7L * 24 * 60 * 60 * 1000
                if (historyDao.observeAll().first().isEmpty()) return@runCatching
                val lastTouch = if (last > 0) last else historyDao.observeAll().first().maxOf { it.createdAt }
                if (now - lastTouch < week) return@runCatching
                if (now - prompted < week) return@runCatching
                settings.setBackupPromptedAt(now)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        application,
                        "距上次备份已超过 7 天，建议到「我的 → 备份与恢复」导出增量备份",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    /** 从备份 zip 恢复（新增语义，不删除现有数据）。 */
    fun importBackup(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val bytes = application.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("无法读取所选文件")
                val st = com.nutrilens.app.data.Backup.import(
                    application, bytes, historyDao, memoryDao, settings
                )
                "已导入：记录 ${st.history} 条、记忆 ${st.memories} 条、图片 ${st.images} 张"
            }.getOrElse { "导入失败：${it.message}" }
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(application, msg, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    fun dismissProfileIntro() {
        viewModelScope.launch(Dispatchers.IO) { runCatching { settings.setProfileIntroDone(true) } }
    }

    val memoryConsentAsked: StateFlow<Boolean> =
        settings.memoryConsentAskedFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 上次整理记忆的结果摘要（我的记忆页展示）。 */
    val memoryTidySummary: StateFlow<String> =
        settings.memoryTidySummaryFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private var tidyJob: Job? = null

    /**
     * 应用回到前台时整理一次记忆：合并重复/包含、归档长期未再提的条目、标注互相矛盾的条目。
     * 最多每 6 小时一次；只在开启记忆后执行，且只操作本地数据。
     */
    fun maybeTidyMemories() = startTidy(force = false)

    /** 用户手动触发整理（不受 6 小时间隔限制）。 */
    fun tidyMemoriesNow() = startTidy(force = true)

    private fun startTidy(force: Boolean) {
        if (tidyJob?.isActive == true) return
        tidyJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                // 开关状态从持久化设置读，避免 ViewModel 刚创建、状态还没加载完就跳过
                if (!settings.memoryEnabledFlow.first()) return@runCatching
                val now = System.currentTimeMillis()
                if (!force && now - settings.memoryLastTidyAt() < TIDY_MIN_INTERVAL_MS) return@runCatching
                val r = memoryRepo.consolidate(now)
                val at = java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA)
                    .format(java.util.Date(now))
                val detail = if (!r.changed) "无重复或过期条目" else buildList {
                    if (r.merged > 0) add("合并 ${r.merged} 条")
                    if (r.archived > 0) add("归档 ${r.archived} 条")
                    if (r.conflicts > 0) add("标注 ${r.conflicts} 条冲突")
                }.joinToString("，")
                settings.setMemoryTidy(now, "上次整理：$at · $detail")
            }
        }
    }

    /** 当前结果页关联的记忆提醒。 */
    private val _memoryAlerts = MutableStateFlow<List<MemoryAlert>>(emptyList())
    val memoryAlerts: StateFlow<List<MemoryAlert>> = _memoryAlerts.asStateFlow()

    /** 等待用户确认的新记忆。 */
    private val _pendingMemories = MutableStateFlow<List<PendingMemory>>(emptyList())
    val pendingMemories: StateFlow<List<PendingMemory>> = _pendingMemories.asStateFlow()
    private val pendingMemoryJobs = HashMap<String, Job>()

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setMemoryEnabled(enabled) }
    }

    fun markMemoryConsentAsked() {
        viewModelScope.launch { settings.setMemoryConsentAsked(true) }
    }

    fun updateMemory(id: Long, content: String) {
        viewModelScope.launch(Dispatchers.IO) { runCatching { memoryRepo.updateContent(id, content) } }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { runCatching { memoryRepo.delete(id) } }
    }

    fun clearMemories() {
        viewModelScope.launch(Dispatchers.IO) { runCatching { memoryRepo.clear() } }
    }

    /** 模型请求记住一条信息：界面提示，5 秒无操作自动写入。 */
    private fun offerMemory(category: String, content: String) {
        if (!memoryEnabled.value) return
        val id = "${System.currentTimeMillis()}-${_pendingMemories.value.size}"
        _pendingMemories.update { it + PendingMemory(id, category, content, CONFIRM_SECONDS) }
        pendingMemoryJobs[id]?.cancel()
        pendingMemoryJobs[id] = viewModelScope.launch {
            for (s in (CONFIRM_SECONDS - 1) downTo 0) {
                kotlinx.coroutines.delay(1_000)
                _pendingMemories.update { list -> list.map { if (it.id == id) it.copy(remainingSec = s) else it } }
            }
            runCatching { memoryRepo.remember(category, content) }
            pendingMemoryJobs.remove(id)
            _pendingMemories.update { list -> list.filterNot { it.id == id } }
        }
    }

    /** 用户撤销：不写入。 */
    fun undoPendingMemory(id: String) {
        pendingMemoryJobs.remove(id)?.cancel()
        _pendingMemories.update { list -> list.filterNot { it.id == id } }
    }

    /** 立即确认（用户点「记住」）。 */
    fun confirmPendingMemory(id: String) {
        val item = _pendingMemories.value.firstOrNull { it.id == id } ?: return
        pendingMemoryJobs.remove(id)?.cancel()
        _pendingMemories.update { list -> list.filterNot { it.id == id } }
        viewModelScope.launch(Dispatchers.IO) { runCatching { memoryRepo.remember(item.category, item.content) } }
    }

    /** 用本地规则把记忆和当前结果对照，生成提醒。 */
    private suspend fun computeMemoryAlerts(analysis: AnalysisResult? = null, ingredientText: String? = null) {
        val enabled = memoryEnabled.value
        if (!enabled) {
            _memoryAlerts.value = emptyList()
            return
        }
        val entries = runCatching { memoryRepo.allActive() }.getOrDefault(emptyList())
            .map { com.nutrilens.engine.MemoryEntry(it.id, it.category, it.content, it.firstSeenAt, it.lastSeenAt, it.mentions) }
        if (entries.isEmpty()) {
            _memoryAlerts.value = emptyList()
            return
        }
        val list = withContext(Dispatchers.Default) {
            when {
                analysis != null && analysis.ok -> {
                    val p = analysis.per100
                    com.nutrilens.engine.MemoryRules.nutritionAlerts(
                        entries = entries,
                        sodiumMg = p["sodium"],
                        sugarG = p["sugar"],
                        satFatG = p["saturatedFat"],
                        energyKJ = p["energy"]
                    ).map { MemoryAlert(it.level, it.title, it.detail) }
                }
                !ingredientText.isNullOrBlank() -> com.nutrilens.engine.MemoryRules
                    .ingredientAlerts(entries, ingredientText)
                    .map { MemoryAlert(it.level, it.title, it.detail) }
                else -> emptyList()
            }
        }
        _memoryAlerts.value = list
    }

    fun navigate(screen: Screen) {
        if (screen == Screen.CONSULT) _aiTopic.value = AiTopic.GENERAL
        _ui.update { it.copy(screen = screen, error = null) }
    }

    /** 系统返回键：子页面回到上一级；返回 false 表示已在首页，交给系统退出。 */
    fun back(): Boolean {
        val target = when (_ui.value.screen) {
            Screen.HOME -> return false
            Screen.AI -> when (_aiTopic.value) {
                AiTopic.INGREDIENTS -> Screen.INGREDIENT_RESULT
                AiTopic.NUTRITION -> Screen.RESULT
                AiTopic.GENERAL -> Screen.HOME
            }
            Screen.SETTINGS -> Screen.HOME
            Screen.AI_SETTINGS, Screen.APPEARANCE, Screen.MEMORY, Screen.USAGE, Screen.ABOUT -> Screen.SETTINGS
            else -> Screen.HOME
        }
        navigate(target)
        return true
    }

    fun setScanMode(mode: ScanMode) {
        _ui.update { it.copy(scanMode = mode, error = null) }
    }

    fun openAdditiveLibrary() {
        _ui.update { it.copy(screen = Screen.ADDITIVES, error = null) }
    }

    fun dismissError() {
        _ui.update { it.copy(error = null) }
    }

    fun dismissDebug() {
        _ui.update { it.copy(debugText = null) }
    }

    fun dismissAiTest() {
        _ui.update { it.copy(aiTestMessage = null) }
    }

    fun saveAiSettings(cfg: AiSettings) {
        viewModelScope.launch {
            runCatching { settings.setAiSettings(cfg) }
                .onSuccess { _ui.update { it.copy(error = "AI 设置已保存") } }
                .onFailure { t -> _ui.update { st -> st.copy(error = "保存失败：${t.message ?: "未知错误"}") } }
        }
    }

    /** 保存自定义咨询提示词；传空串或与内置相同则恢复默认。 */
    fun saveCustomPrompt(text: String) {
        viewModelScope.launch {
            val t = text.trim().takeUnless { it == AgentPrompt.SYSTEM_PROMPT }.orEmpty()
            runCatching { settings.setCustomPrompt(t) }
                .onSuccess { _ui.update { it.copy(error = if (t.isEmpty()) "已恢复默认提示词" else "提示词已保存，新对话生效") } }
                .onFailure { e -> _ui.update { it.copy(error = "保存失败：${e.message}") } }
        }
    }

    fun testAiSettings(cfg: AiSettings) {
        viewModelScope.launch {
            if (!cfg.isConfigured) {
                _ui.update { it.copy(aiTestMessage = "请先选择 Provider，并填写 Base URL 与模型") }
                return@launch
            }
            _ui.update { it.copy(aiTesting = true, aiTestMessage = null) }
            val res = AiClient.test(cfg)
            _ui.update {
                it.copy(
                    aiTesting = false,
                    aiTestMessage = res.fold(
                        onSuccess = { reply -> "连接成功：${reply.take(120)}" },
                        onFailure = { t -> "连接失败：${t.message ?: "未知错误"}" }
                    )
                )
            }
        }
    }

    fun openAiAdvisor() = openAi(AiTopic.NUTRITION)

    fun openIngredientAi() = openAi(AiTopic.INGREDIENTS)

    private fun openAi(t: AiTopic) {
        _aiTopic.value = t
        _ui.update { it.copy(screen = Screen.AI, error = null) }
        val st = chatFlow(t).value
        if (st.messages.isEmpty() && !st.loading) generateAiInterpretation()
    }

    /** 独立入口：健康咨询（不绑定某次扫描，模型可用工具查记录）。 */
    fun openConsult() {
        _aiTopic.value = AiTopic.GENERAL
        _ui.update { it.copy(screen = Screen.CONSULT, error = null) }
    }

    /** AI 页返回到对应的结果页。 */
    fun closeAi() {
        back()
    }

    /** 记录页：让 AI 点评一次购物（一组时间相近的扫描）。 */
    fun askAboutSession(items: List<HistoryEntity>) {
        if (items.isEmpty()) return
        openConsult()
        val ids = items.sortedBy { it.createdAt }.joinToString("、") { "#${it.id}" }
        val title = com.nutrilens.app.data.ScanSessions.title(com.nutrilens.app.data.ScanSessions.Session(items))
        askAi("帮我点评一下我 $title 这次扫的 ${items.size} 件食品（记录 $ids）：哪些可以常吃、哪些要少吃，整体搭配怎么样？")
    }

    /** 一次问多个角度（多选追问卡片）。 */
    fun askMany(questions: List<String>) {
        val qs = questions.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (qs.isEmpty()) return
        askAi(com.nutrilens.app.ai.AgentPrompt.multiQuestion(qs))
    }

    /** 每个话题一个进行中的请求，清空或重新生成时取消旧请求。 */
    private val aiJobs = HashMap<AiTopic, Job>()

    fun generateAiInterpretation() {
        val t = _aiTopic.value
        val chat = chatFlow(t)
        val first = when (t) {
            AiTopic.GENERAL -> {
                // 独立咨询没有首次解读，等用户提问
                chat.update { it.copy(error = null) }
                return
            }
            AiTopic.INGREDIENTS -> {
                val a = _ingredientResult.value
                if (a == null || !a.ok) {
                    chat.update { it.copy(error = "没有可解读的配料表，请先扫描配料表。") }
                    return
                }
                // 第一条消息附带标签原图（视觉模型可直接核对），界面上不显示这条指令
                AiMessage("user", AgentPrompt.INGREDIENT_REQUEST, imagePath = _ingredientImage.value, hidden = true)
            }
            AiTopic.NUTRITION -> {
                val result = _result.value
                if (result == null || !result.ok) {
                    chat.update { it.copy(error = "没有可解读的分析结果，请先扫描营养成分表。") }
                    return
                }
                AiMessage("user", AgentPrompt.NUTRITION_REQUEST, imagePath = _resultImage.value, hidden = true)
            }
        }
        chat.value = AiChatState(messages = listOf(first), loading = true)
        launchAi(t)
    }

    /** 咨询里待发送的图片（相册选择/粘贴进来的），发送后清空。 */
    private val _consultImage = MutableStateFlow<String?>(null)
    val consultImage: StateFlow<String?> = _consultImage

    /** 把用户选的图片复制到缓存目录，作为本轮提问的附图。 */
    fun attachConsultImage(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val path = runCatching {
                val dir = java.io.File(application.cacheDir, "consult").apply { mkdirs() }
                val f = java.io.File(dir, "consult_${System.currentTimeMillis()}.jpg")
                application.contentResolver.openInputStream(uri)?.use { input ->
                    f.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("无法读取图片")
                f.absolutePath
            }.getOrElse {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(application, "图片读取失败：${it.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
                null
            }
            _consultImage.value = path
        }
    }

    fun clearConsultImage() { _consultImage.value = null }

    fun askAi(question: String) {
        val q = question.trim()
        if (q.isBlank()) return
        val t = _aiTopic.value
        val chat = chatFlow(t)
        if (chat.value.loading) return
        // 有待回答的提问时，用户直接打字也视为回答：先补上工具结果，再以这句作为追问继续
        val ask = chat.value.pendingAsk
        if (ask != null) {
            val toolMsg = com.nutrilens.app.ai.AiMessage(
                role = "tool",
                content = com.nutrilens.app.ai.AskQuestions.freeAnswerText(ask.questions, q),
                toolCallId = ask.toolCallId,
                toolName = com.nutrilens.app.ai.AskQuestions.TOOL_NAME,
                toolQuery = com.nutrilens.app.ai.AskQuestions.typedSummary(ask.questions, q)
            )
            skippedAsks[t]?.clear()
            val userMsg = AiMessage("user", q, imagePath = _consultImage.value)
            chat.update {
                it.copy(messages = it.messages + toolMsg + userMsg, pendingAsk = null, loading = true, error = null)
            }
            launchAi(t, replayOverride = ask.replay + toolMsg + userMsg)
            _consultImage.value = null
            return
        }
        chat.update {
            it.copy(messages = it.messages + AiMessage("user", q, imagePath = _consultImage.value), loading = true, error = null)
        }
        launchAi(t)
        _consultImage.value = null
    }

    fun retryAi() {
        val t = _aiTopic.value
        val chat = chatFlow(t)
        if (chat.value.messages.isEmpty()) {
            generateAiInterpretation()
            return
        }
        chat.update { it.copy(loading = true, error = null, streaming = emptyList()) }
        launchAi(t)
    }

    /** 停止生成：保留已完成的对话。 */
    fun stopAi() {
        val t = _aiTopic.value
        aiJobs.remove(t)?.cancel()
        chatFlow(t).update { it.copy(loading = false, streaming = emptyList(), error = "已停止生成") }
    }

    fun clearAiChat() {
        val t = _aiTopic.value
        aiJobs.remove(t)?.cancel()
        chatFlow(t).value = AiChatState()
    }

    private fun purposeOf(t: AiTopic): String = when (t) {
        AiTopic.INGREDIENTS -> com.nutrilens.app.ai.AiPurpose.CONSULT_INGREDIENTS
        AiTopic.NUTRITION -> com.nutrilens.app.ai.AiPurpose.CONSULT_NUTRITION
        AiTopic.GENERAL -> com.nutrilens.app.ai.AiPurpose.CONSULT_GENERAL
    }

    /** 用户回答模型的结构化提问：把答案作为工具结果回传，继续同一轮对话。 */
    /** 用户跳过的提问：每条最多提醒 MAX_ASK_NUDGES 次，之后不再提。 */
    private data class SkippedAsk(val title: String, var nudges: Int = 0, val important: Boolean = false)
    private val skippedAsks = mutableMapOf<AiTopic, MutableList<SkippedAsk>>()

    private fun rememberSkipped(t: AiTopic, questions: List<com.nutrilens.app.ai.AskQuestion>, answers: Map<String, String>) {
        val list = skippedAsks.getOrPut(t) { mutableListOf() }
        questions.filter { answers[it.id].isNullOrBlank() }.forEach { q ->
            if (list.none { it.title == q.title }) list += SkippedAsk(q.title, important = q.important)
        }
        // 已经答过的，从待补充里移除
        questions.filter { !answers[it.id].isNullOrBlank() }.forEach { q ->
            list.removeAll { it.title == q.title }
        }
    }

    /** 仍未补充的关键信息标题，界面固定显示一行。 */
    private fun importantPending(t: AiTopic): List<String> =
        skippedAsks[t]?.filter { it.important }?.map { it.title }?.distinct().orEmpty()

    /** 生成「待补充信息」提示，并把提醒次数 +1；达到上限后不再提示。 */
    private fun skippedNote(t: AiTopic): String {
        val list = skippedAsks[t]?.filter { it.nudges < if (it.important) MAX_IMPORTANT_NUDGES else MAX_ASK_NUDGES } ?: return ""
        if (list.isEmpty()) return ""
        list.forEach { it.nudges++ }
        val important = list.filter { it.important }
        val normal = list.filter { !it.important }
        skippedAsks[t]?.removeAll { it.nudges >= if (it.important) MAX_IMPORTANT_NUDGES else MAX_ASK_NUDGES }
        chatFlow(t).update { it.copy(importantSkipped = importantPending(t)) }
        val parts = ArrayList<String>()
        if (important.isNotEmpty()) {
            parts += "【重要信息待补充】用户跳过了这些关键问题：${important.joinToString("、") { it.title }}。" +
                "请在本次回答的最前面、正文之前单独一行，明确提醒用户补充（例如「先补一个关键信息：你多大年龄？我按年龄给更准的建议」），" +
                "语气可以坚定一些但不要责备；不要重复弹同样的选择题。这是第 ${important.maxOf { it.nudges }} 次提醒，最多 $MAX_IMPORTANT_NUDGES 次。"
        }
        if (normal.isNotEmpty()) {
            parts += "【待补充信息】用户跳过了这些提问：${normal.joinToString("、") { it.title }}。" +
                "请在本次回答最后单独一行用一句话提醒用户方便时补充（例如「方便的话告诉我你的活动量，我可以算得更准」），" +
                "不要重复弹同样的选择题。这是第 ${normal.maxOf { it.nudges }} 次提醒，最多 $MAX_ASK_NUDGES 次，之后不再提。"
        }
        return parts.joinToString("\n")
    }

    fun submitAskAnswers(answers: Map<String, String>) {
        val t = _aiTopic.value
        val chat = chatFlow(t)
        val ask = chat.value.pendingAsk ?: return
        if (chat.value.loading) return
        val toolMsg = com.nutrilens.app.ai.AiMessage(
            role = "tool",
            content = com.nutrilens.app.ai.AskQuestions.answerText(ask.questions, answers),
            toolCallId = ask.toolCallId,
            toolName = com.nutrilens.app.ai.AskQuestions.TOOL_NAME,
            toolQuery = com.nutrilens.app.ai.AskQuestions.summary(ask.questions, answers)
        )
        rememberSkipped(t, ask.questions, answers)
        chat.update { it.copy(messages = it.messages + toolMsg, pendingAsk = null, loading = true, error = null) }
        launchAi(t, replayOverride = ask.replay + toolMsg)
    }

    fun skipAsk() = submitAskAnswers(emptyMap())

    private fun launchAi(t: AiTopic, replayOverride: List<com.nutrilens.app.ai.AiMessage>? = null) {
        val chat = chatFlow(t)
        aiJobs.remove(t)?.cancel()
        aiJobs[t] = viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrDefault(AiSettings())
            if (!cfg.isConfigured) {
                chat.update { it.copy(loading = false, error = "尚未配置 AI Provider，请到「设置」中配置后再试。") }
                return@launch
            }
            val history = chat.value.messages
            if (replayOverride != null) {
                val res = AiClient.converse(cfg, replayOverride, purposeOf(t), agentTools) { partial ->
                    chat.update { it.copy(streaming = partial) }
                }
                res.onSuccess { out ->
                    chat.update { s ->
                        s.copy(loading = false, error = null, streaming = emptyList(),
                            messages = s.messages + out.messages, pendingAsk = out.ask)
                    }
                }.onFailure { e ->
                    if (e is kotlinx.coroutines.CancellationException) return@onFailure
                    chat.update { s -> s.copy(loading = false, streaming = emptyList(), error = e.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置") }
                }
                return@launch
            }
            val hasImage = cfg.supportsVision && history.any { it.imagePath != null }
            val today = "今天是 ${java.time.LocalDate.now()}。"
            // 顺序固定：所有对话共用的静态提示词 → 本次能力/标签上下文/日期 → 压缩后的历史，利于前缀缓存
            val ctx: String? = when (t) {
                AiTopic.INGREDIENTS -> _ingredientResult.value?.takeIf { it.ok }
                    ?.let {
                        "【当前话题：用户刚扫描的配料表】\n" +
                            IngredientAdvisorPrompt.contextMessage(it, ingredientRawText) + productNote(ingredientProductName)
                    }
                AiTopic.NUTRITION -> _result.value?.takeIf { it.ok }
                    ?.let {
                        "【当前话题：用户刚扫描的营养成分表】\n" +
                            HealthAdvisorPrompt.contextMessage(it, currentRawText) + productNote(currentProductName)
                    }
                AiTopic.GENERAL -> "【当前话题：独立健康咨询】用户没有指定某次扫描。问题涉及用户吃过或扫过的食品时，用 list_scans / get_scan 查记录。"
            }
            val payload = mutableListOf<AiMessage>()
            payload += AiMessage(
                "system",
                AgentPrompt.effective(cfg.customPrompt, cfg.language, java.util.Locale.getDefault().language, cfg.answerStyle)
            )
            val memoryDigest = if (memoryEnabled.value) {
                runCatching { memoryRepo.digest() }.getOrDefault("")
            } else ""
            payload += AiMessage(
                "system",
                listOfNotNull(
                    AdvisorCapabilities.note(cfg, hasImage).trim(),
                    memoryDigest.takeIf { it.isNotBlank() }?.let { "【用户记忆】\n$it\n（这些是用户此前提供的长期信息，回答时按其约束；不要重复追问。）" },
                    skippedNote(t).takeIf { it.isNotBlank() },
                    ctx,
                    today
                ).joinToString("\n\n")
            )
            payload += com.nutrilens.app.ai.ChatContext.compact(history)
            val res = AiClient.converse(cfg, payload, purposeOf(t), agentTools) { partial ->
                chat.update { it.copy(streaming = partial) }
            }
            res.onSuccess { out ->
                chat.update { s ->
                    s.copy(loading = false, error = null, streaming = emptyList(),
                        messages = s.messages + out.messages, pendingAsk = out.ask)
                }
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) return@onFailure
                chat.update { s ->
                    s.copy(loading = false, streaming = emptyList(), error = e.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置")
                }
            }
        }
    }

    /** 识别单帧位图 → 解析 → 分析（AI 看图识别；未配置或不支持看图时提示去设置）。 */
    fun processBitmap(bitmap: Bitmap) {
        _ui.update { it.copy(processing = true, statusText = "正在识别标签…", error = null) }
        viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrNull()
            if (cfg == null || !cfg.canRecognize) {
                _ui.update { it.copy(processing = false, error = AI_REQUIRED_HINT) }
                return@launch
            }
            var imagePathHolder: String? = null
            var sourceHolder: RecognitionSource? = null
            var productHolder: String? = null
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    var vision = aiRecognize(bitmap, com.nutrilens.app.ai.AiPurpose.RECOGNIZE_NUTRITION)
                    var aiText = vision?.takeIf { it.hasNutrition }?.nutritionText()
                    var aiAnalysis = aiText?.let { analyzeText(it) }?.takeIf { it.ok }
                    // 数值自洽校验（能量 vs 宏量、子项 ≤ 母项、NRV%）。明显矛盾 → 让 AI 复核一次
                    if (aiAnalysis != null && aiAnalysis.hasSevereIssue) {
                        val firstMs = aiLastMs
                        val issues = aiAnalysis.labelIssues.filter { it.severe }.map { it.message }
                        val v2 = aiRecognize(bitmap, com.nutrilens.app.ai.AiPurpose.RECOGNIZE_NUTRITION, issues)
                        val t2 = v2?.takeIf { it.hasNutrition }?.nutritionText()
                        val a2 = t2?.let { analyzeText(it) }?.takeIf { it.ok }
                        if (a2 != null && a2.labelIssues.count { it.severe } < aiAnalysis.labelIssues.count { it.severe }) {
                            vision = v2; aiText = t2; aiAnalysis = a2
                        }
                        aiLastMs += firstMs
                    }
                    val analysis = aiAnalysis ?: throw IllegalStateException(
                        "没能读出营养成分表。" + (aiLastError.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "") +
                            "请重拍或换一张更清晰的照片。"
                    )
                    sourceHolder = RecognitionSource(vision!!.remark())
                    productHolder = vision.productName.takeIf { it.isNotBlank() }
                    imagePathHolder = withContext(Dispatchers.IO) { scanImages.saveForHistory(bitmap) }
                    Triple(aiText.orEmpty(), analysis, "source=ai ${aiLastMs}ms")
                }
            }
            outcome.onSuccess { (text, analysis, debug) ->
                _result.value = analysis
                _resultSource.value = sourceHolder
                _resultImage.value = imagePathHolder
                currentRawText = text
                currentProductName = productHolder
                _resultTitle.value = productHolder
                android.util.Log.i("NutriLensLabel", "rawText=\n$text\n---\nparsed nutrients=${analysis.per100}\n---\n$debug")
                _ui.update { it.copy(processing = false, screen = Screen.RESULT, error = null, debugText = null) }
                _ai.value = AiChatState()
                persist(analysis, text, imagePathHolder, productHolder)
                computeMemoryAlerts(analysis = analysis)
            }.onFailure { t ->
                _ui.update { it.copy(processing = false, error = t.message ?: "识别失败，请重试") }
            }
        }
    }

    /** 识别单帧位图 → 配料表解析 → 添加剂匹配（AI 看图识别）。 */
    fun processIngredientBitmap(bitmap: Bitmap) {
        _ui.update { it.copy(processing = true, statusText = "正在识别配料表…", error = null) }
        viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrNull()
            if (cfg == null || !cfg.canRecognize) {
                _ui.update { it.copy(processing = false, error = AI_REQUIRED_HINT) }
                return@launch
            }
            var imagePathHolder: String? = null
            var sourceHolder: RecognitionSource? = null
            var productHolder: String? = null
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val vision = aiRecognize(bitmap, com.nutrilens.app.ai.AiPurpose.RECOGNIZE_INGREDIENTS)
                    val aiText = vision?.takeIf { it.hasIngredients }?.ingredientText()
                    val analysis = aiText?.let { IngredientParser.parse(it) }?.takeIf { it.ok }
                        ?: throw IllegalStateException(
                            "没能读出配料表。" + (aiLastError.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "") +
                                "请重拍或换一张更清晰的照片。"
                        )
                    sourceHolder = RecognitionSource(vision!!.remark())
                    productHolder = vision.productName.takeIf { it.isNotBlank() }
                    imagePathHolder = withContext(Dispatchers.IO) { scanImages.saveForHistory(bitmap) }
                    Triple(aiText, analysis, "source=ai ${aiLastMs}ms")
                }
            }
            outcome.onSuccess { (text, analysis, debug) ->
                _ingredientResult.value = analysis
                _ingredientSource.value = sourceHolder
                _ingredientImage.value = imagePathHolder
                ingredientRawText = text
                ingredientProductName = productHolder
                _ingredientTitle.value = productHolder
                _ingredientAi.value = AiChatState()
                persistIngredients(analysis, text, imagePathHolder, productHolder)
                computeMemoryAlerts(ingredientText = text)
                android.util.Log.i("NutriLensIngredient", "rawText=\n$text\n---\nitems=${analysis.items.size} additives=${analysis.additives.map { it.id }}\n---\n$debug")
                _ui.update { it.copy(processing = false, screen = Screen.INGREDIENT_RESULT, error = null, debugText = null) }
            }.onFailure { t ->
                _ui.update { it.copy(processing = false, error = t.message ?: "识别失败，请重试") }
            }
        }
    }

    /** 手动输入的配料表文本直接分析。 */
    fun processIngredientText(text: String) {
        if (text.isBlank()) {
            _ui.update { it.copy(error = "请输入配料表文本") }
            return
        }
        _ui.update { it.copy(processing = true, statusText = "正在分析配料表…", error = null) }
        viewModelScope.launch {
            val analysis = withContext(Dispatchers.Default) { IngredientParser.parse(text) }
            _ingredientResult.value = analysis
            _ingredientImage.value = null
            _ingredientSource.value = null
            if (analysis.ok) {
                ingredientRawText = text
                ingredientProductName = null
                _ingredientTitle.value = null
                _ingredientAi.value = AiChatState()
                persistIngredients(analysis, text, null)
                computeMemoryAlerts(ingredientText = text)
            }
            _ui.update {
                it.copy(
                    processing = false,
                    screen = if (analysis.ok) Screen.INGREDIENT_RESULT else it.screen,
                    error = if (analysis.ok) null else "未能解析出配料表，请检查文本"
                )
            }
        }
    }

    /** 手动输入的文本直接分析。 */
    fun processText(text: String) {
        if (text.isBlank()) {
            _ui.update { it.copy(error = "请输入营养成分文本") }
            return
        }
        _ui.update { it.copy(processing = true, statusText = "正在分析…", error = null) }
        viewModelScope.launch {
            val analysis = withContext(Dispatchers.Default) { analyzeText(text) }
            _result.value = analysis
            _resultImage.value = null
            _resultSource.value = null
            currentRawText = text
            currentProductName = null
            _resultTitle.value = null
            _ui.update {
                it.copy(
                    processing = false,
                    screen = if (analysis.ok) Screen.RESULT else it.screen,
                    error = if (analysis.ok) null else "未能解析出营养信息，请检查文本"
                )
            }
            if (analysis.ok) {
                _ai.value = AiChatState()
                persist(analysis, text)
                computeMemoryAlerts(analysis = analysis)
            }
        }
    }

    fun openHistory(item: HistoryEntity) {
        if (item.isIngredients) {
            viewModelScope.launch {
                val analysis = withContext(Dispatchers.Default) { IngredientParser.parse(item.rawText) }
                _ingredientResult.value = analysis
                _ingredientImage.value = item.imagePath
                _ingredientSource.value = null
                ingredientRawText = item.rawText
                ingredientProductName = item.title.takeIf { !it.startsWith("配料表") }
                _ingredientTitle.value = ingredientProductName
                _ingredientAi.value = AiChatState()
                computeMemoryAlerts(ingredientText = item.rawText)
                _ui.update { it.copy(screen = Screen.INGREDIENT_RESULT, error = null) }
            }
            return
        }
        viewModelScope.launch {
            val analysis = withContext(Dispatchers.Default) { analyzeText(item.rawText) }
            _result.value = analysis
            _resultImage.value = item.imagePath
            _resultSource.value = null
            currentRawText = item.rawText
            currentProductName = null
            _resultTitle.value = item.title.takeIf { it.isNotBlank() }
            _ai.value = AiChatState()
            computeMemoryAlerts(analysis = analysis)
            _ui.update { it.copy(screen = Screen.RESULT, error = null) }
        }
    }

    fun deleteHistory(item: HistoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.deleteById(item.id)
            scanImages.delete(item.imagePath)
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.clearAll()
            scanImages.clearHistoryImages()
        }
    }

    private fun productNote(name: String?): String =
        name?.takeIf { it.isNotBlank() }?.let { "\n产品名称：$it" }.orEmpty()

    private fun analyzeText(text: String): AnalysisResult =
        Analyzer.analyze(LabelParser.parse(text))

    private fun persist(
        analysis: AnalysisResult,
        rawText: String,
        imagePath: String? = null,
        productName: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val firstLine = productName?.takeIf { it.isNotBlank() }?.take(30)
                ?: rawText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(24)
                ?: "食品标签"
            val per100 = analysis.per100
            historyDao.insert(
                HistoryEntity(
                    createdAt = System.currentTimeMillis(),
                    title = firstLine,
                    rawText = rawText,
                    verdictLevel = analysis.verdict.level,
                    verdictTitle = analysis.verdict.title,
                    verdictSummary = analysis.verdict.summary,
                    energyKJ = (per100["energy"] ?: 0.0).toInt(),
                    sodiumMg = (per100["sodium"] ?: 0.0).toInt(),
                    sugarG = per100["sugar"] ?: 0.0,
                    imagePath = imagePath
                )
            )
        }
    }

    private fun persistIngredients(
        a: IngredientAnalysis,
        rawText: String,
        imagePath: String?,
        productName: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val ins = a.insights
            val fallback = ins.mainIngredients.take(3).map { it.replace(Regex("[（(].*?[）)]"), "") }
                .joinToString("、").ifBlank { a.items.firstOrNull()?.text ?: "配料表" }.take(24)
            val title = productName?.takeIf { it.isNotBlank() }?.take(30) ?: "配料表 · $fallback"
            historyDao.insert(
                HistoryEntity(
                    createdAt = System.currentTimeMillis(),
                    title = title,
                    rawText = rawText,
                    verdictLevel = ins.level,
                    verdictTitle = ins.title,
                    verdictSummary = ins.summary,
                    energyKJ = 0, sodiumMg = 0, sugarG = 0.0,
                    imagePath = imagePath,
                    kind = HistoryEntity.KIND_INGREDIENTS,
                    subtitle = "配料 ${a.items.size} 项 · 添加剂 ${a.additives.size} 种"
                )
            )
        }
    }

}

/** 跳过的提问最多再提醒几次，之后忽略。 */
private const val MAX_ASK_NUDGES = 3
private const val MAX_IMPORTANT_NUDGES = 5

private const val AI_REQUIRED_HINT = "识别需要 AI 看图：请到「设置」选择支持看图的模型（推荐 DeepSeek deepseek-flash）后重试。"
private const val TIDY_MIN_INTERVAL_MS = 6 * 60 * 60 * 1000L

/** 新记忆的确认倒计时（秒），无操作自动记住。 */
private const val CONFIRM_SECONDS = 5

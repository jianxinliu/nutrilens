package com.nutrilens.app.vm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nutrilens.app.NutriLensApp
import com.nutrilens.app.ai.AdvisorCapabilities
import com.nutrilens.app.ai.AgentPrompt
import com.nutrilens.app.ai.AiChatState
import com.nutrilens.app.ai.AiClient
import com.nutrilens.app.ai.AiParams
import com.nutrilens.app.ai.AiMessage
import com.nutrilens.app.ai.HealthAdvisorPrompt
import com.nutrilens.app.ai.IngredientAdvisorPrompt
import com.nutrilens.app.ai.LabelVision
import com.nutrilens.app.ai.VisionLabel
import com.nutrilens.app.ai.MealVision
import com.nutrilens.app.ai.MealReview
import com.nutrilens.app.ai.MealReviewInput
import com.nutrilens.app.ai.DayReviewInput
import com.nutrilens.app.ai.ReviewedFood
import com.nutrilens.app.data.MealReviewStore
import com.nutrilens.app.data.StoredReview
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DailyNutritionTargets
import com.nutrilens.engine.MealFood
import com.nutrilens.engine.MealFoodMatch
import com.nutrilens.engine.MealItem
import com.nutrilens.engine.MealLog
import com.nutrilens.engine.PortionTier
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.MemoryEntity
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.Analyzer
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.FoodStandardLibrary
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
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class Screen {
    // 底部导航主页面
    HOME, HISTORY, MEAL, CONSULT, SETTINGS,
    // 二级 / 全屏页面
    SCAN, MEAL_SCAN, MEAL_CONFIRM, RESULT, MANUAL, ABOUT, AI, INGREDIENT_RESULT, ADDITIVES, USAGE, MEMORY,
    AI_SETTINGS, APPEARANCE, PRODUCT_RESULT, FOOD_STANDARDS, MEAL_WEEK
}

enum class ScanMode { NUTRITION, INGREDIENTS, BARCODE }

enum class AiTopic { NUTRITION, INGREDIENTS, GENERAL }

data class MealFoodEntry(
    val food: MealFood,
    val tier: PortionTier,
    val confidence: Double,
    val evidence: String,
    /** 明确的克数（用户给了重量或按碗量估算）；null 时用档位换算。 */
    val grams: Double? = null
)

data class MealDraft(
    val imagePath: String?,
    val foods: List<MealFoodEntry>,
    val mealType: String,
    val rawJson: String,
    val unmatchedNames: List<String> = emptyList(),
    val mealTime: Long = System.currentTimeMillis(),
    /** 非空表示正在编辑一条已保存的记录（保存时更新而不是新增）。 */
    val editingMealId: Long? = null
)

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
    private val mealDao = application.mealDao
    private val mealReviewStore = MealReviewStore(application)

    private val _mealDraft = MutableStateFlow<MealDraft?>(null)
    val mealDraft: StateFlow<MealDraft?> = _mealDraft.asStateFlow()
    private val _mealRecognizing = MutableStateFlow(false)
    val mealRecognizing: StateFlow<Boolean> = _mealRecognizing.asStateFlow()
    private val _appMessage = MutableStateFlow<AppMessage?>(null)
    val appMessage: StateFlow<AppMessage?> = _appMessage.asStateFlow()
    private var messageSeq = 0L
    private val _mealSearchResults = MutableStateFlow<List<MealFoodMatch>>(emptyList())
    val mealSearchResults: StateFlow<List<MealFoodMatch>> = _mealSearchResults.asStateFlow()
    private fun todayRange(): Pair<Long, Long> {
        val start = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }
        val end = (start.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 1) }
        return start.timeInMillis to end.timeInMillis
    }

    // 每分钟重算「今天」的区间（跨天时自动切换），区间内直接用 Room 的实时 Flow，
    // 保存/编辑/删除餐食后当天汇总立即刷新，不必等下一次轮询。
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val mealsToday: StateFlow<List<MealEntity>> = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(todayRange())
            kotlinx.coroutines.delay(60_000)
        }
    }.flatMapLatest { (start, end) -> mealDao.observeBetween(start, end) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val waterCupMl: StateFlow<Int> =
        settings.waterCupMlFlow.stateIn(viewModelScope, SharingStarted.Eagerly, WaterStats.DEFAULT_CUP_ML)

    val waterToday: StateFlow<List<WaterEntity>> = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(todayRange())
            kotlinx.coroutines.delay(60_000)
        }
    }.flatMapLatest { (start, end) -> waterDao.observeBetween(start, end) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 记一杯水，容量用用户保存的常用杯量。 */
    fun addWaterCup() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { waterDao.insert(WaterEntity(at = System.currentTimeMillis(), ml = waterCupMl.value)) }
        }
    }

    /** 撤销最近一杯水。 */
    fun undoLastWater() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { waterDao.latest()?.let { waterDao.deleteById(it.id) } }
        }
    }

    fun setWaterCupMl(ml: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { settings.setWaterCupMl(ml.coerceIn(100, 1000)) }
        }
    }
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

    // ---- 食品标签综合识别（一次拍照同时取营养、配料、厂家与标准）----
    private val _productInfo = MutableStateFlow(com.nutrilens.app.ai.ProductInfo())
    val productInfo: StateFlow<com.nutrilens.app.ai.ProductInfo> = _productInfo.asStateFlow()
    private val _productNutrition = MutableStateFlow<AnalysisResult?>(null)
    val productNutrition: StateFlow<AnalysisResult?> = _productNutrition.asStateFlow()
    private val _productIngredients = MutableStateFlow<IngredientAnalysis?>(null)
    val productIngredients: StateFlow<IngredientAnalysis?> = _productIngredients.asStateFlow()
    private val _productImage = MutableStateFlow<String?>(null)
    val productImage: StateFlow<String?> = _productImage.asStateFlow()
    private val _productReview = MutableStateFlow<String?>(null)
    val productReview: StateFlow<String?> = _productReview.asStateFlow()
    private val _productReviewLoading = MutableStateFlow(false)
    val productReviewLoading: StateFlow<Boolean> = _productReviewLoading.asStateFlow()
    private val _productReviewError = MutableStateFlow<String?>(null)
    val productReviewError: StateFlow<String?> = _productReviewError.asStateFlow()
    private val _productSourceLabel = MutableStateFlow("由 AI 看图识别")
    val productSourceLabel: StateFlow<String> = _productSourceLabel.asStateFlow()
    private var currentProductRecord: com.nutrilens.app.ai.ProductRecord? = null
    /** 正在查询的条码；用于忽略过期回调、避免连扫重复请求。 */
    @Volatile private var barcodeLookupInFlight: String? = null

    /** 最近一次 AI 识别耗时（仅在识别协程内读写）。 */
    @Volatile private var aiLastMs: Long = 0

    /**
     * AI 看图识别。超时、请求失败或输出无法解析时返回 null，由调用方提示重拍。
     */
    private suspend fun aiRecognize(
        bitmap: Bitmap,
        purpose: String,
        recheckIssues: List<String> = emptyList()
    ): VisionLabel? = aiRecognize(listOf(bitmap), purpose, recheckIssues)

    private suspend fun aiRecognize(
        bitmaps: List<Bitmap>,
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
            AiClient.recognize(cfg, bitmaps, LabelVision.SYSTEM_PROMPT, LabelVision.recheckText(recheckIssues),
                LabelVision.RECHECK_TIMEOUT_MS, purpose,
                thinking = if (cfg.isDeepSeek) AiSettings.THINKING_LOW else AiSettings.THINKING_OFF)
        } else {
            AiClient.recognize(cfg, bitmaps, LabelVision.SYSTEM_PROMPT, LabelVision.USER_TEXT, LabelVision.TIMEOUT_MS, purpose)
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

    /** 咨询历史：仅 GENERAL（健康咨询）话题持久化。 */
    private val consultDao = application.consultDao
    private val waterDao = application.waterDao
    private val customFoodDao = application.customFoodDao
    private val customStandardDao = application.customStandardDao
    private val consultMutex = kotlinx.coroutines.sync.Mutex()
    private var consultSessionId: Long? = null
    private val _currentConsultId = MutableStateFlow<Long?>(null)
    val currentConsultId: StateFlow<Long?> = _currentConsultId.asStateFlow()
    val consultSessions: StateFlow<List<com.nutrilens.app.data.ConsultSessionEntity>> =
        consultDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** AI 查证补充的食物（custom_food 表），与内置目录合并后参与匹配/计算。 */
    val customFoods: StateFlow<List<MealFood>> = customFoodDao.observeAll()
        .map { list -> list.map(CustomFoods::toMealFood) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _foodLookupLoading = MutableStateFlow<Set<String>>(emptySet())
    val foodLookupLoading: StateFlow<Set<String>> = _foodLookupLoading.asStateFlow()
    private val _foodLookupError = MutableStateFlow<String?>(null)
    val foodLookupError: StateFlow<String?> = _foodLookupError.asStateFlow()

    /** 百科/结果页触发的标准查证：query → 是否进行中。 */
    private val _standardLookupLoading = MutableStateFlow(false)
    val standardLookupLoading: StateFlow<Boolean> = _standardLookupLoading.asStateFlow()
    private val _standardLookupHint = MutableStateFlow<String?>(null)
    val standardLookupHint: StateFlow<String?> = _standardLookupHint.asStateFlow()
    /** 自定义标准入库后递增，驱动百科页 remember 刷新。 */
    private val _standardExtrasVersion = MutableStateFlow(0)
    val standardExtrasVersion: StateFlow<Int> = _standardExtrasVersion.asStateFlow()
    private var lastStandardLookupQuery: String? = null

    init {
        // 让纯函数式的编解码/统计也能解析到补充食物。
        viewModelScope.launch { customFoods.collect { MealCatalog.setExtras(it) } }
        // AI 补充的标准（Room）并入本地标准库，供查询/解读/工具共用。
        viewModelScope.launch {
            customStandardDao.observeAll().collect { rows ->
                com.nutrilens.engine.FoodStandardLibrary.setExtras(rows.map { it.toStandard() })
                _standardExtrasVersion.value = _standardExtrasVersion.value + 1
            }
        }
    }

    /** App 提供给模型的本地工具（扫描记录、添加剂库、营养素参考值、记忆）。 */
    private val agentTools by lazy {
        com.nutrilens.app.ai.AgentTools(
            historyDao = historyDao,
            memoryRepo = memoryRepo,
            onMemoryCandidate = { category, content -> offerMemory(category, content) },
            consultDao = consultDao,
            customStandardDao = customStandardDao
        )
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

    /** 展示用历史：用户有真实记录时隐藏新用户预置示例；没有真实记录时才展示示例。 */
    val historyForDisplay: StateFlow<List<HistoryEntity>> =
        history.map { list ->
            val real = list.filter { !it.isSample }
            if (real.isEmpty()) list else real
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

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

    /** 咨询页开场问题：由 AI 根据最近使用上下文总结；失败时回落本地时段问题。 */
    private val _consultStarters = MutableStateFlow(ConsultStarters.DEFAULT)
    val consultStarters: StateFlow<List<String>> = _consultStarters.asStateFlow()
    private var startersJob: Job? = null
    private var lastStartersFingerprint: String? = null

    /** 打开咨询空态或数据变化时刷新开场问题（去抖，相同上下文不重复请求）。 */
    fun refreshConsultStarters(force: Boolean = false) {
        startersJob?.cancel()
        startersJob = viewModelScope.launch {
            kotlinx.coroutines.delay(if (force) 0 else 400)
            val h = historyForDisplay.value
            val meals = mealsToday.value
            val mems = memories.value.filter { it.status == MemoryEntity.STATUS_ACTIVE }
            val consults = consultSessions.value
            val scanTitles = h.map { it.title }.filter { ConsultStarters.isFoodTitle(it) }.take(5)
            val mealCount = meals.size
            val mealKcal = meals.mapNotNull { it.kcalMid }.sum().toInt()
            val memoryTexts = mems.map { it.content }.take(4)
            val recentTitle = consults.firstOrNull()?.title
            val slot = ConsultStarters.slotOf(System.currentTimeMillis())
            val fingerprint = listOf(scanTitles.joinToString(), mealCount, mealKcal, memoryTexts.joinToString(), recentTitle, slot).joinToString("|")
            if (!force && fingerprint == lastStartersFingerprint && _consultStarters.value !== ConsultStarters.DEFAULT) return@launch
            // 先放本地回落，避免空态空白
            val fallback = ConsultStarters.build(scanTitles, mealCount, mealKcal.toDouble(), memoryTexts, recentTitle)
            if (_consultStarters.value == ConsultStarters.DEFAULT || force) _consultStarters.value = fallback
            val cfg = settings.aiSettingsFlow.first()
            if (!cfg.isConfigured) {
                _consultStarters.value = fallback
                lastStartersFingerprint = fingerprint
                return@launch
            }
            val text = AiClient.completeText(
                cfg.copy(temperature = 0.3),
                com.nutrilens.app.ai.ConsultStarterAi.SYSTEM_PROMPT,
                com.nutrilens.app.ai.ConsultStarterAi.userText(scanTitles, mealCount, mealKcal, memoryTexts, recentTitle, slot),
                com.nutrilens.app.ai.ConsultStarterAi.MAX_TOKENS,
                com.nutrilens.app.ai.ConsultStarterAi.TIMEOUT_MS,
                com.nutrilens.app.ai.AiPurpose.CONSULT_STARTERS
            ).getOrNull()
            val generated = com.nutrilens.app.ai.ConsultStarterAi.parse(text)
            _consultStarters.value = if (generated.size >= 3) generated else fallback
            lastStartersFingerprint = fingerprint
        }
    }

    /** 仅从用户个人资料与目标记忆提取完整画像；否则使用通用成人参考值。 */
    private fun mealProfileText(list: List<MemoryEntity>): String = list
        .filter { it.category == com.nutrilens.engine.MemoryCategory.PROFILE || it.category == com.nutrilens.engine.MemoryCategory.GOAL }
        .joinToString(" ") { it.content }

    val mealTarget: StateFlow<DailyNutritionTarget> = memories.map { list ->
        DailyNutritionTargets.fromText(mealProfileText(list)) ?: DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DailyNutritionTarget(2000.0, 60.0, 60.0, 300.0))

    val mealTargetIsPersonalized: StateFlow<Boolean> = memories.map { list ->
        DailyNutritionTargets.fromText(mealProfileText(list)) != null
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 过敏 / 忌口记忆原文，供确认页做本地高亮提醒（不联网）。 */
    val avoidMemos: StateFlow<List<String>> = memories.map { list ->
        list.filter {
            it.status == MemoryEntity.STATUS_ACTIVE &&
                (it.category == com.nutrilens.engine.MemoryCategory.ALLERGY || it.category == com.nutrilens.engine.MemoryCategory.DIET)
        }.map { it.content }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 历史「常吃」食物，按出现频次取前若干个，供确认页快速添加。 */
    val frequentFoods: StateFlow<List<MealFood>> = mealDao.observeAll().map { meals ->
        MealFrequentFoods.top(meals.map { it.itemsJson })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 近 7 天（含今天）的餐食记录，用于周视图与本地洞察。 */
    val mealsLast7Days: StateFlow<List<MealEntity>> = mealDao.observeAll().map { all ->
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        cal.add(java.util.Calendar.DAY_OF_MONTH, -6)
        val start = cal.timeInMillis
        all.filter { it.eatenAt >= start }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 近 7 天按天聚合（含当天餐食），供周视图展开；本地计算，不联网。 */
    val mealWeekDays: StateFlow<List<MealWeekStats.DayDetail>> = mealsLast7Days.map { all ->
        MealWeekStats.byDay(all, System.currentTimeMillis())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 常吃组合：出现两次以上的同餐次食物集合，供一键重记。 */
    val mealCombos: StateFlow<List<MealCombos.Combo>> = mealDao.observeAll().map { all ->
        MealCombos.find(all)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())


    private val _mealReviews = MutableStateFlow<Map<Long, StoredReview>>(emptyMap())
    val mealReviews: StateFlow<Map<Long, StoredReview>> = _mealReviews.asStateFlow()
    private val _mealReviewLoading = MutableStateFlow<Set<Long>>(emptySet())
    val mealReviewLoading: StateFlow<Set<Long>> = _mealReviewLoading.asStateFlow()
    private val _mealReviewError = MutableStateFlow<String?>(null)
    val mealReviewError: StateFlow<String?> = _mealReviewError.asStateFlow()
    private val _dayReview = MutableStateFlow<StoredReview?>(null)
    val dayReview: StateFlow<StoredReview?> = _dayReview.asStateFlow()
    private val _dayReviewLoading = MutableStateFlow(false)
    val dayReviewLoading: StateFlow<Boolean> = _dayReviewLoading.asStateFlow()
    private val _dayReviewError = MutableStateFlow<String?>(null)
    val dayReviewError: StateFlow<String?> = _dayReviewError.asStateFlow()
    private var dayReviewJob: Job? = null
    private var dayReviewRequestId = 0L
    private val mealReviewJobs = mutableMapOf<Long, Job>()
    private var dayReviewKey: String? = null
    private var dayReviewRefreshPending = false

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
                    mealDao.observeAll().first().any { it.createdAt > since } ||
                    memoryDao.allActive().any { maxOf(it.firstSeenAt, it.lastSeenAt) > since }
            }.getOrDefault(true)
            withContext(Dispatchers.Main) {
                if (hasNew) onProceed()
                else showMessage("没有新增的记录、餐食、咨询或记忆，无需备份", AppMessageTone.INFO)
            }
        }
    }

    /** 导出备份到用户选定的文件（zip）。incremental=true 时只打包上次备份之后新增的内容。 */
    fun exportBackup(uri: android.net.Uri, includeApiKey: Boolean, incremental: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val since = if (incremental) settings.lastBackupAtFlow.first() else 0L
                val bytes = com.nutrilens.app.data.Backup.export(
                    application, historyDao, memoryDao, mealDao, consultDao, waterDao, settings, includeApiKey, since
                )
                val root = com.nutrilens.app.data.Backup.peekCounts(bytes)
                if (incremental && root == 0) {
                    // 系统文件选择器已经建了一个空文件，这里删掉，避免留下空备份
                    runCatching { application.contentResolver.delete(uri, null, null) }
                    return@runCatching "没有新增的记录、餐食、咨询或记忆，无需备份"
                }
                application.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("无法写入所选文件")
                settings.setLastBackupAt(System.currentTimeMillis())
                if (incremental) "已导出增量备份（$root 条新增）" else "已导出完整备份"
            }.getOrElse { "导出失败：${it.message}" }
            withContext(Dispatchers.Main) {
                showMessage(msg, if (msg.startsWith("导出失败")) AppMessageTone.ERROR else AppMessageTone.SUCCESS, 4000L)
            }
        }
    }

    /**
     * 导出备份到默认位置（系统「下载/NutriLens」），不弹系统文件选择器。
     * 想自选位置时走 [exportBackup]（另存为）。
     */
    fun exportBackupDefault(includeApiKey: Boolean, incremental: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val since = if (incremental) settings.lastBackupAtFlow.first() else 0L
                val bytes = com.nutrilens.app.data.Backup.export(
                    application, historyDao, memoryDao, mealDao, consultDao, waterDao, settings, includeApiKey, since
                )
                val root = com.nutrilens.app.data.Backup.peekCounts(bytes)
                if (incremental && root == 0) {
                    return@runCatching "没有新增的记录、餐食、咨询或记忆，无需备份"
                }
                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.CHINA)
                    .format(java.util.Date())
                val fileName = if (incremental) "nutrilens-增量-$stamp.zip" else "nutrilens-backup-$stamp.zip"
                val path = com.nutrilens.app.data.Backup.writeToDownloads(application, bytes, fileName)
                settings.setLastBackupAt(System.currentTimeMillis())
                if (incremental) "已导出增量备份（$root 条新增）到 $path" else "已导出完整备份到 $path"
            }.getOrElse { "导出失败：${it.message}" }
            withContext(Dispatchers.Main) {
                showMessage(msg, if (msg.startsWith("导出失败")) AppMessageTone.ERROR else AppMessageTone.SUCCESS, 5000L)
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
                val history = historyDao.observeAll().first()
                val meals = mealDao.observeAll().first()
                val memories = memoryDao.allActive()
                if (history.isEmpty() && meals.isEmpty() && memories.isEmpty()) return@runCatching
                val latestRecord = maxOf(
                    history.maxOfOrNull { it.createdAt } ?: 0L,
                    meals.maxOfOrNull { it.createdAt } ?: 0L,
                    memories.maxOfOrNull { maxOf(it.firstSeenAt, it.lastSeenAt) } ?: 0L
                )
                val lastTouch = if (last > 0) last else latestRecord
                if (now - lastTouch < week) return@runCatching
                if (now - prompted < week) return@runCatching
                settings.setBackupPromptedAt(now)
                withContext(Dispatchers.Main) {
                    showMessage("距上次备份已超过 7 天，建议到「我的 → 备份与恢复」导出增量备份", AppMessageTone.WARNING, 5000L)
                }
            }
        }
    }

    /** 从备份 zip 恢复（新增语义，不删除现有数据）。 */
    fun importBackup(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val input = application.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("无法读取所选文件")
                val bytes = input.use { com.nutrilens.app.data.Backup.readArchiveBytes(it) }
                val st = com.nutrilens.app.data.Backup.import(
                    application, bytes, historyDao, memoryDao, mealDao, consultDao, waterDao, settings
                )
                "已导入：标签记录 ${st.history} 条、餐食 ${st.meals} 条、咨询 ${st.consults} 条、记忆 ${st.memories} 条、图片 ${st.images} 张"
            }.getOrElse { "导入失败：${it.message}" }
            withContext(Dispatchers.Main) {
                showMessage(msg, if (msg.startsWith("导入失败")) AppMessageTone.ERROR else AppMessageTone.SUCCESS, 4000L)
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

    /** 本轮回答还在生成时，模型请求记住的条目先排在这里，等回答结束后再展示，避免抢注意力。 */
    private val memoryBacklog = ArrayDeque<PendingMemory>()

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

    /** 模型请求记住一条信息：先入队，等本轮回答呈现完再显示确认卡（5 秒无操作自动写入）。 */
    private fun offerMemory(category: String, content: String) {
        if (!memoryEnabled.value) return
        val id = "${System.currentTimeMillis()}-${_pendingMemories.value.size + memoryBacklog.size}"
        memoryBacklog.addLast(PendingMemory(id, category, content, CONFIRM_SECONDS))
        if (!aiBusy()) flushMemoryBacklog()
    }

    /** 把排队中的记忆确认卡放出来（回答结束后调用）。 */
    private fun flushMemoryBacklog() {
        while (memoryBacklog.isNotEmpty()) {
            showPendingMemory(memoryBacklog.removeFirst())
        }
    }

    private fun aiBusy(): Boolean =
        _ai.value.loading || _ingredientAi.value.loading || _generalAi.value.loading

    private fun showPendingMemory(item: PendingMemory) {
        val id = item.id
        _pendingMemories.update { it + item }
        pendingMemoryJobs[id]?.cancel()
        pendingMemoryJobs[id] = viewModelScope.launch {
            for (s in (CONFIRM_SECONDS - 1) downTo 0) {
                kotlinx.coroutines.delay(1_000)
                _pendingMemories.update { list -> list.map { if (it.id == id) it.copy(remainingSec = s) else it } }
            }
            runCatching { memoryRepo.remember(item.category, item.content) }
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

    init {
        // 新用户第一次进入时播入几条示例识别记录，方便直接点开看看效果（只播一次）。
        viewModelScope.launch { seedSampleRecordsIfNeeded(); markLegacySamples() }
    }

    /**
     * 播入示例识别记录：仅在「从未播过且当前没有任何历史记录」时执行，
     * 播完即写标记，之后用户删掉也不会重复出现；图片用内置示例标签图。
     */
    private suspend fun seedSampleRecordsIfNeeded() {
        val marker = java.io.File(application.filesDir, "sample_records_seeded")
        if (marker.exists()) return
        val existing = runCatching { historyDao.observeAll().first() }.getOrDefault(emptyList())
        if (existing.isNotEmpty()) {
            runCatching { marker.createNewFile() }
            return
        }
        val now = System.currentTimeMillis()
        val offsets = longArrayOf(35 * 60_000L, 3 * 3_600_000L, 26 * 3_600_000L)
        LabelSamples.all.forEachIndexed { i, sample ->
            val imagePath = withContext(Dispatchers.IO) {
                runCatching {
                    application.assets.open("samples/${sample.asset}").use { BitmapFactory.decodeStream(it) }
                        ?.let { scanImages.saveForHistory(it) }
                }.getOrNull()
            }
            val createdAt = now - offsets.getOrElse(i) { (i + 1) * 3_600_000L }
            historyDao.insert(
                HistoryEntity(
                    createdAt = createdAt,
                    title = sample.title,
                    rawText = sample.text,
                    verdictLevel = sample.verdictLevel,
                    verdictTitle = sample.verdictTitle,
                    verdictSummary = sample.verdictSummary,
                    energyKJ = sample.energyKJ,
                    sodiumMg = sample.sodiumMg,
                    sugarG = sample.sugarG,
                    imagePath = imagePath,
                    kind = if (sample.ingredient) HistoryEntity.KIND_INGREDIENTS else HistoryEntity.KIND_NUTRITION,
                    subtitle = sample.subtitle,
                    isSample = true
                )
            )
        }
        runCatching { marker.createNewFile() }
    }

    /** 旧版本播入的示例记录没有标记，按「标题+原文完全一致」补打 isSample，避免占据首页最近记录。 */
    private suspend fun markLegacySamples() {
        runCatching {
            val all = historyDao.observeAll().first()
            if (all.none { !it.isSample }) return
            LabelSamples.all.forEach { sample ->
                historyDao.markSample(sample.title, sample.text)
            }
        }
    }

    fun navigate(screen: Screen) {
        if (screen == Screen.CONSULT) {
            _aiTopic.value = AiTopic.GENERAL
            // 底部「咨询」tab 走 navigate，不经过 openConsult；空态时同样要刷新开场问题
            if (_generalAi.value.messages.isEmpty()) refreshConsultStarters()
        }
        _ui.update { it.copy(screen = screen, error = null) }
        if (screen == Screen.MEAL) refreshDayReview()
    }

    fun refreshMealReview(meal: MealEntity) {
        val input = mealReviewInput(meal) ?: return
        val signature = MealReview.mealSignature(input)
        val cached = mealReviewStore.loadMeal(meal.id, signature)
        if (cached != null) {
            _mealReviews.update { it + (meal.id to cached) }
            return
        }
        if (_mealReviewLoading.value.contains(meal.id)) return
        mealReviewJobs[meal.id]?.cancel()
        mealReviewJobs[meal.id] = viewModelScope.launch {
            _mealReviewError.value = null
            _mealReviewLoading.update { it + meal.id }
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.isConfigured) throw IllegalStateException("请先在「我的 → AI 设置」配置模型")
                val text = AiClient.completeText(
                    cfg.copy(temperature = AiParams.temperature(com.nutrilens.app.ai.AiPurpose.REVIEW_MEAL, cfg.temperature)),
                    MealReview.systemPrompt(), MealReview.mealUserText(input),
                    MealReview.maxTokens, MealReview.TIMEOUT_MS, com.nutrilens.app.ai.AiPurpose.REVIEW_MEAL,
                    thinking = AiSettings.THINKING_OFF
                ).getOrElse { throw IllegalStateException(it.message ?: "AI 点评失败") }
                val review = StoredReview(text, signature, System.currentTimeMillis())
                withContext(Dispatchers.IO) { mealReviewStore.saveMeal(meal.id, review) }
                _mealReviews.update { it + (meal.id to review) }
                _mealReviewError.value = null
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _mealReviewError.value = t.message ?: "AI 点评失败，请稍后重试"
            } finally {
                _mealReviewLoading.update { it - meal.id }
                mealReviewJobs.remove(meal.id)
            }
        }
    }

    private fun refreshDayReview() {
        // 已有请求在跑时不重复触发（切 tab、回到前台都会调用到这里）。
        if (_dayReviewLoading.value) {
            dayReviewRefreshPending = true
            return
        }
        dayReviewJob?.cancel()
        val requestId = ++dayReviewRequestId
        dayReviewRefreshPending = false
        dayReviewJob = viewModelScope.launch {
            _dayReviewLoading.value = true
            _dayReviewError.value = null
            try {
                val now = java.util.Calendar.getInstance()
                now.set(java.util.Calendar.HOUR_OF_DAY, 0); now.set(java.util.Calendar.MINUTE, 0)
                now.set(java.util.Calendar.SECOND, 0); now.set(java.util.Calendar.MILLISECOND, 0)
                val start = now.timeInMillis
                val end = (now.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 1) }.timeInMillis
                val meals = mealDao.observeBetween(start, end).first()
                val waterMl = withContext(Dispatchers.IO) { WaterStats.totalMl(waterDao.observeBetween(start, end).first()) }
                if (meals.isEmpty() && waterMl <= 0) {
                    _dayReview.value = null
                    _dayReviewError.value = null
                    return@launch
                }
                val target = mealTarget.value
                val personalized = mealTargetIsPersonalized.value
                val input = dayReviewInput(meals, target, personalized, waterMl)
                val signature = MealReview.daySignature(input)
                val dateKey = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(java.util.Date(start))
                if (_dayReview.value?.signature == signature) return@launch
                val cached = withContext(Dispatchers.IO) { mealReviewStore.loadDay(dateKey, signature) }
                if (cached != null) {
                    _dayReview.value = cached
                    return@launch
                }
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.isConfigured) throw IllegalStateException("请先在「我的 → AI 设置」配置模型")
                if (requestId != dayReviewRequestId) return@launch
                dayReviewKey = signature
                val text = AiClient.completeText(
                    cfg.copy(temperature = AiParams.temperature(com.nutrilens.app.ai.AiPurpose.REVIEW_DAY, cfg.temperature)),
                    MealReview.systemPrompt(), MealReview.dayUserText(input),
                    MealReview.maxTokens, MealReview.TIMEOUT_MS, com.nutrilens.app.ai.AiPurpose.REVIEW_DAY,
                    thinking = AiSettings.THINKING_OFF
                ).getOrElse { throw IllegalStateException(it.message ?: "AI 当天总结失败") }
                val review = StoredReview(text, signature, System.currentTimeMillis())
                withContext(Dispatchers.IO) { mealReviewStore.saveDay(dateKey, review) }
                if (requestId == dayReviewRequestId) {
                    _dayReview.value = review
                    _dayReviewError.value = null
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                if (requestId == dayReviewRequestId) _dayReviewError.value = t.message ?: "AI 当天总结失败，请稍后重试"
            } finally {
                // 只有最后一次请求能改状态：取消旧请求时它也会走到这里。
                if (requestId == dayReviewRequestId) {
                    _dayReviewLoading.value = false
                    dayReviewKey = null
                    if (dayReviewRefreshPending) refreshDayReview()
                }
            }
        }
    }

    fun retryDayReview() {
        dayReviewJob?.cancel()
        _dayReviewLoading.value = false
        refreshDayReview()
    }

    private fun mealReviewInput(meal: MealEntity): MealReviewInput? {
        val foods = runCatching {
            val root = com.nutrilens.app.ai.MiniJson.parse(meal.itemsJson) as? Map<*, *>
                ?: return@runCatching emptyList()
            val items = root["items"] as? List<*> ?: emptyList<Any?>()
            items.mapNotNull { raw ->
                val item = raw as? Map<*, *> ?: return@mapNotNull null
                val name = (item["name"] as? String)?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                ReviewedFood(
                    name = name,
                    tierLabel = item["tier"] as? String ?: "中份",
                    grams = (item["grams"] as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 } ?: 0.0
                )
            }
        }.getOrDefault(emptyList())
        val nutrition = com.nutrilens.engine.FoodNutrition(
            meal.kcalMid ?: 0.0, meal.proteinG ?: 0.0, meal.fatG ?: 0.0,
            meal.carbG ?: 0.0, meal.fiberG ?: 0.0, meal.sodiumMg ?: 0.0
        )
        return MealReviewInput(meal.mealType, meal.eatenAt, foods, nutrition, mealTarget.value, mealTargetIsPersonalized.value)
    }

    private fun dayReviewInput(meals: List<MealEntity>, target: DailyNutritionTarget, personalized: Boolean, waterMl: Int = 0): DayReviewInput =
        DayReviewInput(
            dateLabel = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()),
            meals = meals.mapNotNull { meal ->
                val input = mealReviewInput(meal) ?: return@mapNotNull null
                input.copy(target = target, targetIsPersonalized = personalized)
            },
            target = target,
            targetIsPersonalized = personalized,
            waterMl = waterMl
        )

    fun dismissMessage() { _appMessage.value = null }

    fun showMessage(text: String, tone: AppMessageTone = AppMessageTone.INFO, durationMs: Long = 3500L) {
        _appMessage.value = AppMessage(++messageSeq, text, tone, durationMs)
    }

    /** 识别到本地库没有的食物时，自动让 AI 查证并写入本地库，随后加进当前草稿。最多处理 3 项，控制调用成本。 */
    fun lookupUnmatchedFoods(names: List<String>) {
        names.filter { it.isNotBlank() }.distinct().take(3).forEach(::lookupUnmatchedFood)
    }

    private fun lookupUnmatchedFood(name: String) {
        if (name in _foodLookupLoading.value) return
        _foodLookupLoading.update { it + name }
        viewModelScope.launch {
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.isConfigured) {
                    _foodLookupError.value = "未配置 AI，无法自动补全，可手动搜索添加"
                    return@launch
                }
                val history = listOf(
                    com.nutrilens.app.ai.AiMessage(role = "system", content = com.nutrilens.app.ai.FoodLookup.SYSTEM_PROMPT),
                    com.nutrilens.app.ai.AiMessage(role = "user", content = com.nutrilens.app.ai.FoodLookup.userText(name))
                )
                val out = AiClient.converse(cfg.copy(webSearch = true, temperature = 0.0), history, com.nutrilens.app.ai.AiPurpose.LOOKUP_FOOD, null) {}
                    .getOrElse { throw IllegalStateException(it.message ?: "查证失败") }
                val text = out.messages.lastOrNull { it.role == "assistant" && it.toolCalls.isEmpty() }?.content.orEmpty()
                val found = com.nutrilens.app.ai.FoodLookup.parse(text).firstOrNull()
                if (found == null) {
                    _foodLookupError.value = "没查到「$name」的营养信息，可手动搜索补充"
                    return@launch
                }
                val food = MealFood(
                    id = CustomFoods.idFor(found.name),
                    name = found.name,
                    aliases = (listOf(name) + found.aliases).distinct(),
                    category = found.category,
                    baseGrams = found.baseGrams,
                    per100g = found.nutrition
                )
                withContext(Dispatchers.IO) {
                    if (customFoodDao.findByNormalizedName(CustomFoods.normalizeName(food.name)) == null) {
                        customFoodDao.insert(CustomFoods.toEntity(food, found.confidence.coerceIn(0.0, 1.0)))
                    }
                }
                _mealDraft.update { d ->
                    if (d == null) d else d.copy(
                        foods = d.foods + MealFoodEntry(food, PortionTier.MEDIUM, found.confidence, "AI 估算（自动补全）"),
                        unmatchedNames = d.unmatchedNames.filterNot { it == name }
                    )
                }
                _foodLookupError.value = null
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _foodLookupError.value = "「$name」查证失败：${t.message ?: "网络错误"}"
            } finally {
                _foodLookupLoading.update { it - name }
            }
        }
    }

    fun deleteWater(water: WaterEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { waterDao.deleteById(water.id) }
            refreshDayReview()
        }
    }

    /** 进入拍照识别前先确认 AI 已配置且支持看图，避免拍完才发现不能识别。 */
    fun openScan() {
        viewModelScope.launch {
            if (!aiReadyForVision()) {
                showMessage(AI_REQUIRED_HINT, AppMessageTone.WARNING, 5000L)
                return@launch
            }
            // 每次进入默认拍照识别；扫条码由页内切换
            _ui.update { it.copy(screen = Screen.SCAN, scanMode = ScanMode.NUTRITION, error = null) }
        }
    }

    fun openMealScan() {
        viewModelScope.launch {
            if (!aiReadyForVision()) {
                showMessage(AI_REQUIRED_HINT, AppMessageTone.WARNING, 5000L)
                return@launch
            }
            navigate(Screen.MEAL_SCAN)
        }
    }

    private suspend fun aiReadyForVision(): Boolean =
        runCatching { settings.aiSettingsFlow.first().canRecognize }.getOrDefault(false)

    fun captureMeal(bitmap: Bitmap, extraText: String = "") = captureMeal(listOf(bitmap), extraText)

    fun captureMeal(bitmaps: List<Bitmap>, extraText: String = "") {
        if (bitmaps.isEmpty() || _mealRecognizing.value) return
        _mealRecognizing.value = true
        _ui.update { it.copy(processing = true, statusText = "正在识别餐食…", error = null) }
        viewModelScope.launch {
            var savedImage: String? = null
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.canRecognize) throw IllegalStateException(AI_REQUIRED_HINT)
                val supplement = extraText.trim()
                val userText = if (supplement.isEmpty()) MealVision.USER_TEXT else
                    "识别图片中可见的餐食。用户补充说明：\n$supplement\n\n请结合图片与补充说明，按约定 JSON 输出。"
                val result = AiClient.recognize(
                    cfg, bitmaps, MealVision.SYSTEM_PROMPT, userText,
                    timeoutMs = 25_000, purpose = com.nutrilens.app.ai.AiPurpose.RECOGNIZE_MEAL,
                    thinking = if (cfg.isDeepSeek) AiSettings.THINKING_LOW else AiSettings.THINKING_OFF
                ).getOrElse { throw IllegalStateException("餐食识别失败：${it.message ?: "请求错误"}") }
                val parsed = MealVision.parse(result) ?: throw IllegalStateException("识别结果无法解析，请重拍或从本地库手动添加")
                if (parsed.items.isEmpty()) throw IllegalStateException(parsed.notes.ifBlank { "没有识别到食物或饮水，请重拍或手动添加" })
                savedImage = withContext(Dispatchers.IO) { scanImages.saveForMeal(bitmaps.first()) }
                val now = System.currentTimeMillis()
                // 瓶装水/瓶装饮料：能读到容量就直接记成饮水，不进入食物确认流程
                val waterItems = parsed.items.filter { WaterIntake.isWaterName(it.name, it.stdName) }
                // 有印刷容量就按容量记；看不清容量时退回用户记住的杯子容量（默认 250ml），不打断用户
                val waterMlToRecord = waterItems.map { it.volumeMl?.takeIf { v -> v in 50..5000 } ?: waterCupMl.value }
                if (waterMlToRecord.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        waterMlToRecord.forEach { ml -> waterDao.insert(WaterEntity(at = now, ml = ml)) }
                    }
                }
                if (waterMlToRecord.isNotEmpty()) refreshDayReview()
                val usedCupFallback = waterItems.any { it.volumeMl == null }
                val waterNoticeText = if (waterMlToRecord.isEmpty()) null else
                    "已记录饮水 ${waterMlToRecord.sum()} ml" + (if (usedCupFallback) "（按水杯约 ${waterCupMl.value} ml 估算）" else "")
                val visionFoods = parsed.items.filterNot { WaterIntake.isWaterName(it.name, it.stdName) }
                val catalog = MealCatalog.foods()
                val matches = visionFoods.map { item ->
                    val match = MealLog.matchFoods(item.stdName, 10, catalog).firstOrNull()
                        ?: MealLog.matchFoods(item.name, 10, catalog).firstOrNull()
                    item to match
                }
                val foodEntries = matches.mapNotNull { (item, match) ->
                    match?.let {
                        MealFoodEntry(
                            it.food,
                            runCatching { PortionTier.valueOf(item.portionTier.uppercase()) }
                                .getOrDefault(PortionTier.MEDIUM),
                            item.confidence,
                            item.evidence,
                            item.grams
                        )
                    }
                }
                val unmatchedNames = matches.filter { it.second == null }.map { it.first.name }
                if (foodEntries.isEmpty() && unmatchedNames.isEmpty()) {
                    // 只识别到水：直接入账，回到饮食页；没有容量时提示用饮水卡
                    scanImages.delete(savedImage)
                    showMessage(
                        waterNoticeText ?: "没有识别到可记录的食物或饮水，请重拍",
                        if (waterNoticeText != null) AppMessageTone.SUCCESS else AppMessageTone.WARNING,
                        4000L
                    )
                    _mealDraft.value = null
                    _ui.update { it.copy(processing = false, screen = Screen.MEAL, error = null) }
                    return@launch
                }
                val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
                val type = when (calendar.get(java.util.Calendar.HOUR_OF_DAY)) { in 5..10 -> "早餐"; in 11..14 -> "午餐"; in 17..21 -> "晚餐"; else -> "加餐" }
                _mealDraft.value = MealDraft(
                    imagePath = savedImage,
                    foods = foodEntries,
                    mealType = type,
                    rawJson = result,
                    unmatchedNames = unmatchedNames,
                    mealTime = now
                )
                _mealSearchResults.value = emptyList()
                if (unmatchedNames.isNotEmpty()) lookupUnmatchedFoods(unmatchedNames)
                if (waterNoticeText != null) showMessage(waterNoticeText, AppMessageTone.SUCCESS, 4000L)
                _ui.update { it.copy(processing = false, screen = Screen.MEAL_CONFIRM, error = null) }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                scanImages.delete(savedImage)
                val message = t.message ?: "餐食识别失败，请重试"
                showMessage(message, AppMessageTone.ERROR, 4000L)
                _ui.update { it.copy(processing = false, screen = Screen.MEAL, error = message) }
            } finally {
                _mealRecognizing.value = false
            }
        }
    }

    /**
     * 用手动文字记录一餐：把用户描述交给模型按 MealVision 的 JSON 约定解析，
     * 再复用与拍照识别相同的匹配、饮水判定与确认流程。图片路径为空。
     */
    fun recognizeMealText(text: String) {
        val description = text.trim()
        if (description.isEmpty() || _mealRecognizing.value) return
        _mealRecognizing.value = true
        // 纯文字记录不弹全屏等待层：进度由输入弹窗内的按钮状态提示，避免长时间遮住页面。
        _ui.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.canRecognize) throw IllegalStateException(AI_REQUIRED_HINT)
                val userText = "用户用文字描述了这一餐：\n$description\n\n" +
                    "请据此按约定 JSON 输出可识别的食物与份量。用户明确写了重量/容量时（如 5g、200ml、一小包 25 克）必须原样填进 grams；" +
                    "只说了碗量/个数时按常识估算克数填 grams（如小半碗米饭约 100g、一个鸡蛋约 50g）；完全没有份量信息时 grams 填 null 并按日常一份给 portion_tier。"
                val result = AiClient.completeText(
                    cfg.copy(temperature = 0.0), MealVision.TEXT_SYSTEM_PROMPT, userText,
                    maxTokens = 1500, timeoutMs = 25_000,
                    purpose = com.nutrilens.app.ai.AiPurpose.RECOGNIZE_MEAL,
                    thinking = if (cfg.isDeepSeek) AiSettings.THINKING_LOW else AiSettings.THINKING_OFF
                ).getOrElse { throw IllegalStateException("餐食识别失败：${it.message ?: "请求错误"}") }
                val parsed = MealVision.parse(result)
                    ?: throw IllegalStateException("识别结果无法解析，请换种说法或从本地库手动添加")
                if (parsed.items.isEmpty()) {
                    throw IllegalStateException(parsed.notes.ifBlank { "没有识别到食物，请补充食物名称或从本地库手动添加" })
                }
                val now = System.currentTimeMillis()
                // 瓶装水/瓶装饮料：能读到容量就直接记成饮水，不进入食物确认流程
                val waterItems = parsed.items.filter { WaterIntake.isWaterName(it.name, it.stdName) }
                val waterMlToRecord = waterItems.map { it.volumeMl?.takeIf { v -> v in 50..5000 } ?: waterCupMl.value }
                if (waterMlToRecord.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        waterMlToRecord.forEach { ml -> waterDao.insert(WaterEntity(at = now, ml = ml)) }
                    }
                    refreshDayReview()
                }
                val usedCupFallback = waterItems.any { it.volumeMl == null }
                val waterNoticeText = if (waterMlToRecord.isEmpty()) null else
                    "已记录饮水 ${waterMlToRecord.sum()} ml" + (if (usedCupFallback) "（按水杯约 ${waterCupMl.value} ml 估算）" else "")
                val visionFoods = parsed.items.filterNot { WaterIntake.isWaterName(it.name, it.stdName) }
                val catalog = MealCatalog.foods()
                val matches = visionFoods.map { item ->
                    val match = MealLog.matchFoods(item.stdName, 10, catalog).firstOrNull()
                        ?: MealLog.matchFoods(item.name, 10, catalog).firstOrNull()
                    item to match
                }
                val foodEntries = matches.mapNotNull { (item, match) ->
                    match?.let {
                        MealFoodEntry(
                            it.food,
                            runCatching { PortionTier.valueOf(item.portionTier.uppercase()) }
                                .getOrDefault(PortionTier.MEDIUM),
                            item.confidence,
                            item.evidence,
                            item.grams
                        )
                    }
                }
                val unmatchedNames = matches.filter { it.second == null }.map { it.first.name }
                if (foodEntries.isEmpty() && unmatchedNames.isEmpty()) {
                    showMessage(
                        waterNoticeText ?: "没有识别到可记录的食物或饮水，请补充食物名称",
                        if (waterNoticeText != null) AppMessageTone.SUCCESS else AppMessageTone.WARNING,
                        4000L
                    )
                    _mealDraft.value = null
                    _ui.update { it.copy(processing = false, screen = Screen.MEAL, error = null) }
                    return@launch
                }
                val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
                val type = when (calendar.get(java.util.Calendar.HOUR_OF_DAY)) { in 5..10 -> "早餐"; in 11..14 -> "午餐"; in 17..21 -> "晚餐"; else -> "加餐" }
                _mealDraft.value = MealDraft(
                    imagePath = null,
                    foods = foodEntries,
                    mealType = type,
                    rawJson = result,
                    unmatchedNames = unmatchedNames,
                    mealTime = now
                )
                _mealSearchResults.value = emptyList()
                if (unmatchedNames.isNotEmpty()) lookupUnmatchedFoods(unmatchedNames)
                if (waterNoticeText != null) showMessage(waterNoticeText, AppMessageTone.SUCCESS, 4000L)
                _ui.update { it.copy(processing = false, screen = Screen.MEAL_CONFIRM, error = null) }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                val message = t.message ?: "餐食识别失败，请重试"
                showMessage(message, AppMessageTone.ERROR, 4000L)
                _ui.update { it.copy(processing = false, screen = Screen.MEAL, error = message) }
            } finally {
                _mealRecognizing.value = false
            }
        }
    }

    /** 记录时间只是预填值，用户可改成实际用餐时间。 */
    fun setMealTime(hour: Int, minute: Int) {
        _mealDraft.update { d ->
            if (d == null) d else {
                val c = java.util.Calendar.getInstance().apply {
                    timeInMillis = d.mealTime
                    set(java.util.Calendar.HOUR_OF_DAY, hour)
                    set(java.util.Calendar.MINUTE, minute)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                d.copy(mealTime = c.timeInMillis)
            }
        }
    }

    fun setMealFoodTier(index: Int, tier: PortionTier) {
        _mealDraft.update { draft -> draft?.let { it.copy(foods = it.foods.mapIndexed { i, entry -> if (i == index) entry.copy(tier = tier) else entry }) } }
    }

    fun removeMealFood(index: Int) {
        _mealDraft.update { draft -> draft?.let { it.copy(foods = it.foods.filterIndexed { i, _ -> i != index }) } }
    }

    fun addMealFood(food: MealFood) {
        _mealDraft.update { draft -> draft?.let {
            it.copy(
                foods = it.foods + MealFoodEntry(food, PortionTier.MEDIUM, 1.0, "手动添加"),
                unmatchedNames = it.unmatchedNames.filterNot { name -> name.equals(food.name, ignoreCase = true) }
            )
        } }
    }

    fun setMealSearch(query: String) {
        _mealSearchResults.value = MealLog.matchFoods(query, 10, MealCatalog.foods())
    }

    fun setMealType(type: String) {
        if (type !in setOf("早餐", "午餐", "晚餐", "加餐")) return
        _mealDraft.update { it?.copy(mealType = type) }
    }

    fun saveMeal() {
        val draft = _mealDraft.value ?: return
        if (draft.foods.isEmpty()) {
            _ui.update { it.copy(error = "请至少匹配或添加一项食物后再保存，避免记录为 0 千卡") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val items = draft.foods.map { MealItem(it.food.id, it.tier, it.grams) }
            val total = MealLog.total(items, MealCatalog.foods())
            if (total.unknownFoodIds.isNotEmpty()) {
                _ui.update { it.copy(error = "部分食物未能匹配本地库，请重新添加") }
                return@launch
            }
            val editingId = draft.editingMealId
            val entity = MealEntity(
                id = editingId ?: 0L,
                eatenAt = draft.mealTime, mealType = draft.mealType, imagePath = draft.imagePath,
                itemsJson = mealItemsJson(draft), kcalMid = total.nutrition.kcal,
                proteinG = total.nutrition.protein, fatG = total.nutrition.fat, carbG = total.nutrition.carbs,
                fiberG = total.nutrition.fiber, sodiumMg = total.nutrition.sodium,
                source = "ai_confirmed_local_nutrition",
                createdAt = editingId?.let { id -> runCatching { mealDao.findById(id)?.createdAt }.getOrNull() }
                    ?: System.currentTimeMillis()
            )
            val saveResult = if (editingId != null) {
                runCatching { mealDao.update(entity) }.map { editingId }
            } else {
                runCatching { mealDao.insert(entity) }
            }
            saveResult.onSuccess { mealId ->
                _mealDraft.value = null
                _mealSearchResults.value = emptyList()
                _ui.update { it.copy(screen = Screen.MEAL, error = if (editingId != null) "已更新餐食记录" else "已保存餐食记录") }
                mealDao.findById(mealId)?.let(::refreshMealReview)
                refreshDayReview()
            }.onFailure { t -> _ui.update { it.copy(error = "${if (editingId != null) "更新" else "保存"}餐食失败：${t.message ?: "未知错误"}") } }
        }
    }

    private fun mealItemsJson(draft: MealDraft): String =
        MealItemsCodec.encode(draft.foods, draft.unmatchedNames, draft.rawJson)

    fun deleteMeal(meal: MealEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { mealDao.deleteById(meal.id) }
                .onSuccess {
                    scanImages.delete(meal.imagePath)
                    mealReviewStore.deleteMeal(meal.id)
                    refreshDayReview()
                }
                .onFailure { t -> _ui.update { it.copy(error = "删除餐食失败：${t.message ?: "未知错误"}") } }
        }
    }

    /** 打开一条已保存记录的确认页进行编辑：改份量、增删食物后重新计算并覆盖保存。 */
    /** 用一条常吃组合开一份新草稿（不改动历史记录），直接进确认页。 */
    fun applyMealCombo(combo: MealCombos.Combo) {
        if (combo.foods.isEmpty()) return
        _mealDraft.value = MealDraft(
            imagePath = null,
            foods = combo.foods,
            mealType = combo.mealType,
            rawJson = "",
            mealTime = System.currentTimeMillis()
        )
        _mealSearchResults.value = emptyList()
        _ui.update { it.copy(screen = Screen.MEAL_CONFIRM, error = null) }
    }

    fun editMeal(meal: MealEntity) {
        val decoded = MealItemsCodec.decode(meal.itemsJson)
        _mealDraft.value = MealDraft(
            imagePath = meal.imagePath,
            foods = decoded.foods,
            mealType = meal.mealType,
            rawJson = decoded.rawJson,
            unmatchedNames = decoded.unmatchedNames,
            mealTime = meal.eatenAt,
            editingMealId = meal.id
        )
        _mealSearchResults.value = emptyList()
        _ui.update { it.copy(screen = Screen.MEAL_CONFIRM, error = null) }
    }

    /** 系统返回键：子页面回到上一级；返回 false 表示已在首页，交给系统退出。 */
    fun back(): Boolean {
        val target = when (_ui.value.screen) {
            Screen.HOME -> return false
            Screen.MEAL -> Screen.HOME
            Screen.MEAL_WEEK -> Screen.MEAL
            Screen.MEAL_CONFIRM -> if (_mealDraft.value?.editingMealId != null) Screen.MEAL else Screen.MEAL_SCAN
            Screen.MEAL_SCAN -> Screen.MEAL
            Screen.AI -> when (_aiTopic.value) {
                AiTopic.INGREDIENTS -> Screen.INGREDIENT_RESULT
                AiTopic.NUTRITION -> Screen.RESULT
                AiTopic.GENERAL -> Screen.HOME
            }
            Screen.SETTINGS -> Screen.HOME
            Screen.FOOD_STANDARDS -> standardReturn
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

    private val _standardCode = MutableStateFlow<String?>(null)
    /** 从扫描结果点进食品标准百科时要直接展开的标准号；首页进入为 null。 */
    val standardCode: StateFlow<String?> = _standardCode
    private var standardReturn: Screen = Screen.HOME

    fun openFoodStandards(code: String? = null) {
        standardReturn = if (code != null) _ui.value.screen else Screen.HOME
        _standardCode.value = code
        _standardLookupHint.value = null
        _ui.update { it.copy(screen = Screen.FOOD_STANDARDS, error = null) }
        // 结果页点进来的标准号本地没有时，自动联网补一条，避免只显示「没有」
        if (!code.isNullOrBlank() && FoodStandardLibrary.byCode(code) == null) {
            lookupMissingStandard(code)
        }
    }

    /** 百科空搜或结果页缺标准时：AI 联网核对后写入 custom_standard。 */
    fun lookupMissingStandard(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        if (_standardLookupLoading.value && lastStandardLookupQuery == q) return
        lastStandardLookupQuery = q
        _standardLookupLoading.value = true
        _standardLookupHint.value = "正在联网查「$q」…"
        viewModelScope.launch {
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.isConfigured) {
                    _standardLookupHint.value = "未配置 AI，无法自动补充标准"
                    return@launch
                }
                val history = listOf(
                    com.nutrilens.app.ai.AiMessage(role = "system", content = com.nutrilens.app.ai.StandardLookup.SYSTEM_PROMPT),
                    com.nutrilens.app.ai.AiMessage(role = "user", content = com.nutrilens.app.ai.StandardLookup.userText(q))
                )
                val out = AiClient.converse(
                    cfg.copy(webSearch = true, temperature = 0.0),
                    history,
                    com.nutrilens.app.ai.AiPurpose.LOOKUP_STANDARD,
                    null
                ) {}.getOrElse { throw IllegalStateException(it.message ?: "查证失败") }
                val text = out.messages.lastOrNull { it.role == "assistant" && it.toolCalls.isEmpty() }?.content.orEmpty()
                val found = com.nutrilens.app.ai.StandardLookup.parse(text)
                if (found.isEmpty()) {
                    _standardLookupHint.value = "没查到「$q」对应的公开标准，可换关键词或去咨询里问"
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    found.forEach { s ->
                        customStandardDao.insert(
                            com.nutrilens.app.data.CustomStandardEntity(
                                code = s.code,
                                year = s.year,
                                title = s.title,
                                category = s.category,
                                kind = s.kind,
                                scope = s.scope,
                                keyPointsJson = com.nutrilens.app.data.CustomStandards.encodeList(s.keyPoints),
                                grades = s.grades,
                                howToPick = s.howToPick,
                                relatedJson = com.nutrilens.app.data.CustomStandards.encodeList(s.related),
                                sourcesJson = com.nutrilens.app.data.CustomStandards.encodeList(s.sources),
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                val first = found.first()
                _standardCode.value = first.code
                _standardLookupHint.value = "已补充 ${found.joinToString("、") { it.code + " " + it.title }}"
                showMessage("已写入标准库：${first.code} ${first.title}", AppMessageTone.SUCCESS)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _standardLookupHint.value = "查证失败：${t.message ?: "网络错误"}"
            } finally {
                _standardLookupLoading.value = false
            }
        }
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
    /** 「继续问 AI」：把当前扫描到的产品/营养/配料信息带进咨询，避免 AI 说没有可解读的结果。 */
    fun openProductConsult() {
        val p = _productInfo.value
        val n = _productNutrition.value
        val ing = _productIngredients.value
        val q = buildString {
            append("请帮我解读刚扫描的这款食品")
            if (p.name.isNotBlank()) append("「").append(p.name).append("」")
            append("：综合营养成分、配料与添加剂，说说值不值得买、有哪些需要注意的地方。")
            val facts = buildList {
                if (p.manufacturer.isNotBlank()) add("生产厂家：" + p.manufacturer)
                if (p.standardCode.isNotBlank()) add("执行标准：" + p.standardCode)
                if (p.netContent.isNotBlank()) add("净含量：" + p.netContent)
                if (n != null) {
                    val kcal = n.per100["energy"]?.let { (it * 0.239).toInt() }
                    val sodium = n.per100["sodium"]?.toInt()
                    val sugar = n.per100["sugar"]
                    add("营养结论：" + n.verdict.title +
                        (kcal?.let { "；能量约 " + it + " 千卡/100g" } ?: "") +
                        (sodium?.let { "；钠 " + it + "mg/100g" } ?: "") +
                        (sugar?.let { "；糖 " + it + "g/100g" } ?: ""))
                }
                if (ing != null) {
                    val allergens = ing.insights.allergens.keys
                    add("配料 " + ing.items.size + " 项，添加剂 " + ing.additives.size + " 种" +
                        if (allergens.isNotEmpty()) "，致敏物质：" + allergens.joinToString("、") else "")
                }
            }
            if (facts.isNotEmpty()) append("\n已知信息：\n").append(facts.joinToString("\n"))
        }
        _aiTopic.value = AiTopic.GENERAL
        _generalAi.value = AiChatState()
        consultSessionId = null
        _currentConsultId.value = null
        _ui.update { it.copy(screen = Screen.CONSULT, error = null) }
        askAi(q)
    }

    fun openConsult() {
        _aiTopic.value = AiTopic.GENERAL
        _ui.update { it.copy(screen = Screen.CONSULT, error = null) }
        if (_generalAi.value.messages.isEmpty()) refreshConsultStarters()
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
                    showMessage("图片读取失败：${it.message}", AppMessageTone.ERROR)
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
        flushMemoryBacklog()
    }

    fun clearAiChat() {
        val t = _aiTopic.value
        aiJobs.remove(t)?.cancel()
        chatFlow(t).value = AiChatState()
        // 清空即开始一段新对话：旧会话已随每条消息落盘，这里只断开当前会话。
        if (t == AiTopic.GENERAL) {
            consultSessionId = null
            _currentConsultId.value = null
        }
    }

    /** 开始一段新的咨询对话。 */
    fun newConsult() {
        aiJobs.remove(AiTopic.GENERAL)?.cancel()
        _aiTopic.value = AiTopic.GENERAL
        _generalAi.value = AiChatState()
        consultSessionId = null
        _currentConsultId.value = null
        _ui.update { it.copy(screen = Screen.CONSULT) }
        refreshConsultStarters(force = true)
    }

    /** 打开历史会话。 */
    fun openConsultSession(id: Long) {
        aiJobs.remove(AiTopic.GENERAL)?.cancel()
        viewModelScope.launch {
            val s = runCatching { consultDao.findById(id) }.getOrNull() ?: return@launch
            _aiTopic.value = AiTopic.GENERAL
            _generalAi.value = AiChatState(messages = com.nutrilens.app.ai.ConsultChatCodec.decode(s.messagesJson))
            consultSessionId = s.id
            _currentConsultId.value = s.id
            _ui.update { it.copy(screen = Screen.CONSULT) }
        }
    }

    /** 删除历史会话；若删除的是当前会话则清空对话区。 */
    fun deleteConsultSession(id: Long) {
        viewModelScope.launch {
            runCatching { consultDao.deleteById(id) }
            if (consultSessionId == id) {
                consultSessionId = null
                _currentConsultId.value = null
                _generalAi.value = AiChatState()
            }
        }
    }

    /** 把当前咨询对话写入/更新到会话表。串行化，避免并发写入插出重复会话。 */
    private fun persistConsult() {
        val messages = _generalAi.value.messages
        if (messages.isEmpty()) return
        val json = com.nutrilens.app.ai.ConsultChatCodec.encode(messages)
        val now = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            consultMutex.withLock {
                runCatching {
                    val id = consultSessionId
                    if (id == null) {
                        val newId = consultDao.insert(
                            com.nutrilens.app.data.ConsultSessionEntity(
                                title = consultTitle(messages), messagesJson = json,
                                createdAt = now, updatedAt = now
                            )
                        )
                        consultSessionId = newId
                        _currentConsultId.value = newId
                    } else {
                        val cur = consultDao.findById(id) ?: return@runCatching
                        consultDao.update(cur.copy(messagesJson = json, updatedAt = now))
                    }
                }
            }
        }
    }

    fun renameConsultSession(id: Long, title: String) {
        val t = title.trim().take(30)
        if (t.isBlank()) return
        viewModelScope.launch { consultDao.rename(id, t) }
    }

    fun togglePinConsultSession(id: Long) {
        viewModelScope.launch {
            val s = consultDao.findById(id) ?: return@launch
            consultDao.setPinned(id, !s.pinned)
        }
    }

    /** 首轮回答结束后用模型概括标题；用户改过标题就不再覆盖。 */
    private fun autoTitleConsult(id: Long) {
        viewModelScope.launch {
            val session = consultDao.findById(id) ?: return@launch
            val msgs = com.nutrilens.app.ai.ConsultChatCodec.decode(session.messagesJson)
            if (msgs.none { it.role == "assistant" && it.content.isNotBlank() }) return@launch
            if (session.title != consultTitle(msgs)) return@launch
            val cfg = settings.aiSettingsFlow.first()
            if (!cfg.isConfigured) return@launch
            val text = AiClient.completeText(
                cfg.copy(temperature = 0.3),
                com.nutrilens.app.ai.ConsultTitles.SYSTEM_PROMPT,
                com.nutrilens.app.ai.ConsultTitles.userText(msgs),
                com.nutrilens.app.ai.ConsultTitles.MAX_TOKENS,
                com.nutrilens.app.ai.ConsultTitles.TIMEOUT_MS,
                com.nutrilens.app.ai.AiPurpose.CONSULT_TITLE
            ).getOrNull() ?: return@launch
            val title = com.nutrilens.app.ai.ConsultTitles.parse(text) ?: return@launch
            consultDao.rename(id, title)
        }
    }

    private fun consultTitle(messages: List<AiMessage>): String {
        val first = messages.firstOrNull { it.role == "user" && !it.hidden && it.content.isNotBlank() }
            ?.content.orEmpty()
        return first.replace(Regex("\\s+"), " ").trim().take(24).ifBlank { "新对话" }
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
        if (t == AiTopic.GENERAL) { persistConsult(); consultSessionId?.let(::autoTitleConsult) }
        aiJobs[t] = viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrDefault(AiSettings())
            if (!cfg.isConfigured) {
                chat.update { it.copy(loading = false, error = "尚未配置 AI Provider，请到「设置」中配置后再试。") }
                return@launch
            }
            val history = chat.value.messages
            if (replayOverride != null) {
                val res = AiClient.converse(cfg.copy(temperature = AiParams.temperature(purposeOf(t), cfg.temperature)), replayOverride, purposeOf(t), agentTools) { partial ->
                    chat.update { it.copy(streaming = partial) }
                }
                res.onSuccess { out ->
                    chat.update { s ->
                        s.copy(loading = false, error = null, streaming = emptyList(),
                            messages = s.messages + out.messages, pendingAsk = out.ask)
                    }
                    if (t == AiTopic.GENERAL) { persistConsult(); consultSessionId?.let(::autoTitleConsult) }
                    if (out.ask == null) flushMemoryBacklog()
                }.onFailure { e ->
                    if (e is kotlinx.coroutines.CancellationException) return@onFailure
                    chat.update { s -> s.copy(loading = false, streaming = emptyList(), error = e.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置") }
                    flushMemoryBacklog()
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
                AgentPrompt.effective(
                    cfg.customPrompt, cfg.language, java.util.Locale.getDefault().language, cfg.answerStyle,
                    charts = t == AiTopic.GENERAL
                )
            )
            val memoryDigest = if (memoryEnabled.value) {
                runCatching { memoryRepo.digest() }.getOrDefault("")
            } else ""
            val todayMeals = runCatching { mealDao.observeBetween(todayRange().first, todayRange().second).first() }.getOrDefault(emptyList())
            val todayWaterMl = runCatching {
                val (ws, we) = todayRange()
                WaterStats.totalMl(waterDao.observeBetween(ws, we).first())
            }.getOrDefault(0)
            val mealDigest = runCatching { MealDigest.digest(todayMeals, mealTarget.value, todayWaterMl) }.getOrDefault("")
            val consultDigest = runCatching { com.nutrilens.app.ai.ConsultDigest.list(consultDao.observeAll().first()) }.getOrDefault("")
            payload += AiMessage(
                "system",
                listOfNotNull(
                    AdvisorCapabilities.note(cfg, hasImage).trim(),
                    memoryDigest.takeIf { it.isNotBlank() }?.let { "【用户记忆】\n$it\n（这些是用户此前提供的长期信息，回答时按其约束；不要重复追问。）" },
                    mealDigest.takeIf { it.isNotBlank() }
                        ?.let { "【今日饮食】$it\n（这是用户今天在 App 里记录的餐食汇总，热量为粗略估算。回答与饮食相关的问题时据此给具体建议，不要逐项复述；与问题无关时不必提。）" },
                    consultDigest.takeIf { it.isNotBlank() }
                        ?.let { "【历史咨询】\n$it\n（用户过去在「健康咨询」里问过的对话列表。回答与过往相关时可用 get_consult 工具拉取某段问答要点；不要编造列表之外的内容。）" },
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
                if (t == AiTopic.GENERAL) { persistConsult(); consultSessionId?.let(::autoTitleConsult) }
                if (out.ask == null) flushMemoryBacklog()
            }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) return@onFailure
                chat.update { s ->
                    s.copy(loading = false, streaming = emptyList(), error = e.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置")
                }
                flushMemoryBacklog()
            }
        }
    }

    /** 识别单帧位图 → 解析 → 分析（AI 看图识别；未配置或不支持看图时提示去设置）。 */
    /** 一次拍照，同时识别营养成分、配料、厂家与执行标准，并生成综合解读。 */
    fun processLabelBitmap(bitmap: Bitmap) = processLabelBitmaps(listOf(bitmap))

    /** 支持多张照片（同一包装的不同角度/面），一次请求合并识别。 */
    fun processLabelBitmaps(bitmaps: List<Bitmap>, fine: Boolean = false) {
        if (bitmaps.isEmpty()) return
        // 精细模式：整图 + 每张按长边切两块重叠图，一起发给模型（最多 6 张，避免过大）。
        val inputs = if (fine) (bitmaps + bitmaps.flatMap { FineRecognition.crops(it) }).take(6) else bitmaps
        _ui.update { it.copy(processing = true, statusText = "正在识别食品标签…", error = null) }
        viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrNull()
            if (cfg == null || !cfg.canRecognize) {
                _ui.update { it.copy(processing = false, error = AI_REQUIRED_HINT) }
                return@launch
            }
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    var vision = aiRecognize(inputs, com.nutrilens.app.ai.AiPurpose.RECOGNIZE_PRODUCT)
                        ?: throw IllegalStateException(
                            "没能识别出标签。" + (aiLastError.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "") +
                                "请重拍或换一张更清晰的照片。"
                        )
                    var nutritionText = vision.takeIf { it.hasNutrition }?.nutritionText().orEmpty()
                    var nutrition = nutritionText.takeIf { it.isNotBlank() }?.let { analyzeText(it) }?.takeIf { it.ok }
                    if (nutrition != null && nutrition.hasSevereIssue) {
                        val issues = nutrition.labelIssues.filter { it.severe }.map { it.message }
                        val v2 = aiRecognize(inputs, com.nutrilens.app.ai.AiPurpose.RECOGNIZE_PRODUCT, issues)
                        val t2 = v2?.takeIf { it.hasNutrition }?.nutritionText().orEmpty()
                        val a2 = t2.takeIf { it.isNotBlank() }?.let { analyzeText(it) }?.takeIf { it.ok }
                        if (a2 != null && a2.labelIssues.count { it.severe } < nutrition.labelIssues.count { it.severe }) {
                            vision = v2!!
                            nutritionText = t2
                            nutrition = a2
                        }
                    }
                    val ingredientText = vision.takeIf { it.hasIngredients }?.ingredientsRaw.orEmpty()
                    val ingredients = ingredientText.takeIf { it.isNotBlank() }
                        ?.let { com.nutrilens.engine.IngredientParser.parse(it) }?.takeIf { it.ok }
                    if (nutrition == null && ingredients == null) {
                        throw IllegalStateException("没有识别到营养成分表或配料表，请对准包装背面重拍。")
                    }
                    val info = com.nutrilens.app.ai.ProductInfo(
                        name = vision.productName,
                        manufacturer = vision.manufacturer,
                        standardCode = vision.standardCode,
                        netContent = vision.netContent,
                        shelfLife = vision.shelfLife,
                        storage = vision.storage
                    )
                    val imagePath = withContext(Dispatchers.IO) { scanImages.saveForHistory(bitmaps.first()) }
                    val record = com.nutrilens.app.ai.ProductRecord(info, nutritionText, ingredientText)
                    Triple(record, nutrition, ingredients) to imagePath
                }
            }
            outcome.onSuccess { (payload, imagePath) ->
                val (record, nutrition, ingredients) = payload
                _productInfo.value = record.product
                _productNutrition.value = nutrition
                _productIngredients.value = ingredients
                _productImage.value = imagePath
                _productSourceLabel.value = "由 AI 看图识别"
                currentProductRecord = record
                _productReview.value = null
                _productReviewError.value = null
                persistProduct(record, nutrition, ingredients, imagePath)
                computeMemoryAlerts(analysis = nutrition, ingredientText = record.ingredientsRaw.ifBlank { null })
                _ui.update { it.copy(processing = false, screen = Screen.PRODUCT_RESULT, error = null, debugText = null) }
                reviewProduct()
            }.onFailure { t ->
                _ui.update { it.copy(processing = false, error = t.message ?: "识别失败，请重试") }
            }
        }
    }

    /**
     * 扫到包装条码后查 Open Food Facts，转成与拍照识别相同的结果页；
     * 查不到就提示可改拍照识别。
     */
    fun lookupBarcode(rawCode: String) {
        val code = rawCode.filter { it.isDigit() }
        if (code.length !in 8..14) {
            showMessage("条码无效，请重试", AppMessageTone.ERROR)
            return
        }
        if (_ui.value.processing) return
        if (barcodeLookupInFlight == code) return
        barcodeLookupInFlight = code
        _ui.update { it.copy(processing = true, statusText = "正在查询条码 $code…", error = null) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { com.nutrilens.app.ai.OpenFoodFacts.lookup(code) }
            when (outcome) {
                is com.nutrilens.app.ai.OpenFoodFacts.Outcome.Found -> {
                    val lookup = outcome.result
                    val record = lookup.record
                    val nutrition = record.nutritionText.takeIf { it.isNotBlank() }?.let { analyzeText(it) }?.takeIf { it.ok }
                    val ingredients = record.ingredientsRaw.takeIf { it.isNotBlank() }
                        ?.let { com.nutrilens.engine.IngredientParser.parse(it) }?.takeIf { it.ok }
                    if (nutrition == null && ingredients == null && record.product.isEmpty()) {
                        barcodeLookupInFlight = null
                        _ui.update {
                            it.copy(
                                processing = false,
                                error = "条码 $code 在商品库里信息不完整，请改用拍照识别包装上的营养成分表。"
                            )
                        }
                        return@launch
                    }
                    _productInfo.value = record.product
                    _productNutrition.value = nutrition
                    _productIngredients.value = ingredients
                    _productImage.value = null
                    _productSourceLabel.value = lookup.sourceLabel + " · $code"
                    currentProductRecord = record
                    _productReview.value = null
                    _productReviewError.value = null
                    persistProduct(record, nutrition, ingredients, imagePath = null)
                    computeMemoryAlerts(analysis = nutrition, ingredientText = record.ingredientsRaw.ifBlank { null })
                    barcodeLookupInFlight = null
                    _ui.update {
                        it.copy(
                            processing = false,
                            screen = Screen.PRODUCT_RESULT,
                            scanMode = ScanMode.NUTRITION,
                            error = null,
                            debugText = null
                        )
                    }
                    reviewProduct()
                }
                is com.nutrilens.app.ai.OpenFoodFacts.Outcome.NotFound -> {
                    barcodeLookupInFlight = null
                    _ui.update {
                        it.copy(
                            processing = false,
                            error = "条码 $code 在公开商品库中未找到。可切换回拍照，对准营养成分表识别。"
                        )
                    }
                }
                is com.nutrilens.app.ai.OpenFoodFacts.Outcome.Failed -> {
                    barcodeLookupInFlight = null
                    _ui.update {
                        it.copy(
                            processing = false,
                            error = "条码查询失败：${outcome.message}。可切换回拍照识别。"
                        )
                    }
                }
            }
        }
    }

    /** 生成「这款值不值得买」的综合解读。 */
    fun reviewProduct() {
        val record = currentProductRecord ?: return
        _productReviewLoading.value = true
        _productReviewError.value = null
        _productReview.value = null
        viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrNull()
            if (cfg == null || !cfg.isConfigured) {
                _productReviewError.value = "请先在「我的 → AI 设置」配置模型"
                _productReviewLoading.value = false
                return@launch
            }
            val res = AiClient.completeText(
                cfg,
                com.nutrilens.app.ai.ProductReview.SYSTEM_PROMPT,
                com.nutrilens.app.ai.ProductReview.userText(
                    record.product, _productNutrition.value, _productIngredients.value,
                    record.nutritionText, record.ingredientsRaw
                ),
                com.nutrilens.app.ai.ProductReview.MAX_TOKENS,
                com.nutrilens.app.ai.ProductReview.TIMEOUT_MS,
                com.nutrilens.app.ai.AiPurpose.REVIEW_PRODUCT
            )
            res.onSuccess { _productReview.value = it.trim() }
                .onFailure { _productReviewError.value = it.message ?: "解读失败，可重试" }
            _productReviewLoading.value = false
        }
    }

    private fun persistProduct(
        record: com.nutrilens.app.ai.ProductRecord,
        nutrition: AnalysisResult?,
        ingredients: IngredientAnalysis?,
        imagePath: String?
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val per100 = nutrition?.per100 ?: emptyMap()
            val title = record.product.name.takeIf { it.isNotBlank() }?.take(30) ?: "食品标签"
            val subtitle = buildList {
                if (nutrition != null) add("营养 ${nutrition.nutrientRows.size} 项")
                if (ingredients != null) add("配料 ${ingredients.items.size} 项 · 添加剂 ${ingredients.additives.size} 种")
                if (record.product.standardCode.isNotBlank()) add("标准 ${record.product.standardCode}")
            }.joinToString(" · ")
            historyDao.insert(
                HistoryEntity(
                    createdAt = System.currentTimeMillis(),
                    title = title,
                    rawText = record.encode(),
                    verdictLevel = nutrition?.verdict?.level ?: ingredients?.verdictLevel ?: "info",
                    verdictTitle = nutrition?.verdict?.title ?: ingredients?.verdictTitle ?: "食品标签",
                    verdictSummary = nutrition?.verdict?.summary ?: ingredients?.verdictSummary ?: "",
                    energyKJ = (per100["energy"] ?: 0.0).toInt(),
                    sodiumMg = (per100["sodium"] ?: 0.0).toInt(),
                    sugarG = per100["sugar"] ?: 0.0,
                    imagePath = imagePath,
                    kind = HistoryEntity.KIND_PRODUCT,
                    subtitle = subtitle
                )
            )
        }
    }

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
        if (item.kind == HistoryEntity.KIND_PRODUCT) {
            val record = com.nutrilens.app.ai.ProductRecord.decode(item.rawText) ?: return
            viewModelScope.launch {
                val nutrition = withContext(Dispatchers.Default) {
                    record.nutritionText.takeIf { it.isNotBlank() }?.let { analyzeText(it) }?.takeIf { it.ok }
                }
                val ingredients = withContext(Dispatchers.Default) {
                    record.ingredientsRaw.takeIf { it.isNotBlank() }?.let { com.nutrilens.engine.IngredientParser.parse(it) }?.takeIf { it.ok }
                }
                _productInfo.value = record.product
                _productNutrition.value = nutrition
                _productIngredients.value = ingredients
                _productImage.value = item.imagePath
                currentProductRecord = record
                _productReview.value = null
                _productReviewError.value = null
                _ui.update { it.copy(screen = Screen.PRODUCT_RESULT, error = null) }
                reviewProduct()
            }
            return
        }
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

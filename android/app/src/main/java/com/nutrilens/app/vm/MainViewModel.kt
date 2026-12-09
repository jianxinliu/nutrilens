package com.nutrilens.app.vm

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.nutrilens.app.BuildConfig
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
import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.ai.MealReview
import com.nutrilens.app.ai.DayReviewInput
import com.nutrilens.app.ai.DayMealInput
import com.nutrilens.app.data.MealReviewStore
import com.nutrilens.app.data.StoredReview
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.WaterEntity
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.MemoryEntity
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.Analyzer
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DailyNutritionTargets
import com.nutrilens.engine.DietGroupRules
import com.nutrilens.engine.MemoryCategory
import com.nutrilens.engine.DietQuality
import com.nutrilens.engine.DietSchoolDayReport
import com.nutrilens.engine.DietSchoolFit
import com.nutrilens.engine.DietWeekReport
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.MealCompanion
import com.nutrilens.engine.MealNutritionEstimator
import com.nutrilens.engine.NutritionSource
import com.nutrilens.engine.PersonalPattern
import com.nutrilens.engine.SpecialGroup
import com.nutrilens.engine.AdvisorKnowledgeEntry
import com.nutrilens.engine.AdvisorKnowledgeLibrary
import com.nutrilens.engine.DietFood
import com.nutrilens.engine.DietMeal
import com.nutrilens.engine.FoodTag
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.FoodStandardLibrary
import com.nutrilens.engine.IngredientParser
import com.nutrilens.engine.LabelParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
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
    AI_SETTINGS, APPEARANCE, PRODUCT_RESULT, FOOD_STANDARDS, GLYCEMIC, MEAL_WEEK, DIET_SCHOOL, BODY_METRIC
}

/**
 * 页面返回栈：只记录「从哪来」，不持有页面状态，方便单独测试。
 * 底部 tab 根页面不进栈；切到根页面时清空，tab 之间不叠加历史。
 * 调用方负责线程同步。
 */
internal class ScreenBackStack(private val roots: Set<Screen> = TAB_ROOTS) {
    private val entries = ArrayDeque<Screen>()

    /** 记录一次 from→target 切换；[replace] 表示替换当前页，不留返回记录。 */
    fun record(from: Screen, target: Screen, replace: Boolean = false) {
        if (from == target) return
        if (replace || target in roots) {
            entries.clear()
            return
        }
        // 目标页正是栈顶页（A→B→A 的一步回退）：弹栈即可，不必再压一条重复项
        if (entries.lastOrNull() == target) {
            entries.removeLast()
            return
        }
        entries.addLast(from)
    }

    fun pop(): Screen? = entries.removeLastOrNull()

    companion object {
        /** 底部导航的根页面。 */
        val TAB_ROOTS = setOf(Screen.HOME, Screen.HISTORY, Screen.MEAL, Screen.CONSULT, Screen.SETTINGS)
    }
}

enum class ScanMode { NUTRITION, INGREDIENTS, BARCODE }

enum class AiTopic { NUTRITION, INGREDIENTS, GENERAL }

/** 一餐里的一条食物：名称、分类、属性标签与校准后的份量/营养估算。 */
data class MealFoodEntry(
    val name: String,
    val category: String,
    /** 属性标签（MealFoodTags 的 key），供膳食结构评估使用；识别不到时为空。 */
    val tags: Set<String> = emptySet(),
    /** 清水类饮品可见容量时保留，供保存时写入饮水；固态食物一般为 null。 */
    val volumeMl: Int? = null,
    /** 估算或用户微调后的可食部克数。 */
    val grams: Double? = null,
    /** 烹饪方式 key（steamed/stir_fry/braised/fried）。 */
    val cooking: String? = null,
    /** 校准后的该份营养估算。 */
    val nutrition: FoodNutrition? = null,
    /** 热量合理区间下限（kcal）。 */
    val kcalMin: Double? = null,
    /** 热量合理区间上限（kcal）。 */
    val kcalMax: Double? = null,
    /** 营养估算来源（包装精确 / 本地食物表校准 / AI 估算 / 分类默认）。 */
    val nutritionSource: NutritionSource? = null,
    /** 校准依据简短说明。 */
    val nutritionNote: String = "",
    /** 从已识别包装带入的配料原文。没有则为空。 */
    val ingredients: String = ""
)

data class MealDraft(
    val imagePath: String?,
    val foods: List<MealFoodEntry>,
    val mealType: String,
    /** 模型对这一餐的整体评价，保存后写入 itemsJson。 */
    val review: String = "",
    val mealTime: Long = System.currentTimeMillis(),
    /** 非空表示正在编辑一条已保存的记录（保存时更新而不是新增）。 */
    val editingMealId: Long? = null,
    /** 这一餐是怎么来的；null 表示判断不出来，界面不给来源标注。 */
    val origin: TrustOrigin? = null,
    /** 可选的用餐情境、饱腹感与餐后体感标签。 */
    val journal: MealJournalMeta = MealJournalMeta()
)

/** 识别来源：origin=这份结果是怎么来的；note=疑似错印、回退原因等备注。 */
data class RecognitionSource(val note: String = "", val origin: TrustOrigin = TrustOrigin.AI_VISION)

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
    private val db = application.database
    private val mealDao = application.mealDao
    private val mealReviewStore = MealReviewStore(application)

    private val _mealDraft = MutableStateFlow<MealDraft?>(null)
    val mealDraft: StateFlow<MealDraft?> = _mealDraft.asStateFlow()
    private val _mealRecognizing = MutableStateFlow(false)
    val mealRecognizing: StateFlow<Boolean> = _mealRecognizing.asStateFlow()
    /** 文字记录失败时的具体原因。照片失败走顶部提示，不写这里。 */
    private val _mealTextError = MutableStateFlow<String?>(null)
    val mealTextError: StateFlow<String?> = _mealTextError.asStateFlow()
    private val _appMessage = MutableStateFlow<AppMessage?>(null)
    val appMessage: StateFlow<AppMessage?> = _appMessage.asStateFlow()
    private var messageSeq = 0L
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

    /** 记一杯水，容量用用户保存的常用杯量，附带 4.5 秒撤销提示。 */
    fun addWaterCup() {
        val cup = waterCupMl.value
        viewModelScope.launch {
            val ok = writeOrNotify("这杯水没记上，请再试一次") {
                withContext(Dispatchers.IO) {
                    waterDao.insert(WaterEntity(at = System.currentTimeMillis(), ml = cup))
                }
            }
            if (ok) {
                showMessage(
                    text = "已记录饮水 +${cup} ml",
                    tone = AppMessageTone.SUCCESS,
                    durationMs = 4500L,
                    actionLabel = "撤销",
                    onAction = { undoLastWater() }
                )
            }
        }
    }

    /** 撤销最近一杯水。 */
    fun undoLastWater() {
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("撤销失败，请再试一次") { waterDao.latest()?.let { waterDao.deleteById(it.id) } }
        }
    }

    fun setWaterCupMl(ml: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("杯量没存上，请再试一次") { settings.setWaterCupMl(ml.coerceIn(100, 1000)) }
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
    // 空串表示还没确认过数据来源，界面不冒称是看图识别
    private val _productSourceLabel = MutableStateFlow("")
    val productSourceLabel: StateFlow<String> = _productSourceLabel.asStateFlow()
    private var currentProductRecord: com.nutrilens.app.ai.ProductRecord? = null
    /** 当前产品结果对应的 history 行；解读生成后回写 rawText 用。 */
    private var currentProductHistoryId: Long? = null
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
        if (BuildConfig.DEBUG) android.util.Log.i("NutriLensAI", "recognize ${aiLastMs}ms ok=${label != null} err=${res.exceptionOrNull()?.message}\n${res.getOrNull()?.take(3000)}")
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
    private val customStandardDao = application.customStandardDao
    private val customGlycemicDao = application.customGlycemicDao
    private val bodyMetricDao = application.bodyMetricDao
    private val consultMutex = kotlinx.coroutines.sync.Mutex()
    // 由 IO 线程的持久化协程写入，主线程读取，加 @Volatile 保证可见性
    @Volatile
    private var consultSessionId: Long? = null
    private val _currentConsultId = MutableStateFlow<Long?>(null)
    val currentConsultId: StateFlow<Long?> = _currentConsultId.asStateFlow()
    val consultSessions: StateFlow<List<com.nutrilens.app.data.ConsultSessionEntity>> =
        consultDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 百科/结果页触发的标准查证：query → 是否进行中。 */
    private val _standardLookupLoading = MutableStateFlow(false)
    val standardLookupLoading: StateFlow<Boolean> = _standardLookupLoading.asStateFlow()
    private val _standardLookupHint = MutableStateFlow<String?>(null)
    val standardLookupHint: StateFlow<String?> = _standardLookupHint.asStateFlow()
    /** 自定义标准入库后递增，驱动百科页 remember 刷新。 */
    private val _standardExtrasVersion = MutableStateFlow(0)
    val standardExtrasVersion: StateFlow<Int> = _standardExtrasVersion.asStateFlow()
    private var lastStandardLookupQuery: String? = null

    /** 升糖指数页的 AI 补查：本地表查不到时联网核对，查到写入 custom_gi。 */
    private val _glycemicLookupLoading = MutableStateFlow(false)
    val glycemicLookupLoading: StateFlow<Boolean> = _glycemicLookupLoading.asStateFlow()
    private val _glycemicLookupHint = MutableStateFlow<String?>(null)
    val glycemicLookupHint: StateFlow<String?> = _glycemicLookupHint.asStateFlow()
    /** 本地补充条目变化后递增，驱动查询页 remember 刷新。 */
    private val _bodyMetrics = MutableStateFlow<List<com.nutrilens.app.data.BodyMetricEntity>>(emptyList())
    val bodyMetrics: StateFlow<List<com.nutrilens.app.data.BodyMetricEntity>> = _bodyMetrics

    private val _glycemicExtrasVersion = MutableStateFlow(0)
    val glycemicExtrasVersion: StateFlow<Int> = _glycemicExtrasVersion.asStateFlow()
    private var lastGlycemicLookupQuery: String? = null

    init {
        // AI 补充的标准（Room）并入本地标准库，供查询/解读/工具共用。
        viewModelScope.launch {
            customStandardDao.observeAll().collect { rows ->
                com.nutrilens.engine.FoodStandardLibrary.setExtras(rows.map { it.toStandard() })
                _standardExtrasVersion.value = _standardExtrasVersion.value + 1
            }
        }
        // AI 补充的 GI 条目同样并入本地表，查询页与饮食页升糖维度共用。
        viewModelScope.launch {
            customGlycemicDao.observeAll().collect { rows ->
                com.nutrilens.engine.GlycemicIndex.setExtras(rows.map { it.toFood() })
                _glycemicExtrasVersion.value = _glycemicExtrasVersion.value + 1
            }
        }
        viewModelScope.launch {
            bodyMetricDao.observeAll().collect { rows -> _bodyMetrics.value = rows }
        }
    }

    /** 模型发起的写操作（删除/改写记忆、写入标准）在界面上等用户确认。 */
    data class ToolConfirm(
        val title: String,
        val detail: String,
        val answer: kotlinx.coroutines.CompletableDeferred<Boolean>
    )

    private val _toolConfirm = MutableStateFlow<ToolConfirm?>(null)
    val toolConfirm: StateFlow<ToolConfirm?> = _toolConfirm.asStateFlow()

    /**
     * 供 [com.nutrilens.app.ai.AgentTools] 调用：弹确认卡并等待结果，超时按拒绝处理。
     * 工具结果里可能混入网页正文，写操作必须经用户过目后再落库。
     */
    suspend fun awaitToolConfirm(title: String, detail: String): Boolean {
        val confirm = ToolConfirm(title, detail, kotlinx.coroutines.CompletableDeferred())
        _toolConfirm.value = confirm
        return try {
            kotlinx.coroutines.withTimeoutOrNull(TOOL_CONFIRM_TIMEOUT_MS) { confirm.answer.await() } ?: false
        } finally {
            if (_toolConfirm.value === confirm) _toolConfirm.value = null
        }
    }

    fun resolveToolConfirm(ok: Boolean) {
        _toolConfirm.value?.answer?.complete(ok)
    }

    /** App 提供给模型的本地工具（扫描、餐食、添加剂库、营养素参考值、记忆）。 */
    private val agentTools by lazy {
        com.nutrilens.app.ai.AgentTools(
            historyDao = historyDao,
            memoryRepo = memoryRepo,
            onMemoryCandidate = { category, content -> offerMemory(category, content) },
            consultDao = consultDao,
            customStandardDao = customStandardDao,
            mealDao = mealDao,
            waterDao = waterDao,
            onConfirmWrite = { title, detail -> awaitToolConfirm(title, detail) }
        )
    }

    /** 按话题维护的会话状态栏与成本软上限（agent 层，不进产品 UI）。 */
    private val sessionStatus = mapOf(
        AiTopic.NUTRITION to com.nutrilens.app.ai.SessionStatus(),
        AiTopic.INGREDIENTS to com.nutrilens.app.ai.SessionStatus(),
        AiTopic.GENERAL to com.nutrilens.app.ai.SessionStatus()
    )
    private val sessionCost = mapOf(
        AiTopic.NUTRITION to com.nutrilens.app.ai.SessionCostGuard(),
        AiTopic.INGREDIENTS to com.nutrilens.app.ai.SessionCostGuard(),
        AiTopic.GENERAL to com.nutrilens.app.ai.SessionCostGuard()
    )

    private fun resetSessionAgentState(t: AiTopic) {
        sessionStatus.getValue(t).clear()
        sessionCost.getValue(t).clear()
    }

    init {
        // 失败/停止的 converse 费用也计入会话软上限（成功路径走 ConverseResult.costYuan）
        AiClient.failedConverseSpendListener = { purpose, yuan ->
            val topic = when (purpose) {
                com.nutrilens.app.ai.AiPurpose.CONSULT_NUTRITION -> AiTopic.NUTRITION
                com.nutrilens.app.ai.AiPurpose.CONSULT_INGREDIENTS -> AiTopic.INGREDIENTS
                com.nutrilens.app.ai.AiPurpose.CONSULT_GENERAL -> AiTopic.GENERAL
                else -> null
            }
            if (topic != null) sessionCost.getValue(topic).addCost(yuan)
        }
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

    /** 界面视觉风格：bento / aurora / neo */
    val visualStyle: StateFlow<String> =
        settings.visualStyleFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "bento")

    /** 切换风格时是否同步更换桌面图标 */
    val syncLauncherIcon: StateFlow<Boolean> =
        settings.syncLauncherIconFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setThemeMode(mode: String) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setFontSize(size: String) {
        viewModelScope.launch { settings.setFontSize(size) }
    }

    fun setVisualStyle(style: String) {
        viewModelScope.launch {
            settings.setVisualStyle(style)
            val sync = settings.syncLauncherIconFlow.first()
            com.nutrilens.app.ui.theme.LauncherIconManager.apply(
                getApplication(),
                com.nutrilens.app.ui.theme.VisualStyle.fromKey(style),
                sync
            )
        }
    }

    fun setSyncLauncherIcon(enabled: Boolean) {
        viewModelScope.launch {
            settings.setSyncLauncherIcon(enabled)
            val style = settings.visualStyleFlow.first()
            com.nutrilens.app.ui.theme.LauncherIconManager.apply(
                getApplication(),
                com.nutrilens.app.ui.theme.VisualStyle.fromKey(style),
                enabled
            )
        }
    }

    // ---------------- 饮食流派偏好 ----------------

    /** 用户当前选择的饮食流派 id；默认地中海。 */
    val dietSchoolId: StateFlow<String> =
        settings.dietSchoolIdFlow
            .map { DietSchoolFit.resolveId(it) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, DietSchoolFit.DEFAULT_SCHOOL_ID)

    val dietSchools: List<AdvisorKnowledgeEntry> = DietSchoolFit.schools()

    fun setDietSchoolId(id: String) {
        viewModelScope.launch {
            settings.setDietSchoolId(DietSchoolFit.resolveId(id))
            showMessage("已切换为「${DietSchoolFit.schoolOrDefault(id).title}」", AppMessageTone.SUCCESS)
        }
    }

    private val _dietSchoolFocusId = MutableStateFlow<String?>(null)
    /** 介绍页当前展示的流派；打开页时写入，返回时清空。 */
    val dietSchoolFocusId: StateFlow<String?> = _dietSchoolFocusId.asStateFlow()

    fun openDietSchool(id: String? = null) {
        _dietSchoolFocusId.value = DietSchoolFit.resolveId(id ?: dietSchoolId.value)
        _ui.update { it.copy(screen = Screen.DIET_SCHOOL, error = null) }
    }

    /** 介绍页内切换正在阅读的流派（不改当前偏好）。 */
    fun focusDietSchool(id: String) {
        _dietSchoolFocusId.value = DietSchoolFit.resolveId(id)
    }

    data class DietSchoolSampleState(
        val loading: Boolean = false,
        val text: String? = null,
        val error: String? = null,
        val schoolId: String? = null
    )

    private val _dietSchoolSample = MutableStateFlow(DietSchoolSampleState())
    val dietSchoolSample: StateFlow<DietSchoolSampleState> = _dietSchoolSample.asStateFlow()
    private var dietSchoolSampleJob: Job? = null

    fun generateDietSchoolSample(schoolId: String = dietSchoolId.value) {
        dietSchoolSampleJob?.cancel()
        val school = DietSchoolFit.schoolOrDefault(schoolId)
        _dietSchoolSample.value = DietSchoolSampleState(loading = true, schoolId = school.id)
        dietSchoolSampleJob = viewModelScope.launch {
            val cfg = aiSettings.value
            if (!cfg.isConfigured) {
                _dietSchoolSample.value = DietSchoolSampleState(
                    error = "请先在 AI 设置里配置模型",
                    schoolId = school.id
                )
                return@launch
            }
            val frequent = frequentFoods.value.map { it.name to it.category }
            val recent = mealsLast14Days.value
                .flatMap { MealItemsCodec.decode(it.itemsJson).foods.map { f -> f.name } }
                .distinct()
                .filter { name -> frequent.none { it.first == name } }
            val result = AiClient.completeText(
                settings = cfg.copy(temperature = AiParams.temperature(com.nutrilens.app.ai.AiPurpose.DIET_SCHOOL_SAMPLE, cfg.temperature)),
                systemPrompt = com.nutrilens.app.ai.DietSchoolSample.systemPrompt(),
                userText = com.nutrilens.app.ai.DietSchoolSample.userText(school, frequent, recent),
                maxTokens = com.nutrilens.app.ai.DietSchoolSample.MAX_TOKENS,
                timeoutMs = com.nutrilens.app.ai.DietSchoolSample.TIMEOUT_MS,
                purpose = com.nutrilens.app.ai.AiPurpose.DIET_SCHOOL_SAMPLE,
                thinking = AiSettings.THINKING_OFF
            )
            // 被新一次生成或「清除」取消时不要再写回，否则会把新状态覆盖成旧的失败/加载中
            ensureActive()
            _dietSchoolSample.value = result.fold(
                onSuccess = { DietSchoolSampleState(text = it.trim(), schoolId = school.id) },
                onFailure = {
                    DietSchoolSampleState(
                        error = it.message ?: "生成失败",
                        schoolId = school.id
                    )
                }
            )
        }
    }

    fun clearDietSchoolSample() {
        dietSchoolSampleJob?.cancel()
        _dietSchoolSample.value = DietSchoolSampleState()
    }

    /** 相对所选流派的当日缺口（本地规则，不联网）。 */
    val dietSchoolFit: StateFlow<DietSchoolDayReport> = combine(
        dietSchoolId,
        mealsToday,
        waterToday
    ) { schoolId, meals, waters ->
        val dietMeals = meals.sortedBy { it.eatenAt }.map { meal ->
            DietMeal(
                mealType = meal.mealType,
                eatenAt = meal.eatenAt,
                foods = MealItemsCodec.decode(meal.itemsJson).foods
                    .filter { it.name.isNotBlank() }
                    .map { DietFood(it.name, it.category, it.tags.mapNotNull { t -> FoodTag.fromKey(t) }.toSet(), it.cooking) }
            )
        }
        DietSchoolFit.analyzeDay(schoolId, dietMeals, WaterStats.totalMl(waters))
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        DietSchoolFit.analyzeDay(DietSchoolFit.DEFAULT_SCHOOL_ID, emptyList())
    )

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
            val memoryTexts = mems.map { it.content }.take(4)
            val recentTitle = consults.firstOrNull()?.title
            val slot = ConsultStarters.slotOf(System.currentTimeMillis())
            val fingerprint = listOf(scanTitles.joinToString(), mealCount, memoryTexts.joinToString(), recentTitle, slot).joinToString("|")
            if (!force && fingerprint == lastStartersFingerprint && _consultStarters.value !== ConsultStarters.DEFAULT) return@launch
            // 先放本地回落，避免空态空白
            val fallback = ConsultStarters.build(scanTitles, mealCount, memoryTexts, recentTitle)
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
                com.nutrilens.app.ai.ConsultStarterAi.userText(scanTitles, mealCount, memoryTexts, recentTitle, slot),
                com.nutrilens.app.ai.ConsultStarterAi.MAX_TOKENS,
                com.nutrilens.app.ai.ConsultStarterAi.TIMEOUT_MS,
                com.nutrilens.app.ai.AiPurpose.CONSULT_STARTERS
            ).getOrNull()
            val generated = com.nutrilens.app.ai.ConsultStarterAi.parse(text)
            _consultStarters.value = if (generated.size >= 3) generated else fallback
            lastStartersFingerprint = fingerprint
        }
    }

    /** 过敏 / 忌口记忆原文，供确认页做本地高亮提醒（不联网）。 */
    val avoidMemos: StateFlow<List<String>> = memories.map { list ->
        list.filter {
            it.status == MemoryEntity.STATUS_ACTIVE &&
                (it.category == com.nutrilens.engine.MemoryCategory.ALLERGY || it.category == com.nutrilens.engine.MemoryCategory.DIET)
        }.map { it.content }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 用户命中的膳食指南特定人群（孕期/哺乳期/老年/儿童/青少年/素食），供餐食结构评估使用；纯本地判断。 */
    val dietGroups: StateFlow<Set<SpecialGroup>> = memories.map { list ->
        DietGroupRules.detect(
            list.filter { it.status == MemoryEntity.STATUS_ACTIVE }
                .map { com.nutrilens.engine.MemoryEntry(it.id, it.category, it.content, it.firstSeenAt, it.lastSeenAt, it.mentions) }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** 历史「常吃」食物，按出现频次取前若干个，供确认页快速添加。 */
    val frequentFoods: StateFlow<List<MealFrequentFoods.FrequentFood>> = mealDao.observeAll().map { meals ->
        MealFrequentFoods.top(meals.map { it.itemsJson })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 近 14 天（含今天）的餐食记录。周视图仍只展示 7 天，连续天数和个人规律用满 14 天。 */
    val mealsLast14Days: StateFlow<List<MealEntity>> = mealDao.observeAll().map { all ->
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        cal.add(java.util.Calendar.DAY_OF_MONTH, -13)
        val start = cal.timeInMillis
        all.filter { it.eatenAt >= start }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 近 14 天（含今天）的饮水记录，与 [mealsLast14Days] 同一窗口，供按天评估饮水。 */
    private val waterLast14Days: StateFlow<List<WaterEntity>> = waterDao.observeAll().map { all ->
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        cal.add(java.util.Calendar.DAY_OF_MONTH, -13)
        val start = cal.timeInMillis
        all.filter { it.at >= start }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** 近 7 天按天聚合（含当天餐食与饮水），供周视图展开；本地计算，不联网。 */
    val mealWeekDays: StateFlow<List<MealWeekStats.DayDetail>> =
        combine(mealsLast14Days, dietGroups, waterLast14Days) { all, groups, waters ->
            MealWeekStats.byDay(all, System.currentTimeMillis(), groups, days = 7, waters = waters)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 近 14 天按天聚合，只给连续天数和个人规律，避免今天未过完时把 7 天窗口当成上限。 */
    private val mealCompanionDays: StateFlow<List<MealWeekStats.DayDetail>> =
        combine(mealsLast14Days, dietGroups, waterLast14Days) { all, groups, waters ->
            MealWeekStats.byDay(all, System.currentTimeMillis(), groups, days = 14, waters = waters)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 根据本地记忆里的身高/体重/年龄/性别/目标推算的每日营养参考目标（缺关键项时为 null）。 */
    val dailyNutritionTarget: StateFlow<DailyNutritionTarget?> = memories.map { list ->
        val text = list.filter {
            it.status == MemoryEntity.STATUS_ACTIVE &&
                it.category in setOf(MemoryCategory.PROFILE, MemoryCategory.GOAL, MemoryCategory.HEALTH)
        }.joinToString("；") { it.content }
        if (text.isBlank()) null else DailyNutritionTargets.fromText(text)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 近 7 天膳食结构周报（亮点 / 需注意 / 下周补法），纯本地。 */
    val dietWeekReport: StateFlow<DietWeekReport> = mealWeekDays.map { days ->
        MealWeekStats.weekReport(days)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        com.nutrilens.engine.DietWeek.analyze(emptyList())
    )

    /** 近 14 天个人体感/场景与能量规律发现（纯本地规则）。今天未过完时不计入多日均值。 */
    val personalPatterns: StateFlow<List<PersonalPattern>> = combine(mealCompanionDays, dailyNutritionTarget) { days, target ->
        val now = System.currentTimeMillis()
        val todayKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(now))
        MealWeekStats.personalPatterns(days, target, todayKey, now)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 近 14 天连续记录天数（Streak）。 */
    val mealStreakDays: StateFlow<Int> = mealCompanionDays.map { days ->
        MealWeekStats.streakDays(days)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * 是否把周报当成「新周报」展示（距上次看过 ≥7 天，且本周有记录）。
     * 仅影响饮食页角标/强调，不弹系统通知。
     */
    private val _weekReportIsFresh = MutableStateFlow(false)
    val weekReportIsFresh: StateFlow<Boolean> = _weekReportIsFresh.asStateFlow()

    /** 常吃组合：出现两次以上的同餐次食物集合，供一键重记。 */
    val mealCombos: StateFlow<List<MealCombos.Combo>> = mealDao.observeAll().map { all ->
        MealCombos.find(all)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())


    private val _dayReview = MutableStateFlow<StoredReview?>(null)
    val dayReview: StateFlow<StoredReview?> = _dayReview.asStateFlow()
    private val _dayReviewLoading = MutableStateFlow(false)
    val dayReviewLoading: StateFlow<Boolean> = _dayReviewLoading.asStateFlow()
    private val _dayReviewError = MutableStateFlow<String?>(null)
    val dayReviewError: StateFlow<String?> = _dayReviewError.asStateFlow()
    private var dayReviewJob: Job? = null
    private var dayReviewRequestId = 0L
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
            // 整批只提示一次；某一条失败不影响其余条目写入
            writeOrNotify("资料没有全部存上，可在记忆里补充") {
                val failures = pairs.mapNotNull { (cat, text) ->
                    text?.let { runCatching { memoryRepo.remember(cat, it, source = "profile_intro") }.exceptionOrNull() }
                }
                settings.setProfileIntroDone(true)
                failures.firstOrNull()?.let { throw it }
            }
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
                    consultDao.observeAll().first().any { it.updatedAt > since } ||
                    waterDao.observeAll().first().any { it.at > since } ||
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
                val data = com.nutrilens.app.data.Backup.collect(
                    historyDao, memoryDao, mealDao, consultDao, waterDao, settings, customStandardDao, customGlycemicDao, bodyMetricDao, aiUsageDao,
                    mealReviewStore, includeApiKey, since
                )
                if (incremental && data.counts.total == 0) {
                    // 系统文件选择器已经建了一个空文件，这里删掉，避免留下空备份
                    runCatching { application.contentResolver.delete(uri, null, null) }
                    return@runCatching "没有新增的记录、餐食、咨询或记忆，无需备份"
                }
                try {
                    application.contentResolver.openOutputStream(uri)?.use { out ->
                        com.nutrilens.app.data.Backup.writeZip(data, out)
                    } ?: throw IllegalStateException("无法写入所选文件")
                } catch (t: Throwable) {
                    // 中途失败时所选位置会留下半个 zip；删掉它，避免用户把它当成可用备份
                    runCatching { application.contentResolver.delete(uri, null, null) }
                    throw t
                }
                settings.setLastBackupAt(System.currentTimeMillis())
                if (incremental) "已导出增量备份（${data.counts.total} 条新增）" else "已导出完整备份"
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
                val data = com.nutrilens.app.data.Backup.collect(
                    historyDao, memoryDao, mealDao, consultDao, waterDao, settings, customStandardDao, customGlycemicDao, bodyMetricDao, aiUsageDao,
                    mealReviewStore, includeApiKey, since
                )
                if (incremental && data.counts.total == 0) {
                    return@runCatching "没有新增的记录、餐食、咨询或记忆，无需备份"
                }
                val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.CHINA)
                    .format(java.util.Date())
                val fileName = if (incremental) "nutrilens-增量-$stamp.zip" else "nutrilens-backup-$stamp.zip"
                val path = com.nutrilens.app.data.Backup.writeToDownloads(application, fileName) { out ->
                    com.nutrilens.app.data.Backup.writeZip(data, out)
                }
                settings.setLastBackupAt(System.currentTimeMillis())
                if (incremental) "已导出增量备份（${data.counts.total} 条新增）到 $path" else "已导出完整备份到 $path"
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
                // 从未备份过时以最早一条记录为基准，否则「满 7 天」会因数据不断新增而永远不成立
                val earliestRecord = minOf(
                    history.minOfOrNull { it.createdAt } ?: Long.MAX_VALUE,
                    meals.minOfOrNull { it.createdAt } ?: Long.MAX_VALUE,
                    memories.minOfOrNull { minOf(it.firstSeenAt, it.lastSeenAt) } ?: Long.MAX_VALUE
                )
                val lastTouch = if (last > 0) last else earliestRecord
                if (now - lastTouch < week) return@runCatching
                if (now - prompted < week) return@runCatching
                settings.setBackupPromptedAt(now)
                withContext(Dispatchers.Main) {
                    showMessage("距上次备份已超过 7 天，建议到「我的 → 备份与恢复」导出增量备份", AppMessageTone.WARNING, 5000L)
                }
            }
        }
    }

    /** 从备份 zip 恢复（新增语义；内容键去重，导入后再清一遍库内重复）。 */
    fun importBackup(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val msg = runCatching {
                val input = application.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("无法读取所选文件")
                val st = input.use {
                    com.nutrilens.app.data.Backup.import(
                        application, it, historyDao, memoryDao, mealDao, consultDao, waterDao, settings, customStandardDao, customGlycemicDao, bodyMetricDao, aiUsageDao,
                        mealReviewStore
                    )
                }
                val purged = purgeDuplicateRecordsInternal()
                settings.setBackupDedupeVersion(com.nutrilens.app.data.SettingsRepository.CURRENT_BACKUP_DEDUPE_VERSION)
                // 若备份里的视觉风格或跟随开关与本机不同，立即同步桌面图标
                com.nutrilens.app.ui.theme.LauncherIconManager.apply(
                    application,
                    com.nutrilens.app.ui.theme.VisualStyle.fromKey(settings.visualStyleFlow.first()),
                    settings.syncLauncherIconFlow.first()
                )
                buildString {
                    append("已导入：标签记录 ${st.history} 条、餐食 ${st.meals} 条、咨询 ${st.consults} 条、记忆 ${st.memories} 条、图片 ${st.images} 张")
                    if (st.customStandards > 0) append("、自定义标准 ${st.customStandards} 条")
                    if (st.customGi > 0) append("、食物升糖指数 ${st.customGi} 条")
                    if (st.bodyMetrics > 0) append("、身体指标 ${st.bodyMetrics} 条")
                    if (st.usage > 0) append("、AI 用量 ${st.usage} 条")
                    // 设置与偏好一并恢复；API Key 是否带过来取决于导出时有没有勾选
                    append("；设置与本地偏好已按备份恢复")
                    val skipped = listOf(
                        "标签" to st.skippedHistory,
                        "餐食" to st.skippedMeals,
                        "记忆" to st.skippedMemories,
                        "咨询" to st.skippedConsults,
                        "饮水" to st.skippedWater
                    ).filter { it.second > 0 }
                    if (skipped.isNotEmpty()) {
                        append("（跳过重复：${skipped.joinToString("、") { "${it.first} ${it.second}" }}）")
                    }
                    if (purged.totalRemoved > 0) {
                        append("；已清理本地重复：${purgeSummary(purged)}")
                    }
                }
            }.getOrElse { "导入失败：${it.message}" }
            withContext(Dispatchers.Main) {
                showMessage(msg, if (msg.startsWith("导入失败")) AppMessageTone.ERROR else AppMessageTone.SUCCESS, 5000L)
            }
        }
    }

    /**
     * 升级后按版本号再清一轮：清掉库里内容键重复的识别/餐食/记忆/咨询/饮水。
     * 有删掉的条数才提示；已是最新版本则跳过。
     */
    fun maybePurgeDuplicateRecords() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val current = com.nutrilens.app.data.SettingsRepository.CURRENT_BACKUP_DEDUPE_VERSION
                if (settings.backupDedupeVersion() >= current) return@runCatching
                val purged = purgeDuplicateRecordsInternal()
                settings.setBackupDedupeVersion(current)
                if (purged.totalRemoved == 0) return@runCatching
                withContext(Dispatchers.Main) {
                    showMessage("已清理重复记录：${purgeSummary(purged)}", AppMessageTone.INFO, 4000L)
                }
            }
        }
    }

    private fun purgeSummary(purged: com.nutrilens.app.data.Backup.PurgeResult): String =
        listOf(
            "标签" to purged.historyRemoved,
            "餐食" to purged.mealsRemoved,
            "记忆" to purged.memoriesRemoved,
            "咨询" to purged.consultsRemoved,
            "饮水" to purged.waterRemoved
        ).filter { it.second > 0 }.joinToString("、") { "${it.first} ${it.second} 条" }

    private suspend fun purgeDuplicateRecordsInternal(): com.nutrilens.app.data.Backup.PurgeResult {
        val purged = com.nutrilens.app.data.Backup.purgeDuplicateRecords(
            historyDao, mealDao, memoryDao, consultDao, waterDao
        )
        purged.imagePaths.forEach { scanImages.delete(it) }
        return purged
    }

    fun dismissProfileIntro() {
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("没能记住这次跳过，下次可能还会询问") { settings.setProfileIntroDone(true) }
        }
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
            guardedWrite(onFailure = { t ->
                logWriteFailure("记忆整理", t)
                // 自动整理失败下次会重试，不打扰用户；手动点的那次要给回应
                if (force) showMessage("记忆整理失败，请稍后再试", AppMessageTone.ERROR)
            }) {
                // 开关状态从持久化设置读，避免 ViewModel 刚创建、状态还没加载完就跳过
                if (!settings.memoryEnabledFlow.first()) return@guardedWrite
                val now = System.currentTimeMillis()
                if (!force && now - settings.memoryLastTidyAt() < TIDY_MIN_INTERVAL_MS) return@guardedWrite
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
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("记忆没改成，请再试一次") { memoryRepo.updateContent(id, content) }
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("记忆没删掉，请再试一次") { memoryRepo.delete(id) }
        }
    }

    fun clearMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("记忆没清空，请再试一次") { memoryRepo.clear() }
        }
    }

    /** 模型请求记住一条信息：先入队，等本轮回答呈现完再显示确认卡（5 秒无操作自动写入）。 */
    private fun offerMemory(category: String, content: String) {
        if (!memoryEnabled.value) return
        // 工具回调在 IO 线程上执行；队列与确认卡都只在主线程改动，避免并发写丢条目
        viewModelScope.launch {
            val id = "${System.currentTimeMillis()}-${_pendingMemories.value.size + memoryBacklog.size}"
            memoryBacklog.addLast(PendingMemory(id, category, content, CONFIRM_SECONDS))
            if (!aiBusy()) flushMemoryBacklog()
        }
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
            writeOrNotify(MEMORY_SAVE_FAILED) { memoryRepo.remember(item.category, item.content) }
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
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify(MEMORY_SAVE_FAILED) { memoryRepo.remember(item.category, item.content) }
        }
    }

    /** 用本地规则把记忆和当前结果对照，生成提醒。 */
    private suspend fun computeMemoryAlerts(
        analysis: AnalysisResult? = null,
        ingredientText: String? = null,
        foodName: String? = null
    ) {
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
        // 药物—食物：记忆里提到在吃的药，与当前食物的已知相互影响，只提示去问医生/药师。
        val foodText = listOfNotNull(foodName, ingredientText).joinToString(" ").trim()
        val drug = if (foodText.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                com.nutrilens.engine.DrugFoodRules.alerts(
                    memoryText = entries.joinToString("；") { it.content },
                    foodText = foodText
                )
            }
        } else {
            emptyList()
        }
        _memoryAlerts.value = list + drug.map { MemoryAlert("warn", it.title, it.detail) }
    }

    init {
        // 新用户第一次进入时播入几条示例识别记录，方便直接点开看看效果（只播一次）。
        viewModelScope.launch { seedSampleRecordsIfNeeded(); markLegacySamples() }
        // 覆盖安装后再导入造成的翻倍，升级后清一次。
        maybePurgeDuplicateRecords()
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

    /**
     * 页面返回栈。应用只有一个 Activity，页面切换全部经过 [goTo] 登记来源页，
     * 返回时按进来的顺序回退，不再依赖一张写死的「哪个页面回哪个页面」映射表。
     */
    private val screenStack = ScreenBackStack()

    /** 保存餐食等流程在 IO 线程收尾时也会切页，返回栈的读写统一用这把锁保护。 */
    private val navLock = Any()

    /**
     * 统一的页面切换入口：先登记来源页，再更新状态。
     * 直接写 `_ui.update { it.copy(screen = ...) }` 会让返回栈与当前页脱节，所以切换都走这里。
     * 目标页恰好是栈顶页（A→B→A 的一步回退）时直接弹栈，避免同一页在栈里重复；
     * [replace] 为 true 表示替换当前页，不留返回记录。
     */
    private fun goTo(
        target: Screen,
        replace: Boolean = false,
        transform: (UiState) -> UiState = { it }
    ) {
        val from = _ui.value.screen
        synchronized(navLock) { screenStack.record(from, target, replace) }
        _ui.update { transform(it).copy(screen = target) }
    }

    /** 只切页面、不登记返回栈：返回键回退与重启后的兜底跳转用。 */
    private fun applyScreen(target: Screen) {
        if (_ui.value.screen == Screen.MEAL_CONFIRM && target != Screen.MEAL_CONFIRM) {
            discardUnsavedMealDraft()
        }
        _ui.update { it.copy(screen = target, error = null) }
        if (target == Screen.MEAL) {
            refreshDayReview()
            maybeRefreshWeekReportBadge()
        }
    }

    fun navigate(screen: Screen) {
        if (screen == Screen.CONSULT) {
            _aiTopic.value = AiTopic.GENERAL
            // 底部「咨询」tab 走 navigate，不经过 openConsult；空态时同样要刷新开场问题
            if (_generalAi.value.messages.isEmpty()) refreshConsultStarters()
        }
        goTo(screen) { it.copy(error = null) }
        if (screen == Screen.MEAL) {
            refreshDayReview()
            maybeRefreshWeekReportBadge()
        }
    }

    /**
     * 静默周报：打开饮食页或回到前台时，若距上次看过 ≥7 天且本周有记录，
     * 就把周报标成「新」；用户看过后调用 [markWeekReportSeen] 清掉角标。
     * 不弹系统通知、不定时打扰。
     */
    fun maybeRefreshWeekReportBadge() {
        viewModelScope.launch {
            val report = dietWeekReport.value
            if (!report.hasContent) {
                _weekReportIsFresh.value = false
                return@launch
            }
            val last = runCatching { settings.lastWeekReportShownAt() }.getOrDefault(0L)
            val due = System.currentTimeMillis() - last >= WEEK_REPORT_INTERVAL_MS
            _weekReportIsFresh.value = due || last == 0L
        }
    }

    /** 用户在饮食页看过周报后调用，清掉「新周报」标记。 */
    fun markWeekReportSeen() {
        if (!_weekReportIsFresh.value) return
        _weekReportIsFresh.value = false
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { settings.setLastWeekReportShownAt(System.currentTimeMillis()) }
        }
    }

    private fun refreshDayReview() {
        // 已有请求在跑时不重复触发（切 tab、回到前台都会调用到这里）。
        // 这些状态只在主线程读写，避免 IO 保存回调和前台刷新互相改写。
        if (_dayReviewLoading.value) {
            dayReviewRefreshPending = true
            return
        }
        dayReviewJob?.cancel()
        val requestId = ++dayReviewRequestId
        dayReviewRefreshPending = false
        dayReviewJob = viewModelScope.launch {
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
                val input = dayReviewInput(meals, waterMl)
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
                // 命中缓存或签名未变时不进入加载态，避免切 tab 时闪一下「正在整理」。
                _dayReviewLoading.value = true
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

    /** 回到前台时若正停在饮食页，按当前时刻重新检查当天点评是否该换一份。 */
    fun refreshDayReviewIfVisible() {
        if (_ui.value.screen != Screen.MEAL) return
        refreshDayReview()
    }

    private fun dayReviewInput(meals: List<MealEntity>, waterMl: Int = 0): DayReviewInput {
        val now = System.currentTimeMillis()
        val stats = MealDayStats.compute(meals, waterMl, dietGroups.value, now)
        val target = dailyNutritionTarget.value
        val nutritionSummary = stats.nutrition?.takeIf { it.kcal > 0 }?.let { n ->
            buildString {
                append("已摄入约 ${n.kcal.roundToInt()} kcal")
                if (target != null) append("（参考 ${target.kcal.roundToInt()} kcal）")
                append("，蛋白 ${n.protein.roundToInt()}g")
                if (target != null) append("/${target.proteinGrams.roundToInt()}g")
                append("，碳水 ${n.carbs.roundToInt()}g，脂肪 ${n.fat.roundToInt()}g")
            }
        }.orEmpty()
        return DayReviewInput(
            dateLabel = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()),
            meals = meals.sortedBy { it.eatenAt }.map { meal ->
                val decoded = MealItemsCodec.decode(meal.itemsJson)
                DayMealInput(
                    mealType = meal.mealType,
                    eatenAt = meal.eatenAt,
                    foods = decoded.foods.map { it.name },
                    categories = MealCategories.orderedPresent(decoded.foods.map { it.category }.toSet()),
                    ingredients = decoded.foods.map { it.ingredients.trim() }.filter { it.isNotEmpty() },
                    review = decoded.review,
                    kcal = meal.resolvedNutrition()?.kcal?.roundToInt(),
                    context = decoded.journal.context,
                    satiety = decoded.journal.satiety,
                    feelings = decoded.journal.feelings
                )
            },
            waterMl = waterMl,
            profile = personalProfile(),
            nutritionSummary = nutritionSummary,
            structureSummary = stats.report.let { r ->
                buildString {
                    append("食物种类 ").append(r.foodKinds).append(" 种（建议 12 种以上）")
                    val warn = r.dimensions.filter { it.status == com.nutrilens.engine.DietStatus.WARN }.map { it.title }
                    if (warn.isNotEmpty()) append("；需注意：").append(warn.joinToString("、"))
                    // 升糖倾向不是「有没有吃」的问题，INFO 时也值得让模型知道具体食物与 GI，否则点评只能泛泛而谈
                    r.dimensions.firstOrNull { it.id == com.nutrilens.engine.DietQuality.ID_GLYCEMIC }
                        ?.takeIf { it.status != com.nutrilens.engine.DietStatus.GOOD }
                        ?.let { append("；升糖倾向：").append(it.detail) }
                    if (r.special.isNotEmpty()) append("；特定人群关注：").append(r.special.joinToString("、") { it.title })
                }
            },
            nowMillis = now
        )
    }

    /** 把本地记忆里的个人情况、饮食目标与忌口汇成一句话，供 AI 做个性化解读。 */
    private fun personalProfile(): String = buildString {
        val groups = dietGroups.value
        if (groups.isNotEmpty()) append("人群：").append(groups.joinToString("、") { DietGroupRules.label(it) })
        val mems = memories.value.filter {
            it.category in setOf(MemoryCategory.GOAL, MemoryCategory.DIET, MemoryCategory.HEALTH) && it.content.isNotBlank()
        }
        if (mems.isNotEmpty()) {
            if (isNotEmpty()) append("；")
            append(mems.joinToString("；") { it.content })
        }
    }

    fun dismissMessage() { _appMessage.value = null }

    /** 写库失败给一句短提示，成功保持安静。 */
    private suspend fun writeOrNotify(failureText: String, write: suspend () -> Unit): Boolean =
        guardedWrite(
            onFailure = { t ->
                logWriteFailure(failureText, t)
                showMessage(failureText, AppMessageTone.ERROR)
            },
            write = write
        )

    // 异常信息可能带有用户写入的内容，只在调试包输出
    private fun logWriteFailure(what: String, t: Throwable) {
        if (BuildConfig.DEBUG) android.util.Log.w("NutriLensWrite", what, t)
    }

    fun showMessage(
        text: String,
        tone: AppMessageTone = AppMessageTone.INFO,
        durationMs: Long = 3500L,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        _appMessage.value = AppMessage(++messageSeq, text, tone, durationMs, actionLabel, onAction)
    }

    fun deleteWater(water: WaterEntity) {
        viewModelScope.launch {
            val deleted = writeOrNotify("这杯水没删掉，请再试一次") {
                withContext(Dispatchers.IO) { waterDao.deleteById(water.id) }
            }
            if (deleted) refreshDayReview()
        }
    }

    /**
     * 扫描页内联提示：AI 未配置或不支持看图时，页内给出「去配置 AI」入口。
     * 配置完成后这个值会自动变回 false，提示随之消失。
     */
    val scanNeedsAiSetup: StateFlow<Boolean> =
        settings.aiSettingsFlow.map { !it.canRecognize }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 进入拍照识别。AI 未配置时同样进页，由页内提示引导配置，避免用户拍完才发现不能识别。 */
    fun openScan() {
        viewModelScope.launch {
            if (!aiReadyForVision()) showMessage(AI_REQUIRED_HINT, AppMessageTone.WARNING, 5000L)
            // 每次进入默认拍照识别；扫条码由页内切换
            goTo(Screen.SCAN) { it.copy(scanMode = ScanMode.NUTRITION, error = null) }
        }
    }

    /** 结果页「重新拍照」：替换当前结果页，不把失败的结果留在返回栈里。 */
    fun retakeScan() {
        goTo(Screen.SCAN, replace = true) { it.copy(scanMode = ScanMode.NUTRITION, error = null) }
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
                val parsed = MealVision.parse(result) ?: throw IllegalStateException("识别结果无法解析，请重拍或手动记录")
                if (parsed.items.isEmpty()) throw IllegalStateException(parsed.notes.ifBlank { "没有识别到食物或饮水，请重拍或手动记录" })
                savedImage = withContext(Dispatchers.IO) {
                    ImagePaths.join(scanImages.saveAllForMeal(bitmaps))
                }
                val now = System.currentTimeMillis()
                // 纯水立刻写 water_log；蜂蜜水等非纯水留到确认保存后再记，避免放弃仍入账
                val split = MealHydration.splitRecognition(parsed.items, waterCupMl.value)
                if (split.immediateWaterMl.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        split.immediateWaterMl.forEach { ml -> waterDao.insert(WaterEntity(at = now, ml = ml)) }
                    }
                    refreshDayReview()
                }
                val waterNoticeText = if (split.immediateWaterMl.isEmpty()) null else
                    "已记录饮水 ${split.immediateWaterMl.sum()} ml" +
                        (if (split.usedCupFallback) "（按水杯约 ${waterCupMl.value} ml 估算）" else "")
                if (split.foodEntries.isEmpty()) {
                    // 只识别到纯水：直接入账，回到饮食页
                    scanImages.delete(savedImage)
                    showMessage(
                        waterNoticeText ?: "没有识别到可记录的食物或饮水，请重拍",
                        if (waterNoticeText != null) AppMessageTone.SUCCESS else AppMessageTone.WARNING,
                        4000L
                    )
                    _mealDraft.value = null
                    goTo(Screen.MEAL) { it.copy(processing = false, error = null) }
                    return@launch
                }
                val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
                val type = when (calendar.get(java.util.Calendar.HOUR_OF_DAY)) { in 5..10 -> "早餐"; in 11..14 -> "午餐"; in 17..21 -> "晚餐"; else -> "加餐" }
                _mealDraft.value = MealDraft(
                    imagePath = savedImage,
                    foods = split.foodEntries,
                    mealType = type,
                    review = parsed.review,
                    mealTime = now,
                    origin = TrustOrigin.AI_VISION
                )
                if (waterNoticeText != null) showMessage(waterNoticeText, AppMessageTone.SUCCESS, 4000L)
                goTo(Screen.MEAL_CONFIRM) { it.copy(processing = false, error = null) }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                // 照片还在拍摄页的缩略图里。删掉这次没能用上的副本，留在原地让用户重试。
                scanImages.delete(savedImage)
                val message = t.message ?: "餐食识别失败，请重试"
                showMessage(message, AppMessageTone.ERROR, 6000L)
                _ui.update { it.copy(processing = false) }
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
        _mealTextError.value = null
        // 纯文字记录不弹全屏等待层：进度由输入弹窗内的按钮状态提示，避免长时间遮住页面。
        _ui.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.canRecognize) throw IllegalStateException(AI_REQUIRED_HINT)
                val userText = "用户用文字描述了这一餐：\n$description\n\n" +
                    "请据此按约定 JSON 输出食物名称、分类、估算克数与烹饪方式、该份宏量营养参考以及整餐评价。"
                val result = AiClient.completeText(
                    cfg.copy(temperature = 0.0), MealVision.TEXT_SYSTEM_PROMPT, userText,
                    maxTokens = 1500, timeoutMs = 25_000,
                    purpose = com.nutrilens.app.ai.AiPurpose.RECOGNIZE_MEAL,
                    thinking = if (cfg.isDeepSeek) AiSettings.THINKING_LOW else AiSettings.THINKING_OFF
                ).getOrElse { throw IllegalStateException("餐食识别失败：${it.message ?: "请求错误"}") }
                val parsed = MealVision.parse(result)
                    ?: throw IllegalStateException("识别结果无法解析，请换种说法或手动记录")
                if (parsed.items.isEmpty()) {
                    throw IllegalStateException(parsed.notes.ifBlank { "没有识别到食物，请补充食物名称或手动记录" })
                }
                val now = System.currentTimeMillis()
                // 纯水立刻写 water_log；蜂蜜水等非纯水留到确认保存后再记，避免放弃仍入账
                val split = MealHydration.splitRecognition(parsed.items, waterCupMl.value)
                if (split.immediateWaterMl.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        split.immediateWaterMl.forEach { ml -> waterDao.insert(WaterEntity(at = now, ml = ml)) }
                    }
                    refreshDayReview()
                }
                val waterNoticeText = if (split.immediateWaterMl.isEmpty()) null else
                    "已记录饮水 ${split.immediateWaterMl.sum()} ml" +
                        (if (split.usedCupFallback) "（按水杯约 ${waterCupMl.value} ml 估算）" else "")
                if (split.foodEntries.isEmpty()) {
                    showMessage(
                        waterNoticeText ?: "没有识别到可记录的食物或饮水，请补充食物名称",
                        if (waterNoticeText != null) AppMessageTone.SUCCESS else AppMessageTone.WARNING,
                        4000L
                    )
                    _mealDraft.value = null
                    _mealTextError.value = null
                    goTo(Screen.MEAL) { it.copy(processing = false, error = null) }
                    return@launch
                }
                val calendar = java.util.Calendar.getInstance().apply { timeInMillis = now }
                val type = when (calendar.get(java.util.Calendar.HOUR_OF_DAY)) { in 5..10 -> "早餐"; in 11..14 -> "午餐"; in 17..21 -> "晚餐"; else -> "加餐" }
                _mealDraft.value = MealDraft(
                    imagePath = null,
                    foods = split.foodEntries,
                    mealType = type,
                    review = parsed.review,
                    mealTime = now,
                    origin = TrustOrigin.AI_TEXT
                )
                if (waterNoticeText != null) showMessage(waterNoticeText, AppMessageTone.SUCCESS, 4000L)
                _mealTextError.value = null
                goTo(Screen.MEAL_CONFIRM) { it.copy(processing = false, error = null) }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                // 不跳页。文字草稿留在弹窗里，原因也交给弹窗显示。
                _mealTextError.value = t.message ?: "餐食识别失败，请重试"
                _ui.update { it.copy(processing = false) }
            } finally {
                _mealRecognizing.value = false
            }
        }
    }

    /** 直接设置用餐时间戳（供日期/时间选择器使用）。 */
    fun setMealTimeMillis(millis: Long) {
        _mealDraft.update { d -> d?.copy(mealTime = millis) }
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

    /**
     * 把这一餐挪到 [daysAgo] 天前（0=今天），用于凌晨补记昨天、前天。
     * 日期以「今天」为基准计算、时分沿用原值，所以来回切换能正确回到今天。
     */
    fun setMealDateDaysAgo(daysAgo: Int) {
        _mealDraft.update { d ->
            if (d == null) d else {
                val src = java.util.Calendar.getInstance().apply { timeInMillis = d.mealTime }
                val target = java.util.Calendar.getInstance().apply {
                    add(java.util.Calendar.DAY_OF_YEAR, -daysAgo.coerceIn(0, 6))
                    set(java.util.Calendar.HOUR_OF_DAY, src.get(java.util.Calendar.HOUR_OF_DAY))
                    set(java.util.Calendar.MINUTE, src.get(java.util.Calendar.MINUTE))
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                // 不能记到未来
                d.copy(mealTime = minOf(target.timeInMillis, System.currentTimeMillis()))
            }
        }
    }

    fun setMealFoodName(index: Int, name: String) {
        _mealDraft.update { draft -> draft?.let { d ->
            d.copy(foods = d.foods.mapIndexed { i, e ->
                if (i == index) reestimateFood(e.copy(name = name)) else e
            })
        } }
    }

    fun setMealFoodCategory(index: Int, category: String) {
        val normalized = MealCategories.normalize(category)
        _mealDraft.update { draft -> draft?.let { d ->
            d.copy(foods = d.foods.mapIndexed { i, e ->
                if (i == index) reestimateFood(e.copy(category = normalized)) else e
            })
        } }
    }

    /** 调整某项食物的克数。已有营养按比例缩放，包装精确值不会被重新估掉。 */
    fun setMealFoodGrams(index: Int, grams: Double) {
        if (!grams.isFinite()) return
        val clamped = grams.coerceIn(1.0, 2000.0)
        _mealDraft.update { draft -> draft?.let { d ->
            d.copy(foods = d.foods.mapIndexed { i, e ->
                if (i != index) e else scaleFoodGrams(e, clamped)
            })
        } }
    }

    private fun scaleFoodGrams(entry: MealFoodEntry, grams: Double): MealFoodEntry {
        if (WaterIntake.isWaterName(entry.name)) return reestimateFood(entry, grams)
        val oldGrams = entry.grams
        val oldNutrition = entry.nutrition
        if (oldGrams == null || oldGrams <= 0.0 || oldNutrition == null) {
            return reestimateFood(entry, grams)
        }
        val scaled = MealNutritionEstimator.scaleNutrition(oldNutrition, oldGrams, grams)
        val ratio = (grams / oldGrams).coerceIn(0.0005, 20.0)
        fun scaleBound(value: Double?): Double? =
            value?.takeIf { it.isFinite() }?.let { (it * ratio).coerceAtLeast(0.0) }
        return entry.copy(
            grams = grams,
            nutrition = scaled,
            kcalMin = scaleBound(entry.kcalMin),
            kcalMax = scaleBound(entry.kcalMax)
        )
    }

    private fun reestimateFood(entry: MealFoodEntry, grams: Double? = entry.grams): MealFoodEntry {
        if (WaterIntake.isWaterName(entry.name)) {
            return entry.copy(
                grams = null,
                nutrition = null,
                kcalMin = null,
                kcalMax = null,
                nutritionSource = null,
                nutritionNote = ""
            )
        }
        val est = MealNutritionEstimator.estimateItem(
            name = entry.name,
            category = entry.category,
            grams = grams,
            tags = entry.tags,
            cookingKey = entry.cooking,
            aiTotal = entry.nutrition
        )
        return entry.copy(
            grams = est.grams,
            nutrition = est.nutrition,
            kcalMin = est.kcalMin,
            kcalMax = est.kcalMax,
            nutritionSource = est.source,
            nutritionNote = est.note
        )
    }

    /** 按常用倍数（半份/标准/加大）微调某项食物份量。 */
    fun setMealJournalContext(context: String) {
        _mealDraft.update { d -> d?.copy(journal = d.journal.copy(context = if (d.journal.context == context) "" else context)) }
    }

    fun setMealJournalSatiety(satiety: String) {
        _mealDraft.update { d -> d?.copy(journal = d.journal.copy(satiety = if (d.journal.satiety == satiety) "" else satiety)) }
    }

    fun toggleMealJournalFeeling(feeling: String) {
        _mealDraft.update { d ->
            if (d == null) null else {
                val next = if (feeling in d.journal.feelings) d.journal.feelings - feeling else d.journal.feelings + feeling
                d.copy(journal = d.journal.copy(feelings = next))
            }
        }
    }

    fun setMealJournalNote(note: String) {
        _mealDraft.update { d -> d?.copy(journal = d.journal.copy(note = note.take(120))) }
    }

    /** 在饮食时间线或详情里快捷补记餐后体感，无需重新走确认页。 */
    fun updateMealJournal(meal: MealEntity, journal: MealJournalMeta) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = runCatching { mealDao.findById(meal.id) }.getOrNull() ?: meal
            val decoded = MealItemsCodec.decode(current.itemsJson)
            val updated = current.copy(
                itemsJson = MealItemsCodec.encode(decoded.foods, decoded.review, journal),
                updatedAt = System.currentTimeMillis()
            )
            runCatching { mealDao.update(updated) }
                .onSuccess {
                    showMessage("已更新餐后体感", AppMessageTone.SUCCESS, 2200L)
                    withContext(Dispatchers.Main) { refreshDayReview() }
                }
                .onFailure { t -> showMessage("更新失败：${t.message ?: "未知错误"}", AppMessageTone.ERROR) }
        }
    }

    fun removeMealFood(index: Int) {
        _mealDraft.update { draft -> draft?.let { it.copy(foods = it.foods.filterIndexed { i, _ -> i != index }) } }
    }

    fun addMealFood(name: String, category: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        if (WaterIntake.isWaterName(trimmed)) {
            viewModelScope.launch {
                val ml = waterCupMl.value
                runCatching { waterDao.insert(WaterEntity(at = System.currentTimeMillis(), ml = ml)) }
                    .onSuccess { showMessage("已记一杯水（${ml} ml）", AppMessageTone.SUCCESS, 1800L) }
                    .onFailure { t -> showMessage("记水失败：${t.message ?: "未知错误"}", AppMessageTone.ERROR) }
            }
            return
        }
        val normalizedCat = MealCategories.normalize(category)
        val est = MealNutritionEstimator.estimateItem(name = trimmed, category = normalizedCat)
        _mealDraft.update { draft -> draft?.let {
            it.copy(
                foods = it.foods + MealFoodEntry(
                    name = trimmed,
                    category = normalizedCat,
                    grams = est.grams,
                    nutrition = est.nutrition,
                    kcalMin = est.kcalMin,
                    kcalMax = est.kcalMax,
                    nutritionSource = est.source,
                    nutritionNote = est.note
                )
            )
        } }
    }

    /**
     * 包装扫描联动：把当前识别出的包装食品一键转入餐食确认页，
     * 营养表按精确值进入第 1 层估算，默认吃一份（从净含量/单份规格推断，可调克数）。
     */
    fun logHistoryAsMeal(item: HistoryEntity) {
        if (item.kind != HistoryEntity.KIND_PRODUCT) {
            showMessage("这条不是完整食品识别，先打开后再记入", AppMessageTone.INFO)
            openHistory(item)
            return
        }
        val record = com.nutrilens.app.ai.ProductRecord.decode(item.rawText)
        if (record == null) {
            showMessage("这条记录读不出来，没有记入", AppMessageTone.ERROR)
            return
        }
        viewModelScope.launch {
            val nutrition = withContext(Dispatchers.Default) {
                record.nutritionText.takeIf { it.isNotBlank() }?.let { analyzeText(it) }?.takeIf { it.ok }
            }
            _productInfo.value = record.product
            _productNutrition.value = nutrition
            _productImage.value = item.imagePath
            currentProductRecord = record
            currentProductHistoryId = item.id
            logScannedProductAsMeal()
        }
    }

    fun logScannedProductAsMeal() {
        val info = _productInfo.value
        val analysis = _productNutrition.value
        val name = info.name.trim().ifBlank { "包装食品" }
        val category = MealCategories.normalize(name)
        // 只有能折算成每 100g 的营养表才能当精确值。每份表缺能量时，退回总能量行。
        val packagedPer100 = analysis?.takeIf { it.normalizable }?.per100?.takeIf { it.isNotEmpty() }?.let { per100 ->
            val energyKj = per100["energy"]?.takeIf { it.isFinite() && it > 0.0 }
                ?: analysis.energy.totalKJ.takeIf { it.isFinite() && it > 0.0 }
                ?: 0.0
            runCatching {
                FoodNutrition(
                    kcal = (energyKj / 4.184).coerceAtLeast(0.0),
                    protein = (per100["protein"] ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
                    fat = (per100["fat"] ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
                    carbs = (per100["carb"] ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
                    fiber = (per100["fiber"] ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0,
                    sodium = (per100["sodium"] ?: 0.0).takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
                )
            }.getOrNull()
        }
        val defaultGrams = analysis?.servingSize?.takeIf { it.isFinite() && it in 1.0..2000.0 }
            ?: MealCompanion.parseNetContentGrams(info.netContent)?.takeIf { it in 1.0..2000.0 }
            ?: 100.0
        val est = MealNutritionEstimator.estimateItem(
            name = name,
            category = category,
            grams = defaultGrams,
            exactPer100g = packagedPer100
        )
        val now = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val mealType = when (cal.get(java.util.Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早餐"
            in 11..14 -> "午餐"
            in 17..21 -> "晚餐"
            else -> "加餐"
        }
        val entry = MealFoodEntry(
            name = name,
            category = category,
            grams = est.grams,
            nutrition = est.nutrition,
            kcalMin = est.kcalMin,
            kcalMax = est.kcalMax,
            nutritionSource = est.source,
            nutritionNote = est.note,
            ingredients = currentProductRecord?.ingredientsRaw?.trim().orEmpty()
        )
        val sourceImage = _productImage.value
        val mealImage = sourceImage?.let { scanImages.copyToMeal(it) }
        if (sourceImage != null && mealImage == null) {
            showMessage("照片没能单独保存，这次没有记入餐食", AppMessageTone.ERROR)
            return
        }
        _mealDraft.value = MealDraft(
            imagePath = mealImage,
            foods = listOf(entry),
            mealType = mealType,
            review = analysis?.verdict?.summary.orEmpty(),
            mealTime = now,
            origin = TrustOrigin.AI_VISION,
            journal = MealJournalMeta(context = if (mealType == "加餐") "加餐" else "")
        )
        goTo(Screen.MEAL_CONFIRM) { it.copy(error = null) }
    }

    fun setMealType(type: String) {
        if (type !in setOf("早餐", "午餐", "晚餐", "加餐")) return
        _mealDraft.update { it?.copy(mealType = type) }
    }

    fun saveMeal() {
        val draft = _mealDraft.value ?: return
        val foods = draft.foods.filter { it.name.isNotBlank() }
        if (foods.isEmpty()) {
            _ui.update { it.copy(error = "请至少记录一样食物再保存") }
            return
        }
        // 连点「保存」只写一条：插入返回前草稿还在，第二次点击会再插一条
        if (mealSaving) return
        mealSaving = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val editingId = draft.editingMealId
                val itemNuts = foods.mapNotNull { it.nutrition }
                val totalNut = if (itemNuts.isNotEmpty()) itemNuts.fold(FoodNutrition.ZERO) { a, b -> a + b } else null
                val nowSaved = System.currentTimeMillis()
                val existing = editingId?.let { id -> runCatching { mealDao.findById(id) }.getOrNull() }
                val entity = MealEntity(
                    id = editingId ?: 0L,
                    eatenAt = draft.mealTime, mealType = draft.mealType, imagePath = draft.imagePath,
                    itemsJson = MealItemsCodec.encode(foods, draft.review, draft.journal),
                    kcalMid = totalNut?.kcal,
                    proteinG = totalNut?.protein,
                    fatG = totalNut?.fat,
                    carbG = totalNut?.carbs,
                    fiberG = totalNut?.fiber,
                    sodiumMg = totalNut?.sodium,
                    // 来源随记录保存，饮食页据此决定标不标「AI 看图识别」
                    source = TrustOrigin.toStoredSource(draft.origin),
                    createdAt = existing?.createdAt ?: nowSaved,
                    updatedAt = nowSaved
                )
                val saveResult = if (editingId != null) {
                    runCatching { mealDao.update(entity) }.map { editingId }
                } else {
                    runCatching {
                        db.withTransaction {
                            val id = mealDao.insert(entity)
                            val deferred = MealHydration.deferredWaterMl(foods, waterCupMl.value)
                            deferred.forEach { ml -> waterDao.insert(WaterEntity(at = draft.mealTime, ml = ml)) }
                            id
                        }
                    }
                }
                saveResult.onSuccess {
                    withContext(Dispatchers.Main) {
                        _mealDraft.value = null
                        goTo(Screen.MEAL) { it.copy(error = null) }
                        showMessage(
                            if (editingId != null) "已更新餐食记录" else "已保存餐食记录",
                            AppMessageTone.SUCCESS
                        )
                        refreshDayReview()
                    }
                }.onFailure { t ->
                    withContext(Dispatchers.Main) {
                        _ui.update { it.copy(error = "${if (editingId != null) "更新" else "保存"}餐食失败：${t.message ?: "未知错误"}") }
                    }
                }
            } finally {
                mealSaving = false
            }
        }
    }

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

    /** 用一条常吃组合开一份新草稿（不改动历史记录），直接进确认页。 */
    fun applyMealCombo(combo: MealCombos.Combo) {
        if (combo.foods.isEmpty()) return
        val enriched = combo.foods.map { f ->
            if (f.nutrition != null) f
            else {
                val est = MealNutritionEstimator.estimateItem(name = f.name, category = f.category, tags = f.tags)
                f.copy(
                    grams = est.grams,
                    nutrition = est.nutrition,
                    kcalMin = est.kcalMin,
                    kcalMax = est.kcalMax,
                    nutritionSource = est.source,
                    nutritionNote = est.note
                )
            }
        }
        _mealDraft.value = MealDraft(
            imagePath = null,
            foods = enriched,
            mealType = combo.mealType,
            review = "",
            mealTime = System.currentTimeMillis(),
            origin = TrustOrigin.COMBO
        )
        goTo(Screen.MEAL_CONFIRM) { it.copy(error = null) }
    }

    fun editMeal(meal: MealEntity) {
        val decoded = MealItemsCodec.decode(meal.itemsJson)
        _mealDraft.value = MealDraft(
            imagePath = meal.imagePath,
            foods = decoded.foods,
            mealType = meal.mealType,
            review = decoded.review,
            mealTime = meal.eatenAt,
            editingMealId = meal.id,
            // 旧记录的来源可能是早期统一写入的 ai_review，还原不出来就留空
            origin = TrustOrigin.fromStoredSource(meal.source),
            journal = decoded.journal
        )
        goTo(Screen.MEAL_CONFIRM) { it.copy(error = null) }
    }

    /** 新餐还没保存就离开确认页时，删掉这次复制出来的照片。编辑已有餐不删。 */
    private fun discardUnsavedMealDraft() {
        val draft = _mealDraft.value ?: return
        if (draft.editingMealId == null) scanImages.delete(draft.imagePath)
        _mealDraft.value = null
    }

    /**
     * 系统返回键：子页面回到上一级；返回 false 表示已在首页，交给系统退出。
     * 正常情况下由返回栈决定目标页；栈为空（如应用重启后直接停在二级页）时再按页面语义兜底。
     */
    fun back(): Boolean {
        val current = _ui.value.screen
        if (current == Screen.HOME) return false
        val previous = synchronized(navLock) { screenStack.pop() }
        if (previous != null && previous != current) {
            applyScreen(previous)
            return true
        }
        val target = when (current) {
            Screen.MEAL -> Screen.HOME
            Screen.MEAL_WEEK -> Screen.MEAL
            Screen.DIET_SCHOOL -> {
                clearDietSchoolSample()
                _dietSchoolFocusId.value = null
                Screen.MEAL
            }
            // 没有栈可依时按草稿来源判断：编辑已有记录回饮食页，新识别的草稿回扫描页
            Screen.MEAL_CONFIRM -> if (_mealDraft.value?.editingMealId != null) Screen.MEAL else Screen.MEAL_SCAN
            Screen.MEAL_SCAN -> Screen.MEAL
            Screen.AI -> when (_aiTopic.value) {
                AiTopic.INGREDIENTS -> Screen.INGREDIENT_RESULT
                AiTopic.NUTRITION -> Screen.RESULT
                AiTopic.GENERAL -> Screen.HOME
            }
            Screen.SETTINGS -> Screen.HOME
            Screen.AI_SETTINGS, Screen.APPEARANCE, Screen.MEMORY, Screen.USAGE, Screen.ABOUT -> Screen.SETTINGS
            else -> Screen.HOME
        }
        applyScreen(target)
        return true
    }

    fun setScanMode(mode: ScanMode) {
        _ui.update { it.copy(scanMode = mode, error = null) }
    }

    private val _additiveQuery = MutableStateFlow<String?>(null)
    /** 从识别结果点进添加剂百科时预填的名称；首页进入为 null。 */
    val additiveQuery: StateFlow<String?> = _additiveQuery

    fun openAdditiveLibrary(name: String? = null) {
        _additiveQuery.value = name?.trim()?.takeIf { it.isNotEmpty() }
        goTo(Screen.ADDITIVES) { it.copy(error = null) }
    }

    private val _standardCode = MutableStateFlow<String?>(null)
    /** 从扫描结果点进食品标准百科时要直接展开的标准号；首页进入为 null。 */
    val standardCode: StateFlow<String?> = _standardCode

    fun openBodyMetrics() { goTo(Screen.BODY_METRIC) { it.copy(error = null) } }

    /** 新增一条指标记录；血压的第二项是舒张压。数值不合法时静默丢弃，不写脏数据。 */
    fun addBodyMetric(kind: String, value: Double, second: Double?, at: Long, note: String = "") {
        val k = com.nutrilens.engine.BodyMetricKind.fromKey(kind) ?: return
        if (!value.isFinite() || value <= 0.0) return
        if (k == com.nutrilens.engine.BodyMetricKind.BLOOD_PRESSURE && (second == null || !second.isFinite() || second <= 0.0)) return
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("这次记录没存上，请重新记一次") {
                bodyMetricDao.insert(
                    com.nutrilens.app.data.BodyMetricEntity(
                        kind = k.key, value = value, second = second, at = at, note = note.trim()
                    )
                )
            }
        }
    }

    fun deleteBodyMetric(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            writeOrNotify("这条记录没删掉，请再试一次") { bodyMetricDao.deleteById(id) }
        }
    }

    fun openGlycemicIndex() {
        goTo(Screen.GLYCEMIC) { it.copy(error = null) }
    }

    fun openFoodStandards(code: String? = null) {
        _standardCode.value = code
        _standardLookupHint.value = null
        goTo(Screen.FOOD_STANDARDS) { it.copy(error = null) }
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

    /** 升糖页查不到时：AI 联网核对 GI，成功后写入 custom_gi 并刷新本地表。 */
    fun lookupMissingGlycemic(query: String) {
        val q = query.trim()
        if (q.length < 1) return
        val hit = com.nutrilens.engine.GlycemicIndex.find(q)
        if (hit != null) {
            _glycemicLookupHint.value = "本地已有「${hit.name}」：GI ${com.nutrilens.engine.GlycemicIndex.formatGi(hit.gi)}"
            return
        }
        if (_glycemicLookupLoading.value && lastGlycemicLookupQuery == q) return
        lastGlycemicLookupQuery = q
        _glycemicLookupLoading.value = true
        _glycemicLookupHint.value = "正在联网查「$q」…"
        viewModelScope.launch {
            try {
                val cfg = settings.aiSettingsFlow.first()
                if (!cfg.isConfigured) {
                    _glycemicLookupHint.value = "未配置 AI，无法自动补查"
                    return@launch
                }
                val history = listOf(
                    com.nutrilens.app.ai.AiMessage(role = "system", content = com.nutrilens.app.ai.GlycemicLookup.SYSTEM_PROMPT),
                    com.nutrilens.app.ai.AiMessage(role = "user", content = com.nutrilens.app.ai.GlycemicLookup.userText(q))
                )
                val out = AiClient.converse(
                    cfg.copy(webSearch = true, temperature = 0.0),
                    history,
                    com.nutrilens.app.ai.AiPurpose.LOOKUP_GI,
                    null
                ) {}.getOrElse { throw IllegalStateException(it.message ?: "查证失败") }
                val text = out.messages.lastOrNull { it.role == "assistant" && it.toolCalls.isEmpty() }?.content.orEmpty()
                val found = com.nutrilens.app.ai.GlycemicLookup.parse(text)
                if (found == null) {
                    _glycemicLookupHint.value = "没查到「$q」的可靠 GI 数据，可换个叫法或问咨询"
                    return@launch
                }
                withContext(Dispatchers.IO) {
                    customGlycemicDao.insert(
                        com.nutrilens.app.data.CustomGlycemicEntity(
                            id = com.nutrilens.app.data.CustomGlycemicEntity.normalizeName(found.name),
                            name = found.name,
                            category = found.category,
                            gi = found.gi,
                            note = found.note,
                            source = found.source,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
                _glycemicLookupHint.value = "已补充「${found.name}」：GI ${com.nutrilens.engine.GlycemicIndex.formatGi(found.gi)}，已写入本地"
                showMessage("已写入本地 GI 表：${found.name}", AppMessageTone.SUCCESS)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                _glycemicLookupHint.value = "查证失败：${t.message ?: "网络错误"}"
            } finally {
                _glycemicLookupLoading.value = false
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
                .onSuccess { showMessage("AI 设置已保存", AppMessageTone.SUCCESS) }
                .onFailure { t -> _ui.update { st -> st.copy(error = "保存失败：${t.message ?: "未知错误"}") } }
        }
    }

    /** 保存自定义咨询提示词；传空串或与内置相同则恢复默认。 */
    fun saveCustomPrompt(text: String) {
        viewModelScope.launch {
            val t = text.trim().takeUnless { it == AgentPrompt.SYSTEM_PROMPT }.orEmpty()
            runCatching { settings.setCustomPrompt(t) }
                .onSuccess {
                    showMessage(
                        if (t.isEmpty()) "已恢复默认提示词" else "提示词已保存，新对话生效",
                        AppMessageTone.SUCCESS
                    )
                }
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
        goTo(Screen.AI) { it.copy(error = null) }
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
        startConsultWithQuestion(q)
    }

    /**
     * 营养成分表结果页的「AI 解读」。这个页面只有 [AnalysisResult]，产品状态可能还是上一款的，
     * 所以单独组问题，避免把别的产品带进咨询。
     */
    fun openNutritionConsult() {
        val r = _result.value
        val title = _resultTitle.value?.takeIf { it.isNotBlank() }
        val q = buildString {
            append("请帮我解读刚扫描的")
            append(title?.let { "「$it」" } ?: "这份营养成分表")
            append("：这些数据说明了什么，有哪些需要注意的地方。")
            if (r != null) {
                val facts = buildList {
                    add("本地结论：" + r.verdict.title + "。" + r.verdict.summary.trim())
                    val per100 = r.per100
                    val numbers = buildList {
                        per100["energy"]?.let { add("能量 " + (it * 0.239).toInt() + " 千卡/100g") }
                        per100["protein"]?.let { add("蛋白质 " + it + "g/100g") }
                        per100["fat"]?.let { add("脂肪 " + it + "g/100g") }
                        per100["carb"]?.let { add("碳水化合物 " + it + "g/100g") }
                        per100["sodium"]?.let { add("钠 " + it.toInt() + "mg/100g") }
                        per100["sugar"]?.let { add("糖 " + it + "g/100g") }
                    }
                    if (numbers.isNotEmpty()) add(numbers.joinToString("；"))
                    if (r.warnings.isNotEmpty()) add("偏高项：" + r.warnings.joinToString("、") { it.name })
                    if (r.verdict.missingCore.isNotEmpty()) {
                        add("标签未读到的强制标示项：" + r.verdict.missingCore.joinToString("、"))
                    }
                }
                append("\n已知信息：\n").append(facts.joinToString("\n"))
            }
        }
        startConsultWithQuestion(q)
    }

    /** 携带一个开场问题进入咨询；产品解读与营养成分解读共用。 */
    private fun startConsultWithQuestion(q: String) {
        _aiTopic.value = AiTopic.GENERAL
        _generalAi.value = AiChatState()
        resetSessionAgentState(AiTopic.GENERAL)
        consultSessionId = null
        _currentConsultId.value = null
        goTo(Screen.CONSULT) { it.copy(error = null) }
        askAi(q)
    }

    /**
     * 手动输入标签文本。本地解析、不依赖 AI，是没相机、识别失败或 AI 未配置时的兜底入口，
     * 也是「请重拍或手动输入」这句提示真正兑现的地方。
     */
    fun openManual(mode: ScanMode = _ui.value.scanMode) {
        goTo(Screen.MANUAL) { it.copy(scanMode = mode, error = null) }
    }

    fun openConsult() {
        _aiTopic.value = AiTopic.GENERAL
        goTo(Screen.CONSULT) { it.copy(error = null) }
        if (_generalAi.value.messages.isEmpty()) refreshConsultStarters()
    }

    /** AI 页返回到对应的结果页。 */
    fun closeAi() {
        back()
    }

    /** 记录页：让 AI 点评某一天扫的食品。 */
    fun askAboutSession(items: List<HistoryEntity>) {
        if (items.isEmpty()) return
        openConsult()
        askAi(com.nutrilens.app.data.ScanSessions.dayReviewQuestion(items))
    }

    /** 饮食页：带着当天膳食结构进入咨询追问。kind = improve / plan / trend。 */
    fun askAboutDayDiet(kind: String) {
        val meals = mealsToday.value
        val water = waterToday.value.sumOf { it.ml }
        if (meals.isEmpty() && water == 0) {
            showMessage("先记录一餐，再来问更准")
            return
        }
        val digest = runCatching {
            MealDigest.digest(meals, water, dietGroups.value, System.currentTimeMillis())
        }.getOrDefault("")
        val week = dietWeekReport.value
        val weekText = if (week.hasContent) {
            buildString {
                append(week.summary)
                if (week.concerns.isNotEmpty()) append(" 需注意：").append(week.concerns.joinToString("；"))
                if (week.tips.isNotEmpty()) append(" 建议：").append(week.tips.joinToString("；"))
            }
        } else {
            MealWeekStats.insights(mealWeekDays.value).joinToString("；") { it.text }
        }
        val question = when (kind) {
            "plan" -> "帮我按今天的膳食结构，配一餐能补上短板的搭配，说清楚吃什么、大概多少量。\n【今日饮食】$digest"
            "trend" -> "结合我最近几天的记录，说说我膳食结构上的趋势，以及最值得改的一点。\n【近 7 天周报】$weekText\n【今日饮食】$digest"
            else -> "看看我今天的膳食结构，最该补什么、具体怎么补？\n【今日饮食】$digest"
        }
        openConsult()
        askAi(question)
    }

    /** 一次问多个角度（多选追问卡片）。 */
    fun askMany(questions: List<String>) {
        val qs = questions.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (qs.isEmpty()) return
        askAi(com.nutrilens.app.ai.AgentPrompt.multiQuestion(qs))
    }

    /** 每个话题一个进行中的请求，清空或重新生成时取消旧请求。 */
    private val aiJobs = HashMap<AiTopic, Job>()

    /** 每个话题的回答代号：新请求自增，旧协程的进度/结果写入前比对，避免晚到的回答覆盖新对话。 */
    private val aiGeneration = java.util.concurrent.ConcurrentHashMap<AiTopic, Int>()

    /** 咨询会话代号：新建、切换、清空、删除当前会话时自增，旧请求不会写进新会话。 */
    @Volatile
    private var consultEpoch = 0

    /** 正在保存餐食：连续点击「保存」时只执行一次。 */
    @Volatile
    private var mealSaving = false

    /** 产品解读任务：重新识别后取消上一次，避免旧解读覆盖新记录。 */
    private var productReviewJob: Job? = null

    private fun nextAiGeneration(t: AiTopic): Int = aiGeneration.merge(t, 1, Int::plus) ?: 1

    private fun isCurrentAiGeneration(t: AiTopic, generation: Int): Boolean = aiGeneration[t] == generation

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
                AiMessage("user", AgentPrompt.INGREDIENT_REQUEST, imagePath = ImagePaths.primary(_ingredientImage.value), hidden = true)
            }
            AiTopic.NUTRITION -> {
                val result = _result.value
                if (result == null || !result.ok) {
                    chat.update { it.copy(error = "没有可解读的分析结果，请先扫描营养成分表。") }
                    return
                }
                AiMessage("user", AgentPrompt.NUTRITION_REQUEST, imagePath = ImagePaths.primary(_resultImage.value), hidden = true)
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
        // 取消后仍可能有一帧进度或结果在途：代号自增，晚到的写入会被丢弃
        nextAiGeneration(t)
        chatFlow(t).update { it.copy(loading = false, streaming = emptyList(), error = "已停止生成") }
        flushMemoryBacklog()
    }

    fun clearAiChat() {
        val t = _aiTopic.value
        aiJobs.remove(t)?.cancel()
        chatFlow(t).value = AiChatState()
        resetSessionAgentState(t)
        // 清空即开始一段新对话：旧会话已随每条消息落盘，这里只断开当前会话。
        if (t == AiTopic.GENERAL) {
            consultEpoch++
            consultSessionId = null
            _currentConsultId.value = null
        }
    }

    /** 开始一段新的咨询对话。 */
    fun newConsult() {
        aiJobs.remove(AiTopic.GENERAL)?.cancel()
        consultEpoch++
        _aiTopic.value = AiTopic.GENERAL
        _generalAi.value = AiChatState()
        resetSessionAgentState(AiTopic.GENERAL)
        consultSessionId = null
        _currentConsultId.value = null
        goTo(Screen.CONSULT)
        refreshConsultStarters(force = true)
    }

    /** 打开历史会话。 */
    fun openConsultSession(id: Long) {
        aiJobs.remove(AiTopic.GENERAL)?.cancel()
        consultEpoch++
        viewModelScope.launch {
            val s = runCatching { consultDao.findById(id) }.getOrNull() ?: return@launch
            _aiTopic.value = AiTopic.GENERAL
            resetSessionAgentState(AiTopic.GENERAL)
            // ConsultChatCodec 不落盘 tool 消息，ingest 无效，不必再喂状态栏
            val decoded = com.nutrilens.app.ai.ConsultChatCodec.decode(s.messagesJson)
            _generalAi.value = AiChatState(messages = decoded)
            consultSessionId = s.id
            _currentConsultId.value = s.id
            goTo(Screen.CONSULT)
        }
    }

    /** 删除历史会话；若删除的是当前会话则清空对话区。 */
    fun deleteConsultSession(id: Long) {
        viewModelScope.launch {
            // 没删掉就保留当前对话区，免得界面和历史列表对不上
            val deleted = writeOrNotify("对话没删掉，请再试一次") { consultDao.deleteById(id) }
            if (deleted && consultSessionId == id) {
                consultEpoch++
                consultSessionId = null
                _currentConsultId.value = null
                _generalAi.value = AiChatState()
                resetSessionAgentState(AiTopic.GENERAL)
            }
        }
    }

    /** 把当前咨询对话写入/更新到会话表。串行化，避免并发写入插出重复会话。 */
    private fun persistConsult() {
        val messages = _generalAi.value.messages
        if (messages.isEmpty()) return
        val json = com.nutrilens.app.ai.ConsultChatCodec.encode(messages)
        val now = System.currentTimeMillis()
        // 在发起协程前记下归属：协程可能在新会话后结束，不能让它改写当前会话指针
        val sessionId = consultSessionId
        val epoch = consultEpoch
        viewModelScope.launch(Dispatchers.IO) {
            consultMutex.withLock {
                writeOrNotify("这段对话没存进历史") {
                    val id = if (sessionId == null) {
                        val newId = consultDao.insert(
                            com.nutrilens.app.data.ConsultSessionEntity(
                                title = consultTitle(messages), messagesJson = json,
                                createdAt = now, updatedAt = now
                            )
                        )
                        if (epoch == consultEpoch) {
                            consultSessionId = newId
                            _currentConsultId.value = newId
                        }
                        newId
                    } else {
                        val cur = consultDao.findById(sessionId) ?: return@writeOrNotify
                        consultDao.update(cur.copy(messagesJson = json, updatedAt = now))
                        sessionId
                    }
                    // 等消息落库后再生成标题，否则标题用的还是旧内容
                    autoTitleConsult(id)
                }
            }
        }
    }

    fun renameConsultSession(id: Long, title: String) {
        val t = title.trim().take(30)
        if (t.isBlank()) return
        viewModelScope.launch { writeOrNotify("标题没改成，请再试一次") { consultDao.rename(id, t) } }
    }

    fun togglePinConsultSession(id: Long) {
        viewModelScope.launch {
            writeOrNotify("置顶没改成，请再试一次") {
                val s = consultDao.findById(id) ?: return@writeOrNotify
                consultDao.setPinned(id, !s.pinned)
            }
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
        // 本次请求的代号：停止或下一次提问后，旧协程晚到的进度与结果都不再写状态
        val generation = nextAiGeneration(t)
        if (t == AiTopic.GENERAL) persistConsult()
        aiJobs[t] = viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrDefault(AiSettings())
            if (!cfg.isConfigured) {
                if (isCurrentAiGeneration(t, generation)) {
                    chat.update { it.copy(loading = false, error = "尚未配置 AI Provider，请到「设置」中配置后再试。") }
                }
                return@launch
            }
            val history = chat.value.messages
            val onProgress: (List<com.nutrilens.app.ai.AiMessage>) -> Unit = { partial ->
                if (isCurrentAiGeneration(t, generation)) chat.update { it.copy(streaming = partial) }
            }
            val onSuccess: (com.nutrilens.app.ai.ConverseResult) -> Unit = { out ->
                if (isCurrentAiGeneration(t, generation)) {
                    sessionStatus.getValue(t).ingest(out.messages)
                    // ask 暂停轮也带 costYuan，避免软上限少算
                    out.costYuan?.let { sessionCost.getValue(t).addCost(it) }
                    chat.update { st ->
                        st.copy(loading = false, error = null, streaming = emptyList(),
                            messages = st.messages + out.messages, pendingAsk = out.ask)
                    }
                    if (t == AiTopic.GENERAL) persistConsult()
                    if (out.ask == null) flushMemoryBacklog()
                    if (out.truncated) {
                        showMessage(
                            "回答达到长度上限，已截断；可在 AI 设置里调大 Max tokens 后重试。",
                            AppMessageTone.WARNING
                        )
                    }
                }
            }
            val onFailure: (Throwable) -> Unit = { e ->
                if (e !is kotlinx.coroutines.CancellationException && isCurrentAiGeneration(t, generation)) {
                    chat.update { st ->
                        st.copy(
                            loading = false, streaming = emptyList(),
                            error = e.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置"
                        )
                    }
                    flushMemoryBacklog()
                }
            }
            val (guardedCfg, costNote) = sessionCost.getValue(t).guard(cfg)
            val requestCfg = guardedCfg.copy(temperature = AiParams.temperature(purposeOf(t), guardedCfg.temperature))
            if (replayOverride != null) {
                AiClient.converse(
                    requestCfg,
                    replayOverride, purposeOf(t), agentTools, onProgress
                ).onSuccess(onSuccess).onFailure(onFailure)
                return@launch
            }
            val hasImage = requestCfg.supportsVision && history.any { it.imagePath != null }
            // minSdk 24 且未开启 core library desugaring，java.time 在 Android 7 上会抛 NoClassDefFoundError
            val today = "今天是 ${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date())}。"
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
                AiTopic.GENERAL -> "【当前话题：独立健康咨询】用户没有指定某次扫描。包装扫描用 list_scans / get_scan；餐食与近几天饮食用 list_meals / get_day_diet（系统里的【今日饮食】只覆盖今天）。"
            }
            val payload = mutableListOf<AiMessage>()
            payload += AiMessage(
                "system",
                AgentPrompt.effective(
                    requestCfg.customPrompt, requestCfg.language, java.util.Locale.getDefault().language, requestCfg.answerStyle,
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
            val mealDigest = runCatching {
                MealDigest.digest(todayMeals, todayWaterMl, dietGroups.value, System.currentTimeMillis())
            }.getOrDefault("")
            val consultDigest = runCatching { com.nutrilens.app.ai.ConsultDigest.list(consultDao.observeAll().first()) }.getOrDefault("")
            // 稳定前缀：能力/记忆/饮食/咨询摘要 + 话题 + 日期；状态栏与成本说明每轮会变，放在 compact(history) 之后
            payload += AiMessage(
                "system",
                listOfNotNull(
                    AdvisorCapabilities.note(requestCfg, hasImage).trim(),
                    "【本地顾问知识库】\n" + com.nutrilens.engine.AdvisorKnowledgeLibrary.catalogDigest() +
                        "\n（目录仅作索引；具体内容必须用 lookup_advisor_knowledge 拉取后再写进回答。）",
                    memoryDigest.takeIf { it.isNotBlank() }?.let { "【用户记忆】\n$it\n（这些是用户此前提供的长期信息，回答时按其约束；不要重复追问。）" },
                    mealDigest.takeIf { it.isNotBlank() }
                        ?.let { "【今日饮食】$it\n（这是用户今天在 App 里记录的餐食与结构摘要，只含食物名与分类，不含热量估算。回答与饮食相关的问题时据此给具体建议，不要逐项复述；与问题无关时不必提。摘要若写明「今天还没过完」，评价今天时只算已经到时间的餐次，未到时间的餐次不算漏餐。）" },
                    run {
                        val school = DietSchoolFit.schoolOrDefault(dietSchoolId.value)
                        // 用本轮刚取到的今日餐食直接算，避免读到 StateFlow 冷启动的占位报告
                        val fit = DietSchoolNote.fit(school.id, todayMeals, todayWaterMl)
                        val gapLine = DietSchoolNote.gapLine(todayMeals, fit)
                        "【饮食流派偏好】当前倾向「${school.title}」（id=${school.id}）。\n" +
                            "本土化：${DietSchoolFit.localizationNote(school.id)}\n" +
                            "相对该模式今日提醒：$gapLine\n" +
                            "给食谱/搭配时优先用用户常吃与国内常见食材；橄榄油可用菜籽油/茶油等替代，不要硬推进口小众货。与问题无关时不必展开流派百科。"
                    },
                    consultDigest.takeIf { it.isNotBlank() }
                        ?.let { "【历史咨询】\n$it\n（用户过去在「健康咨询」里问过的对话列表。回答与过往相关时可用 get_consult 工具拉取某段问答要点；不要编造列表之外的内容。）" },
                    skippedNote(t).takeIf { it.isNotBlank() },
                    ctx,
                    today
                ).joinToString("\n\n")
            )
            payload += com.nutrilens.app.ai.ChatContext.compact(history)
            val statusNote = sessionStatus.getValue(t).note()
            val trailing = listOfNotNull(
                nowNote(),
                statusNote.takeIf { it.isNotBlank() },
                costNote
            ).joinToString("\n\n")
            if (trailing.isNotBlank()) payload += AiMessage("system", trailing)
            AiClient.converse(requestCfg, payload, purposeOf(t), agentTools, onProgress)
                .onSuccess(onSuccess)
                .onFailure(onFailure)
        }
    }

    /**
     * 当前时刻说明（放在 compact(history) 之后，分钟级变化不会破坏前缀缓存）：
     * 让模型知道现在几点、哪些正餐还没到时间，回答「今天吃得怎么样」「现在该吃什么」时有时间概念。
     */
    private fun nowNote(): String {
        val now = System.currentTimeMillis()
        val phase = com.nutrilens.engine.MealClock.phaseOf(now)
        val time = com.nutrilens.engine.MealClock.timeLabel(now)
        val head = "现在是 $time（${phase.label}时段）。"
        if (phase.upcomingMainMeals.isEmpty()) return head
        return head + "${phase.upcomingMainMeals.joinToString("、")}还没到时间，评价今天时不算漏餐，重点说接下来怎么补。"
    }

    /** 识别单帧位图 → 解析 → 分析（AI 看图识别；未配置或不支持看图时提示去设置）。 */
    /** 一次拍照，同时识别营养成分、配料、厂家与执行标准，并生成综合解读。 */
    fun processLabelBitmap(bitmap: Bitmap) = processLabelBitmaps(listOf(bitmap))

    /** 支持多张照片（同一包装的不同角度/面），一次请求合并识别。 */
    fun processLabelBitmaps(bitmaps: List<Bitmap>, fine: Boolean = false) {
        if (bitmaps.isEmpty()) return
        // 连续触发（连点完成、返回后重拍）时只跑一次，避免并发写结果页与历史记录
        if (_ui.value.processing) return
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
                    val imagePath = withContext(Dispatchers.IO) {
                        ImagePaths.join(scanImages.saveAllForHistory(bitmaps))
                    }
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
                _productSourceLabel.value = TrustOrigin.AI_VISION.badgeText
                currentProductRecord = record
                currentProductHistoryId = null
                _productReview.value = null
                _productReviewError.value = null
                currentProductHistoryId = persistProduct(record, nutrition, ingredients, imagePath, TrustOrigin.AI_VISION)
                computeMemoryAlerts(analysis = nutrition, ingredientText = record.ingredientsRaw.ifBlank { null }, foodName = record.product.name.ifBlank { null })
                goTo(Screen.PRODUCT_RESULT) { it.copy(processing = false, error = null, debugText = null) }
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
                    currentProductHistoryId = null
                    _productReview.value = null
                    _productReviewError.value = null
                    currentProductHistoryId = persistProduct(
                        record, nutrition, ingredients, imagePath = null, origin = TrustOrigin.BARCODE
                    )
                    computeMemoryAlerts(analysis = nutrition, ingredientText = record.ingredientsRaw.ifBlank { null }, foodName = record.product.name.ifBlank { null })
                    barcodeLookupInFlight = null
                    goTo(Screen.PRODUCT_RESULT) {
                        it.copy(
                            processing = false,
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

    /** 生成「这款值不值得买」的综合解读；成功后回写到 history.rawText，避免重进再跑。 */
    fun reviewProduct() {
        val record = currentProductRecord ?: return
        val historyIdAtStart = currentProductHistoryId
        productReviewJob?.cancel()
        _productReviewLoading.value = true
        _productReviewError.value = null
        _productReview.value = null
        productReviewJob = viewModelScope.launch {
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
            // 被取消、或识别了新照片后，晚到的结果都不能动当前 UI / loading
            val sameProduct = currentProductRecord === record ||
                (currentProductRecord?.product == record.product &&
                    currentProductRecord?.nutritionText == record.nutritionText &&
                    currentProductRecord?.ingredientsRaw == record.ingredientsRaw)
            if (!isActive || !sameProduct) return@launch
            res.onSuccess { text ->
                val trimmed = text.trim()
                val updated = record.copy(review = trimmed)
                currentProductRecord = updated
                _productReview.value = trimmed
                val id = historyIdAtStart ?: currentProductHistoryId
                if (id != null && trimmed.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        writeOrNotify("解读没存进历史记录") { historyDao.updateRawText(id, updated.encode()) }
                    }
                }
            }.onFailure { _productReviewError.value = it.message ?: "解读失败，可重试" }
            if (isActive) _productReviewLoading.value = false
        }
    }

    /** 写入产品历史并返回行 id；调用方应在解读前回写 id，避免竞态。 */
    private suspend fun persistProduct(
        record: com.nutrilens.app.ai.ProductRecord,
        nutrition: AnalysisResult?,
        ingredients: IngredientAnalysis?,
        imagePath: String?,
        origin: TrustOrigin? = null
    ): Long = withContext(Dispatchers.IO) {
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
                subtitle = subtitle,
                source = TrustOrigin.toStoredSource(origin)
            )
        )
    }

    fun processBitmap(bitmap: Bitmap) {
        if (_ui.value.processing) return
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
                if (BuildConfig.DEBUG) android.util.Log.i("NutriLensLabel", "rawText=\n$text\n---\nparsed nutrients=${analysis.per100}\n---\n$debug")
                goTo(Screen.RESULT) { it.copy(processing = false, error = null, debugText = null) }
                _ai.value = AiChatState()
                resetSessionAgentState(AiTopic.NUTRITION)
                persist(analysis, text, imagePathHolder, productHolder, sourceHolder?.origin)
                computeMemoryAlerts(analysis = analysis)
            }.onFailure { t ->
                _ui.update { it.copy(processing = false, error = t.message ?: "识别失败，请重试") }
            }
        }
    }

    /** 识别单帧位图 → 配料表解析 → 添加剂匹配（AI 看图识别）。 */
    fun processIngredientBitmap(bitmap: Bitmap) {
        if (_ui.value.processing) return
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
                resetSessionAgentState(AiTopic.INGREDIENTS)
                persistIngredients(analysis, text, imagePathHolder, productHolder, sourceHolder?.origin)
                computeMemoryAlerts(ingredientText = text)
                if (BuildConfig.DEBUG) android.util.Log.i("NutriLensIngredient", "rawText=\n$text\n---\nitems=${analysis.items.size} additives=${analysis.additives.map { it.id }}\n---\n$debug")
                goTo(Screen.INGREDIENT_RESULT) { it.copy(processing = false, error = null, debugText = null) }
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
            // 用户粘贴的配料文本由本地规则解析，没有经过模型
            _ingredientSource.value = RecognitionSource(origin = TrustOrigin.MANUAL)
            if (analysis.ok) {
                ingredientRawText = text
                ingredientProductName = null
                _ingredientTitle.value = null
                _ingredientAi.value = AiChatState()
                resetSessionAgentState(AiTopic.INGREDIENTS)
                persistIngredients(analysis, text, null, origin = TrustOrigin.MANUAL)
                computeMemoryAlerts(ingredientText = text)
            }
            if (analysis.ok) {
                goTo(Screen.INGREDIENT_RESULT) { it.copy(processing = false, error = null) }
            } else {
                _ui.update { it.copy(processing = false, error = "未能解析出配料表，请检查文本") }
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
            // 用户粘贴的营养文本由本地规则解析，没有经过模型
            _resultSource.value = RecognitionSource(origin = TrustOrigin.MANUAL)
            currentRawText = text
            currentProductName = null
            _resultTitle.value = null
            if (analysis.ok) {
                goTo(Screen.RESULT) { it.copy(processing = false, error = null) }
            } else {
                _ui.update { it.copy(processing = false, error = "未能解析出营养信息，请检查文本") }
            }
            if (analysis.ok) {
                _ai.value = AiChatState()
                resetSessionAgentState(AiTopic.NUTRITION)
                persist(analysis, text, origin = TrustOrigin.MANUAL)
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
                // 来源随记录保存：旧记录没有来源，留空由界面显示中性标题，不再默认写成看图识别
                _productSourceLabel.value = TrustOrigin.fromStoredSource(item.source)?.badgeText.orEmpty()
                currentProductRecord = record
                currentProductHistoryId = item.id
                _productReviewError.value = null
                val saved = record.review?.trim().orEmpty()
                if (saved.isNotEmpty()) {
                    productReviewJob?.cancel()
                    _productReviewLoading.value = false
                    _productReview.value = saved
                    goTo(Screen.PRODUCT_RESULT) { it.copy(error = null) }
                } else {
                    _productReview.value = null
                    goTo(Screen.PRODUCT_RESULT) { it.copy(error = null) }
                    reviewProduct()
                }
            }
            return
        }
        if (item.isIngredients) {
            viewModelScope.launch {
                val analysis = withContext(Dispatchers.Default) { IngredientParser.parse(item.rawText) }
                _ingredientResult.value = analysis
                _ingredientImage.value = item.imagePath
                _ingredientSource.value = RecognitionSource(
                    origin = TrustOrigin.fromStoredSource(item.source) ?: TrustOrigin.HISTORY
                )
                ingredientRawText = item.rawText
                ingredientProductName = item.title.takeIf { !it.startsWith("配料表") }
                _ingredientTitle.value = ingredientProductName
                _ingredientAi.value = AiChatState()
                resetSessionAgentState(AiTopic.INGREDIENTS)
                computeMemoryAlerts(ingredientText = item.rawText)
                goTo(Screen.INGREDIENT_RESULT) { it.copy(error = null) }
            }
            return
        }
        viewModelScope.launch {
            val analysis = withContext(Dispatchers.Default) { analyzeText(item.rawText) }
            _result.value = analysis
            _resultImage.value = item.imagePath
            _resultSource.value = RecognitionSource(
                origin = TrustOrigin.fromStoredSource(item.source) ?: TrustOrigin.HISTORY
            )
            currentRawText = item.rawText
            currentProductName = null
            _resultTitle.value = item.title.takeIf { it.isNotBlank() }
            _ai.value = AiChatState()
            resetSessionAgentState(AiTopic.NUTRITION)
            computeMemoryAlerts(analysis = analysis)
            goTo(Screen.RESULT) { it.copy(error = null) }
        }
    }

    fun deleteHistory(item: HistoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            // 记录没删掉就保留图片，免得留下一条打不开图的记录
            val deleted = writeOrNotify("这条记录没删掉，请再试一次") { historyDao.deleteById(item.id) }
            if (deleted) scanImages.delete(item.imagePath)
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            val cleared = writeOrNotify("记录没清空，请再试一次") { historyDao.clearAll() }
            if (cleared) scanImages.clearHistoryImages()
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
        productName: String? = null,
        origin: TrustOrigin? = null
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
                    imagePath = imagePath,
                    source = TrustOrigin.toStoredSource(origin)
                )
            )
        }
    }

    private fun persistIngredients(
        a: IngredientAnalysis,
        rawText: String,
        imagePath: String?,
        productName: String? = null,
        origin: TrustOrigin? = null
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
                    subtitle = "配料 ${a.items.size} 项 · 添加剂 ${a.additives.size} 种",
                    source = TrustOrigin.toStoredSource(origin)
                )
            )
        }
    }

}

/** 跳过的提问最多再提醒几次，之后忽略。 */
private const val MAX_ASK_NUDGES = 3
private const val MAX_IMPORTANT_NUDGES = 5

private const val AI_REQUIRED_HINT = "识别需要 AI 看图，现在暂时不可用，请联系帮你安装的人。"
private const val MEMORY_SAVE_FAILED = "这条记忆没存上，请稍后再说一次"
private const val TIDY_MIN_INTERVAL_MS = 6 * 60 * 60 * 1000L
private const val WEEK_REPORT_INTERVAL_MS = 7L * 24 * 60 * 60 * 1000L

/** 新记忆的确认倒计时（秒），无操作自动记住。 */
private const val CONFIRM_SECONDS = 5

/** 模型发起写操作时等待用户确认的上限；超时按拒绝处理，避免请求一直挂着。 */
private const val TOOL_CONFIRM_TIMEOUT_MS = 60_000L

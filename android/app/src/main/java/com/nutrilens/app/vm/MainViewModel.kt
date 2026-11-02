package com.nutrilens.app.vm

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nutrilens.app.NutriLensApp
import com.nutrilens.app.ai.AiChatState
import com.nutrilens.app.ai.AiClient
import com.nutrilens.app.ai.AiMessage
import com.nutrilens.app.ai.HealthAdvisorPrompt
import com.nutrilens.app.ai.IngredientAdvisorPrompt
import com.nutrilens.app.data.AiSettings
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.ocr.BitmapMapper
import com.nutrilens.app.ocr.OnnxOcrEngine
import com.nutrilens.app.ocr.OcrEngineProvider
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.Analyzer
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.IngredientParser
import com.nutrilens.engine.LabelParser
import com.nutrilens.engine.OcrEngine
import com.nutrilens.engine.OcrMode
import kotlinx.coroutines.Dispatchers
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

enum class Screen { SCAN, RESULT, HISTORY, MANUAL, ABOUT, SETTINGS, AI, INGREDIENT_RESULT, ADDITIVES }

enum class ScanMode { NUTRITION, INGREDIENTS }

enum class AiTopic { NUTRITION, INGREDIENTS }

data class UiState(
    val screen: Screen = Screen.SCAN,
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
    private val settings = application.settings
    private val scanImages = application.scanImages

    private var engine: OcrEngine = OnnxOcrEngine(app)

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

    /** 当前配料表结果对应的原图路径。 */
    private val _ingredientImage = MutableStateFlow<String?>(null)
    val ingredientImage: StateFlow<String?> = _ingredientImage.asStateFlow()

    /** 当前分析对应的标签原文（供 AI 上下文使用）。 */
    private var currentRawText: String = ""

    /** 营养解读与配料表解读各自一份对话，互不覆盖。 */
    private val _ai = MutableStateFlow(AiChatState())
    private val _ingredientAi = MutableStateFlow(AiChatState())
    private val _aiTopic = MutableStateFlow(AiTopic.NUTRITION)
    val aiTopic: StateFlow<AiTopic> = _aiTopic.asStateFlow()
    val ai: StateFlow<AiChatState> = combine(_aiTopic, _ai, _ingredientAi) { t, n, i ->
        if (t == AiTopic.INGREDIENTS) i else n
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AiChatState())

    /** 配料表原文（与营养标签原文分开，避免两种 AI 上下文串台）。 */
    private var ingredientRawText: String = ""

    private fun chatFlow(t: AiTopic): MutableStateFlow<AiChatState> =
        if (t == AiTopic.INGREDIENTS) _ingredientAi else _ai

    val aiSettings: StateFlow<AiSettings> =
        settings.aiSettingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, AiSettings())

    val history: StateFlow<List<HistoryEntity>> =
        historyDao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            val pref = runCatching { settings.ocrEngineFlow.first() }.getOrDefault("onnx")
            if (pref != "onnx") {
                runCatching { engine.close() }
                engine = OcrEngineProvider.create(getApplication(), pref)
            }
        }
        // 后台预加载 OCR 模型，首次拍照不再额外等待模型加载
        viewModelScope.launch(Dispatchers.Default) { (engine as? OnnxOcrEngine)?.warmUp() }
    }

    fun setOcrEngine(pref: String) {
        viewModelScope.launch {
            settings.setOcrEngine(pref)
            runCatching { engine.close() }
            engine = OcrEngineProvider.create(getApplication(), pref)
        }
    }

    fun navigate(screen: Screen) {
        _ui.update { it.copy(screen = screen, error = null) }
    }

    /** 系统返回键：子页面回到上一级；返回 false 表示已在扫描首页，交给系统退出。 */
    fun back(): Boolean {
        val target = when (_ui.value.screen) {
            Screen.SCAN -> return false
            Screen.AI -> if (_aiTopic.value == AiTopic.INGREDIENTS) Screen.INGREDIENT_RESULT else Screen.RESULT
            else -> Screen.SCAN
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

    /** AI 页返回到对应的结果页。 */
    fun closeAi() {
        navigate(if (_aiTopic.value == AiTopic.INGREDIENTS) Screen.INGREDIENT_RESULT else Screen.RESULT)
    }

    fun generateAiInterpretation() {
        val t = _aiTopic.value
        val chat = chatFlow(t)
        val first = if (t == AiTopic.INGREDIENTS) {
            val a = _ingredientResult.value
            if (a == null || !a.ok) {
                chat.update { it.copy(error = "没有可解读的配料表，请先扫描配料表。") }
                return
            }
            AiMessage("user", IngredientAdvisorPrompt.interpretationRequest())
        } else {
            val result = _result.value
            if (result == null || !result.ok) {
                chat.update { it.copy(error = "没有可解读的分析结果，请先扫描营养成分表。") }
                return
            }
            AiMessage("user", HealthAdvisorPrompt.interpretationRequest())
        }
        chat.update { it.copy(messages = listOf(first), loading = true, error = null) }
        launchAi(t, chat.value.messages)
    }

    fun askAi(question: String) {
        val q = question.trim()
        if (q.isBlank()) return
        val t = _aiTopic.value
        val chat = chatFlow(t)
        val messages = chat.value.messages + AiMessage("user", q)
        chat.update { it.copy(messages = messages, loading = true, error = null) }
        launchAi(t, messages)
    }

    fun retryAi() {
        val t = _aiTopic.value
        val chat = chatFlow(t)
        val state = chat.value
        if (state.messages.isEmpty()) {
            generateAiInterpretation()
            return
        }
        chat.update { it.copy(loading = true, error = null) }
        launchAi(t, state.messages)
    }

    fun clearAiChat() {
        chatFlow(_aiTopic.value).value = AiChatState()
    }

    private fun launchAi(t: AiTopic, messages: List<AiMessage>) {
        val chat = chatFlow(t)
        val payload = mutableListOf<AiMessage>()
        if (t == AiTopic.INGREDIENTS) {
            payload.add(AiMessage("system", IngredientAdvisorPrompt.SYSTEM_PROMPT))
            _ingredientResult.value?.takeIf { it.ok }?.let {
                payload.add(AiMessage("system", IngredientAdvisorPrompt.contextMessage(it, ingredientRawText)))
            }
        } else {
            payload.add(AiMessage("system", HealthAdvisorPrompt.SYSTEM_PROMPT))
            _result.value?.takeIf { it.ok }?.let {
                payload.add(AiMessage("system", HealthAdvisorPrompt.contextMessage(it, currentRawText)))
            }
        }
        payload.addAll(messages)
        viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrDefault(AiSettings())
            if (!cfg.isConfigured) {
                chat.update { it.copy(loading = false, error = "尚未配置 AI Provider，请到「设置」中配置后再试。") }
                return@launch
            }
            val res = withContext(Dispatchers.IO) { AiClient.chat(cfg, payload) }
            res.onSuccess { reply ->
                chat.update { s -> s.copy(loading = false, error = null, messages = s.messages + AiMessage("assistant", reply)) }
            }.onFailure { e ->
                chat.update { s ->
                    s.copy(loading = false, error = e.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置")
                }
            }
        }
    }

    /**
     * 根据 OCR 质量信号给出重拍建议（识别失败时展示）。
     * 阈值来自桌面标定：检测输入里字高低于约 12–14px 时 DB 检测开始漏字；
     * 送检图长边 ≤3200、检测最高按 2400 跑，换算到原图约 20px。
     */
    private fun captureHint(res: com.nutrilens.engine.OcrResult, longSide: Int): String? {
        // 换算成高分辨率检测（长边 2400）输入里的字高
        val detPx = res.medianTextPx * minOf(1f, 2400f / longSide.coerceAtLeast(1))
        return when {
        res.fullText.isBlank() -> "没有读到文字：请让表格充满取景框，点按屏幕对焦后再拍"
        res.medianTextPx > 0 && detPx < SMALL_TEXT_PX -> "文字太小：请靠近一些，或点「2x」放大后再拍"
        res.meanConfidence in 0.01f..LOW_CONF -> "画面可能模糊或反光：点按文字处对焦、保持手稳，必要时打开补光灯或换个角度避开反光"
        else -> null
        }
    }

    /** 识别单帧位图 → 解析 → 分析。 */
    fun processBitmap(bitmap: Bitmap) {
        _ui.update { it.copy(processing = true, statusText = "正在识别标签…", error = null) }
        viewModelScope.launch {
            var imagePathHolder: String? = null
            var hintHolder: String? = null
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val res = engine.recognize(BitmapMapper.toInput(bitmap, OcrMode.NUTRITION))
                    hintHolder = captureHint(res, maxOf(bitmap.width, bitmap.height))
                    val text = res.fullText
                    val analysis = analyzeText(text)
                    // 识别成功才保存原图，和历史记录一一对应
                    imagePathHolder = if (analysis.ok) withContext(Dispatchers.IO) { scanImages.saveForHistory(bitmap) } else null
                    Triple(text, analysis, res.debug)
                }
            }
            outcome.onSuccess { (text, analysis, ocrDebug) ->
                // 失败时不覆盖上一次成功的结果（否则结果页会变成空白）
                if (analysis.ok) {
                    _result.value = analysis
                    _resultImage.value = imagePathHolder
                    currentRawText = text
                }
                android.util.Log.i("NutriLensOCR", "rawText=\n$text\n---\nparsed nutrients=${analysis.per100}\n---\n$ocrDebug")
                _ui.update {
                    it.copy(
                        processing = false,
                        screen = if (analysis.ok) Screen.RESULT else it.screen,
                        error = if (analysis.ok) null else "未能识别出营养信息。" + (hintHolder ?: "请重拍或换一张更清晰的照片"),
                        debugText = if (analysis.ok) null else if (text.isBlank()) "未识别到任何文字。\n诊断：$ocrDebug" else text
                    )
                }
                if (analysis.ok) {
                    _ai.value = AiChatState()
                    persist(analysis, text, imagePathHolder)
                }
            }.onFailure { t ->
                _ui.update {
                    it.copy(processing = false, error = t.message ?: "识别失败，请重试")
                }
            }
        }
    }

    /** 识别单帧位图 → 配料表解析 → 添加剂匹配。 */
    fun processIngredientBitmap(bitmap: Bitmap) {
        _ui.update { it.copy(processing = true, statusText = "正在识别配料表…", error = null) }
        viewModelScope.launch {
            var imagePathHolder: String? = null
            var hintHolder: String? = null
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val res = engine.recognize(BitmapMapper.toInput(bitmap, OcrMode.INGREDIENTS))
                    hintHolder = captureHint(res, maxOf(bitmap.width, bitmap.height))
                    val text = res.fullText
                    val analysis = IngredientParser.parse(text)
                    imagePathHolder = if (analysis.ok) withContext(Dispatchers.IO) { scanImages.saveForHistory(bitmap) } else null
                    Triple(text, analysis, res.debug)
                }
            }
            outcome.onSuccess { (text, analysis, ocrDebug) ->
                if (analysis.ok) {
                    _ingredientResult.value = analysis
                    _ingredientImage.value = imagePathHolder
                    ingredientRawText = text
                    _ingredientAi.value = AiChatState()
                    persistIngredients(analysis, text, imagePathHolder)
                }
                android.util.Log.i("NutriLensIngredient", "rawText=\n$text\n---\nitems=${analysis.items.size} additives=${analysis.additives.map { it.id }}\n---\n$ocrDebug")
                _ui.update {
                    it.copy(
                        processing = false,
                        screen = if (analysis.ok) Screen.INGREDIENT_RESULT else it.screen,
                        error = if (analysis.ok) null else "未能识别出配料表。" + (hintHolder ?: "请重拍或换一张更清晰的照片"),
                        debugText = if (analysis.ok) null else if (text.isBlank()) "未识别到任何文字。\n诊断：$ocrDebug" else text
                    )
                }
            }.onFailure { t ->
                _ui.update {
                    it.copy(processing = false, error = t.message ?: "识别失败，请重试")
                }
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
            if (analysis.ok) {
                ingredientRawText = text
                _ingredientAi.value = AiChatState()
                persistIngredients(analysis, text, null)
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
            currentRawText = text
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
            }
        }
    }

    fun openHistory(item: HistoryEntity) {
        if (item.isIngredients) {
            viewModelScope.launch {
                val analysis = withContext(Dispatchers.Default) { IngredientParser.parse(item.rawText) }
                _ingredientResult.value = analysis
                _ingredientImage.value = item.imagePath
                ingredientRawText = item.rawText
                _ingredientAi.value = AiChatState()
                _ui.update { it.copy(screen = Screen.INGREDIENT_RESULT, error = null) }
            }
            return
        }
        viewModelScope.launch {
            val analysis = withContext(Dispatchers.Default) { analyzeText(item.rawText) }
            _result.value = analysis
            _resultImage.value = item.imagePath
            currentRawText = item.rawText
            _ai.value = AiChatState()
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

    private fun analyzeText(text: String): AnalysisResult =
        Analyzer.analyze(LabelParser.parse(text))

    private fun persist(analysis: AnalysisResult, rawText: String, imagePath: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val firstLine = rawText.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(24)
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

    private fun persistIngredients(a: IngredientAnalysis, rawText: String, imagePath: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            val ins = a.insights
            val title = ins.mainIngredients.take(3).map { it.replace(Regex("[（(].*?[）)]"), "") }.joinToString("、").ifBlank { a.items.firstOrNull()?.text ?: "配料表" }.take(24)
            historyDao.insert(
                HistoryEntity(
                    createdAt = System.currentTimeMillis(),
                    title = "配料表 · $title",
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

    override fun onCleared() {
        super.onCleared()
        runCatching { engine.close() }
    }
}

/** 高分辨率检测输入中的字高下限（px），低于它漏检明显增多。 */
private const val SMALL_TEXT_PX = 16f
/** 识别平均置信度下限，低于它多半是失焦/反光。 */
private const val LOW_CONF = 0.80f

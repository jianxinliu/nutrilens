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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { SCAN, RESULT, HISTORY, MANUAL, ABOUT, SETTINGS, AI, INGREDIENT_RESULT, ADDITIVES }

enum class ScanMode { NUTRITION, INGREDIENTS }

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

    private val _ai = MutableStateFlow(AiChatState())
    val ai: StateFlow<AiChatState> = _ai.asStateFlow()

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

    fun openAiAdvisor() {
        _ui.update { it.copy(screen = Screen.AI, error = null) }
        if (_ai.value.messages.isEmpty() && !_ai.value.loading) {
            generateAiInterpretation()
        }
    }

    fun generateAiInterpretation() {
        val result = _result.value
        if (result == null || !result.ok) {
            _ai.update { it.copy(error = "没有可解读的分析结果，请先扫描或手动输入营养成分表。") }
            return
        }
        val first = AiMessage("user", HealthAdvisorPrompt.interpretationRequest())
        _ai.update { it.copy(messages = listOf(first), loading = true, error = null) }
        launchAi(_ai.value.messages)
    }

    fun askAi(question: String) {
        val q = question.trim()
        if (q.isBlank()) return
        val messages = _ai.value.messages + AiMessage("user", q)
        _ai.update { it.copy(messages = messages, loading = true, error = null) }
        launchAi(messages)
    }

    fun retryAi() {
        val state = _ai.value
        if (state.messages.isEmpty()) {
            generateAiInterpretation()
            return
        }
        _ai.update { it.copy(loading = true, error = null) }
        launchAi(state.messages)
    }

    fun clearAiChat() {
        _ai.value = AiChatState()
    }

    private fun launchAi(messages: List<AiMessage>) {
        val result = _result.value
        viewModelScope.launch {
            val cfg = runCatching { settings.aiSettingsFlow.first() }.getOrDefault(AiSettings())
            if (!cfg.isConfigured) {
                _ai.update { it.copy(loading = false, error = "尚未配置 AI Provider，请到「设置」中配置后再试。") }
                return@launch
            }
            val payload = mutableListOf(AiMessage("system", HealthAdvisorPrompt.SYSTEM_PROMPT))
            if (result != null && result.ok) {
                payload.add(AiMessage("system", HealthAdvisorPrompt.contextMessage(result, currentRawText)))
            }
            payload.addAll(messages)
            val res = withContext(Dispatchers.IO) { AiClient.chat(cfg, payload) }
            res.onSuccess { reply ->
                _ai.update { s ->
                    s.copy(loading = false, error = null, messages = s.messages + AiMessage("assistant", reply))
                }
            }.onFailure { t ->
                _ai.update { s ->
                    s.copy(loading = false, error = t.message?.takeIf { it.isNotBlank() } ?: "AI 请求失败，请检查网络与 Provider 配置")
                }
            }
        }
    }

    /** 识别单帧位图 → 解析 → 分析。 */
    fun processBitmap(bitmap: Bitmap) {
        _ui.update { it.copy(processing = true, statusText = "正在识别标签…", error = null) }
        viewModelScope.launch {
            var imagePathHolder: String? = null
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val res = engine.recognize(BitmapMapper.toInput(bitmap, OcrMode.NUTRITION))
                    val text = res.fullText
                    val analysis = analyzeText(text)
                    // 识别成功才保存原图，和历史记录一一对应
                    imagePathHolder = if (analysis.ok) withContext(Dispatchers.IO) { scanImages.saveForHistory(bitmap) } else null
                    Triple(text, analysis, res.debug)
                }
            }
            outcome.onSuccess { (text, analysis, ocrDebug) ->
                _result.value = analysis
                _resultImage.value = imagePathHolder
                currentRawText = text
                android.util.Log.i("NutriLensOCR", "rawText=\n$text\n---\nparsed nutrients=${analysis.per100}\n---\n$ocrDebug")
                _ui.update {
                    it.copy(
                        processing = false,
                        screen = if (analysis.ok) Screen.RESULT else it.screen,
                        error = if (analysis.ok) null else "未能识别出营养信息，请重拍或手动输入",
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
            val outcome = withContext(Dispatchers.Default) {
                runCatching {
                    val res = engine.recognize(BitmapMapper.toInput(bitmap, OcrMode.INGREDIENTS))
                    val text = res.fullText
                    val analysis = IngredientParser.parse(text)
                    imagePathHolder = if (analysis.ok) withContext(Dispatchers.IO) { scanImages.saveLatestIngredient(bitmap) } else null
                    Triple(text, analysis, res.debug)
                }
            }
            outcome.onSuccess { (text, analysis, ocrDebug) ->
                _ingredientResult.value = analysis
                _ingredientImage.value = imagePathHolder
                currentRawText = text
                android.util.Log.i("NutriLensIngredient", "rawText=\n$text\n---\nitems=${analysis.items.size} additives=${analysis.additives.map { it.id }}\n---\n$ocrDebug")
                _ui.update {
                    it.copy(
                        processing = false,
                        screen = if (analysis.ok) Screen.INGREDIENT_RESULT else it.screen,
                        error = if (analysis.ok) null else "未能识别出配料表，请重拍或手动输入",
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
            currentRawText = text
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

    override fun onCleared() {
        super.onCleared()
        runCatching { engine.close() }
    }
}

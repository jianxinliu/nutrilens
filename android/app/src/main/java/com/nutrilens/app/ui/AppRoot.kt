package com.nutrilens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.ui.screens.AboutScreen
import com.nutrilens.app.ui.screens.AdditiveLibraryScreen
import com.nutrilens.app.ui.screens.AiAdvisorScreen
import com.nutrilens.app.ui.screens.IngredientResultScreen
import com.nutrilens.app.ui.screens.HistoryScreen
import com.nutrilens.app.ui.screens.ManualEntryScreen
import com.nutrilens.app.ui.screens.MemoryScreen
import com.nutrilens.app.ui.screens.ResultScreen
import com.nutrilens.app.ui.screens.ScanScreen
import com.nutrilens.app.ui.screens.SettingsScreen
import com.nutrilens.app.ui.screens.UsageScreen
import com.nutrilens.app.ui.screens.formatYuan
import com.nutrilens.app.ui.theme.Surf
import com.nutrilens.app.vm.MainViewModel
import androidx.activity.compose.BackHandler
import com.nutrilens.app.vm.ScanMode
import com.nutrilens.app.vm.AiTopic
import com.nutrilens.app.vm.Screen

private data class TabItem(val screen: Screen, val label: String, val icon: ImageVector)

/** 健康咨询的开场卡片（可多选）。 */
private val CONSULT_STARTERS = listOf(
    "我最近扫的食品哪个最健康？",
    "一天吃多少糖算超标？",
    "减脂期零食怎么选？",
    "代糖饮料真的无害吗？",
    "怎么看营养成分表？",
    "高血压要注意哪些食品？"
)

@Composable
fun AppRoot(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val showProfileIntro by vm.showProfileIntro.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    val ingredientResult by vm.ingredientResult.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val resultImage by vm.resultImage.collectAsStateWithLifecycle()
    val ingredientImage by vm.ingredientImage.collectAsStateWithLifecycle()
    val resultTitle by vm.resultTitle.collectAsStateWithLifecycle()
    val ingredientTitle by vm.ingredientTitle.collectAsStateWithLifecycle()
    val resultSource by vm.resultSource.collectAsStateWithLifecycle()
    val ingredientSource by vm.ingredientSource.collectAsStateWithLifecycle()
    val ai by vm.ai.collectAsStateWithLifecycle()
    val aiTopic by vm.aiTopic.collectAsStateWithLifecycle()
    val aiCfg by vm.aiSettings.collectAsStateWithLifecycle()
    val aiUsage by vm.aiUsage.collectAsStateWithLifecycle()
    val modelList by vm.modelList.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val memoryTidySummary by vm.memoryTidySummary.collectAsStateWithLifecycle()

    // 回到前台时整理一次记忆（内部按 6 小时节流），等同于「每天闲时整理」。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.maybeTidyMemories()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val memoryEnabled by vm.memoryEnabled.collectAsStateWithLifecycle()
    val memoryConsentAsked by vm.memoryConsentAsked.collectAsStateWithLifecycle()
    val memoryAlerts by vm.memoryAlerts.collectAsStateWithLifecycle()
    val pendingMemories by vm.pendingMemories.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.error) {
        ui.error?.let {
            snackbar.showSnackbar(it)
            vm.dismissError()
        }
    }

    // 系统返回键 / 返回手势：不在扫描首页时回到上一级，而不是直接退出应用
    BackHandler(enabled = ui.screen != Screen.SCAN) { vm.back() }

    val showBar = ui.screen == Screen.SCAN || ui.screen == Screen.HISTORY ||
        ui.screen == Screen.ABOUT || ui.screen == Screen.SETTINGS ||
        ui.screen == Screen.ADDITIVES || ui.screen == Screen.CONSULT

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBar) {
                val tabs = listOf(
                    TabItem(Screen.SCAN, "扫描", Icons.Filled.Search),
                    TabItem(Screen.CONSULT, "咨询", Icons.Filled.Forum),
                    TabItem(Screen.ADDITIVES, "添加剂", Icons.Filled.MenuBook),
                    TabItem(Screen.HISTORY, "记录", Icons.Filled.List),
                    TabItem(Screen.SETTINGS, "设置", Icons.Filled.Settings)
                )
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = ui.screen == tab.screen,
                            onClick = { vm.navigate(tab.screen) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner)) {
            when (ui.screen) {
                Screen.SCAN -> ScanScreen(vm = vm)
                Screen.RESULT -> ResultScreen(
                    result = result,
                    imagePath = resultImage,
                    productTitle = resultTitle,
                    source = resultSource,
                    memoryAlerts = memoryAlerts,
                    onBack = { vm.navigate(Screen.SCAN) },
                    aiConfigured = aiCfg.isConfigured,
                    onOpenAi = vm::openAiAdvisor,
                    onOpenSettings = { vm.navigate(Screen.SETTINGS) }
                )
                Screen.HISTORY -> HistoryScreen(
                    items = history,
                    onOpen = vm::openHistory,
                    onDelete = vm::deleteHistory,
                    onClear = vm::clearHistory,
                    onAskSession = if (aiCfg.isConfigured) vm::askAboutSession else null
                )
                Screen.MANUAL -> ManualEntryScreen(
                    onSubmit = if (ui.scanMode == ScanMode.INGREDIENTS) vm::processIngredientText else vm::processText,
                    onBack = { vm.navigate(Screen.SCAN) },
                    scanMode = ui.scanMode
                )
                Screen.INGREDIENT_RESULT -> IngredientResultScreen(
                    analysis = ingredientResult,
                    imagePath = ingredientImage,
                    productTitle = ingredientTitle,
                    source = ingredientSource,
                    memoryAlerts = memoryAlerts,
                    onBack = { vm.navigate(Screen.SCAN) },
                    onOpenLibrary = vm::openAdditiveLibrary,
                    aiConfigured = aiCfg.isConfigured,
                    onOpenAi = vm::openIngredientAi,
                    onOpenSettings = { vm.navigate(Screen.SETTINGS) }
                )
                Screen.ADDITIVES -> AdditiveLibraryScreen(
                    onBack = { vm.navigate(Screen.SCAN) }
                )
                Screen.ABOUT -> AboutScreen()
                Screen.SETTINGS -> SettingsScreen(
                    ai = aiCfg,
                    testingAi = ui.aiTesting,
                    testMessage = ui.aiTestMessage,
                    onSave = vm::saveAiSettings,
                    onTest = vm::testAiSettings,
                    onDismissTest = vm::dismissAiTest,
                    onOpenUsage = { vm.navigate(Screen.USAGE) },
                    usageSummary = usageSummary(aiUsage),
                    onOpenAbout = { vm.navigate(Screen.ABOUT) },
                    onSavePrompt = vm::saveCustomPrompt,
                    models = modelList.models,
                    modelsLoading = modelList.loading,
                    modelsError = modelList.error,
                    onLoadModels = vm::loadModels,
                    onResetModels = vm::resetModels,
                    memoryCount = memories.size,
                    memoryEnabled = memoryEnabled,
                    memoryConsentAsked = memoryConsentAsked,
                    onOpenMemory = { vm.navigate(Screen.MEMORY) },
                    onSetMemoryEnabled = vm::setMemoryEnabled,
                    onMarkConsentAsked = vm::markMemoryConsentAsked
                )
                Screen.MEMORY -> MemoryScreen(
                    memories = memories,
                    tidySummary = memoryTidySummary,
                    onTidy = vm::tidyMemoriesNow,
                    onBack = { vm.navigate(Screen.SETTINGS) },
                    onUpdate = vm::updateMemory,
                    onDelete = vm::deleteMemory,
                    onClearAll = vm::clearMemories
                )
                Screen.USAGE -> UsageScreen(
                    records = aiUsage,
                    onBack = { vm.navigate(Screen.SETTINGS) },
                    onClear = vm::clearAiUsage
                )
                Screen.AI -> AiAdvisorScreen(
                    ai = ai,
                    configured = aiCfg.isConfigured,
                    providerLabel = aiCfg.providerLabel,
                    title = if (aiTopic == AiTopic.INGREDIENTS) "AI 配料表解读" else "AI 营养解读",
                    capabilities = aiCfg.capabilityLabel,
                    onBack = vm::closeAi,
                    onSend = vm::askAi,
                    onRetry = vm::retryAi,
                    onStop = vm::stopAi,
                    onOpenSettings = { vm.navigate(Screen.SETTINGS) },
                    onClear = vm::clearAiChat,
                    onSendMany = vm::askMany,
                    pendingMemories = pendingMemories,
                    onConfirmMemory = vm::confirmPendingMemory,
                    onUndoMemory = vm::undoPendingMemory,
                    onSubmitAsk = vm::submitAskAnswers,
                    onSkipAsk = vm::skipAsk
                )
                Screen.CONSULT -> AiAdvisorScreen(
                    ai = ai,
                    configured = aiCfg.isConfigured,
                    providerLabel = aiCfg.providerLabel,
                    title = "健康咨询",
                    capabilities = aiCfg.capabilityLabel,
                    onBack = vm::closeAi,
                    onSend = vm::askAi,
                    onRetry = vm::retryAi,
                    onStop = vm::stopAi,
                    onOpenSettings = { vm.navigate(Screen.SETTINGS) },
                    onClear = vm::clearAiChat,
                    onSendMany = vm::askMany,
                    showBack = false,
                    starters = CONSULT_STARTERS,
                    placeholder = "问问饮食与营养的问题…",
                    pendingMemories = pendingMemories,
                    onConfirmMemory = vm::confirmPendingMemory,
                    onUndoMemory = vm::undoPendingMemory,
                    onSubmitAsk = vm::submitAskAnswers,
                    onSkipAsk = vm::skipAsk,
                    showProfileIntro = showProfileIntro,
                    onSaveProfileIntro = vm::saveProfileIntro,
                    onDismissProfileIntro = vm::dismissProfileIntro
                )
            }
        }
    }

    if (ui.processing) {
        ProcessingOverlay(ui.statusText)
    }

    val debug = ui.debugText
    if (debug != null) {
        AlertDialog(
            onDismissRequest = vm::dismissDebug,
            title = { Text("未能解析，识别到的文字如下") },
            text = {
                SelectionContainer {
                    Text(
                        text = debug.ifBlank { "（没有识别到任何文字）" },
                        fontSize = 12.sp,
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = { TextButton(onClick = vm::dismissDebug) { Text("关闭") } }
        )
    }
}

/** 设置页入口的一行摘要：本月费用与调用次数。 */
private fun usageSummary(records: List<com.nutrilens.app.data.AiUsageEntity>): String {
    if (records.isEmpty()) return ""
    val c = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0)
        set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val month = records.filter { it.createdAt >= c.timeInMillis }
    return "本月 ${month.size} 次 · 约 ${formatYuan(month.sumOf { it.costYuan ?: 0.0 })} · 累计 ${formatYuan(records.sumOf { it.costYuan ?: 0.0 })}"
}

@Composable
private fun ProcessingOverlay(status: String) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0x66000000)),
        contentAlignment = Alignment.Center
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = Surf) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(14.dp))
                Text(status.ifBlank { "处理中…" })
            }
        }
    }
}

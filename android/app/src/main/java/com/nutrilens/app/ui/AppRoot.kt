package com.nutrilens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.ui.screens.AboutScreen
import com.nutrilens.app.ui.screens.AdditiveLibraryScreen
import com.nutrilens.app.ui.screens.MealWeekScreen
import com.nutrilens.app.ui.screens.FoodStandardScreen
import com.nutrilens.app.ui.screens.AiAdvisorScreen
import com.nutrilens.app.ui.screens.AiSettingsScreen
import com.nutrilens.app.ui.screens.AppearanceScreen
import com.nutrilens.app.ui.screens.HistoryScreen
import com.nutrilens.app.ui.screens.BodyMetricScreen
import com.nutrilens.app.ui.screens.GlycemicIndexScreen
import com.nutrilens.app.ui.screens.HomeScreen
import com.nutrilens.app.ui.screens.IngredientResultScreen
import com.nutrilens.app.ui.screens.ManualEntryScreen
import com.nutrilens.app.ui.screens.MealConfirmScreen
import com.nutrilens.app.ui.screens.ProductResultScreen
import com.nutrilens.app.ui.screens.DietSchoolScreen
import com.nutrilens.app.ui.screens.MealDayScreen
import com.nutrilens.app.ui.screens.MealScanScreen
import com.nutrilens.app.ui.screens.MemoryScreen
import com.nutrilens.app.ui.screens.memoryVersionGroups
import com.nutrilens.app.ui.screens.ProfileScreen
import com.nutrilens.app.ui.screens.ResultScreen
import com.nutrilens.app.ui.screens.ScanScreen
import com.nutrilens.app.ui.screens.UsageScreen
import com.nutrilens.app.ui.screens.formatYuan
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MainViewModel
import androidx.activity.compose.BackHandler
import com.nutrilens.app.vm.ScanMode
import com.nutrilens.app.vm.AiTopic
import com.nutrilens.app.vm.Screen

private data class TabItem(val screen: Screen, val label: String, val icon: ImageVector)

/** 健康咨询的开场卡片（可多选）。 */


@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AppRoot(vm: MainViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val showProfileIntro by vm.showProfileIntro.collectAsStateWithLifecycle()
    val lastBackupAt by vm.lastBackupAt.collectAsStateWithLifecycle()
    val consultImage by vm.consultImage.collectAsStateWithLifecycle()
    val result by vm.result.collectAsStateWithLifecycle()
    val ingredientResult by vm.ingredientResult.collectAsStateWithLifecycle()
    val standardCode by vm.standardCode.collectAsStateWithLifecycle()
    val additiveQuery by vm.additiveQuery.collectAsStateWithLifecycle()
    val standardLookupLoading by vm.standardLookupLoading.collectAsStateWithLifecycle()
    val standardLookupHint by vm.standardLookupHint.collectAsStateWithLifecycle()
    val standardExtrasVersion by vm.standardExtrasVersion.collectAsStateWithLifecycle()
    val glycemicExtrasVersion by vm.glycemicExtrasVersion.collectAsStateWithLifecycle()
    val glycemicLookupLoading by vm.glycemicLookupLoading.collectAsStateWithLifecycle()
    val glycemicLookupHint by vm.glycemicLookupHint.collectAsStateWithLifecycle()
    val productInfo by vm.productInfo.collectAsStateWithLifecycle()
    val productNutrition by vm.productNutrition.collectAsStateWithLifecycle()
    val productIngredients by vm.productIngredients.collectAsStateWithLifecycle()
    val productImage by vm.productImage.collectAsStateWithLifecycle()
    val productReview by vm.productReview.collectAsStateWithLifecycle()
    val productReviewLoading by vm.productReviewLoading.collectAsStateWithLifecycle()
    val productReviewError by vm.productReviewError.collectAsStateWithLifecycle()
    val productSourceLabel by vm.productSourceLabel.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val historyForDisplay by vm.historyForDisplay.collectAsStateWithLifecycle()
    val consultStarters by vm.consultStarters.collectAsStateWithLifecycle()
    val mealsToday by vm.mealsToday.collectAsStateWithLifecycle()
    val appMessage by vm.appMessage.collectAsStateWithLifecycle()
    val waterToday by vm.waterToday.collectAsStateWithLifecycle()
    val mealRecognizing by vm.mealRecognizing.collectAsStateWithLifecycle()
    val mealTextError by vm.mealTextError.collectAsStateWithLifecycle()
    val waterCupMl by vm.waterCupMl.collectAsStateWithLifecycle()
    val avoidMemos by vm.avoidMemos.collectAsStateWithLifecycle()
    val dietGroups by vm.dietGroups.collectAsStateWithLifecycle()
    val frequentFoods by vm.frequentFoods.collectAsStateWithLifecycle()
    val mealWeekDays by vm.mealWeekDays.collectAsStateWithLifecycle()
    val dietWeekReport by vm.dietWeekReport.collectAsStateWithLifecycle()
    val weekReportIsFresh by vm.weekReportIsFresh.collectAsStateWithLifecycle()
    val mealCombos by vm.mealCombos.collectAsStateWithLifecycle()
    val dayReview by vm.dayReview.collectAsStateWithLifecycle()
    val dayReviewLoading by vm.dayReviewLoading.collectAsStateWithLifecycle()
    val dayReviewError by vm.dayReviewError.collectAsStateWithLifecycle()
    val resultImage by vm.resultImage.collectAsStateWithLifecycle()
    val ingredientImage by vm.ingredientImage.collectAsStateWithLifecycle()
    val resultTitle by vm.resultTitle.collectAsStateWithLifecycle()
    val ingredientTitle by vm.ingredientTitle.collectAsStateWithLifecycle()
    val resultSource by vm.resultSource.collectAsStateWithLifecycle()
    val ingredientSource by vm.ingredientSource.collectAsStateWithLifecycle()
    val ai by vm.ai.collectAsStateWithLifecycle()
    val consultSessions by vm.consultSessions.collectAsStateWithLifecycle()
    val currentConsultId by vm.currentConsultId.collectAsStateWithLifecycle()
    val aiTopic by vm.aiTopic.collectAsStateWithLifecycle()
    val aiCfg by vm.aiSettings.collectAsStateWithLifecycle()
    val aiUsage by vm.aiUsage.collectAsStateWithLifecycle()
    val memories by vm.memories.collectAsStateWithLifecycle()
    val memoryTidySummary by vm.memoryTidySummary.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val fontSize by vm.fontSize.collectAsStateWithLifecycle()
    val dietSchoolId by vm.dietSchoolId.collectAsStateWithLifecycle()
    val dietSchoolFit by vm.dietSchoolFit.collectAsStateWithLifecycle()
    val dietSchoolFocusId by vm.dietSchoolFocusId.collectAsStateWithLifecycle()
    val dietSchoolSample by vm.dietSchoolSample.collectAsStateWithLifecycle()
    val dailyNutritionTarget by vm.dailyNutritionTarget.collectAsStateWithLifecycle()
    val personalPatterns by vm.personalPatterns.collectAsStateWithLifecycle()
    val mealStreakDays by vm.mealStreakDays.collectAsStateWithLifecycle()

    // 回到前台时整理一次记忆（内部按 6 小时节流），等同于「每天闲时整理」。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.maybeTidyMemories()
                vm.maybePromptBackup()
                vm.maybeRefreshWeekReportBadge()
                // 停在饮食页时按当前时刻检查点评是否该换一份（命中缓存不会重复请求）。
                vm.refreshDayReviewIfVisible()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val memoryEnabled by vm.memoryEnabled.collectAsStateWithLifecycle()
    val memoryConsentAsked by vm.memoryConsentAsked.collectAsStateWithLifecycle()
    val memoryAlerts by vm.memoryAlerts.collectAsStateWithLifecycle()
    val bodyMetrics by vm.bodyMetrics.collectAsStateWithLifecycle()
    val pendingMemories by vm.pendingMemories.collectAsStateWithLifecycle()
    val toolConfirm by vm.toolConfirm.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.error) {
        ui.error?.let {
            snackbar.showSnackbar(it)
            vm.dismissError()
        }
    }

    // 系统返回键 / 返回手势：不在首页时回到上一级，而不是直接退出应用
    BackHandler(enabled = ui.screen != Screen.HOME) { vm.back() }

    val imeVisible = WindowInsets.isImeVisible
    val showBar = AppNavChrome.showBottomBar(ui.screen, imeVisible)

    Scaffold(
        snackbarHost = {
            androidx.compose.foundation.layout.Column {
                SnackbarHost(snackbar)
                com.nutrilens.app.ui.components.AppMessageHost(message = appMessage, onDismiss = vm::dismissMessage)
            }
        },
        bottomBar = {
            if (showBar) {
                val tabs = listOf(
                    TabItem(Screen.HOME, "首页", Icons.Filled.Home),
                    TabItem(Screen.HISTORY, "记录", Icons.AutoMirrored.Filled.List),
                    TabItem(Screen.MEAL, "饮食", Icons.Filled.Restaurant),
                    TabItem(Screen.CONSULT, "咨询", Icons.Filled.Forum),
                    TabItem(Screen.SETTINGS, "我的", Icons.Filled.Person)
                )
                Column {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = AppNavChrome.isTabSelected(tab.screen, ui.screen),
                            onClick = { vm.navigate(tab.screen) },
                            icon = {
                                // 图标统一尺寸，五个标签的文字才在同一条基线上
                                Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(22.dp))
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                    }
                }
            }
        }
    ) { inner ->
        // 相机页要真全屏：留着内容区 padding 会在刘海与手势条处露出主题色
        val contentPadding = if (AppNavChrome.isFullBleed(ui.screen)) PaddingValues(0.dp) else inner
        // 标记这部分系统栏 / 底栏高度已经留过：页面里的 imePadding 只补键盘超出的部分，不会叠出两层留白
        Box(Modifier.fillMaxSize().padding(contentPadding).consumeWindowInsets(contentPadding)) {
            when (ui.screen) {
                Screen.MEAL -> MealDayScreen(
                    meals = mealsToday,
                    waterLogs = waterToday,
                    waterTodayMl = com.nutrilens.app.vm.WaterStats.totalMl(waterToday),
                    combos = mealCombos,
                    avoidMemos = avoidMemos,
                    dietGroups = dietGroups,
                    dailyTarget = dailyNutritionTarget,
                    personalPatterns = personalPatterns,
                    streakDays = mealStreakDays,
                    dayReviewText = dayReview?.text,
                    dayReviewLoading = dayReviewLoading,
                    dayReviewError = dayReviewError,
                    aiConfigured = aiCfg.isConfigured,
                    weekReport = dietWeekReport,
                    weekReportHasNew = weekReportIsFresh,
                    onWeekReportSeen = vm::markWeekReportSeen,
                    dietSchoolFit = dietSchoolFit,
                    onOpenDietSchool = vm::openDietSchool,
                    onRefreshDayReview = vm::retryDayReview,
                    onAskDayDiet = vm::askAboutDayDiet,
                    onApplyCombo = vm::applyMealCombo,
                    onDeleteMeal = vm::deleteMeal,
                    onEditMeal = vm::editMeal,
                    onUpdateMealJournal = vm::updateMealJournal,
                    onOpenWeek = { vm.navigate(Screen.MEAL_WEEK) },
                    scanHistory = historyForDisplay,
                    waterCupMl = waterCupMl,
                    mealRecognizing = mealRecognizing,
                    mealTextError = mealTextError,
                    onAddMeal = { vm.openMealScan() },
                    onAddMealText = { vm.recognizeMealText(it) },
                    onAddWater = vm::addWaterCup,
                    onChangeCupMl = vm::setWaterCupMl,
                    onLogRecordAsMeal = vm::logHistoryAsMeal
                )
                Screen.DIET_SCHOOL -> DietSchoolScreen(
                    schools = vm.dietSchools,
                    selectedId = dietSchoolId,
                    focusId = dietSchoolFocusId ?: dietSchoolId,
                    sample = dietSchoolSample,
                    onSelectSchool = vm::setDietSchoolId,
                    onFocusSchool = vm::focusDietSchool,
                    onGenerateSample = vm::generateDietSchoolSample,
                    onClearSample = vm::clearDietSchoolSample,
                    onBack = { vm.back() }
                )
                Screen.MEAL_WEEK -> MealWeekScreen(
                    days = mealWeekDays,
                    weekReport = dietWeekReport,
                    patterns = personalPatterns,
                    dailyTarget = dailyNutritionTarget,
                    streakDays = mealStreakDays,
                    avoidMemos = avoidMemos,
                    onBack = { vm.back() },
                    onOpenMeal = {},
                    onEditMeal = vm::editMeal,
                    onUpdateMealJournal = vm::updateMealJournal,
                    onDeleteMeal = vm::deleteMeal,
                )
                Screen.MEAL_SCAN -> MealScanScreen(vm = vm, onBack = { vm.navigate(Screen.MEAL) })
                Screen.MEAL_CONFIRM -> MealConfirmScreen(vm = vm, avoidMemos = avoidMemos, frequentFoods = frequentFoods, onBack = { vm.back() })
                Screen.HOME -> HomeScreen(
                    history = historyForDisplay,
                    onScan = { vm.openScan() },
                    onConsult = { vm.navigate(Screen.CONSULT) },
                    onOpenHistory = { vm.navigate(Screen.HISTORY) },
                    onOpenAdditives = { vm.openAdditiveLibrary() },
                    onOpenStandards = { vm.openFoodStandards() },
                    onOpenGlycemic = { vm.openGlycemicIndex() },
                    onOpenRecord = vm::openHistory,
                    onLogRecordAsMeal = vm::logHistoryAsMeal,
                    mealsToday = mealsToday,
                    waterTodayMl = com.nutrilens.app.vm.WaterStats.totalMl(waterToday),
                    dailyTarget = dailyNutritionTarget,
                    streakDays = mealStreakDays,
                    onOpenMeal = { vm.navigate(Screen.MEAL) },
                    onAddMeal = { vm.openMealScan() },
                    onAddMealText = { vm.recognizeMealText(it) },
                    onAddWater = vm::addWaterCup,
                    onChangeCupMl = vm::setWaterCupMl,
                    waterCupMl = waterCupMl,
                    mealRecognizing = mealRecognizing,
                    mealTextError = mealTextError,
                    dietGroups = dietGroups,
                )
                Screen.SETTINGS -> ProfileScreen(
                    memoryCount = memories.size,
                    memoryPendingChoices = remember(memories) { memoryVersionGroups(memories).size },
                    memoryEnabled = memoryEnabled,
                    memoryConsentAsked = memoryConsentAsked,
                    aiProviderLabel = aiCfg.providerLabel,
                    aiConfigured = aiCfg.isConfigured,
                    usageSummary = usageSummary(aiUsage),
                    themeMode = themeMode,
                    fontSize = fontSize,
                    onOpenMemory = { vm.navigate(Screen.MEMORY) },
                    onOpenBodyMetrics = { vm.openBodyMetrics() },
                    onSetMemoryEnabled = vm::setMemoryEnabled,
                    onMarkConsentAsked = vm::markMemoryConsentAsked,
                    onOpenAiSettings = { vm.navigate(Screen.AI_SETTINGS) },
                    onOpenAppearance = { vm.navigate(Screen.APPEARANCE) },
                    onOpenUsage = { vm.navigate(Screen.USAGE) },
                    onOpenAbout = { vm.navigate(Screen.ABOUT) },
                    onExportBackup = vm::exportBackup,
                    onExportBackupDefault = vm::exportBackupDefault,
                    onPrepareExport = vm::prepareExport,
                    onImportBackup = vm::importBackup,
                    lastBackupAt = lastBackupAt
                )
                Screen.AI_SETTINGS -> AiSettingsScreen(
                    ai = aiCfg,
                    onChange = vm::saveAiSettings,
                    onBack = { vm.back() }
                )
                Screen.APPEARANCE -> AppearanceScreen(
                    themeMode = themeMode,
                    fontSize = fontSize,
                    onThemeMode = vm::setThemeMode,
                    onFontSize = vm::setFontSize,
                    onBack = { vm.back() }
                )
                Screen.SCAN -> ScanScreen(
                    vm = vm,
                    onBack = { vm.back() },
                    onOpenAiSettings = { vm.navigate(Screen.AI_SETTINGS) },
                    onOpenManual = { vm.openManual() }
                )
                Screen.RESULT -> ResultScreen(
                    result = result,
                    imagePath = resultImage,
                    productTitle = resultTitle,
                    source = resultSource,
                    memoryAlerts = memoryAlerts,
                    onBack = { vm.back() },
                    onRetake = vm::retakeScan,
                    onManualInput = { vm.openManual(com.nutrilens.app.vm.ScanMode.NUTRITION) },
                    aiConfigured = aiCfg.isConfigured,
                    onOpenAi = vm::openNutritionConsult,
                    onOpenSettings = { vm.navigate(Screen.AI_SETTINGS) }
                )
                Screen.HISTORY -> HistoryScreen(
                    items = historyForDisplay,
                    onOpen = vm::openHistory,
                    onDelete = vm::deleteHistory,
                    onClear = vm::clearHistory,
                    onScan = { vm.openScan() },
                    onAskSession = if (aiCfg.isConfigured) vm::askAboutSession else null
                )
                Screen.MANUAL -> ManualEntryScreen(
                    onSubmit = if (ui.scanMode == ScanMode.INGREDIENTS) vm::processIngredientText else vm::processText,
                    onBack = { vm.back() },
                    scanMode = ui.scanMode
                )
                Screen.PRODUCT_RESULT -> ProductResultScreen(
                    product = productInfo,
                    nutrition = productNutrition,
                    ingredients = productIngredients,
                    imagePath = productImage,
                    review = productReview,
                    reviewLoading = productReviewLoading,
                    reviewError = productReviewError,
                    onRetryReview = vm::reviewProduct,
                    onBack = { vm.back() },
                    // 必须走 openProductConsult：把当前产品/营养/配料带进咨询，避免 AI 说「没有识别结果」
                    onOpenAi = vm::openProductConsult,
                    aiConfigured = aiCfg.isConfigured,
                    onOpenStandard = { code -> vm.openFoodStandards(code) },
                    onOpenAdditive = { name -> vm.openAdditiveLibrary(name) },
                    onLogAsMeal = vm::logScannedProductAsMeal,
                    sourceLabel = productSourceLabel,
                    memoryAlerts = memoryAlerts
                )
                Screen.INGREDIENT_RESULT -> IngredientResultScreen(
                    analysis = ingredientResult,
                    imagePath = ingredientImage,
                    productTitle = ingredientTitle,
                    source = ingredientSource,
                    memoryAlerts = memoryAlerts,
                    onBack = { vm.back() },
                    onRetake = vm::retakeScan,
                    onManualInput = { vm.openManual(com.nutrilens.app.vm.ScanMode.INGREDIENTS) },
                    onOpenLibrary = { vm.openAdditiveLibrary() },
                    onOpenAdditive = { name -> vm.openAdditiveLibrary(name) },
                    aiConfigured = aiCfg.isConfigured,
                    onOpenAi = vm::openIngredientAi,
                    onOpenSettings = { vm.navigate(Screen.AI_SETTINGS) }
                )
                Screen.ADDITIVES -> AdditiveLibraryScreen(
                    onBack = { vm.back() },
                    initialQuery = additiveQuery
                )
                Screen.BODY_METRIC -> BodyMetricScreen(
                    records = bodyMetrics,
                    onAdd = { kind, value, second, at, note -> vm.addBodyMetric(kind, value, second, at, note) },
                    onDelete = { vm.deleteBodyMetric(it) },
                    onBack = { vm.back() }
                )
                Screen.GLYCEMIC -> GlycemicIndexScreen(
                    onBack = { vm.back() },
                    extrasVersion = glycemicExtrasVersion,
                    lookupLoading = glycemicLookupLoading,
                    lookupHint = glycemicLookupHint,
                    onLookupMissing = { vm.lookupMissingGlycemic(it) }
                )
                Screen.FOOD_STANDARDS -> FoodStandardScreen(
                    onBack = { vm.back() },
                    initialCode = standardCode,
                    extrasVersion = standardExtrasVersion,
                    lookupLoading = standardLookupLoading,
                    lookupHint = standardLookupHint,
                    onLookupMissing = vm::lookupMissingStandard
                )
                Screen.ABOUT -> AboutScreen(onBack = { vm.back() })
                Screen.MEMORY -> MemoryScreen(
                    memories = memories,
                    tidySummary = memoryTidySummary,
                    onTidy = vm::tidyMemoriesNow,
                    onBack = { vm.back() },
                    onUpdate = vm::updateMemory,
                    onDelete = vm::deleteMemory,
                    onClearAll = vm::clearMemories
                )
                Screen.USAGE -> UsageScreen(
                    records = aiUsage,
                    onBack = { vm.back() },
                    onClear = vm::clearAiUsage
                )
                Screen.AI -> AiAdvisorScreen(
                    ai = ai,
                    configured = aiCfg.isConfigured,
                    providerLabel = aiCfg.providerLabel,
                    title = if (aiTopic == AiTopic.INGREDIENTS) "AI 配料表解读" else "AI 营养解读",
                    capabilities = aiCfg.capabilityLabel,
                    showThinking = aiCfg.showThinking,
                    onBack = vm::closeAi,
                    onSend = vm::askAi,
                    consultImage = consultImage,
                    onAttachImage = vm::attachConsultImage,
                    onClearImage = vm::clearConsultImage,
                    onRetry = vm::retryAi,
                    onStop = vm::stopAi,
                    onOpenSettings = { vm.navigate(Screen.AI_SETTINGS) },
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
                    showThinking = aiCfg.showThinking,
                    onBack = { vm.back() },
                    onSend = vm::askAi,
                    consultImage = consultImage,
                    onAttachImage = vm::attachConsultImage,
                    onClearImage = vm::clearConsultImage,
                    onRetry = vm::retryAi,
                    onStop = vm::stopAi,
                    onOpenSettings = { vm.navigate(Screen.AI_SETTINGS) },
                    onClear = vm::clearAiChat,
                    onSendMany = vm::askMany,
                    showBack = AppNavChrome.showBackArrow(Screen.CONSULT),
                    starters = consultStarters,
                    placeholder = "问问饮食与营养的问题…",
                    pendingMemories = pendingMemories,
                    onConfirmMemory = vm::confirmPendingMemory,
                    onUndoMemory = vm::undoPendingMemory,
                    onSubmitAsk = vm::submitAskAnswers,
                    onSkipAsk = vm::skipAsk,
                    showProfileIntro = showProfileIntro,
                    onSaveProfileIntro = vm::saveProfileIntro,
                    onDismissProfileIntro = vm::dismissProfileIntro,
                    consultSessions = consultSessions,
                    currentConsultId = currentConsultId,
                    onNewConsult = vm::newConsult,
                    onOpenConsult = vm::openConsultSession,
                    onDeleteConsult = vm::deleteConsultSession,
                    onRenameConsult = vm::renameConsultSession,
                    onTogglePinConsult = vm::togglePinConsultSession,
                    showConsultHistory = true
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

    // 模型发起的写操作（删/改记忆、写标准）先让用户过目
    toolConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = { vm.resolveToolConfirm(false) },
            title = { Text(confirm.title) },
            text = { Text(confirm.detail) },
            confirmButton = {
                TextButton(onClick = { vm.resolveToolConfirm(true) }) { Text("允许") }
            },
            dismissButton = {
                TextButton(onClick = { vm.resolveToolConfirm(false) }) { Text("取消") }
            }
        )
    }
}

/** 设置页入口的一行摘要：本月费用与调用次数。 */
private fun usageSummary(records: List<com.nutrilens.app.data.AiUsageEntity>): String {
    if (records.isEmpty()) return "暂无调用"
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
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
            // 遮罩要吃掉触摸事件：识别中点到下面的底栏会切走页面
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(shape = Radius.xlShape, color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
            Column(
                modifier = Modifier.padding(Spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(Spacing.md))
                Text(status.ifBlank { "处理中…" }, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

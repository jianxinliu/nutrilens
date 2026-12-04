package com.nutrilens.app.ui.screens

import android.app.TimePickerDialog
import java.util.TimeZone
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.WindowInsets
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.AllergyAdvisor
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.app.vm.MealDraft
import com.nutrilens.app.vm.MealFoodEntry
import com.nutrilens.app.vm.MealFrequentFoods
import com.nutrilens.app.vm.MealJournalMeta
import com.nutrilens.app.vm.TrustOrigin
import com.nutrilens.engine.FoodNutrition
import com.nutrilens.engine.NutritionSource
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val MEAL_TYPES = listOf("早餐", "午餐", "晚餐", "加餐")
private fun timeLabel(millis: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

/**
 * ViewModel 便捷入口，供 AppRoot 直接调用。
 */
@Composable
fun MealConfirmScreen(
    vm: MainViewModel,
    avoidMemos: List<String> = emptyList(),
    frequentFoods: List<MealFrequentFoods.FrequentFood> = emptyList(),
    onBack: () -> Unit
) {
    val draft by vm.mealDraft.collectAsState()
    val d = draft ?: return
    MealConfirmScreen(
        draft = d,
        frequentFoods = frequentFoods,
        avoidMemos = avoidMemos,
        onMealType = vm::setMealType,
        onMealTime = vm::setMealTimeMillis,
        onRenameFood = vm::setMealFoodName,
        onCategoryChange = vm::setMealFoodCategory,
        onGramsChange = vm::setMealFoodGrams,
        onJournalContext = vm::setMealJournalContext,
        onJournalSatiety = vm::setMealJournalSatiety,
        onJournalFeelingToggle = vm::toggleMealJournalFeeling,
        onJournalNote = vm::setMealJournalNote,
        onRemoveFood = vm::removeMealFood,
        onAddFood = vm::addMealFood,
        onSave = vm::saveMeal,
        onBack = onBack
    )
}

/**
 * 餐食确认页：
 * 1. 顶部整餐热量区间 + 宏量营养概览（校准估算，默认零修改即可保存）；
 * 2. AI 评价卡 + 餐次与时间；
 * 3. 食物清单：每项支持一键微调克数（-25g / +25g 或半份/1.5份）与改名/分类；
 * 4. 可选的「用餐情境与餐后体感」胶囊区（全选填，0 负担）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealConfirmScreen(
    draft: MealDraft,
    frequentFoods: List<MealFrequentFoods.FrequentFood> = emptyList(),
    avoidMemos: List<String> = emptyList(),
    onMealType: (String) -> Unit,
    onMealTime: (Long) -> Unit,
    onRenameFood: (Int, String) -> Unit,
    onCategoryChange: (Int, String) -> Unit,
    onGramsChange: (Int, Double) -> Unit = { _, _ -> },
    onJournalContext: (String) -> Unit = {},
    onJournalSatiety: (String) -> Unit = {},
    onJournalFeelingToggle: (String) -> Unit = {},
    onJournalNote: (String) -> Unit = {},
    onRemoveFood: (Int) -> Unit,
    onAddFood: (String, String) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit
) {
    var addingName by remember { mutableStateOf("") }
    var addingCategory by remember { mutableStateOf(MealCategories.OTHER) }
    var showFrequent by remember { mutableStateOf(false) }
    var showJournal by remember {
        mutableStateOf(
            draft.journal.context.isNotBlank() ||
                draft.journal.satiety.isNotBlank() ||
                draft.journal.feelings.isNotEmpty() ||
                draft.journal.note.isNotBlank()
        )
    }

    val totalNut = remember(draft.foods) {
        val list = draft.foods.mapNotNull { it.nutrition }.filter { it.kcal > 0.0 }
        if (list.isEmpty()) null else list.fold(FoodNutrition.ZERO) { a, b -> a + b }
    }
    val totalMin = remember(draft.foods) { draft.foods.mapNotNull { it.kcalMin }.sum() }
    val totalMax = remember(draft.foods) { draft.foods.mapNotNull { it.kcalMax }.sum() }

    val baseline = rememberSaveable(draft.editingMealId) { mealDraftFingerprint(draft) }
    // 改到一半、还没写回草稿的食物名称；按卡片记录
    val pendingNames = remember { mutableStateListOf<String>() }
    var confirmDiscard by remember { mutableStateOf(false) }
    fun requestBack() {
        val pending = addingName.isNotBlank() || pendingNames.isNotEmpty()
        if (hasUnsavedMealChanges(baseline, draft, pending)) confirmDiscard = true else onBack()
    }
    BackHandler { requestBack() }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("放弃改动？") },
            text = { Text("这一餐还没保存。") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("继续编辑") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onBack()
                }) { Text("放弃", color = MaterialTheme.extraColors.danger) }
            }
        )
    }

    // 全面屏下键盘不会缩小窗口，要自己留白。外层 Scaffold 已留出导航栏高度，这里扣掉避免重复
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
    ) {
        // 顶栏自带水平内边距，放在内容容器外，才能和其他二级页对齐
        AppTopBar(
            title = if (draft.editingMealId != null) "编辑这一餐" else "核对这一餐",
            subtitle = draft.origin?.label,
            onBack = { requestBack() }
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
        ) {

            if (draft.imagePath != null) {
                AppCard(contentPadding = Spacing.xs) {
                    ScanImagePreview(draft.imagePath, Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(Spacing.md))
            }

            // 整餐热量与宏量估算汇总卡
            if (totalNut != null) {
                MealEstimateSummaryCard(totalNut, totalMin, totalMax, draft.foods)
                Spacer(Modifier.height(Spacing.md))
            }

            if (draft.review.isNotBlank()) {
                EditorialNoteCard {
                    Text(
                        "AI 整餐评价",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        draft.review,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(Spacing.md))
            }

            // 餐次与时间
            AppCard {
                Text("餐次与时间", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(Spacing.sm))
                SegmentedControl(
                    options = MEAL_TYPES,
                    selectedIndex = MEAL_TYPES.indexOf(draft.mealType).coerceAtLeast(0),
                    onSelect = { onMealType(MEAL_TYPES[it]) }
                )
                Spacer(Modifier.height(Spacing.sm))
                MealTimeRow(mealTime = draft.mealTime, onChange = onMealTime)
            }
            Spacer(Modifier.height(Spacing.md))

            // 食物清单
            SectionHeader(title = "食物清单 · ${draft.foods.size} 项")
            Spacer(Modifier.height(Spacing.sm))

            if (draft.foods.isEmpty()) {
                AppCard(containerColor = MaterialTheme.extraColors.editorialSurface, elevated = false) {
                    Text(
                        "还没有列出具体食物，可以在下方手动添加。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                draft.foods.forEachIndexed { idx, entry ->
                    val cardKey = entry.name + "#" + idx
                    key(cardKey) {
                    val avoidHit = AllergyAdvisor.hitReason(entry.name, entry.category, avoidMemos)
                    MealFoodCard(
                        entry = entry,
                        avoidHits = listOfNotNull(avoidHit),
                        onRename = { onRenameFood(idx, it) },
                        onCategoryChange = { onCategoryChange(idx, it) },
                        onGramsChange = { onGramsChange(idx, it) },
                        onRemove = { onRemoveFood(idx) },
                        onPendingName = { pending ->
                            if (pending) pendingNames.add(cardKey) else pendingNames.remove(cardKey)
                        }
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    }
                }
            }

            // 常吃快捷添加
            if (frequentFoods.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                AppCard(elevated = false, border = true) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { showFrequent = !showFrequent },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("常吃食物", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("点一下直接加入本餐", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(
                            if (showFrequent) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (showFrequent) "收起" else "展开",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (showFrequent) {
                        Spacer(Modifier.height(Spacing.sm))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            frequentFoods.take(12).forEach { freq ->
                                FilterChip(
                                    selected = false,
                                    onClick = { onAddFood(freq.name, freq.category) },
                                    label = { Text(freq.name, style = MaterialTheme.typography.labelMedium) }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.md))
            }

            // 自由添加食物
            AddFoodCard(
                name = addingName,
                category = addingCategory,
                onNameChange = { addingName = it },
                onCategoryChange = { addingCategory = it },
                onAdd = {
                    val trimmed = addingName.trim()
                    if (trimmed.isNotEmpty()) {
                        onAddFood(trimmed, addingCategory)
                        addingName = ""
                    }
                }
            )
            Spacer(Modifier.height(Spacing.md))

            // 选填：用餐情境与餐后体感
            MealJournalCard(
                journal = draft.journal,
                expanded = showJournal,
                onToggleExpand = { showJournal = !showJournal },
                onContext = onJournalContext,
                onSatiety = onJournalSatiety,
                onFeelingToggle = onJournalFeelingToggle,
                onNoteChange = onJournalNote
            )

            Spacer(Modifier.height(Spacing.xxl))
        }

        // 底部固定保存栏
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screenH, vertical = Spacing.md)
            ) {
                PrimaryButton(
                    text = if (draft.editingMealId != null) "保存修改" else "保存这一餐",
                    onClick = onSave,
                    enabled = draft.foods.any { it.name.isNotBlank() },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MealEstimateSummaryCard(
    total: FoodNutrition,
    kcalMin: Double,
    kcalMax: Double,
    foods: List<MealFoodEntry>
) {
    val sources = foods.mapNotNull { it.nutritionSource }.distinct()
    val sourceBadge = when {
        NutritionSource.PACKAGED_EXACT in sources -> "包装精确标示"
        NutritionSource.LOCAL_TABLE_CALIBRATED in sources -> "本地食物表校准"
        NutritionSource.AI_ESTIMATED in sources -> "AI 视觉估算"
        else -> "参考估算"
    }
    AppCard(containerColor = MaterialTheme.extraColors.editorialSurface, elevated = false) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("本餐热量参考", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${total.kcal.roundToInt()}",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "kcal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                    if (kcalMin > 0 && kcalMax > kcalMin) {
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            "区间 ${kcalMin.roundToInt()}–${kcalMax.roundToInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }
            StatusBadge(
                text = sourceBadge,
                tone = if (NutritionSource.PACKAGED_EXACT in sources) StatusTone.SUCCESS else StatusTone.NEUTRAL
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            MacroPill("蛋白", "${total.protein.roundToInt()}g", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Modifier.weight(1f))
            MacroPill("碳水", "${total.carbs.roundToInt()}g", MaterialTheme.extraColors.warmContainer, MaterialTheme.extraColors.onWarmContainer, Modifier.weight(1f))
            MacroPill("脂肪", "${total.fat.roundToInt()}g", MaterialTheme.extraColors.infoContainer, MaterialTheme.extraColors.onInfoContainer, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MacroPill(
    label: String,
    value: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.sm))
            .background(bg)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = fg)
        Text(label, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.8f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealFoodCard(
    entry: MealFoodEntry,
    avoidHits: List<String>,
    onRename: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onGramsChange: (Double) -> Unit,
    onRemove: () -> Unit,
    onPendingName: (Boolean) -> Unit
) {
    var editingMeta by remember(entry.category) { mutableStateOf(false) }
    // 名字先在这里改。每打一个字就写回草稿会重算营养，卡片重建，键盘也被收起。
    var nameDraft by remember(entry.name) { mutableStateOf(entry.name) }
    fun commitName() {
        val next = nameDraft.trim()
        if (next.isNotEmpty() && next != entry.name) onRename(next)
    }
    val namePending = nameDraft.trim().let { it.isNotEmpty() && it != entry.name }
    DisposableEffect(namePending) {
        if (namePending) onPendingName(true)
        onDispose { if (namePending) onPendingName(false) }
    }
    val grams = entry.grams ?: 100.0
    val nut = entry.nutrition
    val reveal = 76.dp
    val revealPx = with(LocalDensity.current) { reveal.toPx() }
    var offset by remember { mutableStateOf(0f) }
    val drag = rememberDraggableState { delta ->
        offset = (offset + delta).coerceIn(-revealPx, 0f)
    }

    Box(Modifier.fillMaxWidth()) {
        // 静止时不画底层，否则它会从卡片圆角的抗锯齿边缘露出一圈
        if (offset != 0f) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(Radius.lgShape)
                    .background(MaterialTheme.extraColors.danger)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.extraColors.onDanger,
                    modifier = Modifier.padding(end = Spacing.lg)
                )
            }
        }
        Box(Modifier.offset { IntOffset(offset.toInt(), 0) }.draggable(
            state = drag,
            orientation = Orientation.Horizontal,
            onDragStopped = {
                offset = if (offset < -revealPx / 2f) -revealPx else 0f
            }
        )) {
    AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        entry.name.ifBlank { "未命名食物" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        entry.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(Radius.pill))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = Spacing.xs, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(2.dp))
                val detailLine = buildString {
                    append("约 ${grams.roundToInt()} g")
                    if (nut != null && nut.kcal > 0) {
                        append(" · ${nut.kcal.roundToInt()} kcal")
                        append("（蛋 ${nut.protein.roundToInt()}g · 碳 ${nut.carbs.roundToInt()}g · 脂 ${nut.fat.roundToInt()}g）")
                    }
                }
                Text(detailLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = {
                if (editingMeta) commitName()
                editingMeta = !editingMeta
            }) {
                Text(if (editingMeta) "收起" else "改名", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "删除${entry.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // 一键克数微调条（低摩擦，无需弹键盘）
        Spacer(Modifier.height(Spacing.sm))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                StepIconBtn(Icons.Outlined.Remove, "减少 25g") { onGramsChange((grams - 25.0).coerceAtLeast(1.0)) }
                Text(
                    "${grams.roundToInt()} g",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = Spacing.xs)
                )
                StepIconBtn(Icons.Outlined.Add, "增加 25g") { onGramsChange((grams + 25.0).coerceAtMost(2000.0)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                QuickPortionChip("×0.5") { onGramsChange((grams * 0.5).coerceAtLeast(1.0)) }
                QuickPortionChip("×1.5") { onGramsChange((grams * 1.5).coerceAtMost(2000.0)) }
            }
        }

        if (entry.nutritionNote.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                entry.nutritionNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (avoidHits.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "注意：命中你的忌口记录（${avoidHits.joinToString("、")}）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.extraColors.danger,
                fontWeight = FontWeight.Medium
            )
        }

        if (editingMeta) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.sm))
            OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                label = { Text("食物名称") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (!it.isFocused) commitName() }
            )
            Spacer(Modifier.height(Spacing.sm))
            CategoryPicker(selected = entry.category, onSelect = {
                commitName()
                onCategoryChange(it)
            })
        }
    }
        }
    }
}

@Composable
private fun StepIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun QuickPortionChip(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(Radius.pill))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = 4.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealJournalCard(
    journal: MealJournalMeta,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onContext: (String) -> Unit,
    onSatiety: (String) -> Unit,
    onFeelingToggle: (String) -> Unit,
    onNoteChange: (String) -> Unit
) {
    AppCard(elevated = false, border = true) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("用餐情境与体感（选填）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    journal.shortSummary().ifBlank { "记一下外卖/自制或饱腹感，帮 AI 发现你的规律" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Spacer(Modifier.height(Spacing.md))
            Text("怎么吃的", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                MealJournalMeta.CONTEXTS.forEach { ctx ->
                    FilterChip(
                        selected = journal.context == ctx,
                        onClick = { onContext(ctx) },
                        label = { Text(ctx, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text("饱腹程度", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                MealJournalMeta.SATIETY_OPTIONS.forEach { sat ->
                    FilterChip(
                        selected = journal.satiety == sat,
                        onClick = { onSatiety(sat) },
                        label = { Text(sat, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text("餐后体感（可多选，饭后也可补记）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                MealJournalMeta.FEELING_OPTIONS.forEach { feel ->
                    FilterChip(
                        selected = feel in journal.feelings,
                        onClick = { onFeelingToggle(feel) },
                        label = { Text(feel, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.extraColors.warmContainer,
                            selectedLabelColor = MaterialTheme.extraColors.onWarmContainer
                        )
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            OutlinedTextField(
                value = journal.note,
                onValueChange = onNoteChange,
                label = { Text("一句话备注（选填）") },
                placeholder = { Text("比如：聚餐多吃了两块甜品") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryPicker(selected: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        MealCategories.ALL.forEach { cat ->
            FilterChip(
                selected = selected == cat,
                onClick = { onSelect(cat) },
                label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

@Composable
private fun AddFoodCard(
    name: String,
    category: String,
    onNameChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onAdd: () -> Unit
) {
    AppCard(containerColor = MaterialTheme.colorScheme.primaryContainer, elevated = false) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("补充食物", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(Spacing.sm))
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("食物名称") },
            placeholder = { Text("比如：水煮蛋、清炒生菜") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(Spacing.sm))
        CategoryPicker(selected = category, onSelect = onCategoryChange)
        Spacer(Modifier.height(Spacing.md))
        PrimaryButton(text = "添加到本餐", onClick = onAdd, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealTimeRow(mealTime: Long, onChange: (Long) -> Unit) {
    val ctx = LocalContext.current
    val cal = remember(mealTime) { Calendar.getInstance().apply { timeInMillis = mealTime } }
    val now = System.currentTimeMillis()
    val dayOffset = mealDayOffset(mealTime, now)
    var pickingDate by remember { mutableStateOf(false) }

    if (pickingDate) {
        MealDatePickerDialog(
            mealTime = mealTime,
            onPick = { utcDate ->
                onChange(moveMealToDate(mealTime, utcDate, System.currentTimeMillis()))
                pickingDate = false
            },
            onDismiss = { pickingDate = false }
        )
    }

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        // 快捷三天之外的记录显示实际日期，避免看起来像没选日期
        if (dayOffset !in -2..0) {
            FilterChip(
                selected = true,
                onClick = { pickingDate = true },
                label = { Text(mealDateLabel(mealTime, now), style = MaterialTheme.typography.labelMedium) }
            )
        }
        listOf(0 to "今天", -1 to "昨天", -2 to "前天").forEach { (offset, label) ->
            FilterChip(
                selected = dayOffset == offset,
                onClick = { onChange(moveMealByDayOffset(mealTime, offset, System.currentTimeMillis())) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
            )
        }
        FilterChip(
            selected = false,
            onClick = { pickingDate = true },
            label = { Text("更早", style = MaterialTheme.typography.labelMedium) }
        )
        Row(
            Modifier
                .align(Alignment.CenterVertically)
                .clip(RoundedCornerShape(Radius.pill))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable {
                    TimePickerDialog(
                        ctx,
                        { _, h, m ->
                            val next = Calendar.getInstance().apply {
                                timeInMillis = mealTime
                                set(Calendar.HOUR_OF_DAY, h)
                                set(Calendar.MINUTE, m)
                            }
                            onChange(next.timeInMillis)
                        },
                        cal.get(Calendar.HOUR_OF_DAY),
                        cal.get(Calendar.MINUTE),
                        true
                    ).show()
                }
                .padding(horizontal = Spacing.sm, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.AccessTime, contentDescription = "选择时间", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(4.dp))
            Text(
                timeLabel(mealTime),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealDatePickerDialog(mealTime: Long, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val today = localDateAsUtcMillis(System.currentTimeMillis())
    val thisYear = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = today }.get(Calendar.YEAR)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = minOf(localDateAsUtcMillis(mealTime), today),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
            override fun isSelectableYear(year: Int) = year <= thisYear
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let(onPick) },
                enabled = state.selectedDateMillis != null
            ) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    ) {
        DatePicker(state = state)
    }
}

package com.nutrilens.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MealItemsCodec
import com.nutrilens.app.vm.MealJournalMeta
import com.nutrilens.app.vm.resolvedNutrition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 一餐的详情：底部短卡片。食物和热量直接可见，照片、评价和体感默认收起。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MealDetailDialog(
    meal: MealEntity,
    avoidMemos: List<String> = emptyList(),
    onEdit: () -> Unit,
    onUpdateJournal: ((MealJournalMeta) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val decoded = remember(meal.itemsJson) {
        runCatching { MealItemsCodec.decode(meal.itemsJson) }
            .getOrDefault(MealItemsCodec.Decoded(emptyList(), ""))
    }
    var journal by remember(meal.id, meal.itemsJson) { mutableStateOf(decoded.journal) }
    var showJournal by remember(meal.id) { mutableStateOf(false) }
    val nut = remember(meal) { meal.resolvedNutrition() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${meal.mealType} · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt))}",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onDismiss(); onEdit() }) { Text("编辑") }
            }
            if (nut != null && nut.kcal > 0) {
                Text(
                    "${nut.kcal.roundToInt()} kcal · 蛋白 ${nut.protein.roundToInt()}g · 碳水 ${nut.carbs.roundToInt()}g · 脂肪 ${nut.fat.roundToInt()}g",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (decoded.foods.isNotEmpty()) {
                Text(
                    decoded.foods.joinToString("、") { food ->
                        buildString {
                            append(food.name)
                            if (food.grams != null) append(" ${food.grams.roundToInt()}g")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val avoidHits = decoded.foods.mapNotNull { entry ->
                com.nutrilens.app.vm.AllergyAdvisor.hitReason(entry.name, entry.category, avoidMemos)
                    ?.let { entry.name }
            }
            if (avoidHits.isNotEmpty()) {
                Text(
                    "忌口：${avoidHits.joinToString("、")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            meal.imagePath?.let {
                ScanImagePreview(path = it, modifier = Modifier.fillMaxWidth().height(140.dp))
            }
            if (decoded.review.isNotBlank()) {
                Text(
                    decoded.review,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onUpdateJournal != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(MaterialTheme.extraColors.warmContainer)
                        .clickable { showJournal = !showJournal }
                        .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    Text(
                        if (showJournal) "收起体感" else "餐后体感",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.extraColors.onWarmContainer
                    )
                    journal.shortSummary().takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extraColors.onWarmContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                }
                if (showJournal) {
                    JournalChips(journal) { next ->
                        journal = next
                        onUpdateJournal(next)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JournalChips(journal: MealJournalMeta, onChange: (MealJournalMeta) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs)
    ) {
        (MealJournalMeta.CONTEXTS + MealJournalMeta.SATIETY_OPTIONS + MealJournalMeta.FEELING_OPTIONS).forEach { option ->
            val selected = option == journal.context || option == journal.satiety || option in journal.feelings
            FilterChip(
                selected = selected,
                onClick = {
                    val next = when (option) {
                        in MealJournalMeta.CONTEXTS -> journal.copy(context = if (journal.context == option) "" else option)
                        in MealJournalMeta.SATIETY_OPTIONS -> journal.copy(satiety = if (journal.satiety == option) "" else option)
                        else -> journal.copy(
                            feelings = if (option in journal.feelings) journal.feelings - option else journal.feelings + option
                        )
                    }
                    onChange(next)
                },
                label = { Text(option, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.extraColors.warmContainer,
                    selectedLabelColor = MaterialTheme.extraColors.onWarmContainer
                )
            )
        }
    }
}

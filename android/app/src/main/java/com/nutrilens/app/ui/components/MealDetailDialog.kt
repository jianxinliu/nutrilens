package com.nutrilens.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.ScanImagePreview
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
 * 一餐的详情弹窗：照片、营养明细、AI 评价、忌口命中，并支持就地一键补记餐后体感。
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val nut = remember(meal) { meal.resolvedNutrition() }

    AlertDialog(
        onDismissRequest = onDismiss,
        dismissButton = { TextButton(onClick = { onDismiss(); onEdit() }) { Text("编辑这一餐") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        title = {
            Text(
                "${meal.mealType} · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt))}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                meal.imagePath?.let {
                    ScanImagePreview(path = it, modifier = Modifier.fillMaxWidth().height(180.dp))
                }
                if (nut != null && nut.kcal > 0) {
                    Text(
                        "估算约 ${nut.kcal.roundToInt()} kcal · 蛋白 ${nut.protein.roundToInt()}g · 碳水 ${nut.carbs.roundToInt()}g · 脂肪 ${nut.fat.roundToInt()}g",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (decoded.foods.isNotEmpty()) {
                    decoded.foods.forEach { f ->
                        val line = buildString {
                            append("· ${f.name}（${f.category}")
                            if (f.grams != null) append(" · 约 ${f.grams.roundToInt()}g")
                            if (f.nutrition != null && f.nutrition.kcal > 0) append(" · ${f.nutrition.kcal.roundToInt()} kcal")
                            append("）")
                        }
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Text("未保存可展示的食物项。")
                }
                if (decoded.review.isNotBlank()) {
                    Text("AI 评价", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(decoded.review, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val avoidHits = decoded.foods.mapNotNull { entry ->
                    com.nutrilens.app.vm.AllergyAdvisor.hitReason(entry.name, entry.category, avoidMemos)
                        ?.let { "${entry.name}（$it）" }
                }
                if (avoidHits.isNotEmpty()) {
                    Text(
                        "忌口/过敏提醒：${avoidHits.joinToString("、")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // 一键补记餐后体感与情境
                if (onUpdateJournal != null) {
                    AppDivider()
                    Text("餐后体感与情境", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        MealJournalMeta.CONTEXTS.forEach { ctx ->
                            FilterChip(
                                selected = journal.context == ctx,
                                onClick = {
                                    val next = journal.copy(context = if (journal.context == ctx) "" else ctx)
                                    journal = next
                                    onUpdateJournal?.invoke(next)
                                },
                                label = { Text(ctx, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        MealJournalMeta.SATIETY_OPTIONS.forEach { sat ->
                            FilterChip(
                                selected = journal.satiety == sat,
                                onClick = {
                                    val next = journal.copy(satiety = if (journal.satiety == sat) "" else sat)
                                    journal = next
                                    onUpdateJournal?.invoke(next)
                                },
                                label = { Text(sat, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        MealJournalMeta.FEELING_OPTIONS.forEach { feel ->
                            val selected = feel in journal.feelings
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val feelings = if (selected) journal.feelings - feel else journal.feelings + feel
                                    val next = journal.copy(feelings = feelings)
                                    journal = next
                                    onUpdateJournal?.invoke(next)
                                },
                                label = { Text(feel, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.extraColors.warmContainer,
                                    selectedLabelColor = MaterialTheme.extraColors.onWarmContainer
                                )
                            )
                        }
                    }
                } else if (decoded.journal.shortSummary().isNotBlank()) {
                    Text(
                        "体感与情境：${decoded.journal.shortSummary()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    )
}

package com.nutrilens.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MealItemsCodec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 一餐的详情弹窗：吃了什么、分类、AI 评价、忌口命中与原始照片。
 * 饮食页时间线与近 7 天周视图共用，避免两处各写一份。
 */
@Composable
fun MealDetailDialog(
    meal: MealEntity,
    avoidMemos: List<String> = emptyList(),
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        dismissButton = { TextButton(onClick = { onDismiss(); onEdit() }) { Text("编辑这一餐") } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        title = { Text("${meal.mealType} · ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(meal.eatenAt))}") },
        text = {
            val decoded = runCatching { MealItemsCodec.decode(meal.itemsJson) }
                .getOrDefault(MealItemsCodec.Decoded(emptyList(), ""))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (decoded.foods.isNotEmpty()) {
                    Text("食物：${decoded.foods.joinToString("、") { it.name }}")
                    Text(
                        "分类：${decoded.foods.map { it.category }.distinct().joinToString("、")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("未保存可展示的食物项。")
                }
                if (decoded.review.isNotBlank()) {
                    Text("AI 评价", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(decoded.review, style = MaterialTheme.typography.bodyMedium)
                }
                val avoidHits = decoded.foods.mapNotNull { entry ->
                    com.nutrilens.app.vm.AllergyAdvisor.hitReason(entry.name, entry.category, avoidMemos)
                        ?.let { "${entry.name}（$it）" }
                }
                if (avoidHits.isNotEmpty()) {
                    Text(
                        "⚠ 忌口/过敏：${avoidHits.joinToString("、")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                meal.imagePath?.let {
                    ScanImagePreview(path = it, modifier = Modifier.fillMaxWidth().height(180.dp))
                }
            }
        }
    )
}

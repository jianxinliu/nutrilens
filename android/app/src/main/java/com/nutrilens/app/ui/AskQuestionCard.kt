package com.nutrilens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ai.AskQuestion
import com.nutrilens.app.ai.AskRequest
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.springClickable
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Sizes
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors
import kotlin.math.roundToInt

/**
 * 模型发起的结构化提问。
 *
 * 单个问题时直接平铺；多个问题时改成一步一题的分步卡片（带上一个/下一个），避免一次铺满整屏。
 * 单选做成整行列表（好点、不用下拉框），多选做成可换行的标签，滑块用于「几次/几碗」这类程度问题；
 * 全部内联在对话流里，不弹窗。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskQuestionCard(
    ask: AskRequest,
    onSubmit: (Map<String, String>) -> Unit,
    onSkip: () -> Unit
) {
    val answers = remember(ask.toolCallId) { mutableStateMapOf<String, String>() }
    val total = ask.questions.size
    var index by remember(ask.toolCallId) { mutableStateOf(0) }
    val current = index.coerceIn(0, (total - 1).coerceAtLeast(0))
    val last = current == total - 1

    AppCard(
        containerColor = MaterialTheme.extraColors.brandSoft,
        accentGradientBorder = true,
        contentPadding = Spacing.md
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AuroraThinkingOrb(size = 18.dp)
            Spacer(Modifier.width(Spacing.sm))
            Text(
                if (total > 1) "想先确认几件事" else "想先确认一件事",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            if (total > 1) {
                Text("${current + 1} / $total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Spacing.xxs))
        Text("点选即可，我按这个给建议", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (total > 1) {
            Spacer(Modifier.height(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                repeat(total) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(Radius.pillShape)
                            .background(if (i <= current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))

        val q = ask.questions[current]
        QuestionBlock(q, answers[q.id]) { v -> answers[q.id] = v }

        Spacer(Modifier.height(Spacing.lg))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (total > 1 && current > 0) {
                TextButton(onClick = { index = current - 1 }) {
                    Text("上一个", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(Spacing.xs))
            }
            PrimaryButton(
                text = if (last) "提交" else "下一个",
                onClick = { if (last) onSubmit(answers.toMap()) else index = current + 1 },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(Spacing.sm))
            TextButton(onClick = onSkip) {
                Text("跳过", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionBlock(q: AskQuestion, value: String?, onChange: (String) -> Unit) {
    Column {
        Text(q.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        if (q.hint.isNotBlank()) {
            Text(q.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.sm))
        when (q.type) {
            "multi" -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                q.options.forEach { opt ->
                    val selected = value?.split("、")?.contains(opt) == true
                    OptionChip(opt, selected) {
                        val cur = value?.split("、")?.filter { it.isNotBlank() }?.toMutableList() ?: mutableListOf()
                        if (selected) cur.remove(opt) else cur.add(opt)
                        onChange(cur.joinToString("、"))
                    }
                }
            }
            "text" -> OutlinedTextField(
                value = value.orEmpty(),
                onValueChange = onChange,
                placeholder = { Text(q.hint.ifBlank { "写在这里，例如常吃什么、口味偏好" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )
            "scale" -> {
                val steps = ((q.max - q.min) / q.step).coerceAtLeast(1)
                val current = value?.toFloatOrNull() ?: ((q.min + q.max) / 2f)
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${current.roundToInt()}${if (q.unit.isNotBlank()) " ${q.unit}" else ""}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text("${q.min}–${q.max}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(
                        value = current,
                        onValueChange = { v ->
                            val snapped = q.min + ((v - q.min) / q.step).roundToInt() * q.step
                            onChange(snapped.coerceIn(q.min, q.max).toString())
                        },
                        valueRange = q.min.toFloat()..q.max.toFloat(),
                        steps = (steps - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                q.options.forEach { opt ->
                    OptionRow(opt, value == opt) { onChange(opt) }
                }
                // 选项不合适时自己写
                OutlinedTextField(
                    value = value?.takeIf { it !in q.options }.orEmpty(),
                    onValueChange = onChange,
                    placeholder = { Text("都不合适？自己写", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun OptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val shape = RoundedCornerShape(MaterialTheme.appStyle.smallRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.touch)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
            .border(
                if (isNeo) 1.5.dp else 1.dp,
                when {
                    isNeo -> MaterialTheme.colorScheme.outline
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                shape
            )
            .springClickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(12.dp))
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun OptionChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    Row(
        modifier = Modifier
            .clip(Radius.pillShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
            .border(
                if (isNeo) 1.5.dp else 1.dp,
                when {
                    isNeo -> MaterialTheme.colorScheme.outline
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
                Radius.pillShape
            )
            .springClickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(Spacing.xs))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
    }
}

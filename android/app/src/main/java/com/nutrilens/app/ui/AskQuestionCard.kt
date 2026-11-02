package com.nutrilens.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ai.AskQuestion
import com.nutrilens.app.ai.AskRequest
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Teal700
import kotlin.math.roundToInt

/**
 * 模型发起的结构化提问。
 *
 * 单个问题时直接平铺；多个问题时改成一步一题的分步卡片（带上一个/下一个），避免一次铺满整屏。
 * 单选做成整行列表（好点、不用下拉框），多选做成可换行的标签，滑块用于「几次/几碗」这类程度问题；
 * 全部内联在对话流里，不弹窗。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF0FDFA)),
        border = BorderStroke(1.dp, Color(0xFF99F6E4)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (total > 1) "想先确认几件事" else "想先确认一件事",
                    fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Teal700,
                    modifier = Modifier.weight(1f)
                )
                if (total > 1) {
                    Text("${current + 1} / $total", fontSize = 12.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text("点选即可，我按这个给建议", fontSize = 11.sp, color = Muted)
            if (total > 1) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(total) { i ->
                        Box(
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (i <= current) Teal700 else CardBorder)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            val q = ask.questions[current]
            QuestionBlock(q, answers[q.id]) { v -> answers[q.id] = v }

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (total > 1 && current > 0) {
                    TextButton(onClick = { index = current - 1 }) { Text("上一个", color = Muted, fontSize = 13.sp) }
                    Spacer(Modifier.width(4.dp))
                }
                Button(
                    onClick = { if (last) onSubmit(answers.toMap()) else index = current + 1 },
                    colors = ButtonDefaults.buttonColors(containerColor = Teal700),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) { Text(if (last) "提交" else "下一个") }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onSkip) { Text("跳过", color = Muted, fontSize = 13.sp) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun QuestionBlock(q: AskQuestion, value: String?, onChange: (String) -> Unit) {
    Column {
        Text(q.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        if (q.hint.isNotBlank()) {
            Text(q.hint, fontSize = 11.sp, color = Muted)
        }
        Spacer(Modifier.height(8.dp))
        when (q.type) {
            "multi" -> androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                q.options.forEach { opt ->
                    val selected = value?.split("、")?.contains(opt) == true
                    OptionChip(opt, selected, multi = true) {
                        val cur = value?.split("、")?.filter { it.isNotBlank() }?.toMutableList() ?: mutableListOf()
                        if (selected) cur.remove(opt) else cur.add(opt)
                        onChange(cur.joinToString("、"))
                    }
                }
            }
            "text" -> OutlinedTextField(
                value = value.orEmpty(),
                onValueChange = onChange,
                placeholder = { Text(q.hint.ifBlank { "写在这里，例如常吃什么、口味偏好" }, fontSize = 12.sp, color = Muted) },
                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Teal700, unfocusedBorderColor = CardBorder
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
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Teal700
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("${q.min}–${q.max}", fontSize = 11.sp, color = Muted)
                    }
                    Slider(
                        value = current,
                        onValueChange = { v ->
                            val snapped = q.min + ((v - q.min) / q.step).roundToInt() * q.step
                            onChange(snapped.coerceIn(q.min, q.max).toString())
                        },
                        valueRange = q.min.toFloat()..q.max.toFloat(),
                        steps = (steps - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(thumbColor = Teal700, activeTrackColor = Teal700)
                    )
                }
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                q.options.forEach { opt ->
                    OptionRow(opt, value == opt) { onChange(opt) }
                }
                // 选项不合适时自己写
                OutlinedTextField(
                    value = value?.takeIf { it !in q.options }.orEmpty(),
                    onValueChange = onChange,
                    placeholder = { Text("都不合适？自己写", fontSize = 12.sp, color = Muted) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Teal700, unfocusedBorderColor = CardBorder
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFFCCFBF1) else Color.White)
            .border(1.dp, if (selected) Teal700 else CardBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (selected) Teal700 else Color(0xFFCBD5E1), CircleShape)
                .background(if (selected) Teal700 else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 14.sp, color = if (selected) Teal700 else MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun OptionChip(text: String, selected: Boolean, multi: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Teal700 else Color.White)
            .border(1.dp, if (selected) Teal700 else CardBorder, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, fontSize = 13.sp, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

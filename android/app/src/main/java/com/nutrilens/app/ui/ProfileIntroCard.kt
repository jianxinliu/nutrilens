package com.nutrilens.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ui.theme.extraColors

/**
 * 首次进入咨询时的「认识你」卡片。
 *
 * 目的是把用户基本情况一次性问清、存成本地记忆，之后模型就不用反复问年龄性别。
 * 语气友好、随时可跳过；答案只存本机。
 */
private data class IntroQuestion(
    val key: String,
    val title: String,
    val options: List<String>,
    val multi: Boolean = false
)

private val INTRO_QUESTIONS = listOf(
    IntroQuestion("age", "年龄段", listOf("18 岁以下", "18–29", "30–44", "45–59", "60 岁以上")),
    IntroQuestion("sex", "性别", listOf("女性", "男性", "不便透露")),
    IntroQuestion("goal", "现在最想达成的", listOf("减脂", "维持体重", "增肌", "控糖控盐")),
    IntroQuestion("diet", "饮食上的习惯", listOf("素食", "不吃猪肉", "不吃海鲜", "不吃辣", "无忌口"), multi = true),
    IntroQuestion("allergy", "需要避开的食物", listOf("无", "花生坚果", "牛奶", "鸡蛋", "海鲜", "含麸质"), multi = true)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileIntroCard(
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit
) {
    val answers = remember { mutableStateMapOf<String, MutableSet<String>>() }
    var expanded by remember { mutableStateOf(true) }

    // 颜色全部取自主题，深色模式下不会变成一块亮卡
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.extraColors.brandSoft),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row {
                Column(Modifier.weight(1f)) {
                    Text("先认识一下你？", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = accent)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "告诉我几件小事，之后给建议就不用再问年龄、忌口这些啦。都可以跳过，答案只存在这台手机上。",
                        fontSize = 12.sp, color = muted, lineHeight = 18.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { expanded = !expanded }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text(if (expanded) "收起" else "展开填写（5 个问题）", fontSize = 12.sp, color = accent)
            }
            if (expanded) {
                INTRO_QUESTIONS.forEach { q ->
                    Spacer(Modifier.height(10.dp))
                    Text(q.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        q.options.forEach { opt ->
                            val selected = answers[q.key]?.contains(opt) == true
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val set = answers.getOrPut(q.key) { mutableSetOf() }
                                    if (q.multi) {
                                        if (opt == "无忌口" || opt == "无") {
                                            set.clear(); set += opt
                                        } else {
                                            set.remove("无忌口"); set.remove("无")
                                            if (!set.add(opt)) set.remove(opt)
                                        }
                                    } else {
                                        set.clear(); set += opt
                                    }
                                    answers[q.key] = set
                                },
                                label = { Text(opt, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            onSave(answers.mapValues { (_, v) -> v.joinToString("、") })
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("记下来") }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = onDismiss) { Text("以后再说", color = muted, fontSize = 13.sp) }
                }
            } else {
                TextButton(onClick = onDismiss, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("以后再说", color = muted, fontSize = 12.sp)
                }
            }
        }
    }
}

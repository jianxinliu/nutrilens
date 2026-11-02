package com.nutrilens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ui.theme.CardBorder
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.vm.MemoryAlert

/**
 * 结果页上「根据你的记忆」的提醒卡片。
 * 这些提醒由本地规则算出（记忆 + 当前标签数值/配料），不经过模型，也不做疾病判断。
 */
@Composable
fun MemoryAlertCard(alerts: List<MemoryAlert>) {
    if (alerts.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("根据你的记忆", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            alerts.forEach { a ->
                Row(verticalAlignment = Alignment.Top) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = 8.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(severityColor(a.level))
                    )
                    Column {
                        Text(a.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(a.detail, fontSize = 12.sp, color = Muted, lineHeight = 17.sp)
                    }
                }
            }
        }
    }
}

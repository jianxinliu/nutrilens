package com.nutrilens.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.IconTile
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MemoryAlert

@Composable
private fun alertAccent(tone: StatusTone): Color {
    val e = MaterialTheme.extraColors
    return when (tone) {
        StatusTone.SUCCESS -> e.success
        StatusTone.WARNING -> e.warning
        StatusTone.DANGER -> e.danger
        StatusTone.INFO -> e.info
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * 结果页上「根据你的记忆」的提醒卡片。
 * 这些提醒由本地规则算出（记忆 + 当前标签数值/配料），不经过模型，也不做疾病判断。
 */
@Composable
fun MemoryAlertCard(alerts: List<MemoryAlert>) {
    if (alerts.isEmpty()) return
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Filled.Psychology, size = 30.dp)
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = "根据你的记忆",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            alerts.forEach { a ->
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = Spacing.sm)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(alertAccent(severityTone(a.level)))
                    )
                    Column {
                        Text(
                            text = a.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = a.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

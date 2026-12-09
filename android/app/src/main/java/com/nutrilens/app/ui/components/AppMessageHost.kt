package com.nutrilens.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AppMessage
import com.nutrilens.app.vm.AppMessageTone

/**
 * 全局统一的轻提示：浮在页面之上，不参与布局，出现和消失都不会改变页面结构。
 * 按 tone 区分样式（信息/成功/警告/错误），支持可选操作按钮（如「撤销」）。
 */
@Composable
fun AppMessageHost(message: AppMessage?, onDismiss: () -> Unit) {
    val current = message ?: return
    LaunchedEffect(current.id) {
        kotlinx.coroutines.delay(current.durationMs)
        onDismiss()
    }
    val (container, content, icon) = style(current.tone)
    AnimatedVisibility(
        visible = true,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = container,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)
        ) {
            Row(
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
                Text(
                    current.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val label = current.actionLabel
                val action = current.onAction
                if (!label.isNullOrBlank() && action != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            action()
                        }
                    ) {
                        Text(label, fontWeight = FontWeight.SemiBold, color = content)
                    }
                }
            }
        }
    }
}

private data class MessageStyle(val container: Color, val content: Color, val icon: ImageVector)

@Composable
private fun style(tone: AppMessageTone): MessageStyle = when (tone) {
    AppMessageTone.INFO -> MessageStyle(
        MaterialTheme.extraColors.infoContainer,
        MaterialTheme.extraColors.info,
        Icons.Filled.Info
    )
    // 用主题里的状态色容器，深色模式下同样有足够对比
    AppMessageTone.SUCCESS -> MessageStyle(
        MaterialTheme.extraColors.successContainer,
        MaterialTheme.extraColors.success,
        Icons.Filled.CheckCircle
    )
    AppMessageTone.WARNING -> MessageStyle(
        MaterialTheme.extraColors.warningContainer,
        MaterialTheme.extraColors.warning,
        Icons.Filled.WarningAmber
    )
    AppMessageTone.ERROR -> MessageStyle(
        MaterialTheme.extraColors.dangerContainer,
        MaterialTheme.extraColors.danger,
        Icons.Filled.ErrorOutline
    )
}

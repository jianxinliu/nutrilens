package com.nutrilens.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nutrilens.app.vm.TrustOrigin

/**
 * 结论来源标注：说明这份结果是看图识别、文字解析还是别处来的，统一带「仅供参考」。
 * 来源未知（null）时不渲染任何内容，避免给出没有依据的来源声明。
 */
@Composable
fun TrustBadge(origin: TrustOrigin?, modifier: Modifier = Modifier) {
    if (origin == null) return
    StatusBadge(text = origin.badgeText, tone = StatusTone.INFO, modifier = modifier)
}

/** 纯文字版来源说明，用在卡片内的内联位置。 */
@Composable
fun TrustNote(origin: TrustOrigin?, note: String? = null, modifier: Modifier = Modifier) {
    if (origin == null) return
    Text(
        text = if (note.isNullOrBlank()) origin.badgeText else "${origin.label} · $note · 仅供参考",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

package com.nutrilens.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.components.SettingRow
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.FontSize
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.ThemeMode
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.extraColors

/** 外观设置：界面风格（温润便当/极光玻璃/手账粗野）、主题模式与字体大小，改动即时生效并持久化。 */
@Composable
fun AppearanceScreen(
    themeMode: String,
    fontSize: String,
    visualStyle: String = VisualStyle.BENTO.key,
    syncLauncherIcon: Boolean = true,
    onThemeMode: (String) -> Unit,
    onFontSize: (String) -> Unit,
    onVisualStyle: (String) -> Unit = {},
    onSyncLauncherIcon: (Boolean) -> Unit = {},
    onBack: () -> Unit
) {
    val themeModes = ThemeMode.entries
    val fontSizes = FontSize.entries
    val styles = VisualStyle.entries

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "外观", subtitle = "风格、主题与字体", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
            SectionHeader(title = "界面风格", subtitle = "可与浅色 / 深色模式自由搭配")
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                styles.forEach { st ->
                    val selected = st.key == visualStyle
                    StyleOptionCard(
                        style = st,
                        selected = selected,
                        onClick = { onVisualStyle(st.key) }
                    )
                }
            }
            Spacer(Modifier.height(Spacing.md))
            AppCard(contentPadding = 0.dp) {
                SettingRow(
                    title = "桌面图标跟随风格",
                    subtitle = if (syncLauncherIcon) "切换风格时同步更换桌面图标（回主屏生效）" else "固定使用默认温润便当图标",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = { onSyncLauncherIcon(!syncLauncherIcon) },
                    showChevron = false,
                    trailing = {
                        Switch(
                            checked = syncLauncherIcon,
                            onCheckedChange = onSyncLauncherIcon
                        )
                    }
                )
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader("主题模式")
            SegmentedControl(
                options = themeModes.map { it.label },
                selectedIndex = themeModes.indexOfFirst { it.key == themeMode }.coerceAtLeast(0),
                onSelect = { idx -> onThemeMode(themeModes[idx].key) }
            )

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(title = "字体大小", subtitle = "影响全应用文字")
            SegmentedControl(
                options = fontSizes.map { it.label },
                selectedIndex = fontSizes.indexOfFirst { it.key == fontSize }.coerceAtLeast(0),
                onSelect = { idx -> onFontSize(fontSizes[idx].key) }
            )

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader("实时预览")
            AppCard(accentGradientBorder = true) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "今日分析",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(text = "大体可以", tone = StatusTone.SUCCESS)
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "每 100 毫升含糖 8.6 克，属于中等偏高水平，建议控制饮用频次。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "健康建议仅供参考 · 当前：${VisualStyle.fromKey(visualStyle).label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StyleOptionCard(
    style: VisualStyle,
    selected: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val bgColor = if (selected) MaterialTheme.extraColors.brandSoft else MaterialTheme.colorScheme.surface
    AppCard(
        onClick = onClick,
        containerColor = bgColor,
        border = selected,
        contentPadding = Spacing.md
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StyleSwatch(style)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        style.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (style == VisualStyle.BENTO) {
                        Spacer(Modifier.width(Spacing.xs))
                        Text(
                            "推荐",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    style.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "已选中",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.size(22.dp),
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, borderColor)
                ) {}
            }
        }
    }
}

@Composable
private fun StyleSwatch(style: VisualStyle) {
    when (style) {
        VisualStyle.BENTO -> Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF3A8A64), Color(0xFFE06A38))
                    )
                )
        ) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .size(16.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.72f))
            )
        }
        VisualStyle.AURORA -> Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.sweepGradient(
                        listOf(Color(0xFF1A2E26), Color(0xFF43A376), Color(0xFF2F6D7A), Color(0xFFE87B4C), Color(0xFF1A2E26))
                    )
                )
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(24.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.White.copy(alpha = 0.24f))
            )
        }
        VisualStyle.NEO -> Box(
            Modifier
                .size(44.dp)
                .background(Color(0xFF161412), RoundedCornerShape(10.dp))
                .padding(end = 3.dp, bottom = 3.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(9.dp),
                color = Color(0xFFF8F3E6),
                border = BorderStroke(2.dp, Color(0xFF161412))
            ) {
                Box(Modifier.fillMaxSize().padding(6.dp)) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .background(Color(0xFFF26430), RoundedCornerShape(4.dp))
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(12.dp)
                            .background(Color(0xFF2B8A5B), CircleShape)
                    )
                }
            }
        }
    }
}

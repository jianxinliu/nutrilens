package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.theme.FontSize
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.ThemeMode

/** 外观设置：主题模式（跟随系统/浅色/深色）与字体大小，改动即时生效并持久化。 */
@Composable
fun AppearanceScreen(
    themeMode: String,
    fontSize: String,
    onThemeMode: (String) -> Unit,
    onFontSize: (String) -> Unit,
    onBack: () -> Unit
) {
    val themeModes = ThemeMode.entries
    val fontSizes = FontSize.entries

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "外观", subtitle = "主题与字体", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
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
            SectionHeader("预览")
            AppCard {
                Text("今日分析", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "每 100 毫升含糖 8.6 克，属于中等偏高水平，建议控制饮用频次。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    "健康建议仅供参考",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

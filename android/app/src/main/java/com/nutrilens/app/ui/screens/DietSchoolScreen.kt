package com.nutrilens.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.ScrollProgressBar
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.engine.AdvisorKnowledgeEntry
import com.nutrilens.engine.DietSchoolFit

/**
 * 饮食模式页：列表选择当前偏好，下方展示说明，并可按常吃食物生成一日样例。
 */
@Composable
fun DietSchoolScreen(
    schools: List<AdvisorKnowledgeEntry>,
    selectedId: String,
    focusId: String,
    sample: MainViewModel.DietSchoolSampleState,
    onSelectSchool: (String) -> Unit,
    onFocusSchool: (String) -> Unit,
    onGenerateSample: (String) -> Unit,
    onClearSample: () -> Unit,
    onBack: () -> Unit
) {
    val focus = schools.firstOrNull { it.id == focusId } ?: DietSchoolFit.schoolOrDefault(focusId)

    val scrollState = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = "饮食模式", subtitle = "选一个作为日常对照", onBack = onBack)
        ScrollProgressBar(scrollState = scrollState)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
            SectionHeader("选择模式")
            AppCard(contentPadding = Spacing.xs) {
                schools.forEachIndexed { index, school ->
                    SchoolListRow(
                        title = school.title,
                        summary = school.summary,
                        selected = school.id == selectedId,
                        focused = school.id == focus.id,
                        onClick = {
                            onFocusSchool(school.id)
                            if (school.id != selectedId) onSelectSchool(school.id)
                        }
                    )
                    if (index != schools.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader("模式说明")
            AppCard {
                Text(focus.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(Spacing.sm))
                Text(focus.summary, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (focus.principles.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    Text("怎么做", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    focus.principles.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium) }
                }
                if (focus.whoFits.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    Text("更适合", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    focus.whoFits.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium) }
                }
                if (focus.risks.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    Text("需注意", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                    focus.risks.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium) }
                }
                if (focus.howToPractice.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    Text("落地建议", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    focus.howToPractice.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium) }
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    DietSchoolFit.localizationNote(focus.id),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (focus.evidence.isNotBlank()) {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "证据口径：${focus.evidence}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (focus.sources.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "参考：${focus.sources.joinToString("；")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(Spacing.md))
            // 列表点选即生效，这里只回显状态，不再提供第二个写入入口
            Text(
                "当前饮食页已按「${focus.title}」做对照提醒。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(
                title = "按我常吃的生成一日样例",
                subtitle = "优先用你的常吃食物，并做本土化替换"
            )
            PrimaryButton(
                text = if (sample.loading) "生成中…" else "生成一日样例",
                onClick = { onGenerateSample(focus.id) },
                enabled = !sample.loading
            )
            when {
                sample.loading -> {
                    Spacer(Modifier.height(Spacing.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AuroraThinkingOrb(size = 18.dp)
                        Spacer(Modifier.width(Spacing.sm))
                        Text("正在结合常吃食物生成一日样例…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                sample.error != null && sample.schoolId == focus.id -> {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(sample.error, color = MaterialTheme.colorScheme.error)
                }
                !sample.text.isNullOrBlank() && sample.schoolId == focus.id -> {
                    Spacer(Modifier.height(Spacing.sm))
                    AppCard(accentGradientBorder = true) {
                        Text(sample.text!!, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(Spacing.sm))
                        SecondaryButton(text = "清除样例", onClick = onClearSample)
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            Text(
                "说明：模式对照与样例仅供日常参考，不是疾病诊断或医疗处方。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SchoolListRow(
    title: String,
    summary: String,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Spacer(Modifier.width(Spacing.xs))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (focused || selected) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "当前",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

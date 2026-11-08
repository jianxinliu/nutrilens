package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.engine.AdvisorKnowledgeEntry
import com.nutrilens.engine.DietSchoolFit

/**
 * 饮食流派介绍页：展示本地知识库条目，可切换当前偏好，并按常吃食物生成一日样例。
 */
@OptIn(ExperimentalLayoutApi::class)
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
    val isCurrent = focus.id == selectedId

    Column(Modifier.fillMaxSize()) {
        AppTopBar(title = focus.title, subtitle = "饮食模式说明", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.sm))
            SectionHeader("切换了解")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                schools.forEach { school ->
                    FilterChip(
                        selected = school.id == focus.id,
                        onClick = { onFocusSchool(school.id) },
                        label = { Text(school.title) },
                        colors = FilterChipDefaults.filterChipColors()
                    )
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            AppCard {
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
            if (isCurrent) {
                Text(
                    "当前饮食页已按「${focus.title}」做对照提醒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Button(
                    onClick = { onSelectSchool(focus.id) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("设为当前饮食模式") }
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader(
                title = "按我常吃的生成一日样例",
                subtitle = "优先用你的常吃食物，并做本土化替换"
            )
            OutlinedButton(
                onClick = { onGenerateSample(focus.id) },
                enabled = !sample.loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (sample.loading) "生成中…" else "生成一日样例")
            }
            when {
                sample.loading -> {
                    Spacer(Modifier.height(Spacing.md))
                    CircularProgressIndicator()
                }
                sample.error != null -> {
                    Spacer(Modifier.height(Spacing.sm))
                    Text(sample.error, color = MaterialTheme.colorScheme.error)
                }
                !sample.text.isNullOrBlank() && sample.schoolId == focus.id -> {
                    Spacer(Modifier.height(Spacing.sm))
                    AppCard {
                        Text(sample.text!!, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(Spacing.sm))
                        TextButtonLikeClear(onClearSample)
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
private fun TextButtonLikeClear(onClear: () -> Unit) {
    OutlinedButton(onClick = onClear) { Text("清除样例") }
}

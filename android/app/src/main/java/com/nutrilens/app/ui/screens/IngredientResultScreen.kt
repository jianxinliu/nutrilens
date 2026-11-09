package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.MemoryAlertCard
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.SourceNote
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.IconTile
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MemoryAlert
import com.nutrilens.app.vm.RecognitionSource
import com.nutrilens.engine.Additive
import com.nutrilens.engine.AdditiveRisk
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.IngredientInsights

private fun riskTone(risk: AdditiveRisk): StatusTone = when (risk) {
    AdditiveRisk.LOW -> StatusTone.SUCCESS
    AdditiveRisk.NOTE -> StatusTone.WARNING
    AdditiveRisk.CAUTION -> StatusTone.DANGER
}

private fun riskLabel(risk: AdditiveRisk): String = when (risk) {
    AdditiveRisk.LOW -> "常规使用"
    AdditiveRisk.NOTE -> "需要了解"
    AdditiveRisk.CAUTION -> "特别留意"
}

private fun levelTone(level: String): StatusTone = when (level) {
    "bad" -> StatusTone.DANGER
    "warn" -> StatusTone.WARNING
    "good" -> StatusTone.SUCCESS
    "info" -> StatusTone.INFO
    else -> StatusTone.NEUTRAL
}

private fun flagLabel(level: String): String = when (level) {
    "bad" -> "高"
    "warn" -> "注意"
    "good" -> "好"
    else -> "提示"
}

/** 配料表识别结果页：结论卡 + 配料解读 + 成分清单 + 添加剂列表 + 科普。 */
@Composable
fun IngredientResultScreen(
    analysis: IngredientAnalysis?,
    imagePath: String? = null,
    productTitle: String? = null,
    source: RecognitionSource? = null,
    memoryAlerts: List<MemoryAlert> = emptyList(),
    onBack: () -> Unit,
    onRetake: () -> Unit = {},
    onManualInput: () -> Unit = {},
    onOpenLibrary: () -> Unit,
    onOpenAdditive: (String) -> Unit = {},
    aiConfigured: Boolean = false,
    onOpenAi: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = productTitle?.takeIf { it.isNotBlank() }?.take(24) ?: "配料表分析",
            subtitle = "配料表分析",
            onBack = onBack
        )

        if (analysis == null || !analysis.ok) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmptyState(
                    icon = Icons.Filled.Search,
                    title = "还没有配料表识别结果",
                    subtitle = if (aiConfigured) "请拍摄配料表，或从相册选择照片。"
                    else "AI 还没有配置好，无法看图识别。",
                    action = {
                        Column(
                            modifier = Modifier.width(220.dp),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            PrimaryButton("重新拍照", onRetake, icon = Icons.Filled.PhotoCamera)
                            SecondaryButton("手动输入配料表", onManualInput)
                            if (!aiConfigured) {
                                SecondaryButton("去配置 AI", onOpenSettings, icon = Icons.Filled.Settings)
                            }
                        }
                    }
                )
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.screenH, end = Spacing.screenH, top = Spacing.sm, bottom = Spacing.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap)
        ) {
            if (imagePath != null) item { ScanImagePreview(imagePath) }
            source?.let { src -> item { SourceNote(src) } }

            item { IngredientVerdictCard(analysis, source?.origin) }
            if (memoryAlerts.isNotEmpty()) item { MemoryAlertCard(memoryAlerts) }
            if (analysis.insights.flags.isNotEmpty()) item { JudgeCard(analysis.insights) }
            item { IngredientAiCard(aiConfigured, onOpenAi, onOpenSettings) }
            item { IngredientItemsCard(analysis) }
            item { AdditivesCard(analysis, onOpenLibrary, onOpenAdditive) }
            item { SectionCard("怎么科学看待添加剂") { ScienceNote() } }
        }
    }
}

// ── 语义色辅助 ─────────────────────────────────────────────

@Composable
private fun toneAccent(tone: StatusTone): Color {
    val e = MaterialTheme.extraColors
    return when (tone) {
        StatusTone.SUCCESS -> e.success
        StatusTone.WARNING -> e.warning
        StatusTone.DANGER -> e.danger
        StatusTone.INFO -> e.info
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
private fun toneContainer(tone: StatusTone): Color {
    val e = MaterialTheme.extraColors
    return when (tone) {
        StatusTone.SUCCESS -> e.successContainer
        StatusTone.WARNING -> e.warningContainer
        StatusTone.DANGER -> e.dangerContainer
        StatusTone.INFO -> e.infoContainer
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
}

// ── 通用区块卡 ────────────────────────────────────────────

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    AppCard {
        SectionHeader(title = title)
        content()
    }
}

// ── 结论卡 ────────────────────────────────────────────────

@Composable
private fun IngredientVerdictCard(a: IngredientAnalysis, origin: com.nutrilens.app.vm.TrustOrigin?) {
    val i = a.insights
    val tone = levelTone(i.level)
    AppCard(containerColor = toneContainer(tone), border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = i.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        if (origin != null) {
            com.nutrilens.app.ui.components.TrustBadge(origin)
            Spacer(Modifier.height(Spacing.xs))
        }
        Text(i.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        if (i.allergens.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "致敏物质",
                    style = MaterialTheme.typography.labelLarge,
                    color = toneAccent(StatusTone.DANGER)
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(
                    text = i.allergens.keys.joinToString("、"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

// ── 配料解读 ──────────────────────────────────────────────

@Composable
private fun JudgeCard(i: IngredientInsights) {
    SectionCard("配料解读") {
        i.flags.forEachIndexed { idx, f ->
            if (idx > 0) Spacer(Modifier.height(Spacing.md))
            Row(verticalAlignment = Alignment.Top) {
                StatusBadge(flagLabel(f.level), levelTone(f.level))
                Spacer(Modifier.width(Spacing.sm))
                Column(Modifier.weight(1f)) {
                    Text(f.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(f.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    if (f.source.isNotBlank()) {
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            text = "依据：${f.source}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = "配料按加入量从多到少排列（GB 7718-2011），排位只说明相对多少，具体含量请看营养成分表。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ── AI 入口 ──────────────────────────────────────────────

@Composable
private fun IngredientAiCard(configured: Boolean, onOpen: () -> Unit, onOpenSettings: () -> Unit) {
    val e = MaterialTheme.extraColors
    AppCard(containerColor = e.brandSoft, border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Filled.AutoAwesome)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "AI 配料表解读",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = if (configured)
                        "结合国标与膳食指南，逐项解释主要配料和添加剂。会发送配料文字和标签照片。"
                    else
                        "配置 AI Provider 后，可由 AI 进一步解读配料表；本地判断不受影响。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        if (configured) {
            PrimaryButton("生成 AI 解读", onOpen, icon = Icons.Filled.AutoAwesome)
        } else {
            SecondaryButton("去配置 Provider", onOpenSettings)
        }
    }
}

// ── 成分清单 ──────────────────────────────────────────────

@Composable
private fun IngredientItemsCard(a: IngredientAnalysis) {
    SectionCard("成分清单 · ${a.items.size} 项") {
        if (a.items.isEmpty()) {
            Text(
                text = "未拆出具体成分。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            a.items.forEachIndexed { i, item ->
                if (i > 0) AppDivider()
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp, end = Spacing.sm)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(item.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        if (item.additives.isNotEmpty()) {
                            Text(
                                text = item.additives.joinToString("、") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = toneAccent(StatusTone.WARNING)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── 添加剂列表 ────────────────────────────────────────────

@Composable
private fun AdditivesCard(
    a: IngredientAnalysis,
    onOpenLibrary: () -> Unit,
    onOpenAdditive: (String) -> Unit
) {
    SectionCard("识别到的食品添加剂 · ${a.additives.size} 种") {
        if (a.verdictSummary.isNotBlank()) {
            Text(
                text = a.verdictSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.sm))
        }
        if (a.additives.isEmpty()) {
            Text(
                text = "未识别到本库收录的常见食品添加剂。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            a.additives.forEachIndexed { i, additive ->
                if (i > 0) Spacer(Modifier.height(Spacing.sm))
                AdditiveBrief(additive) { onOpenAdditive(additive.name) }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        SecondaryButton("打开食品添加剂百科", onOpenLibrary)
    }
}

@Composable
private fun AdditiveBrief(a: Additive, onClick: () -> Unit) {
    val tone = riskTone(a.risk)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(Radius.mdShape)
            .background(toneContainer(tone))
            .clickable(onClick = onClick)
            .padding(Spacing.md)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = a.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(Spacing.sm))
                StatusBadge(riskLabel(a.risk), tone)
            }
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = "${a.category} · ${a.function}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (a.commonFoods.isNotEmpty()) {
                Text(
                    text = "常见于：${a.commonFoods.joinToString("、")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = "参考摄入：${a.adi}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (a.safetyNote.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xxs))
                Text(a.safetyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// ── 科普 ─────────────────────────────────────────────────

@Composable
private fun ScienceNote() {
    Text(
        text = "食品添加剂的安全性要结合「是否允许使用、使用范围、实际摄入量、个人情况」一起看，不能抛开剂量谈毒性。\n" +
            "本页只做配料表信息提示，不代表产品有害或不安全；合规使用仍需注意总体饮食和摄入量。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

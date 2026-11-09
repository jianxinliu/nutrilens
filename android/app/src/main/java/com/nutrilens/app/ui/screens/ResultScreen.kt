package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MemoryAlert
import com.nutrilens.app.vm.RecognitionSource
import com.nutrilens.engine.Advisory
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.DailyLimitItem
import com.nutrilens.engine.NutrientRow
import com.nutrilens.engine.RatioCheck

@Composable
fun ResultScreen(
    result: AnalysisResult?,
    imagePath: String? = null,
    productTitle: String? = null,
    source: RecognitionSource? = null,
    memoryAlerts: List<MemoryAlert> = emptyList(),
    onBack: () -> Unit,
    onRetake: () -> Unit = {},
    onManualInput: () -> Unit = {},
    aiConfigured: Boolean,
    onOpenAi: () -> Unit,
    onOpenSettings: () -> Unit
) {
    // 原始营养数值默认收起，避免一屏堆满数字
    var showDetails by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(
            title = productTitle?.takeIf { it.isNotBlank() }?.take(24) ?: "分析结果",
            subtitle = "营养成分分析",
            onBack = onBack
        )

        if (result == null || !result.ok) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                EmptyState(
                    icon = Icons.Filled.Search,
                    title = "未能识别到营养成分信息",
                    subtitle = if (aiConfigured) "请重拍，或从相册选一张更清晰的照片。"
                    else "AI 还没有配置好，无法看图识别。",
                    action = {
                        Column(
                            modifier = Modifier.width(220.dp),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            PrimaryButton("重新拍照", onRetake, icon = Icons.Filled.PhotoCamera)
                            SecondaryButton("手动输入标签文字", onManualInput)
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
            item { VerdictCard(result, source?.origin) }
            item { FocusPointsCard(result) }

            if (memoryAlerts.isNotEmpty()) item { MemoryAlertCard(memoryAlerts) }

            if (imagePath != null) item { ScanImagePreview(imagePath) }
            source?.let { src -> item { SourceNote(src) } }

            item { AiEntryCard(configured = aiConfigured, onOpen = onOpenAi, onOpenSettings = onOpenSettings) }

            if (result.parseWarnings.isNotEmpty()) {
                item { ParseWarningsCard(result.parseWarnings) }
            }

            if (result.ratioChecks.isNotEmpty()) {
                item { SectionCard("供能比分析") { EnergyBlock(result.ratioChecks) } }
            }

            if (result.warnings.isNotEmpty()) {
                item { SectionCard("风险提示") { WarningsBlock(result.warnings) } }
            }

            // 结论与风险已经在上方说清；原始数值属于证据层，默认收起，需要时再展开
            item {
                TextButton(onClick = { showDetails = !showDetails }) {
                    Text(
                        if (showDetails) "收起营养数据" else
                            "查看完整营养数据（${result.nutrientRows.size} 项）",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (showDetails) {
                item { SectionCard("每日建议上限") { DailyLimitBlock(result) } }
                item { SectionCard("营养成分（每100g）") { NutrientTable(result.nutrientRows) } }
            }

            item { SectionCard("给您的建议") { SuggestionsBlock(result.suggestions) } }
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

@Composable
private fun toneOn(tone: StatusTone): Color {
    val e = MaterialTheme.extraColors
    return when (tone) {
        StatusTone.SUCCESS -> e.onSuccess
        StatusTone.WARNING -> e.onWarning
        StatusTone.DANGER -> e.onDanger
        StatusTone.INFO -> e.onInfo
        StatusTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

// ── 结论卡 ────────────────────────────────────────────────

@Composable
private fun VerdictCard(result: AnalysisResult, origin: com.nutrilens.app.vm.TrustOrigin?) {
    val tone = severityTone(result.verdict.level)
    val accent = toneAccent(tone)
    val levelText = when (result.verdict.level) {
        "good" -> "优"; "warn" -> "中"; "bad" -> "差"; else -> "—"
    }
    AppCard(containerColor = toneContainer(tone), border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(64.dp).clip(CircleShape).background(accent),
                contentAlignment = Alignment.Center
            ) {
                Text(levelText, style = MaterialTheme.typography.headlineMedium, color = toneOn(tone))
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = result.verdict.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = result.verdict.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    com.nutrilens.app.ui.components.TrustBadge(origin)
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "基准：${result.basisLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FocusPointsCard(result: AnalysisResult) {
    val items = listOf(
        result.warnings.firstOrNull()?.let { "${it.name}：${it.msg}" },
        result.nutrientRows.firstOrNull { it.key == "sugar" || it.key == "salt" || it.key == "fat" }?.let {
            "重点数据：${it.name} ${it.per100}${it.unit}"
        },
        if (result.ratioChecks.isNotEmpty()) {
            val ratio = result.ratioChecks.first()
            "供能比：${ratio.label} ${ratio.percent.toInt()}%"
        } else null
    ).filterNotNull().take(3)

    AppCard {
        SectionHeader(title = "重点关注")
        if (items.isEmpty()) {
            Text(
                "本次识别结果较稳定，继续查看详细数据即可。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items.forEach { item ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)
                                .padding(top = 4.dp)
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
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

// ── AI 入口 ──────────────────────────────────────────────

@Composable
private fun AiEntryCard(configured: Boolean, onOpen: () -> Unit, onOpenSettings: () -> Unit) {
    val e = MaterialTheme.extraColors
    AppCard(containerColor = e.brandSoft, border = false) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Filled.AutoAwesome)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "AI 健康解读",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(Spacing.xxs))
                Text(
                    text = if (configured)
                        "结合本地分析与膳食指南，解读营养特点与食用建议。会发送营养数据、标签文字和照片。"
                    else
                        "配置 AI Provider 后，可由 AI 结合膳食指南进一步解读。",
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

@Composable
private fun ParseWarningsCard(list: List<String>) {
    val e = MaterialTheme.extraColors
    AppCard(containerColor = e.warningContainer, border = false) {
        Text("解析提示", style = MaterialTheme.typography.titleSmall, color = e.onWarningContainer)
        Spacer(Modifier.height(Spacing.xs))
        list.forEach {
            Text("· $it", style = MaterialTheme.typography.bodySmall, color = e.onWarningContainer)
        }
    }
}

// ── 供能比 ────────────────────────────────────────────────

@Composable
private fun EnergyBlock(checks: List<RatioCheck>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        checks.forEach { c ->
            val accent = toneAccent(severityTone(c.severity))
            Column {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = c.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "%.1f%%".format(c.percent),
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                RatioBar(percent = c.percent, color = accent)
                Spacer(Modifier.height(Spacing.xs))
                Text(c.msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RatioBar(percent: Double, color: Color) {
    val frac = (percent / 100.0).coerceIn(0.0, 1.0).toFloat()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(Radius.pillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(frac)
                .height(8.dp)
                .clip(Radius.pillShape)
                .background(color)
        )
    }
}

// ── 风险提示 ──────────────────────────────────────────────

@Composable
private fun WarningsBlock(list: List<Advisory>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        list.forEach { w ->
            val accent = toneAccent(severityTone(w.severity))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(Spacing.sm))
                Text(w.msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// ── 每日建议上限 ──────────────────────────────────────────

@Composable
private fun DailyLimitBlock(result: AnalysisResult) {
    val dl = result.dailyLimit
    val binding = dl.binding
    Column {
        if (binding != null) {
            val e = MaterialTheme.extraColors
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Radius.mdShape)
                    .background(e.brandSoft)
                    .padding(Spacing.md)
            ) {
                Column {
                    Text(
                        text = "主要限制 · ${binding.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    val servings = dl.maxServings
                    val servingSize = dl.servingSize
                    val extraText = if (servings != null && servingSize != null)
                        "（约 %.1f 份，每份 %dg）".format(servings, servingSize.toInt()) else ""
                    Text(
                        text = "以本商品为当天唯一来源，每天建议不超过约 %dg%s".format(binding.maxGrams.toInt(), extraText),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = binding.advice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.xs)
                    )
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }
        dl.items.forEachIndexed { i, item ->
            if (i > 0) AppDivider()
            DailyLimitRow(item)
        }
    }
}

@Composable
private fun DailyLimitRow(item: DailyLimitItem) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(item.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = "≤ ${item.maxGrams.toInt()}g",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

// ── 营养成分表 ────────────────────────────────────────────

@Composable
private fun NutrientTable(rows: List<NutrientRow>) {
    val hasClaim = rows.any { it.claim != null }
    Column {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm)) {
            TableHeader("项目", Modifier.weight(1.4f), TextAlign.Start)
            TableHeader("每100g", Modifier.weight(1f), TextAlign.End)
            TableHeader("NRV%", Modifier.weight(0.8f), TextAlign.End)
            if (hasClaim) TableHeader("声称", Modifier.weight(1.2f), TextAlign.Start)
        }
        AppDivider()
        rows.forEachIndexed { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (index % 2 == 1) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent
                    )
                    .padding(vertical = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = row.name,
                    modifier = Modifier.weight(1.4f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${fmtNum(row.per100)}${row.unit}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End
                )
                Text(
                    text = row.nrvPercent?.let { "${fmtNum(it)}%" } ?: "-",
                    modifier = Modifier.weight(0.8f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End
                )
                if (hasClaim) {
                    Box(modifier = Modifier.weight(1.2f)) {
                        row.claim?.let { StatusBadge(it.label, severityTone(it.severity)) }
                    }
                }
            }
            if (index != rows.lastIndex) AppDivider()
        }
    }
}

@Composable
private fun TableHeader(text: String, modifier: Modifier, align: TextAlign) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1
    )
}

// ── 建议 ─────────────────────────────────────────────────

@Composable
private fun SuggestionsBlock(list: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        list.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "${i + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.width(Spacing.xl)
                )
                Text(s, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

private fun fmtNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(v)

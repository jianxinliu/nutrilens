package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppDivider
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.EditorialSearchBar
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.engine.Additive
import com.nutrilens.engine.AdditiveLibrary
import com.nutrilens.engine.AdditiveRisk

private fun riskTone(risk: AdditiveRisk): StatusTone = when (risk) {
    AdditiveRisk.LOW -> StatusTone.SUCCESS
    AdditiveRisk.NOTE -> StatusTone.WARNING
    AdditiveRisk.CAUTION -> StatusTone.DANGER
}

private fun riskLabel(risk: AdditiveRisk): String = when (risk) {
    AdditiveRisk.LOW -> "常规使用"
    AdditiveRisk.NOTE -> "需了解"
    AdditiveRisk.CAUTION -> "特别留意"
}

/** 常用食品添加剂查询百科：可按名称/别名/INS 编号/食品类别搜索。 */
@Composable
fun AdditiveLibraryScreen(
    onBack: () -> Unit,
    /** 从识别结果点进来时预填并尽量展开对应条目。 */
    initialQuery: String? = null
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery.orEmpty()) }
    var riskFilter by remember(initialQuery) { mutableStateOf<AdditiveRisk?>(null) }
    val initialHit = remember(initialQuery) {
        initialQuery?.trim()?.takeIf { it.isNotEmpty() }?.let { q ->
            AdditiveLibrary.search(q).firstOrNull {
                it.name.equals(q, ignoreCase = true) || it.aliases.any { a -> a.equals(q, ignoreCase = true) }
            } ?: AdditiveLibrary.search(q).firstOrNull()
        }
    }
    var expandedId by remember(initialQuery) { mutableStateOf(initialHit?.id) }
    val results = remember(query, riskFilter) {
        AdditiveLibrary.search(query).filter { riskFilter == null || it.risk == riskFilter }
    }

    // 键盘弹出时按 IME 高度留白，搜索结果不会被输入法挡住
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        AppTopBar(
            title = "添加剂百科",
            subtitle = "查常见配料与参考摄入量",
            onBack = onBack
        )

        EditorialSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = "搜名称、别名或 INS 编号",
            modifier = Modifier.padding(horizontal = Spacing.screenH)
        )
        Spacer(Modifier.height(Spacing.sm))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Spacing.screenH),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            item {
                RiskFilterChip(
                    label = "全部",
                    selected = riskFilter == null,
                    onClick = { riskFilter = null }
                )
            }
            items(AdditiveRisk.entries) { risk ->
                RiskFilterChip(
                    label = riskLabel(risk),
                    selected = riskFilter == risk,
                    onClick = { riskFilter = if (riskFilter == risk) null else risk }
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            item {
                EditorialNoteCard {
                    Text(
                        "阅读提示",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "食品添加剂不能抛开剂量谈毒性。「允许使用」不等于可以无限吃，重点看产品是否正规、配料表整体结构与你的饮食总量。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            item {
                Text(
                    "共 ${results.size} 条",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(results, key = { it.id }) { additive ->
                AdditiveRow(
                    additive = additive,
                    expanded = expandedId == additive.id,
                    onClick = { expandedId = if (expandedId == additive.id) null else additive.id }
                )
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}

@Composable
private fun RiskFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    )
}

@Composable
private fun AdditiveRow(additive: Additive, expanded: Boolean, onClick: () -> Unit) {
    AppCard(onClick = onClick, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                additive.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(Spacing.sm))
            StatusBadge(text = riskLabel(additive.risk), tone = riskTone(additive.risk))
            Spacer(Modifier.weight(1f))
            Text(
                if (expanded) "收起" else "详情",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "${additive.category} · ${additive.function}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (additive.commonFoods.isNotEmpty()) {
            Text(
                "常见于：${additive.commonFoods.joinToString("、")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.sm))
            DetailLine("别名", additive.aliases.joinToString("、").ifBlank { "—" })
            DetailLine("编号", additive.ins.ifBlank { "—" })
            DetailLine("参考摄入量", additive.adi)
            if (additive.useNote.isNotBlank()) DetailLine("使用说明", additive.useNote)
            if (additive.safetyNote.isNotBlank()) DetailLine("安全提示", additive.safetyNote)
            if (additive.sensitiveGroups.isNotEmpty()) {
                DetailLine("需要留意", additive.sensitiveGroups.joinToString("、"), warn = true)
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "依据：${additive.sources.joinToString("；")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, warn: Boolean = false) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(
            "$label：",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = if (warn) MaterialTheme.extraColors.warmAccent else MaterialTheme.colorScheme.onSurface
        )
    }
}

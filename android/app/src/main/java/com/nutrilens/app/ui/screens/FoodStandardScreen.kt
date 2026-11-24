package com.nutrilens.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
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
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.engine.FoodStandard
import com.nutrilens.engine.FoodStandardLibrary

private fun kindTone(kind: String): StatusTone = when {
    kind.startsWith("强制") -> StatusTone.INFO
    kind.startsWith("推荐") -> StatusTone.SUCCESS
    else -> StatusTone.NEUTRAL
}

/**
 * 食品标准百科：按标准号、名称或品类查询。
 * [initialCode] 非空时（从扫描结果点进来）直接展开对应条目。
 * 本地搜不到时可 [onLookupMissing] 联网补充；[lookupLoading]/[lookupHint] 显示进度。
 */
@Composable
fun FoodStandardScreen(
    onBack: () -> Unit,
    initialCode: String? = null,
    extrasVersion: Int = 0,
    lookupLoading: Boolean = false,
    lookupHint: String? = null,
    onLookupMissing: ((String) -> Unit)? = null
) {
    val initial = remember(initialCode, extrasVersion) { initialCode?.let { FoodStandardLibrary.byCode(it) } }
    // 未知标准号也要填进搜索框，避免补库时下面还铺整库无关条目
    var query by remember(initialCode) { mutableStateOf(initial?.code ?: initialCode.orEmpty()) }
    var expandedCode by remember(initialCode, extrasVersion) {
        mutableStateOf(initial?.code ?: FoodStandardLibrary.byCode(initialCode.orEmpty())?.code)
    }
    var category by remember(initialCode) {
        mutableStateOf(initial?.let { FoodStandardLibrary.browseCategory(it) } ?: "全部")
    }
    val searching = query.isNotBlank() || lookupLoading
    val sections = remember(query, category, extrasVersion, lookupLoading) {
        if (!searching) {
            FoodStandardLibrary.browseCategories.drop(1)
                .filter { category == "全部" || it == category }
                .map { it to FoodStandardLibrary.byCategory(it) }
                .filter { it.second.isNotEmpty() }
        } else {
            val q = query.trim()
            val base = FoodStandardLibrary.byCategory(category)
            val hits = if (q.isBlank()) emptyList() else FoodStandardLibrary.search(q, limit = 200).filter { it in base }
            listOf("搜索结果" to hits)
        }
    }
    val results = sections.flatMap { it.second }
    val enterprise = remember(initialCode) { initialCode?.let { FoodStandardLibrary.enterpriseNote(it) } }
    androidx.compose.runtime.LaunchedEffect(extrasVersion, initialCode) {
        if (!initialCode.isNullOrBlank()) {
            FoodStandardLibrary.byCode(initialCode)?.code?.let { expandedCode = it; query = it }
        }
    }
    // 联网补库会产生费用，只在用户明确点击时发起，输入过程中不自动调用

    // 键盘弹出时按 IME 高度留白，搜索结果不会被输入法挡住
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        AppTopBar(
            title = "食品标准百科",
            subtitle = "看懂包装上的国标与行标",
            onBack = onBack
        )

        EditorialSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = "搜标准号、名称或品类",
            modifier = Modifier.padding(horizontal = Spacing.screenH)
        )
        Spacer(Modifier.height(Spacing.sm))

        // 搜索/补库时不展示品类筛选，避免误以为还在浏览整库
        if (!searching) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = Spacing.screenH),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                items(FoodStandardLibrary.browseCategories) { cat ->
                    val selected = category == cat
                    FilterChip(
                        selected = selected,
                        onClick = { category = cat; expandedCode = null },
                        label = { Text(cat) },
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
            }
            Spacer(Modifier.height(Spacing.sm))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (!searching) {
                item {
                    EditorialNoteCard {
                        Text(
                            "标准说明",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            enterprise ?: "对照包装上的标准号查看要求。GB 强制，GB/T 推荐；条款以标准原文为准。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (lookupLoading || lookupHint != null) {
                item {
                    EditorialNoteCard(containerColor = MaterialTheme.extraColors.warmContainer.copy(alpha = 0.5f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            if (lookupLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            Text(
                                lookupHint ?: "正在联网查询…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (!lookupLoading) {
                item {
                    Text(
                        if (searching) "匹配 ${results.size} 条" else "共 ${results.size} 条",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (lookupLoading && results.isEmpty()) {
                // 补库中：只显示 Loading，不铺整库、不显示空态按钮
            } else if (results.isEmpty() && query.isNotBlank()) {
                item {
                    AppCard {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text(
                                "本地没有「${query.trim()}」。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (onLookupMissing != null) {
                                SecondaryButton(
                                    text = "用 AI 联网补充",
                                    onClick = { onLookupMissing(query.trim()) },
                                    icon = Icons.Filled.AutoAwesome
                                )
                                Text(
                                    "会调用你配置的 AI 服务商，可能产生费用。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    "换个关键词，或清空后再按品类浏览。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else if (results.isEmpty() && query.isBlank() && !lookupLoading) {
                item {
                    Text(
                        "没有匹配的标准。换个关键词，或点「全部」看看。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!(lookupLoading && results.isEmpty())) {
                sections.forEach { (title, list) ->
                    if (!searching) {
                        item(key = "header-$title") {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = Spacing.sm)
                            )
                        }
                    }
                    items(list, key = { it.code }) { std ->
                        StandardRow(
                            std = std,
                            expanded = expandedCode == std.code,
                            onClick = { expandedCode = if (expandedCode == std.code) null else std.code },
                            onOpenRelated = { code -> query = code; expandedCode = FoodStandardLibrary.byCode(code)?.code }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}

@Composable
private fun StandardRow(std: FoodStandard, expanded: Boolean, onClick: () -> Unit, onOpenRelated: (String) -> Unit) {
    AppCard(onClick = onClick, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(std.fullCode, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.width(Spacing.sm))
            StatusBadge(text = std.kind.removeSuffix("国家标准").ifBlank { std.kind }, tone = kindTone(std.kind))
            if (FoodStandardLibrary.isExtra(std.code)) {
                Spacer(Modifier.width(Spacing.xs))
                StatusBadge(text = "AI 补充", tone = StatusTone.NEUTRAL)
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (expanded) "收起" else "详情",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(std.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "${FoodStandardLibrary.browseCategory(std)} · ${std.scope}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 2
        )
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            if (std.keyPoints.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                Text("关键要求", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                std.keyPoints.forEach {
                    Text("· $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (std.grades.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                StdLine("等级/分类", std.grades)
            }
            if (std.howToPick.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                StdLine("怎么挑", std.howToPick)
            }
            if (std.related.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Row {
                    Text("相关：", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    std.related.forEach { code ->
                        val known = FoodStandardLibrary.byCode(code) != null
                        Text(
                            code,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (known) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = Spacing.sm)
                                .then(if (known) Modifier.clickable { onOpenRelated(code) } else Modifier)
                        )
                    }
                }
            }
            if (std.pending.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text("待核对：${std.pending}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extraColors.warmAccent)
            }
            if (std.sources.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "依据：${std.sources.joinToString("；")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StdLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

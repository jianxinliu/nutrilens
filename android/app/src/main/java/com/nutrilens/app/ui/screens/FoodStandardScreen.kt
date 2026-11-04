package com.nutrilens.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.theme.Radius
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
    var query by remember(initialCode) { mutableStateOf(initial?.code ?: "") }
    var expandedCode by remember(initialCode, extrasVersion) { mutableStateOf(initial?.code ?: FoodStandardLibrary.byCode(initialCode.orEmpty())?.code) }
    var category by remember(initialCode) {
        mutableStateOf(initial?.let { FoodStandardLibrary.browseCategory(it) } ?: "全部")
    }
    // 补充入库后 extrasVersion 变化，重新搜
    val sections = remember(query, category, extrasVersion) {
        if (query.isBlank()) {
            FoodStandardLibrary.browseCategories.drop(1)
                .filter { category == "全部" || it == category }
                .map { it to FoodStandardLibrary.byCategory(it) }
                .filter { it.second.isNotEmpty() }
        } else {
            val base = FoodStandardLibrary.byCategory(category)
            val hits = FoodStandardLibrary.search(query.trim(), limit = 200).filter { it in base }
            listOf("搜索结果" to hits)
        }
    }
    val results = sections.flatMap { it.second }
    val enterprise = remember(initialCode) { initialCode?.let { FoodStandardLibrary.enterpriseNote(it) } }
    // 从结果页点进来且库里刚补上时，自动展开
    androidx.compose.runtime.LaunchedEffect(extrasVersion, initialCode) {
        if (!initialCode.isNullOrBlank()) {
            FoodStandardLibrary.byCode(initialCode)?.code?.let { expandedCode = it; query = it }
        }
    }
    // 空搜自动联网补：同一关键词只自动触发一次；换词可再查
    var autoTriedFor by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(query, results.size, lookupLoading) {
        val q = query.trim()
        if (onLookupMissing != null && q.length >= 2 && results.isEmpty() && !lookupLoading && autoTriedFor != q) {
            kotlinx.coroutines.delay(600)
            if (query.trim() == q && FoodStandardLibrary.search(q, limit = 1).isEmpty()) {
                autoTriedFor = q
                onLookupMissing(q)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AppTopBar(title = "食品标准百科", onBack = onBack)

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenH),
            placeholder = { Text("搜标准号、名称或品类") },
            singleLine = true,
            shape = Radius.mdShape,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "清除", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            )
        )
        Spacer(Modifier.height(Spacing.md))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.screenH),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            items(FoodStandardLibrary.browseCategories) { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = { category = cat; expandedCode = null },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            item {
                AppCard(containerColor = MaterialTheme.extraColors.infoContainer, border = false) {
                    Text(
                        enterprise
                            ?: "先按品类找，再对照包装上的标准号。GB 是强制性国家标准，GB/T 是推荐性国家标准；同一类食品常有多个标准或等级，选购时看清写的是哪一个。\n\n版本号已对照公开目录核对（截至 2026-09）；条款与限值未取得标准全文，按公开资料整理，具体以标准原文为准。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (initialCode != null && initial == null && enterprise == null) {
                item {
                    Text(
                        "库里暂时没有「$initialCode」，可以按品类找同类标准，或在咨询里问 AI。",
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
            if (lookupHint != null || lookupLoading) {
                item {
                    Text(
                        lookupHint ?: "正在联网查询…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (results.isEmpty() && query.isNotBlank() && !lookupLoading) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(
                            "本地没有「${query.trim()}」。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (onLookupMissing != null) {
                            Text(
                                "用 AI 联网补充 ›",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onLookupMissing(query.trim()) }
                            )
                        } else {
                            Text(
                                "换个关键词，或点「全部」看看。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (results.isEmpty() && query.isBlank()) {
                item {
                    Text(
                        "没有匹配的标准。换个关键词，或点「全部」看看。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            sections.forEach { (title, list) ->
                if (query.isBlank()) {
                    item(key = "header-$title") {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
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
            if (com.nutrilens.engine.FoodStandardLibrary.isExtra(std.code)) {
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
            if (std.keyPoints.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                Text("关键要求", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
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
                Text("待核对：${std.pending}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.extraColors.warning)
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
    Column(Modifier.padding(vertical = 1.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

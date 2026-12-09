package com.nutrilens.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.nutrilens.engine.AdvisorKnowledgeLibrary
import com.nutrilens.engine.AdvisorKnowledgeEntry
import com.nutrilens.engine.GlycemicAdvice
import com.nutrilens.engine.GlycemicFood
import com.nutrilens.engine.GlycemicGrade
import com.nutrilens.engine.GlycemicIndex

private fun gradeTone(grade: GlycemicGrade): StatusTone = when (grade) {
    GlycemicGrade.LOW -> StatusTone.SUCCESS
    GlycemicGrade.MEDIUM -> StatusTone.WARNING
    GlycemicGrade.HIGH -> StatusTone.DANGER
}

/**
 * 常见食物升糖指数（GI）查询。
 *
 * 数据是引擎里的本地静态表，只做「同类替换」的比较参考：不联网、不调用模型，
 * 也不把 GI 当成个人血糖预测。点开单条看这类食物怎么换、怎么搭。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlycemicIndexScreen(
    onBack: () -> Unit,
    extrasVersion: Int = 0,
    lookupLoading: Boolean = false,
    lookupHint: String? = null,
    onLookupMissing: ((String) -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf<GlycemicGrade?>(null) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    val results = remember(query, grade, extrasVersion) {
        GlycemicIndex.search(query).filter { grade == null || it.grade == grade }
    }
    // 空搜索时按品类分组浏览（标题吸顶）；一旦搜索或筛选就拉平，避免结果分散在多个分组里。
    val grouped = query.isBlank() && grade == null

    Column(Modifier.fillMaxSize().imePadding()) {
        AppTopBar(
            title = "食物升糖指数",
            subtitle = "常见食物的 GI 参考值",
            onBack = onBack
        )
        EditorialSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = "搜食物名，如 米饭、苹果、牛奶",
            modifier = Modifier.padding(horizontal = Spacing.screenH)
        )
        Spacer(Modifier.height(Spacing.sm))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = Spacing.screenH),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            item {
                GradeChip(
                    label = "全部",
                    selected = grade == null,
                    onClick = { grade = null }
                )
            }
            GlycemicGrade.entries.forEach { g ->
                item {
                    GradeChip(
                        label = "${g.label} ${g.range}",
                        selected = grade == g,
                        onClick = { grade = if (grade == g) null else g }
                    )
                }
            }
        }

        KnowledgeCard(modifier = Modifier.padding(horizontal = Spacing.screenH, vertical = Spacing.sm))

        // 列表单独限高滚动：知识卡与筛选条固定在顶部，长列表不会把常用入口顶走
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.screenH),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            contentPadding = PaddingValues(bottom = Spacing.xxxl)
        ) {
            if (!grouped) {
                item {
                    Text(
                        if (results.isEmpty()) "没有匹配的食物" else "匹配 ${results.size} 条 · 点开看怎么换",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                item { GradeNoteCard() }
            }

            if (lookupLoading || lookupHint != null) {
                item {
                    EditorialNoteCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                        ) {
                            if (lookupLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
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

            if (lookupLoading && results.isEmpty()) {
                // 补查中：只显示进度，不显示空态
            } else if (results.isEmpty()) {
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
                                    "只采信公开权威来源，查到会写入本地并标「AI 补充」；会调用你配置的 AI 服务商，可能产生费用。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    "换个叫法试试，或清空关键词看全部。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else if (grouped) {
                GlycemicIndex.categories.forEach { category ->
                    val list = GlycemicIndex.byCategory(category)
                    if (list.isNotEmpty()) {
                        val headerKey = "header-$category"
                        stickyHeader(key = headerKey) { CategoryHeader(category) }
                        items(list, key = { it.id }) { food ->
                            GlycemicRow(
                                food = food,
                                expanded = expandedId == food.id,
                                onToggle = { expandedId = if (expandedId == food.id) null else food.id }
                            )
                        }
                    }
                }
            } else {
                items(results, key = { it.id }) { food ->
                    GlycemicRow(
                        food = food,
                        expanded = expandedId == food.id,
                        onToggle = { expandedId = if (expandedId == food.id) null else food.id }
                    )
                }
            }

            item { UsageCard() }
            item { SourceCard() }
        }
    }
}

@Composable
private fun CategoryHeader(category: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
            .padding(top = Spacing.sm, bottom = Spacing.xxs)
    ) {
        Text(
            category,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun GradeChip(label: String, selected: Boolean, onClick: () -> Unit) {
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
private fun GradeNoteCard() {
    EditorialNoteCard(contentPadding = Spacing.md) {
        Text(
            "低 ≤55 · 中 55–70 · 高 >70（70 属中）。同种食物因品种、做法不同会有差异，数值只作参考。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GlycemicRow(food: GlycemicFood, expanded: Boolean, onToggle: () -> Unit) {
    AppCard(onClick = onToggle, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    food.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (food.source.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "AI 补充",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(Modifier.width(Spacing.md))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "GI ${GlycemicIndex.formatGi(food.gi)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(Spacing.xxs))
                StatusBadge(text = food.grade.label, tone = gradeTone(food.grade))
            }
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = Spacing.xs)
                    .size(18.dp)
                    .rotate(if (expanded) 180f else 0f)
            )
        }
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            AppDivider()
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "怎么换：${GlycemicAdvice.swap(food)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (food.note.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    food.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (food.source.isNotBlank()) {
                Spacer(Modifier.height(Spacing.xs))
                // 来源只作可追溯的脚注：单行、低对比，不跟正文抢注意力。
                Text(
                    "来源：${food.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun UsageCard() {
    EditorialNoteCard(contentPadding = Spacing.md) {
        Text(
            "· 同类替换比记数字有用：白米饭换一部分糙米或杂豆，白面包换全麦\n" +
                "· 一餐里有蛋白质和蔬菜更稳；低 GI 吃多了血糖照样升，别忽略热量",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SourceCard() {
    AppCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, elevated = false) {
        Text(
            "数据：${GlycemicIndex.SOURCE_TABLE}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Text(
            "分级：${GlycemicIndex.SOURCE_STANDARD}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Spacing.xs))
        AppDivider()
        Spacer(Modifier.height(Spacing.xs))
        Text(
            GlycemicIndex.DISCLAIMER,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val GI_KNOWLEDGE_IDS = listOf("glycemic_index_basics", "glycemic_load", "blood_sugar_diet")

/** 升糖/血糖相关的常识，直接复用顾问知识库条目，避免页面与咨询两套说法。 */
@Composable
private fun KnowledgeCard(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val entries: List<AdvisorKnowledgeEntry> = remember {
        GI_KNOWLEDGE_IDS.mapNotNull { AdvisorKnowledgeLibrary.byId(it) }
    }
    AppCard(modifier = modifier, onClick = { open = !open }, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "升糖与血糖常识",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (open) "GI、份量，以及血糖偏高时怎么吃" else "GI 是什么、份量怎么算、血糖偏高怎么吃",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = Spacing.xs)
                    .size(18.dp)
                    .rotate(if (open) 180f else 0f)
            )
        }
        if (open) {
            entries.forEach { entry ->
                Spacer(Modifier.height(Spacing.sm))
                AppDivider()
                Spacer(Modifier.height(Spacing.sm))
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    entry.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                entry.principles.take(3).forEach { line ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "· $line",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "以上为公开资料摘要，个体情况请遵医嘱。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

package com.nutrilens.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.MiniJson
import com.nutrilens.app.ui.theme.Spacing

/**
 * 咨询回答里的富文本块：小对比表、可折叠的来源引用、内联徽章。
 *
 * 为什么用自定义标签：渲染层会先 stripHtml 清掉 HTML 标签，Markdown 表格在移动端又不好读，
 * 所以沿用 <chart> 的做法，用 <table>/<sources>/<badge> 自定义标签承载结构化数据，
 * 由这里解析成 Compose 组件。数据只来自本机记录/工具/用户，不联网。
 */

internal data class TableSpec(
    val title: String?,
    val columns: List<String>,
    val rows: List<List<String>>
)

internal object TableSpecParser {
    private const val MAX_COLUMNS = 4
    private const val MAX_ROWS = 8

    fun parse(json: String): TableSpec? {
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? Map<*, *> ?: return null
        val columns = (root["columns"] as? List<*>)?.map { text(it) }.orEmpty()
            .filter { it.isNotBlank() }
            .take(MAX_COLUMNS)
        if (columns.isEmpty()) return null
        val rawRows = root["rows"] as? List<*> ?: return null
        val rows = rawRows.asSequence()
            .mapNotNull { it as? List<*> }
            .map { row -> List(columns.size) { i -> text(row.getOrNull(i)) } }
            .take(MAX_ROWS)
            .toList()
        if (rows.isEmpty()) return null
        val title = (root["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return TableSpec(title, columns, rows)
    }

    private fun text(value: Any?): String = when (value) {
        null -> ""
        is String -> value.trim()
        is Double -> if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
        else -> value.toString()
    }
}

internal data class SourceItem(val title: String, val url: String)

internal object SourcesParser {
    private const val MAX = 4

    fun parse(json: String): List<SourceItem> {
        val root = runCatching { MiniJson.parse(json) }.getOrNull() as? List<*> ?: return emptyList()
        return root.asSequence().mapNotNull { item ->
            when (item) {
                is Map<*, *> -> {
                    val url = (item["url"] as? String)?.trim().orEmpty()
                    if (!isHttp(url)) null else SourceItem(
                        (item["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: hostOf(url),
                        url
                    )
                }
                is String -> {
                    val parts = item.split("|", limit = 2)
                    val url = parts.last().trim()
                    if (!isHttp(url)) null else SourceItem(
                        parts.first().trim().takeIf { it.isNotEmpty() && parts.size == 2 } ?: hostOf(url),
                        url
                    )
                }
                else -> null
            }
        }.take(MAX).toList()
    }

    private fun isHttp(url: String) = url.startsWith("http://") || url.startsWith("https://")

    private fun hostOf(url: String): String =
        url.substringAfter("://").substringBefore("/").removePrefix("www.")
}

@Composable
internal fun TableBlock(spec: TableSpec, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier.fillMaxWidth()) {
        if (spec.title != null) {
            Text(
                spec.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(Spacing.sm))
        }
        TableRow(spec.columns, header = true)
        spec.rows.forEach { row ->
            AppDivider()
            TableRow(row, header = false)
        }
    }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        cells.forEach { cell ->
            Text(
                cell,
                modifier = Modifier.weight(1f),
                style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
                fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal,
                color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
internal fun SourcesBlock(items: List<SourceItem>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    Column(modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(0.dp)) {
            Text(
                if (expanded) "收起参考来源" else "参考来源（${items.size}）",
                style = MaterialTheme.typography.labelMedium
            )
        }
        if (expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                items.forEach { item ->
                    Text(
                        "· ${item.title}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { runCatching { uriHandler.openUri(item.url) } }
                            .padding(vertical = Spacing.xxs)
                    )
                }
            }
        }
    }
}

@Composable
internal fun InlineBadge(text: String, tone: String, modifier: Modifier = Modifier) {
    val statusTone = when (tone.lowercase()) {
        "success", "good" -> StatusTone.SUCCESS
        "warn", "warning" -> StatusTone.WARNING
        "danger", "error", "bad" -> StatusTone.DANGER
        "info" -> StatusTone.INFO
        else -> StatusTone.NEUTRAL
    }
    StatusBadge(text = text, tone = statusTone, modifier = modifier)
}

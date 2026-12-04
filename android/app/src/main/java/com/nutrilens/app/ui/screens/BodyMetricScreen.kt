package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.BodyMetricEntity
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.EditorialNoteCard
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.engine.BodyMetricKind
import com.nutrilens.engine.BodyMetrics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 体重/腰围/血压/血糖/尿酸的记录页。
 * 只保存用户自己测的数，显示落点与变化；不做诊断，也不替用户判断要不要用药。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BodyMetricScreen(
    records: List<BodyMetricEntity>,
    onAdd: (kind: String, value: Double, second: Double?, at: Long, note: String) -> Unit,
    onDelete: (Long) -> Unit,
    onBack: () -> Unit
) {
    var kind by remember { mutableStateOf(BodyMetricKind.WEIGHT) }
    var valueText by remember { mutableStateOf("") }
    var secondText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        AppTopBar(title = "身体指标", subtitle = "体重、腰围、血压、血糖、尿酸", onBack = onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = Spacing.screenH)
        ) {
            Spacer(Modifier.height(Spacing.sm))

            EditorialNoteCard {
                Text(
                    "只记录你自己测到的数：异常先安静休息后复测，持续异常再带着记录咨询医生。这里不做诊断。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(Spacing.md))

            AppCard {
                Text("记一次", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(Spacing.sm))
                // 窄内容区放不下全部类型时换行，保证每一项都看得到
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                ) {
                    BodyMetricKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k; secondText = "" },
                            label = { Text(k.label) }
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(valueFieldLabel(kind)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    if (kind == BodyMetricKind.BLOOD_PRESSURE) {
                        OutlinedTextField(
                            value = secondText,
                            onValueChange = { secondText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(secondFieldLabel(kind)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.sm))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(60) },
                    label = { Text("备注（选填）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    kind.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.md))
                PrimaryButton(
                    text = "保存这一次",
                    onClick = {
                        val v = valueText.toDoubleOrNull()
                        val s = secondText.toDoubleOrNull()
                        if (v != null) {
                            onAdd(kind.key, v, if (kind == BodyMetricKind.BLOOD_PRESSURE) s else null, System.currentTimeMillis(), note)
                            valueText = ""
                            secondText = ""
                            note = ""
                        }
                    }
                )
            }

            Spacer(Modifier.height(Spacing.xl))
            SectionHeader("最近的记录")
            Spacer(Modifier.height(Spacing.sm))
            if (records.isEmpty()) {
                Text(
                    "还没有记录。体重和腰围每周同一时间量一次就够；血压血糖按医生说的频次记。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                BodyMetricKind.entries.forEach { k ->
                    val items = records.filter { it.kind == k.key }
                    if (items.isNotEmpty()) {
                        KindHistory(
                            kind = k,
                            items = items,
                            onDelete = onDelete
                        )
                        Spacer(Modifier.height(Spacing.md))
                    }
                }
                Spacer(Modifier.height(Spacing.lg))
                Text(
                    "参考范围只是常见成人标准，儿童、孕期、患病期间以医生给出的目标为准。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(Spacing.xxxl))
        }
    }
}

@Composable
private fun KindHistory(
    kind: BodyMetricKind,
    items: List<BodyMetricEntity>,
    onDelete: (Long) -> Unit
) {
    val latest = items.first()
    val previous = items.getOrNull(1)
    val change = BodyMetrics.change(
        kind,
        com.nutrilens.engine.BodyMetricReading(latest.id, kind, latest.value, latest.second, latest.at, latest.note),
        previous?.let {
            com.nutrilens.engine.BodyMetricReading(it.id, kind, it.value, it.second, it.at, it.note)
        }
    )
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(kind.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.weight(1f))
            Text(
                readingText(latest.value, latest.second, kind),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            BodyMetrics.interpret(kind, latest.value, latest.second),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (change != null) {
            Spacer(Modifier.height(2.dp))
            Text(change, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.sm))
        items.take(5).forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formatAt(row.at),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    readingText(row.value, row.second, kind),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (row.note.isNotBlank()) {
                    Spacer(Modifier.padding(horizontal = 2.dp))
                    Text(
                        row.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                IconButton(onClick = { onDelete(row.id) }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "删除这条记录",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** 单位写进标签，输入框空着时也看得到。 */
internal fun valueFieldLabel(kind: BodyMetricKind): String =
    "${if (kind == BodyMetricKind.BLOOD_PRESSURE) "收缩压" else kind.label}（${kind.unit}）"

internal fun secondFieldLabel(kind: BodyMetricKind): String = "舒张压（${kind.unit}）"

private fun readingText(value: Double, second: Double?, kind: BodyMetricKind): String {
    val v = trim(value)
    return if (kind == BodyMetricKind.BLOOD_PRESSURE && second != null) "$v/${trim(second)}" else "$v ${kind.unit}"
}

private fun trim(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.ROOT, "%.1f", v)

private fun formatAt(at: Long): String =
    SimpleDateFormat("M月d日 HH:mm", Locale.getDefault()).format(Date(at))

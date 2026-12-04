package com.nutrilens.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors

/** 「从识别记录加入」可选的条目：示例记录不算真实吃过的东西，只列最近几条免得翻找。 */
internal fun mealRecordPickableScans(history: List<HistoryEntity>, limit: Int = 8): List<HistoryEntity> =
    history.filter { !it.isSample }.take(limit)

/**
 * 「文字记录」弹窗的状态。识别是否在进行、报错是什么都存在 ViewModel 里，首页和饮食页共用，
 * 拍照识别也会改动它们；弹窗只对自己提交的那一次负责。
 */
internal data class TextRecordDialog(
    val open: Boolean = false,
    val text: String = "",
    /** 这里提交的识别还没出结果。 */
    val awaiting: Boolean = false,
    /** 最近一次文字识别是这里提交的，共用的报错这时才属于这个弹窗。 */
    val submittedHere: Boolean = false
) {
    fun submitted(): TextRecordDialog = copy(awaiting = true, submittedHere = true)

    /**
     * 识别状态变化后的弹窗状态。自己提交的识别结束时：没有报错就关掉并清空，
     * 因为识别成功不一定离开当前页（只记到水时留在饮食页），留着同一段话会被再提交一次；
     * 有报错就留着，文字和原因都还在。别处发起的识别不影响这个弹窗。
     */
    fun afterRecognition(recognizing: Boolean, error: String?): TextRecordDialog = when {
        recognizing || !awaiting -> this
        error.isNullOrBlank() -> TextRecordDialog()
        else -> copy(awaiting = false)
    }

    fun errorToShow(error: String?): String? = error?.takeIf { submittedHere && it.isNotBlank() }

    companion object {
        val Saver = listSaver<TextRecordDialog, Any>(
            save = { listOf(it.open, it.text, it.awaiting, it.submittedHere) },
            restore = { TextRecordDialog(it[0] as Boolean, it[1] as String, it[2] as Boolean, it[3] as Boolean) }
        )
    }
}

/**
 * 「记录一餐」入口：拍照 / 文字 / 从识别记录加入 / 喝一杯（可改杯量）。
 * 首页和饮食页共用，弹窗开关由调用方持有；子弹窗（文字输入、识别记录、杯量）在这里管理。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealRecordMenu(
    showMenu: Boolean,
    onDismissMenu: () -> Unit,
    history: List<HistoryEntity>,
    waterCupMl: Int,
    mealRecognizing: Boolean,
    mealTextError: String?,
    onAddMeal: () -> Unit,
    onAddMealText: (String) -> Unit,
    onAddWater: () -> Unit,
    onChangeCupMl: (Int) -> Unit,
    onLogRecordAsMeal: (HistoryEntity) -> Unit
) {
    var showScanPicker by remember { mutableStateOf(false) }
    var textDialog by rememberSaveable(stateSaver = TextRecordDialog.Saver) { mutableStateOf(TextRecordDialog()) }
    var showCupDialog by remember { mutableStateOf(false) }
    val latestTextError by rememberUpdatedState(mealTextError)
    LaunchedEffect(mealRecognizing) {
        textDialog = textDialog.afterRecognition(mealRecognizing, latestTextError)
    }

    if (showMenu) {
        AlertDialog(
            onDismissRequest = onDismissMenu,
            title = { Text("记录一餐") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    RecordMenuRow(
                        icon = Icons.Filled.CameraAlt,
                        title = "拍照记录",
                        subtitle = "拍下餐盘，估算营养与膳食结构",
                        tint = MaterialTheme.extraColors.warmAccent,
                        bg = MaterialTheme.extraColors.warmContainer,
                        onClick = {
                            onDismissMenu()
                            onAddMeal()
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.Filled.Edit,
                        title = "文字记录",
                        subtitle = "直接说吃了什么，自动识别",
                        tint = MaterialTheme.colorScheme.primary,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = {
                            onDismissMenu()
                            textDialog = textDialog.copy(open = true)
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = "从识别记录加入",
                        subtitle = "把刚看过的包装记进这一餐",
                        tint = MaterialTheme.extraColors.info,
                        bg = MaterialTheme.extraColors.infoContainer,
                        onClick = {
                            onDismissMenu()
                            showScanPicker = true
                        }
                    )
                    RecordMenuRow(
                        icon = Icons.Filled.LocalDrink,
                        title = "喝一杯",
                        subtitle = "按常用杯量 $waterCupMl ml 记一杯水",
                        tint = MaterialTheme.extraColors.info,
                        bg = MaterialTheme.extraColors.infoContainer,
                        onClick = {
                            onDismissMenu()
                            onAddWater()
                        },
                        trailing = {
                            TextButton(onClick = {
                                onDismissMenu()
                                showCupDialog = true
                            }) { Text("改杯量") }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissMenu) { Text("取消") }
            }
        )
    }

    if (showScanPicker) {
        val scans = mealRecordPickableScans(history)
        ModalBottomSheet(
            onDismissRequest = { showScanPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screenH)
                    .padding(bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                Text("加入已识别的食品", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (scans.isEmpty()) {
                    Text("还没有识别记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    scans.forEach { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(Radius.smShape)
                                .clickable { showScanPicker = false; onLogRecordAsMeal(item) }
                                .padding(vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ScanThumbnail(path = item.imagePath, size = 52.dp)
                            Spacer(Modifier.width(Spacing.md))
                            Text(
                                item.title.ifBlank { "未命名食品" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (textDialog.open) {
        val textError = textDialog.errorToShow(mealTextError)
        AlertDialog(
            onDismissRequest = { if (!mealRecognizing) textDialog = textDialog.copy(open = false) },
            title = { Text("文字记录这一餐") },
            text = {
                Column {
                    Text(
                        "例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedTextField(
                        value = textDialog.text,
                        onValueChange = { textDialog = textDialog.copy(text = it) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("描述食物与大致份量") },
                        minLines = 3,
                        maxLines = 6,
                        enabled = !mealRecognizing
                    )
                    if (textError != null) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            textError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = textDialog.text.trim()
                        if (text.isNotEmpty()) {
                            textDialog = textDialog.submitted()
                            onAddMealText(text)
                        }
                    },
                    enabled = textDialog.text.isNotBlank() && !mealRecognizing
                ) { Text(if (mealRecognizing) "识别中…" else "开始识别") }
            },
            dismissButton = {
                TextButton(onClick = { textDialog = textDialog.copy(open = false) }, enabled = !mealRecognizing) { Text("取消") }
            }
        )
    }

    if (showCupDialog) {
        AlertDialog(
            onDismissRequest = { showCupDialog = false },
            title = { Text("一杯水多少毫升") },
            text = {
                Column {
                    Text(
                        "选常用杯量，后续「喝一杯」默认按此记录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    listOf(100, 150, 200, 250, 300, 350, 500, 750).forEach { ml ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(Radius.smShape)
                                .clickable {
                                    onChangeCupMl(ml)
                                    showCupDialog = false
                                }
                                .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$ml ml",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            if (ml == waterCupMl) {
                                Text(
                                    "当前",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCupDialog = false }) { Text("关闭") }
            }
        )
    }
}

@Composable
private fun RecordMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(Radius.smShape)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing?.invoke()
    }
}

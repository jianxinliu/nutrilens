package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.ScanMode

private const val SAMPLE = "营养成分表\n项目 每100g NRV%\n能量 1950kJ 23%\n蛋白质 8.5g 14%\n脂肪 22.0g 37%\n  饱和脂肪 9.0g 45%\n碳水化合物 60.0g 20%\n  糖 25.0g\n钠 800mg 40%"
private const val SAMPLE_INGREDIENT = "配料：水、白砂糖、浓缩苹果汁、柠檬酸、苯甲酸钠、食用香精"

@Composable
fun ManualEntryScreen(
    onSubmit: (String) -> Unit,
    onBack: () -> Unit,
    scanMode: ScanMode = ScanMode.NUTRITION
) {
    var text by remember { mutableStateOf("") }
    val isIngredient = scanMode == ScanMode.INGREDIENTS

    // 键盘弹出时按 IME 高度留白，否则底部按钮被挡住
    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        AppTopBar(
            title = if (isIngredient) "手动输入配料表" else "手动输入营养成分",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.screenH)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                if (isIngredient)
                    "按包装原样输入配料表，例如「水、白砂糖、柠檬酸」。"
                else
                    "按行输入营养成分，例如「能量 1950kJ 23%」「钠 800mg 40%」。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.md))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().height(260.dp),
                placeholder = { Text(if (isIngredient) "在此粘贴或输入配料表文本…" else "在此粘贴或输入营养成分表文本…") },
                shape = Radius.mdShape,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                SecondaryButton(
                    text = "填充示例",
                    onClick = { text = if (isIngredient) SAMPLE_INGREDIENT else SAMPLE },
                    icon = Icons.Filled.AutoFixHigh,
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    text = "开始分析",
                    onClick = { onSubmit(text) },
                    enabled = text.isNotBlank(),
                    icon = Icons.Filled.PlayArrow,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}

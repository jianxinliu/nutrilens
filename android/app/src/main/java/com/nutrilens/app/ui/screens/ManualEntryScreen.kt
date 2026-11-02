package com.nutrilens.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.ui.theme.Muted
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

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                if (scanMode == ScanMode.INGREDIENTS) "手动输入配料表" else "手动输入营养成分",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                if (scanMode == ScanMode.INGREDIENTS)
                    "把包装上的配料表按原样输入（例如“配料：水、白砂糖、柠檬酸、苯甲酸钠”），系统会拆出成分并标出常见添加剂。"
                else
                    "把包装上的营养成分表按行输入（例如“能量 1950kJ 23%”“钠 800mg 40%”），系统会自动识别每100g或每份的数值。",
                fontSize = 13.sp,
                color = Muted
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth().height(260.dp),
                placeholder = { Text(if (scanMode == ScanMode.INGREDIENTS) "在此粘贴或输入配料表文本…" else "在此粘贴或输入营养成分表文本…") },
                label = { Text(if (scanMode == ScanMode.INGREDIENTS) "配料表文本" else "营养成分文本") }
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(onClick = { text = if (scanMode == ScanMode.INGREDIENTS) SAMPLE_INGREDIENT else SAMPLE }) { Text("填充示例") }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onSubmit(text) }) { Text("开始分析") }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

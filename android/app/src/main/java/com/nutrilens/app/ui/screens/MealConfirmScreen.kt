package com.nutrilens.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.engine.MealLog
import com.nutrilens.engine.MealFood
import com.nutrilens.engine.PortionTier
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AllergyAdvisor
import com.nutrilens.app.vm.MainViewModel

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MealConfirmScreen(vm: MainViewModel, avoidMemos: List<String> = emptyList(), frequentFoods: List<MealFood> = emptyList(), lookupLoading: Set<String> = emptySet(), lookupError: String? = null, onBack: () -> Unit) {
    val draft by vm.mealDraft.collectAsStateWithLifecycle()
    val searchResults by vm.mealSearchResults.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var showTimePicker by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = Spacing.xxl)) {
        AppTopBar(
            title = if (draft?.editingMealId != null) "编辑餐食" else "确认餐食",
            subtitle = if (draft?.editingMealId != null) "修改份量或食物后保存" else "检查食物与份量",
            onBack = onBack
        )
        val current = draft
        if (current == null) {
            AppCard(modifier = Modifier.padding(horizontal = Spacing.screenH)) {
                Text("暂时没有待确认的餐食", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }
        Column(Modifier.padding(horizontal = Spacing.screenH), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            current.imagePath?.let { ScanImagePreview(path = it) }
            if (current.unmatchedNames.isNotEmpty() || lookupLoading.isNotEmpty()) {
                AppCard {
                    if (lookupLoading.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(Spacing.sm))
                            Text(
                                "正在查证：${lookupLoading.joinToString("、")}…",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (current.unmatchedNames.isNotEmpty()) Spacer(Modifier.height(Spacing.xs))
                    }
                    if (current.unmatchedNames.isNotEmpty()) {
                        Text(
                            "以下识别项本地库没有，AI 未查到或还在补充，可手动搜索添加：${current.unmatchedNames.joinToString("、")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    lookupError?.let {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val mealTypes = listOf("早餐", "午餐", "晚餐", "加餐")
            AppCard {
                Text("记为哪一餐", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Spacing.xxs))
                Text("点选后会归入当天对应餐次", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.sm))
                SegmentedControl(
                    options = mealTypes,
                    selectedIndex = mealTypes.indexOf(current.mealType).coerceAtLeast(0),
                    onSelect = { vm.setMealType(mealTypes[it]) }
                )
            }
            SectionHeader(
                title = "食物",
                subtitle = "份量为粗略估计，可按实际情况调整"
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "用餐时间（拍照时间未必是实际用餐时间）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { showTimePicker = true }) {
                    Text(java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(current.mealTime)))
                }
            }
            if (showTimePicker) {
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = current.mealTime }
                val state = androidx.compose.material3.rememberTimePickerState(
                    initialHour = cal.get(java.util.Calendar.HOUR_OF_DAY),
                    initialMinute = cal.get(java.util.Calendar.MINUTE),
                    is24Hour = true
                )
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { showTimePicker = false },
                    confirmButton = {
                        TextButton(onClick = {
                            vm.setMealTime(state.hour, state.minute)
                            showTimePicker = false
                        }) { Text("确定") }
                    },
                    dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("取消") } },
                    text = { androidx.compose.material3.TimePicker(state = state) }
                )
            }
            current.foods.forEachIndexed { index, entry ->
                val avoidReason = AllergyAdvisor.hitReason(entry.food.name, entry.food.category, avoidMemos)
                val kcal = MealLog.nutritionFor(entry.food, entry.tier).kcal.toInt()
                val grams = (entry.grams ?: (entry.food.baseGrams * entry.tier.factor)).toInt()
                AppCard(contentPadding = Spacing.md) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.food.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (avoidReason != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                "约 $kcal 千卡 · $grams 克",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (avoidReason != null) {
                                Text("⚠ $avoidReason", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        IconButton(
                            onClick = { vm.removeMealFood(index) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "移除${entry.food.name}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    val staple = entry.food.category == "主食面点"
                    SegmentedControl(
                        options = PortionTier.entries.map { tier ->
                            if (staple) when (tier) { PortionTier.SMALL -> "半碗"; PortionTier.MEDIUM -> "一碗"; PortionTier.LARGE -> "一碗半" }
                            else when (tier) { PortionTier.SMALL -> "少"; PortionTier.MEDIUM -> "适中"; PortionTier.LARGE -> "多" }
                        },
                        selectedIndex = PortionTier.entries.indexOf(entry.tier).coerceAtLeast(0),
                        onSelect = { selected -> vm.setMealFoodTier(index, PortionTier.entries[selected]) }
                    )
                    if (entry.confidence < 0.65) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text("识别把握较低，请核对名称和份量。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            val draftIds = current.foods.map { it.food.id }.toSet()
            val quickFoods = frequentFoods.filter { it.id !in draftIds }.take(12)
            if (quickFoods.isNotEmpty()) {
                var frequentExpanded by remember { mutableStateOf(false) }
                AppCard {
                    Row(
                        Modifier.fillMaxWidth().clickable { frequentExpanded = !frequentExpanded },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("常吃", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (frequentExpanded) "点添加即可" else "${quickFoods.size} 项 · 点开选用",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(if (frequentExpanded) "收起" else "展开", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    if (frequentExpanded) {
                        Spacer(Modifier.height(Spacing.sm))
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(max = 160.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            quickFoods.forEach { food ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(food.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(
                                        "${MealLog.nutritionFor(food, PortionTier.MEDIUM).kcal.toInt()} 千卡",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(onClick = { vm.addMealFood(food) }) { Text("添加") }
                                }
                            }
                        }
                    }
                }
            }

            AppCard {
                SectionHeader(title = "添加食物", subtitle = "搜索本地食物库")
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it; vm.setMealSearch(it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("搜索食物") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = ""; vm.setMealSearch("") }) { Text("清除") } }) else null
                )
                searchResults.take(6).forEach { food ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(food.food.name, style = MaterialTheme.typography.bodyLarge)
                            Text("每份约 ${MealLog.nutritionFor(food.food, PortionTier.MEDIUM).kcal.toInt()} 千卡", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { vm.addMealFood(food.food) }) { Text("添加") }
                    }
                }
                if (query.isNotBlank() && searchResults.isEmpty()) {
                    Text("没有匹配项", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            val totalKcal = current.foods.sumOf { MealLog.nutritionFor(it.food, it.tier).kcal }
            AppCard {
                Text("本餐估算", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(Spacing.sm))
                Text("${totalKcal.toInt()} 千卡", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                Text("数值根据确认的食物和份量估算。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            PrimaryButton(
                text = if (current.editingMealId != null) "保存修改" else "保存到今日记录",
                onClick = vm::saveMeal,
                enabled = current.foods.isNotEmpty() || current.unmatchedNames.isNotEmpty()
            )
        }
    }
}

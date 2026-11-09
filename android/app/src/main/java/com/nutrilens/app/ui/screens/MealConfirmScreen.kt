package com.nutrilens.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.nutrilens.app.ai.MealFoodTags
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.ai.MealCategories
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.SegmentedControl
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AllergyAdvisor
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.app.vm.MealFrequentFoods

/**
 * 轻量确认页：模型已给出食物名称、大致分类和整餐评价，这里只让用户快速核对与增删，
 * 不出现热量、营养素或「少/中/多」这类份量档位。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MealConfirmScreen(
    vm: MainViewModel,
    avoidMemos: List<String> = emptyList(),
    frequentFoods: List<MealFrequentFoods.FrequentFood> = emptyList(),
    onBack: () -> Unit
) {
    val draft by vm.mealDraft.collectAsStateWithLifecycle()
    var showTimePicker by remember { mutableStateOf(false) }
    val current = draft

    // 键盘弹出时按 IME 高度留白，避免底部保存按钮被挡住
    Column(Modifier.fillMaxSize().imePadding()) {
        AppTopBar(
            title = if (draft?.editingMealId != null) "编辑餐食" else "确认餐食",
            subtitle = if (draft?.editingMealId != null) "改完保存即可" else "看看 AI 记的对不对",
            onBack = onBack
        )
        if (current == null) {
            AppCard(modifier = Modifier.padding(horizontal = Spacing.screenH)) {
                Text("暂时没有待确认的餐食", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }
        // 内容区可滚动，保存按钮固定在底部：食物再多也不用滚到最后才能保存
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.lg)
        ) {
        Column(Modifier.padding(horizontal = Spacing.screenH), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            current.imagePath?.let { ScanImagePreview(path = it) }

            if (current.review.isNotBlank()) {
                AppCard {
                    Text("AI 对这一餐的评价", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(Spacing.xs))
                    Text(current.review, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(Spacing.xs))
                    com.nutrilens.app.ui.components.TrustNote(origin = current.origin)
                }
            }

            val mealTypes = listOf("早餐", "午餐", "晚餐", "加餐")
            AppCard {
                Text("记为哪一餐", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(Spacing.sm))
                SegmentedControl(
                    options = mealTypes,
                    selectedIndex = mealTypes.indexOf(current.mealType).coerceAtLeast(0),
                    onSelect = { vm.setMealType(mealTypes[it]) }
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "用餐时间",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showTimePicker = true }) {
                        Text(mealTimeLabel(current.mealTime))
                    }
                }
                // 凌晨补记昨天、前天的餐也要能落账
                Spacer(Modifier.height(Spacing.xxs))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    listOf(0 to "今天", 1 to "昨天", 2 to "前天").forEach { (daysAgo, label) ->
                        FilterChip(
                            selected = daysAgoOf(current.mealTime) == daysAgo,
                            onClick = { vm.setMealDateDaysAgo(daysAgo) },
                            label = { Text(label) }
                        )
                    }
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

            SectionHeader(title = "吃了什么", subtitle = "改动名称或分类即可，不确定就选「其他」")

            current.foods.forEachIndexed { index, entry ->
                val avoidReason = AllergyAdvisor.hitReason(entry.name, entry.category, avoidMemos)
                AppCard(contentPadding = Spacing.md) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = entry.name,
                            onValueChange = { vm.setMealFoodName(index, it) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("食物名称") }
                        )
                        IconButton(
                            onClick = { vm.removeMealFood(index) },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "移除${entry.name}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    CategoryPicker(selected = entry.category, onSelect = { vm.setMealFoodCategory(index, it) })
                    val highlights = MealFoodTags.highlights(entry.tags)
                    if (highlights.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.xxs))
                        Text(
                            "识别到：" + highlights.joinToString("、"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (avoidReason != null) {
                        Spacer(Modifier.height(Spacing.xs))
                        Text("⚠ $avoidReason", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            if (current.foods.isEmpty()) {
                AppCard {
                    Text("还没有食物，在下面补充吧。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            val draftNames = current.foods.map { it.name }.toSet()
            val quickFoods = frequentFoods.filter { it.name !in draftNames }.take(12)
            if (quickFoods.isNotEmpty()) {
                var frequentExpanded by rememberSaveable { mutableStateOf(false) }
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
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            quickFoods.forEach { food ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(food.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text(food.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    TextButton(onClick = { vm.addMealFood(food.name, food.category) }) { Text("添加") }
                                }
                            }
                        }
                    }
                }
            }

            AddFoodCard(onAdd = { name, category -> vm.addMealFood(name, category) })
        }
        }

        Column(Modifier.padding(horizontal = Spacing.screenH, vertical = Spacing.sm)) {
            PrimaryButton(
                text = if (current.editingMealId != null) "保存修改" else "保存到今日记录",
                onClick = vm::saveMeal,
                enabled = current.foods.any { it.name.isNotBlank() }
            )
        }
    }
}

/** 距今天多少天：0=今天，1=昨天……超过 6 天返回 null（不参与「今天/昨天/前天」的选中）。 */
private fun daysAgoOf(ts: Long): Int? {
    val target = java.util.Calendar.getInstance().apply { timeInMillis = ts }
    val cursor = java.util.Calendar.getInstance()
    repeat(7) { daysAgo ->
        if (sameDay(cursor, target)) return daysAgo
        cursor.add(java.util.Calendar.DAY_OF_YEAR, -1)
    }
    return null
}

private fun sameDay(a: java.util.Calendar, b: java.util.Calendar): Boolean =
    a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) &&
        a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR)

/** 时间按钮文案带上日期，避免用户以为只改了时分。 */
private fun mealTimeLabel(ts: Long): String {
    val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA).format(java.util.Date(ts))
    return when (daysAgoOf(ts)) {
        0 -> "今天 $time"
        1 -> "昨天 $time"
        2 -> "前天 $time"
        else -> java.text.SimpleDateFormat("M月d日 HH:mm", java.util.Locale.CHINA).format(java.util.Date(ts))
    }
}

@Composable
private fun AddFoodCard(onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MealCategories.OTHER) }
    AppCard {
        SectionHeader(title = "还有别的？", subtitle = "输入名称加进来，任何食物都行")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("食物名称") }
        )
        Spacer(Modifier.height(Spacing.xs))
        CategoryPicker(selected = category, onSelect = { category = it })
        Spacer(Modifier.height(Spacing.sm))
        TextButton(
            onClick = {
                if (name.isNotBlank()) {
                    onAdd(name.trim(), category)
                    name = ""
                    category = MealCategories.OTHER
                }
            },
            enabled = name.isNotBlank()
        ) { Text("添加这项") }
    }
}

@Composable
private fun CategoryPicker(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        MealCategories.ALL.forEach { cat ->
            FilterChip(
                selected = selected == cat,
                onClick = { onSelect(cat) },
                label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
}

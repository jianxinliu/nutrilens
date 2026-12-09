package com.nutrilens.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.nutrilens.app.data.HistoryEntity
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.MealEntity
import com.nutrilens.app.data.ScanSessions
import com.nutrilens.app.ui.ScanThumbnail
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.ClayBadge
import com.nutrilens.app.ui.components.EmptyState
import com.nutrilens.app.ui.components.LiquidWaveFill
import com.nutrilens.app.ui.components.ScrollProgressBar
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StaggeredEntrance
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.dietDimensionShortLabel
import com.nutrilens.app.ui.components.dietStatusColor
import com.nutrilens.app.ui.components.diffusedShadow
import com.nutrilens.app.ui.components.neoHardShadow
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.components.specularTopHighlight
import com.nutrilens.app.ui.components.springClickable
import com.nutrilens.app.ui.theme.BrandGreen600
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.Terracotta700
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.app.vm.MealDayStats
import com.nutrilens.engine.AdditiveLibrary
import com.nutrilens.engine.DailyNutritionTarget
import com.nutrilens.engine.DietStatus
import com.nutrilens.engine.FoodStandardLibrary
import com.nutrilens.engine.GlycemicIndex
import com.nutrilens.engine.MealClock
import com.nutrilens.engine.SpecialGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 首页：与 Demo 1:1 对齐的不对称 Bento Grid 布局，自动响应三套视觉风格。
 * 顶部滚动进度线 + 时段问候与「速查」命令面板 + 7:5 Bento（拍照识别 / 记录一餐 + 一键喝水）+ 今日膳食结构横滑卡 + 紧凑三列百科 + 顾问入口 + 左滑最近记录。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    history: List<HistoryEntity>,
    onScan: () -> Unit,
    onConsult: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdditives: () -> Unit,
    onOpenAdditive: (String) -> Unit = { onOpenAdditives() },
    onOpenStandards: () -> Unit = {},
    onOpenStandard: (String) -> Unit = { onOpenStandards() },
    onOpenGlycemic: () -> Unit = {},
    onOpenRecord: (HistoryEntity) -> Unit,
    onLogRecordAsMeal: (HistoryEntity) -> Unit = {},
    onDeleteRecord: (HistoryEntity) -> Unit = {},
    mealsToday: List<MealEntity> = emptyList(),
    waterTodayMl: Int = 0,
    dailyTarget: DailyNutritionTarget? = null,
    streakDays: Int = 0,
    dietGroups: Set<SpecialGroup> = emptySet(),
    onOpenMeal: () -> Unit = {},
    onAddMeal: () -> Unit = {},
    onAddMealText: (String) -> Unit = {},
    onAddWater: () -> Unit = {},
    onChangeCupMl: (Int) -> Unit = {},
    waterCupMl: Int = 250,
    mealRecognizing: Boolean = false,
    mealTextError: String? = null
) {
    val recent = history.take(3)
    var showRecordMenu by remember { mutableStateOf(false) }
    var showQuickSearch by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val greeting = remember(now / 600_000L) { editorialGreeting(now) }
    val scrollState = rememberScrollState()

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = Spacing.screenH)
                .padding(bottom = Spacing.xxxl)
        ) {
            Spacer(Modifier.height(Spacing.md))
            StaggeredEntrance(index = 0) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (streakDays >= 2) "${greeting.eyebrow} · 连续 ${streakDays} 天" else greeting.eyebrow,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            greeting.headline,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    QuickSearchPill(onClick = { showQuickSearch = true })
                }
            }

            Spacer(Modifier.height(Spacing.md))
            // 不对称 7:5 Bento 主行动区：左大卡拍照识别（有色环境影 + Clay 图标），右上下叠放「记录一餐」与「一键喝水」
            StaggeredEntrance(index = 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    BentoHeroScanCard(
                        onClick = onScan,
                        modifier = Modifier
                            .weight(1.32f)
                            .fillMaxHeight()
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        BentoWarmMealCard(
                            onClick = { showRecordMenu = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        BentoWaterCard(
                            waterTodayMl = waterTodayMl,
                            waterCupMl = waterCupMl,
                            onAddWater = onAddWater,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.md))
            StaggeredEntrance(index = 2) {
                HomeStatusCard(
                    meals = mealsToday,
                    waterTodayMl = waterTodayMl,
                    dailyTarget = dailyTarget,
                    dietGroups = dietGroups,
                    onClick = onOpenMeal
                )
            }

            Spacer(Modifier.height(Spacing.md))
            StaggeredEntrance(index = 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    BentoWikiTile(
                        title = "添加剂",
                        subtitle = "75 条速查",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        tint = MaterialTheme.extraColors.warmAccent,
                        bg = MaterialTheme.extraColors.warmContainer,
                        onClick = onOpenAdditives,
                        modifier = Modifier.weight(1f)
                    )
                    BentoWikiTile(
                        title = "GB 标准",
                        subtitle = "对照条款",
                        icon = Icons.Filled.Verified,
                        tint = MaterialTheme.extraColors.info,
                        bg = MaterialTheme.extraColors.infoContainer,
                        onClick = onOpenStandards,
                        modifier = Modifier.weight(1f)
                    )
                    BentoWikiTile(
                        title = "升糖 GI",
                        subtitle = "76 种食物",
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        tint = MaterialTheme.colorScheme.primary,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenGlycemic,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(Spacing.sm))
            StaggeredEntrance(index = 4) {
                AppCard(
                    onClick = onConsult,
                    contentPadding = Spacing.md,
                    accentGradientBorder = true
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AuroraThinkingOrb(size = 28.dp)
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "问营养顾问",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "结合今日饮食与记忆，随时聊聊怎么吃",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))
            StaggeredEntrance(index = 5) {
                Column {
                    SectionHeader(
                        title = "最近记录",
                        subtitle = if (recent.isNotEmpty()) "左滑可快速记一餐或删除" else null,
                        trailing = if (history.isNotEmpty()) {
                            { TextButton(onClick = onOpenHistory) { Text("查看全部") } }
                        } else null
                    )
                    if (recent.isEmpty()) {
                        AppCard {
                            EmptyState(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "还没有记录",
                                subtitle = "拍一张营养成分表或配料表，开始积累你的饮食档案"
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            recent.forEach { item ->
                                SwipeableRecentRow(
                                    item = item,
                                    onClick = { onOpenRecord(item) },
                                    onLogAsMeal = { onLogRecordAsMeal(item) },
                                    onDelete = { onDeleteRecord(item) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 顶部阅读滚动进度线（Scroll Progress）
        ScrollProgressBar(
            scrollState = scrollState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    // 全局速查命令面板（Command Palette + Debounce）：一站搜添加剂 / 国标 / GI 与快捷操作
    if (showQuickSearch) {
        HomeQuickSearchSheet(
            waterCupMl = waterCupMl,
            onDismiss = { showQuickSearch = false },
            onScan = { showQuickSearch = false; onScan() },
            onAddWater = { showQuickSearch = false; onAddWater() },
            onConsult = { showQuickSearch = false; onConsult() },
            onOpenAdditive = { name -> showQuickSearch = false; onOpenAdditive(name) },
            onOpenStandard = { code -> showQuickSearch = false; onOpenStandard(code) },
            onOpenGlycemic = { showQuickSearch = false; onOpenGlycemic() }
        )
    }

    MealRecordMenu(
        showMenu = showRecordMenu,
        onDismissMenu = { showRecordMenu = false },
        history = history,
        waterCupMl = waterCupMl,
        mealRecognizing = mealRecognizing,
        mealTextError = mealTextError,
        onAddMeal = onAddMeal,
        onAddMealText = onAddMealText,
        onAddWater = onAddWater,
        onChangeCupMl = onChangeCupMl,
        onLogRecordAsMeal = onLogRecordAsMeal
    )
}

@Composable
private fun QuickSearchPill(onClick: () -> Unit) {
    val style = MaterialTheme.appStyle
    val isNeo = style.style == VisualStyle.NEO
    val isDark = MaterialTheme.extraColors.isDark
    Surface(
        modifier = Modifier
            .padding(end = if (isNeo) 2.dp else 0.dp, bottom = if (isNeo) 2.dp else 0.dp)
            .neoHardShadow(
                cornerRadius = 999.dp,
                offset = if (isNeo) 2.dp else 0.dp,
                color = if (isDark) Color.Black else MaterialTheme.colorScheme.outline
            )
            .clip(Radius.pillShape)
            .springClickable(onClick = onClick),
        shape = Radius.pillShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (style.style == VisualStyle.AURORA) 0.8f else 1f),
        border = BorderStroke(
            if (isNeo) 1.5.dp else 0.75.dp,
            if (isNeo) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Search,
                contentDescription = "全局速查",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "速查",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeQuickSearchSheet(
    waterCupMl: Int,
    onDismiss: () -> Unit,
    onScan: () -> Unit,
    onAddWater: () -> Unit,
    onConsult: () -> Unit,
    onOpenAdditive: (String) -> Unit,
    onOpenStandard: (String) -> Unit,
    onOpenGlycemic: () -> Unit
) {
    var rawQuery by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }

    // Debounce 防抖搜索，避免快速输入反复计算
    LaunchedEffect(rawQuery) {
        delay(160)
        debouncedQuery = rawQuery.trim()
    }

    val additives = remember(debouncedQuery) {
        if (debouncedQuery.isBlank()) emptyList() else AdditiveLibrary.search(debouncedQuery).take(3)
    }
    val standards = remember(debouncedQuery) {
        if (debouncedQuery.isBlank()) emptyList() else FoodStandardLibrary.search(debouncedQuery).take(3)
    }
    val giFoods = remember(debouncedQuery) {
        if (debouncedQuery.isBlank()) emptyList() else GlycemicIndex.search(debouncedQuery).take(3)
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl)
                .padding(bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            Text("全局速查", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = rawQuery,
                onValueChange = { rawQuery = it },
                placeholder = { Text("搜添加剂、GB 标准号、食物 GI 值…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (debouncedQuery.isBlank()) {
                Text("快捷操作", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                QuickCmdRow("拍照识别食品包装", "一次读取营养表与配料", onClick = onScan)
                QuickCmdRow("快捷喝一杯水 (+${waterCupMl} ml)", "乐观更新，4.5 秒内可撤销", onClick = onAddWater)
                QuickCmdRow("进入 AI 营养顾问", "结合今日饮食与记忆提问", onClick = onConsult)
            } else {
                val hasHit = additives.isNotEmpty() || standards.isNotEmpty() || giFoods.isNotEmpty()
                if (!hasHit) {
                    Text(
                        "本地百科暂未匹配「$debouncedQuery」，可前往对应百科或问 AI 顾问核查。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    QuickCmdRow("去问 AI 顾问「$debouncedQuery」", "联网查阅权威资料", onClick = onConsult)
                } else {
                    additives.forEach { a ->
                        QuickCmdRow("添加剂 · ${a.name}", "${a.category} · ${a.function}", onClick = { onOpenAdditive(a.name) })
                    }
                    standards.forEach { s ->
                        QuickCmdRow("国标 · ${s.fullCode}", "${s.title}（${s.kind}）", onClick = { onOpenStandard(s.code) })
                    }
                    giFoods.forEach { g ->
                        QuickCmdRow("升糖 · ${g.name}", "GI ${GlycemicIndex.formatGi(g.gi)} · ${g.category}", onClick = onOpenGlycemic)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCmdRow(title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(onClick = onClick, contentPadding = Spacing.md, elevated = false, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

@Composable
private fun BentoHeroScanCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style.style == VisualStyle.NEO
    val colors = if (isDark) listOf(Color(0xFF1F4C37), Color(0xFF337C59)) else listOf(BrandGreen700, BrandGreen600)
    val radius = if (isNeo) style.cardRadius else 24.dp
    val shape = RoundedCornerShape(radius)
    val fg = Color(0xFFF6F1EA)

    Surface(
        modifier = modifier
            .padding(end = if (isNeo) style.hardShadowOffset else 0.dp, bottom = if (isNeo) style.hardShadowOffset else 0.dp)
            .neoHardShadow(
                cornerRadius = radius,
                offset = if (isNeo) style.hardShadowOffset else 0.dp,
                color = if (isDark) Color.Black.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline
            )
            .diffusedShadow(
                color = BrandGreen700.copy(alpha = if (isDark) 0.50f else 0.40f),
                cornerRadius = radius,
                blurRadius = 22.dp,
                offsetY = 10.dp,
                spread = (-6).dp,
                enabled = !isNeo
            )
            .clip(shape)
            .springClickable(onClick = onClick),
        shape = shape,
        color = Color.Transparent,
        shadowElevation = 0.dp,
        border = if (isNeo) BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        else BorderStroke(0.75.dp, Color.White.copy(alpha = 0.24f))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors))
                .specularTopHighlight(enabled = style.useSpecularHighlight, isDark = false)
        ) {
            // 羽化径向柔光，去掉硬边圆弧
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.minDimension * 0.88f
                    ),
                    radius = size.minDimension * 0.88f,
                    center = Offset(size.width * 0.88f, size.height * 0.12f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF8EE5B8).copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.96f),
                        radius = size.minDimension * 0.72f
                    ),
                    radius = size.minDimension * 0.72f,
                    center = Offset(size.width * 0.14f, size.height * 0.96f)
                )
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(Spacing.md),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    ClayBadge(size = 44.dp, cornerRadius = 15.dp) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        "支持多图",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg.copy(alpha = 0.94f),
                        modifier = Modifier
                            .clip(Radius.pillShape)
                            .background(Color.Black.copy(alpha = 0.18f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Column {
                    Text(
                        "拍照识别包装",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "读懂营养表、配料与值不值得买",
                        style = MaterialTheme.typography.bodySmall,
                        color = fg.copy(alpha = 0.90f),
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoWarmMealCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style.style == VisualStyle.NEO
    val colors = if (isDark) listOf(Color(0xFF964222), Color(0xFFC25F36)) else listOf(Terracotta700, Terracotta500)
    val radius = if (isNeo) style.cardRadius else 20.dp
    val shape = RoundedCornerShape(radius)
    val fg = Color(0xFFFFF8F4)

    Surface(
        modifier = modifier
            .padding(end = if (isNeo) style.hardShadowOffset else 0.dp, bottom = if (isNeo) style.hardShadowOffset else 0.dp)
            .neoHardShadow(
                cornerRadius = radius,
                offset = if (isNeo) style.hardShadowOffset else 0.dp,
                color = if (isDark) Color.Black.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline
            )
            .diffusedShadow(
                color = Terracotta700.copy(alpha = if (isDark) 0.46f else 0.36f),
                cornerRadius = radius,
                blurRadius = 20.dp,
                offsetY = 9.dp,
                spread = (-5).dp,
                enabled = !isNeo
            )
            .clip(shape)
            .springClickable(onClick = onClick),
        shape = shape,
        color = Color.Transparent,
        shadowElevation = 0.dp,
        border = if (isNeo) BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        else BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors))
                .specularTopHighlight(enabled = style.useSpecularHighlight, isDark = false)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.9f, size.height * 0.12f),
                        radius = size.minDimension * 0.9f
                    ),
                    radius = size.minDimension * 0.9f,
                    center = Offset(size.width * 0.9f, size.height * 0.12f)
                )
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Restaurant, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Text("+", style = MaterialTheme.typography.titleMedium, color = fg.copy(alpha = 0.92f))
                }
                Column {
                    Text(
                        "记录一餐",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = fg
                    )
                    Text(
                        "拍餐 · 文字",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 首页一键喝水微组件：液面弹性上升 + 数字滚动 + 目标参考 + 4.5 秒全局撤销。 */
@Composable
private fun BentoWaterCard(
    waterTodayMl: Int,
    waterCupMl: Int,
    onAddWater: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val waterGoal = 1700
    // 即使 0ml 也留一丝柔和浅蓝底部波纹感，加水后按比例弹簧涨升
    val targetFraction = if (waterTodayMl <= 0) 0.14f else (waterTodayMl / waterGoal.toFloat()).coerceIn(0.18f, 1f)
    val fillFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow),
        label = "water_fill"
    )
    val animatedMl by animateIntAsState(
        targetValue = waterTodayMl,
        animationSpec = tween(durationMillis = 360),
        label = "water_ml_countup"
    )
    val waterColor = MaterialTheme.extraColors.info
    val waterBg = MaterialTheme.extraColors.infoContainer

    AppCard(
        modifier = modifier,
        contentPadding = 0.dp,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onAddWater()
        }
    ) {
        Box(Modifier.fillMaxSize()) {
            // 双层动态正弦波浪液面
            LiquidWaveFill(
                fraction = fillFraction,
                color = waterColor
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.WaterDrop,
                            contentDescription = null,
                            tint = waterColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "饮水",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = waterColor
                        )
                    }
                    Text(
                        "+$waterCupMl",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = waterColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(waterBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "$animatedMl",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        "/ ${waterGoal}ml",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 1.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BentoWikiTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    AppCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = 12.dp
    ) {
        Surface(
            modifier = Modifier.size(32.dp),
            shape = RoundedCornerShape(10.dp),
            color = bg,
            border = if (isNeo) BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline) else null
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal data class EditorialGreeting(val eyebrow: String, val headline: String)

internal fun editorialGreeting(nowMillis: Long): EditorialGreeting {
    val phase = MealClock.phaseOf(nowMillis)
    val headline = when (phase.key) {
        "breakfast" -> "早安，好好吃顿早餐"
        "morning" -> "上午好，今天想吃点什么？"
        "lunch" -> "午间好，好好吃顿饭"
        "afternoon" -> "下午好，记得补水加餐"
        "dinner" -> "傍晚好，看看今日搭配"
        "evening" -> "晚上好，回看今天的饮食"
        else -> "夜深了，早点休息"
    }
    return EditorialGreeting("食鉴 · 饮食手账", headline)
}

@Composable
private fun HomeStatusCard(
    meals: List<MealEntity>,
    waterTodayMl: Int,
    dailyTarget: DailyNutritionTarget?,
    dietGroups: Set<SpecialGroup> = emptySet(),
    onClick: () -> Unit
) {
    val now = System.currentTimeMillis()
    val phase = MealClock.phaseOf(now).key
    val stats = remember(meals, waterTodayMl, dietGroups, phase) {
        MealDayStats.compute(meals, waterMl = waterTodayMl, groups = dietGroups, now = now)
    }
    val mealPhotos = remember(meals) {
        meals.mapNotNull { ImagePaths.primary(it.imagePath) }.take(3)
    }
    val totalKcal = remember(meals) {
        val values = meals.mapNotNull { it.kcalMid }.filter { it > 0.0 }
        if (values.isEmpty()) null else values.sum().toInt()
    }
    val animatedKinds by animateIntAsState(
        targetValue = stats.report.foodKinds,
        animationSpec = tween(durationMillis = 420),
        label = "kinds_countup"
    )
    val ringProgress by animateFloatAsState(
        targetValue = (stats.report.foodKinds.toFloat() / stats.report.foodKindTarget.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "kinds_ring"
    )
    val ringTrack = MaterialTheme.colorScheme.surfaceContainerHigh
    val ringPrimary = MaterialTheme.colorScheme.primary

    AppCard(onClick = onClick, contentPadding = Spacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 5.dp.toPx()
                    drawArc(
                        color = ringTrack,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringPrimary,
                        startAngle = -90f,
                        sweepAngle = 360f * ringProgress,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    "$animatedKinds",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    "今日膳食结构",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    if (stats.mealCount <= 0) "今天还没记下第一餐"
                    else "已记 ${stats.mealCount} 餐 · 食物种类 ${stats.report.foodKinds}/${stats.report.foodKindTarget} 种",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusBadge(
                text = if (stats.mealCount <= 0) "待记录" else "详情 ›",
                tone = if (stats.mealCount <= 0) StatusTone.NEUTRAL else StatusTone.SUCCESS
            )
        }

        if (stats.mealCount <= 0) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                if (waterTodayMl > 0) "已记饮水 $waterTodayMl ml；拍一餐或说一句，开始今天的结构追踪。"
                else "拍张餐盘或说一句吃了什么，帮你整理食物种类与下一餐建议。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Spacer(Modifier.height(Spacing.sm))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stats.foods.map { it.name }.distinct().take(5).joinToString("、"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(Spacing.xxs))
                    Text(
                        mealHint(stats),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (mealPhotos.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                        mealPhotos.forEach { path ->
                            ScanThumbnail(path = path, size = 44.dp)
                        }
                    }
                }
            }

            val dimListState = rememberLazyListState()
            val sortedDims = remember(stats.report.dimensions) {
                stats.report.dimensions.sortedBy {
                    when (it.status) {
                        DietStatus.WARN -> 0
                        DietStatus.INFO -> 1
                        DietStatus.GOOD -> 2
                    }
                }
            }
            Spacer(Modifier.height(Spacing.sm))
            LazyRow(
                state = dimListState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = dimListState),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                contentPadding = PaddingValues(end = Spacing.xs)
            ) {
                if (totalKcal != null) {
                    item(key = "kcal") {
                        val kcalLabel = if (dailyTarget != null) "约 $totalKcal/${dailyTarget.kcal.toInt()} kcal"
                        else "约 $totalKcal kcal"
                        HomeMetricPill(
                            text = kcalLabel,
                            fg = MaterialTheme.extraColors.warmAccent,
                            bg = MaterialTheme.extraColors.warmContainer
                        )
                    }
                }
                items(sortedDims, key = { it.id }) { dim ->
                    val dotColor = dietStatusColor(dim.status)
                    val pillBg = when (dim.status) {
                        DietStatus.GOOD -> MaterialTheme.extraColors.successContainer.copy(alpha = 0.72f)
                        DietStatus.WARN -> MaterialTheme.extraColors.warningContainer
                        DietStatus.INFO -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    Row(
                        modifier = Modifier
                            .clip(Radius.pillShape)
                            .background(pillBg)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            dietDimensionShortLabel(dim.id).ifBlank { dim.title },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (stats.report.special.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "特别关注：" + stats.report.special.joinToString("、") { it.title },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeMetricPill(text: String, fg: Color, bg: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = fg,
        modifier = Modifier
            .clip(Radius.pillShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

private fun mealHint(stats: MealDayStats.Stats): String {
    if (stats.mealCount <= 0) return ""
    val firstTip = stats.report.tips.firstOrNull()
    if (!firstTip.isNullOrBlank()) return "下一餐小贴士：$firstTip"
    val warn = stats.report.dimensions.filter { it.status == DietStatus.WARN }.map { it.title }
    return when {
        warn.isEmpty() -> "今天膳食结构比较均衡，继续保持"
        warn.size <= 2 -> "可补齐：${warn.joinToString("、")}"
        else -> "可补齐：${warn.take(2).joinToString("、")} 等 ${warn.size} 项"
    }
}

/** 最近记录项：支持左滑展开「记一餐 / 删除」快捷操作（Swipe Actions + 弹簧吸附）。 */
@Composable
private fun SwipeableRecentRow(
    item: HistoryEntity,
    onClick: () -> Unit,
    onLogAsMeal: () -> Unit,
    onDelete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val revealPx = with(density) { 128.dp.toPx() }
    val offset = remember(item.id) { Animatable(0f) }
    val drag = rememberDraggableState { delta ->
        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-revealPx, 0f)) }
    }
    val style = MaterialTheme.appStyle
    val rowRadius = style.cardRadius

    Box(Modifier.fillMaxWidth()) {
        if (offset.value < -2f) {
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(rowRadius))
                    .padding(end = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(64.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable {
                            scope.launch { offset.animateTo(0f) }
                            onLogAsMeal()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("记一餐", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(4.dp))
                Box(
                    Modifier
                        .width(56.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.extraColors.danger)
                        .clickable {
                            scope.launch { offset.snapTo(0f) }
                            onDelete()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        scope.launch {
                            offset.animateTo(
                                targetValue = if (offset.value < -revealPx * 0.42f) -revealPx else 0f,
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium)
                            )
                        }
                    }
                )
        ) {
            AppCard(onClick = onClick, contentPadding = Spacing.md) {
                RecentRowContent(item = item)
            }
        }
    }
}

@Composable
private fun RecentRowContent(item: HistoryEntity) {
    val tone = severityTone(item.verdictLevel)
    val hasPhoto = !ImagePaths.primary(item.imagePath).isNullOrBlank()
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasPhoto) {
            ScanThumbnail(path = item.imagePath, size = 44.dp)
            Spacer(Modifier.width(Spacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.title.ifBlank { if (item.isIngredients) "配料表" else "食品" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                formatTime(item.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        if (item.verdictTitle.isNotBlank()) {
            StatusBadge(
                text = ScanSessions.displayVerdictTitle(item.verdictTitle),
                tone = tone,
                modifier = Modifier.widthIn(max = 132.dp)
            )
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(start = Spacing.xs)
        )
    }
}

private fun formatTime(ts: Long): String {
    val now = System.currentTimeMillis()
    val sameDay = (now - ts) < 24L * 3600 * 1000
    val fmt = if (sameDay) "HH:mm" else "M月d日 HH:mm"
    return SimpleDateFormat(fmt, Locale.CHINA).format(Date(ts))
}

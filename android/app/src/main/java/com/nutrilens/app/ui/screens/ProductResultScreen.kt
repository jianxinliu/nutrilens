package com.nutrilens.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.ProductInfo
import com.nutrilens.app.data.ScanSessions
import com.nutrilens.app.ui.MemoryAlertCard
import com.nutrilens.app.vm.MemoryAlert
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.AuroraThinkingOrb
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.ScrollProgressBar
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.StatusTone
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.extraColors
import com.nutrilens.engine.Additive
import com.nutrilens.engine.AdditiveLibrary
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.BuyGuide
import com.nutrilens.engine.BuyGuideLibrary
import com.nutrilens.engine.FoodStandard
import com.nutrilens.engine.FoodStandardLibrary
import com.nutrilens.engine.IngredientAnalysis
import com.nutrilens.engine.NutritionLabelFocus
import com.nutrilens.engine.ProcessingLevel

/**
 * 识别结果页：先结论，再关键事实，再品类怎么选；细节默认收起。
 * 添加剂可点进百科；匹配到品类时展示目的/健康/效果/经济四维选购要点。
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProductResultScreen(
    product: ProductInfo,
    nutrition: AnalysisResult?,
    ingredients: IngredientAnalysis?,
    imagePath: String?,
    review: String?,
    reviewLoading: Boolean,
    reviewError: String?,
    onRetryReview: () -> Unit,
    onBack: () -> Unit,
    onOpenAi: () -> Unit = {},
    aiConfigured: Boolean = true,
    onOpenStandard: (String) -> Unit = {},
    onOpenAdditive: (String) -> Unit = {},
    onLogAsMeal: (() -> Unit)? = null,
    // 数据来源说明由调用方给出（看图识别、条码库等）；没给就只说页面本身在做什么
    sourceLabel: String = "",
    memoryAlerts: List<MemoryAlert> = emptyList()
) {
    val standards = remember(product.standardCode) { FoodStandardLibrary.matchLabel(product.standardCode) }
    val buyGuide = remember(product.name, product.standardCode) {
        BuyGuideLibrary.match(product.name, product.standardCode)
    }
    var showDetails by remember { mutableStateOf(false) }
    var previewAdditive by remember { mutableStateOf<Additive?>(null) }
    var previewStandard by remember { mutableStateOf<FoodStandard?>(null) }
    val handleAdditiveTap: (String) -> Unit = { name ->
        val matches = AdditiveLibrary.search(name)
        val q = name.trim().lowercase()
        val found = matches.firstOrNull {
            it.name.lowercase() == q || it.aliases.any { a -> a.lowercase() == q }
        } ?: matches.firstOrNull()
        if (found != null) previewAdditive = found else onOpenAdditive(name)
    }
    val handleStandardTap: (String) -> Unit = { code ->
        val found = FoodStandardLibrary.byCode(code)
        if (found != null) previewStandard = found else onOpenStandard(code)
    }
    val label2027 = remember(nutrition?.per100) {
        nutrition?.takeIf { it.ok }?.per100?.takeIf { it.isNotEmpty() }?.let { NutritionLabelFocus.assess(it) }
    }
    val processing = remember(ingredients?.rawText) {
        ingredients?.takeIf { it.ok && it.rawText.isNotBlank() }
            ?.let { ProcessingLevel.assess(it.rawText, it.additives.map { a -> a.name }) }
    }

    val scrollState = rememberScrollState()
    // 顶栏自带水平内边距，放在内容的内边距容器之外，返回键才与其他二级页对齐
    Column(
        Modifier.fillMaxSize()
    ) {
    AppTopBar(
        title = product.name.ifBlank { "识别结果" },
        subtitle = sourceLabel.ifBlank { "营养标签分析" },
        onBack = onBack
    )
    ScrollProgressBar(scrollState = scrollState)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = Spacing.screenH)
    ) {
        Spacer(Modifier.height(Spacing.sm))

        if (imagePath != null) {
            AppCard(contentPadding = Spacing.sm) {
                ScanImagePreview(imagePath, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(Spacing.md))
        }

        // 1. 结论
        ConclusionCard(
            nutrition = nutrition,
            ingredients = ingredients,
            review = review,
            reviewLoading = reviewLoading,
            reviewError = reviewError,
            onRetryReview = onRetryReview
        )
        Spacer(Modifier.height(Spacing.md))

        // 2. 关键事实（少而硬）
        KeyFactsCard(nutrition = nutrition, ingredients = ingredients, onOpenAdditive = handleAdditiveTap)
        Spacer(Modifier.height(Spacing.md))

        // 2.1 糖与饱和脂肪、加工程度：解释「标签上有什么、算什么档」，不改结论口径
        if (label2027 != null) {
            SugarFatCard(label2027)
            Spacer(Modifier.height(Spacing.md))
        }
        if (processing != null) {
            ProcessingCard(processing)
            Spacer(Modifier.height(Spacing.md))
        }
        if (memoryAlerts.isNotEmpty()) {
            MemoryAlertCard(memoryAlerts)
            Spacer(Modifier.height(Spacing.md))
        }

        // 3. 品类怎么选（匹配到才显示）
        if (buyGuide != null) {
            BuyGuideCard(buyGuide)
            Spacer(Modifier.height(Spacing.md))
        }

        // 4. 细节（默认收起，渐进披露平滑展开）
        TextButton(onClick = { showDetails = !showDetails }) {
            Text(if (showDetails) "收起产品与配料细节" else "查看产品、营养与配料细节")
        }
        AnimatedVisibility(
            visible = showDetails,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Spacer(Modifier.height(Spacing.sm))
                ProductInfoCard(product = product, standards = standards, onOpenStandard = handleStandardTap)
                if (nutrition != null) {
                    Spacer(Modifier.height(Spacing.md))
                    NutritionDetailCard(nutrition)
                }
                if (ingredients != null) {
                    Spacer(Modifier.height(Spacing.md))
                    IngredientsDetailCard(ingredients = ingredients, onOpenAdditive = handleAdditiveTap)
                }
            }
        }

        if (onLogAsMeal != null && aiConfigured) {
            Spacer(Modifier.height(Spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SecondaryButton(
                    text = "记入今日饮食",
                    onClick = onLogAsMeal,
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    text = "继续问 AI",
                    onClick = onOpenAi,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            if (onLogAsMeal != null) {
                Spacer(Modifier.height(Spacing.md))
                SecondaryButton(
                    text = "吃了这个？一键记入今日饮食",
                    onClick = onLogAsMeal,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (aiConfigured) {
                Spacer(Modifier.height(Spacing.sm))
                PrimaryButton(text = "继续问 AI", onClick = onOpenAi, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(Spacing.xxxl))
    }
    }

    // 添加剂速查 Bottom Sheet：不打断当前结果页阅读，需要更多说明再跳转百科
    previewAdditive?.let { item ->
        ModalBottomSheet(onDismissRequest = { previewAdditive = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl)
                    .padding(bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(text = item.category, tone = StatusTone.INFO)
                }
                if (item.function.isNotBlank()) {
                    Text(item.function, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                }
                if (item.safetyNote.isNotBlank()) {
                    Text(item.safetyNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.sensitiveGroups.isNotEmpty()) {
                    Text(
                        "留意人群：${item.sensitiveGroups.joinToString("、")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extraColors.warning
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
                SecondaryButton(
                    text = "在添加剂百科中查看完整条目 ›",
                    onClick = {
                        val q = item.name
                        previewAdditive = null
                        onOpenAdditive(q)
                    }
                )
            }
        }
    }

    // 执行标准速查 Bottom Sheet
    previewStandard?.let { std ->
        ModalBottomSheet(onDismissRequest = { previewStandard = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl)
                    .padding(bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        std.fullCode,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(text = std.kind, tone = StatusTone.INFO)
                }
                Text(std.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                if (std.scope.isNotBlank()) {
                    Text(std.scope, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                std.keyPoints.take(4).forEach { kp ->
                    Text("· $kp", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
                if (std.howToPick.isNotBlank()) {
                    Text("选购参考：${std.howToPick}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(Spacing.xs))
                SecondaryButton(
                    text = "在食品标准百科中查看详情 ›",
                    onClick = {
                        val code = std.code
                        previewStandard = null
                        onOpenStandard(code)
                    }
                )
            }
        }
    }
}

/** 本地规则给出的一个状态标签。 */
internal data class VerdictChip(val text: String, val level: String)

/**
 * 结论卡只有一个结论位：[aiLeads] 为真时结论是 AI 解读，[chips] 只作依据并写明评的范围；
 * 否则 [chips] 就是结论。
 */
internal data class ConclusionSlot(val aiLeads: Boolean, val chips: List<VerdictChip>)

internal fun conclusionSlot(
    review: String?,
    reviewLoading: Boolean,
    nutrition: VerdictChip?,
    ingredients: VerdictChip?
): ConclusionSlot {
    val aiLeads = !reviewLoading && !review.isNullOrBlank()
    fun chip(scope: String, c: VerdictChip): VerdictChip {
        val title = ScanSessions.displayVerdictTitle(c.text)
        return c.copy(text = if (aiLeads) "$scope：$title" else title)
    }
    return ConclusionSlot(
        aiLeads,
        listOfNotNull(nutrition?.let { chip("营养表", it) }, ingredients?.let { chip("配料", it) })
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConclusionCard(
    nutrition: AnalysisResult?,
    ingredients: IngredientAnalysis?,
    review: String?,
    reviewLoading: Boolean,
    reviewError: String?,
    onRetryReview: () -> Unit
) {
    AppCard(
        containerColor = MaterialTheme.extraColors.editorialSurface,
        elevated = false,
        accentGradientBorder = true
    ) {
        Text("综合判断 · 值不值得买", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(Spacing.xs))
        val slot = conclusionSlot(
            review,
            reviewLoading,
            nutrition?.let { VerdictChip(it.verdict.title, it.verdict.level) },
            ingredients?.let { VerdictChip(it.verdictTitle, it.verdictLevel) }
        )
        if (!slot.aiLeads) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                slot.chips.forEach { StatusBadge(it.text, severityTone(it.level)) }
            }
            Spacer(Modifier.height(Spacing.sm))
        }
        when {
            reviewLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                AuroraThinkingOrb(size = 18.dp)
                Text("正在综合分析营养、配料与执行标准…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            !review.isNullOrBlank() -> Text(review.replace("**", "").trim(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            reviewError != null -> Text(reviewError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extraColors.danger)
            else -> Text("根据营养、配料、标准与厂家信息给出简短判断", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (slot.aiLeads && slot.chips.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Text("依据", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xxs))
            // 依据用中性色，避免带状态色的标签读起来像第二个结论
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                slot.chips.forEach { StatusBadge(it.text, StatusTone.NEUTRAL) }
            }
        }
        if (!reviewLoading && (review.isNullOrBlank() || reviewError != null)) {
            TextButton(onClick = onRetryReview, modifier = Modifier.padding(top = Spacing.xs)) {
                Text(if (reviewError == null) "生成解读" else "重试")
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "识别与解读仅供参考，不构成医疗或营养建议；数值以包装标示为准。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyFactsCard(
    nutrition: AnalysisResult?,
    ingredients: IngredientAnalysis?,
    onOpenAdditive: (String) -> Unit
) {
    if (nutrition == null && ingredients == null) return
    AppCard {
        SectionHeader(title = "关键信息")
        Spacer(Modifier.height(Spacing.sm))
        if (nutrition != null) {
            // 2x2 Bento 核心指标卡（能量 / 蛋白质 / 钠 / 糖或脂肪），没标显示「—」不冒充 0
            val fourthLabel = if (nutrition.per100["sugar"] != null) "糖" else "脂肪"
            val fourthVal = (nutrition.per100["sugar"] ?: nutrition.per100["fat"])?.let { trim(it) } ?: "—"
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    MacroValue("能量 / 100g", nutrition.per100["energy"]?.let { it.toInt().toString() } ?: "—", "kJ", Modifier.weight(1f))
                    MacroValue("蛋白质 / 100g", nutrition.per100["protein"]?.let { trim(it) } ?: "—", "g", Modifier.weight(1f), accent = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    MacroValue("钠 / 100g", nutrition.per100["sodium"]?.let { it.toInt().toString() } ?: "—", "mg", Modifier.weight(1f))
                    MacroValue("$fourthLabel / 100g", fourthVal, "g", Modifier.weight(1f))
                }
            }
            val warn = nutrition.warnings.take(2)
            if (warn.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.sm))
                warn.forEach { a ->
                    Text("· ${a.name}：${a.msg}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (ingredients != null) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "配料 ${ingredients.items.size} 项 · 添加剂 ${ingredients.additives.size} 种",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (ingredients.additives.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    ingredients.additives.take(12).forEach { a ->
                        Text(
                            a.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onOpenAdditive(a.name) }
                                .padding(horizontal = Spacing.sm, vertical = 4.dp)
                        )
                    }
                }
                Text("点名称可查看百科", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val allergens = ingredients.insights.allergens.keys
            if (allergens.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Text("含致敏物质：${allergens.joinToString("、")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BuyGuideCard(guide: BuyGuide) {
    AppCard {
        SectionHeader(title = "${guide.title}怎么选", subtitle = "目的 · 健康 · 效果 · 经济")
        Spacer(Modifier.height(Spacing.sm))
        GuideLine("目的", guide.purpose)
        GuideLine("健康", guide.health)
        GuideLine("效果", guide.effect)
        GuideLine("经济", guide.economy)
        Spacer(Modifier.height(Spacing.xs))
        Text("按品类给的通用选购要点，不评价具体品牌。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GuideLine(label: String, text: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProductInfoCard(
    product: ProductInfo,
    standards: List<com.nutrilens.engine.FoodStandard>,
    onOpenStandard: (String) -> Unit
) {
    if (listOf(product.manufacturer, product.standardCode, product.netContent, product.shelfLife, product.storage).all { it.isBlank() }) return
    AppCard {
        SectionHeader(title = "产品信息")
        Spacer(Modifier.height(Spacing.xs))
        InfoRow("生产厂家", product.manufacturer)
        if (product.standardCode.isNotBlank()) {
            val codes = standards.map { it.code }.ifEmpty { FoodStandardLibrary.extractCodes(product.standardCode).take(3) }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("执行标准", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                Text(product.standardCode, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(Spacing.xs))
                codes.take(2).forEach { code ->
                    val known = FoodStandardLibrary.byCode(code)
                    TextButton(
                        onClick = { onOpenStandard(code) },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(if (known != null) "查看 ›" else "补充 ›", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            standards.firstOrNull()?.let { std ->
                Text("${std.title}（${std.kind}）", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 72.dp))
            }
        }
        InfoRow("净含量", product.netContent)
        InfoRow("保质期", product.shelfLife)
        InfoRow("贮存条件", product.storage)
    }
}

@Composable
private fun NutritionDetailCard(nutrition: AnalysisResult) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(title = "营养成分", modifier = Modifier.weight(1f))
            StatusBadge(nutrition.verdict.title, severityTone(nutrition.verdict.level))
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(nutrition.verdict.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (nutrition.warnings.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            nutrition.warnings.take(5).forEach { a ->
                Text("· ${a.name}：${a.msg}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngredientsDetailCard(ingredients: IngredientAnalysis, onOpenAdditive: (String) -> Unit) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(title = "配料与添加剂", modifier = Modifier.weight(1f))
            StatusBadge(ingredients.verdictTitle, severityTone(ingredients.verdictLevel))
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(ingredients.verdictSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (ingredients.additives.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ingredients.additives.forEach { a ->
                    Text(
                        a.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { onOpenAdditive(a.name) }
                            .padding(horizontal = Spacing.sm, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun MacroValue(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(" $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun trim(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)

/**
 * 糖与饱和脂肪：只说明「标没标、算什么档」，不改变上面的结论。
 */
@Composable
private fun SugarFatCard(report: NutritionLabelFocus.Report) {
    AppCard {
        Text(
            "糖与饱和脂肪",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(Spacing.sm))
        if (report.missing.isEmpty()) {
            Text(
                "能量、蛋白质、脂肪、饱和脂肪、碳水、糖、钠都标了。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                "标签上没标：${report.missing.joinToString("、")}。很多包装目前只标能量和四大项，看不到不代表不合格。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(Spacing.sm))
        val sugar = report.sugarPer100
        val satFat = report.saturatedFatPer100
        if (sugar != null) {
            Text(
                "糖 ${sugar.trimZero()} g/100g · ${report.sugarLevel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (satFat != null) {
            Text(
                "饱和脂肪 ${satFat.trimZero()} g/100g · ${report.saturatedFatLevel}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "以上只是标签数值的分档参考，不是「合格/不合格」判断。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 加工程度（NOVA）：只看配料与添加剂，说明「配方有多工业化」，不等于有害。 */
/** 加工程度徽标的文字与色调。依据不足时分组只是占位，不能把它的名称当结论显示。 */
internal fun processingBadge(finding: ProcessingLevel.Finding): Pair<String, StatusTone> = when {
    finding.insufficient -> "无法判断" to StatusTone.NEUTRAL
    finding.group == com.nutrilens.engine.NovaGroup.FOUR -> finding.group.label to StatusTone.WARNING
    finding.group == com.nutrilens.engine.NovaGroup.THREE -> finding.group.label to StatusTone.NEUTRAL
    else -> finding.group.label to StatusTone.SUCCESS
}

@Composable
private fun ProcessingCard(finding: ProcessingLevel.Finding) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "加工程度",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            val (badgeText, badgeTone) = processingBadge(finding)
            StatusBadge(text = badgeText, tone = badgeTone)
        }
        Spacer(Modifier.height(Spacing.sm))
        if (finding.markers.isNotEmpty()) {
            Text(
                "配方里出现了：${finding.markers.take(3).joinToString("、")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(Spacing.xs))
        }
        Text(
            finding.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun Double.trimZero(): String =
    if (this == toLong().toDouble()) toLong().toString() else String.format(java.util.Locale.ROOT, "%.1f", this)

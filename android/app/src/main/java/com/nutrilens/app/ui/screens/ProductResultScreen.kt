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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ai.ProductInfo
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.ScanImagePreview
import com.nutrilens.app.ui.components.AppCard
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SectionHeader
import com.nutrilens.app.ui.components.StatusBadge
import com.nutrilens.app.ui.components.severityTone
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.engine.AnalysisResult
import com.nutrilens.engine.FoodStandardLibrary
import com.nutrilens.engine.IngredientAnalysis

/**
 * 一次拍照的综合结果：产品信息（厂家/标准/净含量）+ 营养分析 + 配料分析 + 综合购买建议。
 * 三个板块各自可缺失（照片里只有其中一部分时）。
 */
@OptIn(ExperimentalLayoutApi::class)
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
    sourceLabel: String = "由 AI 看图识别"
) {
    val standards = remember(product.standardCode) { FoodStandardLibrary.matchLabel(product.standardCode) }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenH)
    ) {
        Spacer(Modifier.height(Spacing.sm))
        AppTopBar(
            title = product.name.ifBlank { "识别结果" },
            subtitle = sourceLabel,
            onBack = onBack
        )
        Spacer(Modifier.height(Spacing.md))

        if (imagePath != null) {
            AppCard(contentPadding = Spacing.sm) {
                ScanImagePreview(imagePath, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(Spacing.md))
        }

        // 一、产品信息
        if (listOf(product.manufacturer, product.standardCode, product.netContent, product.shelfLife, product.storage).any { it.isNotBlank() }) {
            AppCard {
                SectionHeader(title = "产品信息")
                Spacer(Modifier.height(Spacing.xs))
                InfoRow("生产厂家", product.manufacturer)
                if (product.standardCode.isNotBlank()) {
                    val codes = standards.map { it.code }.ifEmpty { FoodStandardLibrary.extractCodes(product.standardCode).take(3) }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "执行标准",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(72.dp)
                        )
                        Text(
                            product.standardCode,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        codes.take(2).forEach { code ->
                            val known = FoodStandardLibrary.byCode(code)
                            TextButton(
                                onClick = { onOpenStandard(code) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    if (known != null) "查看 ›" else "补充 ›",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    standards.firstOrNull()?.let { std ->
                        Text(
                            "${std.title}（${std.kind}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 72.dp)
                        )
                    }
                }
                InfoRow("净含量", product.netContent)
                InfoRow("保质期", product.shelfLife)
                InfoRow("贮存条件", product.storage)
            }
            Spacer(Modifier.height(Spacing.md))
        }

        // 二、营养分析
        if (nutrition != null) {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader(title = "营养成分", modifier = Modifier.weight(1f))
                    StatusBadge(nutrition.verdict.title, severityTone(nutrition.verdict.level))
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    nutrition.verdict.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                    MacroValue("能量", (nutrition.per100["energy"] ?: 0.0).toInt().toString(), "kJ", Modifier.weight(1f))
                    MacroValue("钠", (nutrition.per100["sodium"] ?: 0.0).toInt().toString(), "mg", Modifier.weight(1f))
                    MacroValue("糖", trim(nutrition.per100["sugar"] ?: 0.0), "g", Modifier.weight(1f))
                }
                val warn = nutrition.warnings.take(3)
                if (warn.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    warn.forEach { a ->
                        Text(
                            "· ${a.name}：${a.msg}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }

        // 三、配料与添加剂
        if (ingredients != null) {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionHeader(title = "配料与添加剂", modifier = Modifier.weight(1f))
                    StatusBadge(ingredients.verdictTitle, severityTone(ingredients.verdictLevel))
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    ingredients.verdictSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "配料 ${ingredients.items.size} 项 · 添加剂 ${ingredients.additives.size} 种",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (ingredients.additives.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.sm))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        ingredients.additives.take(12).forEach { a ->
                            Text(
                                a.name,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = Spacing.sm, vertical = 2.dp)
                            )
                        }
                    }
                }
                val allergens = ingredients.insights.allergens.keys
                if (allergens.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "含致敏物质：${allergens.joinToString("、")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }

        // 四、综合解读
        SectionHeader(title = "值不值得买")
        Spacer(Modifier.height(Spacing.sm))
        AppCard(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
            when {
                reviewLoading -> Text("正在综合分析…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                review != null -> Text(review.replace("**", "").trim(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                reviewError != null -> Text(reviewError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                else -> Text("根据营养、配料、标准与厂家信息给出简短判断", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            if (!reviewLoading && (review == null || reviewError != null)) {
                TextButton(onClick = onRetryReview, modifier = Modifier.padding(top = Spacing.xs)) {
                    Text(if (reviewError == null) "生成解读" else "重试")
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "识别与解读仅供参考，不构成医疗或营养建议；数值以包装标示为准。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }

        if (aiConfigured) {
            Spacer(Modifier.height(Spacing.md))
            PrimaryButton(text = "继续问 AI", onClick = onOpenAi, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(Spacing.xxxl))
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
private fun MacroValue(label: String, value: String, unit: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(" $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun trim(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.1f", v)

package com.nutrilens.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.theme.BrandGreen500
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.SciBlue500
import com.nutrilens.app.ui.theme.Sizes
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors

/**
 * 通用卡片：自动读取 [MaterialTheme.appStyle] 换肤：
 * - 温润便当：大圆角 + 轻柔投影 + 顶边 1px 镜面高光
 * - 极光玻璃：半透明磨砂玻璃面 + 细亮描边（可选渐变微光边）
 * - 手账粗野：2dp 粗墨描边 + 4dp 硬偏移阴影
 * 可点击时自动附带弹簧按压缩放。
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = Spacing.lg,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    border: Boolean = false,
    elevated: Boolean = true,
    accentGradientBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style.style == VisualStyle.NEO
    val isAurora = style.style == VisualStyle.AURORA
    val shape = RoundedCornerShape(style.cardRadius)
    val isDefaultSurface = containerColor == MaterialTheme.colorScheme.surface

    val resolvedColor = when {
        isAurora && isDefaultSurface -> containerColor.copy(alpha = if (isDark) 0.70f else 0.76f)
        else -> containerColor
    }
    val stroke = when {
        isNeo -> BorderStroke(style.borderWidth, MaterialTheme.colorScheme.outline)
        accentGradientBorder && style.useGradientAccentBorder -> BorderStroke(
            1.4.dp,
            Brush.linearGradient(
                listOf(
                    BrandGreen500.copy(alpha = if (isDark) 0.72f else 0.62f),
                    Terracotta500.copy(alpha = if (isDark) 0.62f else 0.50f),
                    SciBlue500.copy(alpha = if (isDark) 0.68f else 0.52f)
                )
            )
        )
        border -> BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary)
        isAurora && isDark -> BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
        isAurora -> BorderStroke(1.dp, Color.White.copy(alpha = 0.80f))
        isDark && isDefaultSurface -> BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f))
        !isDark && isDefaultSurface && elevated -> BorderStroke(0.75.dp, Color(0xFF2D241A).copy(alpha = 0.06f))
        else -> null
    }
    val neoShadowColor = if (isDark) Color.Black.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline
    val useSoftShadow = !isNeo && elevated && isDefaultSurface
    val softShadowColor = if (isDark) Color.Black.copy(alpha = if (isAurora) 0.52f else 0.36f)
    else Color(0xFF2D241A).copy(alpha = 0.085f)
    val base = modifier
        .fillMaxWidth()
        .padding(
            end = if (isNeo && elevated) style.hardShadowOffset else 0.dp,
            bottom = if (isNeo && elevated) style.hardShadowOffset else 0.dp
        )
        .neoHardShadow(
            cornerRadius = style.cardRadius,
            offset = if (isNeo && elevated) style.hardShadowOffset else 0.dp,
            color = neoShadowColor
        )
        .diffusedShadow(
            color = softShadowColor,
            cornerRadius = style.cardRadius,
            blurRadius = 18.dp,
            offsetY = 7.dp,
            spread = (-4).dp,
            enabled = useSoftShadow
        )
    val m = if (onClick != null) base.clip(shape).springClickable(onClick = onClick) else base
    Surface(
        modifier = m,
        shape = shape,
        color = resolvedColor,
        shadowElevation = 0.dp,
        border = stroke
    ) {
        Column(
            Modifier
                .specularTopHighlight(enabled = style.useSpecularHighlight && elevated, isDark = isDark)
                .padding(contentPadding),
            content = content
        )
    }
}

/** 杂志风扁平批注卡：用于温和贴士、AI 评价摘要与非强打扰提示。 */
@Composable
fun EditorialNoteCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.extraColors.editorialSurface,
    contentPadding: Dp = Spacing.md,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    AppCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = contentPadding,
        containerColor = containerColor,
        border = false,
        elevated = false,
        content = content
    )
}

/** 分组标题：主标题 + 可选副标题 + 右侧操作。 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().padding(top = Spacing.xs, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.xxs)
                )
            }
        }
        if (trailing != null) trailing()
    }
}

/**
 * 随视觉风格自适应的图标磁贴：
 * - 温润便当：轻黏土柔和斜向高光 + 浅色微影
 * - 极光玻璃：半透明磨砂底 + 细亮玻璃边
 * - 手账粗野：高饱和贴纸底 + 粗墨描边 + 硬偏移阴影
 */
@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    container: Color = MaterialTheme.colorScheme.primaryContainer,
    size: Dp = Sizes.iconTile
) {
    val style = MaterialTheme.appStyle.style
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style == VisualStyle.NEO
    val isAurora = style == VisualStyle.AURORA
    val corner = when (style) {
        VisualStyle.NEO -> 9.dp
        VisualStyle.AURORA -> (size * 0.30f).coerceAtLeast(10.dp)
        VisualStyle.BENTO -> (size * 0.28f).coerceAtLeast(10.dp)
    }
    val shape = RoundedCornerShape(corner)
    val neoShadow = if (isDark) Color.Black.copy(alpha = 0.72f) else MaterialTheme.colorScheme.outline
    val stroke = when {
        isNeo -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        isAurora && isDark -> BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
        isAurora -> BorderStroke(1.dp, Color.White.copy(alpha = 0.80f))
        !isDark -> BorderStroke(0.8.dp, Color.White.copy(alpha = 0.75f))
        else -> BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f))
    }
    val surfaceBg = if (isAurora) container.copy(alpha = if (isDark) 0.56f else 0.76f) else container

    Surface(
        modifier = modifier
            .padding(end = if (isNeo) 2.dp else 0.dp, bottom = if (isNeo) 2.dp else 0.dp)
            .size(size)
            .neoHardShadow(cornerRadius = corner, offset = if (isNeo) 2.dp else 0.dp, color = neoShadow)
            .diffusedShadow(
                color = tint.copy(alpha = if (isDark) 0.24f else 0.16f),
                cornerRadius = corner,
                blurRadius = 10.dp,
                offsetY = 3.dp,
                spread = (-2).dp,
                enabled = !isNeo
            ),
        shape = shape,
        color = surfaceBg,
        border = stroke,
        shadowElevation = 0.dp
    ) {
        Box(
            modifier = if (!isNeo) {
                Modifier.background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.10f else 0.42f),
                            Color.Transparent
                        )
                    )
                )
            } else {
                Modifier
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f))
        }
    }
}

/** 设置行：图标 + 主/副标题 + 尾部（开关/箭头/自定义）。 */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    iconContainer: Color = MaterialTheme.colorScheme.primaryContainer,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    trailing: (@Composable () -> Unit)? = null
) {
    val base = modifier.fillMaxWidth().heightIn(min = Sizes.rowMin)
    val m = if (onClick != null) base.clip(Radius.mdShape).clickable { onClick() } else base
    Row(
        m.padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconTile(icon, tint = iconTint, container = iconContainer)
            Spacer(Modifier.width(Spacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(Spacing.sm))
            trailing()
        }
        if (showChevron && trailing == null) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        }
    }
}

/** 分段控制器：自动适配三套视觉风格（磨砂胶囊 / 手账粗框）。 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style.style == VisualStyle.NEO
    val outerShape = RoundedCornerShape(style.smallRadius)
    val innerShape = RoundedCornerShape((style.smallRadius - 4.dp).coerceAtLeast(6.dp))
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = outerShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (style.style == VisualStyle.AURORA) 0.72f else 1f),
        border = if (isNeo) BorderStroke(1.75.dp, MaterialTheme.colorScheme.outline) else null
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp)) {
            options.forEachIndexed { i, label ->
                val selected = i == selectedIndex
                val bg = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(innerShape)
                        .clickable { onSelect(i) },
                    shape = innerShape,
                    color = bg,
                    border = if (selected && isNeo) BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline) else null,
                    shadowElevation = if (selected && !isDark && !isNeo) 1.dp else 0.dp
                ) {
                    Box(
                        Modifier.padding(vertical = Spacing.sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** 主按钮：自适应三套风格（彩色弥散影 / 手账粗框硬影 + 弹性按压）。 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style.style == VisualStyle.NEO
    val bg = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
    val fg = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val radius = style.smallRadius
    val shape = RoundedCornerShape(radius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = if (isNeo && enabled) 3.dp else 0.dp, bottom = if (isNeo && enabled) 3.dp else 0.dp)
            .height(Sizes.button)
            .neoHardShadow(
                cornerRadius = radius,
                offset = if (isNeo && enabled) 3.dp else 0.dp,
                color = if (isDark) Color.Black else MaterialTheme.colorScheme.outline
            )
            .diffusedShadow(
                color = bg.copy(alpha = if (isDark) 0.42f else 0.34f),
                cornerRadius = radius,
                blurRadius = 16.dp,
                offsetY = 6.dp,
                spread = (-4).dp,
                enabled = enabled && !isNeo
            )
            .clip(shape)
            .springClickable(enabled = enabled, onClick = onClick),
        shape = shape,
        color = bg,
        border = if (isNeo) BorderStroke(1.75.dp, MaterialTheme.colorScheme.outline) else null,
        shadowElevation = 0.dp
    ) {
        Row(
            Modifier.specularTopHighlight(enabled = style.useSpecularHighlight && enabled, isDark = false),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.sm))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
        }
    }
}

/** 次按钮：自适应三套风格，带弹性按压。 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val style = MaterialTheme.appStyle
    val isNeo = style.style == VisualStyle.NEO
    val isAurora = style.style == VisualStyle.AURORA
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainer
        isAurora -> MaterialTheme.colorScheme.surface.copy(alpha = if (MaterialTheme.extraColors.isDark) 0.72f else 0.80f)
        isNeo -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val radius = style.smallRadius
    val shape = RoundedCornerShape(radius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(Sizes.button)
            .clip(shape)
            .springClickable(enabled = enabled, onClick = onClick),
        shape = shape,
        color = bg,
        border = when {
            isNeo -> BorderStroke(1.75.dp, MaterialTheme.colorScheme.outline)
            isAurora -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            else -> null
        }
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.sm))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, color = fg)
        }
    }
}

enum class StatusTone { SUCCESS, WARNING, DANGER, INFO, NEUTRAL }

/** severity（good/warn/bad）→ 语义色 tone */
fun severityTone(level: String): StatusTone = when (level) {
    "good" -> StatusTone.SUCCESS
    "warn" -> StatusTone.WARNING
    "bad" -> StatusTone.DANGER
    else -> StatusTone.NEUTRAL
}

/** 状态徽标：小圆点 + 文字，手账新粗野下带细墨描边。 */
@Composable
fun StatusBadge(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    val extra = MaterialTheme.extraColors
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val fg: Color
    val bg: Color
    when (tone) {
        StatusTone.SUCCESS -> { fg = extra.onSuccessContainer; bg = extra.successContainer }
        StatusTone.WARNING -> { fg = extra.onWarningContainer; bg = extra.warningContainer }
        StatusTone.DANGER -> { fg = extra.onDangerContainer; bg = extra.dangerContainer }
        StatusTone.INFO -> { fg = extra.info; bg = extra.infoContainer }
        StatusTone.NEUTRAL -> { fg = MaterialTheme.colorScheme.onSurfaceVariant; bg = MaterialTheme.colorScheme.surfaceContainerHigh }
    }
    Surface(
        modifier = modifier,
        shape = Radius.pillShape,
        color = bg,
        border = if (isNeo) BorderStroke(1.25.dp, MaterialTheme.colorScheme.outline) else null
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
            Spacer(Modifier.width(6.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** 页面顶栏：可选返回、标题、副标题、右侧操作。 */
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            val style = MaterialTheme.appStyle
            val isNeo = style.style == VisualStyle.NEO
            Surface(
                modifier = Modifier
                    .size(40.dp)
                    .neoHardShadow(
                        cornerRadius = 20.dp,
                        offset = if (isNeo) 2.dp else 0.dp,
                        color = if (MaterialTheme.extraColors.isDark) Color.Black else MaterialTheme.colorScheme.outline
                    )
                    .clip(CircleShape)
                    .springClickable(onClick = onBack),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (style.style == VisualStyle.AURORA) 0.78f else 0.92f),
                border = BorderStroke(
                    if (isNeo) 1.75.dp else 0.75.dp,
                    if (isNeo) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(Spacing.sm))
        } else {
            Spacer(Modifier.width(Spacing.sm))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (actions != null) actions()
    }
}

/** 空状态：柔和圆底图标 + 标题 + 说明 + 可选操作。 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier.fillMaxWidth().padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(Spacing.md))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        if (subtitle != null) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (action != null) {
            Spacer(Modifier.height(Spacing.lg))
            action()
        }
    }
}

/** 细分隔线 */
@Composable
fun AppDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier.fillMaxWidth(), thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
}

/** 搜索框：自动适配三套视觉风格（磨砂半透 / 暖纸弥散影 / 手账粗框硬影）。 */
@Composable
fun EditorialSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = style.style == VisualStyle.NEO
    val isAurora = style.style == VisualStyle.AURORA
    val shape = RoundedCornerShape(style.smallRadius)
    val bg = when {
        isAurora -> MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.72f else 0.80f)
        else -> MaterialTheme.colorScheme.surface
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(end = if (isNeo) 3.dp else 0.dp, bottom = if (isNeo) 3.dp else 0.dp)
            .neoHardShadow(
                cornerRadius = style.smallRadius,
                offset = if (isNeo) 3.dp else 0.dp,
                color = if (isDark) Color.Black else MaterialTheme.colorScheme.outline
            )
            .diffusedShadow(
                color = if (isDark) Color.Black.copy(alpha = 0.35f) else Color(0xFF2D241A).copy(alpha = 0.06f),
                cornerRadius = style.smallRadius,
                blurRadius = 14.dp,
                offsetY = 5.dp,
                spread = (-3).dp,
                enabled = !isNeo
            ),
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        singleLine = true,
        shape = shape,
        leadingIcon = {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "清除",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else null,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = bg,
            unfocusedContainerColor = bg,
            focusedBorderColor = if (isNeo) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            unfocusedBorderColor = if (isNeo) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    )
}

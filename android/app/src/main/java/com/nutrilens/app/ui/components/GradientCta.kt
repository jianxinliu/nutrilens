package com.nutrilens.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.theme.BrandGreen600
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.Terracotta700
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors

enum class CtaStyle { BOTANICAL, WARM }

/**
 * 杂志风主行动卡（自适应三套视觉风格）：
 * BOTANICAL（鼠尾草深绿）用于包装识别，WARM（陶土暖橘）用于饮食记录，
 * 按压带弹性微缩，Neobrutalism 下切换粗墨描边 + 硬偏移阴影。
 */
@Composable
fun GradientCta(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    style: CtaStyle = CtaStyle.BOTANICAL
) {
    val appStyle = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val isNeo = appStyle.style == VisualStyle.NEO
    val colors = when (style) {
        CtaStyle.BOTANICAL -> if (isDark) listOf(Color(0xFF214A37), Color(0xFF2F6B4C)) else listOf(BrandGreen700, BrandGreen600)
        CtaStyle.WARM -> if (isDark) listOf(Color(0xFF8C3F21), Color(0xFFB35731)) else listOf(Terracotta700, Terracotta500)
    }
    val fg = Color(0xFFF6F1EA)
    val brush = Brush.linearGradient(colors)
    val radius = if (isNeo) appStyle.cardRadius else if (compact) 22.dp else 26.dp
    val shape = RoundedCornerShape(radius)
    val stroke = when {
        isNeo -> BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        else -> BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f))
    }

    val glowColor = if (style == CtaStyle.BOTANICAL) BrandGreen700 else Terracotta700

    Surface(
        modifier = modifier
            .padding(end = if (isNeo) appStyle.hardShadowOffset else 0.dp, bottom = if (isNeo) appStyle.hardShadowOffset else 0.dp)
            .height(if (compact) 124.dp else 152.dp)
            .neoHardShadow(
                cornerRadius = radius,
                offset = if (isNeo) appStyle.hardShadowOffset else 0.dp,
                color = if (isDark) Color.Black.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outline
            )
            .diffusedShadow(
                color = glowColor.copy(alpha = if (isDark) 0.45f else 0.36f),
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
        border = stroke
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(brush)
                .specularTopHighlight(enabled = appStyle.useSpecularHighlight, isDark = false)
        ) {
            // 羽化径向柔光（无硬圆弧边缘）
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.10f),
                        radius = size.minDimension * 0.85f
                    ),
                    radius = size.minDimension * 0.85f,
                    center = Offset(size.width * 0.88f, size.height * 0.10f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.95f),
                        radius = size.minDimension * 0.65f
                    ),
                    radius = size.minDimension * 0.65f,
                    center = Offset(size.width * 0.15f, size.height * 0.95f)
                )
            }
            if (compact) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(Spacing.lg),
                    horizontalAlignment = Alignment.Start
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = fg.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    Modifier
                        .fillMaxSize()
                        .padding(Spacing.xl),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall, color = fg)
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = fg.copy(alpha = 0.88f)
                        )
                    }
                    Box(
                        Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
}

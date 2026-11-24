package com.nutrilens.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.Terracotta700
import com.nutrilens.app.ui.theme.extraColors

enum class CtaStyle { BOTANICAL, WARM }

/**
 * 杂志风主行动卡。
 * BOTANICAL（鼠尾草深绿）用于包装识别，WARM（陶土暖橘）用于饮食记录，
 * 搭配轻光晕装饰，避免并排两张卡同质死板。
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
    val isDark = MaterialTheme.extraColors.isDark
    val colors = when (style) {
        CtaStyle.BOTANICAL -> if (isDark) listOf(Color(0xFF1E4935), Color(0xFF2D654A)) else listOf(BrandGreen700, BrandGreen600)
        CtaStyle.WARM -> if (isDark) listOf(Color(0xFF8C3F21), Color(0xFFB35731)) else listOf(Terracotta700, Terracotta500)
    }
    val fg = Color(0xFFFFFBF7)
    val brush = Brush.linearGradient(colors)
    val shape = if (compact) Radius.xlShape else Radius.xxlShape

    Surface(
        modifier = modifier
            .height(if (compact) 124.dp else 152.dp)
            .clip(shape)
            .clickable { onClick() },
        shape = shape,
        color = Color.Transparent,
        shadowElevation = if (isDark) 0.dp else 4.dp
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(brush)
        ) {
            // 柔和几何光斑，增加卡片层次感
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.11f),
                    radius = size.minDimension * 0.62f,
                    center = Offset(size.width * 0.92f, size.height * 0.12f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = size.minDimension * 0.42f,
                    center = Offset(size.width * 0.72f, size.height * 0.95f)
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

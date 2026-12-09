package com.nutrilens.app.ui.components

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.theme.BrandGreen500
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.SciBlue500
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.Terracotta700
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import com.nutrilens.app.ui.theme.extraColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 全应用根背景氛围层（1:1 复刻 Demo 三套风格）：
 * - 温润液态便当：暖纸白底 + 柔和鼠尾草与陶土双团弥散光晕（Mesh Gradient）+ 细微纸质颗粒（Film Grain）
 * - 深色极光玻璃：深炭黑底 + 流动极光光幕（Aurora Gradient）+ 细微颗粒
 * - 手账新粗野：复古暖纸底 + 高辨识度印刷网点（Halftone）
 */
@Composable
fun StyleCanvasBackground(modifier: Modifier = Modifier) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val bgColor = MaterialTheme.colorScheme.background
    val inkColor = MaterialTheme.colorScheme.onBackground

    val drift = if (style.useAuroraFlow) {
        val inf = rememberInfiniteTransition(label = "aurora_drift")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = (PI * 2).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 13000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aurora_phase"
        ).value
    } else 0f

    Canvas(modifier = modifier.fillMaxSize().background(bgColor)) {
        val w = size.width
        val h = size.height

        if (style.useAmbientMesh) {
            val dx = if (style.useAuroraFlow) cos(drift) * w * 0.12f else 0f
            val dy = if (style.useAuroraFlow) sin(drift) * h * 0.06f else 0f

            val greenAlpha = when {
                style.useAuroraFlow && isDark -> 0.40f
                style.useAuroraFlow -> 0.28f
                isDark -> 0.20f
                else -> 0.19f
            }
            val warmAlpha = when {
                style.useAuroraFlow && isDark -> 0.34f
                style.useAuroraFlow -> 0.22f
                isDark -> 0.15f
                else -> 0.15f
            }
            val blueAlpha = when {
                style.useAuroraFlow && isDark -> 0.30f
                style.useAuroraFlow -> 0.20f
                else -> 0f
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(BrandGreen500.copy(alpha = greenAlpha), BrandGreen500.copy(alpha = greenAlpha * 0.25f), Color.Transparent),
                    center = Offset(w * 0.88f + dx, h * 0.06f + dy),
                    radius = w * 0.88f
                ),
                radius = w * 0.88f,
                center = Offset(w * 0.88f + dx, h * 0.06f + dy)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Terracotta500.copy(alpha = warmAlpha), Terracotta500.copy(alpha = warmAlpha * 0.22f), Color.Transparent),
                    center = Offset(w * 0.05f - dx, h * 0.24f - dy),
                    radius = w * 0.80f
                ),
                radius = w * 0.80f,
                center = Offset(w * 0.05f - dx, h * 0.24f - dy)
            )
            if (blueAlpha > 0f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(SciBlue500.copy(alpha = blueAlpha), Color.Transparent),
                        center = Offset(w * 0.62f + dy, h * 0.56f - dx),
                        radius = w * 0.76f
                    ),
                    radius = w * 0.76f,
                    center = Offset(w * 0.62f + dy, h * 0.56f - dx)
                )
            }
        }

        if (style.useFilmGrain) {
            val grainColor = inkColor.copy(alpha = if (isDark) 0.036f else 0.025f)
            val step = 24.dp.toPx()
            val dotR = 0.8.dp.toPx()
            var row = 0
            var y = step * 0.5f
            while (y < h) {
                var col = 0
                var x = step * 0.5f
                while (x < w) {
                    val hash = ((row * 73 + col * 37) xor (row * col)) and 0xF
                    val ox = ((hash - 7) / 14f) * step * 0.65f
                    val oy = ((((hash * 5) and 0xF) - 7) / 14f) * step * 0.65f
                    drawCircle(grainColor, radius = dotR, center = Offset(x + ox, y + oy))
                    x += step
                    col++
                }
                y += step
                row++
            }
        }

        if (style.useHalftone) {
            val dotColor = inkColor.copy(alpha = if (isDark) 0.14f else 0.11f)
            val spacing = 15.dp.toPx()
            val radius = 1.05.dp.toPx()
            var y = spacing * 0.5f
            while (y < h) {
                var x = spacing * 0.5f
                while (x < w) {
                    drawCircle(dotColor, radius = radius, center = Offset(x, y))
                    x += spacing
                }
                y += spacing
            }
        }
    }
}

/**
 * CSS 级向下偏移弥散彩色阴影（BlurMaskFilter）：
 * 缓存 Paint 与 BlurMaskFilter 避免滚动/重绘时逐帧分配原生对象，
 * 彻底消除 Android 原生 Modifier.shadow() 四边发灰的问题。
 */
fun Modifier.diffusedShadow(
    color: Color,
    cornerRadius: Dp,
    blurRadius: Dp = 18.dp,
    offsetY: Dp = 8.dp,
    spread: Dp = (-4).dp,
    enabled: Boolean = true
): Modifier = if (!enabled || color.alpha <= 0.001f) this else composed {
    val density = LocalDensity.current
    val blurPx = with(density) { blurRadius.toPx() }
    val paint = remember(color, blurPx) {
        Paint().apply {
            asFrameworkPaint().apply {
                isAntiAlias = true
                this.color = color.toArgb()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && blurPx > 0f) {
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
            }
        }
    }
    this.drawBehind {
        val spreadPx = spread.toPx()
        val offY = offsetY.toPx()
        val left = -spreadPx
        val top = offY - spreadPx
        val right = size.width + spreadPx
        val bottom = size.height + offY + spreadPx
        if (right <= left || bottom <= top) return@drawBehind
        val r = cornerRadius.toPx()
        drawIntoCanvas { canvas ->
            canvas.drawRoundRect(left, top, right, bottom, r, r, paint)
        }
    }
}

/** 顶部滚动阅读进度细线（Scroll Progress）。 */
@Composable
fun ScrollProgressBar(
    scrollState: ScrollState,
    modifier: Modifier = Modifier
) {
    val max = scrollState.maxValue
    val progress = if (max <= 0) 0f else (scrollState.value.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    if (progress <= 0.005f) return
    val animProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 80),
        label = "scroll_progress"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .background(Color.Transparent)
    ) {
        Box(
            Modifier
                .fillMaxWidth(animProgress)
                .fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(BrandGreen700, Terracotta700)))
        )
    }
}

/** 错峰弹性入场（Staggered Animation + Spring Overshoot）。 */
@Composable
fun StaggeredEntrance(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay((index * 42L).coerceAtMost(240L))
        shown = true
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "stagger_alpha_$index"
    )
    val offsetY by animateDpAsState(
        targetValue = if (shown) 0.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "stagger_y_$index"
    )
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY.toPx()
        }
    ) {
        content()
    }
}

/** 按压弹性微缩（桌面 3D Tilt / Hover Lift 的移动端触控转译）。 */
fun Modifier.springClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "press_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = androidx.compose.material3.ripple(),
            enabled = enabled,
            onClick = onClick
        )
}

/** 手账新粗野硬偏移阴影。 */
fun Modifier.neoHardShadow(
    cornerRadius: Dp,
    offset: Dp,
    color: Color
): Modifier = if (offset <= 0.dp) this else this.drawBehind {
    val offPx = offset.toPx()
    val rPx = cornerRadius.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(offPx, offPx),
        size = Size(size.width, size.height),
        cornerRadius = CornerRadius(rPx, rPx)
    )
}

/** 顶部 1px 镜面高光（Specular Highlight）。 */
fun Modifier.specularTopHighlight(
    enabled: Boolean,
    isDark: Boolean
): Modifier = if (!enabled) this else this.drawWithContent {
    drawContent()
    val highlight = Color.White.copy(alpha = if (isDark) 0.24f else 0.88f)
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, highlight, highlight, Color.Transparent)
        ),
        start = Offset(size.width * 0.08f, 1.dp.toPx()),
        end = Offset(size.width * 0.92f, 1.dp.toPx()),
        strokeWidth = 1.dp.toPx()
    )
}

/** Claymorphism 柔和立体内光影徽章（无硬外框，柔白内高光 + 轻内凹暗边）。 */
@Composable
fun ClayBadge(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 15.dp,
    containerColor: Color = Color.White.copy(alpha = 0.24f),
    content: @Composable () -> Unit
) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val rDp = if (isNeo) 11.dp else cornerRadius
    val shape = RoundedCornerShape(rDp)
    Box(
        modifier = modifier
            .size(size)
            .diffusedShadow(
                color = Color.Black.copy(alpha = 0.16f),
                cornerRadius = rDp,
                blurRadius = 10.dp,
                offsetY = 4.dp,
                spread = (-2).dp,
                enabled = !isNeo
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(containerColor.copy(alpha = (containerColor.alpha * 1.25f).coerceAtMost(0.42f)), containerColor)
                )
            )
            .drawWithContent {
                drawContent()
                val r = rDp.toPx()
                if (isNeo) {
                    drawRoundRect(
                        color = Color(0xFF161412),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                } else {
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent, Color.Black.copy(alpha = 0.18f)),
                            start = Offset.Zero,
                            end = Offset(this.size.width, this.size.height)
                        ),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * 双层动态正弦波浪液面（用于饮水卡片）：
 * 两条相位错开的柔和波浪持续轻缓涌动，点击加水时液面弹性抬升。
 */
@Composable
fun LiquidWaveFill(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "water_wave")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val backPath = remember { Path() }
    val frontPath = remember { Path() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val baseY = h * (1f - fraction.coerceIn(0.08f, 0.96f))
        val amp = 4.5.dp.toPx()

        // 后层浅波（复用 Path 避免 60fps 下重复分配）
        backPath.reset()
        backPath.apply {
            moveTo(0f, h)
            lineTo(0f, baseY)
            var x = 0f
            val step = (w / 24f).coerceAtLeast(6f)
            while (x <= w + step) {
                val y = baseY + sin((x / w) * PI * 2.2 + phase + 1.4).toFloat() * (amp * 0.85f)
                lineTo(x, y)
                x += step
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = backPath,
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0.16f), color.copy(alpha = 0.06f)),
                startY = baseY - amp,
                endY = h
            )
        )

        // 前层主波
        frontPath.reset()
        frontPath.apply {
            moveTo(0f, h)
            lineTo(0f, baseY)
            var x = 0f
            val step = (w / 24f).coerceAtLeast(6f)
            while (x <= w + step) {
                val y = baseY + sin((x / w) * PI * 2.0 - phase).toFloat() * amp
                lineTo(x, y)
                x += step
            }
            lineTo(w, h)
            close()
        }
        drawPath(
            path = frontPath,
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.12f)),
                startY = baseY - amp,
                endY = h
            )
        )
    }
}

/**
 * 柔和通透极光球（Siri / Apple Intelligence 质感）：
 * 用三团羽化径向光晕在玻璃球内缓缓环绕叠加，彻底告别生硬拼色色轮。
 */
@Composable
fun AuroraThinkingOrb(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    val inf = rememberInfiniteTransition(label = "ai_orb")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orb_phase"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val spherePath = remember { Path() }
    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer { scaleX = pulse; scaleY = pulse }
    ) {
        val r = this.size.minDimension * 0.44f
        val c = center

        // 球外柔光
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF34D399).copy(alpha = 0.34f), Color(0xFF38BDF8).copy(alpha = 0.12f), Color.Transparent),
                center = c,
                radius = r * 1.45f
            ),
            radius = r * 1.45f,
            center = c
        )

        spherePath.reset()
        spherePath.addOval(androidx.compose.ui.geometry.Rect(c.x - r, c.y - r, c.x + r, c.y + r))
        clipPath(spherePath) {
            // 柔和基底
            drawCircle(color = Color(0xFF1A3A32), radius = r, center = c)

            // 三团缓慢旋转叠加的羽化光晕
            val orbit = r * 0.44f
            val p1 = Offset(c.x + cos(phase) * orbit, c.y + sin(phase) * orbit)
            val p2 = Offset(c.x + cos(phase + 2.1f) * orbit, c.y + sin(phase + 2.1f) * orbit)
            val p3 = Offset(c.x + cos(phase + 4.2f) * orbit, c.y + sin(phase + 4.2f) * orbit)

            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF4ADE80), Color(0xFF34D399).copy(alpha = 0.4f), Color.Transparent), center = p1, radius = r * 1.15f),
                radius = r * 1.15f,
                center = p1
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF38BDF8), Color(0xFF2F6D7A).copy(alpha = 0.35f), Color.Transparent), center = p2, radius = r * 1.1f),
                radius = r * 1.1f,
                center = p2
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFFFB923C), Color(0xFFE06A38).copy(alpha = 0.35f), Color.Transparent), center = p3, radius = r * 1.05f),
                radius = r * 1.05f,
                center = p3
            )
            // 左上镜面玻璃高光月牙
            val spec = Offset(c.x - r * 0.28f, c.y - r * 0.30f)
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.72f), Color.White.copy(alpha = 0.14f), Color.Transparent), center = spec, radius = r * 0.65f),
                radius = r * 0.65f,
                center = spec
            )
        }
    }
}

data class DockTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val unselectedIcon: ImageVector = icon,
    val customIcon: (@Composable (selected: Boolean, tint: Color) -> Unit)? = null
)

/**
 * 真正半透悬浮的液态玻璃底栏（Liquid Glass / Neobrutalism 自适应）：
 * 去掉底部实色遮罩，让滚动卡片真正从半透明玻璃后方透出；用 CSS 级弥散影浮起。
 */
@Composable
fun LiquidGlassDock(
    tabs: List<DockTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val style = MaterialTheme.appStyle
    val isDark = MaterialTheme.extraColors.isDark
    val haptic = LocalHapticFeedback.current
    val isNeo = style.style == VisualStyle.NEO
    val isAurora = style.style == VisualStyle.AURORA

    val dockRadius = if (isNeo) 18.dp else 28.dp
    val innerPad = 5.dp
    val pillRadius = dockRadius - innerPad
    val dockShape = RoundedCornerShape(dockRadius)
    val dockBg = when {
        isNeo -> MaterialTheme.colorScheme.surface
        isAurora && isDark -> Color(0xBA1E1B18)
        isAurora -> Color(0xBDFFFFFF)
        isDark -> Color(0xC2211D19)
        else -> Color(0xC8FFFDF9)
    }
    val dockBorder = when {
        isNeo -> BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
        isDark -> BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
        else -> BorderStroke(1.2.dp, Color.White.copy(alpha = 0.92f))
    }
    val pillColor = when {
        isNeo -> MaterialTheme.colorScheme.primaryContainer
        isDark -> MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
    }
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.65f) else Color(0xFF161412)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .neoHardShadow(
                    cornerRadius = dockRadius,
                    offset = if (isNeo) 4.dp else 0.dp,
                    color = shadowColor
                )
                .diffusedShadow(
                    color = if (isDark) Color.Black.copy(alpha = 0.60f) else Color(0xFF231C14).copy(alpha = 0.16f),
                    cornerRadius = dockRadius,
                    blurRadius = 24.dp,
                    offsetY = 10.dp,
                    spread = (-4).dp,
                    enabled = !isNeo
                ),
            shape = dockShape,
            color = dockBg,
            shadowElevation = 0.dp,
            border = dockBorder
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .specularTopHighlight(enabled = style.useSpecularHighlight, isDark = isDark)
                    .padding(innerPad)
            ) {
                val count = tabs.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val safeIdx = selectedIndex.coerceIn(0, count - 1)
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * safeIdx,
                    animationSpec = spring(
                        dampingRatio = 0.68f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "dock_pill_x"
                )

                // 弹簧滑动选中胶囊
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(pillRadius))
                        .background(pillColor)
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { i, tab ->
                        val selected = i == safeIdx
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.10f else 0.95f,
                            animationSpec = spring(
                                dampingRatio = 0.52f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "dock_icon_scale_$i"
                        )
                        val fg = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(pillRadius))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(i)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                                contentAlignment = Alignment.Center
                            ) {
                                val custom = tab.customIcon
                                if (custom != null) {
                                    custom(selected, fg)
                                } else {
                                    Icon(
                                        imageVector = if (selected) tab.icon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                        tint = fg,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = fg,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

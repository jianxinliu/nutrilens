package com.nutrilens.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.ui.theme.BrandGreen500
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.CameraScrim
import com.nutrilens.app.ui.theme.SciBlue500
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.ui.theme.Terracotta700
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.ui.theme.appStyle
import kotlin.math.abs

/**
 * 统一的旗舰相机取景层（包装识别 & 拍餐记录共用）：
 * - 去掉生硬的大黑遮罩与扫码感直折角，改为通透全画面 + 上下柔和暗角渐变
 * - 精细圆弧取景角标 + 中心细微十字准星 + 对焦弹性圆环 + 轻柔提示胶囊
 */
@Composable
fun CameraViewfinderOverlay(
    controller: CameraCaptureController,
    hint: String,
    warmAccent: Boolean = false
) {
    val f = controller.frame
    val style = MaterialTheme.appStyle
    val isNeo = style.style == VisualStyle.NEO
    val isAurora = style.style == VisualStyle.AURORA

    val accent = when {
        isNeo && warmAccent -> Color(0xFFF26430)
        isNeo -> Color(0xFFFFD166)
        isAurora -> Color(0xFF56E0C2)
        warmAccent -> Terracotta500
        else -> Color(0xFF7BE0AD)
    }
    val cornerColor = if (isNeo) accent else Color(0xF0FFFDF9)

    val focusAlpha = remember { Animatable(0f) }
    LaunchedEffect(controller.focusTick) {
        if (controller.focusTick > 0) {
            focusAlpha.snapTo(1f)
            focusAlpha.animateTo(0f, tween(durationMillis = 1000, delayMillis = 550))
        }
    }

    val beamProgress = if (isAurora) {
        val inf = rememberInfiniteTransition(label = "aurora_cam_scan")
        inf.animateFloat(
            initialValue = 0.06f,
            targetValue = 0.94f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "aurora_scan_y"
        ).value
    } else 0f

    val cornerPath = remember { Path() }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 顶部 & 底部柔和渐变暗角（保证图标与文字清晰，不切黑画面）
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0x9E0E0C0A), Color(0x280E0C0A), Color.Transparent),
                    startY = 0f,
                    endY = h * 0.18f
                ),
                size = Size(w, h * 0.18f)
            )
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x520E0C0A), Color(0xC80E0C0A)),
                    startY = h * 0.66f,
                    endY = h
                ),
                topLeft = Offset(0f, h * 0.66f),
                size = Size(w, h * 0.34f)
            )

            val l = f.left * w
            val t = f.top * h
            val r = f.right * w
            val b = f.bottom * h
            val arcR = if (isNeo) 14.dp.toPx() else 24.dp.toPx()
            val arm = 20.dp.toPx()
            val strokeW = if (isNeo) 3.dp.toPx() else 2.2.dp.toPx()

            // 四角平滑圆弧取景角标（复用 Path 避免每帧重复分配）
            fun drawCorner(build: Path.() -> Unit) {
                cornerPath.reset()
                cornerPath.build()
                if (isNeo) {
                    drawPath(cornerPath, color = Color(0xAA000000), style = Stroke(width = strokeW + 2.dp.toPx(), cap = StrokeCap.Round))
                }
                drawPath(cornerPath, color = cornerColor, style = Stroke(width = strokeW, cap = StrokeCap.Round))
            }
            // 左上
            drawCorner {
                moveTo(l, t + arcR + arm)
                lineTo(l, t + arcR)
                arcTo(Rect(l, t, l + arcR * 2, t + arcR * 2), 180f, 90f, false)
                lineTo(l + arcR + arm, t)
            }
            // 右上
            drawCorner {
                moveTo(r - arcR - arm, t)
                lineTo(r - arcR, t)
                arcTo(Rect(r - arcR * 2, t, r, t + arcR * 2), 270f, 90f, false)
                lineTo(r, t + arcR + arm)
            }
            // 左下
            drawCorner {
                moveTo(l, b - arcR - arm)
                lineTo(l, b - arcR)
                arcTo(Rect(l, b - arcR * 2, l + arcR * 2, b), 180f, -90f, false)
                lineTo(l + arcR + arm, b)
            }
            // 右下
            drawCorner {
                moveTo(r - arcR - arm, b)
                lineTo(r - arcR, b)
                arcTo(Rect(r - arcR * 2, b - arcR * 2, r, b), 90f, -90f, false)
                lineTo(r, b - arcR - arm)
            }

            // 中心极淡对焦十字微标（提升构图专业感）
            val cx = (l + r) * 0.5f
            val cy = (t + b) * 0.5f
            val cross = 7.dp.toPx()
            val crossColor = Color.White.copy(alpha = 0.28f)
            drawLine(crossColor, Offset(cx - cross, cy), Offset(cx + cross, cy), 1.dp.toPx(), StrokeCap.Round)
            drawLine(crossColor, Offset(cx, cy - cross), Offset(cx, cy + cross), 1.dp.toPx(), StrokeCap.Round)

            // 极光模式下轻柔羽化扫光
            if (isAurora) {
                val beamY = t + (b - t) * beamProgress
                drawLine(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, accent.copy(alpha = 0.45f), Color.White.copy(alpha = 0.65f), accent.copy(alpha = 0.45f), Color.Transparent),
                        startX = l + 16.dp.toPx(),
                        endX = r - 16.dp.toPx()
                    ),
                    start = Offset(l + 16.dp.toPx(), beamY),
                    end = Offset(r - 16.dp.toPx(), beamY),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 点按对焦环
            controller.focusPoint?.let { p ->
                if (focusAlpha.value > 0f) {
                    drawCircle(
                        color = accent.copy(alpha = focusAlpha.value),
                        radius = 32.dp.toPx(),
                        center = p,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // 轻提示胶囊：安静地贴在取景框上方
        if (hint.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 66.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0x66141210),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Text(
                        text = hint,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * 旗舰相机顶栏（包装识别 & 拍餐共用）：
 * 左关闭 | 中模式胶囊 | 右侧快捷工具（闪光灯 + 增强/备注），让底部保持极致克制清爽。
 */
@Composable
fun CameraTopBar(
    title: String,
    warmAccent: Boolean,
    onBack: () -> Unit,
    hasTorch: Boolean,
    torchOn: Boolean,
    onToggleTorch: () -> Unit,
    extraIcon: ImageVector? = null,
    extraDesc: String = "",
    extraActive: Boolean = false,
    onExtraClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val activeBg = if (warmAccent) Terracotta500 else BrandGreen500

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CameraTopCircleBtn(
            icon = Icons.Filled.Close,
            contentDescription = "关闭",
            active = false,
            activeBg = activeBg,
            onClick = onBack
        )
        Spacer(Modifier.weight(1f))

        // 中央模式标题胶囊
        Surface(
            shape = RoundedCornerShape(if (isNeo) 12.dp else 999.dp),
            color = if (isNeo) Color(0xFFF8F3E6) else Color(0x7A161412),
            border = BorderStroke(
                if (isNeo) 1.75.dp else 0.9.dp,
                if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = 0.22f)
            )
        ) {
            Row(
                Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isNeo) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (warmAccent) Color(0xFFF26430) else Color(0xFF2B8A5B))
                    )
                } else {
                    AuroraThinkingOrb(size = 14.dp)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    color = if (isNeo) Color(0xFF161412) else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // 右侧工具按钮组（补光 + 可选增强/备注）
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (extraIcon != null && onExtraClick != null) {
                CameraTopCircleBtn(
                    icon = extraIcon,
                    contentDescription = extraDesc,
                    active = extraActive,
                    activeBg = activeBg,
                    onClick = onExtraClick
                )
            }
            if (hasTorch) {
                CameraTopCircleBtn(
                    icon = if (torchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                    contentDescription = "补光",
                    active = torchOn,
                    activeBg = Terracotta500,
                    onClick = onToggleTorch
                )
            } else if (extraIcon == null) {
                Spacer(Modifier.size(42.dp))
            }
        }
    }
}

@Composable
private fun CameraTopCircleBtn(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    activeBg: Color,
    onClick: () -> Unit
) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val bg = when {
        active -> activeBg
        isNeo -> Color(0xFFF8F3E6)
        else -> Color(0x7A161412)
    }
    val fg = when {
        active -> Color(0xFF161412)
        isNeo -> Color(0xFF161412)
        else -> Color.White
    }
    Surface(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .springClickable(onClick = onClick),
        shape = CircleShape,
        color = bg,
        border = BorderStroke(
            if (isNeo) 1.75.dp else 0.9.dp,
            if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = if (active) 0.55f else 0.22f)
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(19.dp))
        }
    }
}

/**
 * 旗舰底部相机控制台（包装识别 & 拍餐记录共用）：
 * - 温润便当：悬浮暖黑液态玻璃底座 + 柔和镜面顶边
 * - 深色极光玻璃：悬浮极光渐变描边磨砂底座
 * - 手账新粗野：复古拍立得暖纸底座（#F8F3E6 + 2dp 粗墨描边 + 4dp 硬影）
 * 经典 3 列布局：左「相册 / 最新缩略图」 · 中「精密弹簧快门」 · 右「文字输入 / 开始识别」
 */
@Composable
fun CameraBottomDeck(
    controller: CameraCaptureController,
    shots: List<Bitmap>,
    processing: Boolean,
    warmAccent: Boolean,
    secondaryLabel: String,
    onPickAlbum: () -> Unit,
    onShutter: () -> Unit,
    onSecondaryClick: () -> Unit,
    onRemoveShot: (Int) -> Unit,
    onClearShots: (() -> Unit)? = null,
    onSubmitShots: () -> Unit,
    onFineSubmitShots: (() -> Unit)? = null,
    extraSlot: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val style = MaterialTheme.appStyle
    val isNeo = style.style == VisualStyle.NEO
    val isAurora = style.style == VisualStyle.AURORA
    val accent = if (warmAccent) Terracotta700 else BrandGreen700
    val accentLight = if (warmAccent) Terracotta500 else BrandGreen500

    val deckBg = when {
        isNeo -> Color(0xFFF8F3E6)
        isAurora -> Color(0xC8141210)
        else -> Color(0xBF181512)
    }
    val deckFg = if (isNeo) Color(0xFF161412) else Color(0xFFF6F1EA)
    val deckSubFg = if (isNeo) Color(0xFF5E554C) else Color.White.copy(alpha = 0.78f)
    val deckRadius = if (isNeo) 22.dp else 30.dp
    val deckBorder = when {
        isNeo -> BorderStroke(2.dp, Color(0xFF161412))
        isAurora -> BorderStroke(
            1.25.dp,
            Brush.linearGradient(listOf(BrandGreen500.copy(alpha = 0.65f), SciBlue500.copy(alpha = 0.55f), Terracotta500.copy(alpha = 0.6f)))
        )
        else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 额外槽位（如拍餐页的补充说明输入框）
        if (extraSlot != null) {
            extraSlot()
        }

        // 多图胶片条（仅在已拍照片时平滑展开）
        AnimatedVisibility(
            visible = shots.isNotEmpty(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(if (isNeo) 16.dp else 20.dp),
                color = deckBg,
                border = deckBorder
            ) {
                Column(
                    Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(shots) { idx, bmp ->
                                Box {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "第 ${idx + 1} 张",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.72f))
                                            .clickable(enabled = !processing) { onRemoveShot(idx) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("×", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("已拍 ${shots.size} 张", color = deckFg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            if (onClearShots != null) {
                                Text(
                                    "清空",
                                    color = deckSubFg,
                                    fontSize = 11.sp,
                                    modifier = Modifier.clickable(enabled = !processing) { onClearShots() }
                                )
                            }
                        }
                    }
                    if (onFineSubmitShots != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .springClickable(enabled = !processing, onClick = onFineSubmitShots),
                                shape = RoundedCornerShape(12.dp),
                                color = if (isNeo) Color(0xFFEDE0BE) else Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(
                                    if (isNeo) 1.5.dp else 0.8.dp,
                                    if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = 0.22f)
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("精细识别", color = deckFg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1.5f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .springClickable(enabled = !processing, onClick = onSubmitShots),
                                shape = RoundedCornerShape(12.dp),
                                color = accent,
                                border = if (isNeo) BorderStroke(1.5.dp, Color(0xFF161412)) else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        if (processing) "正在识别…" else "开始识别（${shots.size} 张）",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 紧凑变焦条（1x / 2x / 3x）悬浮在底座上方
        CompactZoomBar(controller = controller, warmAccent = warmAccent)

        // 主操作底座（玻璃浮岛 / 复古拍立得暖纸底座）
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = if (isNeo) 4.dp else 0.dp, bottom = if (isNeo) 4.dp else 0.dp)
                .neoHardShadow(
                    cornerRadius = deckRadius,
                    offset = if (isNeo) 4.dp else 0.dp,
                    color = Color(0xFF161412)
                )
                .diffusedShadow(
                    color = Color.Black.copy(alpha = 0.45f),
                    cornerRadius = deckRadius,
                    blurRadius = 22.dp,
                    offsetY = 8.dp,
                    spread = (-4).dp,
                    enabled = !isNeo
                ),
            shape = RoundedCornerShape(deckRadius),
            color = deckBg,
            border = deckBorder
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .specularTopHighlight(enabled = !isNeo, isDark = true)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 左：相册按钮（有已拍图时展示最新缩略图）
                Column(
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .springClickable(enabled = !processing, onClick = onPickAlbum)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (isNeo) Color(0xFFEDE0BE) else Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(
                            if (isNeo) 1.75.dp else 1.dp,
                            if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = 0.24f)
                        )
                    ) {
                        val lastShot = shots.lastOrNull()
                        if (lastShot != null) {
                            Image(
                                bitmap = lastShot.asImageBitmap(),
                                contentDescription = "相册",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = "相册", tint = deckFg, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("相册", color = deckSubFg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }

                // 中：精密弹簧快门
                ProShutterButton(
                    enabled = !processing,
                    accent = accent,
                    accentLight = accentLight,
                    onClick = onShutter
                )

                // 右：未拍时为「手动输入 / 文字记餐」，已拍时变为一键「完成识别」
                if (shots.isNotEmpty() && onFineSubmitShots == null) {
                    Column(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .springClickable(enabled = !processing, onClick = onSubmitShots)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = CircleShape,
                            color = accent,
                            border = if (isNeo) BorderStroke(1.75.dp, Color(0xFF161412)) else null
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Check, contentDescription = "开始识别", tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (processing) "识别中" else "识别(${shots.size})",
                            color = if (isNeo) Color(0xFF161412) else accentLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .springClickable(enabled = !processing, onClick = onSecondaryClick)
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = if (isNeo) Color(0xFFEDE0BE) else Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(
                                if (isNeo) 1.75.dp else 1.dp,
                                if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = 0.24f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Keyboard, contentDescription = secondaryLabel, tint = deckFg, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(secondaryLabel, color = deckSubFg, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactZoomBar(controller: CameraCaptureController, warmAccent: Boolean) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val steps = listOf(1f, 2f, 3f).filter { it <= controller.maxZoom + 0.01f }
    val activeBg = if (warmAccent) Terracotta500 else BrandGreen500

    Surface(
        shape = RoundedCornerShape(if (isNeo) 12.dp else 999.dp),
        color = if (isNeo) Color(0xFFF8F3E6) else Color(0x7A161412),
        border = BorderStroke(
            if (isNeo) 1.75.dp else 0.9.dp,
            if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = 0.18f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEach { z ->
                val selected = abs(controller.zoomRatio - z) < 0.25f
                ZoomPill(
                    label = "${z.toInt()}x",
                    selected = selected,
                    isNeo = isNeo,
                    activeBg = activeBg
                ) { controller.setZoom(z) }
            }
            if (steps.none { abs(controller.zoomRatio - it) < 0.25f }) {
                ZoomPill(
                    label = "%.1fx".format(controller.zoomRatio),
                    selected = true,
                    isNeo = isNeo,
                    activeBg = activeBg
                ) {}
            }
        }
    }
}

@Composable
private fun ZoomPill(
    label: String,
    selected: Boolean,
    isNeo: Boolean,
    activeBg: Color,
    onClick: () -> Unit
) {
    val bg = when {
        selected && isNeo -> activeBg
        selected -> Color.White.copy(alpha = 0.24f)
        else -> Color.Transparent
    }
    val fg = when {
        selected && isNeo -> Color.White
        selected -> Color.White
        isNeo -> Color(0xFF3F3932)
        else -> Color.White.copy(alpha = 0.72f)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(if (isNeo) 8.dp else 999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ProShutterButton(
    enabled: Boolean,
    accent: Color,
    accentLight: Color,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val innerScale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "shutter_scale"
    )

    val ringColor = if (isNeo) Color(0xFF161412) else Color.White.copy(alpha = 0.92f)
    val discBrush = when {
        !enabled -> Brush.linearGradient(listOf(Color.Gray, Color.DarkGray))
        isNeo -> Brush.linearGradient(listOf(accent, accentLight))
        else -> Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEDE8E0)))
    }

    Box(
        modifier = Modifier
            .size(76.dp)
            .diffusedShadow(
                color = accentLight.copy(alpha = if (!isNeo && enabled) 0.34f else 0f),
                cornerRadius = 38.dp,
                blurRadius = 18.dp,
                offsetY = 3.dp,
                spread = (-2).dp,
                enabled = !isNeo && enabled
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        // 外环
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(if (isNeo) 3.dp else 2.6.dp, ringColor)
        ) {}
        // 内快门盘
        Box(
            modifier = Modifier
                .size(60.dp)
                .graphicsLayer { scaleX = innerScale; scaleY = innerScale }
                .clip(CircleShape)
                .background(discBrush),
            contentAlignment = Alignment.Center
        ) {
            if (!isNeo && enabled) {
                // 内圈品牌微点，精致克制不俗气
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.85f))
                )
            }
        }
    }
}

/** 统一的相机关闭待机面板（外层保持暗室底色确保浅色状态栏图标可读，粗野风内嵌暖纸拍立得卡片）。 */
@Composable
fun CameraStandbyPanel(
    permanentlyDenied: Boolean,
    warmAccent: Boolean,
    description: String,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    onPick: (() -> Unit)? = null,
    onManualInput: (() -> Unit)? = null
) {
    val isNeo = MaterialTheme.appStyle.style == VisualStyle.NEO
    val accent = if (warmAccent) Terracotta700 else BrandGreen700
    val accentLight = if (warmAccent) Terracotta500 else BrandGreen500
    val titleColor = if (isNeo) Color(0xFF161412) else Color.White
    val subColor = if (isNeo) Color(0xFF5E554C) else Color.White.copy(alpha = 0.78f)

    Box(Modifier.fillMaxSize().background(CameraScrim), contentAlignment = Alignment.Center) {
        if (!isNeo) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accentLight.copy(alpha = 0.26f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.36f),
                        radius = size.width * 0.72f
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.5f, size.height * 0.36f)
                )
            }
        }
        val content: @Composable () -> Unit = {
            Column(
                modifier = Modifier.padding(if (isNeo) Spacing.xl else Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ClayBadge(
                    size = 86.dp,
                    cornerRadius = 26.dp,
                    containerColor = accent
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
                }
                Spacer(Modifier.height(20.dp))
                Text("相机未开启", color = titleColor, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (permanentlyDenied) "相机权限已被关闭，请到系统设置里为本应用开启相机权限。" else description,
                    color = subColor,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                PrimaryButton(
                    text = if (permanentlyDenied) "去系统设置" else "开启相机拍照",
                    onClick = if (permanentlyDenied) onOpenSettings else onStart,
                    icon = if (permanentlyDenied) Icons.Filled.Settings else Icons.Filled.PhotoCamera,
                    modifier = Modifier.width(210.dp)
                )
                if (onPick != null) {
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        text = "从相册选择",
                        onClick = onPick,
                        icon = Icons.Filled.PhotoLibrary,
                        modifier = Modifier.width(210.dp)
                    )
                }
                if (onManualInput != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "不用照片，改用文字输入",
                        color = if (isNeo) accent else Color.White.copy(alpha = 0.88f),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onManualInput)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
        if (isNeo) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl)
                    .neoHardShadow(cornerRadius = 22.dp, offset = 4.dp, color = Color.Black),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFFF8F3E6),
                border = BorderStroke(2.dp, Color(0xFF161412))
            ) {
                content()
            }
        } else {
            content()
        }
    }
}

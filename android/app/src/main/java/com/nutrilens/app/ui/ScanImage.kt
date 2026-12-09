package com.nutrilens.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import com.nutrilens.app.data.ImagePaths
import com.nutrilens.app.data.ScanImageStore
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
private fun rememberScanBitmap(path: String?, maxSide: Int): Bitmap? {
    val state by produceState<Bitmap?>(null, path, maxSide) {
        value = if (path.isNullOrBlank() || !File(path).exists()) null
        else withContext(Dispatchers.IO) { ScanImageStore.decode(path, maxSide) }
    }
    return state
}

/** 小缩略图（历史列表用）。多图字段取首张；图片不存在时不占位。 */
@Composable
fun ScanThumbnail(path: String?, size: Dp, modifier: Modifier = Modifier) {
    val bmp = rememberScanBitmap(ImagePaths.primary(path), 240) ?: return
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = "原始图片",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(Radius.smShape)
    )
}

/** 结果页顶部的原图预览，点开可全屏缩放查看。多图时左右滑。 */
@Composable
fun ScanImagePreview(path: String?, modifier: Modifier = Modifier) {
    val paths = remember(path) { ImagePaths.parse(path) }
    if (paths.isEmpty()) return
    if (paths.size == 1) {
        SingleImagePreview(paths.first(), modifier)
        return
    }
    val pagerState = rememberPagerState(pageCount = { paths.size })
    Box(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(Radius.lgShape)
        ) { page ->
            SingleImagePreview(paths[page], Modifier.fillMaxWidth())
        }
        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)
        ) {
            repeat(paths.size) { i ->
                Box(
                    Modifier
                        .size(if (i == pagerState.currentPage) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(
                            if (i == pagerState.currentPage) Color.White
                            else Color.White.copy(alpha = 0.45f)
                        )
                )
            }
        }
        Text(
            "${pagerState.currentPage + 1}/${paths.size}",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Spacing.sm)
                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(Radius.sm))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
        )
    }
}

@Composable
private fun SingleImagePreview(path: String, modifier: Modifier = Modifier) {
    val bmp = rememberScanBitmap(path, 1080) ?: return
    var full by remember { mutableStateOf(false) }
    // 整张图按比例放进 180dp 高的区域并水平居中；竖图两侧留底色，不裁掉内容
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(Radius.lgShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { full = true },
        contentAlignment = Alignment.Center
    ) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = "原始图片",
            contentScale = ContentScale.Fit,
            alignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        )
        Text(
            "原图 · 点击放大",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(Spacing.sm)
                .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(Radius.sm))
                .padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
        )
    }
    if (full) FullScreenImage(path = path, onDismiss = { full = false })
}

@Composable
private fun FullScreenImage(path: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val bmp = rememberScanBitmap(path, 2400)
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        var magnifierMode by remember { mutableStateOf(false) }
        var touchPos by remember { mutableStateOf<Offset?>(null) }
        var containerSize by remember { mutableStateOf(IntSize.Zero) }
        val density = LocalDensity.current

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .onSizeChanged { containerSize = it }
                .pointerInput(magnifierMode) {
                    if (magnifierMode) {
                        detectDragGestures(
                            onDragStart = { pos -> touchPos = pos },
                            onDrag = { change, _ -> touchPos = change.position },
                            onDragEnd = { touchPos = null },
                            onDragCancel = { touchPos = null }
                        )
                    } else {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 6f)
                            offset = if (scale == 1f) Offset.Zero else offset + pan
                        }
                    }
                }
                .pointerInput(magnifierMode) {
                    if (!magnifierMode) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.6f
                                }
                            }
                        )
                    }
                }
        ) {
            if (bmp == null) {
                Text(
                    "图片加载中…",
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "原始图片",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center)
                        .graphicsLayer(
                            scaleX = scale, scaleY = scale,
                            translationX = offset.x, translationY = offset.y
                        )
                )

                // 局部放大镜（Image Magnifier）：在手指上方悬浮圆形 2.5x 镜片，不遮挡细小配料文字
                val finger = touchPos
                if (magnifierMode && finger != null && containerSize.width > 0 && containerSize.height > 0) {
                    val lensDp = 128.dp
                    val lensPx = with(density) { lensDp.toPx() }
                    val zoomFactor = 2.5f
                    val lensX = (finger.x - lensPx / 2f).coerceIn(12f, (containerSize.width - lensPx - 12f).coerceAtLeast(12f))
                    val lensY = (finger.y - lensPx - with(density) { 28.dp.toPx() }).coerceAtLeast(with(density) { 72.dp.toPx() })
                    val cx = containerSize.width / 2f
                    val cy = containerSize.height / 2f

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(lensX.roundToInt(), lensY.roundToInt()) }
                            .size(lensDp)
                            .clip(CircleShape)
                            .background(Color.Black)
                            .border(2.5.dp, Color(0xFF5BB488), CircleShape)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(
                                    width = with(density) { containerSize.width.toDp() },
                                    height = with(density) { containerSize.height.toDp() }
                                )
                                .graphicsLayer(
                                    scaleX = scale * zoomFactor,
                                    scaleY = scale * zoomFactor,
                                    translationX = (cx - finger.x) * zoomFactor + (lensPx / 2f - cx),
                                    translationY = (cy - finger.y) * zoomFactor + (lensPx / 2f - cy)
                                )
                        )
                    }
                }
            }

            // 顶栏：放大镜开关 + 关闭按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = Spacing.md, vertical = Spacing.lg),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (magnifierMode) Color(0xFF3A8A64) else Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            magnifierMode = !magnifierMode
                            touchPos = null
                            if (magnifierMode) {
                                scale = 1f
                                offset = Offset.Zero
                            }
                        }
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (magnifierMode) "放大镜已开 · 拖动查看小字" else "开启放大镜",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
                }
            }

            Text(
                if (magnifierMode) "在包装文字上滑动即可 2.5 倍局部放大" else "双指缩放 · 双击放大或复原",
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = Spacing.xl)
            )
        }
    }
}

/** 结果页图片下方的识别来源说明，以及疑似错印等备注。 */
@Composable
fun SourceNote(src: com.nutrilens.app.vm.RecognitionSource) {
    com.nutrilens.app.ui.components.TrustNote(
        origin = src.origin,
        note = src.note.takeIf { it.isNotBlank() },
        modifier = Modifier.padding(horizontal = Spacing.xxs)
    )
}

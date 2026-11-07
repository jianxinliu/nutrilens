package com.nutrilens.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale == 1f) Offset.Zero else offset + pan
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
            }
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.md)) {
                Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
            }
        }
    }
}

/** 结果页图片下方的识别来源说明，以及疑似错印等备注。 */
@Composable
fun SourceNote(src: com.nutrilens.app.vm.RecognitionSource) {
    val label = "由 AI 看图识别"
    Text(
        text = if (src.note.isBlank()) label else "$label · ${src.note}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.xxs)
    )
}

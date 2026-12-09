package com.nutrilens.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nutrilens.app.ui.theme.Terracotta500

/**
 * 食鉴品牌双态图标（叶片 + 光学镜片 + 暖陶土亮果）：
 * - 未选中：清透细线描边，与线性底栏图标统一节奏
 * - 选中：柔和半透叶面填充 + 加粗轮廓 + 暖陶土高光点，呼应三套桌面图标的统一基因
 */
@Composable
fun BrandLeafLensIcon(
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier.size(22.dp)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val u = minOf(w, h) / 24f

        // 自然斜向叶片轮廓（左下茎部 → 左上弧 → 右上叶尖 → 右下弧闭合）
        val leafPath = Path().apply {
            moveTo(5.2f * u, 18.8f * u)
            cubicTo(
                3.6f * u, 13.0f * u,
                6.2f * u, 6.2f * u,
                13.2f * u, 4.4f * u
            )
            cubicTo(
                15.6f * u, 3.8f * u,
                18.0f * u, 3.9f * u,
                19.6f * u, 4.4f * u
            )
            cubicTo(
                20.1f * u, 6.0f * u,
                20.2f * u, 8.4f * u,
                19.6f * u, 10.8f * u
            )
            cubicTo(
                17.8f * u, 17.8f * u,
                11.0f * u, 20.4f * u,
                5.2f * u, 18.8f * u
            )
            close()
        }

        if (selected) {
            drawPath(path = leafPath, color = tint.copy(alpha = 0.22f))
        }

        val strokePx = (if (selected) 2.0f else 1.7f) * u
        drawPath(
            path = leafPath,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // 叶柄短撇
        drawLine(
            color = tint,
            start = Offset(4.0f * u, 20.0f * u),
            end = Offset(7.2f * u, 16.8f * u),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )

        // 中央光学镜片环
        val lensCenter = Offset(12.6f * u, 11.6f * u)
        val lensRadius = 3.4f * u
        if (selected) {
            drawCircle(
                color = tint.copy(alpha = 0.16f),
                radius = lensRadius,
                center = lensCenter
            )
        }
        drawCircle(
            color = tint,
            radius = lensRadius,
            center = lensCenter,
            style = Stroke(width = (if (selected) 1.75f else 1.55f) * u)
        )

        // 镜片右上角暖陶土果点（选中态显出双色品牌点缀）
        drawCircle(
            color = if (selected) Terracotta500 else tint,
            radius = (if (selected) 1.55f else 1.15f) * u,
            center = Offset(16.2f * u, 8.0f * u)
        )
    }
}

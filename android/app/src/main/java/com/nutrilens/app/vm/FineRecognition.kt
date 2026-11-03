package com.nutrilens.app.vm

import android.graphics.Bitmap

/**
 * 「精细识别」的分块策略：沿长边把一张照片切成两块重叠区域。
 * 视觉模型会把整图缩到有限像素，小字会被压糊；把局部放大后单独发送，等价于提高有效分辨率。
 * 这里只做几何切分（不识别内容），整图仍会一起发送，由模型合并去重。
 */
internal object FineRecognition {

    /** 重叠比例，避免把表格行/文字从中间切断。 */
    const val OVERLAP = 0.15f

    data class Crop(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /** 返回归一化裁剪区域；宽图左右切，高图上下切。 */
    fun plan(width: Int, height: Int): List<Crop> {
        if (width <= 0 || height <= 0) return emptyList()
        val half = OVERLAP / 2f
        return if (width >= height) {
            listOf(
                Crop(0f, 0f, (0.5f + half).coerceAtMost(1f), 1f),
                Crop((0.5f - half).coerceAtLeast(0f), 0f, 1f, 1f)
            )
        } else {
            listOf(
                Crop(0f, 0f, 1f, (0.5f + half).coerceAtMost(1f)),
                Crop(0f, (0.5f - half).coerceAtLeast(0f), 1f, 1f)
            )
        }
    }

    fun crops(bitmap: Bitmap): List<Bitmap> = plan(bitmap.width, bitmap.height).mapNotNull { c ->
        val x = (c.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val y = (c.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val w = ((c.right - c.left) * bitmap.width).toInt().coerceIn(1, bitmap.width - x)
        val h = ((c.bottom - c.top) * bitmap.height).toInt().coerceIn(1, bitmap.height - y)
        runCatching { Bitmap.createBitmap(bitmap, x, y, w, h) }.getOrNull()
    }
}

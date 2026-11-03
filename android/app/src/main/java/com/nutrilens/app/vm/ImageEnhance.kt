package com.nutrilens.app.vm

import android.graphics.Bitmap

/**
 * 拍照前的「增强预览」：只做确定性的亮度/对比度直方图拉伸，效果人眼可见，
 * 不引入超分辨率或锐化，避免放大噪点。核心计算用纯 IntArray，便于单元测试。
 */
internal object ImageEnhance {

    data class Stats(
        val meanLuma: Double,
        val lumaStd: Double,
        val lowPct: Double,
        val highPct: Double,
        val dynamicRange: Int
    )

    fun stats(pixels: IntArray): Stats {
        if (pixels.isEmpty()) return Stats(0.0, 0.0, 0.0, 0.0, 0)
        var sum = 0.0
        var sumSq = 0.0
        var low = 0
        var high = 0
        var minL = 255
        var maxL = 0
        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val luma = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
            sum += luma
            sumSq += luma.toDouble() * luma
            if (luma < 60) low++
            if (luma > 245) high++
            if (luma < minL) minL = luma
            if (luma > maxL) maxL = luma
        }
        val n = pixels.size
        val mean = sum / n
        val variance = (sumSq / n - mean * mean).coerceAtLeast(0.0)
        return Stats(mean, kotlin.math.sqrt(variance), low.toDouble() / n, high.toDouble() / n, maxL - minL)
    }

    /** 偏暗或发灰、且没有大面积过曝时才建议增强。 */
    fun needsEnhance(s: Stats): Boolean {
        if (s.dynamicRange == 0 && s.meanLuma == 0.0) return false
        return (s.meanLuma < 100.0 || s.lumaStd < 42.0 || s.dynamicRange < 120) && s.highPct < 0.20
    }

    /** 每个通道按 1%–99% 分位做线性拉伸，返回三张 256 项查找表。 */
    fun buildLuts(pixels: IntArray): Array<IntArray> {
        val histR = IntArray(256)
        val histG = IntArray(256)
        val histB = IntArray(256)
        for (p in pixels) {
            histR[(p shr 16) and 0xFF]++
            histG[(p shr 8) and 0xFF]++
            histB[p and 0xFF]++
        }
        return arrayOf(lutFor(histR, pixels.size), lutFor(histG, pixels.size), lutFor(histB, pixels.size))
    }

    private fun lutFor(hist: IntArray, total: Int): IntArray {
        if (total <= 0) return IntArray(256) { it }
        val lowTarget = (total * 0.01).toInt()
        val highTarget = (total * 0.99).toInt()
        var acc = 0
        var lo = 0
        var hi = 255
        for (i in 0..255) { acc += hist[i]; if (acc >= lowTarget) { lo = i; break } }
        acc = 0
        for (i in 0..255) { acc += hist[i]; if (acc >= highTarget) { hi = i; break } }
        if (hi - lo < 8) { hi = (lo + 8).coerceAtMost(255); lo = (hi - 8).coerceAtLeast(0) }
        val lut = IntArray(256)
        for (i in 0..255) {
            val v = ((i - lo) * 255.0 / (hi - lo)).toInt()
            lut[i] = v.coerceIn(0, 255)
        }
        return lut
    }

    fun applyLuts(pixels: IntArray, luts: Array<IntArray>): IntArray {
        val lutR = luts[0]; val lutG = luts[1]; val lutB = luts[2]
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            val r = lutR[(p shr 16) and 0xFF]
            val g = lutG[(p shr 8) and 0xFF]
            val b = lutB[p and 0xFF]
            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

    /** 对 Bitmap 做增强，返回新 Bitmap（原图不变）。 */
    fun enhance(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val luts = buildLuts(pixels)
        val out = applyLuts(pixels, luts)
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}

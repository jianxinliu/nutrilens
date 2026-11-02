package com.nutrilens.app.ocr

import android.graphics.Bitmap
import com.nutrilens.engine.OcrInput
import com.nutrilens.engine.OcrMode

/** Bitmap <-> 引擎 OcrInput 的桥接，避免引擎层依赖 Android。 */
object BitmapMapper {

    fun toInput(bitmap: Bitmap, mode: OcrMode = OcrMode.NUTRITION): OcrInput {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        return OcrInput(w, h, px, mode)
    }
}

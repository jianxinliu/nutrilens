package com.nutrilens.app.ocr

import android.content.Context
import com.nutrilens.engine.OcrEngine

/**
 * 创建端侧 OCR 引擎。默认且唯一内置方案：PaddleOCR PP-OCRv4（ONNX Runtime，离线）。
 * 模型随 APK 打包（assets/models/），无需联网、无需下载。
 */
object OcrEngineProvider {

    fun create(context: Context, @Suppress("UNUSED_PARAMETER") pref: String): OcrEngine {
        return OnnxOcrEngine(context)
    }
}

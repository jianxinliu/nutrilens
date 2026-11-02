package com.nutrilens.app.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors

/** 持有 ImageCapture，供界面按钮调用截帧。 */
class CameraCaptureController {
    var imageCapture: ImageCapture? = null
    private val executor = Executors.newSingleThreadExecutor()

    fun capture(onCaptured: (Bitmap) -> Unit, onError: (String) -> Unit) {
        val ic = imageCapture ?: run { onError("相机尚未就绪"); return }
        ic.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(proxy: ImageProxy) {
                try {
                    val raw = proxy.toBitmap()
                    val rotated = rotate(raw, proxy.imageInfo.rotationDegrees.toFloat())
                    onCaptured(rotated)
                } catch (t: Throwable) {
                    onError(t.message ?: "图片转换失败")
                } finally {
                    proxy.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                onError(exception.message ?: "拍照失败")
            }
        })
    }

    /** 旋转到正向，并把长边限制在 MAX_SIDE（12MP 原图对 OCR 没有收益，只会拖慢拷贝与兜底流程）。 */
    private fun rotate(src: Bitmap, degrees: Float): Bitmap {
        val longSide = maxOf(src.width, src.height)
        val scale = if (longSide > MAX_SIDE) MAX_SIDE.toFloat() / longSide else 1f
        if (degrees == 0f && scale == 1f) return src
        val m = Matrix().apply { postScale(scale, scale); postRotate(degrees) }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        return out
    }

    private companion object { const val MAX_SIDE = 2400 }
}

/**
 * 实时预览（CameraX Preview），点按截帧交给 onCaptured。
 * 只处理截取的单帧，省电、发热低。
 */
@Composable
fun CameraScanner(
    controller: CameraCaptureController,
    modifier: Modifier = Modifier,
    onCameraError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                try {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val imageCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .build()
                    controller.imageCapture = imageCapture
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture
                    )
                } catch (t: Throwable) {
                    onCameraError(t.message ?: "相机初始化失败")
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

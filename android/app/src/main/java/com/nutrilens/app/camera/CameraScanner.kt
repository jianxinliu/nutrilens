package com.nutrilens.app.camera

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.RectF
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 持有相机与拍照用例，供界面调用：拍照、变焦、点按对焦、补光灯。
 *
 * 小字标签的关键：
 * 1. 拍照保留原生分辨率，只裁出取景框区域（再加一圈余量）送去识别，
 *    相当于“无损放大”，而不是先把整张 12MP 照片缩到 2400px 再找小字；
 * 2. 支持双指/按钮变焦和点按对焦，让用户能把表格拍大、拍清楚；
 * 3. 反光/暗光时可开补光灯。
 */
class CameraCaptureController {
    var imageCapture: ImageCapture? = null
    var camera: Camera? = null
        internal set(value) {
            field = value
            hasTorch = value?.cameraInfo?.hasFlashUnit() == true
            maxZoom = value?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
            zoomRatio = value?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f
        }
    /** 保存 provider，离开页面时才能 unbind；只置空 camera 不会停止预览取流。 */
    var provider: ProcessCameraProvider? = null
    /** 页面已退出：异步回调返回后不再绑定相机。 */
    @Volatile internal var released = false
    private var executor = Executors.newSingleThreadExecutor()
    internal var liveExecutor = Executors.newSingleThreadExecutor()

    /** 关闭相机后线程池会被关掉；再次开启相机时重建，避免任务被拒绝。 */
    internal fun ensureExecutors() {
        if (executor.isShutdown) executor = Executors.newSingleThreadExecutor()
        if (liveExecutor.isShutdown) liveExecutor = Executors.newSingleThreadExecutor()
    }
    internal fun lastLiveAtMillis(): Long = lastLiveAt
    internal fun markLiveAt(t: Long) { lastLiveAt = t }
    internal fun publishLiveFrame(bmp: Bitmap) {
        // 旧帧交给 GC：主线程可能正在绘制它，在这里 recycle 会触发「Canvas: trying to use a recycled bitmap」
        liveFrame = bmp
    }

    var zoomRatio by mutableFloatStateOf(1f)
        private set
    var maxZoom by mutableFloatStateOf(1f)
        private set
    var torchOn by mutableStateOf(false)
        private set
    var hasTorch by mutableStateOf(false)
        private set
    /** 最近一次点按对焦的位置（预览坐标，px），界面画对焦框用。 */
    var focusPoint by mutableStateOf<Offset?>(null)
        internal set
    var focusTick by mutableStateOf(0)
        private set

    /** 打开后实时预览增强后的画面（类似相机美颜滤镜），并让拍照结果也走增强。 */
    private val _enhanceLive = mutableStateOf(false)
    var enhanceLive: Boolean
        get() = _enhanceLive.value
        set(value) {
            _enhanceLive.value = value
            if (!value) liveFrame = null
        }
    /** 扫条码模式：ImageAnalysis 帧交给 ML Kit，识别到有效条码后回调一次。 */
    private val _barcodeEnabled = mutableStateOf(false)
    var barcodeEnabled: Boolean
        get() = _barcodeEnabled.value
        set(value) {
            _barcodeEnabled.value = value
            if (!value) {
                lastBarcodeValue = null
                lastBarcodeEmitAt = 0L
            }
        }
    var onBarcodeDetected: ((String) -> Unit)? = null
    /** 最近一帧增强后的预览图（供界面叠加显示）。 */
    var liveFrame by mutableStateOf<Bitmap?>(null)
        private set
    internal var analysis: ImageAnalysis? = null
    @Volatile private var lastLiveAt = 0L
    @Volatile private var lastBarcodeScanAt = 0L
    @Volatile private var lastBarcodeEmitAt = 0L
    @Volatile private var lastBarcodeValue: String? = null
    internal val barcodeScanner by lazy {
        val options = com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_13 or
            com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_8 or
            com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_A or
            com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_E or
            com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_128
        com.google.mlkit.vision.barcode.BarcodeScanning.getClient(
            com.google.mlkit.vision.barcode.BarcodeScannerOptions.Builder()
                .setBarcodeFormats(options)
                .build()
        )
    }

    internal fun shouldScanBarcode(now: Long = System.currentTimeMillis()): Boolean {
        if (!barcodeEnabled) return false
        if (now - lastBarcodeScanAt < 280L) return false
        lastBarcodeScanAt = now
        return true
    }

    internal fun maybeEmitBarcode(raw: String?) {
        val code = raw?.filter { it.isDigit() }.orEmpty()
        if (code.length !in 8..14) return
        val now = System.currentTimeMillis()
        // 同一码 2.5 秒内只报一次，避免连续帧重复触发查询
        if (code == lastBarcodeValue && now - lastBarcodeEmitAt < 2500L) return
        lastBarcodeValue = code
        lastBarcodeEmitAt = now
        onBarcodeDetected?.invoke(code)
    }

    /** 将 ImageProxy 转为正向、可选缩放的 Bitmap；调用方负责 recycle。 */
    internal fun proxyToBitmap(proxy: ImageProxy, maxSide: Int): Bitmap {
        val raw = proxy.toBitmap()
        val deg = proxy.imageInfo.rotationDegrees
        val upright = if (deg != 0) {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(deg.toFloat()) }, true).also {
                if (it !== raw) raw.recycle()
            }
        } else raw
        val longSide = maxOf(upright.width, upright.height)
        if (longSide <= maxSide) return upright
        val s = maxSide.toFloat() / longSide
        return Bitmap.createScaledBitmap(
            upright,
            (upright.width * s).toInt().coerceAtLeast(1),
            (upright.height * s).toInt().coerceAtLeast(1),
            true
        ).also { if (it !== upright) upright.recycle() }
    }

    /** 取景框在预览视图中的位置（0~1 归一化），拍照后据此裁剪。 */
    var frame: RectF = RectF(0.05f, 0.17f, 0.95f, 0.54f)
    internal var viewWidth = 0
    internal var viewHeight = 0

    fun setZoom(ratio: Float) {
        val cam = camera ?: return
        val r = ratio.coerceIn(cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f, maxZoom)
        zoomRatio = r
        cam.cameraControl.setZoomRatio(r)
    }

    fun toggleTorch() {
        val cam = camera ?: return
        if (!hasTorch) return
        torchOn = !torchOn
        cam.cameraControl.enableTorch(torchOn)
    }

    internal fun focusAt(view: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val point = view.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(4, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
        focusPoint = Offset(x, y)
        focusTick++
    }

    /** 离开扫描页时调用：关补光灯并解绑相机，避免预览在后台继续取流（会持续发热耗电）。 */
    fun release() {
        released = true
        if (torchOn) camera?.cameraControl?.enableTorch(false)
        torchOn = false
        analysis?.clearAnalyzer()
        analysis = null
        liveFrame = null
        barcodeEnabled = false
        onBarcodeDetected = null
        runCatching { provider?.unbindAll() }
        provider = null
        camera = null
        imageCapture = null
        executor.shutdown()
        liveExecutor.shutdown()
    }

    fun capture(onCaptured: (Bitmap) -> Unit, onError: (String) -> Unit) {
        val ic = imageCapture ?: run { onError("相机尚未就绪"); return }
        ensureExecutors()
        val frameSnap = RectF(frame)
        val vw = viewWidth; val vh = viewHeight
        ic.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(proxy: ImageProxy) {
                try {
                    val raw = proxy.toBitmap()
                    val upright = cropAndRotate(raw, proxy.cropRect, proxy.imageInfo.rotationDegrees.toFloat())
                    val framed = cropToFrame(upright, frameSnap, vw, vh)
                    val limited = limit(framed)
                    onCaptured(if (enhanceLive) com.nutrilens.app.vm.ImageEnhance.enhance(limited) else limited)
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

    /** 先应用 ViewPort 给出的 cropRect（与预览可见区域一致），再旋转到正向；不缩放，保留原生像素。 */
    private fun cropAndRotate(src: Bitmap, crop: android.graphics.Rect, degrees: Float): Bitmap {
        val c = android.graphics.Rect(crop)
        val full = c.left <= 0 && c.top <= 0 && c.right >= src.width && c.bottom >= src.height
        if (!c.intersect(0, 0, src.width, src.height) || c.width() < 16 || c.height() < 16) c.set(0, 0, src.width, src.height)
        if (full && degrees == 0f) return src
        val m = Matrix().apply { postRotate(degrees) }
        val out = Bitmap.createBitmap(src, c.left, c.top, c.width(), c.height(), m, true)
        if (out !== src) src.recycle()
        return out
    }

    /**
     * 按 FILL_CENTER 的映射把取景框换算到照片坐标并裁剪，四周各留 6% 余量，防止用户没完全对齐时切掉文字。
     */
    private fun cropToFrame(src: Bitmap, f: RectF, vw: Int, vh: Int): Bitmap {
        if (vw <= 0 || vh <= 0) return src
        val s = max(vw.toFloat() / src.width, vh.toFloat() / src.height)
        val ox = (vw - src.width * s) / 2f
        val oy = (vh - src.height * s) / 2f
        val padX = 0.06f * vw; val padY = 0.06f * vh
        val x0 = ((f.left * vw - padX - ox) / s).toInt().coerceIn(0, src.width - 1)
        val y0 = ((f.top * vh - padY - oy) / s).toInt().coerceIn(0, src.height - 1)
        val x1 = ((f.right * vw + padX - ox) / s).toInt().coerceIn(x0 + 1, src.width)
        val y1 = ((f.bottom * vh + padY - oy) / s).toInt().coerceIn(y0 + 1, src.height)
        if (x1 - x0 < 200 || y1 - y0 < 200) return src
        if (x0 == 0 && y0 == 0 && x1 == src.width && y1 == src.height) return src
        val out = Bitmap.createBitmap(src, x0, y0, x1 - x0, y1 - y0)
        if (out !== src) src.recycle()
        return out
    }

    /** 裁剪后仍超过 MAX_SIDE 才缩小（只防内存，正常取景框裁剪后很少触发）。 */
    private fun limit(src: Bitmap): Bitmap {
        val longSide = maxOf(src.width, src.height)
        if (longSide <= MAX_SIDE) return src
        val s = MAX_SIDE.toFloat() / longSide
        val out = Bitmap.createScaledBitmap(src, (src.width * s).toInt(), (src.height * s).toInt(), true)
        if (out !== src) src.recycle()
        return out
    }

    private fun max(a: Float, b: Float) = if (a > b) a else b

    companion object { const val MAX_SIDE = 3200 }
}

/**
 * 实时预览（CameraX Preview）：双指缩放变焦，单击对焦。点按截帧交给 controller.capture。
 * 只处理截取的单帧，省电、发热低。
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun CameraScanner(
    controller: CameraCaptureController,
    modifier: Modifier = Modifier,
    onCameraError: (String) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    Box(modifier = modifier) {
    AndroidView(
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
        factory = { ctx ->
            controller.released = false
            controller.ensureExecutors()
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            previewView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                controller.viewWidth = v.width
                controller.viewHeight = v.height
            }
            val scaleDetector = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    controller.setZoom(controller.zoomRatio * detector.scaleFactor)
                    return true
                }
            })
            val tapDetector = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    controller.focusAt(previewView, e.x, e.y)
                    return true
                }
            })
            previewView.setOnTouchListener { _, ev ->
                scaleDetector.onTouchEvent(ev)
                if (!scaleDetector.isInProgress) tapDetector.onTouchEvent(ev)
                true
            }

            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                // 等 PreviewView 完成布局后再绑定，此时 viewPort 才有值
                previewView.post {
                    // 页面可能在等待布局/取 provider 期间就退出了，这时不要再绑定相机
                    if (controller.released) {
                        runCatching { providerFuture.get().unbindAll() }
                        return@post
                    }
                    try {
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val imageCapture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .build()
                        controller.imageCapture = imageCapture
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()
                        analysis.setAnalyzer(controller.liveExecutor) { proxy ->
                            val wantBarcode = controller.shouldScanBarcode()
                            val wantEnhance = controller.enhanceLive &&
                                System.currentTimeMillis() - controller.lastLiveAtMillis() >= 110L
                            if (!wantBarcode && !wantEnhance) {
                                proxy.close()
                                return@setAnalyzer
                            }
                            try {
                                if (wantBarcode) {
                                    val bmp = controller.proxyToBitmap(proxy, maxSide = 1280)
                                    try {
                                        val bars = Tasks.await(
                                            controller.barcodeScanner.process(InputImage.fromBitmap(bmp, 0)),
                                            450,
                                            TimeUnit.MILLISECONDS
                                        )
                                        val best = bars.firstOrNull {
                                            it.rawValue.orEmpty().filter { ch -> ch.isDigit() }.length in 8..14
                                        }?.rawValue
                                        controller.maybeEmitBarcode(best)
                                    } catch (_: Throwable) {
                                        // 单帧识别失败忽略
                                    } finally {
                                        if (!wantEnhance) bmp.recycle()
                                        else {
                                            controller.markLiveAt(System.currentTimeMillis())
                                            val small = if (maxOf(bmp.width, bmp.height) > 720) {
                                                val s = 720f / maxOf(bmp.width, bmp.height)
                                                Bitmap.createScaledBitmap(
                                                    bmp,
                                                    (bmp.width * s).toInt().coerceAtLeast(1),
                                                    (bmp.height * s).toInt().coerceAtLeast(1),
                                                    true
                                                ).also { if (it !== bmp) bmp.recycle() }
                                            } else bmp
                                            controller.publishLiveFrame(com.nutrilens.app.vm.ImageEnhance.enhance(small))
                                        }
                                    }
                                } else if (wantEnhance) {
                                    controller.markLiveAt(System.currentTimeMillis())
                                    val bmp = controller.proxyToBitmap(proxy, maxSide = 720)
                                    controller.publishLiveFrame(com.nutrilens.app.vm.ImageEnhance.enhance(bmp))
                                }
                            } catch (_: Throwable) {
                                // 预览帧转换失败时忽略，下一次再试
                            } finally {
                                proxy.close()
                            }
                        }
                        controller.analysis = analysis
                        controller.provider = provider
                        provider.unbindAll()
                        // ViewPort 让拍照结果的 cropRect 与预览所见一致，取景框裁剪才对得上
                        val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(imageCapture).addUseCase(analysis)
                        previewView.viewPort?.let { group.setViewPort(it) }
                        controller.camera = provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            group.build()
                        )
                    } catch (t: Throwable) {
                        onCameraError(t.message ?: "相机初始化失败")
                    }
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
    val live = controller.liveFrame
    if (controller.enhanceLive && live != null) {
        Image(
            bitmap = live.asImageBitmap(),
            contentDescription = "增强预览",
            contentScale = ContentScale.Crop,
            modifier = androidx.compose.ui.Modifier.fillMaxSize()
        )
    }
    }
}

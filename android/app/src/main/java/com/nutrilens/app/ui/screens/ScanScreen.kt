package com.nutrilens.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.camera.CameraScanner
import com.nutrilens.app.ui.components.CameraBottomDeck
import com.nutrilens.app.ui.components.CameraStandbyPanel
import com.nutrilens.app.ui.components.CameraTopBar
import com.nutrilens.app.ui.components.CameraViewfinderOverlay
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.vm.AppMessageTone
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.app.vm.ScanMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 公开条码库国内覆盖不足，入口默认关闭；底层扫码/查询代码保留，有国内源后再打开。 */
private const val SHOW_BARCODE_TAB = false

/** 多图识别的张数上限：每张最长边 3200px，张数过多会超出内存。 */
private const val MAX_SHOTS = 6

@Composable
fun ScanScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenAiSettings: () -> Unit = {},
    onOpenManual: () -> Unit = {}
) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val needsAiSetup by vm.scanNeedsAiSetup.collectAsStateWithLifecycle()
    val cameraPerm = rememberCameraPermissionState()
    var cameraOn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!SHOW_BARCODE_TAB && ui.scanMode == ScanMode.BARCODE) vm.setScanMode(ScanMode.NUTRITION)
        if (cameraPerm.granted) cameraOn = true else cameraPerm.request()
    }
    LaunchedEffect(cameraPerm.granted) { if (cameraPerm.granted) cameraOn = true }

    val controller = remember { CameraCaptureController() }
    val shots = remember { mutableStateListOf<Bitmap>() }
    fun addShot(bmp: Bitmap) {
        if (shots.size >= MAX_SHOTS) {
            vm.showMessage("一次最多识别 $MAX_SHOTS 张，已忽略多余的照片", AppMessageTone.WARNING)
            return
        }
        shots.add(bmp)
    }

    LaunchedEffect(cameraOn) { if (!cameraOn) controller.release() }
    var idleTick by remember { mutableStateOf(0) }
    LaunchedEffect(cameraOn, idleTick) {
        if (cameraOn) {
            delay(30_000)
            cameraOn = false
            vm.showMessage("相机已自动关闭（30 秒未操作）", AppMessageTone.INFO)
        }
    }
    DisposableEffect(Unit) { onDispose { controller.release() } }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodePicked(context, uri) }
                if (bmp != null) addShot(bmp)
                else vm.showMessage("无法读取该图片", AppMessageTone.ERROR)
            }
        }
    }

    CameraSystemBarsEffect()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent()
                        idleTick++
                    }
                }
            }
    ) {
        val barcodeMode = ui.scanMode == ScanMode.BARCODE
        LaunchedEffect(barcodeMode, cameraOn) {
            controller.barcodeEnabled = barcodeMode && cameraOn && cameraPerm.granted
            controller.onBarcodeDetected = if (barcodeMode) {
                { code -> vm.lookupBarcode(code) }
            } else null
            controller.frame = if (barcodeMode) {
                RectF(0.08f, 0.30f, 0.92f, 0.48f)
            } else {
                // 宽裕的取景比例，和底部控制台自然衔接，不留大片死黑断层
                RectF(0.06f, 0.15f, 0.94f, 0.67f)
            }
        }

        if (cameraOn && cameraPerm.granted) {
            CameraScanner(
                controller = controller,
                modifier = Modifier.fillMaxSize(),
                onCameraError = { msg -> vm.showMessage(msg, AppMessageTone.ERROR, 4000L) }
            )
            CameraViewfinderOverlay(
                controller = controller,
                hint = if (barcodeMode) "对准包装条码自动查询" else "对准营养成分表或配料表 · 点按对焦",
                warmAccent = false
            )
        } else {
            CameraStandbyPanel(
                permanentlyDenied = cameraPerm.permanentlyDenied,
                warmAccent = false,
                description = "开启后对准包装标签拍照识别，支持多角度连续拍摄；也可以直接从相册选图。",
                onStart = {
                    if (cameraPerm.granted) cameraOn = true else cameraPerm.request()
                },
                onOpenSettings = cameraPerm.openSettings,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onManualInput = onOpenManual
            )
        }

        // 统一旗舰顶栏（闪光灯与增强收到右上角）
        CameraTopBar(
            title = if (barcodeMode) "扫包装条码" else "包装识别",
            warmAccent = false,
            onBack = onBack,
            hasTorch = cameraOn && cameraPerm.granted && controller.hasTorch,
            torchOn = controller.torchOn,
            onToggleTorch = { controller.toggleTorch() },
            extraIcon = if (cameraOn && cameraPerm.granted && !barcodeMode) Icons.Filled.Tune else null,
            extraDesc = if (controller.enhanceLive) "关闭增强" else "开启增强",
            extraActive = controller.enhanceLive,
            onExtraClick = { controller.enhanceLive = !controller.enhanceLive },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (needsAiSetup) {
            AiSetupBanner(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 104.dp, start = 20.dp, end = 20.dp),
                onConfigure = onOpenAiSettings
            )
        }

        if (cameraOn && cameraPerm.granted && !barcodeMode) {
            CameraBottomDeck(
                controller = controller,
                shots = shots,
                processing = ui.processing,
                warmAccent = false,
                secondaryLabel = "手动输入",
                onPickAlbum = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onShutter = {
                    controller.capture(
                        onCaptured = { bmp -> addShot(bmp) },
                        onError = { err -> vm.showMessage(err, AppMessageTone.ERROR) }
                    )
                },
                onSecondaryClick = onOpenManual,
                onRemoveShot = { idx -> shots.removeAt(idx) },
                onClearShots = { shots.clear() },
                onSubmitShots = {
                    val list = shots.toList()
                    shots.clear()
                    vm.processLabelBitmaps(list)
                },
                onFineSubmitShots = {
                    val list = shots.toList()
                    shots.clear()
                    vm.processLabelBitmaps(list, fine = true)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

private fun decodePicked(context: android.content.Context, uri: Uri): Bitmap? = runCatching {
    val maxSide = CameraCaptureController.MAX_SIDE
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width; val h = info.size.height
            val longSide = maxOf(w, h)
            if (longSide > maxSide) {
                val s = maxSide.toFloat() / longSide
                decoder.setTargetSize((w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1))
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}.getOrNull()

@Composable
private fun AiSetupBanner(modifier: Modifier = Modifier, onConfigure: () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xDC181614),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "拍照识别需要用 AI 看图。先配置一个支持看图的模型，再回来拍照。",
                color = Color.White,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onConfigure,
                colors = ButtonDefaults.buttonColors(containerColor = BrandGreen700),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(40.dp)
            ) { Text("去配置 AI", fontSize = 14.sp) }
        }
    }
}

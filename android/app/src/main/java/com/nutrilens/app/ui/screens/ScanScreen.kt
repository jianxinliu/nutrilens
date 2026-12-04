package com.nutrilens.app.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.camera.CameraScanner
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.OnCamera
import com.nutrilens.app.ui.theme.Terracotta500
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.app.vm.ScanMode
import com.nutrilens.app.vm.Screen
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
    // AI 未配置时页内提示并给出配置入口：只弹一句提示会让用户拍完才知道不能识别
    val needsAiSetup by vm.scanNeedsAiSetup.collectAsStateWithLifecycle()
    val cameraPerm = rememberCameraPermissionState()
    // 相机默认不打开：先要权限、再要用户按一次按钮，避免一进页面就持续取流发热耗电
    var cameraOn by remember { mutableStateOf(false) }

    // 入口已从「首页拍照按钮」进入，用户点进来即是要拍照：进入后直接开启相机，无需再点一次按钮。
    LaunchedEffect(Unit) {
        if (!SHOW_BARCODE_TAB && ui.scanMode == ScanMode.BARCODE) vm.setScanMode(ScanMode.NUTRITION)
        if (cameraPerm.granted) cameraOn = true else cameraPerm.request()
    }
    LaunchedEffect(cameraPerm.granted) { if (cameraPerm.granted) cameraOn = true }

    val controller = remember { CameraCaptureController() }
    val shots = remember { mutableStateListOf<android.graphics.Bitmap>() }
    // 每张最长边 3200px 约占 30MB，限制张数避免多图识别时 OOM
    fun addShot(bmp: android.graphics.Bitmap) {
        if (shots.size >= MAX_SHOTS) {
            vm.showMessage("一次最多识别 $MAX_SHOTS 张，已忽略多余的照片", com.nutrilens.app.vm.AppMessageTone.WARNING)
            return
        }
        shots.add(bmp)
    }
    // 关闭相机或离开页面时解绑，确保预览不再后台取流
    LaunchedEffect(cameraOn) { if (!cameraOn) controller.release() }
    // 30 秒无操作自动关相机省电；任何触摸都会重新计时
    var idleTick by remember { mutableStateOf(0) }
    LaunchedEffect(cameraOn, idleTick) {
        if (cameraOn) {
            delay(30_000)
            cameraOn = false
            vm.showMessage("相机已自动关闭（30 秒未操作）", com.nutrilens.app.vm.AppMessageTone.INFO)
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
                if (bmp != null) {
                    addShot(bmp)
                } else vm.showMessage("无法读取该图片", com.nutrilens.app.vm.AppMessageTone.ERROR)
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
        // 进入/退出扫码模式时同步相机分析开关；离开页面由 controller.release 清掉。
        LaunchedEffect(barcodeMode, cameraOn) {
            controller.barcodeEnabled = barcodeMode && cameraOn && cameraPerm.granted
            controller.onBarcodeDetected = if (barcodeMode) {
                { code -> vm.lookupBarcode(code) }
            } else null
            // 扫条码时用更扁的取景框，对准包装条码带
            controller.frame = if (barcodeMode) {
                android.graphics.RectF(0.08f, 0.32f, 0.92f, 0.48f)
            } else {
                android.graphics.RectF(0.05f, 0.17f, 0.95f, 0.54f)
            }
        }

        if (cameraOn && cameraPerm.granted) {
            CameraScanner(
                controller = controller,
                modifier = Modifier.fillMaxSize(),
                onCameraError = { msg -> vm.showMessage(msg, com.nutrilens.app.vm.AppMessageTone.ERROR, 4000L) }
            )
        } else {
            CameraOffPanel(
                permanentlyDenied = cameraPerm.permanentlyDenied,
                onStart = {
                    if (cameraPerm.granted) cameraOn = true
                    else cameraPerm.request()
                },
                onOpenSettings = cameraPerm.openSettings
            )
        }

        if (cameraOn && cameraPerm.granted) {
            ScanFrameOverlay(
                controller,
                ui.scanMode,
                hint = if (barcodeMode) "把包装条码放进框内，对准后自动查询" else "营养成分表 / 配料表放在框内"
            )
        }

        // 顶部工具栏：左「关闭」返回首页，右「相册」；贴近原生相机。
        // 画面铺到状态栏下面，控件自己避开状态栏，与拍餐页一致。
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 30.dp, start = 20.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoundIconButton(onClick = onBack) {
                Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.weight(1f))
            if (!barcodeMode) {
                RoundIconButton(
                    enabled = !ui.processing,
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "从相册选择", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }

        if (needsAiSetup) {
            AiSetupBanner(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp, start = 20.dp, end = 20.dp),
                onConfigure = onOpenAiSettings
            )
        }

        // 底部控制区：提示 → 变焦/补光 → 快门 → 模式切换，贴近原生相机排布。
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!barcodeMode && shots.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        shots.forEachIndexed { index, bmp ->
                            Box {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "第 ${index + 1} 张",
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Text(
                                    "×",
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .clickable(enabled = !ui.processing) { shots.removeAt(index) }
                                        .padding(horizontal = 5.dp),
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                    Text("共 ${shots.size} 张", color = Color.White, fontSize = 12.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val list = shots.toList()
                            shots.clear()
                            vm.processLabelBitmaps(list, fine = true)
                        },
                        enabled = !ui.processing,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        )
                    ) { Text("精细识别", fontSize = 14.sp) }
                    Button(
                        onClick = {
                            val list = shots.toList()
                            shots.clear()
                            vm.processLabelBitmaps(list)
                        },
                        enabled = !ui.processing,
                        modifier = Modifier.weight(1.6f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.92f), contentColor = Color.Black)
                    ) { Text(if (ui.processing) "正在识别" else "完成，开始识别（${shots.size} 张）", fontSize = 14.sp) }
                }
                Spacer(Modifier.height(10.dp))
            }
            if (cameraOn && cameraPerm.granted) {
                Text(
                    text = if (barcodeMode) {
                        if (ui.processing) ui.statusText.ifBlank { "正在查询条码…" }
                        else "对准条码即可，查不到再切回拍照"
                    } else {
                        "把营养成分表和配料表拍进框，字小就放大或靠近"
                    },
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                // 拍照失败、没有相机、AI 没配都能走这条：本地解析文字，不依赖模型
                TextButton(onClick = onOpenManual) {
                    Text("手动输入标签文字", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ZoomSelector(controller)
                    if (controller.hasTorch) {
                        Spacer(Modifier.width(8.dp))
                        TorchButton(on = controller.torchOn) { controller.toggleTorch() }
                    }
                    if (!barcodeMode) {
                        Spacer(Modifier.width(8.dp))
                        IconToggleButton(on = controller.enhanceLive) {
                            controller.enhanceLive = !controller.enhanceLive
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (!barcodeMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(Modifier.weight(1f))
                        ShutterButton(enabled = !ui.processing) {
                            controller.capture(
                                onCaptured = { bmp ->
                                    addShot(bmp)
                                },
                                onError = { err -> vm.showMessage(err, com.nutrilens.app.vm.AppMessageTone.ERROR) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(16.dp))
                } else {
                    Spacer(Modifier.height(8.dp))
                }
                // 公开条码库国内覆盖不足，入口先藏起；底层 ML Kit / OFF 仍保留，有国内源后再开。
                if (SHOW_BARCODE_TAB) {
                    ModeTabs(
                        selected = ui.scanMode,
                        enabled = !ui.processing,
                        onSelect = { mode ->
                            if (mode == ScanMode.BARCODE) {
                                shots.clear()
                                controller.enhanceLive = false
                            }
                            vm.setScanMode(mode)
                        }
                    )
                }
            }
        }
    }
}

/**
 * 解码相册图片：按 EXIF 方向转正（BitmapFactory 会忽略 EXIF，竖拍照片会横着送进识别），
 * 并把长边限制在 MAX_SIDE（3200px）：既保留小字细节，又避免 12MP+ 原图占用过多内存。
 */
private fun decodePicked(context: android.content.Context, uri: Uri): android.graphics.Bitmap? = runCatching {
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

/**
 * 取景框：框外压暗，四角高亮；拍照后只裁框内（加余量）送去识别。
 * 同时画点按对焦的指示圈。
 */
@Composable
internal fun ScanFrameOverlay(controller: CameraCaptureController, mode: ScanMode, hint: String = "营养成分表 / 配料表放在框内") {
    val f = controller.frame
    val focusAlpha = remember { Animatable(0f) }
    LaunchedEffect(controller.focusTick) {
        if (controller.focusTick > 0) {
            focusAlpha.snapTo(1f)
            focusAlpha.animateTo(0f, tween(durationMillis = 1200, delayMillis = 600))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val labelY = maxHeight * f.top - 26.dp
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val l = f.left * size.width; val t = f.top * size.height
            val r = f.right * size.width; val b = f.bottom * size.height
            drawRect(Color(0x88000000))
            drawRoundRect(
                color = Color.Transparent, topLeft = Offset(l, t), size = Size(r - l, b - t),
                cornerRadius = CornerRadius(16.dp.toPx()), blendMode = BlendMode.Clear
            )
            val c = 28.dp.toPx(); val w = 4.dp.toPx(); val col = Color.White
            // 四角
            drawLine(col, Offset(l, t), Offset(l + c, t), w); drawLine(col, Offset(l, t), Offset(l, t + c), w)
            drawLine(col, Offset(r, t), Offset(r - c, t), w); drawLine(col, Offset(r, t), Offset(r, t + c), w)
            drawLine(col, Offset(l, b), Offset(l + c, b), w); drawLine(col, Offset(l, b), Offset(l, b - c), w)
            drawLine(col, Offset(r, b), Offset(r - c, b), w); drawLine(col, Offset(r, b), Offset(r, b - c), w)
            controller.focusPoint?.let { p ->
                if (focusAlpha.value > 0f) {
                    drawCircle(Terracotta500.copy(alpha = focusAlpha.value), radius = 34.dp.toPx(), center = p, style = Stroke(2.dp.toPx()))
                }
            }
        }
        Text(
            text = hint,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp,
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = labelY),
            textAlign = TextAlign.Center
        )
    }
}

/** 变焦档位（原生相机式胶囊）。 */
@Composable
internal fun ZoomSelector(controller: CameraCaptureController) {
    val steps = listOf(1f, 2f, 3f).filter { it <= controller.maxZoom + 0.01f }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color(0x66000000))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEach { z ->
            val selected = kotlin.math.abs(controller.zoomRatio - z) < 0.25f
            ToolChip(label = "${z.toInt()}x", selected = selected) { controller.setZoom(z) }
        }
        if (steps.none { kotlin.math.abs(controller.zoomRatio - it) < 0.25f }) {
            ToolChip(label = "%.1fx".format(controller.zoomRatio), selected = true) {}
        }
    }
}

/** 补光灯开关（圆形图标按钮）。 */
@Composable
internal fun TorchButton(on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (on) Terracotta500 else Color(0x66000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (on) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
            contentDescription = "补光",
            tint = if (on) Color.Black else Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** 圆形图标按钮（顶部工具栏）。 */
@Composable
internal fun RoundIconButton(enabled: Boolean = true, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(Color(0x66000000))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}

/** 快门按钮：外圈白环 + 内圈品牌色圆点。 */
@Composable
internal fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(if (enabled) BrandGreen700 else Color.Gray)
        )
    }
}

/** 模式切换：拍照识别 / 扫条码。配料表已并入一次拍照，不再单独入口。 */
@Composable
private fun ModeTabs(selected: ScanMode, enabled: Boolean = true, onSelect: (ScanMode) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ModeTab("拍照识别", selected != ScanMode.BARCODE, enabled) { onSelect(ScanMode.NUTRITION) }
        ModeTab("扫条码", selected == ScanMode.BARCODE, enabled) { onSelect(ScanMode.BARCODE) }
    }
}

@Composable
private fun ModeTab(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 18.dp else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) Terracotta500 else Color(0x40000000))
        )
    }
}

@Composable
private fun ToolChip(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) Color.Black else Color.White,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Terracotta500 else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

/** AI 未配置时的内联提示：说明原因并给一个可点的下一步。 */
@Composable
private fun AiSetupBanner(modifier: Modifier = Modifier, onConfigure: () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xF2111827))
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.height(40.dp)
        ) { Text("去配置 AI", fontSize = 14.sp) }
    }
}

/** 相机默认关闭时的静止状态：把「开启相机」做成主按钮，避免一进页面就取流。 */
@Composable
private fun CameraOffPanel(
    permanentlyDenied: Boolean,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(96.dp).clip(CircleShape).background(BrandGreen700),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("相机未开启", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(
            if (permanentlyDenied) "相机权限已被关闭，请到系统设置里为本应用开启相机权限。"
            else "开启后对准标签拍照识别；也可以点右上角「从相册」选一张已拍好的照片。",
            color = OnCamera, fontSize = 13.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = if (permanentlyDenied) onOpenSettings else onStart,
            colors = ButtonDefaults.buttonColors(containerColor = BrandGreen700),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.height(48.dp)
        ) {
            Icon(
                if (permanentlyDenied) Icons.Filled.Settings else Icons.Filled.PhotoCamera,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(if (permanentlyDenied) "去系统设置" else "开启相机拍照", fontSize = 15.sp)
        }
        if (permanentlyDenied) {
            Spacer(Modifier.height(10.dp))
            Text(
                "也可以点右上角「从相册」选一张已拍好的照片。",
                color = OnCamera, fontSize = 12.sp, textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PermissionPrompt(onGrant: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "需要相机权限才能扫描食品标签",
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onGrant) { Text("去授权") }
    }
}


@Composable
private fun EnhancePreviewDialog(
    original: android.graphics.Bitmap,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    var enhanced by remember { mutableStateOf(true) }
    val preview = remember(original) { com.nutrilens.app.vm.ImageEnhance.enhance(original) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("增强预览") },
        text = {
            Column {
                Image(
                    bitmap = (if (enhanced) preview else original).asImageBitmap(),
                    contentDescription = "增强预览",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { enhanced = false }) { Text(if (!enhanced) "• 原图" else "原图") }
                    TextButton(onClick = { enhanced = true }) { Text(if (enhanced) "• 增强" else "增强") }
                }
                Text(
                    "只做亮度/对比度拉伸，适合偏暗或发灰的照片；不保存修改，仅用于本次识别。",
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall
                )
            }
        },
        confirmButton = { TextButton(onClick = onApply) { Text("使用增强图识别") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}


/** 增强开关：图标按钮，开启时高亮，避免和文字按钮混在一起。 */
@Composable
internal fun IconToggleButton(on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (on) Terracotta500 else Color(0x40000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Tune,
            contentDescription = if (on) "关闭增强" else "开启增强",
            tint = if (on) Color.Black else Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}

package com.nutrilens.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.camera.CameraScanner
import com.nutrilens.app.ui.theme.BrandGreen700
import com.nutrilens.app.ui.theme.CameraScrim
import com.nutrilens.app.ui.theme.OnCamera
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.app.vm.ScanMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 一餐多图识别的张数上限：每张最长边 3200px，张数过多会超出内存。 */
private const val MAX_MEAL_SHOTS = 4

/**
 * 记录一餐：与「扫描标签」共用同一套相机模板（全屏取景 + 取景框、顶部关闭/相册、底部变焦/补光/快门），
 * 「补充说明」「文字记录」只作为附加的小胶囊，不改变主拍摄结构，保证两个拍照界面观感一致。
 */
@Composable
fun MealScanScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val recognizing by vm.mealRecognizing.collectAsStateWithLifecycle()
    val textError by vm.mealTextError.collectAsStateWithLifecycle()
    val cameraPerm = rememberCameraPermissionState()
    var cameraOn by remember { mutableStateOf(false) }
    val controller = remember { CameraCaptureController() }
    val scope = rememberCoroutineScope()
    var showManualInput by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    var supplement by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf(false) }
    val shots = remember { mutableStateListOf<Bitmap>() }
    fun addShot(bmp: Bitmap) {
        if (shots.size >= MAX_MEAL_SHOTS) {
            vm.showMessage("一次最多识别 $MAX_MEAL_SHOTS 张，已忽略多余的照片", com.nutrilens.app.vm.AppMessageTone.WARNING)
            return
        }
        shots.add(bmp)
    }

    LaunchedEffect(Unit) {
        if (cameraPerm.granted) cameraOn = true else cameraPerm.request()
    }
    LaunchedEffect(cameraPerm.granted) { if (cameraPerm.granted) cameraOn = true }
    // 与标签扫描页一致：30 秒无操作自动关相机，避免后台持续取流发热
    var idleTick by remember { mutableStateOf(0) }
    LaunchedEffect(cameraOn, idleTick) {
        if (cameraOn) {
            kotlinx.coroutines.delay(30_000)
            cameraOn = false
            vm.showMessage("相机已自动关闭（30 秒未操作）", com.nutrilens.app.vm.AppMessageTone.INFO)
        }
    }
    LaunchedEffect(cameraOn) {
        if (cameraOn) {
            // 餐食取景框比标签更方一些，框内即送识别区域。
            controller.frame = RectF(0.08f, 0.20f, 0.92f, 0.62f)
        } else {
            controller.release()
        }
    }
    DisposableEffect(Unit) { onDispose { controller.release() } }

    // 相册选图与拍照一致，直接进入识别与确认流程（确认页可调整食物名称和分类）。
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null && !recognizing) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { decodeMealImage(context, uri) }
                if (bitmap == null) vm.showMessage("无法读取该图片", com.nutrilens.app.vm.AppMessageTone.ERROR)
                else addShot(bitmap)
            }
        }
    }

    CameraSystemBarsEffect()
    Box(
        Modifier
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
        if (cameraOn && cameraPerm.granted) {
            CameraScanner(
                controller = controller,
                modifier = Modifier.fillMaxSize(),
                onCameraError = { message -> vm.showMessage(message, com.nutrilens.app.vm.AppMessageTone.ERROR, 4000L) }
            )
        } else {
            MealCameraOffPanel(
                permanentlyDenied = cameraPerm.permanentlyDenied,
                onStart = { if (cameraPerm.granted) cameraOn = true else cameraPerm.request() },
                onOpenSettings = cameraPerm.openSettings,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onManualInput = { showManualInput = true }
            )
        }

        if (cameraOn && cameraPerm.granted) {
            ScanFrameOverlay(controller, ScanMode.NUTRITION, hint = "把食物或饮品放进框内，拍清一些")
        }

        // 顶部工具栏：左「关闭」返回，右「相册」，与扫描标签页一致。
        // 画面铺到状态栏下面，控件自己避开状态栏。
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
            RoundIconButton(
                enabled = !recognizing,
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = "从相册选择", tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        // 底部控制区：补充说明 → 变焦/补光 → 快门（左右等宽占位保证居中）。
        if (cameraOn && cameraPerm.granted) {
            // 画面铺到手势条下面，控件自己避开手势条；输入补充说明时整体抬到键盘上方
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 24.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (shots.isNotEmpty()) {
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
                                            .clickable(enabled = !recognizing) { shots.removeAt(index) }
                                            .padding(horizontal = 5.dp),
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        Text("共 ${shots.size} 张", color = Color.White, fontSize = 12.sp)
                        Text("清空", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                            modifier = Modifier.clickable(enabled = !recognizing) { shots.clear() })
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (editingNote || supplement.isNotEmpty()) {
                    OutlinedTextField(
                        value = supplement,
                        onValueChange = { supplement = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("补充说明（可选）") },
                        placeholder = { Text("比如：这碗少油、两人份") },
                        minLines = 1,
                        maxLines = 2,
                        enabled = !recognizing,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0x33000000),
                            unfocusedContainerColor = Color(0x33000000),
                            cursorColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color(0x66FFFFFF),
                            focusedLabelColor = Color.White,
                            unfocusedLabelColor = Color(0xCCFFFFFF),
                            focusedPlaceholderColor = Color(0x99FFFFFF),
                            unfocusedPlaceholderColor = Color(0x99FFFFFF)
                        )
                    )
                } else {
                    MealPillButton(label = "＋ 补充说明（可选）", onClick = { editingNote = true })
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ZoomSelector(controller)
                    if (controller.hasTorch) {
                        Spacer(Modifier.width(12.dp))
                        TorchButton(on = controller.torchOn) { controller.toggleTorch() }
                    }
                }
                Spacer(Modifier.height(20.dp))
                if (shots.isNotEmpty()) {
                    Button(
                        onClick = { vm.captureMeal(shots.toList(), supplement) },
                        enabled = !recognizing,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandGreen700, contentColor = OnCamera)
                    ) { Text(if (recognizing) "正在识别" else "完成，开始识别（${shots.size} 张）") }
                    Spacer(Modifier.height(12.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        MealPillButton(label = "文字记录", onClick = { showManualInput = true }, enabled = !recognizing)
                    }
                    ShutterButton(enabled = !recognizing) {
                        controller.capture(
                            onCaptured = { bmp -> addShot(bmp) },
                            onError = { message -> vm.showMessage(message, com.nutrilens.app.vm.AppMessageTone.ERROR) }
                        )
                    }
                    Box(Modifier.weight(1f))
                }
            }
        }
    }

    if (showManualInput) {
        AlertDialog(
            onDismissRequest = { if (!recognizing) showManualInput = false },
            title = { Text("只用文字记录这一餐") },
            text = {
                Column {
                    Text(
                        "不拍照，直接描述你吃了什么，例如「一碗米饭、一份番茄炒蛋、一杯牛奶」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedTextField(
                        value = manualText,
                        onValueChange = { manualText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("例如：一碗米饭、番茄炒蛋、一杯牛奶") },
                        minLines = 3,
                        maxLines = 6,
                        enabled = !recognizing
                    )
                    textError?.takeIf { it.isNotBlank() }?.let { reason ->
                        Spacer(Modifier.height(Spacing.sm))
                        Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = manualText.trim()
                        if (text.isNotEmpty()) vm.recognizeMealText(text)
                    },
                    enabled = manualText.isNotBlank() && !recognizing
                ) { Text(if (recognizing) "识别中…" else "开始识别") }
            },
            dismissButton = {
                TextButton(onClick = { showManualInput = false }, enabled = !recognizing) { Text("取消") }
            }
        )
    }
}

/** 胶囊按钮：半透明底 + 白字，用于相机页的附加操作。 */
@Composable
private fun MealPillButton(label: String, onClick: () -> Unit, enabled: Boolean = true, emphasized: Boolean = false) {
    Box(
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (emphasized) MaterialTheme.colorScheme.primary else Color(0x66000000))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MealCameraOffPanel(
    permanentlyDenied: Boolean,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    onPick: () -> Unit,
    onManualInput: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(CameraScrim).padding(Spacing.xl),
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
        Text("相机未开启", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            if (permanentlyDenied) "相机权限已被关闭，请到系统设置里为本应用开启相机权限。"
            else "开启后对准食物拍照记录；也可以从相册选一张，或只用文字描述这一餐。",
            color = Color.White.copy(alpha = 0.75f),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        MealPillButton(
            label = if (permanentlyDenied) "去系统设置" else "开启相机",
            onClick = if (permanentlyDenied) onOpenSettings else onStart,
            emphasized = true
        )
        Spacer(Modifier.height(10.dp))
        MealPillButton(label = "从相册选择", onClick = onPick)
        Spacer(Modifier.height(6.dp))
        Text(
            "不用照片，只用文字记录",
            modifier = Modifier
                .clip(Radius.mdShape)
                .clickable(onClick = onManualInput)
                .padding(Spacing.md),
            color = Color.White.copy(alpha = 0.9f),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

private fun decodeMealImage(context: android.content.Context, uri: Uri): Bitmap? = runCatching {
    val maxSide = CameraCaptureController.MAX_SIDE
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val longest = maxOf(width, height)
            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest
                decoder.setTargetSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
            }
        }
    } else {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
    }
}.getOrNull()

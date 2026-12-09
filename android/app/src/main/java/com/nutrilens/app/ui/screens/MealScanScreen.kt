package com.nutrilens.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.camera.CameraScanner
import com.nutrilens.app.ui.components.CameraBottomDeck
import com.nutrilens.app.ui.components.CameraStandbyPanel
import com.nutrilens.app.ui.components.CameraTopBar
import com.nutrilens.app.ui.components.CameraViewfinderOverlay
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.AppMessageTone
import com.nutrilens.app.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 一餐多图识别的张数上限：每张最长边 3200px，张数过多会超出内存。 */
private const val MAX_MEAL_SHOTS = 4

/**
 * 拍餐记录页：与「包装识别」共用同一套旗舰 CameraHud 组件（完全一致的视觉与三套风格换肤），
 * 以陶土暖橘区分饮食记录气质，右上角提供可选「补充说明」，右下角提供「文字记餐 / 完成识别」。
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
            vm.showMessage("一次最多识别 $MAX_MEAL_SHOTS 张，已忽略多余的照片", AppMessageTone.WARNING)
            return
        }
        shots.add(bmp)
    }

    LaunchedEffect(Unit) {
        if (cameraPerm.granted) cameraOn = true else cameraPerm.request()
    }
    LaunchedEffect(cameraPerm.granted) { if (cameraPerm.granted) cameraOn = true }

    var idleTick by remember { mutableStateOf(0) }
    LaunchedEffect(cameraOn, idleTick) {
        if (cameraOn) {
            delay(30_000)
            cameraOn = false
            vm.showMessage("相机已自动关闭（30 秒未操作）", AppMessageTone.INFO)
        }
    }
    LaunchedEffect(cameraOn) {
        if (cameraOn) {
            controller.frame = RectF(0.06f, 0.15f, 0.94f, 0.67f)
        } else {
            controller.release()
        }
    }
    DisposableEffect(Unit) { onDispose { controller.release() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null && !recognizing) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { decodeMealImage(context, uri) }
                if (bitmap == null) vm.showMessage("无法读取该图片", AppMessageTone.ERROR)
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
                onCameraError = { message -> vm.showMessage(message, AppMessageTone.ERROR, 4000L) }
            )
            CameraViewfinderOverlay(
                controller = controller,
                hint = "拍清餐盘里的食物或饮品 · 点按对焦",
                warmAccent = true
            )
        } else {
            CameraStandbyPanel(
                permanentlyDenied = cameraPerm.permanentlyDenied,
                warmAccent = true,
                description = "开启后对准食物拍照记录；也可以从相册选一张，或直接用文字描述这一餐。",
                onStart = { if (cameraPerm.granted) cameraOn = true else cameraPerm.request() },
                onOpenSettings = cameraPerm.openSettings,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onManualInput = { showManualInput = true }
            )
        }

        // 与包装识别完全一致的旗舰顶栏，右上提供「补充说明」与「补光」
        CameraTopBar(
            title = "拍餐记录",
            warmAccent = true,
            onBack = onBack,
            hasTorch = cameraOn && cameraPerm.granted && controller.hasTorch,
            torchOn = controller.torchOn,
            onToggleTorch = { controller.toggleTorch() },
            extraIcon = if (cameraOn && cameraPerm.granted) Icons.Filled.Edit else null,
            extraDesc = "补充说明",
            extraActive = editingNote || supplement.isNotBlank(),
            onExtraClick = { editingNote = !editingNote },
            modifier = Modifier.align(Alignment.TopCenter)
        )

        if (cameraOn && cameraPerm.granted) {
            CameraBottomDeck(
                controller = controller,
                shots = shots,
                processing = recognizing,
                warmAccent = true,
                secondaryLabel = "文字记餐",
                onPickAlbum = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onShutter = {
                    controller.capture(
                        onCaptured = { bmp -> addShot(bmp) },
                        onError = { message -> vm.showMessage(message, AppMessageTone.ERROR) }
                    )
                },
                onSecondaryClick = { showManualInput = true },
                onRemoveShot = { idx -> shots.removeAt(idx) },
                onClearShots = { shots.clear() },
                onSubmitShots = { vm.captureMeal(shots.toList(), supplement) },
                extraSlot = if (editingNote || supplement.isNotBlank()) {
                    {
                        OutlinedTextField(
                            value = supplement,
                            onValueChange = { supplement = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("补充说明（可选）") },
                            placeholder = { Text("比如：这碗少油、两人份") },
                            minLines = 1,
                            maxLines = 2,
                            enabled = !recognizing,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color(0x99161412),
                                unfocusedContainerColor = Color(0x88161412),
                                cursorColor = Color.White,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color(0x66FFFFFF),
                                focusedLabelColor = Color.White,
                                unfocusedLabelColor = Color(0xCCFFFFFF),
                                focusedPlaceholderColor = Color(0x99FFFFFF),
                                unfocusedPlaceholderColor = Color(0x99FFFFFF)
                            )
                        )
                    }
                } else null,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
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
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }
}.getOrNull()

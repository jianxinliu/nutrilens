package com.nutrilens.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.camera.CameraScanner
import com.nutrilens.app.ui.components.AppTopBar
import com.nutrilens.app.ui.components.PrimaryButton
import com.nutrilens.app.ui.components.SecondaryButton
import com.nutrilens.app.ui.theme.Radius
import com.nutrilens.app.ui.theme.Spacing
import com.nutrilens.app.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MealScanScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val recognizing by vm.mealRecognizing.collectAsStateWithLifecycle()
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var cameraOn by remember { mutableStateOf(false) }
    val controller = remember { CameraCaptureController() }
    val scope = rememberCoroutineScope()
    var showManualInput by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    var supplement by remember { mutableStateOf("") }
    val shots = remember { mutableStateListOf<Bitmap>() }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        cameraOn = granted
        if (!granted) vm.showMessage("需要相机权限才能拍摄餐食", com.nutrilens.app.vm.AppMessageTone.WARNING)
    }
    LaunchedEffect(Unit) {
        if (hasPermission) cameraOn = true else permissionLauncher.launch(Manifest.permission.CAMERA)
    }
    LaunchedEffect(cameraOn) { if (!cameraOn) controller.release() }
    DisposableEffect(Unit) { onDispose { controller.release() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null && !recognizing) {
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { decodeMealImage(context, uri) }
                if (bitmap == null) vm.showMessage("无法读取该图片", com.nutrilens.app.vm.AppMessageTone.ERROR)
                else shots.add(bitmap)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppTopBar(title = "记录吃喝", subtitle = "拍摄、选择照片或手动输入", onBack = onBack)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.screenH)) {
            if (cameraOn && hasPermission) {
                CameraScanner(
                    controller = controller,
                    modifier = Modifier.fillMaxSize().clip(Radius.xlShape),
                    onCameraError = { message -> vm.showMessage(message, com.nutrilens.app.vm.AppMessageTone.ERROR, 4000L) }
                )
            } else {
                CameraPermissionPanel(
                    onStart = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onManualInput = { showManualInput = true }
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.screenH, vertical = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            if (shots.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        shots.forEachIndexed { index, bmp ->
                            Box {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "第 ${index + 1} 张",
                                    modifier = Modifier.size(52.dp).clip(Radius.smShape)
                                )
                                Text(
                                    "×",
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                                        .clickable(enabled = !recognizing) { shots.removeAt(index) }
                                        .padding(horizontal = 5.dp),
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    TextButton(onClick = { shots.clear() }, enabled = !recognizing) { Text("清空") }
                }
            }
            OutlinedTextField(
                value = supplement,
                onValueChange = { supplement = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("补充说明（可选）") },
                placeholder = { Text("比如：这碗少油、两人份") },
                minLines = 1,
                maxLines = 3,
                enabled = !recognizing
            )
            Text("拍清食物或饮品，可补充文字；确认页可调整种类和份量。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PrimaryButton(
                text = when {
                    recognizing -> "正在识别"
                    shots.isEmpty() -> "拍一张（可拍多张）"
                    else -> "完成，开始识别（${shots.size} 张）"
                },
                onClick = {
                    if (shots.isEmpty()) {
                        controller.capture(
                            onCaptured = { bmp -> shots.add(bmp) },
                            onError = { message -> vm.showMessage(message, com.nutrilens.app.vm.AppMessageTone.ERROR) }
                        )
                    } else {
                        val list = shots.toList()
                        shots.clear()
                        vm.captureMeal(list, supplement)
                    }
                },
                enabled = !recognizing && (shots.isNotEmpty() || (cameraOn && hasPermission)),
                icon = Icons.Filled.CameraAlt
            )
            SecondaryButton(
                text = "从相册选择",
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !recognizing,
                icon = Icons.Filled.PhotoLibrary
            )
            Text(
                text = "不用照片，只用文字记录",
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Radius.mdShape)
                    .clickable(enabled = !recognizing) { showManualInput = true }
                    .padding(vertical = Spacing.sm),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center
            )
        }
    }

    if (showManualInput) {
        AlertDialog(
            onDismissRequest = { showManualInput = false },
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
                        maxLines = 6
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = manualText.trim()
                        if (text.isNotEmpty()) {
                            showManualInput = false
                            manualText = ""
                            vm.recognizeMealText(text)
                        }
                    },
                    enabled = manualText.isNotBlank() && !recognizing
                ) { Text("开始识别") }
            },
            dismissButton = {
                TextButton(onClick = { showManualInput = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun CameraPermissionPanel(onStart: () -> Unit, onPick: () -> Unit, onManualInput: () -> Unit) {
    Column(
        Modifier.fillMaxSize().clip(Radius.xlShape).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.size(68.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(Spacing.lg))
        Text("准备记录这餐", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(Spacing.xs))
        Text("允许相机权限，或从相册选取餐食照片。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xl))
        PrimaryButton(text = "开启相机", onClick = onStart)
        Spacer(Modifier.height(Spacing.sm))
        Text("从相册选择", modifier = Modifier.clip(Radius.mdShape).clickable(onClick = onPick).padding(Spacing.md), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text("不用照片，只用文字记录", modifier = Modifier.clip(Radius.mdShape).clickable(onClick = onManualInput).padding(Spacing.md), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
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

package com.nutrilens.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.camera.CameraCaptureController
import com.nutrilens.app.camera.CameraScanner
import com.nutrilens.app.ui.theme.Teal700
import com.nutrilens.app.vm.MainViewModel
import com.nutrilens.app.vm.ScanMode
import com.nutrilens.app.vm.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ScanScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA)
    }

    val controller = remember { CameraCaptureController() }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodePicked(context, uri) }
                if (bmp != null) {
                    if (ui.scanMode == ScanMode.INGREDIENTS) vm.processIngredientBitmap(bmp)
                    else vm.processBitmap(bmp)
                } else Toast.makeText(context, "无法读取该图片", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            CameraScanner(
                controller = controller,
                modifier = Modifier.fillMaxSize(),
                onCameraError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_LONG).show() }
            )
        } else {
            PermissionPrompt(onGrant = { permLauncher.launch(Manifest.permission.CAMERA) })
        }

        // 模式切换必须放在相机预览之后绘制，否则会被 PreviewView 盖住
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 36.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0x77000000))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ModeChip(
                label = "营养成分表",
                selected = ui.scanMode == ScanMode.NUTRITION,
                onClick = { vm.setScanMode(ScanMode.NUTRITION) }
            )
            ModeChip(
                label = "配料表",
                selected = ui.scanMode == ScanMode.INGREDIENTS,
                onClick = { vm.setScanMode(ScanMode.INGREDIENTS) }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (ui.scanMode == ScanMode.INGREDIENTS)
                    "对准包装上的配料表，点击下方按钮截取当前画面"
                else "对准营养成分表，点击下方按钮截取当前画面",
                color = Color.White,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(18.dp))

            // 截帧按钮
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(enabled = hasPermission) {
                        controller.capture(
                            onCaptured = { bmp ->
                                if (ui.scanMode == ScanMode.INGREDIENTS) vm.processIngredientBitmap(bmp)
                                else vm.processBitmap(bmp)
                            },
                            onError = { err -> Toast.makeText(context, err, Toast.LENGTH_SHORT).show() }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(if (hasPermission) Teal700 else Color.Gray)
                )
            }

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) { Text("从相册", color = Color.White) }
                OutlinedButton(onClick = { vm.navigate(Screen.MANUAL) }) {
                    Text("手动输入", color = Color.White)
                }
            }
        }
    }
}

/**
 * 解码相册图片：按 EXIF 方向转正（BitmapFactory 会忽略 EXIF，竖拍照片会横着送进 OCR），
 * 并把长边限制在 2400px，避免 12MP+ 原图拖慢识别。
 */
private fun decodePicked(context: android.content.Context, uri: Uri): android.graphics.Bitmap? = runCatching {
    val maxSide = 2400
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
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (selected) Color.White else Color.White.copy(alpha = 0.7f),
        fontSize = 13.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Teal700 else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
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

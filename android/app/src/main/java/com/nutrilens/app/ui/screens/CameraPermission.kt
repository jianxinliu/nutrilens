package com.nutrilens.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * 相机权限状态：区分「还没问过」与「永久拒绝（系统不再弹窗）」。
 *
 * 永久拒绝后再次 request 不会有任何界面反馈，必须引导用户去系统设置，
 * 所以这里同时给出 [permanentlyDenied] 与 [openSettings]。
 */
internal class CameraPermissionState(
    val granted: Boolean,
    val permanentlyDenied: Boolean,
    val request: () -> Unit,
    val openSettings: () -> Unit
)

private const val PERMISSION_PREFS = "camera_permission"
private const val KEY_REQUESTED = "requested"

@Composable
internal fun rememberCameraPermissionState(): CameraPermissionState {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PERMISSION_PREFS, Context.MODE_PRIVATE) }
    var refresh by remember { mutableIntStateOf(0) }

    fun grantedNow() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        prefs.edit().putBoolean(KEY_REQUESTED, true).apply()
        refresh++
    }

    // 从系统设置返回后重新检查：用户可能在设置里刚打开权限
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val granted = remember(refresh, lifecycleOwner) { grantedNow() }
    val activity = context.findActivity()
    val askedBefore = prefs.getBoolean(KEY_REQUESTED, false)
    val canAskAgain = activity == null ||
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    val permanentlyDenied = !granted && askedBefore && !canAskAgain

    return CameraPermissionState(
        granted = granted,
        permanentlyDenied = permanentlyDenied,
        request = {
            prefs.edit().putBoolean(KEY_REQUESTED, true).apply()
            launcher.launch(Manifest.permission.CAMERA)
        },
        openSettings = { context.openAppSettings() }
    )
}

internal fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

internal fun Context.openAppSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}

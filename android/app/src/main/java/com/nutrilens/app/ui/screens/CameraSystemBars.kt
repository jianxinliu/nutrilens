package com.nutrilens.app.ui.screens

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * 相机页画面铺到状态栏和手势条下面，底色是黑的；浅色主题下系统栏图标默认是深色，会看不清。
 * 停留在相机页期间改用浅色图标，离开时恢复进入前的设置。
 */
@Composable
internal fun CameraSystemBarsEffect() {
    val view = LocalView.current
    if (view.isInEditMode) return
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        if (window == null) {
            onDispose { }
        } else {
            val controller = WindowCompat.getInsetsController(window, view)
            val lightStatus = controller.isAppearanceLightStatusBars
            val lightNav = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            onDispose {
                controller.isAppearanceLightStatusBars = lightStatus
                controller.isAppearanceLightNavigationBars = lightNav
            }
        }
    }
}

package com.nutrilens.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nutrilens.app.ui.AppRoot
import com.nutrilens.app.ui.theme.FontSize
import com.nutrilens.app.ui.theme.NutriLensTheme
import com.nutrilens.app.ui.theme.ThemeMode
import com.nutrilens.app.ui.theme.VisualStyle
import com.nutrilens.app.vm.MainViewModel

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by vm.themeMode.collectAsStateWithLifecycle()
            val fontSize by vm.fontSize.collectAsStateWithLifecycle()
            val visualStyle by vm.visualStyle.collectAsStateWithLifecycle()
            NutriLensTheme(
                themeMode = ThemeMode.fromKey(themeMode),
                fontSize = FontSize.fromKey(fontSize),
                visualStyle = VisualStyle.fromKey(visualStyle)
            ) {
                AppRoot(vm)
            }
        }
    }
}

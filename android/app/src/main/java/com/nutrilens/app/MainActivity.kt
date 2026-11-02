package com.nutrilens.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.nutrilens.app.ui.AppRoot
import com.nutrilens.app.ui.theme.NutriLensTheme
import com.nutrilens.app.vm.MainViewModel

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NutriLensTheme {
                AppRoot(vm)
            }
        }
    }
}

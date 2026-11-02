package com.nutrilens.app.ui

import androidx.compose.ui.graphics.Color
import com.nutrilens.app.ui.theme.Bad
import com.nutrilens.app.ui.theme.Good
import com.nutrilens.app.ui.theme.Muted
import com.nutrilens.app.ui.theme.Warn

/** 引擎 severity（good/warn/bad）→ 颜色。 */
fun severityColor(level: String): Color = when (level) {
    "good" -> Good
    "warn" -> Warn
    "bad" -> Bad
    else -> Muted
}

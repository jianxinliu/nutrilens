package com.nutrilens.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** 主题模式：跟随系统 / 浅色 / 深色 */
enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色");

    companion object {
        fun fromKey(k: String?): ThemeMode = entries.firstOrNull { it.key == k } ?: SYSTEM
    }
}

/** 字体大小档位（相对系统字号的缩放系数） */
enum class FontSize(val key: String, val label: String, val scale: Float) {
    SMALL("small", "小", 0.9f),
    DEFAULT("default", "标准", 1.0f),
    LARGE("large", "大", 1.12f),
    XLARGE("xlarge", "特大", 1.24f);

    companion object {
        fun fromKey(k: String?): FontSize = entries.firstOrNull { it.key == k } ?: DEFAULT
    }
}

/**
 * 语义色（成功/警告/危险/信息）及对应浅底容器色。
 * Material 的 colorScheme 只有 error，这里补齐其余语义色，供 StatusBadge / 结果页等使用，
 * 自动随浅/深色切换。
 */
@Immutable
data class AppExtraColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color,
    /** 品牌浅底（用于选中态、强调背景） */
    val brandSoft: Color
)

private val LightExtra = AppExtraColors(
    success = Success600, onSuccess = Color.White, successContainer = Success100, onSuccessContainer = Color(0xFF14532D),
    warning = Warning600, onWarning = Color.White, warningContainer = Warning100, onWarningContainer = Color(0xFF713F12),
    danger = Danger600, onDanger = Color.White, dangerContainer = Danger100, onDangerContainer = Color(0xFF7F1D1D),
    info = SciBlue700, onInfo = Color.White, infoContainer = SciBlue100, onInfoContainer = Color(0xFF0C4A5A),
    brandSoft = BrandGreen50
)

private val DarkExtra = AppExtraColors(
    success = Color(0xFF4ADE80), onSuccess = Color(0xFF052E16), successContainer = Color(0xFF14532D), onSuccessContainer = Color(0xFFBBF7D0),
    warning = Color(0xFFFBBF24), onWarning = Color(0xFF422006), warningContainer = Color(0xFF713F12), onWarningContainer = Color(0xFFFDE68A),
    danger = Color(0xFFFF8A8A), onDanger = Color(0xFF450A0A), dangerContainer = Color(0xFF7F1D1D), onDangerContainer = Color(0xFFFECACA),
    info = Color(0xFF67D3EA), onInfo = Color(0xFF06343F), infoContainer = Color(0xFF0E4A5A), onInfoContainer = Color(0xFFCBEDF6),
    brandSoft = Color(0xFF0E2A24)
)

val LocalAppExtraColors = staticCompositionLocalOf { LightExtra }

/** 便捷访问：MaterialTheme.extraColors */
val MaterialTheme.extraColors: AppExtraColors
    @Composable get() = LocalAppExtraColors.current

private val LightColors = lightColorScheme(
    primary = BrandGreen700,
    onPrimary = Color.White,
    primaryContainer = BrandGreen100,
    onPrimaryContainer = BrandGreen900,
    secondary = SciBlue700,
    onSecondary = Color.White,
    secondaryContainer = SciBlue100,
    onSecondaryContainer = Color(0xFF0C4A5A),
    tertiary = BrandGreen500,
    onTertiary = Color.White,
    tertiaryContainer = BrandGreen50,
    onTertiaryContainer = BrandGreen900,
    background = Canvas,
    onBackground = Ink900,
    surface = Paper,
    onSurface = Ink900,
    surfaceVariant = Color(0xFFEEF2F1),
    onSurfaceVariant = Ink500,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Color(0xFFF8FAF9),
    surfaceContainer = Color(0xFFF5F8F7),
    surfaceContainerHigh = Color(0xFFEFF3F2),
    surfaceContainerHighest = Color(0xFFE9EEED),
    outline = Ink400,
    outlineVariant = Line200,
    error = Danger600,
    onError = Color.White,
    errorContainer = Danger100,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = BrandGreen300,
    onPrimary = BrandGreen900,
    primaryContainer = BrandGreen700,
    onPrimaryContainer = Color(0xFFCFF6EC),
    secondary = Color(0xFF7DD3E8),
    onSecondary = Color(0xFF06343F),
    secondaryContainer = Color(0xFF0E4A5A),
    onSecondaryContainer = Color(0xFFCBEDF6),
    tertiary = BrandGreen500,
    onTertiary = BrandGreen900,
    tertiaryContainer = Color(0xFF0C3B33),
    onTertiaryContainer = Color(0xFFCFEFE8),
    background = DarkCanvas,
    onBackground = DarkInk900,
    surface = DarkSurface,
    onSurface = DarkInk900,
    surfaceVariant = DarkSurface2,
    onSurfaceVariant = DarkInk500,
    surfaceContainerLowest = Color(0xFF081210),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface2,
    surfaceContainerHigh = Color(0xFF20302C),
    surfaceContainerHighest = Color(0xFF283A35),
    outline = Color(0xFF51635E),
    outlineVariant = DarkLine,
    error = Color(0xFFFF8A8A),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFECACA)
)

private val AppShapes = Shapes(
    extraSmall = Radius.smShape,
    small = Radius.mdShape,
    medium = Radius.lgShape,
    large = Radius.xlShape,
    extraLarge = Radius.xxlShape
)

@Composable
fun NutriLensTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    fontSize: FontSize = FontSize.DEFAULT,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkColors else LightColors
    val extra = if (dark) DarkExtra else LightExtra

    // 状态栏/导航栏图标跟着 App 实际主题走：强制深色时不能沿用系统的浅色图标，
    // 否则透明栏上的图标会在深色背景上看不清。
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    // 字体缩放：在系统 fontScale 基础上叠加用户选择
    val density = LocalDensity.current

    CompositionLocalProvider(
        LocalAppExtraColors provides extra,
        LocalDensity provides Density(density.density, density.fontScale * fontSize.scale)
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

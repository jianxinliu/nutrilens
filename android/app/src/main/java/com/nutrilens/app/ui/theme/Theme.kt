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
 * 扩展语义色（成功/警告/危险/信息 + 温暖杂志风点缀色）。
 * 自动随浅/深色切换，用于状态徽标、饮食仪表盘与暖色批注卡。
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
    /** 品牌鼠尾草极浅底（用于选中态、轻强调背景） */
    val brandSoft: Color,
    /** 温暖陶土强调色（餐食 CTA、热量与陪伴点缀） */
    val warmAccent: Color,
    val onWarmAccent: Color,
    val warmContainer: Color,
    val onWarmContainer: Color,
    /** 暖燕麦批注底色（无边框扁平内容区） */
    val editorialSurface: Color,
    val isDark: Boolean
)

private val LightExtra = AppExtraColors(
    success = Success600, onSuccess = Color.White, successContainer = Success100, onSuccessContainer = Color(0xFF17452A),
    warning = Warning600, onWarning = Color.White, warningContainer = Warning100, onWarningContainer = Color(0xFF6B3E09),
    danger = Danger600, onDanger = Color.White, dangerContainer = Danger100, onDangerContainer = Color(0xFF7A2217),
    info = SciBlue700, onInfo = Color.White, infoContainer = SciBlue100, onInfoContainer = Color(0xFF16424B),
    brandSoft = BrandGreen50,
    warmAccent = Terracotta700, onWarmAccent = Color.White,
    warmContainer = Terracotta100, onWarmContainer = Terracotta900,
    editorialSurface = Color(0xFFF7F3EE),
    isDark = false
)

private val DarkExtra = AppExtraColors(
    success = Color(0xFF74C995), onSuccess = Color(0xFF0E2B1A), successContainer = Color(0xFF1A3A27), onSuccessContainer = Color(0xFFC8F0D6),
    warning = Color(0xFFF0B45A), onWarning = Color(0xFF3A2305), warningContainer = Color(0xFF473011), onWarningContainer = Color(0xFFFBE2B4),
    danger = Color(0xFFEC8A7A), onDanger = Color(0xFF3E120C), dangerContainer = Color(0xFF4E2019), onDangerContainer = Color(0xFFFBD5CE),
    info = Color(0xFF7EC1CE), onInfo = Color(0xFF0B2B32), infoContainer = Color(0xFF193941), onInfoContainer = Color(0xFFCDE9EE),
    brandSoft = Color(0xFF1B2B23),
    warmAccent = Terracotta300, onWarmAccent = Color(0xFF3C1607),
    warmContainer = Color(0xFF3B241A), onWarmContainer = Color(0xFFF9D8C8),
    editorialSurface = Color(0xFF24201C),
    isDark = true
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
    secondary = Terracotta700,
    onSecondary = Color.White,
    secondaryContainer = Terracotta100,
    onSecondaryContainer = Terracotta900,
    tertiary = SciBlue700,
    onTertiary = Color.White,
    tertiaryContainer = SciBlue100,
    onTertiaryContainer = Color(0xFF16424B),
    background = Canvas,
    onBackground = Ink900,
    surface = Paper,
    onSurface = Ink900,
    surfaceVariant = Color(0xFFF6F2EC),
    onSurfaceVariant = Ink500,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Color(0xFFFCFBF8),
    surfaceContainer = Color(0xFFF7F3EE),
    surfaceContainerHigh = Color(0xFFF1EBE4),
    surfaceContainerHighest = Color(0xFFE9E2D8),
    outline = Ink400,
    outlineVariant = Line200,
    error = Danger600,
    onError = Color.White,
    errorContainer = Danger100,
    onErrorContainer = Color(0xFF7A2217)
)

private val DarkColors = darkColorScheme(
    primary = BrandGreen300,
    onPrimary = BrandGreen900,
    primaryContainer = Color(0xFF214A37),
    onPrimaryContainer = Color(0xFFD5F0E0),
    secondary = Terracotta300,
    onSecondary = Color(0xFF421808),
    secondaryContainer = Color(0xFF45271A),
    onSecondaryContainer = Color(0xFFFADBCD),
    tertiary = Color(0xFF7EC1CE),
    onTertiary = Color(0xFF0B2B32),
    tertiaryContainer = Color(0xFF193941),
    onTertiaryContainer = Color(0xFFCDE9EE),
    background = DarkCanvas,
    onBackground = DarkInk900,
    surface = DarkSurface,
    onSurface = DarkInk900,
    surfaceVariant = DarkSurface2,
    onSurfaceVariant = DarkInk500,
    surfaceContainerLowest = Color(0xFF100E0C),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface2,
    surfaceContainerHigh = Color(0xFF2E2924),
    surfaceContainerHighest = Color(0xFF38322C),
    outline = Color(0xFF655C53),
    outlineVariant = DarkLine,
    error = Color(0xFFEC8A7A),
    onError = Color(0xFF3E120C),
    errorContainer = Color(0xFF4E2019),
    onErrorContainer = Color(0xFFFBD5CE)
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

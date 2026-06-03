package com.linbo.androidassistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ========================
// 颜色基础常量 (Token) — 大厂 AI 暗色美学
// ========================

// 核心色系：深邃虚空黑、蓝黑、暗墨紫
val AppDarkBackground = Color(0xFF070709)
val AppDarkSurface = Color(0xFF0E0F14)
val AppDarkSurfaceVariant = Color(0xFF16181F)
val AppDarkOutline = Color(0xFF2A2D36)
val AppDarkOutlineHighlight = Color(0xFF3D4252)

// 点缀色：靛蓝紫粉霓虹渐变 (Codex / Claude 风格)
val AppPrimary = Color(0xFF6366F1) // 靛蓝主色
val AppPrimaryVariant = Color(0xFFA78BFA) // 柔紫过渡
val AppSecondary = Color(0xFF22D3EE) // 霓虹青
val AppAccentPink = Color(0xFFE879F9) // 能量粉紫

// 终端/代码空间专属色彩
val TerminalBackground = Color(0xFF050508)
val TerminalText = Color(0xFFF0F2F5)
val TerminalCyan = Color(0xFF22D3EE) // 霓虹青
val TerminalMagenta = Color(0xFFE879F9)

// ========================
// 渐变效果 Token (玻璃拟态 + 霓虹)
// ========================
val BrandGradient = Brush.linearGradient(
    colors = listOf(AppPrimary, AppPrimaryVariant, AppAccentPink)
)

val PrimaryGradient = Brush.horizontalGradient(
    colors = listOf(AppPrimary, AppPrimaryVariant)
)

val NeonGradient = Brush.horizontalGradient(
    colors = listOf(AppSecondary.copy(alpha = 0.9f), AppPrimary.copy(alpha = 0.9f), AppAccentPink.copy(alpha = 0.9f))
)

val GlassGradient = Brush.verticalGradient(
    colors = listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f))
)

val BubbleGradientAssistant = Brush.linearGradient(
    colors = listOf(Color(0xFF13141C), Color(0xFF1A1B2A))
)

val BubbleGradientUser = Brush.linearGradient(
    colors = listOf(AppPrimary.copy(alpha = 0.18f), AppPrimaryVariant.copy(alpha = 0.10f))
)

val GlowBrush = Brush.radialGradient(
    colors = listOf(AppPrimary.copy(alpha = 0.25f), Color.Transparent)
)

// ========================
// 自定义设计系统扩展
// ========================
@Immutable
data class CustomColors(
    val brandGradient: Brush,
    val primaryGradient: Brush,
    val glassGradient: Brush,
    val terminalBackground: Color,
    val terminalText: Color,
    val terminalCyan: Color,
    val terminalMagenta: Color,
    val panelBackground: Color,
    val dividerColor: Color,
    val inputBackground: Color
)

val LocalCustomColors = staticCompositionLocalOf {
    CustomColors(
        brandGradient = BrandGradient,
        primaryGradient = PrimaryGradient,
        glassGradient = GlassGradient,
        terminalBackground = TerminalBackground,
        terminalText = TerminalText,
        terminalCyan = TerminalCyan,
        terminalMagenta = TerminalMagenta,
        panelBackground = AppDarkSurface,
        dividerColor = AppDarkOutline,
        inputBackground = Color(0xFF1A1C24)
    )
}

// 供其他 Composable 直接获取自定义颜色的扩展属性
val MaterialTheme.customColors: CustomColors
    @Composable
    get() = LocalCustomColors.current

// ========================
// Material 3 主题映射
// ========================
private val AppColorScheme = darkColorScheme(
    primary = AppPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF283460),
    onPrimaryContainer = Color(0xFFDDE4FF),
    secondary = AppSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF5E1B3B),
    onSecondaryContainer = Color(0xFFFFD9E6),
    tertiary = AppPrimaryVariant,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF3B246A),
    onTertiaryContainer = Color(0xFFEBDDFF),
    background = AppDarkBackground,
    onBackground = Color(0xFFE2E4E8),
    surface = AppDarkSurface,
    onSurface = Color(0xFFE2E4E8),
    surfaceVariant = AppDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF9EA3B0),
    outline = AppDarkOutline,
    outlineVariant = Color(0xFF252833),
    inverseSurface = Color(0xFFE2E4E8),
    inverseOnSurface = AppDarkBackground,
    error = Color(0xFFFF5252),
    onError = Color.White,
)

private data class ThemeRuntimePalette(
    val background: Color,
    val foreground: Color,
    val accent: Color,
    val isDark: Boolean,
)

private fun themeDefaults(mode: String, systemDark: Boolean): ThemeRuntimePalette {
    val normalized = mode.lowercase()
    return when (normalized) {
        "dark" -> ThemeRuntimePalette(
            background = Color(0xFF101114),
            foreground = Color(0xFFF4F6FA),
            accent = Color(0xFF7C8CFF),
            isDark = true,
        )
        "white" -> ThemeRuntimePalette(
            background = Color.White,
            foreground = Color(0xFF0F172A),
            accent = Color(0xFF2563EB),
            isDark = false,
        )
        "cyan" -> ThemeRuntimePalette(
            background = Color(0xFFEAFBFA),
            foreground = Color(0xFF062D2F),
            accent = Color(0xFF009688),
            isDark = false,
        )
        "system" -> if (systemDark) {
            ThemeRuntimePalette(
                background = Color(0xFF101114),
                foreground = Color(0xFFF4F6FA),
                accent = Color(0xFF7C8CFF),
                isDark = true,
            )
        } else {
            ThemeRuntimePalette(
                background = Color(0xFFF7F8FB),
                foreground = Color(0xFF111827),
                accent = Color(0xFF4AA8A8),
                isDark = false,
            )
        }
        else -> ThemeRuntimePalette(
            background = Color(0xFFF7F8FB),
            foreground = Color(0xFF111827),
            accent = Color(0xFF4AA8A8),
            isDark = false,
        )
    }
}

private fun colorFromHex(value: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(value.trim())) }.getOrDefault(fallback)

private fun blendThemeColor(from: Color, to: Color, fraction: Float): Color {
    val clamped = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * clamped,
        green = from.green + (to.green - from.green) * clamped,
        blue = from.blue + (to.blue - from.blue) * clamped,
        alpha = from.alpha + (to.alpha - from.alpha) * clamped,
    )
}

private fun appColorScheme(
    mode: String,
    systemDark: Boolean,
    accentHex: String,
    backgroundHex: String,
    foregroundHex: String,
) = run {
    val defaults = themeDefaults(mode, systemDark)
    val accent = colorFromHex(accentHex, defaults.accent)
    val background = colorFromHex(backgroundHex, defaults.background)
    val foreground = colorFromHex(foregroundHex, defaults.foreground)
    val surface = if (defaults.isDark) {
        blendThemeColor(background, foreground, 0.05f)
    } else {
        Color.White
    }
    val surfaceVariant = if (defaults.isDark) {
        blendThemeColor(background, foreground, 0.10f)
    } else {
        blendThemeColor(background, accent, 0.04f)
    }
    if (defaults.isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = blendThemeColor(background, accent, 0.26f),
            onPrimaryContainer = foreground,
            secondary = AppSecondary,
            onSecondary = Color(0xFF001F24),
            tertiary = AppPrimaryVariant,
            onTertiary = Color.White,
            background = background,
            onBackground = foreground,
            surface = surface,
            onSurface = foreground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = blendThemeColor(foreground, background, 0.28f),
            outline = blendThemeColor(background, foreground, 0.22f),
            outlineVariant = blendThemeColor(background, foreground, 0.14f),
            inverseSurface = foreground,
            inverseOnSurface = background,
            error = Color(0xFFFF6B6B),
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = blendThemeColor(Color.White, accent, 0.16f),
            onPrimaryContainer = foreground,
            secondary = Color(0xFF0F9DA6),
            onSecondary = Color.White,
            tertiary = Color(0xFF6472FF),
            onTertiary = Color.White,
            background = background,
            onBackground = foreground,
            surface = surface,
            onSurface = foreground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = blendThemeColor(foreground, background, 0.34f),
            outline = blendThemeColor(background, foreground, 0.18f),
            outlineVariant = blendThemeColor(background, foreground, 0.10f),
            inverseSurface = foreground,
            inverseOnSurface = background,
            error = Color(0xFFBA1A1A),
            onError = Color.White,
        )
    }
}

private fun customColorsFor(
    mode: String,
    systemDark: Boolean,
    accentHex: String,
    backgroundHex: String,
    foregroundHex: String,
): CustomColors {
    val defaults = themeDefaults(mode, systemDark)
    val accent = colorFromHex(accentHex, defaults.accent)
    val background = colorFromHex(backgroundHex, defaults.background)
    val foreground = colorFromHex(foregroundHex, defaults.foreground)
    return CustomColors(
        brandGradient = Brush.linearGradient(listOf(accent, AppPrimaryVariant, AppAccentPink)),
        primaryGradient = Brush.horizontalGradient(listOf(accent, AppPrimaryVariant)),
        glassGradient = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (defaults.isDark) 0.10f else 0.75f),
                Color.White.copy(alpha = if (defaults.isDark) 0.03f else 0.30f),
            ),
        ),
        terminalBackground = TerminalBackground,
        terminalText = TerminalText,
        terminalCyan = TerminalCyan,
        terminalMagenta = TerminalMagenta,
        panelBackground = if (defaults.isDark) background else Color.White,
        dividerColor = blendThemeColor(background, foreground, if (defaults.isDark) 0.18f else 0.10f),
        inputBackground = blendThemeColor(background, foreground, if (defaults.isDark) 0.08f else 0.03f),
    )
}

// ========================
// 排版 Typography 设定
// ========================
private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun AndroidAssistantTheme(
    themeMode: String = "light",
    accentHex: String = "#4AA8A8",
    backgroundHex: String = "#FFFFFF",
    foregroundHex: String = "#1A1A1A",
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    CompositionLocalProvider(
        LocalCustomColors provides customColorsFor(
            mode = themeMode,
            systemDark = systemDark,
            accentHex = accentHex,
            backgroundHex = backgroundHex,
            foregroundHex = foregroundHex,
        )
    ) {
        MaterialTheme(
            colorScheme = appColorScheme(
                mode = themeMode,
                systemDark = systemDark,
                accentHex = accentHex,
                backgroundHex = backgroundHex,
                foregroundHex = foregroundHex,
            ),
            typography = AppTypography,
            content = content,
        )
    }
}

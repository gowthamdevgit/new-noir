package com.company.noir.presentation.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * PURE AMOLED BLACK + iOS Liquid Glass palette.
 * Uses explicit ARGB hex notation and keeps empty surfaces strictly #000000.
 */
object NoirColors {
    val Background = Color(0xFF000000)
    val SurfaceSecondary = Color(0xFF080808)
    val Surface = Color(0xFF101010)
    val Card = Color(0xFF101010)
    val CardHover = Color(0xFF161618)
    val Elevated = Color(0xFF1C1C1E)
    val GroupedSurface = Color(0xFF1C1C1E)

    val Border = Color(0x24FFFFFF)
    val BorderSubtle = Color(0x14FFFFFF)
    val Divider = Color(0x20FFFFFF)
    val Hairline = Color(0x14FFFFFF)

    val GlassBackground = Color(0x990F0F0F)
    val GlassBackgroundStrong = Color(0xCC0D0D0F)
    val GlassBackgroundSoft = Color(0x660F0F0F)
    val GlassBorder = Color(0x24FFFFFF)
    val GlassHighlight = Color(0x33FFFFFF)
    val GlassSurface = Color(0x990F0F0F)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFAEAEB2)
    val TextTertiary = Color(0xFF8E8E93)
    val TextMuted = Color(0xFF8E8E93)

    val Success = Color(0xFF30D158)
    val SuccessSoft = Color(0x2630D158)
    val Warning = Color(0xFFFFD60A)
    val WarningSoft = Color(0x26FFD60A)
    val Error = Color(0xFFFF453A)
    val ErrorSoft = Color(0x26FF453A)
    val Info = Color(0xFF64D2FF)
    val InfoSoft = Color(0x2664D2FF)

    val ErrorBannerBg = Color(0xFF14090A)
    val SkeletonBase = Color(0xFF0C0C0E)
    val SkeletonHighlight = Color(0xFF1C1C20)

    val Crimson = Color(0xFFFF334B)
    val ElectricBlue = Color(0xFF64D2FF)
    val Monochrome = Color(0xFFE4E4E7)
}

object NoirSpacing {
    val XSmall = 4.dp
    val Small = 8.dp
    val Medium = 12.dp
    val ScreenHorizontal = 16.dp
    val NavHorizontal = 18.dp
    val Large = 20.dp
    val XLarge = 24.dp
    val SectionGap = 24.dp
    val BottomNavClearance = 108.dp
}

object NoirRadii {
    val Badge = 8.dp
    val Poster = 14.dp
    val Card = 18.dp
    val LargeCard = 24.dp
    val BottomSheet = 28.dp
}

/**
 * Centralized iOS-inspired motion system.
 * Uses GPU-friendly springs and smooth deceleration curves with minimal overshoot.
 */
object NoirMotion {
    const val PRESS_MS = 120
    const val ICON_MS = 180
    const val TAB_MS = 250
    const val NAV_MS = 320
    const val DRAWER_MS = 350
    const val SHARED_ELEMENT_MS = 400
    const val HERO_MS = 500

    val EaseOutQuint = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseInOutStandard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    fun <T> pressSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 620f
    )

    fun <T> tabSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> sheetSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> navTween(durationMs: Int = NAV_MS): TweenSpec<T> = tween(
        durationMillis = durationMs,
        easing = EaseOutQuint
    )

    fun <T> quickTween(durationMs: Int = ICON_MS): TweenSpec<T> = tween(
        durationMillis = durationMs,
        easing = EaseOutQuint
    )
}

@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

val LocalNoirAccent = staticCompositionLocalOf { NoirColors.Crimson }
val LocalNoirAccentSoft = staticCompositionLocalOf { NoirColors.Crimson.copy(alpha = 0.16f) }
val LocalReducedMotion = staticCompositionLocalOf { false }

fun parseHexColor(hex: String, fallback: Color = NoirColors.Crimson): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

@Composable
fun noirTextFieldColors(accent: Color = LocalNoirAccent.current): TextFieldColors {
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.White.copy(alpha = 0.42f),
        unfocusedBorderColor = NoirColors.GlassBorder,
        focusedContainerColor = NoirColors.Card,
        unfocusedContainerColor = NoirColors.Card,
        disabledContainerColor = NoirColors.SurfaceSecondary,
        focusedTextColor = NoirColors.TextPrimary,
        unfocusedTextColor = NoirColors.TextPrimary,
        cursorColor = accent,
        focusedLabelColor = Color.White.copy(alpha = 0.85f),
        unfocusedLabelColor = NoirColors.TextMuted,
        focusedPlaceholderColor = NoirColors.TextMuted,
        unfocusedPlaceholderColor = NoirColors.TextMuted,
        focusedLeadingIconColor = Color.White,
        unfocusedLeadingIconColor = NoirColors.TextMuted,
        focusedTrailingIconColor = NoirColors.TextSecondary,
        unfocusedTrailingIconColor = NoirColors.TextMuted
    )
}

val NoirTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp,
        color = NoirColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        color = NoirColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
        color = NoirColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp,
        color = NoirColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = NoirColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = NoirColors.TextMuted
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
        color = NoirColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
        color = NoirColors.TextMuted
    )
)

val NoirShapes = Shapes(
    small = RoundedCornerShape(NoirRadii.Badge),
    medium = RoundedCornerShape(NoirRadii.Poster),
    large = RoundedCornerShape(NoirRadii.Card),
    extraLarge = RoundedCornerShape(NoirRadii.LargeCard)
)

@Composable
fun NoirTheme(
    accentHex: String = "#FF334B",
    content: @Composable () -> Unit
) {
    val accent = parseHexColor(accentHex)
    val accentSoft = accent.copy(alpha = 0.16f)
    val reducedMotion = rememberReducedMotionEnabled()

    // Explicit pure-black AMOLED color scheme — dynamic color overrides are intentionally disabled.
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = if (accentHex.equals("#E4E4E7", true)) Color.Black else Color.White,
        secondary = NoirColors.Elevated,
        onSecondary = NoirColors.TextPrimary,
        background = NoirColors.Background,
        onBackground = NoirColors.TextPrimary,
        surface = NoirColors.Background,
        onSurface = NoirColors.TextPrimary,
        surfaceVariant = NoirColors.Card,
        onSurfaceVariant = NoirColors.TextSecondary,
        surfaceContainerLowest = NoirColors.Background,
        surfaceContainerLow = NoirColors.SurfaceSecondary,
        surfaceContainer = NoirColors.Card,
        surfaceContainerHigh = NoirColors.Elevated,
        surfaceContainerHighest = NoirColors.Elevated,
        outline = NoirColors.GlassBorder,
        outlineVariant = NoirColors.Divider,
        error = NoirColors.Error
    )

    CompositionLocalProvider(
        LocalNoirAccent provides accent,
        LocalNoirAccentSoft provides accentSoft,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = NoirTypography,
            shapes = NoirShapes,
            content = content
        )
    }
}

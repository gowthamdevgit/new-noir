package com.company.noir.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object NoirColors {
    val Background = Color(0xFF000000)
    val SurfaceSecondary = Color(0xFF0B0B0D)
    val Card = Color(0xFF131316)
    val CardHover = Color(0xFF17171B)
    val Elevated = Color(0xFF1A1A1F)
    val Border = Color(0xFF26262B)
    val BorderSubtle = Color(0xFF1D1D22)
    val Hairline = Color(0x14FFFFFF)
    val GlassSurface = Color(0xEB0B0B0D)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextTertiary = Color(0xFF71717A)
    val Success = Color(0xFF22C55E)
    val SuccessSoft = Color(0x2622C55E)
    val Warning = Color(0xFFF59E0B)
    val WarningSoft = Color(0x26F59E0B)
    val Error = Color(0xFFEF4444)
    val ErrorSoft = Color(0x26EF4444)
    val Info = Color(0xFF38BDF8)
    val InfoSoft = Color(0x2638BDF8)
    val ErrorBannerBg = Color(0xFF1A1013)
    val SkeletonBase = Color(0xFF101014)
    val SkeletonHighlight = Color(0xFF1F1F27)
    val Crimson = Color(0xFFFF334B)
    val ElectricBlue = Color(0xFF38BDF8)
    val Monochrome = Color(0xFFE4E4E7)
}

val LocalNoirAccent = staticCompositionLocalOf { NoirColors.Crimson }
val LocalNoirAccentSoft = staticCompositionLocalOf { NoirColors.Crimson.copy(alpha = 0.16f) }

fun parseHexColor(hex: String, fallback: Color = NoirColors.Crimson): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

@Composable
fun noirTextFieldColors(accent: Color = LocalNoirAccent.current): TextFieldColors {
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = NoirColors.Border,
        focusedContainerColor = NoirColors.Card,
        unfocusedContainerColor = NoirColors.Card,
        disabledContainerColor = NoirColors.SurfaceSecondary,
        focusedTextColor = NoirColors.TextPrimary,
        unfocusedTextColor = NoirColors.TextPrimary,
        cursorColor = accent,
        focusedLabelColor = accent,
        unfocusedLabelColor = NoirColors.TextTertiary,
        focusedPlaceholderColor = NoirColors.TextTertiary,
        unfocusedPlaceholderColor = NoirColors.TextTertiary,
        focusedLeadingIconColor = accent,
        unfocusedLeadingIconColor = NoirColors.TextTertiary,
        focusedTrailingIconColor = NoirColors.TextSecondary,
        unfocusedTrailingIconColor = NoirColors.TextTertiary
    )
}

private val NoirTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        color = NoirColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
        color = NoirColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = NoirColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
        color = NoirColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        color = NoirColors.TextSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = NoirColors.TextTertiary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        color = NoirColors.TextPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.4.sp,
        color = NoirColors.TextSecondary
    )
)

private val NoirShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun NoirTheme(
    accentHex: String = "#FF334B",
    content: @Composable () -> Unit
) {
    val accent = parseHexColor(accentHex)
    val accentSoft = accent.copy(alpha = 0.16f)
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = if (accentHex.equals("#E4E4E7", true)) Color.Black else Color.White,
        secondary = NoirColors.Elevated,
        onSecondary = NoirColors.TextPrimary,
        background = NoirColors.Background,
        onBackground = NoirColors.TextPrimary,
        surface = NoirColors.SurfaceSecondary,
        onSurface = NoirColors.TextPrimary,
        surfaceVariant = NoirColors.Card,
        onSurfaceVariant = NoirColors.TextSecondary,
        outline = NoirColors.Border,
        outlineVariant = NoirColors.BorderSubtle,
        error = NoirColors.Error
    )

    CompositionLocalProvider(
        LocalNoirAccent provides accent,
        LocalNoirAccentSoft provides accentSoft
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = NoirTypography,
            shapes = NoirShapes,
            content = content
        )
    }
}

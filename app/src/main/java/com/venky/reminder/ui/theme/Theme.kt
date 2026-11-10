package com.venky.reminder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Bootstrap 5.3 palette. */
object Bs {
    val Primary = Color(0xFF0D6EFD)
    val PrimaryHover = Color(0xFF0B5ED7)
    val Secondary = Color(0xFF6C757D)
    val Success = Color(0xFF198754)
    val Danger = Color(0xFFDC3545)
    val Warning = Color(0xFFFFC107)
    val White = Color(0xFFFFFFFF)

    // Light mode
    val Body = Color(0xFF212529)
    val Border = Color(0xFFDEE2E6)
    val SecondaryBg = Color(0xFFE9ECEF)
    val TertiaryBg = Color(0xFFF8F9FA)
    val Muted = Color(0xFF6C757D)

    /**
     * Borders of things you interact with (inputs, outline buttons, switches). Bootstrap's
     * #dee2e6 is only 1.3:1 on white; this is 3.3:1, meeting WCAG's 3:1 for controls.
     * Decorative lines (dividers, list groups) keep [Border].
     */
    val ControlBorder = Color(0xFF868E96)

    // Dark mode
    val DarkBody = Color(0xFFDEE2E6)
    val DarkBg = Color(0xFF212529)
    val DarkBorder = Color(0xFF495057)
    val DarkSecondaryBg = Color(0xFF343A40)
    val DarkTertiaryBg = Color(0xFF2B3035)
    val DarkMuted = Color(0xFFADB5BD)
    val DarkPrimaryText = Color(0xFF6EA8FE)
    val DarkDangerText = Color(0xFFEA868F)
    /** 4.0:1 on the dark page; Bootstrap's #495057 is 1.9:1. */
    val DarkControlBorder = Color(0xFF7A838C)
}

/** Colors Material's scheme has no slot for: Bootstrap's semantic colors. */
@Immutable
data class BsColors(
    val success: Color,
    val warning: Color,
    val border: Color,
    val muted: Color,
    /** Link / outline-button text: brighter blue in dark mode, as in Bootstrap. */
    val link: Color,
    /** Borders of controls; see [Bs.ControlBorder]. */
    val controlBorder: Color,
    /**
     * Top bar: brand blue in light mode. In dark mode a full-width bright blue bar glares,
     * so it uses a raised dark surface and lets buttons carry the blue.
     */
    val navbar: Color,
)

private val LightBsColors = BsColors(
    success = Bs.Success,
    warning = Bs.Warning,
    border = Bs.Border,
    muted = Bs.Muted,
    link = Bs.Primary,
    controlBorder = Bs.ControlBorder,
    navbar = Bs.Primary,
)

private val DarkBsColors = BsColors(
    success = Bs.Success,
    warning = Bs.Warning,
    border = Bs.DarkBorder,
    muted = Bs.DarkMuted,
    link = Bs.DarkPrimaryText,
    controlBorder = Bs.DarkControlBorder,
    navbar = Bs.DarkTertiaryBg,
)

val LocalBsColors = staticCompositionLocalOf { LightBsColors }

private val LightColors = lightColorScheme(
    primary = Bs.Primary,
    onPrimary = Bs.White,
    primaryContainer = Color(0xFFCFE2FF),
    onPrimaryContainer = Color(0xFF052C65),
    inversePrimary = Bs.DarkPrimaryText,
    secondary = Bs.Secondary,
    onSecondary = Bs.White,
    secondaryContainer = Bs.SecondaryBg,
    onSecondaryContainer = Bs.Body,
    tertiary = Bs.Success,
    onTertiary = Bs.White,
    // Two surface levels: a light grey page with white cards, inputs, menus and dialogs on it.
    background = Bs.TertiaryBg,
    onBackground = Bs.Body,
    surface = Bs.White,
    onSurface = Bs.Body,
    surfaceVariant = Bs.TertiaryBg,
    onSurfaceVariant = Bs.Muted,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Bs.White,
    surfaceContainerLow = Bs.TertiaryBg,
    surfaceContainer = Bs.White,
    surfaceContainerHigh = Bs.White,
    surfaceContainerHighest = Bs.SecondaryBg,
    outline = Bs.ControlBorder,
    outlineVariant = Bs.Border,
    error = Bs.Danger,
    onError = Bs.White,
    errorContainer = Color(0xFFF8D7DA),
    onErrorContainer = Color(0xFF58151C),
    inverseSurface = Bs.Body,
    inverseOnSurface = Bs.White,
    scrim = Color(0x80000000),
)

private val DarkColors = darkColorScheme(
    primary = Bs.Primary,
    onPrimary = Bs.White,
    primaryContainer = Color(0xFF031633),
    onPrimaryContainer = Bs.DarkPrimaryText,
    inversePrimary = Bs.Primary,
    secondary = Bs.Secondary,
    onSecondary = Bs.White,
    secondaryContainer = Bs.DarkSecondaryBg,
    onSecondaryContainer = Bs.DarkBody,
    tertiary = Bs.Success,
    onTertiary = Bs.White,
    // Page, then raised cards and inputs, then menus and dialogs above those.
    background = Bs.DarkBg,
    onBackground = Bs.DarkBody,
    surface = Bs.DarkTertiaryBg,
    onSurface = Bs.DarkBody,
    surfaceVariant = Bs.DarkTertiaryBg,
    onSurfaceVariant = Bs.DarkMuted,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = Color(0xFF1A1D20),
    surfaceContainerLow = Bs.DarkTertiaryBg,
    surfaceContainer = Bs.DarkSecondaryBg,
    surfaceContainerHigh = Bs.DarkSecondaryBg,
    surfaceContainerHighest = Bs.DarkSecondaryBg,
    outline = Bs.DarkControlBorder,
    outlineVariant = Bs.DarkBorder,
    error = Bs.DarkDangerText,
    onError = Bs.DarkBg,
    errorContainer = Color(0xFF2C0B0E),
    onErrorContainer = Bs.DarkDangerText,
    inverseSurface = Bs.DarkBody,
    inverseOnSurface = Bs.DarkBg,
    scrim = Color(0x99000000),
)

/** Bootstrap's 0.375rem / 0.5rem corners instead of Material's large rounding. */
private val BsShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

/** Bootstrap headings are weight 500; body text is 16sp. */
private val BsTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium),
        titleSmall = titleSmall.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
        labelLarge = labelLarge.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    )
}

@Composable
fun ReminderTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalBsColors provides if (dark) DarkBsColors else LightBsColors) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            shapes = BsShapes,
            typography = BsTypography,
            content = content,
        )
    }
}

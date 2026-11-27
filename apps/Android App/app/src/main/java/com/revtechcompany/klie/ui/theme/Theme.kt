package com.revtechcompany.klie.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Exact tokens -> Kotlin Design System: "Design for Human"
object KlieColors {
    // Brand palette from Design System
    val Primary = Color(0xFFCD5900)       // #CD5900 Vibrant Warm Amber / Orange
    val Secondary = Color(0xFFFCDDCE)     // #FCDDCE Soft Peach
    val Tertiary = Color(0xFF222A2E)      // #222A2E Deep Slate Navy

    // Grayscale / Neutral ramp
    val Neutral01 = Color(0xFFFAFAFA)     // 01 #FAFAFA Lightest background
    val Neutral02 = Color(0xFFCDC9C8)     // 02 #CDC9C8 Soft light warm gray
    val Neutral03 = Color(0xFF948E8A)     // 03 #948E8A Medium muted gray
    val Neutral04 = Color(0xFF524B48)     // 04 #524B48 Deep charcoal gray
    val Neutral05 = Color(0xFF221E1C)     // 05 #221E1C Near-black warm dark

    // Dark (default)
    val Surface900 = Neutral05            // #221E1C
    val Surface800 = Color(0xFF292422)    // slightly elevated dark
    val Surface700 = Color(0xFF332D2A)    // dark card surface
    val Surface600 = Neutral04            // #524B48
    val Primary500 = Primary              // #CD5900
    val Primary400 = Color(0xFFE06B12)    // slightly lighter warm amber
    val TextHigh = Neutral01              // #FAFAFA
    val TextMuted = Neutral02             // #CDC9C8
    val TextSubtle = Neutral03            // #948E8A

    // Light
    val LightSurface900 = Neutral01       // #FAFAFA
    val LightTextHigh = Neutral05         // #221E1C
    val LightTextMuted = Neutral03        // #948E8A
    val LightBorder = Color(0x2B221E1C)

    // Accents used across Chat / Me / Wizard screens
    val Gold = Color(0xFFFFB300)
    val Green = Color(0xFF34D399)
    val SwitchGreen = Color(0xFF34C759)
    val Red = Color(0xFFF87171)
    val RedStrong = Color(0xFFFF4D6B)
    val RoseLight = Color(0xFFFB7185)
    val Blue = Color(0xFF60A5FA)
    val BrightBlue = Color(0xFF0A84FF)
    val Purple = Color(0xFF9B8CFF)
    val PurpleDeep = Color(0xFF7C5CFF)
    val PurpleLight = Color(0xFFC084FC)
    val PurpleDim = Color(0xFFA855F7)
    val Amber = Primary
    val AmberDeep = Color(0xFFB54C00)
    val StarYellow = Color(0xFFFFCC00)
    val Indigo = Color(0xFF4F46E5)
    val Cyan = Color(0xFF06B6D4)
    val TicketBeige = Secondary
    val TicketInk = Neutral05
    val TicketGray = Neutral04
    val TicketBorder = Neutral03
    val Card = Color(0xFF292422)
    val Sheet = Neutral05
    val WizardBg = Neutral05
    val CardAlt = Color(0xFF332D2A)
    val InputBg = Color(0xFF191614)
    val ModelDownloadBg = Color(0xFF191614)
    val PlaceholderCard = Neutral02

    // Corner radii (KlieTheme.radius*)
    const val Radius2xl = 32
    const val RadiusXl = 26
    const val RadiusLg = 20
    const val RadiusMd = 16
}

object KlieTypography {
    val Display = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    val H1 = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp)
    val H2 = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold)
    val H3 = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold)
    val Paragraph = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp)
    val Caption = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)

    // Legacy aliases mapped cleanly
    val Title = H1
    val Heading = H2
    val Section = H3
    val Body = Paragraph
    val Callout = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val Micro = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
    val Tiny = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
    val Mono = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
}

private val KlieDarkScheme = darkColorScheme(
    primary = KlieColors.Primary,
    onPrimary = Color.White,
    secondary = KlieColors.Secondary,
    onSecondary = KlieColors.Tertiary,
    tertiary = KlieColors.Tertiary,
    onTertiary = Color.White,
    background = KlieColors.Neutral05,
    onBackground = KlieColors.Neutral01,
    surface = KlieColors.Surface800,
    onSurface = KlieColors.Neutral01,
    surfaceVariant = KlieColors.Surface700,
    onSurfaceVariant = KlieColors.Neutral02,
    outline = KlieColors.Neutral04.copy(alpha = 0.5f),
    outlineVariant = KlieColors.Neutral04.copy(alpha = 0.25f),
    error = KlieColors.Red
)

private val KlieLightScheme = lightColorScheme(
    primary = KlieColors.Primary,
    onPrimary = Color.White,
    secondary = KlieColors.Secondary,
    onSecondary = KlieColors.Tertiary,
    tertiary = KlieColors.Tertiary,
    onTertiary = Color.White,
    background = KlieColors.Neutral01,
    onBackground = KlieColors.Neutral05,
    surface = Color.White,
    onSurface = KlieColors.Neutral05,
    surfaceVariant = KlieColors.Neutral02.copy(alpha = 0.35f),
    onSurfaceVariant = KlieColors.Neutral04,
    outline = KlieColors.Neutral02,
    outlineVariant = KlieColors.Neutral02.copy(alpha = 0.5f),
    error = KlieColors.Red
)

private val KlieMaterialTypography = Typography(
    displayLarge = KlieTypography.Display,
    headlineMedium = KlieTypography.H1,
    titleLarge = KlieTypography.H2,
    titleMedium = KlieTypography.H3,
    bodyLarge = KlieTypography.Paragraph,
    bodyMedium = KlieTypography.Callout,
    bodySmall = KlieTypography.Caption,
    labelSmall = KlieTypography.Tiny
)

// Theme mode override: SYSTEM follows the OS (default), LIGHT/DARK force a scheme.
enum class ThemeMode {
    SYSTEM, LIGHT, DARK;

    companion object {
        fun fromName(raw: String?): ThemeMode =
            values().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SYSTEM
    }
}

// CONTRACT with MainActivity: fun KlieTheme(themeMode: ThemeMode = ..., systemDark: Boolean = ..., content: ...)
@Composable
fun KlieTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    systemDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    MaterialTheme(
        colorScheme = if (dark) KlieDarkScheme else KlieLightScheme,
        typography = KlieMaterialTypography,
        content = content
    )
}

// Legacy Boolean overload (kept for callers that already resolved the mode).
@Composable
fun KlieTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) KlieDarkScheme else KlieLightScheme,
        typography = KlieMaterialTypography,
        content = content
    )
}

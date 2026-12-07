package com.developersforrum.company.app.ui.theme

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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

object DevHubPalette {
    val CanvasBackground = Color(0xFFFCF8F9)
    val BlushTint = Color(0xFFFBECEF)
    val CrimsonDeep = Color(0xFF7B050C)
    val CrimsonPrimary = Color(0xFFB30E17)
    val CrimsonBright = Color(0xFFDC1922)
    val HomeCrimson = Color(0xFFE51A24)
    val WaveMid = Color(0xFF9E0B13)
    val WaveLight = Color(0xFFCC151E)
    val InkPrimary = Color(0xFF111318)
    val InkSecondary = Color(0xFF4B5563)
    val InkMuted = Color(0xFF71717A)
    val CardSurface = Color(0xFFFFFFFF)
    val InputFill = Color(0xFFF6F7F9)
    val InputBorder = Color(0xFFD4D4D8)
    val DividerHairline = Color(0xFFE4E4E7)
    val LogoDarkTop = Color(0xFF0A0405)
    val LogoDarkBottom = Color(0xFF210609)
    val SuccessGreen = Color(0xFF15803D)
}

@Immutable
data class DevHubSurfaceColors(
    val isDark: Boolean,
    val background: Color,
    val cardBackground: Color,
    val cardBorder: Color,
    val chipContainer: Color,
    val chipBorder: Color,
    val chipSelected: Color,
    val chipText: Color,
    val iconCircleContainer: Color,
    val iconCircleBorder: Color,
    val bottomBarBackground: Color,
    val bottomBarBorder: Color,
    val brandDevText: Color,
    val brandHubText: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentCrimson: Color
)

private val DarkSurfaceColors = DevHubSurfaceColors(
    isDark = true,
    background = Color(0xFF09090B),
    cardBackground = Color(0xFF141416),
    cardBorder = Color(0xFF232328),
    chipContainer = Color(0xFF1B1B1F),
    chipBorder = Color(0xFF27272D),
    chipSelected = Color(0xFFE51A24),
    chipText = Color(0xFFE4E4E7),
    iconCircleContainer = Color(0xFF18181B),
    iconCircleBorder = Color(0xFF27272D),
    bottomBarBackground = Color(0xFF0C0C0F),
    bottomBarBorder = Color(0xFF202026),
    brandDevText = Color(0xFFFFFFFF),
    brandHubText = Color(0xFFE51A24),
    textPrimary = Color(0xFFF4F4F5),
    textSecondary = Color(0xFFA1A1AA),
    accentCrimson = Color(0xFFE51A24)
)

private val LightSurfaceColors = DevHubSurfaceColors(
    isDark = false,
    background = Color(0xFFFCF8F9),
    cardBackground = Color(0xFFFFFFFF),
    cardBorder = Color(0xFFECE5E7),
    chipContainer = Color(0xFFF2EEF0),
    chipBorder = Color(0xFFE2D9DC),
    chipSelected = Color(0xFFD11922),
    chipText = Color(0xFF27272A),
    iconCircleContainer = Color(0xFFF3EFF0),
    iconCircleBorder = Color(0xFFE4DCE0),
    bottomBarBackground = Color(0xFFFFFFFF),
    bottomBarBorder = Color(0xFFE9E2E4),
    brandDevText = Color(0xFF111318),
    brandHubText = Color(0xFFB30E17),
    textPrimary = Color(0xFF111318),
    textSecondary = Color(0xFF52525B),
    accentCrimson = Color(0xFFD11922)
)

val LocalDevHubColors = staticCompositionLocalOf { DarkSurfaceColors }

val PlusJakartaSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans, FontWeight.ExtraBold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

private val DevHubLightColors = lightColorScheme(
    primary = DevHubPalette.CrimsonPrimary,
    onPrimary = Color.White,
    primaryContainer = DevHubPalette.BlushTint,
    onPrimaryContainer = DevHubPalette.CrimsonDeep,
    secondary = DevHubPalette.CrimsonBright,
    onSecondary = Color.White,
    background = DevHubPalette.CanvasBackground,
    onBackground = DevHubPalette.InkPrimary,
    surface = DevHubPalette.CardSurface,
    onSurface = DevHubPalette.InkPrimary,
    surfaceVariant = DevHubPalette.InputFill,
    onSurfaceVariant = DevHubPalette.InkSecondary,
    outline = DevHubPalette.InputBorder,
    outlineVariant = DevHubPalette.DividerHairline,
    error = DevHubPalette.CrimsonBright,
    onError = Color.White
)

private val DevHubDarkColors = darkColorScheme(
    primary = DevHubPalette.HomeCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF330A0E),
    onPrimaryContainer = Color(0xFFFFDADE),
    secondary = DevHubPalette.CrimsonBright,
    onSecondary = Color.White,
    background = Color(0xFF09090B),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF141416),
    onSurface = Color(0xFFF4F4F5),
    surfaceVariant = Color(0xFF1B1B1F),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF27272D),
    outlineVariant = Color(0xFF202026),
    error = DevHubPalette.HomeCrimson,
    onError = Color.White
)

private val DevHubTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp
    ),
    titleLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp
    )
)

private val DevHubShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DevHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DevHubDarkColors else DevHubLightColors
    val surfaceColors = if (darkTheme) DarkSurfaceColors else LightSurfaceColors

    CompositionLocalProvider(LocalDevHubColors provides surfaceColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DevHubTypography,
            shapes = DevHubShapes,
            content = content
        )
    }
}

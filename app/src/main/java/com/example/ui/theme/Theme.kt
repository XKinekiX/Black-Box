package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class PosExtendedColors(
    val success: Color,
    val surplus: Color,
    val deficit: Color,
    val dangerBorder: Color,
    val cyan: Color,
    val dayAccent: Color,
    val dayChipBg: Color,
    val nightAccent: Color,
    val nightChipBg: Color,
    val whatsapp: Color
)

private val DarkPosExtendedColors = PosExtendedColors(
    success = SuccessGreen,
    surplus = SurplusBlue,
    deficit = DeficitRed,
    dangerBorder = DeleteRedBorder,
    cyan = StockCyan,
    dayAccent = DayAmber,
    dayChipBg = DayChipBg,
    nightAccent = StockCyan,
    nightChipBg = NightChipBg,
    whatsapp = WhatsAppGreen
)

private val LightPosExtendedColors = PosExtendedColors(
    success = LightSuccessGreen,
    surplus = LightSurplusBlue,
    deficit = LightDeficitRed,
    dangerBorder = LightDeleteRedBorder,
    cyan = LightStockCyan,
    dayAccent = LightDayAmber,
    dayChipBg = LightDayChipBg,
    nightAccent = LightNightAccent,
    nightChipBg = LightNightChipBg,
    whatsapp = WhatsAppGreen
)

val LocalPosColors = staticCompositionLocalOf { DarkPosExtendedColors }

val MaterialTheme.posColors: PosExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalPosColors.current

private val PosDarkColorScheme = darkColorScheme(
    primary = TextPrimary,
    onPrimary = OledBlack,
    primaryContainer = InputDark,
    onPrimaryContainer = TextPrimary,
    secondary = StockCyan,
    onSecondary = OledBlack,
    secondaryContainer = SurfaceDark,
    onSecondaryContainer = TextSecondary,
    tertiary = WhatsAppGreen,
    onTertiary = TextPrimary,
    background = OledBlack,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceDark,
    onSurfaceVariant = TextMuted,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = SurfaceDark,
    surfaceContainer = CardDark,
    surfaceContainerHigh = InputDark,
    surfaceContainerHighest = BorderSubtle,
    outline = BorderLight,
    outlineVariant = BorderSubtle,
    error = DeficitRed,
    onError = OledBlack
)

private val PosLightColorScheme = lightColorScheme(
    primary = LightTextPrimary,
    onPrimary = LightSurface,
    primaryContainer = LightSurfaceVariant,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightStockCyan,
    onSecondary = LightSurface,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightTextPrimary,
    tertiary = WhatsAppGreen,
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightInputBg,
    surfaceContainerHighest = LightBorderSubtle,
    outline = LightBorderStrong,
    outlineVariant = LightBorderSubtle,
    error = LightDeficitRed,
    onError = Color.White
)

val PosShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ControlDeVentasTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) PosDarkColorScheme else PosLightColorScheme
    val extendedColors = if (darkTheme) DarkPosExtendedColors else LightPosExtendedColors

    CompositionLocalProvider(LocalPosColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PosShapes,
            content = content
        )
    }
}

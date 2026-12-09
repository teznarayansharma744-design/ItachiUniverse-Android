package com.itachi.universe.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.itachi.universe.R

/** Material 3 colours: solid red on black (dark) and solid red on white (light). */
private val DarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE53950),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF4A0D16),
    onPrimaryContainer = Color(0xFFFFD9DC),
    secondary = Color(0xFFE6BDC0),
    onSecondary = Color(0xFF3A1D20),
    secondaryContainer = Color(0xFF2E2224),
    onSecondaryContainer = Color(0xFFF4DDDF),
    tertiary = Color(0xFFE9C08A),
    background = Color(0xFF0B0B0C),
    onBackground = Color(0xFFECE7E8),
    surface = Color(0xFF0B0B0C),
    onSurface = Color(0xFFECE7E8),
    surfaceVariant = Color(0xFF262324),
    onSurfaceVariant = Color(0xFFB7ADAF),
    surfaceContainerLowest = Color(0xFF070708),
    surfaceContainerLow = Color(0xFF121112),
    surfaceContainer = Color(0xFF161516),
    surfaceContainerHigh = Color(0xFF1D1B1C),
    surfaceContainerHighest = Color(0xFF262324),
    outline = Color(0xFF5A5154),
    outlineVariant = Color(0xFF3A3436),
    error = Color(0xFFFFB4AB),
)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFFC8102E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD9),
    onPrimaryContainer = Color(0xFF410006),
    secondary = Color(0xFF775658),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDADB),
    onSecondaryContainer = Color(0xFF2C1517),
    tertiary = Color(0xFF745B2F),
    background = Color(0xFFF3ECEC),
    onBackground = Color(0xFF1F1A1B),
    surface = Color(0xFFF3ECEC),
    onSurface = Color(0xFF1F1A1B),
    surfaceVariant = Color(0xFFE6D9DA),
    onSurfaceVariant = Color(0xFF51474A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE6D9DA),
    outline = Color(0xFF7D6F72),
    outlineVariant = Color(0xFFCDBDBF),
    error = Color(0xFFBA1A1A),
)

private val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

/** Headlines: Inter Display, tight and heavy, so titles feel designed instead of default. */
val DisplayFont = FontFamily(
    Font(R.font.inter_display_bold, FontWeight.Bold),
    Font(R.font.inter_display_extrabold, FontWeight.ExtraBold),
)

private fun TextStyle.p(): TextStyle = copy(fontFamily = Poppins)

private fun poppinsTypography(): Typography {
    val b = Typography()
    return Typography(
        displayLarge = b.displayLarge.p(), displayMedium = b.displayMedium.p(), displaySmall = b.displaySmall.p(),
        headlineLarge = b.headlineLarge.p(), headlineMedium = b.headlineMedium.p(), headlineSmall = b.headlineSmall.p(),
        titleLarge = b.titleLarge.p(), titleMedium = b.titleMedium.p(), titleSmall = b.titleSmall.p(),
        bodyLarge = b.bodyLarge.p(), bodyMedium = b.bodyMedium.p(), bodySmall = b.bodySmall.p(),
        labelLarge = b.labelLarge.p(), labelMedium = b.labelMedium.p(), labelSmall = b.labelSmall.p(),
    )
}

private val ItachiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp), extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun ItachiTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = poppinsTypography(),
        shapes = ItachiShapes,
        content = content,
    )
}

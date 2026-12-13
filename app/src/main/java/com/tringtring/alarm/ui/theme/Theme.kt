package com.tringtring.alarm.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Vaste merkkleuren (los van licht/donker), o.a. voor illustraties. */
object TringColors {
    val Night = Color(0xFF0F0D24)
    val NightDeep = Color(0xFF08071A)
    val Indigo = Color(0xFF1E1B4B)
    val IndigoLight = Color(0xFF2E2A6B)
    val Violet = Color(0xFF4B3F8F)
    val Sun = Color(0xFFFFD36E)
    val Amber = Color(0xFFFFB067)
    val Orange = Color(0xFFFF8A3D)
    val Coral = Color(0xFFFF5E5B)
    val Rose = Color(0xFFFF8FA3)
    val Star = Color(0xFFEDE9FF)

    val sunriseBrush: Brush get() = Brush.linearGradient(listOf(Sun, Orange, Coral))
    val sunriseVertical: Brush get() = Brush.verticalGradient(listOf(Sun, Orange, Coral))
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB067),
    onPrimary = Color(0xFF3D1E00),
    primaryContainer = Color(0xFF6A3810),
    onPrimaryContainer = Color(0xFFFFDCC2),
    secondary = Color(0xFFC0BAFF),
    onSecondary = Color(0xFF241D6B),
    secondaryContainer = Color(0xFF363173),
    onSecondaryContainer = Color(0xFFE3DFFF),
    tertiary = Color(0xFFFF8F8C),
    onTertiary = Color(0xFF5A1214),
    tertiaryContainer = Color(0xFF7A2A2A),
    onTertiaryContainer = Color(0xFFFFDAD7),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F0D24),
    onBackground = Color(0xFFE9E6FF),
    surface = Color(0xFF0F0D24),
    onSurface = Color(0xFFE9E6FF),
    surfaceVariant = Color(0xFF2C2950),
    onSurfaceVariant = Color(0xFFB9B5D9),
    surfaceTint = Color(0xFFFFB067),
    inverseSurface = Color(0xFFE9E6FF),
    inverseOnSurface = Color(0xFF1C1A38),
    inversePrimary = Color(0xFF8A4A16),
    outline = Color(0xFF6F6B95),
    outlineVariant = Color(0xFF3A3762),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2F2C55),
    surfaceDim = Color(0xFF0F0D24),
    surfaceContainerLowest = Color(0xFF0A091B),
    surfaceContainerLow = Color(0xFF161431),
    surfaceContainer = Color(0xFF1B1938),
    surfaceContainerHigh = Color(0xFF242144),
    surfaceContainerHighest = Color(0xFF2E2B52),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFA3520F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC2),
    onPrimaryContainer = Color(0xFF331200),
    secondary = Color(0xFF4F48A6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3DFFF),
    onSecondaryContainer = Color(0xFF130A5F),
    tertiary = Color(0xFFB3383A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD7),
    onTertiaryContainer = Color(0xFF410006),
    background = Color(0xFFFCF8FF),
    onBackground = Color(0xFF1B1A2E),
    surface = Color(0xFFFCF8FF),
    onSurface = Color(0xFF1B1A2E),
    surfaceVariant = Color(0xFFE5E0F5),
    onSurfaceVariant = Color(0xFF48455E),
    outline = Color(0xFF79758F),
    outlineVariant = Color(0xFFCAC5DD),
    surfaceBright = Color(0xFFFCF8FF),
    surfaceDim = Color(0xFFDCD8E9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F2FF),
    surfaceContainer = Color(0xFFF0ECFA),
    surfaceContainerHigh = Color(0xFFEAE6F5),
    surfaceContainerHighest = Color(0xFFE4E0EF),
)

private val TringShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

/** true als het donkere thema actief is (voor illustraties die zich aanpassen). */
val LocalIsDarkTheme = staticCompositionLocalOf { true }

@Composable
fun TringTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors: ColorScheme = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colors,
            typography = TringTypography,
            shapes = TringShapes,
            content = content,
        )
    }
}

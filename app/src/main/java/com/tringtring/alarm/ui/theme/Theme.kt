package com.tringtring.alarm.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.tringtring.alarm.appContainer

/**
 * Vaste merkkleuren van het standaardthema 'Nacht'. Voor themabewuste kleuren gebruik je
 * [LocalTringPalette]; deze constanten blijven bestaan voor schermen die altijd donker zijn
 * (zoals het wekkerscherm).
 */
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

private val TringShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

/** true als het donkere thema actief is (voor illustraties die zich aanpassen). */
val LocalIsDarkTheme = androidx.compose.runtime.staticCompositionLocalOf { true }

/** Of Android zelf in donkere modus staat (buiten Compose). */
fun Context.isSystemDark(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** Het thema uit de opgeslagen instellingen, buiten Compose (bijv. in onCreate). */
fun Context.currentAppTheme(): AppTheme =
    AppThemes.resolve(appContainer.settings.current.themeId, isSystemDark())

/**
 * Edge-to-edge met iconkleuren in de systeembalken die passen bij het thema (donkere iconen bij
 * een licht thema) en een vensterachtergrond in de themakleur, zodat er bij het openen of wisselen
 * niets donker of licht doorflitst.
 */
fun ComponentActivity.applyThemeToWindow(theme: AppTheme) {
    val transparent = android.graphics.Color.TRANSPARENT
    val bars = if (theme.isDark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
    enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    window.setBackgroundDrawable(ColorDrawable(theme.colorScheme.background.toArgb()))
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = !theme.isDark
        isAppearanceLightNavigationBars = !theme.isDark
    }
}

/** Het door de gebruiker gekozen thema-id ('systeem' inbegrepen), live uit de instellingen. */
@Composable
fun rememberSelectedThemeId(): String {
    val context = LocalContext.current
    val view = LocalView.current
    if (view.isInEditMode) return AppThemes.NACHT
    val repo = remember(context) { context.appContainer.settings }
    val settings by repo.settings.collectAsState()
    return settings.themeId
}

/**
 * App-thema. Leest het gekozen thema live uit de instellingen (wijzigen werkt direct, zonder
 * herstart) en zet de kleur van de iconen in de status- en navigatiebalk passend bij licht/donker.
 *
 * @param themeId optioneel vast thema-id; standaard het thema uit de instellingen.
 */
@Composable
fun TringTheme(
    themeId: String? = null,
    content: @Composable () -> Unit,
) {
    val selected = themeId ?: rememberSelectedThemeId()
    val systemDark = isSystemInDarkTheme()
    val theme = remember(selected, systemDark) { AppThemes.resolve(selected, systemDark) }
    val view = LocalView.current

    if (!view.isInEditMode) {
        DisposableEffect(theme.id) {
            (view.context as? ComponentActivity)?.applyThemeToWindow(theme)
            onDispose { }
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides theme.isDark,
        LocalTringPalette provides theme.palette,
        LocalAppTheme provides theme,
    ) {
        MaterialTheme(
            colorScheme = theme.colorScheme,
            typography = TringTypography,
            shapes = TringShapes,
            content = content,
        )
    }
}

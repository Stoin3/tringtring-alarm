package com.tringtring.alarm.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Merkkleuren van een thema, naast het Material3-[ColorScheme]. Gebruikt voor illustraties,
 * de 'volgende wekker'-kop en andere plekken waar de huisstijl meer is dan de standaardrollen.
 *
 * - zon-familie ([sun], [amber], [orange], [coral]): het warme accent (wekker, zonsopgang).
 * - lucht-familie ([skyDeep], [skyMid], [skyHigh], ...): de 'nachtlucht' in illustraties.
 * - [heroGradient] met [heroContent] en [heroAccent]: de grote kop op het wekkeroverzicht.
 */
@Immutable
data class TringPalette(
    val isDark: Boolean,
    val sun: Color,
    val amber: Color,
    val orange: Color,
    val coral: Color,
    val rose: Color,
    val skyDeep: Color,
    val skyMid: Color,
    val skyHigh: Color,
    val skyGlow: Color,
    val dusk: Color,
    val duskWarm: Color,
    val star: Color,
    val moon: Color,
    val hillBack: Color,
    val hillFront: Color,
    val clockFace: Color,
    val heroGradient: List<Color>,
    val heroContent: Color = Color.White,
    val heroAccent: Color = sun,
) {
    val sunriseColors: List<Color> get() = listOf(sun, orange, coral)
    val sunriseBrush: Brush get() = Brush.linearGradient(sunriseColors)
    val sunriseVertical: Brush get() = Brush.verticalGradient(sunriseColors)
    val heroBrush: Brush get() = Brush.linearGradient(heroGradient)

    /** Lichte variant van de zon, voor belletjes en gloed. */
    val sunLight: Color get() = lerp(sun, Color.White, 0.35f)
    /** Kaartje/vlak in illustraties, iets lichter dan de lucht. */
    val artCard: Color get() = lerp(skyMid, skyHigh, 0.22f)
    val artCardStroke: Color get() = lerp(skyMid, skyHigh, 0.5f)
    val artTrack: Color get() = lerp(skyMid, skyHigh, 0.8f)
    /** Behuizing van een telefoon in illustraties. */
    val device: Color get() = lerp(skyDeep, Color.Black, 0.45f)
}

/** Een volledig app-thema: Material3-kleuren plus merkpalet. */
@Immutable
data class AppTheme(
    val id: String,
    val name: String,
    val description: String,
    val colorScheme: ColorScheme,
    val palette: TringPalette,
) {
    val isDark: Boolean get() = palette.isDark
}

/** Keuze in de themakiezer. 'systeem' is geen eigen thema maar volgt licht/donker van Android. */
@Immutable
data class ThemeOption(val id: String, val name: String, val description: String)

/** Het palet van het actieve thema. */
val LocalTringPalette = staticCompositionLocalOf { AppThemes.Nacht.palette }

/** Het actieve thema (na het oplossen van 'systeem'). */
val LocalAppTheme = staticCompositionLocalOf { AppThemes.Nacht }

object AppThemes {
    const val NACHT = "nacht"
    const val ZONSOPGANG = "zonsopgang"
    const val OCEAAN = "oceaan"
    const val BOS = "bos"
    const val LAVENDEL = "lavendel"
    const val AMOLED = "amoled"
    const val SYSTEEM = "systeem"

    // ---------------------------------------------------------------------------------------------
    // Nacht: diep nachtblauw/indigo met een warm zonsopgang-accent (standaard).

    val Nacht = AppTheme(
        id = NACHT,
        name = "Nacht",
        description = "Diep nachtblauw met warme zonsopgang-accenten.",
        colorScheme = darkColorScheme(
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
        ),
        palette = TringPalette(
            isDark = true,
            sun = Color(0xFFFFD36E),
            amber = Color(0xFFFFB067),
            orange = Color(0xFFFF8A3D),
            coral = Color(0xFFFF5E5B),
            rose = Color(0xFFFF8FA3),
            skyDeep = Color(0xFF08071A),
            skyMid = Color(0xFF1E1B4B),
            skyHigh = Color(0xFF4B3F8F),
            skyGlow = Color(0xFF2E2A6B),
            dusk = Color(0xFF8C4A6E),
            duskWarm = Color(0xFFE0736A),
            star = Color(0xFFEDE9FF),
            moon = Color(0xFFFFE6A8),
            hillBack = Color(0xFF2B2661),
            hillFront = Color(0xFF1A1740),
            clockFace = Color(0xFF221E52),
            heroGradient = listOf(Color(0xFF1E1B4B), Color(0xFF4B3F8F), Color(0xFF8C4A6E)),
        ),
    )

    // ---------------------------------------------------------------------------------------------
    // Zonsopgang: warm en licht, crème met perzik en koraal.

    val Zonsopgang = AppTheme(
        id = ZONSOPGANG,
        name = "Zonsopgang",
        description = "Licht en warm: crème, perzik en koraal.",
        colorScheme = lightColorScheme(
            primary = Color(0xFFB0432C),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFFFDAD1),
            onPrimaryContainer = Color(0xFF3D0700),
            secondary = Color(0xFF835400),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFFDDB0),
            onSecondaryContainer = Color(0xFF2A1800),
            tertiary = Color(0xFF6C4D99),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFEDDCFF),
            onTertiaryContainer = Color(0xFF26094E),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            background = Color(0xFFFFF8F3),
            onBackground = Color(0xFF2A1F1A),
            surface = Color(0xFFFFF8F3),
            onSurface = Color(0xFF2A1F1A),
            surfaceVariant = Color(0xFFF6DED3),
            onSurfaceVariant = Color(0xFF55433C),
            surfaceTint = Color(0xFFB0432C),
            inverseSurface = Color(0xFF3F2D27),
            inverseOnSurface = Color(0xFFFFEDE6),
            inversePrimary = Color(0xFFFFB4A1),
            outline = Color(0xFF87736B),
            outlineVariant = Color(0xFFDAC2B8),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFFFFF8F3),
            surfaceDim = Color(0xFFEBD8CF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFFF1EA),
            surfaceContainer = Color(0xFFFCEAE1),
            surfaceContainerHigh = Color(0xFFF7E3D9),
            surfaceContainerHighest = Color(0xFFF1DDD3),
        ),
        palette = TringPalette(
            isDark = false,
            sun = Color(0xFFFFC94D),
            amber = Color(0xFFFFA65C),
            orange = Color(0xFFFF7F50),
            coral = Color(0xFFE8574F),
            rose = Color(0xFFFF9AA8),
            skyDeep = Color(0xFF6A4B96),
            skyMid = Color(0xFFB0659C),
            skyHigh = Color(0xFFF08F86),
            skyGlow = Color(0xFFFFC8AE),
            dusk = Color(0xFFD9708A),
            duskWarm = Color(0xFFFF9C7A),
            star = Color(0xFFFFF6EC),
            moon = Color(0xFFFFF1C9),
            hillBack = Color(0xFFC86A7A),
            hillFront = Color(0xFF9A4E6C),
            clockFace = Color(0xFF4E2C52),
            heroGradient = listOf(Color(0xFFD9573F), Color(0xFFC04A68), Color(0xFF85468C)),
            heroAccent = Color(0xFFFFE1A1),
        ),
    )

    // ---------------------------------------------------------------------------------------------
    // Oceaan: donker petrol met cyaan en zeeschuim.

    val Oceaan = AppTheme(
        id = OCEAAN,
        name = "Oceaan",
        description = "Donker petrol met cyaan en zeeschuim.",
        colorScheme = darkColorScheme(
            primary = Color(0xFF5FD8E0),
            onPrimary = Color(0xFF00363A),
            primaryContainer = Color(0xFF00525A),
            onPrimaryContainer = Color(0xFF9CF0F7),
            secondary = Color(0xFF86DDB6),
            onSecondary = Color(0xFF003827),
            secondaryContainer = Color(0xFF0F513D),
            onSecondaryContainer = Color(0xFFA8F6D2),
            tertiary = Color(0xFFFFB59A),
            onTertiary = Color(0xFF561F0B),
            tertiaryContainer = Color(0xFF73351F),
            onTertiaryContainer = Color(0xFFFFDBCE),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            background = Color(0xFF061A1F),
            onBackground = Color(0xFFD8F1F2),
            surface = Color(0xFF061A1F),
            onSurface = Color(0xFFD8F1F2),
            surfaceVariant = Color(0xFF1D3A40),
            onSurfaceVariant = Color(0xFFAFCBCF),
            surfaceTint = Color(0xFF5FD8E0),
            inverseSurface = Color(0xFFD8F1F2),
            inverseOnSurface = Color(0xFF163338),
            inversePrimary = Color(0xFF00696F),
            outline = Color(0xFF79959A),
            outlineVariant = Color(0xFF2A474D),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFF27444A),
            surfaceDim = Color(0xFF061A1F),
            surfaceContainerLowest = Color(0xFF031216),
            surfaceContainerLow = Color(0xFF0B2228),
            surfaceContainer = Color(0xFF10282E),
            surfaceContainerHigh = Color(0xFF183439),
            surfaceContainerHighest = Color(0xFF223F45),
        ),
        palette = TringPalette(
            isDark = true,
            sun = Color(0xFFFFDE8A),
            amber = Color(0xFFFFBE7A),
            orange = Color(0xFFFF9A6E),
            coral = Color(0xFFFF7B72),
            rose = Color(0xFFFFA3A8),
            skyDeep = Color(0xFF021115),
            skyMid = Color(0xFF0A3540),
            skyHigh = Color(0xFF13707A),
            skyGlow = Color(0xFF0F5560),
            dusk = Color(0xFF2F8C8C),
            duskWarm = Color(0xFFE59A7E),
            star = Color(0xFFE0FBFF),
            moon = Color(0xFFFFF0C2),
            hillBack = Color(0xFF0E4A54),
            hillFront = Color(0xFF062C33),
            clockFace = Color(0xFF0A2C34),
            heroGradient = listOf(Color(0xFF0A3F4A), Color(0xFF0C6872), Color(0xFF2D8F8A)),
        ),
    )

    // ---------------------------------------------------------------------------------------------
    // Bos: donker mosgroen met amber.

    val Bos = AppTheme(
        id = BOS,
        name = "Bos",
        description = "Donker mosgroen met warm amber.",
        colorScheme = darkColorScheme(
            primary = Color(0xFFFFC266),
            onPrimary = Color(0xFF432C00),
            primaryContainer = Color(0xFF614000),
            onPrimaryContainer = Color(0xFFFFDEAD),
            secondary = Color(0xFFA8D08D),
            onSecondary = Color(0xFF173807),
            secondaryContainer = Color(0xFF2E4F1E),
            onSecondaryContainer = Color(0xFFC3EDA7),
            tertiary = Color(0xFFF0B7C7),
            onTertiary = Color(0xFF4B2530),
            tertiaryContainer = Color(0xFF653B47),
            onTertiaryContainer = Color(0xFFFFD9E2),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            background = Color(0xFF0E1510),
            onBackground = Color(0xFFE0E8DB),
            surface = Color(0xFF0E1510),
            onSurface = Color(0xFFE0E8DB),
            surfaceVariant = Color(0xFF2D3A2A),
            onSurfaceVariant = Color(0xFFBFCBB7),
            surfaceTint = Color(0xFFFFC266),
            inverseSurface = Color(0xFFE0E8DB),
            inverseOnSurface = Color(0xFF2C332B),
            inversePrimary = Color(0xFF805600),
            outline = Color(0xFF8A9583),
            outlineVariant = Color(0xFF3B4838),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFF343E32),
            surfaceDim = Color(0xFF0E1510),
            surfaceContainerLowest = Color(0xFF09100B),
            surfaceContainerLow = Color(0xFF151D16),
            surfaceContainer = Color(0xFF1A231B),
            surfaceContainerHigh = Color(0xFF232E23),
            surfaceContainerHighest = Color(0xFF2E392D),
        ),
        palette = TringPalette(
            isDark = true,
            sun = Color(0xFFFFD36E),
            amber = Color(0xFFFFB84D),
            orange = Color(0xFFF29A3A),
            coral = Color(0xFFD9703C),
            rose = Color(0xFFF0B7C7),
            skyDeep = Color(0xFF060E08),
            skyMid = Color(0xFF14301A),
            skyHigh = Color(0xFF2E5A30),
            skyGlow = Color(0xFF24452A),
            dusk = Color(0xFF7A6A2E),
            duskWarm = Color(0xFFD9944A),
            star = Color(0xFFF3F5DA),
            moon = Color(0xFFFFEDB0),
            hillBack = Color(0xFF1F4426),
            hillFront = Color(0xFF10261A),
            clockFace = Color(0xFF173020),
            heroGradient = listOf(Color(0xFF173520), Color(0xFF2C5530), Color(0xFF6B6228)),
        ),
    )

    // ---------------------------------------------------------------------------------------------
    // Lavendel: licht lila met orchidee en een warm accent.

    val Lavendel = AppTheme(
        id = LAVENDEL,
        name = "Lavendel",
        description = "Licht lila met orchidee en een warm accent.",
        colorScheme = lightColorScheme(
            primary = Color(0xFF6B4FA8),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFEADDFF),
            onPrimaryContainer = Color(0xFF24005B),
            secondary = Color(0xFF9C3F6B),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFFFD9E5),
            onSecondaryContainer = Color(0xFF3E0022),
            tertiary = Color(0xFF8F4E1F),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFFFDBC8),
            onTertiaryContainer = Color(0xFF311300),
            error = Color(0xFFBA1A1A),
            onError = Color(0xFFFFFFFF),
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            background = Color(0xFFFDF7FF),
            onBackground = Color(0xFF1E1A25),
            surface = Color(0xFFFDF7FF),
            onSurface = Color(0xFF1E1A25),
            surfaceVariant = Color(0xFFE8DFF2),
            onSurfaceVariant = Color(0xFF4A4455),
            surfaceTint = Color(0xFF6B4FA8),
            inverseSurface = Color(0xFF332F3A),
            inverseOnSurface = Color(0xFFF5EEFB),
            inversePrimary = Color(0xFFD3BBFF),
            outline = Color(0xFF7B7486),
            outlineVariant = Color(0xFFCCC3D7),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFFFDF7FF),
            surfaceDim = Color(0xFFDED7E5),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8F1FD),
            surfaceContainer = Color(0xFFF2EAF8),
            surfaceContainerHigh = Color(0xFFECE4F3),
            surfaceContainerHighest = Color(0xFFE6DEED),
        ),
        palette = TringPalette(
            isDark = false,
            sun = Color(0xFFFFCF7A),
            amber = Color(0xFFFFAE8A),
            orange = Color(0xFFF08AA8),
            coral = Color(0xFFB873D6),
            rose = Color(0xFFF5A8C4),
            skyDeep = Color(0xFF4F3B8A),
            skyMid = Color(0xFF7E62BC),
            skyHigh = Color(0xFFC29AD9),
            skyGlow = Color(0xFFD9C6F5),
            dusk = Color(0xFFDC8FB6),
            duskWarm = Color(0xFFFFB3A0),
            star = Color(0xFFFFFFFF),
            moon = Color(0xFFFFF0CC),
            hillBack = Color(0xFF9479C6),
            hillFront = Color(0xFF6E54A6),
            clockFace = Color(0xFF3D2A66),
            heroGradient = listOf(Color(0xFF5E43A0), Color(0xFF8655B2), Color(0xFFB05C93)),
            heroAccent = Color(0xFFFFE0A8),
        ),
    )

    // ---------------------------------------------------------------------------------------------
    // AMOLED: puur zwart met oranje, spaart batterij op OLED-schermen.

    val Amoled = AppTheme(
        id = AMOLED,
        name = "AMOLED",
        description = "Puur zwart met oranje. Spaart batterij op OLED-schermen.",
        colorScheme = darkColorScheme(
            primary = Color(0xFFFF9A3D),
            onPrimary = Color(0xFF3A1800),
            primaryContainer = Color(0xFF5A2A00),
            onPrimaryContainer = Color(0xFFFFDCC2),
            secondary = Color(0xFF9FC6FF),
            onSecondary = Color(0xFF00315E),
            secondaryContainer = Color(0xFF12304F),
            onSecondaryContainer = Color(0xFFD3E4FF),
            tertiary = Color(0xFFFFD36E),
            onTertiary = Color(0xFF3F2E00),
            tertiaryContainer = Color(0xFF4A3800),
            onTertiaryContainer = Color(0xFFFFE08F),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
            errorContainer = Color(0xFF93000A),
            onErrorContainer = Color(0xFFFFDAD6),
            background = Color(0xFF000000),
            onBackground = Color(0xFFEDEDED),
            surface = Color(0xFF000000),
            onSurface = Color(0xFFEDEDED),
            surfaceVariant = Color(0xFF1F1F1F),
            onSurfaceVariant = Color(0xFFBDBDBD),
            surfaceTint = Color(0xFFFF9A3D),
            inverseSurface = Color(0xFFEDEDED),
            inverseOnSurface = Color(0xFF1A1A1A),
            inversePrimary = Color(0xFF8A4A00),
            outline = Color(0xFF8A8A8A),
            outlineVariant = Color(0xFF2E2E2E),
            scrim = Color(0xFF000000),
            surfaceBright = Color(0xFF262626),
            surfaceDim = Color(0xFF000000),
            surfaceContainerLowest = Color(0xFF000000),
            surfaceContainerLow = Color(0xFF080808),
            surfaceContainer = Color(0xFF101010),
            surfaceContainerHigh = Color(0xFF181818),
            surfaceContainerHighest = Color(0xFF222222),
        ),
        palette = TringPalette(
            isDark = true,
            sun = Color(0xFFFFC266),
            amber = Color(0xFFFFA040),
            orange = Color(0xFFFF8A1F),
            coral = Color(0xFFFF5E3A),
            rose = Color(0xFFFF8F7A),
            skyDeep = Color(0xFF000000),
            skyMid = Color(0xFF0C0C0C),
            skyHigh = Color(0xFF242424),
            skyGlow = Color(0xFF1C1C1C),
            dusk = Color(0xFF5A2A10),
            duskWarm = Color(0xFFB4561E),
            star = Color(0xFFE8E8E8),
            moon = Color(0xFFFFE6A8),
            hillBack = Color(0xFF181818),
            hillFront = Color(0xFF0A0A0A),
            clockFace = Color(0xFF121212),
            heroGradient = listOf(Color(0xFF121212), Color(0xFF1E1812), Color(0xFF3D2410)),
            heroAccent = Color(0xFFFFB067),
        ),
    )

    /** Echte thema's (zonder 'systeem'). */
    val all: List<AppTheme> = listOf(Nacht, Zonsopgang, Oceaan, Bos, Lavendel, Amoled)

    val systemOption = ThemeOption(SYSTEEM, "Systeem", "Volgt Android: Nacht in donkere modus, Zonsopgang in lichte modus.")

    /** Alle keuzes voor de themakiezer, in weergavevolgorde. */
    val options: List<ThemeOption> = all.map { ThemeOption(it.id, it.name, it.description) } + systemOption

    fun byId(id: String): AppTheme? = all.firstOrNull { it.id == id }

    /** Naam van een keuze (ook 'Systeem'), voor samenvattingen. */
    fun optionName(id: String): String = options.firstOrNull { it.id == id }?.name ?: Nacht.name

    /** Los een gekozen id op naar een echt thema. Onbekende ids vallen terug op [Nacht]. */
    fun resolve(id: String, systemDark: Boolean): AppTheme = when (id) {
        SYSTEEM -> if (systemDark) Nacht else Zonsopgang
        else -> byId(id) ?: Nacht
    }
}

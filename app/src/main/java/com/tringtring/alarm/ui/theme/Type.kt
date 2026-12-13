package com.tringtring.alarm.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.tringtring.alarm.R
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Lettertypes van de app (SIL Open Font License, zie design/fonts). */
object AppFonts {
    /** Nunito: zacht afgeronde letter voor gewone tekst. */
    val Body = FontFamily(
        Font(R.font.nunito_400, FontWeight.Normal),
        Font(R.font.nunito_500, FontWeight.Medium),
        Font(R.font.nunito_600, FontWeight.SemiBold),
        Font(R.font.nunito_700, FontWeight.Bold),
        Font(R.font.nunito_800, FontWeight.ExtraBold),
    )

    /** Fredoka: ronde, vrolijke letter voor titels en tijden (cijfers even breed gemaakt). */
    val Display = FontFamily(
        Font(R.font.fredoka_300, FontWeight.Light),
        Font(R.font.fredoka_300, FontWeight.ExtraLight),
        Font(R.font.fredoka_300, FontWeight.Thin),
        Font(R.font.fredoka_400, FontWeight.Normal),
        Font(R.font.fredoka_500, FontWeight.Medium),
        Font(R.font.fredoka_600, FontWeight.SemiBold),
        Font(R.font.fredoka_600, FontWeight.Bold),
        Font(R.font.fredoka_600, FontWeight.ExtraBold),
        Font(R.font.fredoka_600, FontWeight.Black),
    )
}

private val Sans = AppFonts.Body
private val Display = AppFonts.Display

/** Tabulaire cijfers zodat tijden niet 'dansen' bij het wisselen van cijfers. */
private const val TNUM = "tnum"

val TringTypography = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Light, fontSize = 76.sp, lineHeight = 80.sp, letterSpacing = (-0.02).em, fontFeatureSettings = TNUM),
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Light, fontSize = 56.sp, lineHeight = 60.sp, letterSpacing = (-0.015).em, fontFeatureSettings = TNUM),
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 44.sp, lineHeight = 48.sp, letterSpacing = (-0.01).em, fontFeatureSettings = TNUM),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.01.em),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.01.em),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.01.em),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.03.em),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.04.em),
)

/** Extra stijlen voor grote tijden. */
object TimeStyles {
    /** Tijd op een wekkerkaart. */
    val card = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 48.sp, lineHeight = 52.sp, letterSpacing = (-0.02).em, fontFeatureSettings = TNUM)
    /** Tijd in de 'volgende wekker'-kop. */
    val hero = TextStyle(fontFamily = Display, fontWeight = FontWeight.Normal, fontSize = 68.sp, lineHeight = 72.sp, letterSpacing = (-0.03).em, fontFeatureSettings = TNUM)
}

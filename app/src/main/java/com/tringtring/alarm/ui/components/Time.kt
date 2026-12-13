package com.tringtring.alarm.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val DutchLocale: Locale = Locale.forLanguageTag("nl-NL")

/** Huidige tijd, ververst elke minuut (op de minuutgrens) en bij terugkeer naar de app. */
@Composable
fun rememberNow(): ZonedDateTime {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val ms = 60_000L - System.currentTimeMillis() % 60_000L
            delay(ms + 50)
            now = ZonedDateTime.now()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = ZonedDateTime.now() }
    return now
}

/** "vandaag", "morgen" of "zaterdag 14 december". */
fun relativeDayText(target: ZonedDateTime, now: ZonedDateTime): String {
    val d: LocalDate = target.toLocalDate()
    val today = now.toLocalDate()
    return when (d) {
        today -> "vandaag"
        today.plusDays(1) -> "morgen"
        else -> d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", DutchLocale))
    }
}

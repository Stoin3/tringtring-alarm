package com.tringtring.alarm.alarm

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// STUB(Agent A — wekker-engine): implementatie volgt. Publieke signatures niet wijzigen.
object AlarmController {
    private val _session = MutableStateFlow<RingingSession?>(null)
    /** De wekker die nu afgaat (null = geen). Het wekkerscherm observeert dit. */
    val session: StateFlow<RingingSession?> = _session

    private val _wakeCheck = MutableStateFlow<WakeCheckSession?>(null)
    /** De openstaande wake-up check (null = geen). */
    val wakeCheck: StateFlow<WakeCheckSession?> = _wakeCheck

    /** Snooze de huidige wekker (als dat nog mag). */
    fun snooze(context: Context) {}

    /** Zet de huidige wekker uit. Plant de wake-up check in als die aanstaat. */
    fun dismiss(context: Context) {}

    /** Het wekkerscherm meldt dat de YouTube-speler daadwerkelijk geluid maakt. */
    fun reportYouTubePlaying() {}

    /** Het wekkerscherm meldt dat YouTube niet werkt: speel het ingebouwde reservegeluid af. */
    fun requestFallbackSound(context: Context) {}

    /** Gebruiker heeft op 'Wakker!' gedrukt. */
    fun wakeCheckConfirmed(context: Context) {}
}

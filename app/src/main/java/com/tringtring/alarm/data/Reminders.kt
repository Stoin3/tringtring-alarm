package com.tringtring.alarm.data

import kotlinx.serialization.Serializable
import java.time.LocalTime
import java.util.UUID

/** Wanneer een reminder binnenkomt. */
enum class ReminderKind(val title: String) {
    /** 5 minuten nadat een wekker is afgegaan. */
    MORNING("Ochtendreminder"),
    /** Zodra de gebruiker 's avonds een wekker aanzet. */
    EVENING("Avondreminder"),
}

/** Een eigen herinnering die als melding binnenkomt. */
@Serializable
data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val enabled: Boolean = true,
)

@Serializable
data class ReminderSettings(
    val morning: List<Reminder> = emptyList(),
    val evening: List<Reminder> = emptyList(),
) {
    fun list(kind: ReminderKind): List<Reminder> = when (kind) {
        ReminderKind.MORNING -> morning
        ReminderKind.EVENING -> evening
    }

    fun active(kind: ReminderKind): List<Reminder> = list(kind).filter { it.enabled && it.text.isNotBlank() }

    /** Voeg [reminder] toe, of vervang de bestaande met hetzelfde id. */
    fun with(kind: ReminderKind, reminder: Reminder): ReminderSettings {
        val old = list(kind)
        return replace(kind, if (old.any { it.id == reminder.id }) old.map { if (it.id == reminder.id) reminder else it } else old + reminder)
    }

    fun without(kind: ReminderKind, id: String): ReminderSettings = replace(kind, list(kind).filter { it.id != id })

    private fun replace(kind: ReminderKind, items: List<Reminder>): ReminderSettings = when (kind) {
        ReminderKind.MORNING -> copy(morning = items)
        ReminderKind.EVENING -> copy(evening = items)
    }

    companion object {
        const val MORNING_DELAY_MINUTES = 5

        /** De avond loopt door tot diep in de nacht, voor wie laat naar bed gaat. */
        val EVENING_START: LocalTime = LocalTime.of(18, 0)
        val EVENING_END: LocalTime = LocalTime.of(4, 0)

        fun isEvening(time: LocalTime): Boolean = time >= EVENING_START || time < EVENING_END
    }
}

package com.tringtring.alarm.ointment

import com.tringtring.alarm.data.OintmentSettings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class Ointment(val label: String) {
    TACROLIMUS("Tacrolimus"),
    DERMOVATE("Dermovate");

    val other: Ointment get() = if (this == TACROLIMUS) DERMOVATE else TACROLIMUS
}

/** Wat er op één dag gesmeerd moet worden. */
data class OintmentDay(
    val date: LocalDate,
    val ointment: Ointment,
    /** true in de tweede fase (maximum aantal keer Dermovate per week). */
    val tapering: Boolean,
    /** Eerste dag van de tweede fase. */
    val phaseStart: Boolean,
    /** Het schema loopt langer dan [OintmentPlan.REVIEW_AFTER_DAYS]. */
    val reviewDue: Boolean,
)

/**
 * Het smeerschema: de zalven wisselen elkaar altijd af, dus nooit twee dagen achter elkaar Dermovate.
 * Na de eerste weken geldt een maximum aantal keer Dermovate per week; de overige dagen Tacrolimus.
 * Puur op basis van de kalender: een gemiste avond wordt niet ingehaald.
 */
object OintmentPlan {
    /** Tot dit tijdstip hoort de nacht nog bij de vorige dag. */
    val DAY_START: LocalTime = LocalTime.of(4, 0)
    /** Vanaf dit tijdstip telt het zetten van een wekker als 'vanavond'. */
    private val EVENING_START: LocalTime = LocalTime.of(18, 0)

    /** De productinformatie van Dermovate adviseert herbeoordeling bij gebruik langer dan 4 weken. */
    const val REVIEW_AFTER_DAYS = 28

    fun today(now: LocalDateTime): LocalDate =
        if (now.toLocalTime() < DAY_START) now.toLocalDate().minusDays(1) else now.toLocalDate()

    fun isEvening(now: LocalDateTime): Boolean =
        now.toLocalTime().let { it >= EVENING_START || it < DAY_START }

    fun startDate(s: OintmentSettings): LocalDate? =
        s.startDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun taperStart(s: OintmentSettings): LocalDate? = startDate(s)?.plusWeeks(s.alternateWeeks.toLong())

    /** Schema voor [date], of null als de reminder uit staat of nog niet begonnen is. */
    fun dayFor(s: OintmentSettings, date: LocalDate): OintmentDay? {
        if (!s.enabled) return null
        val start = startDate(s) ?: return null
        val index = ChronoUnit.DAYS.between(start, date)
        if (index < 0) return null
        val first = if (s.startWithDermovate) Ointment.DERMOVATE else Ointment.TACROLIMUS
        val phaseOneDays = s.alternateWeeks * 7L
        val tapering = index >= phaseOneDays
        // Om de dag is 3 of 4 keer per week, dus dat blijft vanzelf binnen een maximum van 4.
        val ointment = if (!tapering || alternatesForever(s)) {
            alternating(first, index)
        } else {
            // Sluit aan op de laatste dag van fase 1, zodat er niet meteen twee keer Dermovate volgt.
            val lastWasDermovate = phaseOneDays > 0 && alternating(first, phaseOneDays - 1) == Ointment.DERMOVATE
            val day = ((index - phaseOneDays) % 7).toInt() + if (lastWasDermovate) 1 else 0
            val n = s.dermovateDaysPerWeek.coerceIn(1, 3)
            // Verdeelt n dagen zo gelijkmatig mogelijk over een week.
            if ((day * n) % 7 < n) Ointment.DERMOVATE else Ointment.TACROLIMUS
        }
        return OintmentDay(date, ointment, tapering, index == phaseOneDays, index >= REVIEW_AFTER_DAYS)
    }

    /** true als het maximum per week het om de dag wisselen niet beperkt. */
    fun alternatesForever(s: OintmentSettings): Boolean = s.dermovateDaysPerWeek >= 4

    private fun alternating(first: Ointment, index: Long) = if (index % 2 == 0L) first else first.other

    fun isDone(s: OintmentSettings, date: LocalDate): Boolean = s.lastDoneDate == date.toString()

    /** Eerstvolgend moment (strikt na [now]) voor de vaste avondreminder. */
    fun nextReminder(s: OintmentSettings, now: LocalDateTime): LocalDateTime {
        val at = now.toLocalDate().atTime(s.reminderMinutes / 60, s.reminderMinutes % 60)
        return if (at.isAfter(now)) at else at.plusDays(1)
    }

    fun nextDayStart(now: LocalDateTime): LocalDateTime = today(now).plusDays(1).atTime(DAY_START)

    fun phaseText(s: OintmentSettings, day: OintmentDay): String =
        if (day.tapering) "Afwisselen, maximaal ${s.dermovateDaysPerWeek}x per week Dermovate" else "Om de dag wisselen"
}

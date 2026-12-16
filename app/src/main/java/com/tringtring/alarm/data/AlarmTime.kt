package com.tringtring.alarm.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object AlarmTime {
    private val DATE_SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("nl"))

    /** De vaste datum van een eenmalige wekker, of null. */
    fun fixedDate(alarm: Alarm): LocalDate? =
        if (alarm.days.isNotEmpty()) null else alarm.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * Eerstvolgende moment (strikt na [now]) waarop de wekker af moet gaan. Een wekker met een vaste
     * datum gaat op die datum af; ligt dat moment al achter ons, dan geldt weer de eerstvolgende keer.
     */
    fun nextTrigger(alarm: Alarm, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        val time = LocalTime.of(alarm.hour, alarm.minute)
        fixedDate(alarm)?.let { d ->
            val fixed = ZonedDateTime.of(d, time, now.zone)
            if (fixed.isAfter(now)) return fixed
        }
        var date: LocalDate = now.toLocalDate()
        for (i in 0..7) {
            val candidate = ZonedDateTime.of(date, time, now.zone)
            val dayOk = alarm.days.isEmpty() || Weekday.fromIso(date.dayOfWeek.value) in alarm.days
            if (dayOk && candidate.isAfter(now)) return candidate
            date = date.plusDays(1)
        }
        return ZonedDateTime.of(date, time, now.zone)
    }

    /** "over 7 u 12 min" */
    fun untilText(target: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now()): String {
        val d = Duration.between(now, target)
        val totalMin = (d.toMinutes() + 1).coerceAtLeast(0)
        val days = totalMin / (60 * 24)
        val hours = (totalMin / 60) % 24
        val mins = totalMin % 60
        return buildString {
            append("over ")
            if (days > 0) append("$days d ")
            if (hours > 0 || days > 0) append("$hours u ")
            append("$mins min")
        }
    }

    /** "Elke dag", "Werkdagen", "Weekend", "ma, wo, vr" of "Eenmalig". */
    fun daysText(days: Set<Weekday>): String = when {
        days.isEmpty() -> "Eenmalig"
        days.size == 7 -> "Elke dag"
        days == Weekday.WORKDAYS -> "Werkdagen"
        days == Weekday.WEEKEND -> "Weekend"
        else -> Weekday.entries.filter { it in days }.joinToString(", ") { it.short }
    }

    /** Zoals [daysText], maar met de datum erbij voor een eenmalige wekker met vaste datum. */
    fun scheduleText(alarm: Alarm, now: ZonedDateTime = ZonedDateTime.now()): String {
        val d = fixedDate(alarm)
        if (d == null || !ZonedDateTime.of(d, LocalTime.of(alarm.hour, alarm.minute), now.zone).isAfter(now)) {
            return daysText(alarm.days)
        }
        return "Eenmalig, ${DATE_SHORT.format(d)}"
    }

    /** Twee wekkers botsen als ze dezelfde tijd hebben en minstens één gemeenschappelijke dag (of beide eenmalig). */
    fun conflicts(a: Alarm, b: Alarm): Boolean {
        if (a.id == b.id) return false
        if (a.hour != b.hour || a.minute != b.minute) return false
        if (a.days.isEmpty() && b.days.isEmpty()) {
            return nextTrigger(a).toLocalDate() == nextTrigger(b).toLocalDate()
        }
        if (a.days.isEmpty() || b.days.isEmpty()) {
            // Eenmalige wekker botst met herhalende als hij op een van diens dagen valt.
            val oneShot = if (a.days.isEmpty()) a else b
            val repeating = if (a.days.isEmpty()) b else a
            val day = Weekday.fromIso(nextTrigger(oneShot).dayOfWeek.value)
            return day in repeating.days
        }
        return a.days.intersect(b.days).isNotEmpty()
    }
}

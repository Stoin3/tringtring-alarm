package com.tringtring.alarm.sleep

/*
 * Pure Kotlin slaapberekening (geen Android-afhankelijkheden), zodat de logica los te testen is.
 *
 * Begrippen:
 *  - Schermsessie: van scherm-aan tot scherm-uit.
 *  - Echte sessie: een sessie waarin de telefoon ontgrendeld is en die na het ontgrendelen minstens
 *    `minRealMs` duurde. Al het andere (even op de klok kijken, de wekker die afgaat en uitgezet wordt
 *    vanaf het vergrendelscherm) is een 'blip' en telt niet als echt gebruik.
 *  - Nacht: venster van 18:00 de vorige dag tot 14:00 op de gegeven dag.
 *  - In slaap: einde van de laatste echte sessie voor de langste pauze (>= 3 uur) zonder echt gebruik
 *    (die pauze moet uiterlijk om 06:00 beginnen).
 *  - Wakker: het vroegste van een 'Wakker!'-bevestiging na het inslapen of het begin van de eerste echte
 *    sessie na de pauze.
 */

enum class ScreenEventType { SCREEN_ON, SCREEN_OFF, UNLOCKED, LOCKED }

data class ScreenEvent(val time: Long, val type: ScreenEventType)

data class ScreenSession(
    val start: Long,
    val end: Long,
    /** Eerste ontgrendelmoment in deze sessie, of null als de telefoon vergrendeld bleef. */
    val unlockedAt: Long?,
    /** Scherm stond nog aan op het moment van berekenen. */
    val ongoing: Boolean = false,
) {
    fun isReal(minRealMs: Long): Boolean = unlockedAt != null && end - unlockedAt >= minRealMs
}

enum class WakeSource { WAKE_CONFIRM, REAL_USAGE, ALARM_DISMISS, MANUAL }

data class NightResult(
    val sleepStart: Long?,
    val wake: Long?,
    val wakeSource: WakeSource?,
    val confirmedAwake: Boolean,
    /** De nacht loopt nog: wel ingeslapen, nog niet wakker. [wake] is dan null. */
    val inProgress: Boolean,
)

object SleepCalculator {
    const val HOUR_MS = 3_600_000L
    const val MIN_GAP_MS = 3 * HOUR_MS
    /** Venster eindigt om 14:00; inslapen moet uiterlijk om 06:00 zijn. */
    const val LATEST_SLEEP_START_BEFORE_END_MS = 8 * HOUR_MS

    /**
     * Zet een (gesorteerde of ongesorteerde) lijst schermgebeurtenissen om in sessies binnen [from, to].
     * [now] begrenst een sessie die nog loopt. Als er nergens ontgrendel-events voorkomen (telefoon zonder
     * vergrendelscherm), wordt elke sessie als ontgrendeld beschouwd.
     */
    fun buildSessions(events: List<ScreenEvent>, from: Long, to: Long, now: Long): List<ScreenSession> {
        val sorted = events.sortedBy { it.time }
        val hasKeyguardInfo = sorted.any { it.type == ScreenEventType.UNLOCKED || it.type == ScreenEventType.LOCKED }
        val limit = minOf(to, now)
        val sessions = mutableListOf<ScreenSession>()
        var on = false
        var start = 0L
        var unlockedAt: Long? = null

        fun close(end: Long, ongoing: Boolean) {
            val s = maxOf(start, from)
            val e = minOf(end, limit)
            if (e < s) return // valt volledig buiten het venster
            val u = if (!hasKeyguardInfo) s else unlockedAt?.let { maxOf(it, s) }?.takeIf { it <= e }
            sessions += ScreenSession(s, e, u, ongoing)
        }

        for (ev in sorted) {
            when (ev.type) {
                ScreenEventType.SCREEN_ON -> if (!on) {
                    on = true; start = ev.time; unlockedAt = null
                }
                ScreenEventType.UNLOCKED -> {
                    if (!on) { on = true; start = ev.time; unlockedAt = null }
                    if (unlockedAt == null) unlockedAt = ev.time
                }
                ScreenEventType.LOCKED -> Unit
                ScreenEventType.SCREEN_OFF -> if (on) {
                    close(ev.time, ongoing = false)
                    on = false; unlockedAt = null
                }
            }
        }
        if (on) close(limit, ongoing = now <= to)
        return sessions
    }

    /**
     * Bereken één nacht.
     *
     * @param sessions schermsessies (mogen buiten het venster vallen, worden gefilterd)
     * @param windowStart 18:00 de vorige dag
     * @param windowEnd 14:00 op de dag zelf
     * @param now huidig tijdstip
     * @return null als er geen slaap te herkennen is
     */
    fun computeNight(
        sessions: List<ScreenSession>,
        windowStart: Long,
        windowEnd: Long,
        now: Long,
        minRealMs: Long,
        alarmDismisses: List<Long>,
        wakeConfirms: List<Long>,
        minGapMs: Long = MIN_GAP_MS,
    ): NightResult? {
        if (now <= windowStart) return null
        val limit = minOf(now, windowEnd)
        val real = sessions
            .filter { it.isReal(minRealMs) && it.end >= windowStart && it.start <= limit }
            .sortedBy { it.start }

        // Pauzes tussen opeenvolgende echte sessies, plus de pauze na de laatste echte sessie tot nu/einde venster.
        data class Gap(val start: Long, val end: Long, val endSession: ScreenSession?)
        val gaps = mutableListOf<Gap>()
        for (i in 0 until real.size - 1) {
            gaps += Gap(real[i].end, real[i + 1].start, real[i + 1])
        }
        if (real.isNotEmpty() && !real.last().ongoing) gaps += Gap(real.last().end, limit, null)

        // Inslapen na 06:00 is niet aannemelijk; zo telt een rustige ochtend zonder telefoon niet als 'nacht'.
        val latestSleepStart = windowEnd - LATEST_SLEEP_START_BEFORE_END_MS
        val best = gaps
            .filter { it.end - it.start >= minGapMs && it.start <= latestSleepStart }
            .maxByOrNull { it.end - it.start } ?: return null
        val sleepStart = best.start

        val confirm = wakeConfirms.filter { it > sleepStart && it <= windowEnd && it <= now }.minOrNull()
        val sessionWake = best.endSession?.start

        val (wake, source) = when {
            confirm != null && (sessionWake == null || confirm <= sessionWake) -> confirm to WakeSource.WAKE_CONFIRM
            sessionWake != null -> sessionWake to WakeSource.REAL_USAGE
            else -> null to null
        }

        if (wake == null) {
            // Nog geen echt gebruik na de pauze.
            if (now < windowEnd) {
                return NightResult(sleepStart, null, null, confirmedAwake = false, inProgress = true)
            }
            // Venster voorbij zonder echt gebruik: val terug op het uitzetten van de wekker.
            val dismiss = alarmDismisses.filter { it > sleepStart && it <= windowEnd }.minOrNull()
                ?: return null
            return NightResult(sleepStart, dismiss, WakeSource.ALARM_DISMISS, confirmedAwake = false, inProgress = false)
        }

        val confirmed = when (source) {
            WakeSource.WAKE_CONFIRM -> true
            WakeSource.REAL_USAGE -> {
                val s = best.endSession!!
                alarmDismisses.any { it > sleepStart && it <= s.end }
            }
            else -> false
        }
        return NightResult(sleepStart, wake, source, confirmed, inProgress = false)
    }

    /** Terugval zonder gebruikstoegang: alleen wektijd uit 'Wakker!' of het uitzetten van de wekker. */
    fun computeFallback(
        windowStart: Long,
        windowEnd: Long,
        alarmDismisses: List<Long>,
        wakeConfirms: List<Long>,
    ): NightResult? {
        val confirm = wakeConfirms.filter { it in windowStart..windowEnd }.minOrNull()
        val dismiss = alarmDismisses.filter { it in windowStart..windowEnd }.minOrNull()
        return when {
            confirm != null -> NightResult(null, confirm, WakeSource.WAKE_CONFIRM, confirmedAwake = true, inProgress = false)
            dismiss != null -> NightResult(null, dismiss, WakeSource.ALARM_DISMISS, confirmedAwake = false, inProgress = false)
            else -> null
        }
    }
}

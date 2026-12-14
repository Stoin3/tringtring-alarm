package com.tringtring.alarm.ha

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Eén light.turn_on-call in een fade, [atMillis] na het begin van de fade.
 * [transitionSeconds] == null betekent: geen `transition` meesturen.
 */
data class FadeStep(val atMillis: Long, val brightnessPct: Int, val transitionSeconds: Double?)

/**
 * Pure berekening van de fade-stappen (geen Android-afhankelijkheden).
 *
 * Achtergrond: veel integraties (ZHA/deCONZ/IKEA, Tuya, sommige WiZ/ESPHome) gaan de mist in als een lamp
 * die UIT staat een `transition` krijgt (lamp flitst aan en gaat weer uit), en sommige lampen zien 1% als
 * uit. Daarom:
 *  - de eerste call zet de lampen aan op het startniveau ZONDER transitie;
 *  - korte fades (< [SHORT_FADE_SECONDS]) gebruiken nooit transities, maar stappen van ongeveer 1 s;
 *  - lange fades gebruiken stappen van ongeveer [NOMINAL_INTERVAL_SECONDS] met een transitie gelijk aan de
 *    stapduur, zolang de lamp zich goed gedraagt. Lampen die toch uitgaan schakelen over op
 *    [segment] zonder transitie (zie LightFadeEngine).
 */
object FadePlan {
    /** Gewenste tijd tussen twee calls met transitie. */
    const val NOMINAL_INTERVAL_SECONDS = 10.0

    /** Fades korter dan dit gebruiken geen transities. */
    const val SHORT_FADE_SECONDS = 15

    /** Standaard startniveau. */
    const val DEFAULT_START_PCT = 1

    /** Hogere startniveaus om te proberen als een lamp na het aanzetten toch uit blijkt te staan. */
    val FALLBACK_START_LEVELS = listOf(3, 5, 10)

    /** Stappen zonder transitie liggen minstens zo ver uit elkaar. */
    const val MIN_STEP_MS = 1_000L

    /** Bij een fade met transities: eerst zo lang op het startniveau voordat de eerste transitie begint. */
    const val START_HOLD_MS = 1_000L

    fun usesTransitions(fadeSeconds: Int): Boolean = fadeSeconds >= SHORT_FADE_SECONDS

    /**
     * Volledig plan van [startPct] naar [targetPct] in [fadeSeconds]. De eerste stap (t = 0) zet de lamp
     * aan op [startPct] zonder transitie; de laatste stap is precies [targetPct] op [fadeSeconds].
     */
    fun plan(
        targetPct: Int,
        fadeSeconds: Int,
        startPct: Int = DEFAULT_START_PCT,
        transitions: Boolean = usesTransitions(fadeSeconds),
    ): List<FadeStep> {
        val target = targetPct.coerceIn(1, 100)
        val start = startPct.coerceIn(1, target)
        val totalMs = max(fadeSeconds, 0) * 1000L
        if (start >= target || totalMs <= 0) return listOf(FadeStep(0, target, null))
        return listOf(FadeStep(0, start, null)) + segment(0, start, target, totalMs, transitions)
    }

    /**
     * Stappen NA het punt ([fromMs], [fromPct]) (dat niveau is dan al verstuurd) tot en met [toPct] op
     * [endMs]. Geeft altijd minstens één stap terug: de laatste stap is precies [toPct].
     *
     * Zonder transitie: stappen van minstens 1% en minstens [MIN_STEP_MS] uit elkaar.
     * Met transitie: eerst [START_HOLD_MS] wachten, daarna stappen van ongeveer [NOMINAL_INTERVAL_SECONDS].
     */
    fun segment(fromMs: Long, fromPct: Int, toPct: Int, endMs: Long, transitions: Boolean): List<FadeStep> {
        val to = toPct.coerceIn(1, 100)
        val from = fromPct.coerceIn(1, 100)
        val delta = to - from
        if (delta <= 0) return listOf(FadeStep(max(endMs, fromMs), to, null))

        if (!transitions) {
            val span = endMs - fromMs
            if (span < MIN_STEP_MS) return listOf(FadeStep(max(endMs, fromMs), to, null))
            val n = min(delta.toLong(), span / MIN_STEP_MS).coerceAtLeast(1).toInt()
            val interval = span.toDouble() / n
            return (1..n).map { i ->
                val pct = if (i == n) to else from + (delta * i.toDouble() / n).roundToInt()
                val at = if (i == n) endMs else fromMs + (i * interval).roundToLong()
                FadeStep(at, pct.coerceIn(from, to), null)
            }
        }

        val startMs = fromMs + START_HOLD_MS
        val remainingMs = endMs - startMs
        if (remainingMs <= 2_000) {
            val tr = remainingMs / 1000.0
            return listOf(FadeStep(min(startMs, max(endMs, fromMs)), to, if (tr > 0.0) tr else null))
        }
        val remaining = remainingMs / 1000.0
        val byTime = max(1, (remaining / NOMINAL_INTERVAL_SECONDS).roundToInt())
        val steps = min(byTime, delta)
        val interval = remaining / steps
        return (1..steps).map { i ->
            val pct = if (i == steps) to else from + (delta * i.toDouble() / steps).roundToInt()
            val at = startMs + ((i - 1) * interval * 1000).roundToLong()
            FadeStep(at, pct.coerceIn(from, to), interval)
        }
    }

    /** Lineair verwacht niveau op [atMs] bij een fade van [startPct] (t = 0) naar [targetPct] (t = [totalMs]). */
    fun levelAt(atMs: Long, startPct: Int, targetPct: Int, totalMs: Long): Int {
        if (totalMs <= 0 || atMs >= totalMs) return targetPct
        if (atMs <= 0) return startPct
        val f = atMs.toDouble() / totalMs
        return (startPct + (targetPct - startPct) * f).roundToInt().coerceIn(min(startPct, targetPct), max(startPct, targetPct))
    }
}

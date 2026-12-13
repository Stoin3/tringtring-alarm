package com.tringtring.alarm.ha

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Eén light.turn_on-call in een fade, [atMillis] na het begin van de fade. */
data class FadeStep(val atMillis: Long, val brightnessPct: Int, val transitionSeconds: Double)

/** Pure berekening van de fade-stappen (geen Android-afhankelijkheden). */
object FadePlan {
    /** Gewenste tijd tussen twee calls. */
    const val NOMINAL_INTERVAL_SECONDS = 10.0

    /**
     * Fade van 1% naar [targetPct] in [fadeSeconds]. De eerste call zet de lampen op 1% (transitie 1 s);
     * daarna volgen stappen van ongeveer 10 s (minstens 1% per stap, dus minder stappen bij een korte of lage
     * fade), elk met een transitie gelijk aan de stapduur zodat het vloeiend oogt. De laatste stap is precies
     * [targetPct] en wordt bereikt op [fadeSeconds].
     */
    fun plan(targetPct: Int, fadeSeconds: Int): List<FadeStep> {
        val target = targetPct.coerceIn(1, 100)
        val total = max(fadeSeconds, 0).toDouble()
        val first = FadeStep(0, 1, 1.0)
        if (target == 1) return listOf(first)
        if (total <= 2.0) return listOf(first, FadeStep(1_000, target, max(total - 1.0, 0.0)))

        val remaining = total - 1.0 // eerste seconde: aan op 1%
        val byTime = max(1, (remaining / NOMINAL_INTERVAL_SECONDS).roundToInt())
        val steps = min(byTime, target - 1)
        val interval = remaining / steps
        val result = mutableListOf(first)
        for (i in 1..steps) {
            val pct = if (i == steps) target else 1 + ((target - 1) * i.toDouble() / steps).roundToInt()
            val at = ((1.0 + (i - 1) * interval) * 1000).toLong()
            result += FadeStep(at, pct.coerceIn(1, target), interval)
        }
        return result
    }
}

package com.tringtring.alarm.ha

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

/**
 * De fade-motor die zowel door de wekker als door de Test-knop gebruikt wordt.
 *
 * Werkwijze:
 *  1. Alle lampen gaan aan op het startniveau (1%) ZONDER transitie.
 *  2. Na de eerste twee calls en na de laatste call wordt per lamp de toestand teruggelezen
 *     (GET /api/states/<id>). Staat een lamp uit (of is de felheid onbekend) terwijl hij aan zou moeten
 *     staan, dan wordt die lamp opnieuw aangezet zonder transitie, zo nodig op een hoger niveau
 *     (3%, 5%, 10%). Die lamp gaat daarna verder zonder transities, met kleine stappen.
 *  3. Er wordt nooit een felheid onder het bewezen werkende minimum van een lamp gestuurd, nooit 0%,
 *     en de laatste call is precies het doel (of het minimum van de lamp als dat hoger is).
 *
 * Elke call, elke uitgelezen toestand en elke terugvaloptie komt in [log].
 */
internal class LightFadeEngine(
    private val client: HomeAssistantClient,
    private val log: (String) -> Unit,
    private val onProgress: (currentPct: Int, targetPct: Int) -> Unit = { _, _ -> },
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private class Lamp(val id: String) {
        var plan: List<FadeStep> = emptyList()
        var next = 0
        /** Bewezen werkend minimum (of het startniveau zolang er niets bewezen is). */
        var minPct = FadePlan.DEFAULT_START_PCT
        var minVerified = false
        var noTransition = false
        var gaveUp = false
        var sent = 0
        var lastPct = 0
        var lastTransition: Double? = null
        var verifyAt: Long? = null
        var verifyFinal = false
        var finalChecked = false
        var lastState: String = "?"
        val done: Boolean get() = next >= plan.size
    }

    private var t0 = 0L
    private fun now(): Long = clock() - t0

    suspend fun run(entityIds: List<String>, targetPct: Int, fadeSeconds: Int) {
        val target = targetPct.coerceIn(1, 100)
        val fadeSec = fadeSeconds.coerceAtLeast(0)
        val fadeMs = fadeSec * 1000L
        val start = min(FadePlan.DEFAULT_START_PCT, target)
        val transitions = FadePlan.usesTransitions(fadeSec)
        val base = FadePlan.plan(target, fadeSec, start, transitions)
        val lamps = entityIds.distinct().map { id ->
            Lamp(id).apply { plan = base; noTransition = !transitions; minPct = start }
        }
        if (lamps.isEmpty()) return
        log(
            "Fade: ${lamps.size} lamp(en), $start% -> $target% in $fadeSec s, ${base.size} stappen, " +
                if (transitions) "met transities (eerste call zonder)" else "zonder transities (korte fade)"
        )
        log("Plan: " + base.joinToString(" ") { "${it.atMillis / 100 / 10.0}s=${it.brightnessPct}%" + (it.transitionSeconds?.let { t -> "/t${fmt(t)}" } ?: "") }.take(400))

        t0 = clock()
        var skipped = 0
        while (true) {
            // 1. Terugleescontroles die aan de beurt zijn.
            for (lamp in lamps) {
                val at = lamp.verifyAt ?: continue
                if (at <= now()) verify(lamp, start, target, fadeMs)
            }

            // 2. Stappen die aan de beurt zijn.
            val t = now()
            val due = lamps.filter { !it.done && it.plan[it.next].atMillis <= t }
            if (due.isNotEmpty()) {
                for (lamp in due) {
                    // Achter op schema? Sla tussenstappen over, nooit de laatste.
                    while (lamp.next < lamp.plan.lastIndex && lamp.plan[lamp.next + 1].atMillis <= t) {
                        lamp.next++; skipped++
                    }
                }
                val groups = due.groupBy { lamp ->
                    val step = lamp.plan[lamp.next]
                    max(step.brightnessPct, lamp.minPct) to (if (lamp.noTransition) null else step.transitionSeconds)
                }
                for ((key, group) in groups) {
                    val (pct, transition) = key
                    send(group.map { it.id }, pct, transition)
                    val sentAt = now()
                    for (lamp in group) {
                        lamp.next++
                        lamp.sent++
                        lamp.lastPct = pct
                        lamp.lastTransition = transition
                        val isFinal = lamp.done
                        if (isFinal || (lamp.sent <= 2 && !lamp.gaveUp)) {
                            val wait = if (isFinal) {
                                VERIFY_DELAY_MS + ((transition ?: 0.0) * 1000).toLong()
                            } else {
                                VERIFY_DELAY_MS + min(((transition ?: 0.0) * 1000).toLong(), 3_000L)
                            }
                            lamp.verifyAt = sentAt + wait
                            lamp.verifyFinal = isFinal
                        }
                    }
                }
                onProgress(lamps.maxOf { it.lastPct }, target)
                continue
            }

            if (lamps.all { it.done && it.verifyAt == null }) break

            // 3. Wachten tot de volgende gebeurtenis.
            val nextEvent = lamps.mapNotNull { lamp ->
                listOfNotNull(lamp.verifyAt, if (lamp.done) null else lamp.plan[lamp.next].atMillis).minOrNull()
            }.minOrNull() ?: break
            val wait = nextEvent - now()
            if (wait > 0) delay(min(wait, 60_000L))
        }

        if (skipped > 0) log("$skipped tussenstap(pen) overgeslagen (achter op schema)")
        log("Klaar. " + lamps.joinToString("; ") { l ->
            "${l.id}: ${l.lastPct}%, " + (if (l.noTransition) "zonder transitie" else "met transitie") +
                ", min ${l.minPct}%" + (if (l.minVerified) " (bevestigd)" else "") +
                (if (l.gaveUp) ", reageerde niet" else "") + ", laatst gelezen: ${l.lastState}"
        })
    }

    // ---------------------------------------------------------------------------------------------

    private suspend fun send(ids: List<String>, pct: Int, transition: Double?): Boolean {
        val what = "turn_on ${ids.joinToString(",")} brightness_pct=$pct " +
            (transition?.let { "transition=${fmt(it)}" } ?: "(geen transitie)")
        repeat(2) { attempt ->
            try {
                val changed = client.turnOn(ids, pct, transition)
                val summary = changed.filter { it.entityId in ids }.joinToString(", ") { "${it.entityId}=${it.describe()}" }
                log("$what -> OK" + (if (summary.isNotEmpty()) " [$summary]" else ""))
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("$what -> FOUT (poging ${attempt + 1}): ${e.message ?: e.javaClass.simpleName}")
                if (attempt == 0) delay(1_500)
            }
        }
        return false
    }

    /** null = kon niet lezen. */
    private suspend fun read(lamp: Lamp, label: String): HaLightState? = try {
        client.lightState(lamp.id).also {
            lamp.lastState = it.describe()
            log("Controle $label ${lamp.id}: ${it.describe()}")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Controle $label ${lamp.id}: lezen mislukt: ${e.message ?: e.javaClass.simpleName}")
        null
    }

    /** Staat de lamp aan zoals bedoeld? null = onbekend (niet bereikbaar of niet te lezen). */
    private fun isLit(state: HaLightState?): Boolean? = when {
        state == null || !state.isAvailable -> null
        !state.isOn -> false
        state.brightness == null && state.isDimmable -> false
        else -> true
    }

    private suspend fun verify(lamp: Lamp, start: Int, target: Int, fadeMs: Long) {
        val final = lamp.verifyFinal
        lamp.verifyAt = null
        lamp.verifyFinal = false
        val state = read(lamp, if (final) "eind" else "na call ${lamp.sent}")
        when (isLit(state)) {
            null -> {
                if (state != null) log("${lamp.id} is ${state.state}: kan niets doen")
                return
            }
            true -> {
                // Aan op precies het minimum zonder transitie: dat minimum is nu bewezen.
                if (lamp.lastTransition == null && lamp.lastPct == lamp.minPct) lamp.minVerified = true
                return
            }
            false -> Unit
        }

        if (final) {
            if (lamp.finalChecked) return
            lamp.finalChecked = true
            val pct = max(lamp.lastPct, lamp.minPct)
            log("${lamp.id} staat uit aan het eind: nog één keer $pct% zonder transitie")
            send(listOf(lamp.id), pct, null)
            lamp.lastPct = pct
            lamp.lastTransition = null
            delay(VERIFY_DELAY_MS)
            if (isLit(read(lamp, "eind (herhaald)")) == false) log("${lamp.id} blijft uit, opgegeven")
            return
        }
        if (lamp.gaveUp) return
        recover(lamp, start, target, fadeMs)
    }

    /**
     * De lamp staat uit terwijl hij aan zou moeten zijn: opnieuw aan zonder transitie, zo nodig hoger
     * (3%, 5%, 10%). Daarna verder zonder transities vanaf het niveau dat werkte.
     */
    private suspend fun recover(lamp: Lamp, start: Int, target: Int, fadeMs: Long) {
        val desired = max(FadePlan.levelAt(now(), start, target, fadeMs), lamp.minPct)
        // Is het laatste niveau al zonder transitie mislukt, dan heeft opnieuw proberen op dat niveau geen zin.
        val floor = if (lamp.lastTransition == null) lamp.lastPct + 1 else 1
        val lowest = max(desired, floor).coerceAtMost(100)
        val ladder = (listOf(lowest) + FadePlan.FALLBACK_START_LEVELS.filter { it > lowest }).distinct()
        log(
            "${lamp.id} staat uit na ${lamp.lastPct}%" + (lamp.lastTransition?.let { " met transitie ${fmt(it)}" } ?: " zonder transitie") +
                ": herstel zonder transitie, probeer ${ladder.joinToString(", ") { "$it%" }}"
        )
        lamp.noTransition = true
        var working: Int? = null
        for (pct in ladder) {
            send(listOf(lamp.id), pct, null)
            lamp.lastPct = pct
            lamp.lastTransition = null
            delay(VERIFY_DELAY_MS)
            val lit = isLit(read(lamp, "herstel $pct%"))
            if (lit != false) { // aan, of onbekend: dan niet verder ophogen
                working = pct
                break
            }
        }
        val level = working ?: ladder.last()
        lamp.minPct = max(lamp.minPct, level)
        if (working != null) {
            lamp.minVerified = true
            log("${lamp.id} werkt op $level%: vanaf nu zonder transitie, nooit lager dan $level%")
        } else {
            lamp.gaveUp = true
            log("${lamp.id} blijft uit, ook op $level%: ga toch door zonder transitie (eindcontrole volgt)")
        }
        val end = max(target, lamp.minPct)
        if (end != target) log("${lamp.id}: doel $target% ligt onder het minimum van deze lamp, eindigt op $end%")
        lamp.plan = FadePlan.segment(now(), level, end, fadeMs, transitions = false)
        lamp.next = 0
    }

    private fun fmt(d: Double): String = if (d == d.toLong().toDouble()) d.toLong().toString() else "%.1f".format(java.util.Locale.ROOT, d)

    companion object {
        /** Wachttijd tussen een call en het teruglezen van de toestand. */
        const val VERIFY_DELAY_MS = 1_500L
    }
}

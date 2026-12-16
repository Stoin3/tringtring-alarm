package com.tringtring.alarm.discord

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.AlarmTime
import com.tringtring.alarm.data.JsonStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Laatste resultaat en planning, voor de instellingenpagina. */
@Serializable
data class DiscordSyncStatus(
    /** Moment van de laatste poging (epoch millis), 0 = nog nooit. */
    val lastRunAt: Long = 0,
    val lastOk: Boolean = false,
    val lastTitle: String = "",
    val lastText: String = "",
    /** Dag (yyyy-MM-dd) waarvoor de avondcontrole klaar is: gelukt, of na de laatste poging opgegeven. */
    val doneForDay: String? = null,
    /** Volgende geplande poging (epoch millis), 0 = niets gepland. */
    val nextAttemptAt: Long = 0,
)

/** Uitkomst van één keer ophalen en verwerken. */
sealed interface SyncOutcome {
    val ok: Boolean
    val title: String
    val text: String

    data class AlarmSet(
        val alarm: Alarm,
        val at: ZonedDateTime,
        val lesson: String?,
        val departure: String?,
        /** Er stond al een (eigen) wekker op precies dit moment; er is niets bijgemaakt. */
        val alreadyExisted: Boolean,
    ) : SyncOutcome {
        override val ok get() = true
        override val title get() =
            if (alreadyExisted) "Wekker staat op ${alarm.timeText} (stond al ingesteld)"
            else "Wekker automatisch ingesteld op ${alarm.timeText}"
        override val text get() = buildString {
            append(DiscordAlarmSync.dayText(at.toLocalDate()).replaceFirstChar { it.uppercase() })
            lesson?.let { append(" · ").append(DiscordAlarmSync.shortLesson(it)) }
            departure?.let { append("\nVertrek ").append(it) }
        }
    }

    data class Holiday(val date: LocalDate, val lesson: String?, val removed: Int) : SyncOutcome {
        override val ok get() = true
        override val title get() = "Geen wekker gezet: vakantie"
        override val text get() =
            "${DiscordAlarmSync.dayText(date).replaceFirstChar { it.uppercase() }} staat vakantie als les, dus er is géén wekker ingesteld." +
                if (removed > 0) " De eerder automatisch gezette wekker is verwijderd." else ""
    }

    data class Failed(val reason: String, val retryable: Boolean) : SyncOutcome {
        override val ok get() = false
        override val title get() = "Wekker NIET ingesteld"
        override val text get() = reason
    }
}

/**
 * Haalt elke avond het 'Treinreis Morgen'-bericht uit Discord op en zet de wekker op de tijd van
 * de gekozen persoon. Het bericht komt om 20:00; daarna wordt het tot 22:00 een paar keer
 * geprobeerd. Lukt het niet, dan volgt een duidelijke melding dat de wekker NIET is ingesteld.
 */
object DiscordAlarmSync {
    private const val TAG = "DiscordAlarmSync"
    private const val RC_ATTEMPT = 7_100_001

    /** Het bericht komt om 20:00; pogingen op zoveel minuten daarna (laatste om 22:00). */
    private val POST_TIME: LocalTime = LocalTime.of(20, 0)
    private val ATTEMPT_MINUTES = listOf(2L, 10L, 20L, 35L, 60L, 90L, 120L)

    private val NL = Locale.forLanguageTag("nl")
    private val DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", NL)
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    private val mutex = Mutex()

    @Volatile private var store: JsonStore<DiscordSyncStatus>? = null
    private val _status = MutableStateFlow(DiscordSyncStatus())
    val status: StateFlow<DiscordSyncStatus> = _status.asStateFlow()

    fun init(context: Context) {
        val s = JsonStore(context.applicationContext, "discord_sync.json", DiscordSyncStatus.serializer()) { DiscordSyncStatus() }
        store = s
        _status.value = s.read()
        DiscordNotifications.createChannels(context)
        scheduleNext(context)
    }

    @Synchronized
    private fun updateStatus(transform: (DiscordSyncStatus) -> DiscordSyncStatus) {
        val next = transform(_status.value)
        _status.value = next
        store?.write(next)
    }

    // --- Planning ---------------------------------------------------------------------------------

    private fun attemptTimes(day: LocalDate, now: ZonedDateTime): List<ZonedDateTime> =
        ATTEMPT_MINUTES.map { ZonedDateTime.of(day, POST_TIME, now.zone).plusMinutes(it) }

    /** Eerste geplande poging van de avond, bijv. "20:02". */
    val firstAttemptText: String get() = TIME.format(POST_TIME.plusMinutes(ATTEMPT_MINUTES.first()))
    val lastAttemptText: String get() = TIME.format(POST_TIME.plusMinutes(ATTEMPT_MINUTES.last()))

    /** Plan de eerstvolgende poging in (of annuleer alles als de koppeling uit staat). */
    fun scheduleNext(context: Context) {
        val ctx = context.applicationContext
        val cfg = ctx.appContainer.settings.current.discord
        val pi = attemptIntent(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!cfg.enabled) {
            am.cancel(pi)
            updateStatus { it.copy(nextAttemptAt = 0) }
            return
        }
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val doneToday = _status.value.doneForDay == today.toString()
        val next = (if (doneToday) null else attemptTimes(today, now).firstOrNull { it.isAfter(now) })
            ?: attemptTimes(today.plusDays(1), now).first()
        val at = next.toInstant().toEpochMilli()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm geweigerd", e)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        }
        updateStatus { it.copy(nextAttemptAt = at) }
        Log.i(TAG, "Volgende Discord-controle om $next")
    }

    private fun attemptIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, RC_ATTEMPT,
        Intent(ctx, DiscordSyncReceiver::class.java).setAction(DiscordSyncReceiver.ACTION_RUN),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Een geplande avondpoging: ophalen, melden en de volgende poging inplannen. */
    suspend fun runScheduledAttempt(context: Context) {
        val ctx = context.applicationContext
        if (!ctx.appContainer.settings.current.discord.enabled) {
            scheduleNext(ctx)
            return
        }
        val outcome = withTimeoutOrNull(75_000) { sync(ctx, automatic = true) }
            ?: SyncOutcome.Failed("Ophalen duurde te lang (geen of slecht internet?)", retryable = true)
        val now = ZonedDateTime.now()
        val today = now.toLocalDate()
        val later = attemptTimes(today, now).firstOrNull { it.isAfter(now.plusSeconds(30)) }
        when {
            outcome.ok -> {
                updateStatus { it.copy(doneForDay = today.toString()) }
                DiscordNotifications.showResult(ctx, outcome)
            }
            outcome is SyncOutcome.Failed && outcome.retryable && later != null -> {
                DiscordNotifications.showRetrying(ctx, outcome.reason, TIME.format(later))
            }
            else -> {
                updateStatus { it.copy(doneForDay = today.toString()) }
                DiscordNotifications.showResult(ctx, outcome)
            }
        }
        scheduleNext(ctx)
    }

    // --- Ophalen en verwerken ---------------------------------------------------------------------

    /**
     * Haal het bericht op en zet de wekker. [automatic] = geplande avondpoging: dan telt alleen een
     * bericht van vandaag. Handmatig ('Nu ophalen') vóór 20:00 mag het laatste bericht van de afgelopen 30 uur.
     */
    suspend fun sync(context: Context, automatic: Boolean): SyncOutcome = mutex.withLock {
        val ctx = context.applicationContext
        val outcome = try {
            doSync(ctx, automatic)
        } catch (e: DiscordException) {
            SyncOutcome.Failed(e.message ?: "Ophalen mislukt", e.retryable)
        } catch (e: Exception) {
            Log.e(TAG, "Sync mislukt", e)
            SyncOutcome.Failed("Onverwachte fout: ${e.message ?: e.javaClass.simpleName}", retryable = true)
        }
        Log.i(TAG, "Resultaat: ${outcome.title} - ${outcome.text}")
        updateStatus {
            it.copy(lastRunAt = System.currentTimeMillis(), lastOk = outcome.ok, lastTitle = outcome.title, lastText = outcome.text)
        }
        if (!automatic && outcome.ok) {
            // Handmatig gelukt met het bericht van vanavond: de avondcontrole hoeft niet meer.
            val now = ZonedDateTime.now()
            if (!now.toLocalTime().isBefore(POST_TIME)) {
                updateStatus { it.copy(doneForDay = now.toLocalDate().toString()) }
                DiscordNotifications.cancel(ctx)
                scheduleNext(ctx)
            }
        }
        outcome
    }

    private suspend fun fetchWithRetry(client: DiscordClient, channelId: String): List<DiscordMessage> {
        var last: DiscordException? = null
        repeat(3) { i ->
            try {
                return client.latestMessages(channelId)
            } catch (e: DiscordException) {
                if (!e.retryable) throw e
                last = e
                if (i < 2) delay(6_000L * (i + 1))
            }
        }
        throw last ?: DiscordException("Ophalen mislukt", retryable = true)
    }

    private suspend fun doSync(ctx: Context, automatic: Boolean): SyncOutcome {
        val cfg = ctx.appContainer.settings.current.discord
        if (!cfg.isConfigured) {
            return SyncOutcome.Failed("De Discord-koppeling is niet compleet: vul bot-token, kanaal-id en naam in.", retryable = false)
        }
        val messages = fetchWithRetry(DiscordClient(cfg.botToken), cfg.channelId)
        val now = ZonedDateTime.now()
        val zone = now.zone
        val today = now.toLocalDate()

        val recent = messages.filter { it.timestamp.toInstant().isAfter(now.minusHours(30).toInstant()) }
        val candidates = recent.filter(TrainMessageParser::isTrainMessage).sortedByDescending { it.timestamp }
        if (candidates.isEmpty()) {
            if (recent.any { it.isBot && it.looksRedacted }) {
                return SyncOutcome.Failed(
                    "De berichten zijn leeg voor deze bot. Zet 'Message Content Intent' aan in het Discord Developer Portal (Bot > Privileged Gateway Intents).",
                    retryable = false,
                )
            }
            return SyncOutcome.Failed("Er is (nog) geen 'Treinreis Morgen'-bericht van vandaag in het kanaal.", retryable = true)
        }

        val message = candidates.first()
        val postedOn = message.timestamp.atZoneSameInstant(zone).toLocalDate()
        // Na 20:00 telt alleen het bericht van vandaag (ook bij handmatig ophalen).
        val requireToday = automatic || !now.toLocalTime().isBefore(POST_TIME)
        if (requireToday && postedOn != today) {
            return SyncOutcome.Failed(
                "Het bericht van vandaag is er nog niet (het laatste is van ${dayText(postedOn)}).",
                retryable = true,
            )
        }

        return when (val advice = TrainMessageParser.parse(message, cfg.personName, zone)) {
            is TrainAdvice.Holiday -> {
                val date = advice.date ?: postedOn.plusDays(1)
                if (date.isBefore(today)) {
                    SyncOutcome.Failed("Het laatste bericht is verouderd (voor ${dayText(date)}).", retryable = true)
                } else {
                    val removed = removeAutomaticAlarms(ctx, now) { d -> d == date }
                    SyncOutcome.Holiday(date, advice.lesson, removed)
                }
            }

            is TrainAdvice.NoTimeFor -> SyncOutcome.Failed(
                "In het bericht staat geen wekkertijd voor ${advice.person}.",
                retryable = true,
            )

            is TrainAdvice.WakeUp -> {
                val date = advice.date ?: postedOn.plusDays(1)
                val at = ZonedDateTime.of(date, advice.time, zone)
                when {
                    !at.isAfter(now) -> SyncOutcome.Failed(
                        "Het laatste bericht is voor ${dayText(date)} om ${TIME.format(advice.time)}, en die tijd is al voorbij.",
                        retryable = true,
                    )
                    at.isAfter(now.plusDays(8)) -> SyncOutcome.Failed(
                        "De datum in het bericht (${dayText(date)}) ligt te ver weg; controleer het bericht.",
                        retryable = false,
                    )
                    else -> setAlarm(ctx, advice, at, now)
                }
            }
        }
    }

    private fun setAlarm(ctx: Context, advice: TrainAdvice.WakeUp, at: ZonedDateTime, now: ZonedDateTime): SyncOutcome {
        val repo = ctx.appContainer.alarms
        val date = at.toLocalDate()
        // Oude automatische wekkers opruimen: die voor dezelfde dag en verlopen/afgegane exemplaren.
        removeAutomaticAlarms(ctx, now) { d -> d == date }

        // Staat er al een eigen wekker op precies dit moment? Dan niets dubbel zetten.
        val existing = repo.alarms.value.firstOrNull {
            it.enabled && !it.isAutomatic && AlarmTime.nextTrigger(it, now) == at
        }
        if (existing != null) {
            return SyncOutcome.AlarmSet(existing, at, advice.lesson, advice.departure, alreadyExisted = true)
        }

        val alarm = Alarm(
            hour = advice.time.hour,
            minute = advice.time.minute,
            label = advice.lesson?.let { "Trein: ${shortLesson(it)}" } ?: "Treinreis",
            days = emptySet(),
            enabled = true,
            date = date.toString(),
            source = Alarm.SOURCE_DISCORD,
        )
        repo.insert(alarm)
        return SyncOutcome.AlarmSet(alarm, at, advice.lesson, advice.departure, alreadyExisted = false)
    }

    /**
     * Verwijdert automatische wekkers voor een dag waarop [forDate] true geeft, plus automatische
     * wekkers die al voorbij of uitgezet (afgegaan) zijn. Geeft het aantal verwijderde wekkers
     * terug dat nog af had moeten gaan.
     */
    private fun removeAutomaticAlarms(ctx: Context, now: ZonedDateTime, forDate: (LocalDate) -> Boolean): Int {
        val repo = ctx.appContainer.alarms
        var removedActive = 0
        for (a in repo.alarms.value.filter { it.isAutomatic }) {
            val d = AlarmTime.fixedDate(a)
            val past = d == null || !ZonedDateTime.of(d, LocalTime.of(a.hour, a.minute), now.zone).isAfter(now)
            val sameDay = d != null && forDate(d)
            if (sameDay || past || !a.enabled) {
                if (a.enabled && !past) removedActive++
                repo.delete(a.id)
            }
        }
        return removedActive
    }

    // --- Tekst ------------------------------------------------------------------------------------

    /** "morgen (donderdag 17 december)", "vandaag (...)" of "donderdag 17 december". */
    fun dayText(date: LocalDate, today: LocalDate = LocalDate.now()): String {
        val d = DAY.format(date)
        return when (date) {
            today -> "vandaag ($d)"
            today.plusDays(1) -> "morgen ($d)"
            else -> d
        }
    }

    /** "L.28738_WC_2.2: Technisch Beheer & Monitoring., G5.33" -> "Technisch Beheer & Monitoring". */
    fun shortLesson(lesson: String): String {
        val afterCode = if (lesson.contains(": ")) lesson.substringAfter(": ") else lesson
        return afterCode.substringBefore(",").trim().trimEnd('.', ' ').ifEmpty { lesson.trim() }.take(40)
    }

    fun timeText(millis: Long): String =
        TIME.format(java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()))

    fun dateTimeText(millis: Long): String {
        val z = java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
        val today = LocalDate.now()
        val day = when (z.toLocalDate()) {
            today -> "vandaag"
            today.plusDays(1) -> "morgen"
            today.minusDays(1) -> "gisteren"
            else -> DateTimeFormatter.ofPattern("EEE d MMM", NL).format(z)
        }
        return "$day ${TIME.format(z)}"
    }
}

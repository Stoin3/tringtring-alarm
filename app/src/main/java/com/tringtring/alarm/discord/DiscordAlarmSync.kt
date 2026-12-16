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
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Een Discord-melding die rond 20:00 binnenkwam (voor 'Wat zag TringTring?'). */
@Serializable
data class CapturedNotification(val at: Long, val text: String, val relevant: Boolean)

/** Laatste resultaat en planning, voor de instellingenpagina. */
@Serializable
data class DiscordSyncStatus(
    /** Moment van de laatste verwerking (epoch millis), 0 = nog nooit. */
    val lastRunAt: Long = 0,
    val lastOk: Boolean = false,
    val lastTitle: String = "",
    val lastText: String = "",
    /** Dag (yyyy-MM-dd) waarvoor de avondcontrole klaar is: gelukt, of opgegeven met een melding. */
    val doneForDay: String? = null,
    /** Volgende geplande controle (epoch millis), 0 = niets gepland. */
    val nextAttemptAt: Long = 0,
    /** Titel+tekst van de laatst getoonde resultaatmelding, om dubbele meldingen te voorkomen. */
    val lastNotifiedKey: String? = null,
    /** Laatste Discord-meldingen in de avond (nieuwste eerst). */
    val captures: List<CapturedNotification> = emptyList(),
)

/** Uitkomst van één keer verwerken. */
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
 * Zet elke avond de wekker op de tijd uit het 'Treinreis Morgen'-bericht dat de Discord-bot om
 * 20:00 stuurt.
 *
 * Hoofdroute: de Discord-melding op deze telefoon wordt gelezen ([DiscordNotificationListener]) en
 * meteen verwerkt. Om 20:30 volgt een controle: is er dan nog geen wekker gezet, dan komt er een
 * duidelijke melding dat de wekker NIET is ingesteld (met de reden). Is er een bot-token ingevuld,
 * dan wordt het bericht bij die controle eerst nog via de Discord-API opgehaald (tot 22:00).
 */
object DiscordAlarmSync {
    private const val TAG = "DiscordAlarmSync"
    private const val RC_ATTEMPT = 7_100_001
    private const val MAX_CAPTURES = 6

    /** Het bericht komt om 20:00. */
    private val POST_TIME: LocalTime = LocalTime.of(20, 0)
    /** Controles (minuten na 20:00) zonder en met bot-token. */
    private val CHECK_MINUTES = listOf(30L)
    private val CHECK_MINUTES_WITH_BOT = listOf(30L, 60L, 90L, 120L)
    /** Discord-meldingen vanaf dit tijdstip worden bewaard voor de diagnose. */
    private val CAPTURE_FROM: LocalTime = LocalTime.of(19, 30)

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

    fun hasNotificationAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    // --- Planning ---------------------------------------------------------------------------------

    private fun checkMinutes(ctx: Context): List<Long> =
        if (ctx.appContainer.settings.current.discord.hasBot) CHECK_MINUTES_WITH_BOT else CHECK_MINUTES

    private fun checkTimes(ctx: Context, day: LocalDate, now: ZonedDateTime): List<ZonedDateTime> =
        checkMinutes(ctx).map { ZonedDateTime.of(day, POST_TIME, now.zone).plusMinutes(it) }

    /** Tijd van de controle, bijv. "20:30". */
    val checkTimeText: String get() = TIME.format(POST_TIME.plusMinutes(CHECK_MINUTES.first()))

    /** Plan de eerstvolgende controle in (of annuleer alles als de functie uit staat). */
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
        val next = (if (doneToday) null else checkTimes(ctx, today, now).firstOrNull { it.isAfter(now) })
            ?: checkTimes(ctx, today.plusDays(1), now).first()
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
        Log.i(TAG, "Volgende controle om $next")
    }

    private fun attemptIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, RC_ATTEMPT,
        Intent(ctx, DiscordSyncReceiver::class.java).setAction(DiscordSyncReceiver.ACTION_RUN),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * De geplande controle (20:30, met bot-token ook later): is de wekker voor vanavond nog niet
     * verwerkt, probeer dan de bot (als die er is) en meld anders duidelijk dat hij NIET is ingesteld.
     */
    suspend fun runScheduledAttempt(context: Context) {
        val ctx = context.applicationContext
        val cfg = ctx.appContainer.settings.current.discord
        val today = LocalDate.now()
        if (!cfg.enabled || _status.value.doneForDay == today.toString()) {
            scheduleNext(ctx)
            return
        }
        val outcome: SyncOutcome = if (cfg.hasBot) {
            withTimeoutOrNull(75_000) { fetchViaBot(ctx, automatic = true) }
                ?: SyncOutcome.Failed("Ophalen via de bot duurde te lang (geen of slecht internet?)", retryable = true)
        } else {
            SyncOutcome.Failed(diagnoseMissing(ctx), retryable = false)
        }
        val now = ZonedDateTime.now()
        val later = checkTimes(ctx, today, now).firstOrNull { it.isAfter(now.plusSeconds(30)) }
        when {
            outcome.ok -> finish(ctx, outcome, today)
            outcome is SyncOutcome.Failed && outcome.retryable && later != null ->
                DiscordNotifications.showRetrying(ctx, outcome.reason, TIME.format(later))
            else -> {
                // Geef de reden van de meldingenroute als die duidelijker is dan die van de bot.
                val final = if (cfg.hasBot && outcome is SyncOutcome.Failed) {
                    SyncOutcome.Failed("${diagnoseMissing(ctx)}\nVia de bot: ${outcome.reason}", retryable = false)
                } else outcome
                record(final)
                finish(ctx, final, today)
            }
        }
        scheduleNext(ctx)
    }

    /** Waarom er vanavond niets verwerkt is, zo concreet mogelijk. */
    private fun diagnoseMissing(ctx: Context): String {
        val today = LocalDate.now()
        val tonight = _status.value.captures.filter { capturedOn(it) == today }
        val lastFailure = _status.value.takeIf { !it.lastOk && it.lastRunAt > 0 && dayOf(it.lastRunAt) == today }
        return when {
            !hasNotificationAccess(ctx) ->
                "TringTring mag je meldingen niet lezen. Zet 'Toegang tot meldingen' aan via Instellingen > Wekker uit Discord."
            tonight.any { it.relevant } && lastFailure != null ->
                "De Discord-melding kwam binnen, maar: ${lastFailure.lastText}"
            tonight.isNotEmpty() ->
                "Er kwamen wel Discord-meldingen binnen, maar niet het 'Treinreis Morgen'-bericht met de wekkertijden."
            else ->
                "Er is vanavond geen Discord-melding van het treinbericht binnengekomen. Controleer in Discord of " +
                    "meldingen voor dit kanaal aan staan (Alle berichten)."
        }
    }

    private fun capturedOn(c: CapturedNotification): LocalDate = dayOf(c.at)
    private fun dayOf(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Afronden: status bijwerken en (één keer) de resultaatmelding tonen. */
    private fun finish(ctx: Context, outcome: SyncOutcome, day: LocalDate) {
        val key = "$day|${outcome.title}|${outcome.text}"
        val already = _status.value.lastNotifiedKey == key
        updateStatus { it.copy(doneForDay = day.toString(), lastNotifiedKey = key) }
        if (!already) DiscordNotifications.showResult(ctx, outcome)
        scheduleNext(ctx)
    }

    private fun record(outcome: SyncOutcome) {
        Log.i(TAG, "Resultaat: ${outcome.title} - ${outcome.text}")
        updateStatus {
            it.copy(lastRunAt = System.currentTimeMillis(), lastOk = outcome.ok, lastTitle = outcome.title, lastText = outcome.text)
        }
    }

    // --- Route 1: Discord-melding op de telefoon --------------------------------------------------

    /** Aangeroepen door [DiscordNotificationListener] voor elke melding van de Discord-app. */
    fun onDiscordNotification(context: Context, postTime: Long, text: String) {
        val ctx = context.applicationContext
        val cfg = ctx.appContainer.settings.current.discord
        if (!cfg.enabled || text.isBlank()) return
        val zone = ZoneId.systemDefault()
        val message = DiscordMessage(
            id = "melding-$postTime",
            timestamp = OffsetDateTime.ofInstant(Instant.ofEpochMilli(postTime), zone),
            authorName = "",
            isBot = true,
            content = text,
            embeds = emptyList(),
        )
        val relevant = TrainMessageParser.isWakeUpList(message)
        val local = Instant.ofEpochMilli(postTime).atZone(zone).toLocalTime()
        if (relevant || !local.isBefore(CAPTURE_FROM)) {
            val capture = CapturedNotification(postTime, text.take(1500), relevant)
            updateStatus { s ->
                val others = s.captures.filter { it.text != capture.text || capturedOn(it) != capturedOn(capture) }
                s.copy(captures = (listOf(capture) + others).take(MAX_CAPTURES))
            }
        }
        if (!relevant) return
        ctx.appContainer.scope.launch { processNotificationMessage(ctx, message) }
    }

    private suspend fun processNotificationMessage(ctx: Context, message: DiscordMessage) = mutex.withLock {
        val outcome = try {
            handle(ctx, message, requireToday = false)
        } catch (e: Exception) {
            Log.e(TAG, "Verwerken mislukt", e)
            SyncOutcome.Failed("Onverwachte fout: ${e.message ?: e.javaClass.simpleName}", retryable = false)
        }
        val postedOn = message.timestamp.atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
        // Een oude melding (van gisteren, nog in de meldingenbalk) die niets meer oplevert: negeren.
        if (!outcome.ok && postedOn != LocalDate.now()) return@withLock
        record(outcome)
        if (outcome.ok) {
            finish(ctx, outcome, postedOn)
        } else {
            // Wel het treinbericht, maar onbruikbaar: meteen duidelijk melden (een latere, betere
            // versie van dezelfde melding vervangt dit alsnog door 'ingesteld').
            val key = "$postedOn|${outcome.title}|${outcome.text}"
            if (_status.value.lastNotifiedKey != key) {
                updateStatus { it.copy(lastNotifiedKey = key) }
                DiscordNotifications.showResult(ctx, outcome)
            }
        }
    }

    /** Verwerk de laatst ontvangen treinmelding opnieuw (bijv. na het wijzigen van de naam). */
    suspend fun reprocessLastCapture(context: Context): SyncOutcome? {
        val ctx = context.applicationContext
        val capture = _status.value.captures.firstOrNull { it.relevant } ?: return null
        val message = DiscordMessage(
            id = "melding-${capture.at}",
            timestamp = OffsetDateTime.ofInstant(Instant.ofEpochMilli(capture.at), ZoneId.systemDefault()),
            authorName = "",
            isBot = true,
            content = capture.text,
            embeds = emptyList(),
        )
        return mutex.withLock {
            val outcome = runCatching { handle(ctx, message, requireToday = false) }
                .getOrElse { SyncOutcome.Failed("Onverwachte fout: ${it.message}", retryable = false) }
            record(outcome)
            outcome
        }
    }

    // --- Route 2 (optioneel): ophalen via een bot-token -------------------------------------------

    /** Handmatig of gepland ophalen via de Discord-API. Alleen als er een bot-token is. */
    suspend fun fetchViaBot(context: Context, automatic: Boolean): SyncOutcome = mutex.withLock {
        val ctx = context.applicationContext
        val outcome = try {
            doFetchViaBot(ctx, automatic)
        } catch (e: DiscordException) {
            SyncOutcome.Failed("Via de bot: ${e.message ?: "ophalen mislukt"}", e.retryable)
        } catch (e: Exception) {
            Log.e(TAG, "Ophalen mislukt", e)
            SyncOutcome.Failed("Onverwachte fout: ${e.message ?: e.javaClass.simpleName}", retryable = true)
        }
        record(outcome)
        if (!automatic && outcome.ok) {
            val now = ZonedDateTime.now()
            if (!now.toLocalTime().isBefore(POST_TIME)) finish(ctx, outcome, now.toLocalDate())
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

    private suspend fun doFetchViaBot(ctx: Context, automatic: Boolean): SyncOutcome {
        val cfg = ctx.appContainer.settings.current.discord
        if (!cfg.hasBot) return SyncOutcome.Failed("Geen bot-token ingevuld.", retryable = false)
        val messages = fetchWithRetry(DiscordClient(cfg.botToken), cfg.channelId)
        val now = ZonedDateTime.now()
        val recent = messages.filter { it.timestamp.toInstant().isAfter(now.minusHours(30).toInstant()) }
        val message = recent.filter(TrainMessageParser::isTrainMessage).maxByOrNull { it.timestamp }
        if (message == null) {
            if (recent.any { it.isBot && it.looksRedacted }) {
                return SyncOutcome.Failed(
                    "De berichten zijn leeg voor deze bot. Zet 'Message Content Intent' aan in het Discord Developer Portal.",
                    retryable = false,
                )
            }
            return SyncOutcome.Failed("Er is (nog) geen 'Treinreis Morgen'-bericht van vandaag in het kanaal.", retryable = true)
        }
        // Na 20:00 telt alleen het bericht van vandaag (ook bij handmatig ophalen).
        return handle(ctx, message, requireToday = automatic || !now.toLocalTime().isBefore(POST_TIME))
    }

    // --- Verwerken --------------------------------------------------------------------------------

    /** Lees het treinbericht en zet (of verwijder) de wekker. */
    private fun handle(ctx: Context, message: DiscordMessage, requireToday: Boolean): SyncOutcome {
        val cfg = ctx.appContainer.settings.current.discord
        val now = ZonedDateTime.now()
        val zone = now.zone
        val today = now.toLocalDate()
        val postedOn = message.timestamp.atZoneSameInstant(zone).toLocalDate()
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
                "In het bericht staat geen (leesbare) wekkertijd voor ${advice.person}.",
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

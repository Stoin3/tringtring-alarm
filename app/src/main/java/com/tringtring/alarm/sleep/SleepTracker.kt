package com.tringtring.alarm.sleep

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.SleepSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

data class SleepSummary(
    /** Laatste echte telefoongebruik voor het slapen. */
    val sleepStartMillis: Long,
    /** Moment van echt wakker zijn. */
    val wakeMillis: Long,
    /** true als bevestigd via 'Wakker!' of echt telefoongebruik na de wekker. */
    val confirmedAwake: Boolean,
) {
    val durationMinutes: Long get() = (wakeMillis - sleepStartMillis) / 60_000
}

/**
 * Houdt bij wanneer je écht voor het laatst je telefoon gebruikte en wanneer je écht wakker was.
 * Zie [SleepCalculator] voor de regels.
 */
object SleepTracker {
    private const val TAG = "SleepTracker"
    private const val PERIODIC_WORK = "tringtring-sleep-periodic"
    private const val ONE_OFF_WORK = "tringtring-sleep-now"
    private const val AFTER_DISMISS_WORK = "tringtring-sleep-after-dismiss"
    /** Zoveel nachten terug worden opnieuw berekend (UsageStats bewaart gebeurtenissen maar een paar dagen). */
    private const val RECOMPUTE_NIGHTS = 10

    /** Alle opgeslagen slaapgegevens; de UI observeert dit. */
    val data: StateFlow<SleepData> get() = SleepStore.data

    fun init(context: Context) {
        val app = context.applicationContext
        try {
            val wm = WorkManager.getInstance(app)
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SleepSyncWorker>(3, TimeUnit.HOURS, 30, TimeUnit.MINUTES).build(),
            )
        } catch (e: Exception) {
            Log.w(TAG, "WorkManager niet beschikbaar", e)
        }
    }

    fun onAlarmDismissed(context: Context, alarmId: String, atMillis: Long) {
        SleepStore.update(context) { it.copy(alarmDismisses = it.alarmDismisses + atMillis) }
        // Na een half uur is het eerste echte telefoongebruik meestal bekend: dan opnieuw berekenen.
        try {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                AFTER_DISMISS_WORK,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SleepSyncWorker>().setInitialDelay(30, TimeUnit.MINUTES).build(),
            )
        } catch (e: Exception) {
            Log.w(TAG, "WorkManager niet beschikbaar", e)
        }
    }

    fun onWakeConfirmed(context: Context, atMillis: Long) {
        SleepStore.update(context) { it.copy(wakeConfirms = it.wakeConfirms + atMillis) }
        scheduleSyncNow(context)
    }

    /** Samenvatting van afgelopen nacht, of null als er (nog) geen gegevens zijn. */
    suspend fun lastNight(context: Context): SleepSummary? = withContext(Dispatchers.IO) {
        val current = try { refresh(context) } catch (e: Exception) {
            Log.w(TAG, "Herberekenen mislukt", e); null
        }
        // Loopt de nacht nog (de wekker gaat net af)? Geef dan een voorlopige samenvatting tot nu.
        if (current != null && current.inProgress && current.sleepStart != null) {
            val now = System.currentTimeMillis()
            if (now - current.sleepStart >= SleepCalculator.HOUR_MS) {
                return@withContext SleepSummary(current.sleepStart, now, confirmedAwake = false)
            }
        }
        SleepStore.read(context).records
            .filter { it.isComplete }
            .maxByOrNull { it.date }
            ?.let { SleepSummary(it.sleepStart!!, it.wake!!, it.confirmedAwake) }
    }

    /** Werk op de achtergrond bij (en synchroniseer met Health Connect als dat aanstaat). */
    fun scheduleSyncNow(context: Context) {
        try {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                ONE_OFF_WORK,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<SleepSyncWorker>().build(),
            )
        } catch (e: Exception) {
            Log.w(TAG, "WorkManager niet beschikbaar", e)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Gebruikstoegang

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    private fun readScreenEvents(context: Context, from: Long, to: Long): List<ScreenEvent> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
        val result = mutableListOf<ScreenEvent>()
        val events = usm.queryEvents(from, to) ?: return emptyList()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val type = when (e.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> ScreenEventType.SCREEN_ON
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> ScreenEventType.SCREEN_OFF
                UsageEvents.Event.KEYGUARD_HIDDEN -> ScreenEventType.UNLOCKED
                UsageEvents.Event.KEYGUARD_SHOWN -> ScreenEventType.LOCKED
                else -> null
            }
            if (type != null) result += ScreenEvent(e.timeStamp, type)
        }
        return result
    }

    // ---------------------------------------------------------------------------------------------
    // Berekenen

    internal fun windowFor(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
        val start = date.minusDays(1).atTime(LocalTime.of(18, 0)).atZone(zone).toInstant().toEpochMilli()
        val end = date.atTime(LocalTime.of(14, 0)).atZone(zone).toInstant().toEpochMilli()
        return start to end
    }

    /**
     * Bereken de afgelopen nachten opnieuw en sla ze op. Handmatige nachten en verwijderde datums blijven
     * ongemoeid. Geeft het resultaat van de huidige/meest recente nacht terug (kan 'inProgress' zijn).
     */
    @Synchronized
    fun refresh(context: Context): NightResult? {
        val settings: SleepSettings = try {
            context.appContainer.settings.current.sleep
        } catch (e: Exception) {
            SleepSettings()
        }
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val data = SleepStore.read(context)
        val useUsage = settings.trackingEnabled && hasUsageAccess(context)
        val minRealMs = settings.minRealUsageSeconds.coerceAtLeast(0) * 1000L

        val oldest = today.minusDays((RECOMPUTE_NIGHTS - 1).toLong())
        val (rangeStart, _) = windowFor(oldest, zone)
        val (_, rangeEnd) = windowFor(today, zone)
        val sessions = if (useUsage) {
            try {
                val events = readScreenEvents(context, rangeStart - 6 * SleepCalculator.HOUR_MS, minOf(now, rangeEnd))
                SleepCalculator.buildSessions(events, rangeStart, rangeEnd, now)
            } catch (e: Exception) {
                Log.w(TAG, "Schermgebeurtenissen lezen mislukt", e); null
            }
        } else null

        val computed = mutableMapOf<String, NightResult>()
        var latest: NightResult? = null
        for (i in 0 until RECOMPUTE_NIGHTS) {
            val date = today.minusDays(i.toLong())
            val (ws, we) = windowFor(date, zone)
            if (ws >= now) continue
            val result = if (sessions != null) {
                SleepCalculator.computeNight(sessions, ws, we, now, minRealMs, data.alarmDismisses, data.wakeConfirms)
            } else null
            val fallback = if (result == null && (now >= we || sessions == null)) {
                SleepCalculator.computeFallback(ws, we, data.alarmDismisses, data.wakeConfirms)
                    ?.takeIf { it.wake != null && it.wake <= now }
            } else null
            val r = result ?: fallback
            if (i == 0) latest = r
            if (r != null && !r.inProgress && r.wake != null) computed[date.toString()] = r
        }

        SleepStore.update(context) { d ->
            val byDate = d.records.associateBy { it.date }.toMutableMap()
            for ((date, r) in computed) {
                if (date in d.deletedDates) continue
                val existing = byDate[date]
                if (existing?.source == SleepSource.MANUAL) continue
                val source = if (r.sleepStart != null) SleepSource.USAGE else SleepSource.ALARM
                // Gegevens van schermgebruik nooit vervangen door de armere terugval.
                if (existing?.source == SleepSource.USAGE && source == SleepSource.ALARM) continue
                val candidate = SleepRecord(
                    date = date,
                    sleepStart = r.sleepStart,
                    wake = r.wake,
                    source = source,
                    confirmedAwake = r.confirmedAwake,
                    wakeSource = r.wakeSource,
                )
                if (existing == null || !existing.sameContent(candidate)) byDate[date] = candidate
            }
            d.copy(records = byDate.values.toList())
        }
        return latest
    }

    // ---------------------------------------------------------------------------------------------
    // Handmatige invoer

    fun saveManual(context: Context, date: LocalDate, sleepStart: Long, wake: Long) {
        SleepStore.update(context) { d ->
            val rec = SleepRecord(
                date = date.toString(),
                sleepStart = sleepStart,
                wake = wake,
                source = SleepSource.MANUAL,
                confirmedAwake = false,
                wakeSource = WakeSource.MANUAL,
            )
            d.copy(
                records = d.records.filter { it.date != rec.date } + rec,
                deletedDates = d.deletedDates - rec.date,
            )
        }
        scheduleSyncNow(context)
    }

    fun delete(context: Context, date: String) {
        SleepStore.update(context) { d ->
            val rec = d.records.firstOrNull { it.date == date }
            d.copy(
                records = d.records.filter { it.date != date },
                deletedDates = d.deletedDates + date,
                pendingHealthDeletes = if (rec?.syncedToHealthConnect == true) {
                    d.pendingHealthDeletes + SleepHealthConnect.clientRecordId(date)
                } else d.pendingHealthDeletes,
            )
        }
        scheduleSyncNow(context)
    }
}

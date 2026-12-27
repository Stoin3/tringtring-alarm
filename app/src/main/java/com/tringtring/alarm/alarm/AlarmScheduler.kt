package com.tringtring.alarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.AlarmTime
import com.tringtring.alarm.ui.MainActivity
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plant wekkers, snoozes en wake-up checks in via AlarmManager.setAlarmClock (de betrouwbaarste
 * variant: vuurt ook in Doze en mag een foreground service starten).
 *
 * Ingeplande wekker-ids, snoozes en wake-up checks worden in SharedPreferences bewaard zodat
 * ze na het sterven van het proces, een herstart of een tijdwijziging opnieuw ingepland worden.
 */
object AlarmScheduler {
    private const val TAG = "AlarmScheduler"

    /** Tijd waarop een gemiste (verlopen) snooze/check alsnog afgaat na een herstart. */
    private const val OVERDUE_DELAY_MILLIS = 3_000L

    private const val RC_SHOW = 7_000_001
    private const val RC_WAKE_CHECK_SHOW = 7_000_002
    private const val RC_WAKE_CHECK_TIMEOUT = 7_000_003

    private const val SALT_FIRE = 1
    private const val SALT_SNOOZE = 2

    private val restoredThisProcess = AtomicBoolean(false)

    /** Zorg dat AlarmManager precies de ingeschakelde wekkers bevat (annuleert verwijderde/uitgezette). */
    @Synchronized
    fun syncAll(context: Context, alarms: List<Alarm>) {
        val ctx = context.applicationContext
        if (restoredThisProcess.compareAndSet(false, true)) {
            // Eerste aanroep in dit proces (Application.onCreate): herstel wat een vorig proces achterliet.
            AlarmVolume.restoreStale(ctx)
            reschedulePending(ctx, alarms)
            AlarmController.restore(ctx)
        }

        val now = ZonedDateTime.now()
        val enabled = alarms.filter { it.enabled }
        for (alarm in enabled) {
            val at = AlarmTime.nextTrigger(alarm, now).toInstant().toEpochMilli()
            setAlarmClock(ctx, at, firePendingIntent(ctx, alarm.id, create = true)!!)
        }
        val newIds = enabled.map { it.id }.toSet()
        val oldIds = EngineState.scheduledIds(ctx)
        for (id in oldIds - newIds) cancel(ctx, firePendingIntent(ctx, id, create = false))
        if (oldIds != newIds) EngineState.setScheduledIds(ctx, newIds)

        // Snoozes en wake-up checks van verwijderde wekkers opruimen (uitgezette wekkers niet:
        // een eenmalige wekker wordt na het afgaan uitgezet, maar zijn snooze moet blijven).
        val existing = alarms.map { it.id }.toSet()
        for (s in EngineState.snoozes(ctx)) {
            if (s.alarmId !in existing) {
                cancelSnooze(ctx, s.alarmId)
                Notifications.cancelSnoozed(ctx, s.alarmId)
            }
        }
        val wcId = EngineState.activeWakeCheck(ctx)?.alarmId ?: EngineState.pendingWakeCheck(ctx)?.alarmId
        if (wcId != null && wcId !in existing) AlarmController.clearWakeCheck(ctx)
    }

    /** De eerstvolgende ingeschakelde wekker en het moment waarop die afgaat (snoozes niet meegerekend). */
    fun nextAlarm(alarms: List<Alarm>): Pair<Alarm, ZonedDateTime>? {
        val now = ZonedDateTime.now()
        return alarms.asSequence()
            .filter { it.enabled }
            .map { it to AlarmTime.nextTrigger(it, now) }
            .minByOrNull { it.second.toInstant() }
    }

    /** Alle wekkers, snoozes en wake-up checks opnieuw inplannen (na herstart, tijdwijziging, ...). */
    fun rescheduleAll(context: Context) {
        val ctx = context.applicationContext
        val alarms = ctx.appContainer.alarms.alarms.value
        syncAll(ctx, alarms)
        reschedulePending(ctx, alarms)
    }

    // --- Snooze ---

    /** Plan een snooze in. [snoozeCount] is het aantal snoozes inclusief deze. */
    fun scheduleSnooze(context: Context, alarmId: String, snoozeCount: Int, atMillis: Long) {
        val ctx = context.applicationContext
        EngineState.putSnooze(ctx, PendingSnooze(alarmId, snoozeCount, atMillis))
        setAlarmClock(ctx, atMillis, snoozePendingIntent(ctx, alarmId, snoozeCount, create = true)!!)
    }

    fun cancelSnooze(context: Context, alarmId: String) {
        val ctx = context.applicationContext
        EngineState.removeSnooze(ctx, alarmId)
        cancel(ctx, snoozePendingIntent(ctx, alarmId, 0, create = false))
    }

    /** Openstaande snoozes (bijv. om "Gesnoozed tot 07:09" in de lijst te tonen). */
    fun pendingSnoozes(context: Context): List<PendingSnooze> = EngineState.snoozes(context)

    // --- Wake-up check ---

    /** Plan het tonen van de wake-up check in. Vervangt een eventuele eerdere check. */
    fun scheduleWakeCheck(context: Context, alarmId: String, atMillis: Long) {
        val ctx = context.applicationContext
        EngineState.setActiveWakeCheck(ctx, null)
        cancel(ctx, wakeCheckTimeoutPendingIntent(ctx, alarmId, create = false))
        EngineState.setPendingWakeCheck(ctx, PendingWakeCheck(alarmId, atMillis))
        setAlarmClock(ctx, atMillis, wakeCheckShowPendingIntent(ctx, alarmId, create = true)!!)
    }

    /** De check wordt nu getoond: onthoud hem en plan de time-out op [deadlineMillis]. */
    fun scheduleWakeCheckTimeout(context: Context, alarmId: String, shownAtMillis: Long, deadlineMillis: Long) {
        val ctx = context.applicationContext
        EngineState.setPendingWakeCheck(ctx, null)
        cancel(ctx, wakeCheckShowPendingIntent(ctx, alarmId, create = false))
        EngineState.setActiveWakeCheck(ctx, ActiveWakeCheck(alarmId, shownAtMillis, deadlineMillis))
        setAlarmClock(ctx, deadlineMillis, wakeCheckTimeoutPendingIntent(ctx, alarmId, create = true)!!)
    }

    /** Annuleer zowel een ingeplande als een getoonde wake-up check (inclusief time-out). */
    fun cancelWakeCheck(context: Context) {
        val ctx = context.applicationContext
        EngineState.setPendingWakeCheck(ctx, null)
        EngineState.setActiveWakeCheck(ctx, null)
        cancel(ctx, wakeCheckShowPendingIntent(ctx, "", create = false))
        cancel(ctx, wakeCheckTimeoutPendingIntent(ctx, "", create = false))
    }

    /** true als er een wake-up check ingepland of open is. */
    fun hasPendingWakeCheck(context: Context): Boolean =
        EngineState.pendingWakeCheck(context) != null || EngineState.activeWakeCheck(context) != null

    // --- Intern ---

    /** Herplan bewaarde snoozes/checks; verlopen exemplaren gaan over een paar seconden alsnog af. */
    internal fun reschedulePending(ctx: Context, alarms: List<Alarm>) {
        Reminders.reschedule(ctx)
        val now = System.currentTimeMillis()
        fun due(at: Long) = maxOf(at, now + OVERDUE_DELAY_MILLIS)
        for (s in EngineState.snoozes(ctx)) {
            setAlarmClock(ctx, due(s.atMillis), snoozePendingIntent(ctx, s.alarmId, s.snoozeCount, create = true)!!)
            val alarm = alarms.firstOrNull { it.id == s.alarmId }
            if (alarm != null) Notifications.showSnoozed(ctx, alarm, s.atMillis)
        }
        EngineState.pendingWakeCheck(ctx)?.let {
            setAlarmClock(ctx, due(it.atMillis), wakeCheckShowPendingIntent(ctx, it.alarmId, create = true)!!)
        }
        EngineState.activeWakeCheck(ctx)?.let {
            setAlarmClock(ctx, due(it.deadlineMillis), wakeCheckTimeoutPendingIntent(ctx, it.alarmId, create = true)!!)
        }
    }

    internal fun requestCode(alarmId: String, salt: Int): Int = alarmId.hashCode() * 31 + salt

    private fun alarmManager(ctx: Context): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    private fun setAlarmClock(ctx: Context, atMillis: Long, operation: PendingIntent) {
        val am = alarmManager(ctx)
        val show = PendingIntent.getActivity(
            ctx, RC_SHOW,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                Log.w(TAG, "Geen toestemming voor exacte alarmen; val terug op onnauwkeurig alarm")
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation)
                return
            }
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), operation)
        } catch (e: SecurityException) {
            Log.w(TAG, "setAlarmClock geweigerd", e)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, operation) }
        }
    }

    private fun cancel(ctx: Context, pi: PendingIntent?) {
        if (pi == null) return
        alarmManager(ctx).cancel(pi)
        pi.cancel()
    }

    private fun receiverIntent(ctx: Context, action: String, path: String, alarmId: String): Intent =
        Intent(ctx, AlarmReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse("tringtring://$path"))
            .putExtra(AlarmExtras.ALARM_ID, alarmId)

    private fun flags(create: Boolean): Int =
        PendingIntent.FLAG_IMMUTABLE or (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE)

    private fun firePendingIntent(ctx: Context, alarmId: String, create: Boolean): PendingIntent? =
        PendingIntent.getBroadcast(
            ctx, requestCode(alarmId, SALT_FIRE),
            receiverIntent(ctx, AlarmReceiver.ACTION_FIRE, "fire/${Uri.encode(alarmId)}", alarmId),
            flags(create),
        )

    private fun snoozePendingIntent(ctx: Context, alarmId: String, snoozeCount: Int, create: Boolean): PendingIntent? =
        PendingIntent.getBroadcast(
            ctx, requestCode(alarmId, SALT_SNOOZE),
            receiverIntent(ctx, AlarmReceiver.ACTION_SNOOZE_FIRE, "snooze/${Uri.encode(alarmId)}", alarmId)
                .putExtra(AlarmExtras.SNOOZE_COUNT, snoozeCount),
            flags(create),
        )

    // Er is hooguit één wake-up check tegelijk: vaste data-uri, het wekker-id zit alleen in de extra's.
    private fun wakeCheckShowPendingIntent(ctx: Context, alarmId: String, create: Boolean): PendingIntent? =
        PendingIntent.getBroadcast(
            ctx, RC_WAKE_CHECK_SHOW,
            receiverIntent(ctx, AlarmReceiver.ACTION_WAKE_CHECK_SHOW, "wakecheck/show", alarmId),
            flags(create),
        )

    private fun wakeCheckTimeoutPendingIntent(ctx: Context, alarmId: String, create: Boolean): PendingIntent? =
        PendingIntent.getBroadcast(
            ctx, RC_WAKE_CHECK_TIMEOUT,
            receiverIntent(ctx, AlarmReceiver.ACTION_WAKE_CHECK_TIMEOUT, "wakecheck/timeout", alarmId),
            flags(create),
        )
}

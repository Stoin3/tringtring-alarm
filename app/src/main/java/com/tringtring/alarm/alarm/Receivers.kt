package com.tringtring.alarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.tringtring.alarm.appContainer

/** Ontvangt alle AlarmManager-alarmen en notificatie-acties van de wekker-engine. */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "AlarmReceiver"

        /** Een ingestelde wekker gaat af. */
        const val ACTION_FIRE = "com.tringtring.alarm.action.FIRE"
        /** Een snooze is verlopen. */
        const val ACTION_SNOOZE_FIRE = "com.tringtring.alarm.action.SNOOZE_FIRE"
        /** Tijd om 'Ben je wakker?' te tonen. */
        const val ACTION_WAKE_CHECK_SHOW = "com.tringtring.alarm.action.WAKE_CHECK_SHOW"
        /** De wake-up check is niet op tijd bevestigd. */
        const val ACTION_WAKE_CHECK_TIMEOUT = "com.tringtring.alarm.action.WAKE_CHECK_TIMEOUT"
        /** Notificatie-actie 'Snooze'. */
        const val ACTION_SNOOZE = "com.tringtring.alarm.action.SNOOZE"
        /** Notificatie-actie 'Uit' (afgaande of gesnoozede wekker). */
        const val ACTION_DISMISS = "com.tringtring.alarm.action.DISMISS"
        /** Notificatie-actie 'Ik ben wakker'. */
        const val ACTION_WAKE_CONFIRM = "com.tringtring.alarm.action.WAKE_CONFIRM"
        /** 5 minuten na de wekker: toon de ochtendreminders. */
        const val ACTION_MORNING_REMINDER = "com.tringtring.alarm.action.MORNING_REMINDER"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val alarmId = intent.getStringExtra(AlarmExtras.ALARM_ID)
        Log.i(TAG, "${intent.action} voor $alarmId")
        when (intent.action) {
            ACTION_FIRE -> if (alarmId != null) onFire(ctx, alarmId)
            ACTION_SNOOZE_FIRE -> if (alarmId != null) onSnoozeFire(ctx, alarmId, intent)
            ACTION_WAKE_CHECK_SHOW -> if (alarmId != null) {
                try {
                    AlarmController.showWakeCheck(ctx, alarmId)
                } catch (e: Exception) {
                    Log.e(TAG, "Wake-up check tonen mislukt", e)
                }
            }
            ACTION_WAKE_CHECK_TIMEOUT -> if (alarmId != null) AlarmController.onWakeCheckTimeout(ctx, alarmId)
            ACTION_SNOOZE -> {
                val s = AlarmController.session.value
                if (s != null && (alarmId == null || s.alarm.id == alarmId)) AlarmController.snooze(ctx)
            }
            ACTION_DISMISS -> {
                val s = AlarmController.session.value
                if (s != null && (alarmId == null || s.alarm.id == alarmId)) {
                    AlarmController.dismiss(ctx)
                } else if (alarmId != null) {
                    AlarmController.dismissSnoozed(ctx, alarmId)
                }
            }
            ACTION_WAKE_CONFIRM -> AlarmController.wakeCheckConfirmed(ctx)
            ACTION_MORNING_REMINDER -> Reminders.onMorningDue(ctx)
        }
    }

    private fun onFire(ctx: Context, alarmId: String) {
        val repo = ctx.appContainer.alarms
        val alarm = repo.get(alarmId)
        if (alarm == null || !alarm.enabled) {
            Log.i(TAG, "Wekker $alarmId bestaat niet meer of staat uit; niet afgaan")
            AlarmScheduler.syncAll(ctx, repo.alarms.value)
            return
        }
        // Een nieuwe reeks: een eventuele oude snooze van deze wekker vervalt.
        AlarmScheduler.cancelSnooze(ctx, alarmId)
        Notifications.cancelSnoozed(ctx, alarmId)

        AlarmService.startRinging(ctx, alarmId, snoozeCount = 0, wakeCheckRetry = false, firstRing = true)
        runCatching { Reminders.onAlarmFired(ctx) }
            .onFailure { Log.e(TAG, "Ochtendreminder plannen mislukt", it) }

        if (!alarm.isRepeating) repo.setEnabled(alarmId, false)
        AlarmScheduler.syncAll(ctx, repo.alarms.value)
    }

    private fun onSnoozeFire(ctx: Context, alarmId: String, intent: Intent) {
        val stored = EngineState.snooze(ctx, alarmId)
        val count = stored?.snoozeCount ?: intent.getIntExtra(AlarmExtras.SNOOZE_COUNT, 1)
        AlarmScheduler.cancelSnooze(ctx, alarmId)
        Notifications.cancelSnoozed(ctx, alarmId)
        if (ctx.appContainer.alarms.get(alarmId) == null) return
        AlarmService.startRinging(ctx, alarmId, snoozeCount = count, wakeCheckRetry = false, firstRing = false)
    }
}

/** Plant na een herstart, app-update of tijd(zone)wijziging alles opnieuw in. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> {
                runCatching { AlarmScheduler.rescheduleAll(context) }
                    .onFailure { Log.e("BootReceiver", "Herplannen mislukt", it) }
                runCatching { com.tringtring.alarm.discord.DiscordAlarmSync.scheduleNext(context) }
                    .onFailure { Log.e("BootReceiver", "Discord-controle plannen mislukt", it) }
            }
        }
    }
}

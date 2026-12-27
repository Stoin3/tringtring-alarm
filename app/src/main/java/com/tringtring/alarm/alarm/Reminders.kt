package com.tringtring.alarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.ReminderKind
import com.tringtring.alarm.data.ReminderSettings
import java.time.LocalTime

/**
 * Ochtend- en avondreminders als gewone meldingen. De ochtendreminder komt
 * [ReminderSettings.MORNING_DELAY_MINUTES] minuten nadat een wekker is afgegaan (snoozes tellen niet
 * opnieuw), de avondreminder zodra de gebruiker 's avonds een wekker aanzet.
 */
object Reminders {
    private const val TAG = "Reminders"
    private const val RC_MORNING = 7_200_001

    /** Een gemiste ochtendreminder (telefoon stond uit) komt tot zo lang daarna alsnog. */
    private const val MAX_OVERDUE_MILLIS = 60 * 60_000L

    /** De gebruiker heeft een wekker aangezet of opgeslagen. */
    fun onAlarmSwitchedOn(context: Context, time: LocalTime = LocalTime.now()) {
        if (ReminderSettings.isEvening(time)) show(context.applicationContext, ReminderKind.EVENING)
    }

    /** Een ingestelde wekker gaat af. Gaat er binnen 5 minuten nog een af, dan schuift de reminder mee. */
    internal fun onAlarmFired(context: Context) {
        val ctx = context.applicationContext
        if (ctx.appContainer.settings.current.reminders.active(ReminderKind.MORNING).isEmpty()) return
        val at = System.currentTimeMillis() + ReminderSettings.MORNING_DELAY_MINUTES * 60_000L
        EngineState.setMorningReminderAt(ctx, at)
        schedule(ctx, at)
    }

    /** Het is 5 minuten na de wekker. */
    internal fun onMorningDue(context: Context) {
        val ctx = context.applicationContext
        clear(ctx)
        show(ctx, ReminderKind.MORNING)
    }

    /** Herplan na een nieuwe processtart, herstart of tijdwijziging. */
    internal fun reschedule(ctx: Context) {
        val at = EngineState.morningReminderAt(ctx) ?: return
        val now = System.currentTimeMillis()
        if (now - at > MAX_OVERDUE_MILLIS) clear(ctx) else schedule(ctx, maxOf(at, now + 3_000L))
    }

    private fun show(ctx: Context, kind: ReminderKind) {
        for (r in ctx.appContainer.settings.current.reminders.active(kind)) Notifications.showReminder(ctx, kind, r)
    }

    private fun clear(ctx: Context) {
        EngineState.setMorningReminderAt(ctx, null)
        ctx.getSystemService(AlarmManager::class.java).cancel(morningIntent(ctx))
    }

    private fun schedule(ctx: Context, atMillis: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = morningIntent(ctx)
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
                return
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Exact alarm geweigerd", e)
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
    }

    private fun morningIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, RC_MORNING,
        Intent(ctx, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_MORNING_REMINDER)
            .setData(Uri.parse("tringtring://reminder/morning")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

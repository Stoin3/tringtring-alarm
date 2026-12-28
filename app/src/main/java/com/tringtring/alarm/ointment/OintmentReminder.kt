package com.tringtring.alarm.ointment

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tringtring.alarm.R
import com.tringtring.alarm.alarm.Notifications
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.ui.MainActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Avondreminder voor de zalf: planning, notificatie en het afvinken. */
object OintmentReminder {
    private const val TAG = "OintmentReminder"
    private const val RC_REMIND = 7_100_001
    private const val RC_NEW_DAY = 7_100_002
    private const val RC_OPEN = 7_100_003
    private const val RC_DONE_NOTIFICATION = 7_100_004
    private const val RC_DONE_WIDGET = 7_100_005

    /** Plan de reminder en de dagwissel opnieuw in en werk de widget bij. */
    fun sync(context: Context) {
        val ctx = context.applicationContext
        val s = ctx.appContainer.settings.current.ointment
        val am = ctx.getSystemService(AlarmManager::class.java)
        val remind = broadcast(ctx, RC_REMIND, OintmentReceiver.ACTION_REMIND)
        val newDay = broadcast(ctx, RC_NEW_DAY, OintmentReceiver.ACTION_NEW_DAY)
        if (s.enabled) {
            val now = LocalDateTime.now()
            val at = millis(OintmentPlan.nextReminder(s, now))
            // Bewust geen setAlarmClock: de reminder hoort niet als 'volgende wekker' in de statusbalk.
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, remind)
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, remind)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact inplannen geweigerd", e)
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, remind)
            }
            am.set(AlarmManager.RTC, millis(OintmentPlan.nextDayStart(now)), newDay)
        } else {
            am.cancel(remind)
            am.cancel(newDay)
            cancelNotification(ctx)
        }
        OintmentWidget.updateAll(ctx)
    }

    /** Is er tussen [old] en [new] een wekker aangezet, toegevoegd of gewijzigd? */
    fun alarmWasSet(old: List<Alarm>, new: List<Alarm>): Boolean = new.any { it.enabled && it !in old }

    /** 's Avonds een wekker gezet: herinner meteen. */
    fun onAlarmSet(context: Context) {
        if (OintmentPlan.isEvening(LocalDateTime.now())) showReminder(context)
    }

    /** Toon de reminder voor vandaag, tenzij er al gesmeerd is of de reminder uit staat. */
    fun showReminder(context: Context) {
        val ctx = context.applicationContext
        val s = ctx.appContainer.settings.current.ointment
        val day = OintmentPlan.dayFor(s, OintmentPlan.today(LocalDateTime.now())) ?: return
        if (OintmentPlan.isDone(s, day.date)) return
        val text = buildString {
            append(if (day.phaseStart) "Vanaf vandaag: maximaal ${s.dermovateDaysPerWeek}x per week Dermovate" else OintmentPlan.phaseText(s, day))
            if (day.reviewDue) append(". Je schema loopt al 4 weken of langer: overleg met je arts of apotheek.")
        }
        val n = NotificationCompat.Builder(ctx, Notifications.CHANNEL_OINTMENT)
            .setSmallIcon(Notifications.SMALL_ICON)
            .setContentTitle("Vanavond smeren: ${day.ointment.label}")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(R.drawable.alarm_ic_check, "Gesmeerd", doneIntent(ctx, day.date, widget = false))
            .build()
        Notifications.post(ctx, null, Notifications.ID_OINTMENT, n)
    }

    fun setDone(context: Context, date: LocalDate, done: Boolean) {
        context.appContainer.settings.update {
            it.copy(ointment = it.ointment.copy(lastDoneDate = if (done) date.toString() else null))
        }
        if (done) cancelNotification(context)
    }

    internal fun cancelNotification(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(Notifications.ID_OINTMENT) }
    }

    internal fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, RC_OPEN,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** De datum gaat mee, zodat een oude melding nooit de verkeerde dag afvinkt. */
    internal fun doneIntent(ctx: Context, date: LocalDate, widget: Boolean): PendingIntent = PendingIntent.getBroadcast(
        ctx, if (widget) RC_DONE_WIDGET else RC_DONE_NOTIFICATION,
        Intent(ctx, OintmentReceiver::class.java)
            .setAction(OintmentReceiver.ACTION_DONE)
            .putExtra(OintmentReceiver.EXTRA_DATE, date.toString()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun broadcast(ctx: Context, code: Int, action: String): PendingIntent = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, OintmentReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun millis(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

class OintmentReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_REMIND = "com.tringtring.alarm.action.OINTMENT_REMIND"
        const val ACTION_NEW_DAY = "com.tringtring.alarm.action.OINTMENT_NEW_DAY"
        const val ACTION_DONE = "com.tringtring.alarm.action.OINTMENT_DONE"
        const val EXTRA_DATE = "date"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REMIND -> OintmentReminder.showReminder(context)
            ACTION_NEW_DAY -> OintmentReminder.cancelNotification(context)
            ACTION_DONE -> intent.getStringExtra(EXTRA_DATE)
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?.let { OintmentReminder.setDone(context, it, true) }
        }
        OintmentReminder.sync(context)
    }
}

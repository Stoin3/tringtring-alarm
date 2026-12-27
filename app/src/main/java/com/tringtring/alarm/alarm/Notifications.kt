package com.tringtring.alarm.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.tringtring.alarm.R
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.Reminder
import com.tringtring.alarm.data.ReminderKind
import com.tringtring.alarm.ui.MainActivity
import com.tringtring.alarm.ui.ringing.AlarmRingingActivity
import com.tringtring.alarm.ui.ringing.WakeCheckActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Notifications {
    private const val TAG = "Notifications"

    /** Afgaande wekker (hoog, geen kanaalgeluid: de service speelt zelf). */
    const val CHANNEL_ALARM = "alarm"
    /**
     * 'Ben je wakker?' (hoog, volledig stil: geen geluid en geen trilling). Nieuw id omdat
     * kanaalinstellingen na het aanmaken niet meer te wijzigen zijn; het oude kanaal wordt verwijderd.
     */
    const val CHANNEL_WAKE_CHECK = "wake_check_silent"
    private const val OLD_CHANNEL_WAKE_CHECK = "wake_check"
    /**
     * Lopende wekker of wakker-check terwijl het bijbehorende scherm al open is (laag, stil, geen
     * full-screen intent), zodat er geen heads-up over het wekkerscherm hangt.
     */
    const val CHANNEL_ONGOING = "alarm_ongoing"
    /** Gesnoozed en andere statusmeldingen (laag). */
    const val CHANNEL_STATUS = "status"
    /** Voor de lampen-fade van Home Assistant (laag). */
    const val CHANNEL_LIGHTS = "lights"

    /** Ochtend- en avondreminders (hoog, met het gewone meldingsgeluid). */
    const val CHANNEL_REMINDERS = "reminders"

    /** Notificatie-id van de afgaande wekker (foreground service). */
    const val ID_RINGING = 4101
    /** Gesnoozed (tag = wekker-id). */
    const val ID_SNOOZED = 4102
    const val ID_WAKE_CHECK = 4103
    const val ID_AUTO_STOPPED = 4104
    /** Reminder (tag = reminder-id). */
    const val ID_REMINDER = 4105

    /** Klein notificatie-icoon, ook bruikbaar voor andere modules. */
    val SMALL_ICON: Int get() = R.drawable.alarm_ic_notification

    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val alarm = NotificationChannel(
            CHANNEL_ALARM, context.getString(R.string.alarm_channel_alarm), NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.alarm_channel_alarm_desc)
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        val wakeCheck = NotificationChannel(
            CHANNEL_WAKE_CHECK, context.getString(R.string.alarm_channel_wake_check), NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.alarm_channel_wake_check_desc)
            setSound(null, null)
            enableVibration(false)
            vibrationPattern = null
            enableLights(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        val status = NotificationChannel(
            CHANNEL_STATUS, context.getString(R.string.alarm_channel_status), NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.alarm_channel_status_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        val lights = NotificationChannel(
            CHANNEL_LIGHTS, context.getString(R.string.alarm_channel_lights), NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.alarm_channel_lights_desc)
            setShowBadge(false)
        }
        val ongoing = NotificationChannel(
            CHANNEL_ONGOING, "Wekker op het scherm", NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Stille melding terwijl het wekkerscherm of de wakker-check al open is"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS, "Reminders", NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Je eigen ochtend- en avondreminders"
        }
        runCatching { nm.deleteNotificationChannel(OLD_CHANNEL_WAKE_CHECK) }
        nm.createNotificationChannels(listOf(alarm, wakeCheck, ongoing, status, lights, reminders))
    }

    // --- Afgaande wekker ---

    /**
     * @param screenVisible true als het wekkerscherm al zichtbaar is: dan een stille, lage versie
     * zonder full-screen intent (geen heads-up over het scherm heen). Zelfde notificatie-id.
     */
    internal fun ringing(context: Context, session: RingingSession, screenVisible: Boolean = false): Notification {
        val alarm = session.alarm
        val ui = PendingIntent.getActivity(
            context, AlarmScheduler.requestCode(alarm.id, 11),
            AlarmRingingActivity.intent(context, alarm.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, if (screenVisible) CHANNEL_ONGOING else CHANNEL_ALARM)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle(title(context, alarm))
            .setContentText(
                context.getString(if (session.isWakeCheckRetry) R.string.alarm_ringing_retry_text else R.string.alarm_ringing_text),
            )
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (screenVisible) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setWhen(session.startedAtMillis)
            .setShowWhen(true)
            .setContentIntent(ui)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (!screenVisible) builder.setFullScreenIntent(ui, true)
        if (session.canSnooze) {
            builder.addAction(R.drawable.alarm_ic_snooze, context.getString(R.string.alarm_action_snooze),
                actionIntent(context, AlarmReceiver.ACTION_SNOOZE, alarm.id))
        }
        builder.addAction(R.drawable.alarm_ic_stop, context.getString(R.string.alarm_action_dismiss),
            actionIntent(context, AlarmReceiver.ACTION_DISMISS, alarm.id))
        return builder.build()
    }

    /** Noodpad als de foreground service niet gestart kon worden: toon in elk geval het wekkerscherm. */
    internal fun showRingingFallback(context: Context, session: RingingSession) {
        post(context, null, ID_RINGING, ringing(context, session, AlarmController.ringingScreenVisible))
    }

    internal fun cancelRinging(context: Context) = cancel(context, null, ID_RINGING)

    // --- Gesnoozed ---

    internal fun showSnoozed(context: Context, alarm: Alarm, atMillis: Long) {
        val at = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault())
        val open = PendingIntent.getActivity(
            context, AlarmScheduler.requestCode(alarm.id, 12),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle(context.getString(R.string.alarm_snoozed_title, TIME.format(at)))
            .setContentText(title(context, alarm))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setSilent(true)
            .setWhen(atMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(open)
            .addAction(R.drawable.alarm_ic_stop, context.getString(R.string.alarm_action_dismiss),
                actionIntent(context, AlarmReceiver.ACTION_DISMISS, alarm.id))
            .build()
        post(context, alarm.id, ID_SNOOZED, n)
    }

    internal fun cancelSnoozed(context: Context, alarmId: String) = cancel(context, alarmId, ID_SNOOZED)

    // --- Wake-up check ---

    /**
     * Altijd zonder geluid of trilling. Met [screenVisible] (scherm al open) een lage versie zonder
     * full-screen intent, zodat er geen heads-up over het scherm hangt.
     */
    internal fun showWakeCheck(context: Context, alarmId: String, deadlineMillis: Long, screenVisible: Boolean = false) {
        val deadline = Instant.ofEpochMilli(deadlineMillis).atZone(ZoneId.systemDefault())
        val ui = PendingIntent.getActivity(
            context, AlarmScheduler.requestCode(alarmId, 13),
            WakeCheckActivity.intent(context, alarmId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, if (screenVisible) CHANNEL_ONGOING else CHANNEL_WAKE_CHECK)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle(context.getString(R.string.alarm_wake_check_title))
            .setContentText(context.getString(R.string.alarm_wake_check_text, TIME.format(deadline)))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (screenVisible) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSound(null)
            .setVibrate(null)
            .setDefaults(0)
            .setWhen(deadlineMillis)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(ui)
            .addAction(R.drawable.alarm_ic_check, "Ik ben wakker",
                actionIntent(context, AlarmReceiver.ACTION_WAKE_CONFIRM, alarmId))
        if (!screenVisible) builder.setFullScreenIntent(ui, true)
        post(context, null, ID_WAKE_CHECK, builder.build())
    }

    internal fun cancelWakeCheck(context: Context) = cancel(context, null, ID_WAKE_CHECK)

    // --- Automatisch gestopt ---

    internal fun showAutoStopped(context: Context, alarm: Alarm) {
        val open = PendingIntent.getActivity(
            context, AlarmScheduler.requestCode(alarm.id, 14),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle(context.getString(R.string.alarm_auto_stopped_title))
            .setContentText(context.getString(R.string.alarm_auto_stopped_text, title(context, alarm)))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        post(context, alarm.id, ID_AUTO_STOPPED, n)
    }

    // --- Reminders ---

    internal fun showReminder(context: Context, kind: ReminderKind, reminder: Reminder) {
        val open = PendingIntent.getActivity(
            context, AlarmScheduler.requestCode(reminder.id, 15),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(SMALL_ICON)
            .setContentTitle(kind.title)
            .setContentText(reminder.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        post(context, reminder.id, ID_REMINDER, n)
    }

    // --- Hulpfuncties ---

    private fun title(context: Context, alarm: Alarm): String =
        if (alarm.label.isBlank()) "${context.getString(R.string.alarm_default_title)} ${alarm.timeText}"
        else "${alarm.timeText} - ${alarm.label}"

    private fun actionIntent(context: Context, action: String, alarmId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, AlarmScheduler.requestCode(alarmId, action.hashCode()),
            Intent(context, AlarmReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("tringtring://action/${Uri.encode(alarmId)}"))
                .putExtra(AlarmExtras.ALARM_ID, alarmId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    @SuppressLint("MissingPermission")
    internal fun post(context: Context, tag: String?, id: Int, notification: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(tag, id, notification)
        } catch (e: SecurityException) {
            Log.w(TAG, "Geen toestemming voor notificaties", e)
        } catch (e: Exception) {
            Log.w(TAG, "Notificatie tonen mislukt", e)
        }
    }

    private fun cancel(context: Context, tag: String?, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(tag, id) }
    }
}

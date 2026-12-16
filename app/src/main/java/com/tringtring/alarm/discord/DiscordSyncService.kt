package com.tringtring.alarm.discord

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tringtring.alarm.alarm.Notifications
import com.tringtring.alarm.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Ontvangt de geplande avondpoging en start de korte foreground service die het ophalen doet. */
class DiscordSyncReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_RUN = "com.tringtring.alarm.action.DISCORD_SYNC"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RUN) return
        val ctx = context.applicationContext
        try {
            ContextCompat.startForegroundService(ctx, Intent(ctx, DiscordSyncService::class.java))
        } catch (e: Exception) {
            // Foreground service niet toegestaan: dan hier, binnen de tijd van de broadcast.
            Log.w("DiscordSyncReceiver", "Service starten mislukt, direct uitvoeren", e)
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    DiscordAlarmSync.runScheduledAttempt(ctx)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}

/** Korte foreground service (dataSync): houdt het proces en internet in leven tijdens het ophalen. */
class DiscordSyncService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            ServiceCompat.startForeground(this, DiscordNotifications.ID_WORKING, DiscordNotifications.working(this), type)
        } catch (e: Exception) {
            Log.w("DiscordSyncService", "startForeground mislukt; toch proberen", e)
        }
        if (running) return START_NOT_STICKY
        running = true
        wakeLock = runCatching {
            (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TringTring:DiscordSync")
                .apply { setReferenceCounted(false); acquire(3 * 60_000L) }
        }.getOrNull()
        scope.launch {
            try {
                DiscordAlarmSync.runScheduledAttempt(this@DiscordSyncService)
            } catch (e: Exception) {
                Log.e("DiscordSyncService", "Poging mislukt", e)
                DiscordNotifications.showResult(
                    this@DiscordSyncService,
                    SyncOutcome.Failed("Onverwachte fout: ${e.message ?: e.javaClass.simpleName}", retryable = false),
                )
                runCatching { DiscordAlarmSync.scheduleNext(this@DiscordSyncService) }
            } finally {
                stop()
            }
        }
        return START_NOT_STICKY
    }

    private fun stop() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) = stop()

    override fun onDestroy() {
        scope.cancel()
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        super.onDestroy()
    }
}

/** Meldingen over het automatisch zetten van de wekker. */
object DiscordNotifications {
    /** Wekker wel/niet ingesteld (standaard belang: geluid volgens telefooninstelling). */
    private const val CHANNEL_OK = "discord_alarm_set"
    /** Wekker NIET ingesteld (hoog belang: valt op, ook als heads-up). */
    private const val CHANNEL_FAILED = "discord_alarm_failed"

    private const val ID_RESULT = 4201
    const val ID_WORKING = 4202

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val ok = NotificationChannel(CHANNEL_OK, "Wekker automatisch ingesteld", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Melding als de wekker uit het Discord-bericht is ingesteld (of vakantie is)"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val failed = NotificationChannel(CHANNEL_FAILED, "Wekker NIET ingesteld", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Waarschuwing als de wekkertijd niet uit Discord kon worden opgehaald"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableVibration(true)
        }
        nm.createNotificationChannels(listOf(ok, failed))
    }

    fun working(context: Context): Notification =
        NotificationCompat.Builder(context, Notifications.CHANNEL_STATUS)
            .setSmallIcon(Notifications.SMALL_ICON)
            .setContentTitle("Wekkertijd ophalen uit Discord…")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()

    fun showResult(context: Context, outcome: SyncOutcome) {
        val failed = !outcome.ok
        val title = when {
            failed -> "⚠️ Wekker NIET ingesteld!"
            outcome is SyncOutcome.Holiday -> "🌴 ${outcome.title}"
            else -> "⏰ ${outcome.title}"
        }
        val text = if (failed) "${outcome.text}\nZet je wekker voor morgen zelf." else outcome.text
        val n = NotificationCompat.Builder(context, if (failed) CHANNEL_FAILED else CHANNEL_OK)
            .setSmallIcon(Notifications.SMALL_ICON)
            .setContentTitle(title)
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(if (failed) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (failed) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(!failed)
            .setOngoing(false)
            .setContentIntent(openApp(context))
            .build()
        post(context, n)
    }

    /** Tussentijds: nog niet gelukt, er volgt nog een poging. Stil, wordt later vervangen. */
    fun showRetrying(context: Context, reason: String, nextTime: String) {
        val text = "$reason\nIk probeer het opnieuw om $nextTime. Lukt het niet, dan krijg je een duidelijke melding."
        val n = NotificationCompat.Builder(context, Notifications.CHANNEL_STATUS)
            .setSmallIcon(Notifications.SMALL_ICON)
            .setContentTitle("Wekker nog niet ingesteld")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setContentIntent(openApp(context))
            .build()
        post(context, n)
    }

    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID_RESULT) }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, ID_RESULT,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @SuppressLint("MissingPermission")
    private fun post(context: Context, n: Notification) {
        try {
            NotificationManagerCompat.from(context).notify(ID_RESULT, n)
        } catch (e: Exception) {
            Log.w("DiscordNotifications", "Melding tonen mislukt", e)
        }
    }
}

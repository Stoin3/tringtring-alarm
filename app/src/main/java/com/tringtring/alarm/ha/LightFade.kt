package com.tringtring.alarm.ha

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tringtring.alarm.R
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.HomeAssistantConfig
import com.tringtring.alarm.data.LightSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "LightFade"

object LightFadeController {
    internal const val ACTION_START = "com.tringtring.alarm.ha.action.START_FADE"
    internal const val ACTION_STOP = "com.tringtring.alarm.ha.action.STOP_FADE"
    internal const val EXTRA_ALARM_ID = "alarmId"
    internal const val EXTRA_ENTITIES = "entities"
    internal const val EXTRA_TARGET = "target"
    internal const val EXTRA_DELAY = "delay"
    internal const val EXTRA_FADE = "fade"
    internal const val EXTRA_TEST = "test"

    /** Maximale fade-duur van de Test-knop. */
    const val TEST_MAX_FADE_SECONDS = 30

    internal val _running = MutableStateFlow(false)
    /** true zolang er een fade loopt of wacht. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    /** Start de (vertraagde) fade van de gekozen lampen voor een afgaande wekker. */
    fun start(context: Context, alarmId: String, lights: LightSettings) {
        try {
            if (!lights.enabled || lights.entityIds.isEmpty()) return
            val ha = haConfig(context) ?: return
            if (!ha.isConfigured) return
            val intent = Intent(context, LightFadeService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ALARM_ID, alarmId)
                .putExtra(EXTRA_ENTITIES, lights.entityIds.toTypedArray())
                .putExtra(EXTRA_TARGET, lights.targetBrightnessPct.coerceIn(1, 100))
                .putExtra(EXTRA_DELAY, lights.delaySeconds.coerceAtLeast(0))
                .putExtra(EXTRA_FADE, lights.fadeSeconds.coerceAtLeast(0))
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            Log.e(TAG, "Kon de lampen-fade niet starten", e)
        }
    }

    /**
     * Test-knop: dezelfde fade als bij de wekker, maar zonder vertraging en met de fade-duur begrensd op
     * [TEST_MAX_FADE_SECONDS]. Geeft false als er niets te testen valt.
     */
    fun startTest(context: Context, lights: LightSettings): Boolean {
        return try {
            if (lights.entityIds.isEmpty()) return false
            val ha = haConfig(context) ?: return false
            if (!ha.isConfigured) return false
            val intent = Intent(context, LightFadeService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_ALARM_ID, "test")
                .putExtra(EXTRA_ENTITIES, lights.entityIds.toTypedArray())
                .putExtra(EXTRA_TARGET, lights.targetBrightnessPct.coerceIn(1, 100))
                .putExtra(EXTRA_DELAY, 0)
                .putExtra(EXTRA_FADE, lights.fadeSeconds.coerceIn(0, TEST_MAX_FADE_SECONDS))
                .putExtra(EXTRA_TEST, true)
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Kon de test-fade niet starten", e)
            LightFadeLog.add("Test starten mislukt: ${e.message ?: e.javaClass.simpleName}")
            false
        }
    }

    /** true zolang de service nog op de vertraging wacht (lampen nog niet aangeraakt). */
    @Volatile
    internal var waitingForDelay: Boolean = false

    /**
     * Wordt aangeroepen als de wekker wordt uitgezet. Is de vertraging nog niet voorbij, dan wordt de fade
     * geannuleerd en blijven de lampen uit. Zijn de lampen al begonnen, dan loopt de fade gewoon door.
     */
    fun cancelIfWaiting(context: Context) {
        if (!waitingForDelay) return
        Log.i(TAG, "Wekker uitgezet tijdens de vertraging: lampen blijven uit")
        LightFadeLog.add("Wekker uitgezet tijdens de vertraging: fade geannuleerd, lampen blijven uit")
        waitingForDelay = false
        stop(context)
    }

    /** Stop een lopende fade (lampen blijven op hun huidige stand). */
    fun stop(context: Context) {
        try {
            context.stopService(Intent(context, LightFadeService::class.java))
        } catch (e: Exception) {
            Log.w(TAG, "Stoppen mislukt", e)
        }
        _running.value = false
    }

    internal fun haConfig(context: Context): HomeAssistantConfig? = try {
        context.appContainer.settings.current.homeAssistant
    } catch (e: Exception) {
        Log.e(TAG, "Instellingen niet beschikbaar", e); null
    }
}

/**
 * Foreground service (type dataSync) die na een wachttijd de gekozen lampen in Home Assistant van 1% naar
 * de ingestelde maximale felheid laat oplopen. Loopt door als de wekker al uitgezet is.
 */
class LightFadeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private val generation = AtomicInteger(0)
    private var wakeLock: PowerManager.WakeLock? = null
    @Volatile private var jobEnded = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            LightFadeController.ACTION_START -> handleStart(intent)
            LightFadeController.ACTION_STOP -> {
                // Eerst foreground worden is niet nodig: de service draait al als deze actie binnenkomt.
                finish(generation.incrementAndGet())
            }
            else -> {
                // Opnieuw gestart door het systeem zonder intent: niets te doen.
                promoteToForeground(buildNotification("Lampen", "Bezig..."))
                finish(generation.incrementAndGet())
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        val entities = intent.getStringArrayExtra(LightFadeController.EXTRA_ENTITIES)?.toList().orEmpty()
        val target = intent.getIntExtra(LightFadeController.EXTRA_TARGET, 70).coerceIn(1, 100)
        val delaySec = intent.getIntExtra(LightFadeController.EXTRA_DELAY, 0).coerceAtLeast(0)
        val fadeSec = intent.getIntExtra(LightFadeController.EXTRA_FADE, 600).coerceAtLeast(0)
        val alarmId = intent.getStringExtra(LightFadeController.EXTRA_ALARM_ID)
        val isTest = intent.getBooleanExtra(LightFadeController.EXTRA_TEST, false)

        LightFadeLog.startRun(
            this,
            (if (isTest) "Test" else "Wekker $alarmId") +
                ": ${entities.joinToString(", ")} -> $target%, vertraging $delaySec s, fade $fadeSec s",
        )

        val waitText = if (delaySec > 0) {
            "Om ${timeText(System.currentTimeMillis() + delaySec * 1000L)} beginnen de lampen aan te gaan"
        } else "De lampen gaan nu langzaam aan"
        if (!promoteToForeground(buildNotification("Lampen gaan langzaam aan", waitText))) {
            stopSelf()
            return
        }

        val config = LightFadeController.haConfig(this)
        if (entities.isEmpty() || config == null || !config.isConfigured) {
            LightFadeLog.add("Geen lampen gekozen of Home Assistant niet ingesteld: niets te doen")
            finish(generation.incrementAndGet())
            return
        }

        // Al bezig? Dan opnieuw beginnen met de nieuwe instellingen.
        job?.cancel()
        val gen = generation.incrementAndGet()
        acquireWakeLock((delaySec + fadeSec) * 1000L + 3 * 60_000L)
        LightFadeController._running.value = true
        Log.i(TAG, "Fade gestart voor wekker $alarmId: $entities -> $target% na ${delaySec}s in ${fadeSec}s")

        jobEnded = false
        job = scope.launch {
            try {
                runFade(HomeAssistantClient(config), entities, target, delaySec, fadeSec)
            } catch (e: CancellationException) {
                if (gen == generation.get()) LightFadeLog.add("Fade gestopt")
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Fade mislukt", e)
                LightFadeLog.add("Fade mislukt: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                if (gen == generation.get()) jobEnded = true
                finish(gen)
            }
        }
    }

    private suspend fun runFade(client: HomeAssistantClient, entities: List<String>, target: Int, delaySec: Int, fadeSec: Int) {
        if (delaySec > 0) {
            LightFadeController.waitingForDelay = true
            try {
                delay(delaySec * 1000L)
            } finally {
                LightFadeController.waitingForDelay = false
            }
            LightFadeLog.add("Vertraging van $delaySec s voorbij: lampen gaan aan")
        }
        LightFadeEngine(
            client = client,
            log = LightFadeLog::add,
            onProgress = { pct, goal ->
                updateNotification(
                    "Lampen gaan langzaam aan",
                    if (pct >= goal) "Felheid $pct%" else "Felheid $pct% van $goal%",
                )
            },
        ).run(entities, target, fadeSec)
        updateNotification("Lampen gaan langzaam aan", "Klaar: $target%")
    }

    private fun finish(gen: Int) {
        if (gen != generation.get()) return // er is intussen een nieuwe fade gestart
        LightFadeController._running.value = false
        releaseWakeLock()
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15: limiet voor dataSync bereikt.
        job?.cancel()
        finish(generation.incrementAndGet())
    }

    override fun onDestroy() {
        if (job?.isActive == true && !jobEnded) LightFadeLog.add("Fade gestopt")
        generation.incrementAndGet()
        scope.cancel()
        releaseWakeLock()
        LightFadeController._running.value = false
        super.onDestroy()
    }

    // ---------------------------------------------------------------------------------------------

    private fun acquireWakeLock(timeoutMs: Long) {
        try {
            val wl = wakeLock ?: (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TringTring:LightFade")
                .also { it.setReferenceCounted(false); wakeLock = it }
            wl.acquire(timeoutMs.coerceIn(60_000L, 3 * 60 * 60_000L))
        } catch (e: Exception) {
            Log.w(TAG, "Wake lock mislukt", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
        }
    }

    private fun promoteToForeground(notification: Notification): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        true
    } catch (e: Exception) {
        Log.e(TAG, "startForeground mislukt", e)
        false
    }

    private fun updateNotification(title: String, text: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification(title, text))
        } catch (_: Exception) {
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        ensureChannel(this)
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, LightFadeService::class.java).setAction(LightFadeController.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val contentIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 2, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ha_ic_bulb)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(contentIntent)
            .addAction(0, "Stop", stopIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun timeText(millis: Long): String = SimpleDateFormat("HH:mm", Locale.forLanguageTag("nl")).format(Date(millis))

    companion object {
        /** Zelfde id als Notifications.CHANNEL_LIGHTS van de wekker-engine. */
        const val CHANNEL_ID = "lights"
        private const val NOTIFICATION_ID = 4711

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Lampen", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Melding terwijl de lampen langzaam aangaan"
                        setShowBadge(false)
                    }
                )
            }
        }
    }
}

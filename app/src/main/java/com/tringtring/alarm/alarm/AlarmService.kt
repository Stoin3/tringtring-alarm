package com.tringtring.alarm.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFocusRequest
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tringtring.alarm.appContainer
import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.AlarmProfile
import com.tringtring.alarm.data.SoundSource
import com.tringtring.alarm.ha.LightFadeController
import com.tringtring.alarm.ui.ringing.AlarmRingingActivity

/**
 * Foreground service (mediaPlayback) die een afgaande wekker laat klinken: geluid met fade-in op de
 * alarm-stream, trillen, wake lock, de full-screen notificatie en de automatische stop na 30 minuten.
 *
 * Bij een YouTube-geluid speelt het wekkerscherm de audio af; meldt dat scherm niet binnen
 * [YOUTUBE_GRACE_MILLIS] dat er geluid is (of vraagt het om reservegeluid), dan speelt de service
 * het standaard ingebouwde geluid.
 */
class AlarmService : Service() {

    companion object {
        private const val TAG = "AlarmService"

        internal const val ACTION_RING = "com.tringtring.alarm.action.RING"
        internal const val ACTION_STOP = "com.tringtring.alarm.action.STOP_RINGING"
        internal const val EXTRA_FIRST_RING = "com.tringtring.alarm.extra.FIRST_RING"

        /** Na zoveel tijd zonder reactie stopt de wekker vanzelf. */
        const val AUTO_STOP_MILLIS = 30 * 60_000L
        /** Zo lang krijgt het wekkerscherm om YouTube-geluid te melden. */
        const val YOUTUBE_GRACE_MILLIS = 20_000L
        private const val FADE_STEP_MILLIS = 200L
        private const val WAKE_LOCK_TAG = "TringTring:alarm"

        /** De draaiende service (alleen in dit proces, main thread). */
        @Volatile
        internal var instance: AlarmService? = null
            private set

        /**
         * Start het afgaan van een wekker als foreground service.
         * @return false als de service niet gestart kon worden (er wordt dan een noodnotificatie getoond).
         */
        internal fun startRinging(
            context: Context,
            alarmId: String,
            snoozeCount: Int,
            wakeCheckRetry: Boolean,
            firstRing: Boolean,
        ): Boolean {
            val intent = Intent(context, AlarmService::class.java)
                .setAction(ACTION_RING)
                .putExtra(AlarmExtras.ALARM_ID, alarmId)
                .putExtra(AlarmExtras.SNOOZE_COUNT, snoozeCount)
                .putExtra(AlarmExtras.WAKE_CHECK_RETRY, wakeCheckRetry)
                .putExtra(EXTRA_FIRST_RING, firstRing)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                // o.a. ForegroundServiceStartNotAllowedException (Android 12+) of IllegalStateException.
                Log.e(TAG, "Kon wekkerservice niet starten", e)
                ringWithoutService(context, alarmId, snoozeCount, wakeCheckRetry)
                false
            }
        }

        /** Stop het geluid en de service. */
        internal fun stopRinging(context: Context) {
            val svc = instance
            if (svc != null) {
                svc.stopRingingAndSelf()
            } else {
                Notifications.cancelRinging(context)
                runCatching { context.stopService(Intent(context, AlarmService::class.java)) }
            }
        }

        private fun ringWithoutService(context: Context, alarmId: String, snoozeCount: Int, retry: Boolean) {
            val alarm = context.appContainer.alarms.get(alarmId) ?: return
            val profile = alarm.profile(context.appContainer.settings.current)
            val session = RingingSession(alarm, profile, snoozeCount, System.currentTimeMillis(), retry)
            AlarmController.onRingingStarted(session)
            Notifications.showRingingFallback(context, session)
            if (Settings.canDrawOverlays(context)) {
                runCatching { context.startActivity(AlarmRingingActivity.intent(context, alarmId)) }
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var session: RingingSession? = null
    private var player: MediaPlayer? = null
    private var playerIsYouTubeFallback = false
    private var playerFromTimeout = false
    private var volumeHeld = false
    private var playerErrors = 0
    private var focusRequest: AudioFocusRequest? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var fadeStartedAt = 0L
    private var fadeTarget = 1f
    private var fadeMillis = 0L

    private val fadeRunnable = object : Runnable {
        override fun run() {
            val p = player ?: return
            val progress = if (fadeMillis <= 0) 1f
            else ((SystemClock.elapsedRealtime() - fadeStartedAt).toFloat() / fadeMillis).coerceIn(0f, 1f)
            // Kwadratische curve: klinkt als een gelijkmatige toename van luidheid, nooit boven het doel.
            val gain = (fadeTarget * progress * progress).coerceIn(0f, fadeTarget)
            runCatching { p.setVolume(gain, gain) }
            if (progress < 1f) handler.postDelayed(this, FADE_STEP_MILLIS)
        }
    }

    private val youTubeTimeout = Runnable {
        if (!AlarmController.youTubeConfirmed) {
            Log.i(TAG, "Geen YouTube-geluid gemeld; reservegeluid starten")
            playFallbackSound(fromTimeout = true)
        }
    }

    private val autoStop = Runnable {
        val s = session ?: return@Runnable
        Log.i(TAG, "Wekker ${s.alarm.id} automatisch gestopt na 30 minuten")
        AlarmController.autoStop(applicationContext, s)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        instance = this
        if (intent == null || intent.action == ACTION_STOP) {
            stopRingingAndSelf()
            return START_NOT_STICKY
        }
        val alarmId = intent.getStringExtra(AlarmExtras.ALARM_ID)
        val alarm = alarmId?.let { appContainer.alarms.get(it) }
        if (alarm == null) {
            // Gestart met startForegroundService: startForeground is verplicht, ook als we direct stoppen.
            startForegroundSafely(placeholderNotification())
            stopRingingAndSelf()
            return START_NOT_STICKY
        }
        val redelivered = (flags and START_FLAG_REDELIVERY) != 0
        ring(
            alarm = alarm,
            profile = alarm.profile(appContainer.settings.current),
            snoozeCount = intent.getIntExtra(AlarmExtras.SNOOZE_COUNT, 0),
            retry = intent.getBooleanExtra(AlarmExtras.WAKE_CHECK_RETRY, false),
            firstRing = intent.getBooleanExtra(EXTRA_FIRST_RING, false) && !redelivered,
        )
        // Wordt het proces tijdens het afgaan gekild, dan start Android de service opnieuw met dit intent.
        return START_REDELIVER_INTENT
    }

    private fun ring(alarm: Alarm, profile: AlarmProfile, snoozeCount: Int, retry: Boolean, firstRing: Boolean) {
        // Gaat er al een wekker af, dan neemt de nieuwe het over.
        stopOutputs()

        val s = RingingSession(alarm, profile, snoozeCount, System.currentTimeMillis(), retry)
        session = s
        playerErrors = 0
        AlarmController.onRingingStarted(s)

        startForegroundSafely(Notifications.ringing(this, s, screenVisible = AlarmController.ringingScreenVisible))
        acquireWakeLock()

        if (profile.vibrate) AlarmVibration.startAlarm(this)
        when (val sound = profile.sound) {
            is SoundSource.YouTube -> handler.postDelayed(youTubeTimeout, YOUTUBE_GRACE_MILLIS)
            else -> startPlayer(AlarmAudio.createPlayer(this, sound, looping = true, fallbackToDefault = true))
        }

        if (firstRing && profile.lights.enabled) {
            runCatching { LightFadeController.start(applicationContext, alarm.id, profile.lights) }
                .onFailure { Log.w(TAG, "Lampen starten mislukt", it) }
        }

        if (Settings.canDrawOverlays(this)) {
            runCatching { startActivity(AlarmRingingActivity.intent(this, alarm.id)) }
                .onFailure { Log.w(TAG, "Wekkerscherm direct openen mislukt", it) }
        }

        handler.postDelayed(autoStop, AUTO_STOP_MILLIS)
    }

    /**
     * Post de wekkernotificatie opnieuw (zelfde id) in de vorm die past bij de zichtbaarheid van het
     * wekkerscherm. @return false als er geen wekker afgaat.
     */
    internal fun refreshRingingNotification(): Boolean {
        val s = session ?: return false
        Notifications.post(this, null, Notifications.ID_RINGING, Notifications.ringing(this, s, AlarmController.ringingScreenVisible))
        return true
    }

    /** Het wekkerscherm speelt YouTube af: geen reservegeluid nodig. */
    internal fun onYouTubePlaying() {
        handler.removeCallbacks(youTubeTimeout)
        // Was het reservegeluid alleen gestart omdat YouTube te laat was, dan stoppen we het weer.
        if (playerIsYouTubeFallback && playerFromTimeout) stopPlayer()
    }

    /** Speel het standaard ingebouwde geluid (met dezelfde fade) in plaats van YouTube. */
    internal fun playFallbackSound(fromTimeout: Boolean) {
        if (session == null) return
        handler.removeCallbacks(youTubeTimeout)
        if (player != null) {
            if (!fromTimeout) playerFromTimeout = false
            return
        }
        startPlayer(AlarmAudio.defaultPlayer(this, looping = true))
        playerIsYouTubeFallback = true
        playerFromTimeout = fromTimeout
    }

    private fun startPlayer(newPlayer: MediaPlayer?) {
        val s = session ?: return
        val p = newPlayer ?: AlarmAudio.defaultPlayer(this, looping = true) ?: run {
            Log.e(TAG, "Geen enkel geluid kon geladen worden")
            return
        }
        if (!volumeHeld) {
            AlarmVolume.acquire(this)
            volumeHeld = true
        }
        if (focusRequest == null) focusRequest = AlarmAudio.requestFocus(this)
        fadeTarget = (s.profile.volumePct.coerceIn(1, 100)) / 100f
        fadeMillis = s.profile.fadeInSeconds.coerceAtLeast(0) * 1000L
        fadeStartedAt = SystemClock.elapsedRealtime()
        val initial = if (fadeMillis <= 0) fadeTarget else 0f
        p.setVolume(initial, initial)
        p.setOnErrorListener { mp, what, extra ->
            Log.w(TAG, "MediaPlayer-fout $what/$extra; standaardgeluid proberen")
            handler.post {
                if (player === mp) {
                    stopPlayer()
                    if (playerErrors++ < 3) startPlayer(AlarmAudio.defaultPlayer(this, looping = true))
                }
            }
            true
        }
        try {
            p.start()
        } catch (e: Exception) {
            Log.e(TAG, "Afspelen mislukt", e)
            p.release()
            return
        }
        player = p
        playerIsYouTubeFallback = false
        playerFromTimeout = false
        handler.removeCallbacks(fadeRunnable)
        if (fadeMillis > 0) handler.postDelayed(fadeRunnable, FADE_STEP_MILLIS)
    }

    private fun stopPlayer() {
        handler.removeCallbacks(fadeRunnable)
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        playerIsYouTubeFallback = false
        playerFromTimeout = false
    }

    /** Stopt geluid, trillen en timers, maar laat de service draaien. */
    private fun stopOutputs() {
        handler.removeCallbacks(youTubeTimeout)
        handler.removeCallbacks(autoStop)
        stopPlayer()
        AlarmVibration.stop(this)
        AlarmAudio.abandonFocus(this, focusRequest)
        focusRequest = null
        if (volumeHeld) {
            AlarmVolume.release(this)
            volumeHeld = false
        }
    }

    internal fun stopRingingAndSelf() {
        stopOutputs()
        handler.removeCallbacksAndMessages(null)
        session?.let { AlarmController.onRingingStopped(it) }
        session = null
        releaseWakeLock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopOutputs()
        handler.removeCallbacksAndMessages(null)
        session?.let { AlarmController.onRingingStopped(it) }
        session = null
        releaseWakeLock()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun startForegroundSafely(notification: android.app.Notification) {
        try {
            ServiceCompat.startForeground(
                this,
                Notifications.ID_RINGING,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        } catch (e: Exception) {
            // Bijv. ForegroundServiceStartNotAllowedException; toon dan in elk geval de notificatie.
            Log.e(TAG, "startForeground mislukt", e)
            Notifications.post(this, null, Notifications.ID_RINGING, notification)
        }
    }

    private fun placeholderNotification(): android.app.Notification =
        NotificationCompat.Builder(this, Notifications.CHANNEL_STATUS)
            .setSmallIcon(Notifications.SMALL_ICON)
            .setContentTitle(getString(com.tringtring.alarm.R.string.alarm_default_title))
            .setSilent(true)
            .build()

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            acquire(AUTO_STOP_MILLIS + 60_000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
    }
}

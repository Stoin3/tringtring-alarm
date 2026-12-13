package com.tringtring.alarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.annotation.RawRes
import com.tringtring.alarm.data.BuiltinSounds
import com.tringtring.alarm.data.SoundSource

/** Hulpmiddelen voor het afspelen van wekkergeluid op de alarm-stream. */
internal object AlarmAudio {
    private const val TAG = "AlarmAudio"

    val ALARM_ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * Maakt een voorbereide MediaPlayer voor [source]. YouTube geeft null (dat speelt het wekkerscherm af).
     * Kan een eigen bestand niet geopend worden en is [fallbackToDefault] true, dan wordt het
     * standaard ingebouwde geluid gebruikt.
     */
    fun createPlayer(context: Context, source: SoundSource, looping: Boolean, fallbackToDefault: Boolean): MediaPlayer? {
        val player = when (source) {
            is SoundSource.Builtin -> builtinPlayer(context, BuiltinSounds.byId(source.id).resId, looping)
            is SoundSource.LocalFile -> filePlayer(context, source.uri, looping)
            is SoundSource.YouTube -> return null
        }
        if (player != null || !fallbackToDefault) return player
        return builtinPlayer(context, BuiltinSounds.byId(BuiltinSounds.DEFAULT_ID).resId, looping)
    }

    fun defaultPlayer(context: Context, looping: Boolean): MediaPlayer? =
        builtinPlayer(context, BuiltinSounds.byId(BuiltinSounds.DEFAULT_ID).resId, looping)

    fun builtinPlayer(context: Context, @RawRes resId: Int, looping: Boolean): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(ALARM_ATTRIBUTES)
            context.resources.openRawResourceFd(resId).use { afd -> player.setDataSource(afd) }
            player.isLooping = looping
            player.prepare()
            player
        } catch (e: Exception) {
            Log.w(TAG, "Ingebouwd geluid kon niet geladen worden", e)
            player.release()
            null
        }
    }

    private fun filePlayer(context: Context, uri: String, looping: Boolean): MediaPlayer? {
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(ALARM_ATTRIBUTES)
            player.setDataSource(context, Uri.parse(uri))
            player.isLooping = looping
            player.prepare()
            player
        } catch (e: Exception) {
            Log.w(TAG, "Eigen geluidsbestand kon niet geopend worden: $uri", e)
            player.release()
            null
        }
    }

    fun requestFocus(context: Context): AudioFocusRequest? {
        val am = context.getSystemService(AudioManager::class.java) ?: return null
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(ALARM_ATTRIBUTES)
            .setOnAudioFocusChangeListener { }
            .build()
        return try {
            am.requestAudioFocus(request)
            request
        } catch (e: Exception) {
            null
        }
    }

    fun abandonFocus(context: Context, request: AudioFocusRequest?) {
        if (request == null) return
        runCatching { context.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(request) }
    }

    /**
     * Speel één keer een kort, zacht attentiegeluid (wake-up check) met een korte trilling.
     * [onDone] wordt na afloop aangeroepen (op de main thread).
     */
    fun playAttention(context: Context, onDone: () -> Unit) {
        val ctx = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        AlarmVibration.vibrateOnce(ctx, longArrayOf(0, 250, 150, 250))
        val resId = BuiltinSounds.byId("klokkenspel").resId
        val player = builtinPlayer(ctx, resId, looping = false)
        if (player == null) {
            onDone()
            return
        }
        val focus = requestFocus(ctx)
        var finished = false
        val finish = {
            if (!finished) {
                finished = true
                runCatching { player.stop() }
                player.release()
                abandonFocus(ctx, focus)
                onDone()
            }
        }
        player.setOnCompletionListener { handler.post { finish() } }
        player.setVolume(ATTENTION_GAIN, ATTENTION_GAIN)
        try {
            player.start()
            handler.postDelayed({ finish() }, ATTENTION_MAX_MILLIS)
        } catch (e: Exception) {
            finish()
        }
    }

    private const val ATTENTION_GAIN = 0.6f
    private const val ATTENTION_MAX_MILLIS = 3_500L
}

/**
 * Zet de alarm-stream tijdelijk op maximaal (het eigenlijke volume regelen we met MediaPlayer.setVolume)
 * en zet het oorspronkelijke volume daarna terug. Het oorspronkelijke volume wordt bewaard zodat het
 * ook na een crash bij de volgende start teruggezet kan worden.
 */
internal object AlarmVolume {
    private var holders = 0

    @Synchronized
    fun acquire(context: Context) {
        if (holders == 0) {
            val am = context.getSystemService(AudioManager::class.java)
            if (am != null) {
                if (EngineState.savedAlarmVolume(context) == null) {
                    EngineState.setSavedAlarmVolume(context, am.getStreamVolume(AudioManager.STREAM_ALARM))
                }
                try {
                    am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
                } catch (e: SecurityException) {
                    Log.w("AlarmVolume", "Kan wekkervolume niet aanpassen", e)
                }
            }
        }
        holders++
    }

    @Synchronized
    fun release(context: Context) {
        if (holders == 0) return
        holders--
        if (holders == 0) restore(context)
    }

    /** Bij de start van het proces: zet een achtergebleven volume terug. */
    @Synchronized
    fun restoreStale(context: Context) {
        if (holders == 0) restore(context)
    }

    private fun restore(context: Context) {
        val saved = EngineState.savedAlarmVolume(context) ?: return
        try {
            context.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        } catch (e: SecurityException) {
            Log.w("AlarmVolume", "Kan wekkervolume niet terugzetten", e)
        }
        EngineState.setSavedAlarmVolume(context, null)
    }
}

internal object AlarmVibration {
    private val ALARM_PATTERN = longArrayOf(0, 700, 500, 700, 1200)

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    /** Herhalend trilpatroon tot [stop]. */
    fun startAlarm(context: Context) = vibrate(context, VibrationEffect.createWaveform(ALARM_PATTERN, 1))

    fun vibrateOnce(context: Context, pattern: LongArray) = vibrate(context, VibrationEffect.createWaveform(pattern, -1))

    fun stop(context: Context) {
        runCatching { vibrator(context)?.cancel() }
    }

    private fun vibrate(context: Context, effect: VibrationEffect) {
        val v = vibrator(context) ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(effect, AlarmAudio.ALARM_ATTRIBUTES)
            }
        } catch (e: Exception) {
            Log.w("AlarmVibration", "Trillen mislukt", e)
        }
    }
}

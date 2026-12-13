package com.tringtring.alarm.alarm

import android.content.Context
import android.media.AudioFocusRequest
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.tringtring.alarm.data.SoundSource

/** Korte voorbeeldweergave in de editor (alleen Builtin en LocalFile), zonder fade, max ~10 s. */
object SoundPreview {
    private const val MAX_MILLIS = 10_000L

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var appContext: Context? = null
    private var focus: AudioFocusRequest? = null
    private var volumeHeld = false
    private val stopRunnable = Runnable { stop() }

    fun play(context: Context, source: SoundSource, volumePct: Int) {
        stop()
        if (source is SoundSource.YouTube) return
        val ctx = context.applicationContext
        val p = AlarmAudio.createPlayer(ctx, source, looping = true, fallbackToDefault = false) ?: return
        appContext = ctx
        // Net als bij het echte afgaan: alarm-stream op max, MediaPlayer-volume = ingesteld percentage.
        AlarmVolume.acquire(ctx)
        volumeHeld = true
        focus = AlarmAudio.requestFocus(ctx)
        val gain = volumePct.coerceIn(1, 100) / 100f
        p.setVolume(gain, gain)
        try {
            p.start()
        } catch (e: Exception) {
            p.release()
            stop()
            return
        }
        player = p
        handler.postDelayed(stopRunnable, MAX_MILLIS)
    }

    fun stop() {
        handler.removeCallbacks(stopRunnable)
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        val ctx = appContext ?: return
        AlarmAudio.abandonFocus(ctx, focus)
        focus = null
        if (volumeHeld) {
            AlarmVolume.release(ctx)
            volumeHeld = false
        }
    }
}

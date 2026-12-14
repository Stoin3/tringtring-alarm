package com.tringtring.alarm.ha

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Diagnose-log van de laatste lampen-fade (alleen de laatste run, maximaal [MAX_LINES] regels).
 * Staat in het geheugen en in filesDir, zodat hij na een herstart van de app nog te bekijken is.
 */
object LightFadeLog {
    private const val TAG = "LightFadeLog"
    private const val FILE_NAME = "light_fade_log.txt"
    const val MAX_LINES = 200

    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    private val lock = Any()
    @Volatile private var file: File? = null
    @Volatile private var loaded = false
    @Volatile private var runStart = 0L

    /** Lees de log van schijf (eenmalig), bijv. als het scherm geopend wordt. */
    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        withContext(Dispatchers.IO) {
            val f = fileFor(context)
            val fromDisk = try {
                if (f.exists()) f.readLines().takeLast(MAX_LINES) else emptyList()
            } catch (e: Exception) {
                Log.w(TAG, "Log lezen mislukt", e); emptyList()
            }
            synchronized(lock) {
                if (!loaded) {
                    loaded = true
                    _lines.value = fromDisk
                }
            }
        }
    }

    /** Begin een nieuwe run: de vorige log wordt gewist. */
    fun startRun(context: Context, header: String) {
        val f = fileFor(context)
        synchronized(lock) {
            loaded = true
            runStart = SystemClock.elapsedRealtime()
            val date = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.forLanguageTag("nl")).format(Date())
            _lines.value = listOf("== $date $header")
            write(f)
        }
        Log.i(TAG, header)
    }

    /** Voeg een regel toe met tijdstip en tijd sinds het begin van de run. */
    fun add(message: String) {
        Log.i(TAG, message)
        synchronized(lock) {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date())
            val since = if (runStart > 0) (SystemClock.elapsedRealtime() - runStart) / 100 / 10.0 else 0.0
            var list = _lines.value + "$time +${since}s $message"
            if (list.size > MAX_LINES) list = listOf(list.first()) + list.takeLast(MAX_LINES - 1)
            _lines.value = list
            write(file)
        }
    }

    private fun fileFor(context: Context): File =
        file ?: File(context.applicationContext.filesDir, FILE_NAME).also { file = it }

    private fun write(f: File?) {
        if (f == null) return
        try {
            f.writeText(_lines.value.joinToString("\n", postfix = "\n"))
        } catch (e: Exception) {
            Log.w(TAG, "Log schrijven mislukt", e)
        }
    }
}

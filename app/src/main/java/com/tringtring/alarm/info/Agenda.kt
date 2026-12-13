package com.tringtring.alarm.info

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

data class AgendaEvent(
    val title: String,
    val beginMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    /** ARGB-kleur van de agenda/afspraak, indien bekend. */
    val color: Int?,
)

data class AgendaDay(
    /** Maximaal [AgendaReader.MAX_SHOWN] afspraken. */
    val events: List<AgendaEvent>,
    /** Aantal afspraken dat niet getoond wordt. */
    val more: Int,
)

/** Leest de afspraken van vandaag via CalendarContract.Instances (alleen met READ_CALENDAR). */
object AgendaReader {
    const val MAX_SHOWN = 4

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** null = geen toestemming. Afspraken die vandaag al voorbij zijn worden overgeslagen. */
    suspend fun today(context: Context, now: Long = System.currentTimeMillis()): AgendaDay? = withContext(Dispatchers.IO) {
        if (!hasPermission(context)) return@withContext null
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, start - 24 * 3600_000L) // ruimer i.v.m. hele-dag-afspraken in UTC
            ContentUris.appendId(it, end + 24 * 3600_000L)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        val events = mutableListOf<AgendaEvent>()
        try {
            context.contentResolver.query(
                uri, projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null,
                "${CalendarContract.Instances.BEGIN} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(0)?.takeIf { it.isNotBlank() } ?: "(geen titel)"
                    val begin = c.getLong(1)
                    val stop = if (c.isNull(2)) begin else c.getLong(2)
                    val allDay = c.getInt(3) == 1
                    val color = if (c.isNull(4)) null else c.getInt(4)
                    val isToday = if (allDay) {
                        // Hele-dag-afspraken worden in UTC opgeslagen.
                        val first = Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                        val last = Instant.ofEpochMilli(maxOf(begin, stop - 1)).atZone(ZoneOffset.UTC).toLocalDate()
                        !today.isBefore(first) && !today.isAfter(last)
                    } else {
                        begin < end && stop > start && stop > now
                    }
                    if (isToday) events += AgendaEvent(title, begin, stop, allDay, color)
                }
            }
        } catch (e: SecurityException) {
            return@withContext null
        } catch (e: Exception) {
            // Kapotte agenda-provider: toon gewoon niets.
        }
        val sorted = events.sortedWith(compareBy<AgendaEvent>({ !it.allDay }, { it.beginMillis }))
        AgendaDay(sorted.take(MAX_SHOWN), (sorted.size - MAX_SHOWN).coerceAtLeast(0))
    }
}

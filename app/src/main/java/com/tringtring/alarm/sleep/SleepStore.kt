package com.tringtring.alarm.sleep

import android.content.Context
import com.tringtring.alarm.data.JsonStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Waar een nacht vandaan komt. */
@Serializable
enum class SleepSource {
    /** Berekend uit schermgebruik (Gebruikstoegang). */
    USAGE,
    /** Alleen wekkergegevens (uitzetten / 'Wakker!'), bedtijd onbekend. */
    ALARM,
    /** Door de gebruiker ingevoerd of aangepast. */
    MANUAL,
}

@Serializable
data class SleepRecord(
    /** Datum van de ochtend (ISO yyyy-MM-dd). */
    val date: String,
    /** Laatste echte telefoongebruik; null = onbekend. */
    val sleepStart: Long?,
    /** Echt wakker; null = onbekend. */
    val wake: Long?,
    val source: SleepSource,
    val confirmedAwake: Boolean,
    val wakeSource: WakeSource? = null,
    val syncedToHealthConnect: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val isComplete: Boolean get() = sleepStart != null && wake != null && wake > sleepStart
    val durationMinutes: Long? get() = if (isComplete) (wake!! - sleepStart!!) / 60_000 else null
    val localDate: LocalDate get() = LocalDate.parse(date)

    /** Gelijk aan [other] wat de inhoud betreft (zonder sync/tijdstempel). */
    fun sameContent(other: SleepRecord): Boolean =
        date == other.date && sleepStart == other.sleepStart && wake == other.wake &&
            source == other.source && confirmedAwake == other.confirmedAwake && wakeSource == other.wakeSource
}

@Serializable
data class SleepData(
    val records: List<SleepRecord> = emptyList(),
    val alarmDismisses: List<Long> = emptyList(),
    val wakeConfirms: List<Long> = emptyList(),
    /** Datums die de gebruiker heeft verwijderd; die worden niet opnieuw automatisch berekend. */
    val deletedDates: List<String> = emptyList(),
    /** clientRecordIds die nog uit Health Connect verwijderd moeten worden. */
    val pendingHealthDeletes: List<String> = emptyList(),
    val lastHealthSyncMillis: Long? = null,
    val lastHealthSyncError: String? = null,
)

/** Opslag van slaapgegevens (filesDir/sleep.json). */
internal object SleepStore {
    private const val EVENT_RETENTION_DAYS = 60L
    private const val RECORD_RETENTION_DAYS = 400L

    @Volatile private var store: JsonStore<SleepData>? = null
    private val _data = MutableStateFlow(SleepData())
    val data: StateFlow<SleepData> = _data.asStateFlow()
    private var loaded = false

    private fun store(context: Context): JsonStore<SleepData> =
        store ?: synchronized(this) {
            store ?: JsonStore(context.applicationContext, "sleep.json", SleepData.serializer()) { SleepData() }
                .also { store = it }
        }

    @Synchronized
    fun read(context: Context): SleepData {
        if (!loaded) {
            _data.value = store(context).read()
            loaded = true
        }
        return _data.value
    }

    @Synchronized
    fun update(context: Context, transform: (SleepData) -> SleepData): SleepData {
        val current = read(context)
        val next = prune(transform(current))
        if (next != current) {
            store(context).write(next)
            _data.value = next
        }
        return next
    }

    private fun prune(d: SleepData): SleepData {
        val now = System.currentTimeMillis()
        val eventCutoff = now - EVENT_RETENTION_DAYS * 86_400_000L
        val recordCutoff = LocalDate.now().minusDays(RECORD_RETENTION_DAYS).toString()
        val deletedCutoff = LocalDate.now().minusDays(EVENT_RETENTION_DAYS).toString()
        return d.copy(
            records = d.records.filter { it.date >= recordCutoff }.sortedByDescending { it.date },
            alarmDismisses = d.alarmDismisses.filter { it >= eventCutoff }.distinct().sorted(),
            wakeConfirms = d.wakeConfirms.filter { it >= eventCutoff }.distinct().sorted(),
            deletedDates = d.deletedDates.filter { it >= deletedCutoff }.distinct(),
        )
    }
}

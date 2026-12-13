package com.tringtring.alarm.sleep

import android.content.Context

data class SleepSummary(
    /** Laatste echte telefoongebruik voor het slapen. */
    val sleepStartMillis: Long,
    /** Moment van echt wakker zijn. */
    val wakeMillis: Long,
    /** true als bevestigd via 'Wakker!' of echt telefoongebruik na de wekker. */
    val confirmedAwake: Boolean,
) {
    val durationMinutes: Long get() = (wakeMillis - sleepStartMillis) / 60_000
}

// STUB(Agent D — Slaap)
object SleepTracker {
    fun init(context: Context) {}
    fun onAlarmDismissed(context: Context, alarmId: String, atMillis: Long) {}
    fun onWakeConfirmed(context: Context, atMillis: Long) {}
    /** Samenvatting van afgelopen nacht, of null als er (nog) geen gegevens zijn. */
    suspend fun lastNight(context: Context): SleepSummary? = null
}

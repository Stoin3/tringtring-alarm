package com.tringtring.alarm.alarm

import android.content.Context
import android.content.SharedPreferences

/** Een ingeplande snooze die ook na het sterven van het app-proces of een herstart bewaard blijft. */
data class PendingSnooze(val alarmId: String, val snoozeCount: Int, val atMillis: Long)

/** Een ingeplande (nog niet getoonde) wake-up check. */
internal data class PendingWakeCheck(val alarmId: String, val atMillis: Long)

/** Een getoonde wake-up check die nog niet bevestigd is. */
internal data class ActiveWakeCheck(val alarmId: String, val shownAtMillis: Long, val deadlineMillis: Long)

/**
 * Persistente toestand van de wekker-engine (SharedPreferences), zodat snoozes en wake-up checks
 * het sterven van het proces en herstarts overleven. Alles wordt met commit() geschreven omdat
 * de schrijvers vaak BroadcastReceivers zijn waarna het proces direct kan verdwijnen.
 */
internal object EngineState {
    private const val PREFS = "alarm_engine_state"
    private const val KEY_SCHEDULED = "scheduled_ids"
    private const val PREFIX_SNOOZE = "snooze:"
    private const val KEY_WC_PENDING_ID = "wc_pending_id"
    private const val KEY_WC_PENDING_AT = "wc_pending_at"
    private const val KEY_WC_ACTIVE_ID = "wc_active_id"
    private const val KEY_WC_ACTIVE_SHOWN = "wc_active_shown"
    private const val KEY_WC_ACTIVE_DEADLINE = "wc_active_deadline"
    private const val KEY_MORNING_REMINDER_AT = "morning_reminder_at"
    private const val KEY_SAVED_ALARM_VOLUME = "saved_alarm_volume"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // --- Ingeplande wekker-ids ---

    fun scheduledIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_SCHEDULED, emptySet())?.toSet() ?: emptySet()

    fun setScheduledIds(context: Context, ids: Set<String>) {
        prefs(context).edit().putStringSet(KEY_SCHEDULED, HashSet(ids)).commit()
    }

    // --- Snoozes ---

    fun snoozes(context: Context): List<PendingSnooze> =
        prefs(context).all.mapNotNull { (key, value) ->
            if (!key.startsWith(PREFIX_SNOOZE) || value !is String) return@mapNotNull null
            val parts = value.split(';')
            val count = parts.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val at = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            PendingSnooze(key.removePrefix(PREFIX_SNOOZE), count, at)
        }

    fun snooze(context: Context, alarmId: String): PendingSnooze? = snoozes(context).firstOrNull { it.alarmId == alarmId }

    fun putSnooze(context: Context, snooze: PendingSnooze) {
        prefs(context).edit().putString(PREFIX_SNOOZE + snooze.alarmId, "${snooze.snoozeCount};${snooze.atMillis}").commit()
    }

    fun removeSnooze(context: Context, alarmId: String) {
        prefs(context).edit().remove(PREFIX_SNOOZE + alarmId).commit()
    }

    // --- Wake-up check ---

    fun pendingWakeCheck(context: Context): PendingWakeCheck? {
        val p = prefs(context)
        val id = p.getString(KEY_WC_PENDING_ID, null) ?: return null
        return PendingWakeCheck(id, p.getLong(KEY_WC_PENDING_AT, 0L))
    }

    fun setPendingWakeCheck(context: Context, value: PendingWakeCheck?) {
        val e = prefs(context).edit()
        if (value == null) e.remove(KEY_WC_PENDING_ID).remove(KEY_WC_PENDING_AT)
        else e.putString(KEY_WC_PENDING_ID, value.alarmId).putLong(KEY_WC_PENDING_AT, value.atMillis)
        e.commit()
    }

    fun activeWakeCheck(context: Context): ActiveWakeCheck? {
        val p = prefs(context)
        val id = p.getString(KEY_WC_ACTIVE_ID, null) ?: return null
        return ActiveWakeCheck(id, p.getLong(KEY_WC_ACTIVE_SHOWN, 0L), p.getLong(KEY_WC_ACTIVE_DEADLINE, 0L))
    }

    fun setActiveWakeCheck(context: Context, value: ActiveWakeCheck?) {
        val e = prefs(context).edit()
        if (value == null) e.remove(KEY_WC_ACTIVE_ID).remove(KEY_WC_ACTIVE_SHOWN).remove(KEY_WC_ACTIVE_DEADLINE)
        else e.putString(KEY_WC_ACTIVE_ID, value.alarmId)
            .putLong(KEY_WC_ACTIVE_SHOWN, value.shownAtMillis)
            .putLong(KEY_WC_ACTIVE_DEADLINE, value.deadlineMillis)
        e.commit()
    }

    // --- Ingeplande ochtendreminder ---

    fun morningReminderAt(context: Context): Long? {
        val p = prefs(context)
        return if (p.contains(KEY_MORNING_REMINDER_AT)) p.getLong(KEY_MORNING_REMINDER_AT, 0L) else null
    }

    fun setMorningReminderAt(context: Context, value: Long?) {
        val e = prefs(context).edit()
        if (value == null) e.remove(KEY_MORNING_REMINDER_AT) else e.putLong(KEY_MORNING_REMINDER_AT, value)
        e.commit()
    }

    // --- Oorspronkelijk wekkervolume (om terug te zetten na het afgaan) ---

    fun savedAlarmVolume(context: Context): Int? {
        val p = prefs(context)
        return if (p.contains(KEY_SAVED_ALARM_VOLUME)) p.getInt(KEY_SAVED_ALARM_VOLUME, 0) else null
    }

    fun setSavedAlarmVolume(context: Context, value: Int?) {
        val e = prefs(context).edit()
        if (value == null) e.remove(KEY_SAVED_ALARM_VOLUME) else e.putInt(KEY_SAVED_ALARM_VOLUME, value)
        e.commit()
    }
}

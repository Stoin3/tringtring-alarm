package com.tringtring.alarm.alarm

import com.tringtring.alarm.data.Alarm
import com.tringtring.alarm.data.AlarmProfile

/** Gedeelde contracten tussen de wekker-engine en het wekkerscherm. NIET wijzigen zonder overleg. */
object AlarmExtras {
    const val ALARM_ID = "com.tringtring.alarm.extra.ALARM_ID"
    const val PREVIEW = "com.tringtring.alarm.extra.PREVIEW"
    const val SNOOZE_COUNT = "com.tringtring.alarm.extra.SNOOZE_COUNT"
    const val WAKE_CHECK_RETRY = "com.tringtring.alarm.extra.WAKE_CHECK_RETRY"
}

/** Een wekker die nu afgaat. */
data class RingingSession(
    val alarm: Alarm,
    val profile: AlarmProfile,
    /** Hoe vaak er al gesnoozed is in deze reeks. */
    val snoozeCount: Int,
    val startedAtMillis: Long,
    /** true als de wekker opnieuw afgaat omdat de wake-up check niet beantwoord is. */
    val isWakeCheckRetry: Boolean,
) {
    val canSnooze: Boolean
        get() = profile.maxSnoozes < 0 || snoozeCount < profile.maxSnoozes

    /** Resterende snoozes, null = onbeperkt. */
    val snoozesLeft: Int?
        get() = if (profile.maxSnoozes < 0) null else (profile.maxSnoozes - snoozeCount).coerceAtLeast(0)
}

/** Een openstaande wake-up check ('Ben je wakker?'). */
data class WakeCheckSession(
    val alarmId: String,
    val shownAtMillis: Long,
    /** Als vóór dit moment niet op 'Wakker!' is gedrukt, gaat de wekker opnieuw af. */
    val deadlineMillis: Long,
)

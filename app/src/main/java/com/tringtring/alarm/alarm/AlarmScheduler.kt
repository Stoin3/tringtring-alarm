package com.tringtring.alarm.alarm

import android.content.Context
import com.tringtring.alarm.data.Alarm

// STUB(Agent A — wekker-engine)
object AlarmScheduler {
    /** Zorg dat AlarmManager precies de ingeschakelde wekkers bevat (annuleert verwijderde/uitgezette). */
    fun syncAll(context: Context, alarms: List<Alarm>) {}
}

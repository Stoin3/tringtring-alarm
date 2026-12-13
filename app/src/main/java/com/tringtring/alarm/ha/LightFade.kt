package com.tringtring.alarm.ha

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.tringtring.alarm.data.LightSettings

// STUB(Agent D — Home Assistant)
object LightFadeController {
    /** Start de (vertraagde) fade van de gekozen lampen voor een afgaande wekker. */
    fun start(context: Context, alarmId: String, lights: LightSettings) {}

    /** Stop een lopende fade (lampen blijven op hun huidige stand). */
    fun stop(context: Context) {}
}

// STUB(Agent D — Home Assistant)
class LightFadeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
